// JNI-мост к Rubber Band Library 3.3.0 (GPLv2, см. LICENSE модуля).
// Минимальный стриминговый интерфейс под PengramVoiceEngine:
// создать стретчер (R3, realtime, форманты отдельным масштабом),
// выставить pitch/formant, скормить блок PCM16 и забрать доступный выход.

#include <jni.h>
#include <vector>

#include "rubberband/RubberBandStretcher.h"

using namespace RubberBand;

static RubberBandStretcher *fromPtr(jlong ptr) {
    return reinterpret_cast<RubberBandStretcher *>(ptr);
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_org_telegram_rubberband_RubberBandEngine_nativeCreate(JNIEnv *env, jobject thiz, jint sampleRate) {
    (void) env;
    (void) thiz;
    RubberBandStretcher::Options options =
            RubberBandStretcher::OptionProcessRealTime |
            RubberBandStretcher::OptionEngineFiner |
            RubberBandStretcher::OptionFormantShifted |
            RubberBandStretcher::OptionPitchHighQuality;
    return reinterpret_cast<jlong>(new RubberBandStretcher(sampleRate, 1, options, 1.0, 1.0));
}

JNIEXPORT void JNICALL
Java_org_telegram_rubberband_RubberBandEngine_nativeDestroy(JNIEnv *env, jobject thiz, jlong ptr) {
    (void) env;
    (void) thiz;
    delete fromPtr(ptr);
}

JNIEXPORT void JNICALL
Java_org_telegram_rubberband_RubberBandEngine_nativeSetParams(JNIEnv *env, jobject thiz, jlong ptr,
                                                               jdouble pitchScale, jdouble formantScale) {
    (void) env;
    (void) thiz;
    RubberBandStretcher *stretcher = fromPtr(ptr);
    stretcher->setPitchScale(pitchScale);
    // Независимый сдвиг формантов — работает только в R3 (OptionEngineFiner).
    stretcher->setFormantScale(formantScale);
}

JNIEXPORT jfloatArray JNICALL
Java_org_telegram_rubberband_RubberBandEngine_nativeFeed(JNIEnv *env, jobject thiz, jlong ptr,
                                                           jshortArray input, jint off, jint len) {
    (void) thiz;
    RubberBandStretcher *stretcher = fromPtr(ptr);
    jshort *data = reinterpret_cast<jshort *>(env->GetPrimitiveArrayCritical(input, nullptr));
    std::vector<float> in(len);
    const float scale = 1.0f / 32768.0f;
    for (int i = 0; i < len; ++i) {
        in[i] = data[off + i] * scale;
    }
    env->ReleasePrimitiveArrayCritical(input, data, JNI_ABORT);

    const float *inPtrs[1] = {in.data()};
    stretcher->process(inPtrs, len, false);

    int avail = stretcher->available();
    std::vector<float> out(avail);
    if (avail > 0) {
        float *outPtrs[1] = {out.data()};
        stretcher->retrieve(outPtrs, avail);
    }
    jfloatArray result = env->NewFloatArray(avail);
    if (avail > 0 && result != nullptr) {
        env->SetFloatArrayRegion(result, 0, avail, out.data());
    }
    return result;
}

} // extern "C"
