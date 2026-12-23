package com.mythicpowers.hud;

import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Power;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What a menu looks like for players with the resource pack (2.7.0, hud.menus): a dark panel with a place for every button and
 * lines in the menu's colour, like the skill bar. The panel is part of the menu's title: two pictures in the pack's font
 * (HudFont), as big as the whole menu. The game draws the title first and everything else on top of it.
 */
public final class MenuLook {

    /** The buttons of the /power screen that its pictures are made for: the orb, what is left and right of it, and the abilities. */
    public static final int ORB = 4, LEFT = 2, RIGHT = 6;
    public static final int[] ABILITIES = {19, 22, 25};

    /**
     * An ability on the /power screen.
     * @param name  what it is called
     * @param kills how many kills it takes, 0 if the player has them
     */
    public record Card(String name, boolean ultimate, Combo key, int kills) {}

    private MenuLook() {}

    /** Where the game begins to write a menu's title, seen from the menu's left edge. */
    private static final int TITLE = 8;
    private static final ShadowColor SHADOW = ShadowColor.shadowColor(8, 6, 13, 255);

    /**
     * The title of a menu with six rows, with the panel behind it.
     * @param colour of the lines, and of the title where it has none of its own
     */
    public static Component title(Component title, TextColor colour) {
        int back = HudFont.MENU.w() + 1;
        StringBuilder panel = new StringBuilder();
        HudFont.move(panel, -TITLE);
        panel.append(HudFont.MENU.letter(0));
        HudFont.move(panel, -back);
        StringBuilder lines = new StringBuilder().append(HudFont.MENU_LINES.letter(0));
        HudFont.move(lines, TITLE - back);
        return Component.text()
                .append(Component.text().font(HudFont.FONT).shadowColor(ShadowColor.none())
                        .append(Component.text(panel.toString(), NamedTextColor.WHITE))
                        .append(Component.text(lines.toString(), colour)))
                .append(title.color(colour).shadowColor(SHADOW)).build();
    }

    // ------------------------------------------------------------------ the /power screen (2.8.0)

    private static final TextColor GOLD = TextColor.color(0xFFD54A);
    private static final TextColor PALE = TextColor.color(0xD9D2EC);
    private static final TextColor DULL = TextColor.color(0x8A82A2);
    private static final TextColor CHAINS = TextColor.color(0xB9B1CC);
    /** Where a word on a card has to end at the latest, from its beginning. */
    private static final int ROOM = 46;

    /** Writes pictures and tiny letters at any place on a menu. */
    private static final class Page {
        private final TextComponent.Builder out = Component.text().font(HudFont.FONT).shadowColor(ShadowColor.none());
        private int x = TITLE;

        private String to(int at) {
            StringBuilder b = new StringBuilder();
            HudFont.move(b, at - x);
            x = at;
            return b.toString();
        }

        void put(char picture, int width, int at, TextColor c) {
            String way = to(at);
            out.append(Component.text(way + picture, c));
            x += width + 1;
        }

        void put(HudFont.Sheet sheet, int picture, int at, TextColor c) {
            put(sheet.letter(picture), sheet.w(), at, c);
        }

        /** Tiny letters with their middle at this place, y pixels under the menu's top (one of HudFont.ROWS). */
        void words(String text, int middle, int y, TextColor c) {
            String words = tiny(text);
            String way = to(middle - (wide(words) - 1) / 2);
            out.append(Component.text(way + words, c).font(HudFont.row(y)).shadowColor(SHADOW));
            x += wide(words);
        }

        /** A key, as the player's own game calls it (see TileBar.Line.own). */
        void key(TileBar.KeyName key, int middle, int y, TextColor c, boolean named) {
            if (key.own() == null || !named) {
                words(key.usual(), middle, y, c);
                return;
            }
            int at = middle - (HudFont.keyWidth(key.usual()) - 1) / 2 + key.middle();
            out.append(Component.text(to(at)));
            out.append(Component.keybind(key.own()).font(HudFont.LEFT));
            StringBuilder before = new StringBuilder(), after = new StringBuilder(key.after());
            HudFont.move(before, -HudFont.keyWidth(key.before()));
            HudFont.move(after, -HudFont.keyWidth(key.after()));
            out.append(Component.text(before + key.before(), c).font(HudFont.row(y)).shadowColor(SHADOW));
            out.append(Component.keybind(key.own(), c).font(HudFont.row(y)).shadowColor(SHADOW));
            out.append(Component.text(after.toString(), c).font(HudFont.row(y)).shadowColor(SHADOW));
            out.append(Component.keybind(key.own()).font(HudFont.REST));
        }

