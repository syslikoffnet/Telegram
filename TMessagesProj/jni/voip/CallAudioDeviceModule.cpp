#include "CallAudioDeviceModule.h"

#include <tgnet/FileLog.h>

#include "sdk/android/native_api/audio_device_module/audio_device_android.h"
#include "sdk/android/native_api/jni/jvm.h"
#include <atomic>

#include "api/make_ref_counted.h"
#include "api/ref_count.h"
#include "api/audio/audio_device_defines.h"
#include "api/environment/environment.h"
#include "api/environment/environment_factory.h"

// The modules come through public WebRTC sdk APIs only (audio_device_android.h, JavaAudioDeviceModule.getNative), so
// nothing here patches the WebRTC tree.

namespace tgvoip {

namespace {

// Forwards to an sdk ADM, but answers the calls the sdk ADM treats as unreachable (RTC_CHECK_NOTREACHED, a crash)
// the way the old Android ADM did: tgcalls makes some of them, e.g. SetRecordingDevice(kDefaultCommunicationDevice)
// on every call start (AudioDeviceHelper).
// Pengram: голосовой эффект для звонков. Старый путь патчил vendored
// audio_device_buffer.cc внутри сабмодуля webrtc; сабмодуль upstream больше
// не правим — обёртка ADM в main-repo перехватывает recorded-data callback
// до AudioTransport и мутирует PCM на месте (buffer mutable).
class PengramAudioTransportProxy : public webrtc::AudioTransport {
public:
    // scoped_refptr/make_ref_counted требуют собственных AddRef/Release:
    // multiple inheritance с RefCountedObject конфликтовал с FinalRefCountedObject.
    void AddRef() const {
        _refCount.fetch_add(1, std::memory_order_relaxed);
    }
    webrtc::RefCountReleaseStatus Release() const {
        if (_refCount.fetch_sub(1, std::memory_order_acq_rel) == 1) {
            delete this;
            return webrtc::RefCountReleaseStatus::kDroppedLastRef;
        }
        return webrtc::RefCountReleaseStatus::kOtherRefsRemained;
    }

    explicit PengramAudioTransportProxy(webrtc::AudioTransport *delegate)
        : _delegate(delegate) {
    }

    int32_t RecordedDataIsAvailable(
        const void *audioSamples,
        size_t nSamples,
        size_t nBytesPerSample,
        size_t nChannels,
        uint32_t samplesPerSec,
        uint32_t totalDelayMS,
        int32_t clockDrift,
        uint32_t currentMicLevel,
        bool keyPressed,
        uint32_t &newMicLevel,
        std::optional<int64_t> estimatedCaptureTimeNS) override {
        ProcessBuffer(const_cast<void *>(audioSamples),
                      static_cast<int>(nSamples * nBytesPerSample * nChannels),
                      static_cast<int>(samplesPerSec));
        return _delegate->RecordedDataIsAvailable(audioSamples, nSamples,
            nBytesPerSample, nChannels, samplesPerSec, totalDelayMS,
            clockDrift, currentMicLevel, keyPressed, newMicLevel,
            estimatedCaptureTimeNS);
    }

    int32_t NeedMorePlayData(
        size_t nSamples,
        size_t nBytesPerSample,
        size_t nChannels,
        uint32_t samplesPerSec,
        void *audioSamples,
        size_t &nSamplesOut,
        int64_t *elapsed_time_ms,
        int64_t *ntp_time_ms) override {
        return _delegate->NeedMorePlayData(nSamples, nBytesPerSample,
            nChannels, samplesPerSec, audioSamples, nSamplesOut,
            elapsed_time_ms, ntp_time_ms);
    }

