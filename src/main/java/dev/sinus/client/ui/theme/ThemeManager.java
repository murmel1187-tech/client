package dev.sinus.client.ui.theme;

import dev.sinus.client.render.Easing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Verwaltet das aktive Theme und blendet beim Wechsel weich (250 ms) zwischen zwei Themes.
 */
public final class ThemeManager {

    private static final long TRANSITION_NANOS = 250_000_000L;
    private static final ThemeManager INSTANCE = new ThemeManager();

    public static ThemeManager get() {
        return INSTANCE;
    }

    private final Map<String, Theme> themes = new LinkedHashMap<>();
    private Theme from;
    private Theme target;
    private long transitionStart;

    private ThemeManager() {
        register(Theme.DARK);
        register(Theme.LIGHT);
        this.from = Theme.DARK;
        this.target = Theme.DARK;
    }

    public synchronized void register(Theme theme) {
        themes.put(theme.name(), theme);
    }

    public synchronized List<String> themeNames() {
        return new ArrayList<>(themes.keySet());
    }

    /** Startet einen animierten Wechsel. Gibt false zurueck, wenn der Name unbekannt ist. */
    public synchronized boolean setTheme(String name) {
        Theme next = themes.get(name);
        if (next == null) {
            return false;
        }
        if (next.equals(target)) {
            return true;
        }
        from = current();
        target = next;
        transitionStart = System.nanoTime();
        return true;
    }

    /** Das Ziel-Theme (ohne Animation), z. B. zum Speichern in der Config. */
    public synchronized Theme targetTheme() {
        return target;
    }

    /** Das aktuell sichtbare (ggf. gerade interpolierte) Theme. */
    public synchronized Theme current() {
        if (from == target) {
            return target;
        }
        float progress = (System.nanoTime() - transitionStart) / (float) TRANSITION_NANOS;
        if (progress >= 1f) {
            from = target;
            return target;
        }
        return Theme.lerp(from, target, Easing.easeInOutCubic(progress));
    }
}
