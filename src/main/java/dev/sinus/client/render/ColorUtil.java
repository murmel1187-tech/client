package dev.sinus.client.render;

import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NanoVG;

/** Alle Farben im Client sind ARGB-Ints (0xAARRGGBB). */
public final class ColorUtil {

    private ColorUtil() {
    }

    public static int alpha(int argb) {
        return argb >>> 24;
    }

    public static int red(int argb) {
        return (argb >> 16) & 0xFF;
    }

    public static int green(int argb) {
        return (argb >> 8) & 0xFF;
    }

    public static int blue(int argb) {
        return argb & 0xFF;
    }

    public static int argb(int a, int r, int g, int b) {
        return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
    }

    /** Ersetzt den Alpha-Kanal (0..1). */
    public static int withAlpha(int argb, float alpha) {
        return argb(Math.round(Easing.clamp01(alpha) * 255f), red(argb), green(argb), blue(argb));
    }

    /** Multipliziert den vorhandenen Alpha-Kanal, z. B. fuer Fade-Animationen. */
    public static int multiplyAlpha(int argb, float factor) {
        return argb(Math.round(alpha(argb) * Easing.clamp01(factor)), red(argb), green(argb), blue(argb));
    }

    public static int lerp(int from, int to, float t) {
        t = Easing.clamp01(t);
        return argb(
                Math.round(Easing.lerp(alpha(from), alpha(to), t)),
                Math.round(Easing.lerp(red(from), red(to), t)),
                Math.round(Easing.lerp(green(from), green(to), t)),
                Math.round(Easing.lerp(blue(from), blue(to), t))
        );
    }

    /** Schreibt die Farbe in einen (wiederverwendbaren) NVGColor-Puffer. */
    public static NVGColor toNvg(int argb, NVGColor out) {
        return NanoVG.nvgRGBA((byte) red(argb), (byte) green(argb), (byte) blue(argb), (byte) alpha(argb), out);
    }
}
