package org.telegram.messenger;

import java.nio.ByteBuffer;

/**
 * Pengram: опциональный нативный движок смены тона и формантов.
 *
 * Реализация живёт в отдельном модуле {@code rubberband-engine} и
 * подгружается в {@link PengramVoiceChanger} рефлексией — только если APK
 * собран с {@code -PuseRubberBand} (модуль тогда подключён в
 * settings.gradle и в зависимость приложения). В обычной сборке
 * реализации нет, этот интерфейс никем не используется, и работает
 * встроенный Java-DSP: основная сборка никак не затронута.
 */
public interface PengramVoiceEngine {

    /**
     * Преобразовать блок PCM16 моно на месте: абсолютная индексация,
     * порядок байт — LITTLE_ENDIAN, длина блока сохраняется ровно.
     *
     * @return true, если преобразование применено вызывающему; false —
     *         блок должен обработать штатный Java-путь
     */
    boolean processBlock(ByteBuffer buffer, int samples, int sampleRate, float pitchScale, float formantRatio);

    /** Сбросить состояние стримера (новая запись/звонок, смена частоты). */
    void reset();

    /** Нативная библиотека реально загрузилась. По умолчанию true:
     *  реализация без натива всегда готова. Rubber Band переопределяет:
     *  если .so не загрузилась (ABI/страницы), тумблер не показываем —
     *  мёртвый переключатель хуже отсутствующего. */
    default boolean isNativeLoaded() {
        return true;
    }
}
