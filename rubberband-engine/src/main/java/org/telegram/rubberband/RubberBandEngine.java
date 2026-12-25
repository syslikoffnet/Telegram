package org.telegram.rubberband;

import org.telegram.messenger.PengramVoiceEngine;

import java.nio.ByteBuffer;

/**
 * Тестовый движок на Rubber Band Library (GPLv2, см. LICENSE модуля).
 * Попадает в APK только в сборке с {@code -PuseRubberBand} и грузится из
 * PengramVoiceChanger рефлексией по имени этого класса.
 *
 * Стриминговый адаптер под контракт PengramVoiceEngine (тот же размер
 * блока на входе и на выходе): входные блоки скармливаются стретчеру,
 * выходная очередь отдаёт ровно столько сэмплов, сколько пришло; на
 * время собственной задержки стретчера отдаются нули. Хвост длиной в
 * задержку (~50–90 мс) в конце записи не выводится — полноценный flush
 * требует кооперации рекордера, для тестовой фичи это приемлемо.
 */
public class RubberBandEngine implements PengramVoiceEngine {

    private static boolean libLoaded;

    static {
        try {
            System.loadLibrary("rubberband-engine");
            libLoaded = true;
        } catch (Throwable ignore) {
            // Нет .so под это ABI / выравнивание страниц — движок мёртв,
            // isNativeLoaded() честно скажет об этом вызывающему.
            libLoaded = false;
        }
    }

    private long ptr;
    private int rate;
    private float lastPitch = -1f;
    private float lastFormant = -1f;
    private boolean broken;

    // Кольцевая очередь выходных сэмплов стретчера.
    private float[] fifo = new float[16384];
    private int fifoHead;
    private int fifoSize;

    private native long nativeCreate(int sampleRate);

    private native void nativeDestroy(long ptr);

    private native void nativeSetParams(long ptr, double pitchScale, double formantScale);

    private native float[] nativeFeed(long ptr, short[] in, int off, int len);

    private void fifoAdd(float[] data) {
        if (fifoSize + data.length > fifo.length) {
            float[] grown = new float[Math.max(fifo.length * 2, fifoSize + data.length)];
            for (int i = 0; i < fifoSize; i++) {
                grown[i] = fifo[(fifoHead + i) % fifo.length];
            }
            fifo = grown;
            fifoHead = 0;
        }
        for (float s : data) {
            fifo[(fifoHead + fifoSize) % fifo.length] = s;
            fifoSize++;
        }
    }

    private float fifoTake() {
        float s = fifo[fifoHead];
        fifoHead = (fifoHead + 1) % fifo.length;
        fifoSize--;
        if (fifoSize == 0) {
            fifoHead = 0;
        }
        return s;
    }

    @Override
    public boolean isNativeLoaded() {
        return libLoaded;
    }

    @Override
    public synchronized boolean processBlock(ByteBuffer buffer, int samples, int sampleRate, float pitchScale, float formantRatio) {
        if (broken || samples <= 0) {
            return false;
        }
        try {
            if (ptr == 0 || sampleRate != rate) {
                if (ptr != 0) {
                    nativeDestroy(ptr);
                }
                ptr = nativeCreate(sampleRate);
                rate = sampleRate;
                lastPitch = lastFormant = -1f;
                fifoHead = fifoSize = 0;
                if (ptr == 0) {
                    broken = true;
                    return false;
                }
            }
            if (pitchScale != lastPitch || formantRatio != lastFormant) {
                nativeSetParams(ptr, pitchScale, formantRatio);
                lastPitch = pitchScale;
                lastFormant = formantRatio;
            }
            short[] in = new short[samples];
            for (int i = 0; i < samples; i++) {
                in[i] = buffer.getShort(i * 2);
            }
            float[] produced = nativeFeed(ptr, in, 0, samples);
            if (produced != null && produced.length > 0) {
                fifoAdd(produced);
            }
            for (int i = 0; i < samples; i++) {
                float s = fifoSize > 0 ? fifoTake() : 0f;
                if (s > 1f) {
                    s = 1f;
                } else if (s < -1f) {
                    s = -1f;
                }
                buffer.putShort(i * 2, (short) (s * 32767f));
            }
            return true;
        } catch (Throwable e) {
            broken = true;
            return false;
        }
    }

    @Override
    public synchronized void reset() {
        if (ptr != 0) {
            try {
                nativeDestroy(ptr);
            } catch (Throwable ignore) {
            }
            ptr = 0;
        }
        rate = 0;
        lastPitch = lastFormant = -1f;
        fifoHead = fifoSize = 0;
        // broken намеренно не сбрасываем: сломанная нативная библиотека
        // от reset не оживёт, а лишний nativeCreate на каждый блок — нет.
    }
}
