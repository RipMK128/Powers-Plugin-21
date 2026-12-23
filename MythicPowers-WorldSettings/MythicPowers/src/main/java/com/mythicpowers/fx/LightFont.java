package com.mythicpowers.fx;

import com.mythicpowers.hud.HudFont;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The pictures that effects are made of (2.8.0; LightArt draws them). In the game they are letters of a font in the resource pack,
 * "mythicpowers:light", on text displays. Until 2.7.0 all light was made of flat, coloured squares and Minecraft's own circles.
 * <p>
 * One text can hold two pictures on top of each other, each in a colour of its own: light has a hot, white heart that way. There are
 * two kinds of pictures:
 * <ul>
 * <li>free ones, a fifth of a block wide at scale 1 with their middle right at the display (Displays.roundTf and free), so that they
 *     stay where they are while they turn,
 * <li>and ones for the place of a flat panel, for the shapes of Displays.quadTf and barTf: a little bigger, because they are soft.
 * </ul>
 */
public final class LightFont {

    private LightFont() {}

    static final Key FONT = Key.key("mythicpowers", "light");
    /** How many of a text display's pixels a picture is wide; 40 of them are a block. */
    private static final int UNIT = 8;
    /** Blocks a free picture is wide at scale 1. */
    static final float BLOCK = UNIT / 40f;
    /** How many blocks tall a PERSON's picture is, and how far its feet are above its bottom. */
    static final float PERSON = 2.4f;
    static final float PERSON_FEET = 0.405f;

    private static final String FONTS = "assets/mythicpowers/font/";
    private static final String TEXTURES = "assets/mythicpowers/textures/font/";
    public static final String JSON = FONTS + "light.json";

    /**
     * A sheet of pictures.
     * @param height how many of a text display's pixels they are tall
     * @param ascent how far above the line of the text their top is
     * @param panel  true if they fill the place of a flat panel
     * @param width  how many pixels they are wide
     */
    private record Sheet(String file, Supplier<LightArt.Sheet> art, char first, int count, int cols, int height, int ascent, boolean panel, int width) {
        /** Free pictures, this many times as tall as they are wide. */
        Sheet(String file, Supplier<LightArt.Sheet> art, char first, int count, int cols, int times) {
            this(file, art, first, count, cols, UNIT * times, UNIT * times / 2 - 2, false, UNIT);
        }
    }

    private static final Sheet SPARKS = new Sheet("sparks", LightArt::sparks, '\uE000', 24, 8, 1);
    private static final Sheet GLOWS = new Sheet("glows", LightArt::glows, '\uE020', 18, 6, 1);
    private static final Sheet RINGS = new Sheet("rings", LightArt::rings, '\uE040', 13, 4, 1);
    private static final Sheet CIRCLES = new Sheet("circles", LightArt::circles, '\uE050', 16, 4, 1);
    private static final Sheet STRIPS = new Sheet("strips", LightArt::strips, '\uE060', 4, 4, 4);
    private static final Sheet BOLTS = new Sheet("bolts", LightArt::bolts, '\uE090', 8, 4, 4);
    private static final Sheet FIGURES = new Sheet("figures", LightArt::figures, '\uE070', 9, 3, 2);
    // (a flat panel is from -2 to 3 and from 0 to 10 pixels: these have the same middle)
    private static final Sheet PANELS = new Sheet("panels", LightArt::panels, '\uE080', 2, 2, 16, 11, true, UNIT);
    private static final Sheet BARS = new Sheet("bars", LightArt::bars, '\uE084', 6, 6, 10, 8, true, UNIT);
    // (and these are exactly as big as it)
    private static final Sheet CARDS = new Sheet("cards", LightArt::cards, '\uE0A0', 6, 3, 10, 8, true, 5);
    private static final Sheet ZODIACS = new Sheet("zodiac", LightArt::zodiac, '\uE0B0', 12, 4, 1);
    private static final Sheet FLOORS = new Sheet("floors", LightArt::floors, '\uE0C0', 4, 4, 1);
    private static final Sheet WONDERS = new Sheet("wonders", LightArt::wonders, '\uE0D0', 8, 4, 1);
    private static final Sheet[] SHEETS = {SPARKS, GLOWS, RINGS, CIRCLES, STRIPS, BOLTS, FIGURES, PANELS, BARS, CARDS, ZODIACS, FLOORS, WONDERS};
    /** One pixel forward (a free picture needs it to be right in the middle), and back to where a picture began. */
    private static final char ONE = '\uF801';
    private static final char BACK = '\uF802';