    void PullRenderData(int bits_per_sample,
                        int sample_rate,
                        size_t number_of_channels,
                        size_t number_of_frames,
                        void *audio_data,
                        int64_t *elapsed_time_ms,
                        int64_t *ntp_time_ms) override {
        _delegate->PullRenderData(bits_per_sample, sample_rate,
            number_of_channels, number_of_frames, audio_data,
            elapsed_time_ms, ntp_time_ms);
    }

private:
    static void ProcessBuffer(void *samples, int lengthBytes, int sampleRate) {
        if (!samples || lengthBytes <= 0) {
            return;
        }
        JNIEnv *jni = webrtc::AttachCurrentThreadIfNeeded();
        if (!jni) {
            return;
        }
        if (!bridgeClass || !isCallAudioEnabledMethod || !processCallAudioMethod) {
            InitBridge(jni);
            if (!bridgeClass) {
                return;
            }
        }
        if (jni->CallStaticBooleanMethod(bridgeClass, isCallAudioEnabledMethod) != JNI_TRUE) {
            return;
        }
        if (jni->ExceptionCheck()) {
            jni->ExceptionDescribe();
            jni->ExceptionClear();
            return;
        }
        // Direct buffer over the callback's own memory: the Java side mutates
        // PCM in place, exactly like the old in-tree patch did.
        jobject buffer = jni->NewDirectByteBuffer(samples, lengthBytes);
        if (!buffer) {
            if (jni->ExceptionCheck()) {
                jni->ExceptionClear();
            }
            return;
        }
        jni->CallStaticVoidMethod(bridgeClass, processCallAudioMethod, buffer, lengthBytes, sampleRate);
        jni->DeleteLocalRef(buffer);
        if (jni->ExceptionCheck()) {
            jni->ExceptionDescribe();
            jni->ExceptionClear();
        }
    }

    static void InitBridge(JNIEnv *jni) {
        jclass localClass = jni->FindClass("org/telegram/messenger/AudioEffectBridge");
        if (!localClass) {
            jni->ExceptionClear();
            return;
        }
        isCallAudioEnabledMethod = jni->GetStaticMethodID(localClass, "isCallAudioEnabled", "()Z");
        processCallAudioMethod = jni->GetStaticMethodID(localClass, "processCallAudio", "(Ljava/nio/ByteBuffer;II)V");
        if (!isCallAudioEnabledMethod || !processCallAudioMethod) {
            jni->ExceptionClear();
            jni->DeleteLocalRef(localClass);
            return;
        }
        bridgeClass = static_cast<jclass>(jni->NewGlobalRef(localClass));
        jni->DeleteLocalRef(localClass);
    }

    webrtc::AudioTransport *const _delegate;
    mutable std::atomic<int> _refCount{0};
    static jclass bridgeClass;
    static jmethodID isCallAudioEnabledMethod;
    static jmethodID processCallAudioMethod;
};

jclass PengramAudioTransportProxy::bridgeClass = nullptr;
jmethodID PengramAudioTransportProxy::isCallAudioEnabledMethod = nullptr;
jmethodID PengramAudioTransportProxy::processCallAudioMethod = nullptr;

class CallAudioDeviceModuleProxy : public webrtc::AudioDeviceModule {
public:
    explicit CallAudioDeviceModuleProxy(webrtc::scoped_refptr<webrtc::AudioDeviceModule> impl) : _impl(std::move(impl)) {
    }

    int32_t ActiveAudioLayer(AudioLayer *audioLayer) const override { return _impl->ActiveAudioLayer(audioLayer); }
    int32_t RegisterAudioCallback(webrtc::AudioTransport *audioCallback) override {
        if (!audioCallback) {
            return _impl->RegisterAudioCallback(audioCallback);
        }
        // Не удерживать предыдущий прокси: ADM заменяет callback на свой.
        if (_transportProxy) {
            _impl->RegisterAudioCallback(nullptr);
        }
        _transportProxy = webrtc::make_ref_counted<PengramAudioTransportProxy>(audioCallback);
        return _impl->RegisterAudioCallback(_transportProxy.get());
    }
    int32_t Init() override { return _impl->Init(); }
    int32_t Terminate() override { return _impl->Terminate(); }
    bool Initialized() const override { return _impl->Initialized(); }

    // device selection goes through Android APIs: names are empty, the Windows defaults are accepted and ignored
    int16_t PlayoutDevices() override { return _impl->PlayoutDevices(); }
    int16_t RecordingDevices() override { return _impl->RecordingDevices(); }
    int32_t PlayoutDeviceName(uint16_t index, char name[webrtc::kAdmMaxDeviceNameSize], char guid[webrtc::kAdmMaxGuidSize]) override {
        return EmptyDeviceName(name, guid);
    }
    int32_t RecordingDeviceName(uint16_t index, char name[webrtc::kAdmMaxDeviceNameSize], char guid[webrtc::kAdmMaxGuidSize]) override {
        return EmptyDeviceName(name, guid);
    }
    int32_t SetPlayoutDevice(uint16_t index) override { return _impl->SetPlayoutDevice(index); }
    int32_t SetPlayoutDevice(WindowsDeviceType device) override { return 0; }
    int32_t SetRecordingDevice(uint16_t index) override { return _impl->SetRecordingDevice(index); }
    int32_t SetRecordingDevice(WindowsDeviceType device) override { return 0; }

