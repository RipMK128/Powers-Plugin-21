package com.mythicpowers.hud;

import com.mythicpowers.fx.LightFont;
import net.kyori.adventure.key.Key;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The pictures of the skill bar above the hotbar (2.7.0, TileBar) and of the menus (MenuLook): tiles, borders, the sweep of a
 * cooldown, digits and the tiny letters for keys. In the game they are letters of a font, "mythicpowers:hud", because text is all a server can put
 * there. When the server starts, HudArt draws them, and addTo puts them into the MythicPowers Resource Pack together with every
 * orb and icon at its full size of 16 pixels.
 * <p>
 * (2.8.0: addTo also puts the pictures there that effects are made of, see fx.LightFont.)
 * <p>
 * Letters are measured the way the game does it: a picture letter is as wide as its last column that isn't see-through, plus
 * one. Every picture here fills its cell (a pixel nobody can see in its last column does), so all of them have a known width
 * and can be put on top of each other with spaces that go backwards.
 */
public final class HudFont {

    private HudFont() {}

    /** The font, in the resource pack. */
    static final Key FONT = Key.key("mythicpowers", "hud");
    /**
     * Two fonts with nothing to see in them: every letter for keys goes back by half its width, and by the rest of it. A name
     * written in LEFT, then in FONT, then in REST ends where it began, with its middle there, however long it is (TileBar.Line.own).
     */
    static final Key LEFT = Key.key("mythicpowers", "hud_left");
    static final Key REST = Key.key("mythicpowers", "hud_rest");
    /** Where they are in the pack. */
    private static final String FONTS = "assets/mythicpowers/font/";
    private static final String JSON = FONTS + "hud.json";
    private static final String TEXTURES = "assets/mythicpowers/textures/font/";
    /** The sheet with every orb and icon as a letter from U+E900 on (Heads, sounds/orbs.js), 16 x 16 pixels each. */
    private static final String ICONS = TEXTURES + "icons.png";
    private static final char FIRST_ICON = '\uE900';
    private static final int ICON_CELL = 16;
    /** Room under every icon in this font: a letter can't start higher than it is tall, and icons sit high up in a tile. */
    private static final int ICON_ROOM = 4;

    /**
     * A sheet of pictures.
     * @param art    draws it
     * @param w      how wide a picture is
     * @param h      how tall its cell is
     * @param ascent how far above the line of the text its top is
     * @param first  the letter of the first picture
     */
    record Sheet(String file, Supplier<HudArt.Sheet> art, int w, int h, int ascent, char first, int count, int cols) {
        char letter(int i) {
            return (char) (first + Math.max(0, Math.min(count - 1, i)));
        }
    }

    // (every tile's top is 23 pixels above the line of the text, right above the hearts and the armor)
    static final Sheet TILES = new Sheet("tiles", HudArt::tiles, 22, 24, 23, '\uE000', 28, 8);
    static final Sheet SWEEP = new Sheet("sweep", HudArt::sweep, 18, 21, 21, '\uE020', 24, 8);
    static final Sheet GLOW = new Sheet("glow", HudArt::glow, 30, 30, 27, '\uE040', 3, 3);
    static final Sheet DIGITS = new Sheet("digits", HudArt::digits, 7, 17, 17, '\uE050', 10, 10);
    static final Sheet POINT = new Sheet("point", HudArt::point, 4, 17, 17, '\uE05A', 1, 1);
    static final Sheet MARKS = new Sheet("marks", HudArt::marks, 11, 20, 20, '\uE060', 3, 3);
    static final Sheet METER = new Sheet("meter", HudArt::meter, 18, 7, 7, '\uE070', 19, 4);
    // (a menu is 176 x 222 pixels, and its title's line of text is 13 pixels under its top: see MenuLook)
    static final Sheet MENU = new Sheet("menu", HudArt::menu, 176, 222, 13, '\uE090', 1, 1);
    static final Sheet MENU_LINES = new Sheet("menu_lines", HudArt::menuLines, 176, 222, 13, '\uE091', 1, 1);
    // (2.8.0: the /power screen, MenuLook.power. A picture whose top is y pixels under the menu's top has an ascent of 13 - y)
    static final Sheet STAGE = new Sheet("stage", HudArt::stage, 176, 222, 13, '\uE092', 1, 1);
    static final Sheet CARDS = new Sheet("cards", HudArt::cards, HudArt.CARD_W, HudArt.CARD_H, 13 - HudArt.CARD_Y, '\uE094', 4, 4);
    static final Sheet PLACE = new Sheet("place", HudArt::place, 18, 18, 13 - 17, '\uE098', 1, 1);
    static final Sheet TURN = new Sheet("turn", HudArt::turn, 22, 24, 23, '\uE0D0', 16, 8);
    private static final Sheet[] SHEETS = {TURN, TILES, SWEEP, GLOW, DIGITS, POINT, MARKS, METER, MENU, MENU_LINES, STAGE, CARDS, PLACE};
    /** The power's magic circle behind the cards: a frame and a sign for each of the eight kinds (LightFont.emblems). */
    static final int EMBLEM = 104;
    private static final int EMBLEM_Y = 19;
    static final char FIRST_EMBLEM = '\uE0A0';
    /** The meter again, for the kills on a locked card. */
    static final char FIRST_KILLS = '\uE0B0';
    static final int KILLS_Y = 100;
    /** Where the tiny letters can be on that screen, and the font for each place: how far their top is under the menu's top. */
    static final int[] ROWS = {38, 76, 82, 88, 94, 96};

