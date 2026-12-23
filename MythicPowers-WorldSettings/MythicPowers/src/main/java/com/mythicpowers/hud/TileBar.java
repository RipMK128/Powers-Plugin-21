package com.mythicpowers.hud;

import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.Locale;

/**
 * The skill bar above the hotbar (2.7.0; hud.style: tiles, the default): the power's orb in a round frame, and a tile for every
 * ability with its icon at full size and the player's own key under it.
 *  - Ready: the icon and its border shine in the power's colour. An ability that is ready again flashes. A ready ultimate has a
 *    golden border with a light running around it.
 *  - Recharging: a shadow turns away like the hand of a clock, with the seconds left in the middle (tenths in the last three).
 *  - Locked: a padlock, a thin bar and the kills so far (3/20).
 *  - Cast: the tile lights up, and the ability's name is next to the bar for a moment.
 *  - A key pressed too early: that tile turns red and shakes. The rest of the bar stays where it is, always.
 *  - Silenced: every tile is struck through, with the seconds left next to the bar. Low health: the orb becomes a beating heart.
 * <p>
 * It is a line of text in the pack's font (HudFont), so only players with the resource pack on Java 1.20 or newer see it.
 * Everybody else gets PowerBar. Everything is laid out in pixels: Line writes one picture on top of the other.
 */
final class TileBar {

    private static final int TILE = 22;
    /** Where the first tile is (the orb's round frame is in front of it), and from one tile to the next. */
    private static final int FIRST = 27;
    private static final int STEP = TILE + 3;

    private static final TextColor WHITE = TextColor.color(0xFFFFFF);
    private static final TextColor GOLD = TextColor.color(0xFFD54A);
    private static final TextColor RED = TextColor.color(0xFF4545);
    private static final TextColor EMBER = TextColor.color(0xFF9A3C);
    /** The border, icon and key of an ability that recharges, and of one that is locked. */
    private static final TextColor DULL_BORDER = TextColor.color(0x6E6684);
    private static final TextColor DULL_ICON = TextColor.color(0x9A93AE);
    private static final TextColor DULL_KEY = TextColor.color(0x9C95B0);
    private static final TextColor DARK_BORDER = TextColor.color(0x433D52);
    private static final TextColor DARK_ICON = TextColor.color(0x4B455A);
    private static final TextColor KEY = TextColor.color(0xE6E1F2);
    private static final ShadowColor SHADOW = ShadowColor.shadowColor(12, 8, 18, 255);
    private static final Key MINECRAFT = Key.key("minecraft", "default");

    /** How far a tile whose key was pressed too early is moved, run by run. */
    private static final int[] SHAKE = {2, -2, 1, -1};

    /** A line that writes pictures at any place, also back over what is there already. */
    private static final class Line {
        private final TextComponent.Builder out = Component.text();
        private final StringBuilder run = new StringBuilder();
        private TextColor colour = WHITE;
        private boolean shadow;
        private int x;

        private void to(int at) {
            HudFont.move(run, at - x);
            x = at;
        }

        private void style(TextColor c, boolean shaded) {
            if (c.equals(colour) && shaded == shadow) return;
            flush();
            colour = c;
            shadow = shaded;
        }

        private void flush() {
            if (run.isEmpty()) return;
            TextComponent part = Component.text(run.toString(), colour);
            out.append(shadow ? part.shadowColor(SHADOW) : part);
            run.setLength(0);
        }

        /** One picture with its left edge at this place. */
        void put(HudFont.Sheet sheet, int picture, int at, TextColor c) {
            put(sheet.letter(picture), sheet.w(), at, c);
        }

        void put(char letter, int width, int at, TextColor c) {
            to(at);
            style(c, false);
            run.append(letter);
            x += width + 1;
        }

        /** Words in the tiny letters. */
        void words(String text, int at, TextColor c) {
            to(at);
            style(c, true);
            run.append(text);
            x += HudFont.keyWidth(text);
        }