    int32_t PlayoutIsAvailable(bool *available) override { return _impl->PlayoutIsAvailable(available); }
    int32_t InitPlayout() override { return _impl->InitPlayout(); }
    bool PlayoutIsInitialized() const override { return _impl->PlayoutIsInitialized(); }
    int32_t RecordingIsAvailable(bool *available) override { return _impl->RecordingIsAvailable(available); }
    int32_t InitRecording() override { return _impl->InitRecording(); }
    bool RecordingIsInitialized() const override { return _impl->RecordingIsInitialized(); }
    int32_t StartPlayout() override { return _impl->StartPlayout(); }
    int32_t StopPlayout() override { return _impl->StopPlayout(); }
    bool Playing() const override { return _impl->Playing(); }
    int32_t StartRecording() override { return _impl->StartRecording(); }
    int32_t StopRecording() override { return _impl->StopRecording(); }
    bool Recording() const override { return _impl->Recording(); }

    int32_t InitSpeaker() override { return _impl->InitSpeaker(); }
    bool SpeakerIsInitialized() const override { return _impl->SpeakerIsInitialized(); }
    int32_t InitMicrophone() override { return _impl->InitMicrophone(); }
    bool MicrophoneIsInitialized() const override { return _impl->MicrophoneIsInitialized(); }

    int32_t SpeakerVolumeIsAvailable(bool *available) override { return _impl->SpeakerVolumeIsAvailable(available); }
    int32_t SetSpeakerVolume(uint32_t volume) override { return _impl->SetSpeakerVolume(volume); }
    int32_t SpeakerVolume(uint32_t *volume) const override { return _impl->SpeakerVolume(volume); }
    int32_t MaxSpeakerVolume(uint32_t *maxVolume) const override { return _impl->MaxSpeakerVolume(maxVolume); }
    int32_t MinSpeakerVolume(uint32_t *minVolume) const override { return _impl->MinSpeakerVolume(minVolume); }

    // no microphone volume, no ADM-level mute (mute goes through the engine and CallAudioDevice)
    int32_t MicrophoneVolumeIsAvailable(bool *available) override { return _impl->MicrophoneVolumeIsAvailable(available); }
    int32_t SetMicrophoneVolume(uint32_t volume) override { return -1; }
    int32_t MicrophoneVolume(uint32_t *volume) const override { return -1; }
    int32_t MaxMicrophoneVolume(uint32_t *maxVolume) const override { return -1; }
    int32_t MinMicrophoneVolume(uint32_t *minVolume) const override { return -1; }
    int32_t SpeakerMuteIsAvailable(bool *available) override { return Unavailable(available); }
    int32_t SetSpeakerMute(bool enable) override { return -1; }
    int32_t SpeakerMute(bool *enabled) const override { return -1; }
    int32_t MicrophoneMuteIsAvailable(bool *available) override { return Unavailable(available); }
    int32_t SetMicrophoneMute(bool enable) override { return -1; }
    int32_t MicrophoneMute(bool *enabled) const override { return -1; }

    int32_t StereoPlayoutIsAvailable(bool *available) const override { return _impl->StereoPlayoutIsAvailable(available); }
    int32_t SetStereoPlayout(bool enable) override { return _impl->SetStereoPlayout(enable); }
    int32_t StereoPlayout(bool *enabled) const override { return _impl->StereoPlayout(enabled); }
    int32_t StereoRecordingIsAvailable(bool *available) const override { return _impl->StereoRecordingIsAvailable(available); }
    int32_t SetStereoRecording(bool enable) override { return _impl->SetStereoRecording(enable); }
    int32_t StereoRecording(bool *enabled) const override { return _impl->StereoRecording(enabled); }
    int32_t PlayoutDelay(uint16_t *delayMS) const override { return _impl->PlayoutDelay(delayMS); }

    bool BuiltInAECIsAvailable() const override { return _impl->BuiltInAECIsAvailable(); }
    bool BuiltInAGCIsAvailable() const override { return false; }
    bool BuiltInNSIsAvailable() const override { return _impl->BuiltInNSIsAvailable(); }
    int32_t EnableBuiltInAEC(bool enable) override { return _impl->EnableBuiltInAEC(enable); }
    int32_t EnableBuiltInAGC(bool enable) override { return -1; }
    int32_t EnableBuiltInNS(bool enable) override { return _impl->EnableBuiltInNS(enable); }