    static Key row(int y) {
        return Key.key("mythicpowers", "hud_row_" + y);
    }
    /** Where an orb's or icon's top is above the line of the text: 3 pixels into its tile. */
    private static final int ICON_ASCENT = 20;
    static final int ICON_WIDTH = 16;

    // what is on the tiles sheet
    /** On the glow sheet, after the two sizes for a tile: the light around the orb. */
    static final int ROUND_GLOW = 2;
    static final int PLATE = 0, BORDER = 1, ROUND = 2, RING = 3, FLASH = 4, SLASH = 7, LIGHT = 8, LIGHTS = 20;
    // and on the marks sheet
    static final int LOCK = 0, CROSS = 1, STAR = 2;

    /**
     * The tiny letters for keys (HudArt.keys), and how wide each one is. Small letters and spaces are nothing at all in this font:
     * so "Button 4" is B4 and "Left Shift" is LS, which fits under a tile.
     */
    private static final String KEYS = String.join("", HudArt.letters().keySet().stream().map(String::valueOf).toList());
    private static final int[] KEY_WIDTHS = HudArt.letters().values().stream().mapToInt(Integer::intValue).toArray();
    /** Letters without a picture of their own that look like one that has one (accents are left out anyway, see looks). */
    private static final String TWINS = "\u0110\u0141\u0126\u0166\u00BA\u0391\u0392\u0395\u0396\u0397\u0399\u039A\u039C\u039D\u039F\u03A1\u03A4\u03A5\u03A7\u0393\u03A0\u03A6"
            + "\u0410\u0412\u0415\u041A\u041C\u041D\u041E\u0420\u0421\u0422\u0423\u0425\u0406\u0405\u0408";
    private static final String TWIN_OF = "DLHT\u00B0ABEZHIKMNOPTYX\u0413\u041F\u0424ABEKMHOPCTYXISJ";
    /** The letters that names of keys are made of: Latin, Greek and Cyrillic, from one to the other. */
    private static final int[][] ALPHABETS = {{0x21, 0x24F}, {0x370, 0x52F}, {0x1E00, 0x1EFF}, {0x2190, 0x25FF}};
    private static final int KEY_ASCENT = 2;

    /** Spaces that go back or forward by 1, 2, 4... 128 pixels. */
    private static final char BACK = '\uF800';
    private static final char FORWARD = '\uF810';

