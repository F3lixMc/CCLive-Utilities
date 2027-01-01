package net.felix.utilities.Overall.ui;

/**
 * Shared colors and metrics for the flat dark UI kit.
 */
public final class UiTheme {

    public static final int BACKDROP = 0x90000000;
    public static final int PANEL = 0xF0141519;
    public static final int SURFACE = 0xFF1C1E24;
    public static final int SURFACE_HOVER = 0xFF262932;
    public static final int BORDER = 0xFF2E323C;
    public static final int TEXT = 0xFFE8EAED;
    public static final int TEXT_MUTED = 0xFF9AA0AC;
    public static final int ACCENT = 0xFF4C8DFF;
    public static final int ACCENT_HOVER = 0xFF6BA2FF;
    public static final int DANGER = 0xFFE5534B;
    public static final int SUCCESS = 0xFF3FB950;

    public static final int PADDING = 8;
    public static final int GAP = 4;
    public static final int ROW = 22;
    public static final int BUTTON_HEIGHT = 20;

    private UiTheme() {
    }

    /**
     * Linearly interpolates two ARGB colors. {@code t} is clamped to [0, 1].
     */
    public static int lerpColor(int a, int b, float t) {
        float clamped = clamp01(t);
        int aA = (a >>> 24) & 0xFF;
        int aR = (a >>> 16) & 0xFF;
        int aG = (a >>> 8) & 0xFF;
        int aB = a & 0xFF;
        int bA = (b >>> 24) & 0xFF;
        int bR = (b >>> 16) & 0xFF;
        int bG = (b >>> 8) & 0xFF;
        int bB = b & 0xFF;
        int outA = Math.round(aA + (bA - aA) * clamped);
        int outR = Math.round(aR + (bR - aR) * clamped);
        int outG = Math.round(aG + (bG - aG) * clamped);
        int outB = Math.round(aB + (bB - aB) * clamped);
        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }

    /**
     * Returns eased progress in [0, 1] from elapsed milliseconds. The result is frame-rate
     * independent because it is driven by elapsed time, not by frame count.
     */
    public static float easeOutCubic(long elapsedMs, int durationMs) {
        if (durationMs <= 0) {
            return 1.0f;
        }
        float t = clamp01(elapsedMs / (float) durationMs);
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    private static float clamp01(float value) {
        if (value <= 0.0f) {
            return 0.0f;
        }
        if (value >= 1.0f) {
            return 1.0f;
        }
        return value;
    }
}