    /**
     * The kinds of sparks, in LightArt's order. (No power has PETAL, HEX and EMBER anymore since 2.9.0. They stay, so that every other one
     * keeps its letter: a server may still send an older pack of its own.)
     */
    public enum Spark {
        DOT, STAR, FLAME, SNOW, LEAF, DROP, FEATHER, ZAP, CRYSTAL, SKULL, BUBBLE, PETAL, NOTE, GEAR, HEX, CLAW, SMOKE, EMBER, HOLE, MOON, SUN, RUNE, SWIRL, PIXEL;

        final char letter = (char) (SPARKS.first() + ordinal());
    }

    /** What a picture is like, for players who only get dust instead (ParticleView). */
    enum Like { DOT, RING, LINE, FIGURE }

    /** Every other picture. */
    public enum Pic {
        GLOW(GLOWS, 0), FLARE(GLOWS, 1), ORB(GLOWS, 2), SHINE(GLOWS, 3), BLAST(GLOWS, 4), PUFF(GLOWS, 8), SPLASH(GLOWS, 9), SPLAT(GLOWS, 10),
        HALO(GLOWS, 11, Like.RING), DISC(GLOWS, 12), SHELL(GLOWS, 13, Like.RING), SKULL(GLOWS, 14), EYE(GLOWS, 15), TARGET(GLOWS, 16, Like.RING), RIFT(GLOWS, 17),
        RING(RINGS, 0), WAVE(RINGS, 1), ARCS(RINGS, 2), POOL(RINGS, 3), STAR5(RINGS, 4), STAR7(RINGS, 5), CRACKS(RINGS, 6), WHIRL(RINGS, 7), CUT(RINGS, 8, Like.LINE), FAN(RINGS, 9, Like.LINE), SAW(RINGS, 10), WING(RINGS, 11, Like.DOT),
        FRAME(CIRCLES, 0), SIGN(CIRCLES, 1),
        BEAM(STRIPS, 0), BEAM_CORE(STRIPS, 1), PILLAR(STRIPS, 2), PILLAR_CORE(STRIPS, 3), BOLT(BOLTS, 0), BOLT_CORE(BOLTS, 4),
        WRAITH(FIGURES, 0), PERSON_SHAPE(FIGURES, 1), CLAWS(FIGURES, 2), SPIKES(FIGURES, 3), HAND(FIGURES, 4), FUNNEL(FIGURES, 5), CROWN(FIGURES, 7),
        /** For the place of a flat panel: a soft light, a burning ball, a bar of light and its hot middle, a stake, a wall of light, a beam. */
        LIGHT(PANELS, 0), BALL(PANELS, 1), BAR(BARS, 0), BAR_CORE(BARS, 1), BLADE(BARS, 2), VEIL(BARS, 3), RAY(BARS, 4), RAY_CORE(BARS, 5),
        /** The Cards of Fate (gui.ReelSession): exactly in the place of a flat panel. */
        CARD_FRAME(CARDS, 0), CARD_BODY(CARDS, 1), CARD_WEAVE(CARDS, 2), CARD_SEAL(CARDS, 3), CARD_WINDOW(CARDS, 4), CARD_AURA(CARDS, 5),
        /** A sign of the zodiac, and what lies on the ground as big as an ability is (2.10.0). */
        ZODIAC(ZODIACS, 0, Like.DOT), CLOCK(FLOORS, 0), GRID(FLOORS, 1), ICE(FLOORS, 2), SAND(FLOORS, 3),
        /**
         * What only Void and Eclipse have (2.10.0). The hole in the middle of CORONA and LENS is half as wide as the picture, in
         * STREAMERS a quarter and in ACCRETION a third; COSMOS is only around the edge.
         */
        CORONA(WONDERS, 0), STREAMERS(WONDERS, 1), ACCRETION(WONDERS, 2), LENS(WONDERS, 3), THROAT(WONDERS, 4), SUNWHEEL(WONDERS, 5), COSMOS(WONDERS, 6), TEAR(WONDERS, 7, Like.FIGURE);

        final char letter;
        final boolean panel;
        final Like like;
        /** How wide and tall it is at scale 1, in blocks, and how far its middle is from the display, to the right and up. */
        final float w;
        final float h;
        final float right;
        final float up;