    int32_t GetPlayoutUnderrunCount() const override { return _impl->GetPlayoutUnderrunCount(); }
    std::optional<Stats> GetStats() const override { return _impl->GetStats(); }

private:
    static int32_t EmptyDeviceName(char *name, char *guid) {
        if (name) {
            name[0] = 0;
        }
        if (guid) {
            guid[0] = 0;
        }
        return 0;
    }

    static int32_t Unavailable(bool *available) {
        if (available) {
            *available = false;
        }
        return 0;
    }

    const webrtc::scoped_refptr<webrtc::AudioDeviceModule> _impl;
    webrtc::scoped_refptr<PengramAudioTransportProxy> _transportProxy;
};

webrtc::scoped_refptr<webrtc::AudioDeviceModule> WrapSdkModule(webrtc::scoped_refptr<webrtc::AudioDeviceModule> module) {
    if (!module) {
        return nullptr;
    }
    return webrtc::make_ref_counted<CallAudioDeviceModuleProxy>(std::move(module));
}

jclass callAudioDeviceClass = nullptr;
jmethodID createJavaModuleMethod = nullptr;

webrtc::scoped_refptr<webrtc::AudioDeviceModule> CreateJavaModule(const webrtc::Environment &env) {
    if (!callAudioDeviceClass || !createJavaModuleMethod) {
        return nullptr;
    }
    JNIEnv *jni = webrtc::AttachCurrentThreadIfNeeded();
    // JavaAudioDeviceModule.getNative(webrtcEnvRef) reads the environment during the call only
    const jlong pointer = jni->CallStaticLongMethod(callAudioDeviceClass, createJavaModuleMethod, (jlong) &env);
    if (jni->ExceptionCheck()) {
        jni->ExceptionDescribe();
        jni->ExceptionClear();
        return nullptr;
    }
    if (!pointer) {
        return nullptr;
    }
    auto *module = reinterpret_cast<webrtc::AudioDeviceModule *>(pointer);
    webrtc::scoped_refptr<webrtc::AudioDeviceModule> result(module);
    module->Release();
    return result;
}

webrtc::scoped_refptr<webrtc::AudioDeviceModule> CreateOpenSLESModule(const webrtc::Environment &env) {
    return webrtc::CreateAndroidAudioDeviceModule(env, webrtc::AudioDeviceModule::kAndroidOpenSLESAudio);
}

} // namespace

void InitCallAudioDevice(JNIEnv *env) {
    if (callAudioDeviceClass) {
        return;
    }
    jclass localClass = env->FindClass("org/telegram/messenger/voip/CallAudioDevice");
    if (!localClass) {
        env->ExceptionClear();
        DEBUG_E("CallAudioDevice: class not found");
        return;
    }
    createJavaModuleMethod = env->GetStaticMethodID(localClass, "createJavaModule", "(J)J");
    if (!createJavaModuleMethod) {
        env->ExceptionClear();
        env->DeleteLocalRef(localClass);
        DEBUG_E("CallAudioDevice: createJavaModule not found");
        return;
    }
    callAudioDeviceClass = static_cast<jclass>(env->NewGlobalRef(localClass));
    env->DeleteLocalRef(localClass);
}

AudioDeviceModuleFactory CreateCallAudioDeviceModuleFactory(int mode) {
    // tgcalls creates no ADM of its own on Android since WebRTC M159: every call's one comes from here
    return [mode](webrtc::TaskQueueFactory *taskQueueFactory) -> webrtc::scoped_refptr<webrtc::AudioDeviceModule> {
        // the modules take what they need from the environment; the task queue factory belongs to the call
        const webrtc::Environment env = webrtc::CreateEnvironment(taskQueueFactory);
        const bool openSLESFirst = static_cast<CallAudioDeviceMode>(mode) == CallAudioDeviceMode::OpenSLES;
        for (int attempt = 0; attempt < 2; attempt++) {
            const bool openSLES = openSLESFirst == (attempt == 0);
            webrtc::scoped_refptr<webrtc::AudioDeviceModule> result = WrapSdkModule(openSLES ? CreateOpenSLESModule(env) : CreateJavaModule(env));
            DEBUG_D("CallAudioDevice: %s ADM %s", openSLES ? "opensles" : "java", result ? "created" : "failed");
            if (result) {
                return result;
            }
        }
        return nullptr;
    };
}

} // namespace tgvoip