    /** How wide a text in the tiny letters is, with the pixel after its last letter. */
    static int keyWidth(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) w += Math.max(0, letterWidth(text.charAt(i)));
        return w;
    }

    /** How far one of the tiny letters moves the next one: 0 for small letters and spaces, -1 for one there is no picture of. */
    private static int letterWidth(char c) {
        int k = KEYS.indexOf(looks(c));
        if (k >= 0) return KEY_WIDTHS[k] + 1;
        return Character.isLowerCase(c) || Character.isSpaceChar(c) ? 0 : -1;
    }

    /** True if there is a picture for this letter (or for one that looks like it). */
    static boolean known(char c) {
        return letterWidth(c) > 0;
    }

    /** The picture a letter has: its own, the one without its accent, or the one of a letter that looks the same. */
    private static char looks(char c) {
        if (KEYS.indexOf(c) >= 0) return c;
        char plain = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).charAt(0);
        int twin = TWINS.indexOf(plain);
        return twin < 0 ? plain : TWIN_OF.charAt(twin);
    }

    /** Appends spaces that move what comes next by this many pixels (back if it is below 0). */
    static void move(StringBuilder to, int pixels) {
        char first = pixels < 0 ? BACK : FORWARD;
        int left = Math.abs(pixels);
        for (; left > 255; left -= 128) to.append((char) (first + 7));
        for (int bit = 7; bit >= 0; bit--) {
            if ((left >> bit & 1) == 1) to.append((char) (first + bit));
        }
    }

    // ------------------------------------------------------------------ into the resource pack

    /**
     * A copy of the resource pack with the skill bar's font and pictures in it. The same pack always gives the same bytes, so
     * players' games keep the pack they have after a restart.
     */
    public static byte[] addTo(byte[] pack) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (Sheet s : SHEETS) files.put(TEXTURES + "hud_" + s.file() + ".png", png(s.art().get()));
        files.put(TEXTURES + "hud_keys.png", png(HudArt.keys()));
        files.put(TEXTURES + "hud_emblems.png", LightFont.emblems(EMBLEM));
        // and the pictures effects are made of (2.8.0)
        files.putAll(LightFont.files());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(pack.length + 65536);
        boolean icons = false;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(pack)); ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (entry.isDirectory() || files.containsKey(entry.getName()) || entry.getName().startsWith(FONTS + "hud") || LightFont.mine(entry.getName())) continue;
                byte[] file = in.readAllBytes();
                write(out, entry.getName(), file);
                if (entry.getName().equals(ICONS)) {
                    files.put(TEXTURES + "hud_icons.png", iconSheet(file));
                    icons = true;
                }
            }
            if (!icons) throw new IOException("the pack has no " + ICONS);
            files.put(JSON, json().getBytes(StandardCharsets.UTF_8));
            files.put(FONTS + "hud_left.json", unseen(false).getBytes(StandardCharsets.UTF_8));
            files.put(FONTS + "hud_rest.json", unseen(true).getBytes(StandardCharsets.UTF_8));
            for (int y : ROWS) files.put(FONTS + "hud_row_" + y + ".json", rowFont(y).getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> f : files.entrySet()) write(out, f.getKey(), f.getValue());
        }
        return bytes.toByteArray();
    }

    /** True if a pack has these pictures in it: the skill bar's font and the one effects are made of. */
    public static boolean isIn(byte[] pack) {
        boolean hud = false;
        boolean light = false;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(pack))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                hud |= entry.getName().equals(JSON);
                light |= entry.getName().equals(LightFont.JSON);
                if (hud && light) return true;
            }
        } catch (IOException | IllegalArgumentException ex) {
            // not a zip file
        }
        return false;
    }

    private static void write(ZipOutputStream out, String name, byte[] file) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTimeLocal(LocalDateTime.of(2000, 1, 1, 0, 0));
        // (sounds and pictures are packed already)
        if (name.endsWith(".ogg") || name.endsWith(".png")) {
            CRC32 crc = new CRC32();
            crc.update(file);
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(file.length);
            entry.setCompressedSize(file.length);
            entry.setCrc(crc.getValue());
        }
        out.putNextEntry(entry);
        out.write(file);
        out.closeEntry();
    }

    /** The spaces, and every letter with nothing to see. Returns the letters that have no picture of their own, by the one they look like. */
    private static Map<Integer, List<Character>> spaces(StringBuilder b) {
        b.append("{\"type\":\"space\",\"advances\":{\" \":0,\"\\u00A0\":0,\"\\u202F\":0");
        for (int bit = 0; bit < 8; bit++) {
            advance(b, (char) (BACK + bit), -(1 << bit));
            advance(b, (char) (FORWARD + bit), 1 << bit);
        }
        // the letters that have no picture of their own, and the one each of them looks like
        Map<Integer, List<Character>> others = new LinkedHashMap<>();
        for (int[] range : ALPHABETS) {
            for (int i = range[0]; i <= range[1]; i++) {
                char c = (char) i;
                int w = letterWidth(c);
                if (w == 0) advance(b, c, 0);
                else if (w > 0 && KEYS.indexOf(c) < 0) others.computeIfAbsent(KEYS.indexOf(looks(c)), k -> new ArrayList<>()).add(c);
            }
        }
        b.append("}}");
        return others;
    }

    /** The font: what every letter looks like, how tall it is and where it sits. */
    static String json() {
        StringBuilder b = new StringBuilder("{\"providers\":[");
        Map<Integer, List<Character>> others = spaces(b);
        for (Sheet s : SHEETS) {
            StringBuilder letters = new StringBuilder();
            for (int i = 0; i < s.count(); i++) letters.append(s.letter(i));
            bitmap(b, s.file(), s.h(), s.ascent(), letters.toString(), s.cols());
        }
        StringBuilder icons = new StringBuilder();
        for (int i = 0; i < 256; i++) icons.append((char) (FIRST_ICON + i));
        bitmap(b, "icons", ICON_CELL + ICON_ROOM, ICON_ASCENT, icons.toString(), 16);
        bitmap(b, "emblems", EMBLEM, 13 - EMBLEM_Y, run(FIRST_EMBLEM, 16), 4);
        bitmap(b, "meter", METER.h(), 13 - KILLS_Y, run(FIRST_KILLS, METER.count()), METER.cols());
        keys(b, others, KEY_ASCENT);
        // anything else comes from Minecraft's own font
        return b.append(",{\"type\":\"reference\",\"id\":\"minecraft:default\"}]}").toString();
    }

    private static String run(char first, int count) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < count; i++) b.append((char) (first + i));
        return b.toString();
    }

    /** The tiny letters, and every letter that looks like one of them. */
    private static void keys(StringBuilder b, Map<Integer, List<Character>> others, int ascent) {
        bitmap(b, "keys", 7, ascent, KEYS, HudArt.KEY_COLS);
        // (a picture can be of one letter only in every pass over the sheet)
        while (!others.isEmpty()) {
            char[] pass = new char[KEYS.length()];
            others.forEach((picture, letters) -> pass[picture] = letters.remove(0));
            others.values().removeIf(List::isEmpty);
            bitmap(b, "keys", 7, ascent, new String(pass), HudArt.KEY_COLS);
        }
    }

    /** The tiny letters and the spaces again, with their top (of capitals) y pixels under a menu's top. */
    static String rowFont(int y) {
        StringBuilder b = new StringBuilder("{\"providers\":[");
        Map<Integer, List<Character>> others = spaces(b);
        // (a capital is five pixels tall and stands at the bottom of its cell of seven)
        keys(b, others, 13 - (y - 2));
        return b.append("]}").toString();
    }

    /** One of the fonts with nothing to see in them: every letter goes back by half its width, or by the rest of it. */
    static String unseen(boolean rest) {
        StringBuilder b = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{\" \":0,\"\\u00A0\":0,\"\\u202F\":0");
        for (int[] range : ALPHABETS) {
            for (int i = range[0]; i <= range[1]; i++) {
                int w = letterWidth((char) i);
                if (w >= 0) advance(b, (char) i, -(rest ? w - w / 2 : w / 2));
            }
        }
        return b.append("}}]}").toString();
    }

    private static void advance(StringBuilder b, char c, int pixels) {
        b.append(",\"").append(escape(c)).append("\":").append(pixels);
    }

    private static void bitmap(StringBuilder b, String file, int height, int ascent, String letters, int cols) {
        b.append(",{\"type\":\"bitmap\",\"file\":\"mythicpowers:font/hud_").append(file).append(".png\",\"height\":").append(height)
                .append(",\"ascent\":").append(ascent).append(",\"chars\":[");
        for (int row = 0; row * cols < letters.length(); row++) {
            b.append(row == 0 ? "\"" : ",\"");
            for (int col = 0; col < cols; col++) {
                int i = row * cols + col;
                b.append(escape(i < letters.length() ? letters.charAt(i) : '\0'));
            }
            b.append('"');
        }
        b.append("]}");
    }

    private static String escape(char c) {
        return c > ' ' && c < 127 && c != '"' && c != '\\' ? String.valueOf(c) : String.format("\\u%04X", (int) c);
    }

    // ------------------------------------------------------------------ the icons, at their full size

    /** The sheet of icons again, with room under every icon and every icon as wide as its cell. */
    static byte[] iconSheet(byte[] png) throws IOException {
        int[] size = new int[2];
        byte[] from = pixels(png, size);
        int cols = size[0] / ICON_CELL;
        int rows = size[1] / ICON_CELL;
        if (cols != 16 || rows < 1) throw new IOException("the sheet of icons is " + size[0] + " x " + size[1] + " pixels");
        int cell = ICON_CELL + ICON_ROOM;
        byte[] to = new byte[size[0] * 4 * 16 * cell];
        int line = size[0] * 4;
        for (int row = 0; row < Math.min(16, rows); row++) {
            for (int y = 0; y < ICON_CELL; y++) {
                System.arraycopy(from, (row * ICON_CELL + y) * line, to, (row * cell + y) * line, line);
            }
            for (int col = 0; col < cols; col++) {
                int last = row * cell * line + (col * ICON_CELL + ICON_CELL - 1) * 4 + 3;
                if (to[last] == 0) to[last] = 1;
            }
        }
        return png(to, size[0], 16 * cell);
    }

    /** The pixels of a picture (red, green, blue, see-through) of the only kind that the pack's build makes. */
    private static byte[] pixels(byte[] png, int[] size) throws IOException {
        ByteBuffer in = ByteBuffer.wrap(png);
        if (png.length < 33 || in.getLong() != 0x89504E470D0A1A0AL) throw new IOException("not a PNG picture");
        ByteArrayOutputStream data = new ByteArrayOutputStream(png.length);
        while (in.remaining() >= 12) {
            int length = in.getInt();
            int kind = in.getInt();
            if (length < 0 || length > in.remaining() - 4) throw new IOException("a broken PNG picture");
            if (kind == 0x49484452) {
                size[0] = in.getInt(in.position());
                size[1] = in.getInt(in.position() + 4);
                if (in.get(in.position() + 8) != 8 || in.get(in.position() + 9) != 6 || in.get(in.position() + 12) != 0) {
                    throw new IOException("a PNG picture of another kind");
                }
            } else if (kind == 0x49444154) {
                data.write(png, in.position(), length);
            }
            in.position(in.position() + length + 4);
        }
        if (size[0] < 1 || size[1] < 1 || size[0] > 4096 || size[1] > 4096) throw new IOException("a PNG picture of a strange size");
        int line = size[0] * 4;
        byte[] raw = new byte[(line + 1) * size[1]];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data.toByteArray());
            int at = 0;
            while (at < raw.length) {
                int n = inflater.inflate(raw, at, raw.length - at);
                if (n == 0) throw new IOException("a PNG picture that ends too early");
                at += n;
            }
        } catch (DataFormatException ex) {
            throw new IOException("a broken PNG picture", ex);
        } finally {
            inflater.end();
        }
        byte[] out = new byte[line * size[1]];
        for (int y = 0; y < size[1]; y++) {
            int filter = raw[y * (line + 1)];
            for (int x = 0; x < line; x++) {
                int left = x >= 4 ? out[y * line + x - 4] & 255 : 0;
                int up = y > 0 ? out[(y - 1) * line + x] & 255 : 0;
                int corner = x >= 4 && y > 0 ? out[(y - 1) * line + x - 4] & 255 : 0;
                int guess = switch (filter) {
                    case 1 -> left;
                    case 2 -> up;
                    case 3 -> (left + up) / 2;
                    case 4 -> {
                        int p = left + up - corner;
                        int a = Math.abs(p - left);
                        int b = Math.abs(p - up);
                        int c = Math.abs(p - corner);
                        yield a <= b && a <= c ? left : b <= c ? up : corner;
                    }
                    default -> 0;
                };
                out[y * line + x] = (byte) (raw[y * (line + 1) + 1 + x] + guess);
            }
        }
        return out;
    }

    private static byte[] png(HudArt.Sheet art) throws IOException {
        return png(art.pixels, art.w * art.cols, art.h * art.rows);
    }

    /** A PNG picture with these pixels (alpha, red, green, blue). */
    public static byte[] png(int[] pixels, int w, int h) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(pixels.length * 4);
        for (int argb : pixels) bytes.putInt(argb << 8 | argb >>> 24);
        return png(bytes.array(), w, h);
    }

    /** A PNG picture with these pixels. */
    private static byte[] png(byte[] pixels, int w, int h) throws IOException {
        byte[] raw = new byte[(w * 4 + 1) * h];
        for (int y = 0; y < h; y++) System.arraycopy(pixels, y * w * 4, raw, y * (w * 4 + 1) + 1, w * 4);
        // (packing it harder would take a server three times as long, and save almost nothing)
        Deflater deflater = new Deflater(5);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try {
            deflater.setInput(raw);
            deflater.finish();
            byte[] part = new byte[8192];
            while (!deflater.finished()) data.write(part, 0, deflater.deflate(part));
        } finally {
            deflater.end();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream to = new DataOutputStream(out);
        to.writeLong(0x89504E470D0A1A0AL);
        chunk(to, "IHDR", ByteBuffer.allocate(13).putInt(w).putInt(h).put((byte) 8).put((byte) 6).array());
        chunk(to, "IDAT", data.toByteArray());
        chunk(to, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(DataOutputStream to, String kind, byte[] data) throws IOException {
        byte[] name = kind.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        to.writeInt(data.length);
        to.write(name);
        to.write(data);
        to.writeInt((int) crc.getValue());
    }
}