        Pic(Sheet sheet, int at) {
            this(sheet, at, sheet == GLOWS || sheet == PANELS ? Like.DOT : sheet == STRIPS || sheet == BOLTS || sheet == BARS ? Like.LINE : sheet == FIGURES || sheet == CARDS ? Like.FIGURE : Like.RING);
        }

        Pic(Sheet sheet, int at, Like like) {
            letter = (char) (sheet.first() + at);
            panel = sheet.panel();
            this.like = like;
            w = sheet.width() / 40f;
            h = sheet.height() / 40f;
            right = panel ? 0.0125f : 0f;
            up = panel ? 0.125f : 0f;
        }
    }

    // ------------------------------------------------------------------ which power has what

    /** Every power's sparks and magic circle, by its theme: that is what an effect knows. */
    private static final class Kinds {
        static final Map<Theme, Spark> SPARK = new IdentityHashMap<>();
        static final Map<Theme, Integer> CIRCLE = new IdentityHashMap<>();

        static {
            for (Power p : Power.values()) {
                SPARK.put(p.theme(), spark(p));
                CIRCLE.put(p.theme(), circle(p));
            }
        }
    }

    /** The sparks of a power. */
    public static Spark spark(Power p) {
        return switch (p) {
            case EREBUS, GRAVITON -> Spark.HOLE;
            case UMBRA, SERAPH -> Spark.SUN;
            case STARFALL, PANDORA -> Spark.STAR;
            case AEON -> Spark.GEAR;
            case ODINSON, VOLT -> Spark.ZAP;
            case FENRIR -> Spark.CLAW;
            case DJINN, MIASMA -> Spark.SMOKE;
            case CIPHER -> Spark.PIXEL;
            case ASHBORN, EMBER, DRAKON -> Spark.FLAME;
            case TENGU -> Spark.FEATHER;
            case REAPER, WRAITH -> Spark.SKULL;
            case TORRENT, VAMPIRE -> Spark.DROP;
            case TREMOR, GEODE -> Spark.CRYSTAL;
            case NIGHTFALL -> Spark.MOON;
            case GRIMOIRE -> Spark.RUNE;
            case ECHO -> Spark.NOTE;
            case ALCHEMIST -> Spark.BUBBLE;
            case GLACIER -> Spark.SNOW;
            case ZEPHYR -> Spark.SWIRL;
            case BRAMBLE -> Spark.LEAF;
        };
    }

    /** The magic circle of a power (LightArt.circles). */
    static int circle(Power p) {
        return switch (p) {
            case GRIMOIRE, PANDORA, ALCHEMIST, STARFALL, ECHO, CIPHER -> 0;
            case ASHBORN, EMBER, DRAKON -> 1;
            case GLACIER, GEODE, TORRENT -> 2;
            case EREBUS, GRAVITON, DJINN, ZEPHYR -> 3;
            case UMBRA, SERAPH -> 4;
            case FENRIR, BRAMBLE, TREMOR -> 5;
            case ODINSON, VOLT, AEON, TENGU -> 6;
            case REAPER, WRAITH, VAMPIRE, MIASMA, NIGHTFALL -> 7;
        };
    }

    /** The sparks of the power with this theme (null: none in particular). */
    static Spark spark(Theme t) {
        return t == null ? Spark.STAR : Kinds.SPARK.getOrDefault(t, Spark.STAR);
    }

    static int circle(Theme t) {
        return t == null ? 0 : Kinds.CIRCLE.getOrDefault(t, 0);
    }

    /** True for a power that has wings when it is used. */
    static boolean winged(Power p) {
        return switch (p) {
            case SERAPH, TENGU, ASHBORN -> true;
            default -> false;
        };
    }

    /** What comes out of the ground for a power: hands for the dead, fire for what burns, spikes for the others (null: pure light). */
    public static Pic grows(Theme t) {
        return switch (circle(t)) {
            case 1 -> Pic.CROWN;
            case 4, 6 -> null;
            case 7 -> Pic.HAND;
            default -> Pic.SPIKES;
        };
    }

    // ------------------------------------------------------------------ as a text

    private record Text(char under, int colour, char over, int second, boolean panel) {}

    /** The texts made so far: a power's effects use the same few again and again (main thread only). */
    private static final Map<Text, Component> TEXTS = new HashMap<>();

    static Component of(Spark s, Color c) {
        return text(s.letter, c, '\0', c, false);
    }

    static Component of(Pic p, Color c) {
        return text(p.letter, c, '\0', c, p.panel);
    }

