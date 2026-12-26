package org.telegram.messenger;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Pengram: предпрослушка своего голоса в настройках голосового сменщика.
 *
 * Записывает до {@link #MAX_SECONDS} секунд с микрофона в память, затем
 * офлайн прогоняет ту же запись через {@link PengramVoiceChanger} дважды —
 * со встроенным Java-DSP и (если собран модуль) с Rubber Band — чтобы
 * режимы и движки можно было сравнить на собственной речи, не записывая
 * голосовые сообщения. Временная смена ключа voiceRubberBand на время
 * офлайн-прохода основную настройку не меняет: прежнее значение
 * восстанавливается в finally, а сам проход сериализован synchronized-методами
 * сменщика.
 */
public class PengramVoiceSelfPreview {

    private static final int MAX_SECONDS = 10;
    private static final int CHUNK_SAMPLES = 1024;
    private static final int TAIL_SAMPLES = 2048;

    private static byte[] recordedPcm;
    private static int recordedRate;

    private static AudioRecord recorder;
    private static Thread recordThread;
    private static volatile boolean recordStop;

    private static volatile AudioTrack player;
    private static Thread playThread;
    private static volatile boolean playStop;

    private static Runnable stateChanged;

    public static void setOnStateChanged(Runnable runnable) {
        stateChanged = runnable;
    }

    private static void notifyChanged() {
        final Runnable runnable = stateChanged;
        if (runnable != null) {
            try {
                runnable.run();
            } catch (Throwable ignore) {
            }
        }
    }

    public static synchronized boolean isRecording() {
        return recorder != null;
    }

    public static synchronized boolean hasRecording() {
        return recordedPcm != null && recordedPcm.length > 0;
    }

    public static synchronized void toggleRecording() {
        if (recorder != null) {
            recordStop = true;
            return;
        }
        stopPlayback();
        recordedPcm = null;
        recordStop = false;
        final int rate = pickRecordRate();
        if (rate <= 0) {
            FileLog.e("pengram: self-preview: no supported record rate");
            notifyChanged();
            return;
        }
        final int minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec = null;
        final int[] sources = {MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC};
        for (int source : sources) {
            try {
                rec = new AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, rate / 5));
                if (rec.getState() == AudioRecord.STATE_INITIALIZED) {
                    break;
                }
                rec.release();
                rec = null;
            } catch (Throwable t) {
                rec = null;
            }
        }
        if (rec == null) {
            FileLog.e("pengram: self-preview: AudioRecord init failed");
            notifyChanged();
            return;
        }
        recorder = rec;
        recordedRate = rate;
        final AudioRecord recFinal = rec;
        recordThread = new Thread(() -> {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final short[] buf = new short[CHUNK_SAMPLES];
            final ByteBuffer bytes = ByteBuffer.allocate(CHUNK_SAMPLES * 2);
            bytes.order(ByteOrder.LITTLE_ENDIAN);
            final long deadline = System.currentTimeMillis() + MAX_SECONDS * 1000L;
            try {
                recFinal.startRecording();
                while (!recordStop && System.currentTimeMillis() < deadline) {
                    final int n = recFinal.read(buf, 0, buf.length);
                    if (n > 0) {
                        bytes.clear();
                        bytes.asShortBuffer().put(buf, 0, n);
                        out.write(bytes.array(), 0, n * 2);
                    } else if (n < 0) {
                        break;
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final byte[] data = out.toByteArray();
            synchronized (PengramVoiceSelfPreview.class) {
                recordedPcm = data.length > 0 ? data : null;
                recordedRate = rate;
                if (recorder == recFinal) {
                    recorder = null;
                }
                recordThread = null;
                try {
                    recFinal.release();
                } catch (Throwable ignore) {
                }
            }
            notifyChanged();
        });
        recordThread.setDaemon(true);
        recordThread.setName("pengram-voice-self-preview-rec");
        recordThread.start();
        notifyChanged();
    }

    public static void playProcessed(boolean useRubberBand) {
        final byte[] pcm;
        final int rate;
        synchronized (PengramVoiceSelfPreview.class) {
            if (recorder != null || recordedPcm == null || recordedPcm.length == 0) {
                return;
            }
            pcm = recordedPcm;
            rate = recordedRate;
        }
        stopPlayback();
        playStop = false;
        playThread = new Thread(() -> {
            final byte[] out = processOffline(pcm, rate, useRubberBand);
            if (out == null || out.length == 0 || playStop) {
                return;
            }
            AudioTrack track = null;
            try {
                final int minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(rate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .build())
                        .setBufferSizeInBytes(Math.max(minBuf, rate / 2))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                player = track;
                track.play();
                int off = 0;
                while (off < out.length && !playStop) {
                    final int written = track.write(out, off, Math.min(out.length - off, rate));
                    if (written < 0) {
                        break;
                    }
                    off += written;
                }
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                try {
                    if (track != null) {
                        track.stop();
                        track.release();
                    }
                } catch (Throwable ignore) {
                }
                if (player == track) {
                    player = null;
                }
            }
        });
        playThread.setDaemon(true);
        playThread.setName("pengram-voice-self-preview-play");
        playThread.start();
    }

    public static void stopPlayback() {
        playStop = true;
        final AudioTrack track = player;
        if (track != null) {
            try {
                track.stop();
            } catch (Throwable ignore) {
            }
        }
    }

    private static int pickRecordRate() {
        final int[] rates = {48000, 44100, 16000};
        for (int rate : rates) {
            if (AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) > 0) {
                return rate;
            }
        }
        return 0;
    }

    /**
     * Офлайн-проход записи через сменщик чанками по фиксированной сетке:
     * каждый чанк — отдельный буфер с абсолютной индексацией от нуля,
     * как контракту processForSource. В конец добавлена тишина под
     * латентность стретчера, чтобы хвост записи не терялся.
     */
    private static byte[] processOffline(byte[] pcm, int rate, boolean useRubberBand) {
        if (pcm == null || pcm.length < 2 || rate <= 0) {
            return pcm;
        }
        final boolean previous = PengramConfig.getBool(PengramConfig.KEY_VOICE_RUBBER_BAND, true);
        try {
            PengramConfig.setBool(PengramConfig.KEY_VOICE_RUBBER_BAND, useRubberBand);
            PengramVoiceChanger.reset();
            final int samples = pcm.length / 2;
            final byte[] work = Arrays.copyOf(pcm, pcm.length + TAIL_SAMPLES * 2);
            for (int off = 0; off < samples + TAIL_SAMPLES; off += CHUNK_SAMPLES) {
                final int n = Math.min(CHUNK_SAMPLES, samples + TAIL_SAMPLES - off);
                final ByteBuffer chunk = ByteBuffer.allocate(n * 2);
                chunk.order(ByteOrder.LITTLE_ENDIAN);
                chunk.put(work, off * 2, n * 2);
                PengramVoiceChanger.processForSource(chunk, n * 2, rate, PengramVoiceChanger.SOURCE_VOICE);
                chunk.rewind();
                chunk.get(work, off * 2, n * 2);
            }
            PengramVoiceChanger.finishSource(PengramVoiceChanger.SOURCE_VOICE);
            return work;
        } catch (Throwable t) {
            FileLog.e(t);
            return pcm;
        } finally {
            PengramConfig.setBool(PengramConfig.KEY_VOICE_RUBBER_BAND, previous);
            PengramVoiceChanger.reset();
        }
    }
}