        /**
         * A key the player can change in their own game's settings, with its middle at this place, and what is written before and
         * after it. Only their game knows what it is called ("F", "Button 4"), so nobody here knows how wide it is: it is written
         * three times, first and last in letters that can't be seen and go back (HudFont.LEFT, REST). So it moves nothing else.
         */
        void own(String keybind, String before, String after, int middle, TextColor c) {
            to(middle);
            style(c, true);
            flush();
            out.append(Component.keybind(keybind).font(HudFont.LEFT));
            HudFont.move(run, -HudFont.keyWidth(before));
            run.append(before);
            flush();
            out.append(Component.keybind(keybind, c).shadowColor(SHADOW));
            run.append(after);
            HudFont.move(run, -HudFont.keyWidth(after));
            flush();
            out.append(Component.keybind(keybind).font(HudFont.REST));
        }

        /** Words in Minecraft's own letters. */
        void plain(String text, int at, TextColor c) {
            to(at);
            flush();
            out.append(Component.text(text, c).font(MINECRAFT).shadowColor(SHADOW));
            x += Text.width(text);
        }

        /** The finished line, this many pixels wide (the game puts its middle in the middle of the screen). */
        Component end(int width) {
            to(width);
            flush();
            return out.font(HudFont.FONT).decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false)
                    .shadowColor(ShadowColor.none()).build();
        }
    }

    /**
     * The bar.
     * @param run  the HUD task's run (2 ticks each)
     * @param keys   false = without the keys under the tiles (/power hud keys)
     * @param named  false = keys have the names they usually have (Clients.shortKeys)
     */
    static Component render(Skills.Picture pic, long run, boolean keys, boolean named) {
        Power power = pic.power();
        Theme t = power.theme();
        TextColor main = PowerBar.bright(t.primary());
        TextColor light = PowerBar.bright(t.accent());
        Line line = new Line();
        boolean beat = run / 4 % 2 == 0;
        int width = FIRST + STEP * pic.skills().length - 3;

        // the orb, or a beating heart at low health
        if (pic.alarm()) line.put(HudFont.GLOW, HudFont.ROUND_GLOW, -4, beat ? RED : TextColor.color(0x9A2424));
        line.put(HudFont.TILES, HudFont.ROUND, 0, WHITE);
        char orb = pic.alarm() ? Heads.heart() : Heads.letter(power);
        if (orb != 0) line.put(orb, HudFont.ICON_WIDTH, 3, pic.alarm() ? beat ? RED : TextColor.color(0xB02A2A) : WHITE);
        // 2.8.0: while something is still locked the ring is a meter: it fills up to the next unlock
        double next = pic.alarm() || pic.silence() > 0 ? -1 : unlock(pic.skills());
        line.put(HudFont.TILES, HudFont.RING, 0, pic.alarm() ? RED : pic.silence() > 0 || next >= 0 ? DULL_BORDER : main);
        if (next > 0) line.put(HudFont.TURN, Math.max(1, (int) (16 * next)) - 1, 0, main);
        if (pic.streak() >= 3) {
            under(line, "\u25B2" + pic.streak(), 0, EMBER);
        } else if (pic.rebirth() >= 0) {
            under(line, pic.rebirth() <= 0 ? "\u25B2" : pic.rebirth() >= 60 ? (int) Math.ceil(pic.rebirth() / 60) + "M"
                    : (int) Math.ceil(pic.rebirth()) + "S", 0, pic.rebirth() <= 0 ? EMBER : DULL_KEY);
        }

        for (Skills.Skill s : pic.skills()) {
            int home = FIRST + STEP * (s.slot() - 1);
            boolean denied = s.denied() < Skills.DENIED;
            int at = home + (s.denied() < SHAKE.length ? SHAKE[(int) s.denied()] : 0);
            tile(line, pic, s, at, denied, main, light, run);
            if (keys) label(line, s, home, denied, pic.silence() > 0, named);
        }

        String note = pic.silence() > 0 ? "Silenced " + Text.seconds(pic.silence()) : pic.alarm() && pic.note().isEmpty() ? "Low health!" : pic.note();
        if (!note.isEmpty()) {
            line.plain(note, width + 6, RED);
        } else {
            // what was cast just now, and what it has done so far (2.8.0)
            Skills.Skill last = null;
            for (Skills.Skill s : pic.skills()) {
                boolean counts = s.dealt() >= 0.05 && s.hit() < Skills.COUNTED;
                if (s.cast() >= Skills.NAMED && !counts) continue;
                if (last == null || Math.min(s.cast(), s.hit()) < Math.min(last.cast(), last.hit())) last = s;
            }
            if (last != null) {
                String name = last.spec().name();
                line.plain(name, width + 6, last.cast() < 2 ? WHITE : light);
                if (last.dealt() >= 0.05 && last.hit() < Skills.COUNTED) {
                    line.plain("-" + Text.num(Math.round(last.dealt() * 5) / 10.0) + "\u2764", width + 6 + Text.width(name) + 5, last.hit() < 2 ? WHITE : RED);
                }
            }
        }
        return line.end(width);
    }

    /** How far the player is on their way to the next ability that is locked, 0 to 1, or -1 if none is. */
    private static double unlock(Skills.Skill[] skills) {
        int from = 0, to = Integer.MAX_VALUE, kills = 0;
        for (Skills.Skill s : skills) {
            kills = s.kills();
            if (s.need() <= kills) from = Math.max(from, s.need());
            else to = Math.min(to, s.need());
        }
        return to == Integer.MAX_VALUE ? -1 : (kills - from) / (double) Math.max(1, to - from);
    }

    /** One tile. */
    private static void tile(Line line, Skills.Picture pic, Skills.Skill s, int at, boolean denied, TextColor main, TextColor light, long run) {
        boolean silenced = pic.silence() > 0;
        boolean shines = s.state() == Skills.State.READY && !silenced;
        boolean golden = shines && s.ultimate();
        TextColor border = denied ? RED : switch (s.state()) {
            case READY -> silenced ? DULL_BORDER : golden ? GOLD : main;
            // (it warms up in the last three seconds)
            case COOLING -> s.left() <= 3 && !silenced ? PowerBar.mix(DULL_BORDER, main, 0.7) : DULL_BORDER;
            default -> DARK_BORDER;
        };
        if (golden) line.put(HudFont.GLOW, run / 10 % 2 == 0 ? 0 : 1, at - 4, PowerBar.mix(GOLD, light, 0.25));
        else if (pic.alarm()) line.put(HudFont.GLOW, 0, at - 4, TextColor.color(0xA02020));
        line.put(HudFont.TILES, HudFont.PLATE, at, WHITE);

        char icon = Heads.letter(pic.power(), s.slot());
        if (icon != 0) {
            line.put(icon, HudFont.ICON_WIDTH, at + 3, shines ? golden ? light : PowerBar.bright(pic.power().theme().primary())
                    : s.state() == Skills.State.COOLING || s.state() == Skills.State.READY ? DULL_ICON : DARK_ICON);
        }
        switch (s.state()) {
            case COOLING -> line.put(HudFont.SWEEP, (int) Math.ceil(s.share() * HudFont.SWEEP.count()) - 1, at + 2, WHITE);
            case LOCKED -> line.put(HudFont.METER, (int) ((HudFont.METER.count() - 1L) * s.kills() / Math.max(1, s.need())), at + 2, main);
            default -> { }
        }
        if (shines && s.ready() < 6) line.put(HudFont.TILES, HudFont.FLASH + (int) s.ready() / 2, at, WHITE);
        else if (s.state() == Skills.State.COOLING && s.cast() < 4) line.put(HudFont.TILES, HudFont.FLASH + 1 + (int) s.cast() / 2, at, light);
        line.put(HudFont.TILES, HudFont.BORDER, at, border);
        // a light runs around a ready ultimate once every five seconds
        long lap = run / 2 % 25;
        if (golden && !denied && lap < 10) line.put(HudFont.TILES, HudFont.LIGHT + (int) lap * 2, at, WHITE);

        // cast at nobody: a cross for a moment, then the seconds
        boolean missed = denied && s.state() == Skills.State.COOLING && s.cast() < Skills.DENIED;
        switch (s.state()) {
            case COOLING -> {
                if (missed) line.put(HudFont.MARKS, HudFont.CROSS, at + 5, RED);
                else seconds(line, s.left(), at);
            }
            case LOCKED -> line.put(HudFont.MARKS, HudFont.LOCK, at + 5, denied ? RED : WHITE);
            default -> { }
        }
        if (silenced && s.state() != Skills.State.LOCKED || s.state() == Skills.State.OFF) {
            line.put(HudFont.TILES, HudFont.SLASH, at, RED);
        }
    }

    /** The seconds left, in the middle of a tile: 142, 23, 5, and tenths in the last three seconds (2.4). */
    private static void seconds(Line line, double left, int tile) {
        if (left < 3) {
            int tenths = Math.max(1, (int) Math.ceil(left * 10));
            if (tenths < 30) {
                line.put(HudFont.DIGITS, tenths / 10, tile + 3, WHITE);
                line.put(HudFont.POINT, 0, tile + 9, WHITE);
                line.put(HudFont.DIGITS, tenths % 10, tile + 12, WHITE);
                return;
            }
        }
        String n = String.valueOf(Math.min(999, (int) Math.ceil(left)));
        // (two digits next to each other share their dark edge)
        int x = tile + (TILE - (6 * n.length() + 1)) / 2;
        for (int i = 0; i < n.length(); i++) line.put(HudFont.DIGITS, n.charAt(i) - '0', x + 6 * i, WHITE);
    }

    /** What is under a tile: its key, or the kills so far while it is locked. */
    private static void label(Line line, Skills.Skill s, int tile, boolean denied, boolean silenced, boolean named) {
        if (s.state() == Skills.State.LOCKED) {
            under(line, s.kills() + "/" + s.need(), tile, denied ? RED : DULL_KEY);
            return;
        }
        TextColor c = denied ? RED : silenced ? DULL_KEY : s.state() == Skills.State.READY ? s.ultimate() ? GOLD : KEY : DULL_KEY;
        KeyName key = KeyName.of(s.key());
        if (key.own() == null || !named) {
            under(line, key.usual(), tile, c);
            return;
        }
        line.own(key.own(), key.before(), key.after(), left(key.usual(), tile) + key.middle(), c);
    }

    /**
     * What a key is called in the tiny letters.
     * @param own    the key as the player's own game calls it (a keybind), or null if it has no name of its own
     * @param before what is written before that, and
     * @param after  after it
     * @param usual  all of it, with the name the key has for most people
     * @param middle how far the middle of the key's name is from where all of it begins, with that usual name
     */
    record KeyName(String own, String before, String after, String usual, int middle) {

        static KeyName of(Combo combo) {
            String before = combo.sneak() ? "\u21E7" : combo.sprint() ? "\u2303" : "";
            String after = combo.taps() > 1 ? "\u00D7" + combo.taps() : "";
            String own = null;
            String key;
            switch (combo.key()) {
                case SWAP -> { own = "key.swapOffhand"; key = "F"; }
                case DROP -> { own = "key.drop"; key = "Q"; }
                case FORWARD -> { own = "key.forward"; key = "W"; }
                case BACK -> { own = "key.back"; key = "S"; }
                case LEFT -> { own = "key.left"; key = "A"; }
                case RIGHT -> { own = "key.right"; key = "D"; }
                case HOTBAR -> { own = "key.hotbar." + combo.hotbar(); key = String.valueOf(combo.hotbar()); }
                case ATTACK -> key = "\u25A4";
                case USE -> key = "\u25A5";
                case JUMP -> key = "\u2423";
                case SPRINT -> key = "\u2303";
                case SCROLL_UP -> key = "\u2191";
                case SCROLL_DOWN -> key = "\u2193";
                case SNEAK -> {
                    key = "\u21E7".repeat(Math.max(1, combo.taps()));
                    after = "";
                }
                case SNEAK_HOLD -> key = "\u21E71S";
                default -> key = "-";
            }
            return new KeyName(own, before, after, before + key + after, HudFont.keyWidth(before) + HudFont.keyWidth(key) / 2);
        }
    }

    /** A few tiny letters in the middle under a tile. */
    private static void under(Line line, String text, int tile, TextColor c) {
        String words = text.toUpperCase(Locale.ROOT);
        line.words(words, left(words, tile), c);
    }

    /** Where words begin that are in the middle under a tile. */
    private static int left(String words, int tile) {
        return tile + (TILE - HudFont.keyWidth(words) + 1) / 2;
    }
}