    /** The n-th picture of its kind: a moment of a BLAST (0 to 3) or of a FUNNEL or a CROWN (0 and 1), the right and the left WING (0 and 1), a BOLT and its BOLT_CORE (0 to 3), a power's magic circle (FRAME and SIGN, 0 to 7), a sign of the ZODIAC (0 to 11). */
    static Component of(Pic p, int n, Color c) {
        return text(at(p, n), c, '\0', c, p.panel);
    }

    /** One picture on top of another, in its own colour. */
    static Component of(Pic under, Color c, Pic over, Color d) {
        return text(under.letter, c, over.letter, d, under.panel);
    }

    static Component of(Pic under, int n, Color c, Pic over, int m, Color d) {
        return text(at(under, n), c, at(over, m), d, under.panel);
    }

    /** One spark on top of another. */
    static Component of(Spark under, Color c, Spark over, Color d) {
        return text(under.letter, c, over.letter, d, false);
    }

    /** A spark with light around it. */
    static Component of(Pic under, Color c, Spark over, Color d) {
        return text(under.letter, c, over.letter, d, false);
    }

    private static char at(Pic p, int n) {
        return (char) (p.letter + (p == Pic.FRAME || p == Pic.SIGN ? 2 * n : n));
    }

    private static Component text(char under, Color c, char over, Color d, boolean panel) {
        if (TEXTS.size() > 4000) TEXTS.clear();
        return TEXTS.computeIfAbsent(new Text(under, c.asRGB(), over, over == 0 ? 0 : d.asRGB(), panel), k -> {
            String end = panel ? "" : String.valueOf(ONE);
            if (over == 0) return Component.text(under + end, TextColor.color(c.asRGB())).font(FONT);
            return Component.text("" + under + BACK, TextColor.color(c.asRGB())).font(FONT).append(Component.text(over + end, TextColor.color(d.asRGB())));
        });
    }

    // ------------------------------------------------------------------ in the resource pack

    /** Everything that has to be in the pack: the sheets as pictures, and the font. */
    public static Map<String, byte[]> files() throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try {
            // (all sheets at the same time: a server shouldn't start slower because of them)
            List<byte[]> pictures = Arrays.stream(SHEETS).parallel().map(s -> {
                LightArt.Sheet art = s.art().get();
                if (art.count() != s.count() || art.cols != s.cols()) throw new IllegalStateException("the sheet " + s.file() + " has " + art.count() + " pictures");
                try {
                    return HudFont.png(art.pixels(), art.width(), art.height());
                } catch (IOException ex) {
                    throw new UncheckedIOException(ex);
                }
            }).toList();
            for (int i = 0; i < SHEETS.length; i++) out.put(TEXTURES + "light_" + SHEETS[i].file() + ".png", pictures.get(i));
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
        out.put(JSON, json().getBytes(StandardCharsets.UTF_8));
        return out;
    }

    /**
     * The magic circles again as a picture for the menus (hud.MenuLook), size pixels each and an empty column behind each: the
     * frame and the sign of every kind, four in a row.
     */
    public static byte[] emblems(int size) throws IOException {
        LightArt.Sheet art = LightArt.circles(size);
        return HudFont.png(art.pixels(), art.width(), art.height());
    }

    /** Which of those circles a power has, 0 to 7. */
    public static int emblem(Power p) {
        return circle(p);
    }

    /** True for a file that files() makes. */
    public static boolean mine(String file) {
        return file.equals(JSON) || file.startsWith(TEXTURES + "light_");
    }

    /** The font. Every letter is as wide as its picture and one pixel more: mostly 9 (the hidden column in LightArt.Sheet sees to that). */
    static String json() {
        StringBuilder b = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{\"\\uF801\":1,\"\\uF802\":-").append(UNIT + 1).append("}}");
        for (Sheet s : SHEETS) {
            b.append(",{\"type\":\"bitmap\",\"file\":\"mythicpowers:font/light_").append(s.file()).append(".png\",\"height\":").append(s.height()).append(",\"ascent\":")
                    .append(s.ascent()).append(",\"chars\":[");
            for (int row = 0; row * s.cols() < s.count(); row++) {
                b.append(row == 0 ? "\"" : ",\"");
                for (int c = 0; c < s.cols(); c++) {
                    int i = row * s.cols() + c;
                    b.append(String.format("\\u%04X", i < s.count() ? s.first() + i : 0));
                }
                b.append('"');
            }
            b.append("]}");
        }
        return b.append("]}").toString();
    }
}
