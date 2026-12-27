// [Pengram] One reader of the tgcalls incoming-audio capture, fanning every
// per-participant PCM chunk out to all consumers (live captions, call
// recorder). NativeInstance.readIncomingAudio() drains the native buffer, so
// it can have only one reader; before this tap, each feature would have
// stolen chunks from the other.
package org.telegram.ui.Dictation;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.voip.NativeInstance;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

public final class PengramCallAudioTap {

    public interface Listener {
        /** Tap thread: one participant's PCM16 slice (16 kHz mono) of {@code data}. */
        void onAudioChunk(int ssrc, byte[] data, int offset, int length);

        /** Tap thread: once per poll cycle (~60 ms), even without audio. */
        void onTick(long nowMs);
    }

    private static final int POLL_MS = 60;
    private static final Object LOCK = new Object();
    private static final ArrayList<Listener> listeners = new ArrayList<>();
    private static Thread thread;
    private static int generation;

    private PengramCallAudioTap() {
    }

    public static void acquire(Listener listener) {
        if (listener == null) {
            return;
        }
        synchronized (LOCK) {
            if (listeners.contains(listener)) {
                return;
            }
            listeners.add(listener);
            if (thread == null) {
                final int gen = ++generation;
                try {
                    NativeInstance.setIncomingAudioCapture(true);
                } catch (Throwable ignore) {
                }
                thread = new Thread(() -> runLoop(gen), "PengramCallAudioTap");
                thread.start();
            }
        }
    }

    public static void release(Listener listener) {
        final Thread t;
        synchronized (LOCK) {
            listeners.remove(listener);
            if (!listeners.isEmpty()) {
                return;
            }
            t = thread;
            thread = null;
            generation++;
        }
        if (t != null) {
            t.interrupt();
        }
    }

    private static void runLoop(int gen) {
        try {
            DictationAsr.pinToFastCores();
        } catch (Throwable ignore) {
        }
        try {
            while (gen == generation && !Thread.currentThread().isInterrupted()) {
                ArrayList<Listener> snapshot;
                synchronized (LOCK) {
                    snapshot = new ArrayList<>(listeners);
                }
                final long now = System.currentTimeMillis();
                byte[] data = null;
                try {
                    data = NativeInstance.readIncomingAudio();
                } catch (Throwable e) {
                    FileLog.e("PengramCallAudioTap read", e);
                }
                if (data != null && !snapshot.isEmpty()) {
                    final ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
                    while (b.remaining() >= 8) {
                        final int ssrc = b.getInt();
                        final int length = b.getInt() * 2;
                        final int offset = b.position();
                        if (length > b.remaining()) {
                            break;
                        }
                        b.position(offset + length);
                        for (Listener l : snapshot) {
                            try {
                                l.onAudioChunk(ssrc, data, offset, length);
                            } catch (Throwable e) {
                                FileLog.e("PengramCallAudioTap listener", e);
                            }
                        }
                    }
                }
                for (Listener l : snapshot) {
                    try {
                        l.onTick(now);
                    } catch (Throwable e) {
                        FileLog.e("PengramCallAudioTap tick", e);
                    }
                }
                try {
                    Thread.sleep(POLL_MS);
                } catch (InterruptedException e) {
                    break;
                }
            }
        } catch (Throwable e) {
            FileLog.e("PengramCallAudioTap", e);
        } finally {
            synchronized (LOCK) {
                if (listeners.isEmpty()) {
                    try {
                        NativeInstance.setIncomingAudioCapture(false);
                    } catch (Throwable ignore) {
                    }
                }
            }
        }
    }
}
