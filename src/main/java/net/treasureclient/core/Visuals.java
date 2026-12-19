package net.treasureclient.core;

/**
 * Shared helpers for the Visuals tab (Treasure Client 1.7): the colour picker's Rainbow and
 * custom colours. The same choices as the browser client: a preset name, "rainbow" or "#rrggbb".
 */
public final class Visuals {
    private Visuals() {}

    /** A bright colour (0xRRGGBB) at a point on the colour wheel (0..360 degrees). */
    public static int hue(float deg, float sat) {
        float h = ((deg % 360f) + 360f) % 360f / 60f;
        int i = (int) h;
        float f = h - i, v = 1f, p = v * (1f - sat), q = v * (1f - sat * f), t = v * (1f - sat * (1f - f));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    /** The Rainbow colour right now: a full turn of the colour wheel every periodMs milliseconds. */
    public static int rainbow(long periodMs) {
        return hue((System.currentTimeMillis() % periodMs) * 360f / periodMs, 0.8f);
    }

    /** A custom colour from the picker's two bars: hue 0..360, shade 0..100 (0 black, 50 the pure colour, 100 white). */
    public static int custom(int hueDeg, int shade) {
        int c = hue(hueDeg, 0.85f);
        float s = Math.max(0, Math.min(100, shade)) / 100f;
        int to = s < 0.5f ? 0x000000 : 0xFFFFFF;
        float u = s < 0.5f ? 1f - s * 2f : (s - 0.5f) * 2f;
        int r = lerp(c >> 16 & 255, to >> 16 & 255, u), g = lerp(c >> 8 & 255, to >> 8 & 255, u), b = lerp(c & 255, to & 255, u);
        return r << 16 | g << 8 | b;
    }

    public static String hex(int rgb) {
        return String.format("#%06x", rgb & 0xFFFFFF);
    }

    /** "#rrggbb" to 0xRRGGBB, or -1 if it isn't one. */
    public static int parse(String v) {
        if (v == null || v.length() != 7 || v.charAt(0) != '#') return -1;
        try {
            return Integer.parseInt(v.substring(1), 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int lerp(int a, int b, float u) {
        return Math.round(a + (b - a) * u);
    }
}
