package org.webrtc.audio;

/**
 * Pengram: точка расширения для приложения.
 *
 * Модуль webrtc upstream больше не компилируется вместе с приложением и не
 * видит org.telegram.messenger.* (раньше голосовой рекордер жил в исходниках
 * приложения, и прямой вызов PengramVoiceChanger работал). Приложение
 * регистрирует здесь колбэк сброса состояния голосового эффекта звонка.
 */
public final class PengramVoiceHook {
    private PengramVoiceHook() {
    }

    /** Вызывается, когда захват звука звонка остановлен (WebRtcAudioRecord). */
    public static volatile Runnable onCaptureStopped;

    public static void notifyCaptureStopped() {
        final Runnable hook = onCaptureStopped;
        if (hook != null) {
            try {
                hook.run();
            } catch (Throwable ignored) {
            }
        }
    }
}
