package org.telegram.messenger;

/** Pure timing decisions for synced lyrics; no player or Android dependency. */
public final class PengramLyricsTiming {
    private PengramLyricsTiming() {}

    /** Map track time onto the original LRC clock. Stretching is the drift
     * factory: when the timestamps already belong to this recording, any
     * ratio != 1 is metadata noise and the highlight walks away from the
     * voice progressively, ahead or behind depending on the sign. So we
     * only remap when a declared [length:] disagrees with the file by a
     * sane proportional amount (2%..25%) — plausibly the same recording
     * trimmed proportionally. Without a declared length we never guess
     * from the last timed syllable: an outro or an incomplete transcript
     * makes that guess stretch matching timestamps into drift. A constant
     * mismatch remains fixable with the per-track offset.
     * lastTimedMs is retained for call-site compatibility; intentionally unused. */
    public static float scale(boolean enabled, boolean timed, long trackMs,
                              long declaredMs, long lastTimedMs) {
        if (!enabled || !timed || trackMs <= 30000) return 1f;
        if (declaredMs <= 30000) return 1f;
        final float ratio = trackMs / (float) declaredMs;
        if (ratio < 0.8f || ratio > 1.25f || Math.abs(ratio - 1f) < 0.02f) {
            return 1f;
        }
        return ratio;
    }

    /** Telegram reports music progress every 17 ms. Merely stopping our own
     * interpolation would still look smooth; the off mode must visibly hold
     * each highlight frame until the next half-second step. */
    public static long sample(long playerMs, boolean smooth, boolean timed) {
        return !smooth && timed && playerMs > 0 ? playerMs / 500 * 500 : playerMs;
    }

    /** With smoothing disabled, the timestamp never advances between player
     * progress events. With it enabled, interpolate at the actual playback rate. */
    public static long position(long sampleMs, long sampledAtMs, long nowMs,
                                boolean smooth, boolean playing, float speed) {
        if (!smooth || !playing || sampledAtMs <= 0 || nowMs <= sampledAtMs) return sampleMs;
        final long elapsed = nowMs - sampledAtMs;
        if (elapsed >= 3000) return sampleMs; // stale / suspended player
        final float safeSpeed = !Float.isNaN(speed) && !Float.isInfinite(speed) && speed > 0 && speed <= 4 ? speed : 1f;
        return sampleMs + (long) (elapsed * safeSpeed);
    }

    public static float seekFraction(long lyricTimeMs, float scale, long trackMs) {
        if (trackMs <= 0) return 0;
        final float value = lyricTimeMs * scale / trackMs;
        return Math.max(0, Math.min(1, value));
    }
}
