package com.mythicpowers.hud;

import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;

import java.util.function.IntFunction;

/**
 * The bar above the hotbar in plain text (1.38.0; hud.style: compact or full, and for everybody who can't see the skill bar of
 * TileBar: no resource pack, Bedrock Edition, Java before 1.20). For every ability: the player's own key for it, its icon and a
 * meter of ten pipes.
 *  - Ready: the meter glows in the power's colours with a light running along it, and flashes white for a moment when
 *    the ability comes back. A ready ultimate's meter is gold.
 *  - Recharging: the meter fills up with the cooldown, its tip flickering where it charges, and the seconds left.
 *  - Locked: a chain and a grey meter of the kills so far (3/20).
 *  - A key pressed too early turns red (2.7.0).
 *  - Silenced: one red meter that drains away. Ashborn's rebirth shows at the end (lit while it is ready).
 * full also shows the power's name in its colours and every ability's name. hud.style: classic is the plain text bar
 * from before 1.38.0 (HudTask.classicBar).
 *
 * The pipes and the box line are in Minecraft's own pixel font (ascii.png), so every meter is exactly as wide as the next. 2.7.0:
 * so is what is behind a meter, whatever is written there: before, the whole bar jumped sideways with every change.
 */
final class PowerBar {

    private PowerBar() {}

    /** Pipes in a meter: each one is a tenth. */
    private static final int CELLS = 10;
    private static final String PIPE = "|";
    /** Room for the seconds behind a meter, in pixels. */
    private static final int ROOM = 38;

    private static final TextColor EMPTY = TextColor.color(0x3A3A3A);
    private static final TextColor WHITE = TextColor.color(0xFFFFFF);
    private static final TextColor BLACK = TextColor.color(0x000000);
    private static final TextColor GOLD = TextColor.color(0xFFD54A);
    private static final TextColor LOCKED = TextColor.color(0x9A9A9A);
    private static final TextColor SILENCE = TextColor.color(0xFF4D4D);

    /** Runs of the HUD task (2 ticks each) a meter flashes white when its ability is ready again. */
    private static final int FLASH = 6;

    /**
     * One player's bar.
     * @param run the HUD task's run (the bar is sent every other run, so one frame is 4 ticks)
     * @param full true = also the power's name and every ability's name
     */
    static Component render(Skills.Picture pic, long run, boolean full) {
        long frame = run / 2;
        Power power = pic.power();
        Theme t = power.theme();
        TextComponent.Builder b = Component.text();
        b.append(pic.alarm() ? Component.text("❤", frame % 2 == 0 ? SILENCE : NamedTextColor.DARK_RED) : Heads.icon(power));
        if (full) {
            b.append(Component.text(" "));
            b.append(gradient(Text.smallCaps(power.displayName()), bright(t.primary()), bright(t.accent())));
        }
        if (pic.silence() > 0) {
            // silenced: one red meter that drains away
            b.append(Component.text("   ⛔ " + Text.smallCaps("Silenced") + " ", SILENCE));
            b.append(meter(pic.silenceShare(), SILENCE));
            b.append(Component.text(" " + Text.seconds(pic.silence()), SILENCE));
            return b.build();
        }

        for (Skills.Skill s : pic.skills()) {
            boolean denied = s.denied() < Skills.DENIED * 2;
            b.append(full ? Component.text("  │  ", NamedTextColor.DARK_GRAY) : Component.text("   "));
            String name = full ? s.spec().name() + " " : "";
            switch (s.state()) {
                case LOCKED -> {
                    // a chain and how far the kills are
                    TextColor c = denied ? SILENCE : NamedTextColor.DARK_GRAY;
                    b.append(Keys.shortCombo(s.key(), c));
                    b.append(Component.text(" ⛓ " + name, c));
                    b.append(meter((double) s.kills() / s.need(), denied ? SILENCE : LOCKED));
                    b.append(padded(" " + s.kills() + "/" + s.need(), c));
                }
                case OFF -> {
                    b.append(Keys.shortCombo(s.key(), NamedTextColor.DARK_GRAY));
                    b.append(Component.text(full ? " ✖ " + name + "(off)" : " ✖", NamedTextColor.DARK_RED));
                }
                case COOLING, READY -> {
                    boolean ready = s.state() == Skills.State.READY;
                    // it just came back: it flashes white for a moment
                    boolean flash = ready && s.ready() < FLASH;
                    TextColor key = denied ? SILENCE : !ready ? NamedTextColor.GRAY : flash ? WHITE : s.ultimate() ? GOLD : NamedTextColor.YELLOW;
                    TextColor icon = denied ? SILENCE : !ready ? NamedTextColor.GRAY : flash ? WHITE : s.ultimate() ? GOLD : t.text();
                    b.append(Keys.shortCombo(s.key(), key));
                    b.append(Component.text(" "));
                    b.append(Heads.icon(power, s.slot(), icon));
                    b.append(Component.text(" " + name, ready ? t.text() : NamedTextColor.GRAY));
                    if (!ready) {
                        // recharging: the meter fills up, its tip flickering where it charges
                        b.append(denied ? meter(1 - s.share(), SILENCE) : charging(1 - s.share(), bright(t.primary()), frame));
                        b.append(padded(" " + Text.seconds(s.left()), denied ? SILENCE : NamedTextColor.GRAY));
                    } else if (s.ultimate()) {
                        // a ready ultimate: a gold meter with a quicker light
                        b.append(glowing(bright(t.accent()), GOLD, frame, 12, flash));
                        b.append(padded("", WHITE));
                    } else {
                        // (the two abilities' lights run at different times)
                        b.append(glowing(bright(t.secondary()), bright(t.primary()), frame + s.slot() * 5L, 16, flash));
                        b.append(padded("", WHITE));
                    }
                }
            }
        }

        // Ashborn's rebirth: lit while it is ready, else how long until it is
        double r = pic.rebirth();
        if (r >= 0) {
            TextColor c = r <= 0 ? t.text() : NamedTextColor.DARK_GRAY;
            b.append(full ? Component.text("  │  ", NamedTextColor.DARK_GRAY) : Component.text("   "));
            b.append(Component.text("❂", c));
            if (full) b.append(Component.text(" " + power.passive().name(), c));
            if (r > 0) {
                b.append(Component.text(" " + (r >= 60 ? (int) Math.ceil(r / 60) + "m" : Text.seconds(r)), NamedTextColor.DARK_GRAY));
            }
        }
        String note = pic.alarm() && pic.note().isEmpty() ? "Low health!" : pic.note();
        if (!note.isEmpty()) b.append(Component.text("  " + note, SILENCE));
        return b.build();
    }