        Component end() {
            return out.append(Component.text(to(TITLE))).decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false).build();
        }
    }

    /**
     * The title of the /power screen with everything that is behind its buttons: the power's magic circle on a stage, its rarity and
     * the player's kills, and a card for every ability with its name, its key or (chained up) how many kills it still takes.
     * @param passive true if there is a button for its passive left of the orb
     * @param named   false = keys have the names they usually have (Clients.shortKeys)
     */
    public static Component power(Component title, Power power, int kills, List<Card> cards, boolean passive, boolean named) {
        TextColor main = PowerBar.bright(power.theme().primary()), light = PowerBar.bright(power.theme().accent());
        Page page = new Page();
        page.put(HudFont.STAGE, 0, 0, NamedTextColor.WHITE);
        // (dark enough that the buttons and letters stay easy to see)
        int emblem = 2 * LightFont.emblem(power), left = 88 - HudFont.EMBLEM / 2;
        TextColor night = TextColor.color(0x1A1230);
        page.put((char) (HudFont.FIRST_EMBLEM + emblem), HudFont.EMBLEM + 1, left, PowerBar.mix(night, main, 0.42));
        page.put((char) (HudFont.FIRST_EMBLEM + emblem + 1), HudFont.EMBLEM + 1, left, PowerBar.mix(night, light, 0.3));
        page.put(HudFont.MENU_LINES, 0, 0, main);
        if (passive) page.put(HudFont.PLACE, 0, 7 + LEFT * 18, NamedTextColor.WHITE);
        page.put(HudFont.PLACE, 0, 7 + RIGHT * 18, NamedTextColor.WHITE);

        // its rarity and the kills are next to each other, with their middle under the orb
        String rarity = power.rarity().label(), count = kills == 1 ? "1 kill" : kills + " kills";
        int first = wide(tiny(rarity)), second = wide(tiny(count)), at = 88 - (first + 7 + second) / 2;
        page.words(rarity, at + first / 2, 38, power.rarity().color());
        page.words(count, at + first + 7 + second / 2, 38, PALE);

        for (int i = 0; i < Math.min(cards.size(), HudArt.CARD_X.length); i++) {
            Card card = cards.get(i);
            int x = HudArt.CARD_X[i], middle = x + HudArt.CARD_W / 2;
            boolean locked = card.kills() > 0;
            page.put(HudFont.CARDS, 0, x, NamedTextColor.WHITE);
            page.put(HudFont.CARDS, card.ultimate() ? 2 : 1, x, locked ? DULL : card.ultimate() ? GOLD : main);
            if (locked) page.put(HudFont.CARDS, 3, x, CHAINS);
            String called = plain(card.name());
            List<String> name = lines(called.isEmpty() ? card.ultimate() ? "Ultimate" : "Ability " + (i + 1) : called);
            for (int l = 0; l < name.size(); l++) page.words(name.get(l), middle, 76 + 6 * l, locked ? DULL : card.ultimate() ? light : PALE);
            if (locked) {
                int done = (int) (36L * Math.min(kills, card.kills()) / card.kills());
                page.words(kills + "/" + card.kills() + " kills", middle, 94, PALE);
                page.put((char) (HudFont.FIRST_KILLS + Math.min(18, done)), HudFont.METER.w(), middle - 18, main);
                page.put((char) (HudFont.FIRST_KILLS + Math.max(0, done - 18)), HudFont.METER.w(), middle, main);
            } else {
                page.key(TileBar.KeyName.of(card.key()), middle, 96, card.ultimate() ? GOLD : light, named);
            }
        }
        return Component.text().append(page.end()).append(title.color(main).shadowColor(SHADOW)).build();
    }

    /**
     * A name without the signs that the tiny letters don't have: a server can call its abilities anything (powers.<power>.abilities).
     * Nothing may be left of it.
     */
    static String plain(String name) {
        StringBuilder b = new StringBuilder();
        for (char c : name.toUpperCase(Locale.ROOT).replace('\u2019', '\'').toCharArray()) b.append(HudFont.known(c) ? c : ' ');
        return b.toString().trim().replaceAll(" +", " ");
    }

    /** A name in lines that fit on a card, three at most. A word that is too long is cut in two. */
    static List<String> lines(String name) {
        List<String> words = new ArrayList<>();
        for (String word : name.toUpperCase(Locale.ROOT).split(" ")) {
            while (wide(word) - 1 > ROOM) {
                // (at a line of its own, the last one that still fits: JACK-IN- THE-BOX)
                int cut = word.lastIndexOf('-', word.length() - 2) + 1;
                while (cut > 1 && wide(tiny(word.substring(0, cut))) - 1 > ROOM) cut = word.lastIndexOf('-', cut - 2) + 1;
                boolean own = cut > 1;
                if (!own) cut = syllable(word);
                words.add(word.substring(0, cut) + (own ? "" : "-"));
                word = word.substring(cut);
            }
            words.add(word);
        }
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : words) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || wide(tiny(longer)) - 1 <= ROOM) {
                line = longer;
            } else {
                out.add(line);
                line = word;
            }
        }
        out.add(line);
        return out.size() > 3 ? out.subList(0, 3) : out;
    }

    /** Two or three letters that belong together at the beginning of a syllable. */
    private static final Set<String> TOGETHER = Set.of("BL", "BR", "CH", "CL", "CR", "DR", "FL", "FR", "GL", "GR", "PH", "PL", "PR", "SH", "SK", "SL", "SN", "SP", "ST", "SW", "TH", "TR", "WH");

    /** Names of the plugin's own that are two words, or have to be cut somewhere else than the rule below says (2.10.1: it made SHAT-TERSTAR). */
    private static final Map<String, Integer> CUTS = Map.of("SHATTERSTAR", 7, "MORNINGSTAR", 7, "CONSTELLATION", 7, "DRAGONSTRAFE", 6, "HOMECOMING", 4, "EARTHQUAKE", 5,
            "YESTERDAY", 6);

    /** Where to cut a word that is too long for a line: before a syllable (a consonant and a vowel) near its middle, like QUICK-SILVER. */
    private static int syllable(String word) {
        int best = CUTS.getOrDefault(word, 0);
        if (best > 0) return best;
        for (int i = 3; i < word.length() - 1; i++) {
            if (vowel(word.charAt(i)) || !vowel(word.charAt(i + 1))) continue;
            int at = i;
            while (at > 3 && TOGETHER.contains(word.substring(at - 1, at + 1))) at--;
            if (word.length() - at < 3 || wide(word.substring(0, at) + "-") - 1 > ROOM) continue;
            if (best == 0 || Math.abs(2 * at - word.length()) < Math.abs(2 * best - word.length())) best = at;
        }
        if (best > 0) return best;
        best = word.length() - 3;
        while (best > 2 && wide(word.substring(0, best) + "-") - 1 > ROOM) best--;
        return best;
    }

    private static boolean vowel(char c) {
        return "AEIOUY\u00C4\u00D6\u00DC\u00C9\u00C5\u00D8\u00C6".indexOf(c) >= 0;
    }

    /** The space between two words: a space itself is nothing in the tiny letters. */
    private static final int GAP = 3;
    private static final String SPACE = space();

    private static String space() {
        StringBuilder b = new StringBuilder();
        HudFont.move(b, GAP);
        return b.toString();
    }

    /** Words the way they are written in the tiny letters. */
    static String tiny(String text) {
        return text.toUpperCase(Locale.ROOT).replace(" ", SPACE);
    }

    /** How wide that is, with the pixel after its last letter. */
    static int wide(String tiny) {
        int spaces = 0;
        for (int i = tiny.indexOf(SPACE); i >= 0; i = tiny.indexOf(SPACE, i + SPACE.length())) spaces++;
        return HudFont.keyWidth(tiny) + GAP * spaces;
    }
}
