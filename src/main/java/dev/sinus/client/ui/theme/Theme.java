package dev.sinus.client.ui.theme;

import dev.sinus.client.render.ColorUtil;
import dev.sinus.client.render.Easing;

/** Unveraenderliche Farb- und Formdefinition. Alle Farben sind ARGB. */
public record Theme(
        String name,
        int background,
        int backgroundAlt,
        int panel,
        int hover,
        int border,
        int accent,
        int textPrimary,
        int textSecondary,
        int textOnAccent,
        int shadow,
        float cornerRadius,
        float borderWidth
) {

    /** Standard: tiefes Schwarz, weisse Akzente. */
    public static final Theme DARK = new Theme(
            "Sinus Dark",
            0xE60D0D0D,
            0xE6141414,
            0xFF141414,
            0x1AFFFFFF,
            0x33FFFFFF,
            0xFFFFFFFF,
            0xFFFFFFFF,
            0xFFA0A0A0,
            0xFF0D0D0D,
            0x66000000,
            10f,
            1f
    );

    /** Invertierte Variante (weisse Flaechen, schwarze Akzente). */
    public static final Theme LIGHT = new Theme(
            "Sinus Light",
            0xF2F2F2F2,
            0xF2E8E8E8,
            0xFFFFFFFF,
            0x1A000000,
            0x33000000,
            0xFF0D0D0D,
            0xFF0D0D0D,
            0xFF5F5F5F,
            0xFFFFFFFF,
            0x33000000,
            10f,
            1f
    );

    /** Interpoliert alle Farben und Masse; der Name stammt vom Zieltheme. */
    public static Theme lerp(Theme from, Theme to, float t) {
        return new Theme(
                to.name,
                ColorUtil.lerp(from.background, to.background, t),
                ColorUtil.lerp(from.backgroundAlt, to.backgroundAlt, t),
                ColorUtil.lerp(from.panel, to.panel, t),
                ColorUtil.lerp(from.hover, to.hover, t),
                ColorUtil.lerp(from.border, to.border, t),
                ColorUtil.lerp(from.accent, to.accent, t),
                ColorUtil.lerp(from.textPrimary, to.textPrimary, t),
                ColorUtil.lerp(from.textSecondary, to.textSecondary, t),
                ColorUtil.lerp(from.textOnAccent, to.textOnAccent, t),
                ColorUtil.lerp(from.shadow, to.shadow, t),
                Easing.lerp(from.cornerRadius, to.cornerRadius, t),
                Easing.lerp(from.borderWidth, to.borderWidth, t)
        );
    }
}