    /**
     * A text and the spaces that make it ROOM pixels wide: Minecraft's space is 4 pixels wide and a bold one 5, which adds up to
     * any number from 12 on.
     */
    static Component padded(String text, TextColor colour) {
        int left = Math.max(0, ROOM - Text.width(text));
        int bold = left % 4 * 5 <= left ? left % 4 : 0;
        return Component.text(text + " ".repeat((left - bold * 5) / 4), colour)
                .append(Component.text(" ".repeat(bold)).decoration(TextDecoration.BOLD, true));
    }

    // ------------------------------------------------------------------ meters

    /** A meter of how far something is (0 to 1): `fill` up to there and dark after it, the pipe at the edge part-lit. */
    private static Component meter(double progress, TextColor fill) {
        double x = clamp(progress, 0, 1) * CELLS;
        return pipes(k -> mix(EMPTY, fill, clamp(x - k, 0, 1)));
    }

    /** A recharging meter: dimmer than a ready one, with its tip flickering where it charges. */
    private static Component charging(double progress, TextColor color, long frame) {
        double x = clamp(progress, 0, 1) * CELLS;
        int tip = Math.min(CELLS - 1, (int) x);
        TextColor fill = mix(color, BLACK, 0.35);
        boolean lit = (frame / 2) % 2 == 0;
        return pipes(k -> {
            double f = clamp(x - k, 0, 1);
            if (k == tip) return mix(EMPTY, lit ? color : fill, Math.max(0.4, f));
            return mix(EMPTY, fill, f);
        });
    }

    /**
     * A ready meter: the power's colours from one end to the other, with a light that runs along it once every `every`
     * frames (all white while it flashes).
     */
    private static Component glowing(TextColor from, TextColor to, long frame, int every, boolean flash) {
        if (flash) return pipes(k -> WHITE);
        int at = (int) (frame % every);
        return pipes(k -> {
            TextColor base = mix(from, to, (double) k / (CELLS - 1));
            int d = Math.abs(k - at);
            return d == 0 ? WHITE : d == 1 ? mix(base, WHITE, 0.5) : base;
        });
    }

    /** CELLS pipes, colour(k) each; pipes of the same colour side by side share one piece of text. */
    private static Component pipes(IntFunction<TextColor> colour) {
        TextComponent.Builder out = Component.text();
        TextColor run = null;
        int len = 0;
        for (int k = 0; k < CELLS; k++) {
            TextColor c = colour.apply(k);
            if (run != null && !c.equals(run)) {
                out.append(Component.text(PIPE.repeat(len), run));
                len = 0;
            }
            run = c;
            len++;
        }
        if (run != null) out.append(Component.text(PIPE.repeat(len), run));
        return out.build();
    }

    // ------------------------------------------------------------------ text and colours

    /** Text whose letters fade from one colour to the other. */
    private static Component gradient(String text, TextColor from, TextColor to) {
        int n = text.length();
        TextComponent.Builder g = Component.text();
        for (int i = 0; i < n; i++) {
            g.append(Component.text(String.valueOf(text.charAt(i)), mix(from, to, n <= 1 ? 0 : (double) i / (n - 1))));
        }
        return g.build();
    }

    /** a and b mixed: 0 = a, 1 = b. */
    static TextColor mix(TextColor a, TextColor b, double f) {
        double w = clamp(f, 0, 1);
        return TextColor.color(
                (int) Math.round(a.red() + (b.red() - a.red()) * w),
                (int) Math.round(a.green() + (b.green() - a.green()) * w),
                (int) Math.round(a.blue() + (b.blue() - a.blue()) * w));
    }

    /** A power's colour made light enough to read on the bar (a dark one is mixed with white, like Theme.text). */
    static TextColor bright(Color c) {
        TextColor tc = TextColor.color(c.asRGB());
        double lum = (0.299 * tc.red() + 0.587 * tc.green() + 0.114 * tc.blue()) / 255.0;
        return lum >= 0.42 ? tc : mix(tc, WHITE, 0.45);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
