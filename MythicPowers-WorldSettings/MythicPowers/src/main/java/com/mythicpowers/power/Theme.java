package com.mythicpowers.power;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;

import java.util.concurrent.ThreadLocalRandom;

/** The visual + audio identity of a power. */
public final class Theme {

    public enum Mode {
        /** Fixed colours. */
        NORMAL,
        /** Every particle picks a random vivid colour. */
        CHAOTIC,
        /** Colours smoothly cycle through the rainbow. */
        SPECTRUM
    }

    private final Color primary;
    private final Color secondary;
    private final Color accent;
    private final Material core;
    private final Material shard;
    private final String runes;
    private final Sound cast;
    private final Sound impact;
    private final Mode mode;
    private final TextColor text;

    public Theme(int primary, int secondary, int accent, Material core, Material shard, String runes,
                 Sound cast, Sound impact, Mode mode) {
        this.primary = Color.fromRGB(primary);
        this.secondary = Color.fromRGB(secondary);
        this.accent = Color.fromRGB(accent);
        this.core = core;
        this.shard = shard;
        this.runes = runes;
        this.cast = cast;
        this.impact = impact;
        this.mode = mode;
        this.text = TextColor.color(readable(primary));
    }

    public static Theme of(int primary, int secondary, int accent, Material core, Material shard, String runes,
                           Sound cast, Sound impact) {
        return new Theme(primary, secondary, accent, core, shard, runes, cast, impact, Mode.NORMAL);
    }

    public Color primary() { return mode == Mode.NORMAL ? primary : dynamic(0f); }
    public Color secondary() { return mode == Mode.NORMAL ? secondary : dynamic(0.33f); }
    public Color accent() { return mode == Mode.NORMAL ? accent : dynamic(0.66f); }

    public Color rawPrimary() { return primary; }
    public Material core() { return core; }
    public Material shard() { return shard; }
    public Sound cast() { return cast; }
    public Sound impact() { return impact; }
    public Mode mode() { return mode; }

    /** Text colour that is always readable on dark backgrounds. */
    public TextColor text() { return text; }

    public String rune(int i) {
        int idx = Math.floorMod(i, runes.length());
        return String.valueOf(runes.charAt(idx));
    }

    private Color dynamic(float offset) {
        if (mode == Mode.CHAOTIC) {
            return hsv(ThreadLocalRandom.current().nextFloat(), 0.9f, 1f);
        }
        float h = (System.currentTimeMillis() % 3000L) / 3000f + offset;
        return hsv(h, 0.75f, 1f);
    }

    public static Color hsv(float h, float s, float v) {
        h = ((h % 1f) + 1f) % 1f;
        float c = v * s;
        float x = c * (1f - Math.abs((h * 6f) % 2f - 1f));
        float m = v - c;
        int seg = (int) (h * 6f);
        float r, g, b;
        if (seg == 0) { r = c; g = x; b = 0; }
        else if (seg == 1) { r = x; g = c; b = 0; }
        else if (seg == 2) { r = 0; g = c; b = x; }
        else if (seg == 3) { r = 0; g = x; b = c; }
        else if (seg == 4) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return Color.fromRGB(
                clamp255((r + m) * 255f),
                clamp255((g + m) * 255f),
                clamp255((b + m) * 255f));
    }

    private static int clamp255(float f) {
        return Math.max(0, Math.min(255, Math.round(f)));
    }

    private static int readable(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        if (lum >= 0.42) return rgb;
        double mix = 0.45;
        r = (int) (r + (255 - r) * mix);
        g = (int) (g + (255 - g) * mix);
        b = (int) (b + (255 - b) * mix);
        return (r << 16) | (g << 8) | b;
    }
}
