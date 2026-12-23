package com.mythicpowers.hud;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Draws the pictures of the skill bar above the hotbar and of the menus (2.7.0), pixel by pixel, when the server starts. HudFont
 * puts them into the resource pack as a font: every sheet is a grid of cells of one size, and every cell is a letter.
 * <p>
 * What a power colours itself (borders, marks, letters) is white and grey here: the game multiplies it with the colour of the
 * text. A cell's last column always has a pixel in it that nobody can see, so that every letter is as wide as its cell.
 */
final class HudArt {

    private HudArt() {}

    /** A sheet of cells. cell() is the next empty one. */
    static final class Sheet {
        final int w;
        final int h;
        final int cols;
        final int rows;
        final int[] pixels;
        private int next;

        Sheet(int w, int h, int cols, int rows) {
            this.w = w;
            this.h = h;
            this.cols = cols;
            this.rows = rows;
            pixels = new int[w * cols * h * rows];
        }

        Cell cell() {
            int i = next++;
            return new Cell(this, i % cols * w, i / cols * h);
        }
    }

    /** One picture of a sheet. Colours are 0xAARRGGBB. */
    record Cell(Sheet sheet, int x0, int y0) {

        private int at(int x, int y) {
            return (y0 + y) * sheet.w * sheet.cols + x0 + x;
        }

        private boolean in(int x, int y) {
            return x >= 0 && y >= 0 && x < sheet.w && y < sheet.h;
        }

        void set(int x, int y, int colour) {
            if (in(x, y)) sheet.pixels[at(x, y)] = colour;
        }

        int get(int x, int y) {
            return in(x, y) ? sheet.pixels[at(x, y)] : 0;
        }

        /** On top of what is there already. */
        void over(int x, int y, int colour) {
            int below = get(x, y);
            double a = (colour >>> 24) / 255.0;
            double b = (below >>> 24) / 255.0 * (1 - a);
            if (a + b <= 0) return;
            int out = 0;
            for (int s = 16; s >= 0; s -= 8) out |= (int) Math.round(((colour >> s & 255) * a + (below >> s & 255) * b) / (a + b)) << s;
            set(x, y, (int) Math.round((a + b) * 255) << 24 | out);
        }

        /** The same colour wherever the rows have a #. */
        void rows(int x, int y, int colour, String... rows) {
            for (int j = 0; j < rows.length; j++) {
                for (int i = 0; i < rows[j].length(); i++) if (rows[j].charAt(i) == '#') set(x + i, y + j, colour);
            }
        }

        /** The same in white with a dark edge around it, so that it can be read on anything. */
        void outlined(int x, int y, String... rows) {
            for (int j = 0; j < rows.length; j++) {
                for (int i = 0; i < rows[j].length(); i++) {
                    if (rows[j].charAt(i) != '#') continue;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (get(x + i + dx, y + j + dy) == 0) set(x + i + dx, y + j + dy, argb(dx != 0 && dy != 0 ? 150 : 225, 0x08050D));
                        }
                    }
                }
            }
            for (int j = 0; j < rows.length; j++) {
                int grey = Math.max(170, 255 - 14 * j);
                for (int i = 0; i < rows[j].length(); i++) if (rows[j].charAt(i) == '#') set(x + i, y + j, argb(255, grey * 0x010101));
            }
        }

        /** Makes the letter as wide as its cell. */
        void full() {
            if (get(sheet.w - 1, 0) == 0) set(sheet.w - 1, 0, argb(1, 0));
        }
    }

    private static int argb(int alpha, int rgb) {
        return alpha << 24 | rgb & 0xFFFFFF;
    }

    private static int mix(int a, int b, double f) {
        int out = 0;
        for (int s = 16; s >= 0; s -= 8) out |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s;
        return out;
    }

    /** True inside a rectangle with its corners cut off. */
    private static boolean inside(int x, int y, int w, int h, int cut) {
        int dx = Math.min(x, w - 1 - x);
        int dy = Math.min(y, h - 1 - y);
        return dx >= 0 && dy >= 0 && dx + dy >= cut;
    }

    /** How much of a pixel is inside a circle (1 = all of it): smooth at the edge. */
    private static double disc(double x, double y, double centre, double radius) {
        return Math.max(0, Math.min(1, radius - StrictMath.hypot(x - centre, y - centre) + 0.5));
    }

    // ------------------------------------------------------------------ the skill bar

    private static final int TILE = 22;

    /** tiles: plate, border, round plate, ring, three flashes, slash, and the light that runs around a border in 20 steps. */
    static Sheet tiles() {
        Sheet s = new Sheet(TILE, 24, 8, 4);
        int in = TILE - 2;
        Cell plate = s.cell();
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                if (!inside(x, y, TILE, TILE, 2)) continue;
                plate.set(x, y, inside(x - 1, y - 1, in, in, 1) ? argb(205, mix(0x2A2338, 0x120E1B, y / 21.0)) : argb(225, 0x07050B));
            }
        }
        Cell border = s.cell();
        for (int y = 0; y < in; y++) {
            for (int x = 0; x < in; x++) {
                int dx = Math.min(x, in - 1 - x), dy = Math.min(y, in - 1 - y);
                if (dx + dy != 1 && (dx + dy < 1 || dx > 0 && dy > 0)) continue;
                border.set(x + 1, y + 1, argb(255, (y == 0 ? 255 : y >= in - 1 ? 165 : 215) * 0x010101));
            }
        }
        Cell round = s.cell();
        Cell ring = s.cell();
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                double o = disc(x, y, 10.5, 11);
                if (o > 0.2) round.set(x, y, argb((int) (225 * o), disc(x, y, 10.5, 10) > 0.5 ? mix(0x2A2338, 0x120E1B, y / 21.0) : 0x07050B));
                double r = Math.min(disc(x, y, 10.5, 10), 1 - disc(x, y, 10.5, 8.6));
                if (r > 0.25) ring.set(x, y, argb((int) (255 * r), (int) (255 - 95 * (y / 21.0)) * 0x010101));
            }
        }
        for (int alpha : new int[]{215, 135, 70}) {
            Cell flash = s.cell();
            for (int y = 0; y < in; y++) for (int x = 0; x < in; x++) if (inside(x, y, in, in, 1)) flash.set(x + 1, y + 1, argb(alpha, 0xFFFFFF));
        }
        Cell slash = s.cell();
        for (int i = 0; i < 16; i++) {
            slash.set(3 + i, 18 - i, argb(255, 0xFFFFFF));
            slash.set(4 + i, 18 - i, argb(235, 0xD8D8D8));
            slash.set(3 + i, 17 - i, argb(150, 0));
            slash.set(4 + i, 19 - i, argb(150, 0));
        }
        int around = 4 * (in - 1);
        for (int step = 0; step < HudFont.LIGHTS; step++) {
            Cell light = s.cell();
            for (int tail = 0; tail < 11; tail++) {
                int i = Math.floorMod((int) Math.round(step * around / (double) HudFont.LIGHTS) - tail, around);
                int side = i / (in - 1), k = i % (in - 1), far = in - 1;
                int x = side == 0 ? k : side == 1 ? far : side == 2 ? far - k : 0;
                int y = side == 0 ? 0 : side == 1 ? k : side == 2 ? far : far - k;
                int alpha = (int) (255 * StrictMath.pow(1 - tail / 11.0, 1.4));
                if (alpha >= 28) light.over(x + 1, y + 1, argb(alpha, 0xFFFFFF));
            }
        }
        return filled(s);
    }

    /** turn: the part of the ring around the orb that is full, in 16 steps from the top on: the kills to the next unlock (2.8.0). */
    static Sheet turn() {
        Sheet s = new Sheet(TILE, 24, 8, 2);
        for (int k = 1; k <= 16; k++) {
            Cell c = s.cell();
            for (int y = 0; y < TILE; y++) {
                for (int x = 0; x < TILE; x++) {
                    double r = Math.min(disc(x, y, 10.5, 10.6), 1 - disc(x, y, 10.5, 8));
                    if (r <= 0.25) continue;
                    double turn = StrictMath.atan2(x - 10.5, 10.5 - y) / (2 * Math.PI), at = turn < 0 ? turn + 1 : turn;
                    // (its end is brighter: that is where it grows)
                    if (at * 16 <= k) c.set(x, y, argb((int) (255 * r), mix(0xC8C8C8, 0xFFFFFF, Math.max(0, 1 - (k / 16.0 - at) * 6))));
                }
            }
        }
        return filled(s);
    }

    /** sweep: how much of a cooldown is left, from 1 to 24 parts of 24, like the hand of a clock. */
    static Sheet sweep() {
        Sheet s = new Sheet(18, 21, 8, 3);
        for (int k = 1; k <= 24; k++) {
            Cell c = s.cell();
            double from = 1 - k / 24.0;
            double hand = from * 2 * Math.PI;
            double hx = StrictMath.sin(hand), hy = -StrictMath.cos(hand);
            for (int y = 0; y < 18; y++) {
                for (int x = 0; x < 18; x++) {
                    int in = 0;
                    for (int i = 0; i < 16; i++) {
                        double turn = StrictMath.atan2(x + (i % 4 + 0.5) / 4 - 9, 9 - y - (i / 4 + 0.5) / 4) / (2 * Math.PI);
                        if ((turn < 0 ? turn + 1 : turn) >= from) in++;
                    }
                    int alpha = 150 * in / 16;
                    if (alpha >= 28) c.set(x, y, argb(alpha, 0x05030A));
                    if (k == 24) continue;
                    double px = x + 0.5 - 9, py = y + 0.5 - 9;
                    double off = Math.abs(px * hy - py * hx);
                    if (px * hx + py * hy > -0.3 && off < 0.75) c.over(x, y, argb((int) (190 * (1 - off / 0.95)), 0xFFFFFF));
                }
            }
        }
        return filled(s);
    }

    /** glow: the soft light around a tile in two sizes, and the one around the orb. */
    static Sheet glow() {
        Sheet s = new Sheet(30, 30, 3, 1);
        for (int k = 0; k < 3; k++) {
            Cell c = s.cell();
            double reach = k == 0 ? 3.2 : k == 1 ? 4.4 : 4;
            for (int y = 0; y < 30; y++) {
                for (int x = 0; x < 30; x++) {
                    double d = k < 2 ? StrictMath.hypot(Math.max(0, Math.max(5 - x, x - 24)), Math.max(0, Math.max(5 - y, y - 24)))
                            : StrictMath.hypot(x - 14.5, y - 14.5) - 10.5;
                    if (k < 2 ? d <= 0 || d > reach : d < 0 || d > reach) continue;
                    int alpha = (int) ((k == 0 ? 150 : k == 1 ? 190 : 200) * (1 - d / (reach + 0.6)));
                    if (alpha >= 28) c.set(x, y, argb(alpha, 0xFFFFFF));
                }
            }
        }
        return filled(s);
    }

    private static final String[] DIGITS = {
            ".###. ##.## ##.## ##.## ##.## ##.## .###.", ".##.. ###.. .##.. .##.. .##.. .##.. ####.", "####. ...## ...## .###. ##... ##... #####",
            "####. ...## ...## .###. ...## ...## ####.", "##.## ##.## ##.## ##### ...## ...## ...##", "##### ##... ##... ####. ...## ...## ####.",
            ".###. ##... ##... ####. ##.## ##.## .###.", "##### ...## ...## ..##. ..##. .##.. .##..", ".###. ##.## ##.## .###. ##.## ##.## .###.",
            ".###. ##.## ##.## .#### ...## ...## .###."};

    /** digits: the seconds in the middle of a tile. */
    static Sheet digits() {
        Sheet s = new Sheet(7, 17, 10, 1);
        for (String d : DIGITS) s.cell().outlined(1, 1, d.split(" "));
        return filled(s);
    }

    static Sheet point() {
        Sheet s = new Sheet(4, 17, 1, 1);
        s.cell().outlined(1, 6, "##", "##");
        return filled(s);
    }

    /** marks: small signs on a tile: a padlock, a cross (missed) and a star (choose an ability). */
    static Sheet marks() {
        Sheet s = new Sheet(11, 20, 3, 1);
        Cell lock = s.cell();
        for (int y = 0; y < 10; y++) lock.rows(1, 1 + y, argb(235, 0x0A0710), y < 2 || y == 9 ? ".#######." : "#########");
        lock.rows(2, 2, argb(255, 0xC9C4D8), "..###..", ".#...#.", ".#...#.", "#######", "#######", "###.###", "#######", ".#####.");
        s.cell().outlined(2, 2, "##...##", "###.###", ".#####.", "..###..", ".#####.", "###.###", "##...##");
        s.cell().outlined(1, 1, "....#....", "...###...", "...###...", "#########", ".#######.", "..#####..", "..#####..", ".###.###.", ".#.....#.");
        return filled(s);
    }

    /** meter: a thin bar in 18 steps: the kills on a locked tile. */
    static Sheet meter() {
        Sheet s = new Sheet(18, 7, 4, 5);
        for (int k = 0; k <= 18; k++) {
            Cell c = s.cell();
            for (int i = 0; i < 18; i++) {
                c.set(i, 0, argb(210, 0x07050B));
                c.set(i, 1, i < k ? argb(255, 0xFFFFFF) : argb(210, 0x2C2638));
                c.set(i, 2, i < k ? argb(255, 0xB4B4B4) : argb(210, 0x1C1826));
                c.set(i, 3, argb(210, 0x07050B));
            }
        }
        return filled(s);
    }

    private static Sheet filled(Sheet s) {
        for (int i = 0; i < s.next; i++) new Cell(s, i % s.cols * s.w, i / s.cols * s.h).full();
        return s;
    }

    // ------------------------------------------------------------------ the menus

    /** As big as a menu of six rows (MenuLook). */
    private static final int MENU_W = 176, MENU_H = 222;

    /** menu: a dark panel, a stage for the buttons with a place for every one of them, and the places of the player's own things. */
    static Sheet menu() {
        Sheet s = new Sheet(MENU_W, MENU_H, 1, 1);
        Cell c = s.cell();
        for (int y = 0; y < MENU_H; y++) {
            double down = y / (MENU_H - 1.0);
            for (int x = 0; x < MENU_W; x++) {
                if (!inside(x, y, MENU_W, MENU_H, 3)) continue;
                int colour = !inside(x - 1, y - 1, MENU_W - 2, MENU_H - 2, 2) ? 0x08060D
                        : inside(x - 2, y - 2, MENU_W - 4, MENU_H - 4, 1) ? mix(0x2C2442, 0x17111F, down)
                        : y < 4 || x < 3 ? mix(0x5B5080, 0x3A3154, down) : 0x100B18;
                c.set(x, y, argb(255, colour));
            }
        }
        well(c, 6, 16, 164, 110, 0x130E1D);
        for (int y = 17; y < 125; y++) {
            for (int x = 7; x < 169; x++) {
                c.set(x, y, argb(255, mix(0x282041, 0x130E1D, Math.min(1, StrictMath.hypot((x - 87.5) / 95, (y - 70.5) / 70)))));
            }
        }
        for (int slot = 0; slot < 54; slot++) {
            int x0 = 8 + slot % 9 * 18, y0 = 18 + slot / 9 * 18;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (!inside(x, y, 16, 16, 1)) continue;
                    boolean top = y == 0 || x == 0, low = y == 15 || x == 15;
                    int was = c.get(x0 + x, y0 + y);
                    c.set(x0 + x, y0 + y, argb(255, mix(was & 0xFFFFFF, top ? 0x07050B : low ? 0x6A5F8C : 0x0B0812, top ? 0.42 : low ? 0.2 : 0.26)));
                }
            }
        }
        for (int slot = 0; slot < 36; slot++) well(c, 7 + slot % 9 * 18, slot < 27 ? 139 + slot / 9 * 18 : 197, 18, 18, 0x110C19);
        return filled(s);
    }

    // ------------------------------------------------------------------ the /power screen (2.8.0, MenuLook.power)

    /** Where the three ability cards are on it (the middle one's buttons are in the fifth column), and how big they are. */
    static final int CARD_W = 52, CARD_H = 60, CARD_Y = 46;
    static final int[] CARD_X = {8, 62, 116};
    /** The place for an ability's icon on its card. */
    private static final int PIT_X = 15, PIT_Y = 5, PIT = 22;

    /** stage: like menu, but the buttons are on a stage: a ring for the orb, a place on both sides of it, and a row at the bottom. */
    static Sheet stage() {
        Sheet s = new Sheet(MENU_W, MENU_H, 1, 1);
        Cell c = s.cell();
        int[] plain = menu().pixels;
        for (int y = 0; y < MENU_H; y++) for (int x = 0; x < MENU_W; x++) c.set(x, y, plain[y * MENU_W + x]);
        java.util.Random dust = new java.util.Random(28);
        for (int y = 17; y < 125; y++) {
            for (int x = 7; x < 169; x++) {
                double light = Math.max(0, 1 - StrictMath.hypot((x - 87.5) / 62, (y - 30) / 50)), far = Math.min(1, StrictMath.hypot((x - 87.5) / 95, (y - 58) / 82));
                c.set(x, y, argb(255, mix(mix(0x241B3D, 0x0C0913, far), 0x3A2C62, light * 0.55)));
            }
        }
        for (int i = 0; i < 70; i++) {
            int x = 8 + dust.nextInt(160), y = 18 + dust.nextInt(88);
            c.set(x, y, argb(255, mix(c.get(x, y) & 0xFFFFFF, 0xD8C8FF, 0.12 + 0.3 * dust.nextDouble() * dust.nextDouble())));
        }
        // the ring for the orb
        for (int y = 17; y < 37; y++) {
            for (int x = 70; x < 106; x++) {
                double r = StrictMath.hypot(x - 87.5, y - 25.5);
                if (r < 12.6) c.set(x, y, argb(255, r < 10.4 ? mix(0x3B2D63, 0x120D1E, r / 10.4) : r < 11.5 ? 0x07050B : 0x4D4270));
            }
        }
        for (int col = 0; col < 9; col++) well(c, 7 + col * 18, 107, 18, 18, 0x120D1C);
        return filled(s);
    }

    /** place: where a button is next to the orb. */
    static Sheet place() {
        Sheet s = new Sheet(18, 18, 1, 1);
        well(s.cell(), 0, 0, 18, 18, 0x120D1C);
        return s;
    }

    /** cards: 0 the body of an ability's card, 1 its lines, 2 an ultimate's lines, 3 the chains across a locked one. */
    static Sheet cards() {
        Sheet s = new Sheet(CARD_W, CARD_H, 4, 1);
        Cell body = s.cell();
        for (int y = 0; y < CARD_H; y++) {
            for (int x = 0; x < CARD_W; x++) {
                if (!inside(x, y, CARD_W, CARD_H, 3)) continue;
                int px = x - PIT_X, py = y - PIT_Y;
                boolean pit = inside(px, py, PIT, PIT, 3);
                double glow = Math.max(0, 1 - StrictMath.hypot(px - 10.5, py - 10.5) / 13);
                boolean top = y == 0 || x == 0 && y < CARD_H - 3, low = y == CARD_H - 1 || x == CARD_W - 1;
                int colour = pit ? mix(0x0B0812, 0x3A2E58, glow * glow) : top ? 0x5A4C82 : low ? 0x0A0710 : mix(0x2A2045, 0x130E1E, y / (CARD_H - 1.0));
                body.set(x, y, argb(pit ? 255 : 236, colour));
            }
        }
        for (int kind = 1; kind <= 2; kind++) {
            Cell c = s.cell();
            boolean ultimate = kind == 2;
            for (int y = 0; y < CARD_H; y++) {
                for (int x = 0; x < CARD_W; x++) {
                    boolean edge = inside(x, y, CARD_W, CARD_H, 3) && !inside(x - 1, y - 1, CARD_W - 2, CARD_H - 2, 2);
                    boolean second = ultimate && inside(x - 2, y - 2, CARD_W - 4, CARD_H - 4, 2) && !inside(x - 3, y - 3, CARD_W - 6, CARD_H - 6, 1) && (y < 12 || y > CARD_H - 13);
                    int px = x - PIT_X, py = y - PIT_Y;
                    boolean ring = inside(px, py, PIT, PIT, 3) && !inside(px - 1, py - 1, PIT - 2, PIT - 2, 2);
                    double down = y / (CARD_H - 1.0);
                    if (edge) c.set(x, y, argb((int) (255 - 120 * down), 0xFFFFFF));
                    else if (second) c.set(x, y, argb(110, 0xFFFFFF));
                    else if (ring) c.set(x, y, argb(ultimate ? 235 : 170, 0xFFFFFF));
                }
            }
            // light in the corners, and a jewel on top of an ultimate
            for (int k = 0; k < 7; k++) {
                int a = 220 - 26 * k;
                c.over(2 + k, 1, argb(a, 0xFFFFFF));
                c.over(CARD_W - 3 - k, 1, argb(a, 0xFFFFFF));
                c.over(1, 2 + k, argb(a, 0xFFFFFF));
                c.over(CARD_W - 2, 2 + k, argb(a, 0xFFFFFF));
            }
            if (ultimate) c.rows(CARD_W / 2 - 4, 0, argb(255, 0xFFFFFF), "...##...", "..####..", ".######.", "..####..", "...##...");
        }
        Cell chains = s.cell();
        for (int way = 0; way < 2; way++) {
            for (int i = 0; i < 9; i++) {
                // links, one flat and one on its edge, by turns; they cross behind the icon, above the name
                int x = Math.min(CARD_W - 7, 1 + i * 6), y = 14 + (way == 0 ? 1 : -1) * (i * 5 / 2 - 10);
                boolean flat = i % 2 == 0;
                String[] link = flat ? new String[]{".####.", "##..##", "##..##", ".####."} : new String[]{"......", "######", "######", "......"};
                for (int ry = 0; ry < 4; ry++) {
                    for (int rx = 0; rx < 6; rx++) {
                        if (link[ry].charAt(rx) != '#') continue;
                        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (chains.get(x + rx + d[0], y + ry + d[1]) == 0) chains.set(x + rx + d[0], y + ry + d[1], argb(200, 0x07050B));
                    }
                }
                for (int ry = 0; ry < 4; ry++) for (int rx = 0; rx < 6; rx++) if (link[ry].charAt(rx) == '#') chains.set(x + rx, y + ry, argb(255, ry == 0 || ry == 1 && !flat ? 0xD5CFE6 : ry == 3 ? 0x6F6787 : 0x9C94B4));
            }
        }
        return filled(s);
    }

    /** menu_lines: the lines of a menu in its own colour: around it with thicker corners, and under the title and the buttons. */
    static Sheet menuLines() {
        Sheet s = new Sheet(MENU_W, MENU_H, 1, 1);
        Cell c = s.cell();
        for (int y = 0; y < MENU_H; y++) {
            for (int x = 0; x < MENU_W; x++) {
                if (inside(x - 1, y - 1, MENU_W - 2, MENU_H - 2, 2) && !inside(x - 2, y - 2, MENU_W - 4, MENU_H - 4, 1)) {
                    c.set(x, y, argb((int) (235 - 150 * (y / (MENU_H - 1.0))), 0xFFFFFF));
                }
            }
        }
        for (int k = 0; k < 11; k++) {
            for (int corner = 0; corner < 4; corner++) {
                boolean right = corner % 2 == 1, down = corner > 1;
                int colour = argb((int) (230 * (1 - k / 13.0)) * (down ? 3 : 4) / 4, 0xFFFFFF);
                c.over(right ? MENU_W - 4 - k : 3 + k, down ? MENU_H - 3 : 2, colour);
                c.over(right ? MENU_W - 3 : 2, down ? MENU_H - 4 - k : 3 + k, colour);
            }
        }
        for (int x = 7; x < 169; x++) {
            double f = Math.max(0, 1 - Math.abs(x - 87.5) / 81);
            int title = (int) (200 * StrictMath.pow(f, 0.6)), low = (int) (110 * StrictMath.pow(f, 0.8));
            if (title >= 28) c.set(x, 15, argb(title, 0xFFFFFF));
            if (low >= 28) c.set(x, 126, argb(low, 0xFFFFFF));
        }
        return filled(s);
    }

    /** A place that is lower than what is around it. */
    private static void well(Cell c, int x0, int y0, int w, int h, int fill) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean top = y == 0 || x == 0, low = y == h - 1 || x == w - 1;
                c.set(x0 + x, y0 + y, argb(255, top && low ? 0x1C1628 : top ? 0x07050B : low ? 0x443A60 : fill));
            }
        }
    }

    // ------------------------------------------------------------------ the tiny letters for keys

    static final int KEY_COLS = 16;

    /** Every letter: what it is, and its rows from the top (seven, or the lowest ones of them). */
    private static final String[] LETTERS = {
            "A .##. #..# #### #..# #..#", "B ###. #..# ###. #..# ###.", "C .### #... #... #... .###", "D ###. #..# #..# #..# ###.",
            "E #### #... ###. #... ####", "F #### #... ###. #... #...", "G .### #... #.## #..# .###", "H #..# #..# #### #..# #..#", "I ### .#. .#. .#. ###",
            "J ..## ...# ...# #..# .##.", "K #..# #.#. ##.. #.#. #..#", "L #... #... #... #... ####", "M #...# ##.## #.#.# #...# #...#",
            "N #..# ##.# #.## #..# #..#", "O .##. #..# #..# #..# .##.", "P ###. #..# ###. #... #...", "Q .##. #..# #..# #.#. .#.#",
            "R ###. #..# ###. #.#. #..#", "S .### #... .##. ...# ###.", "T ##### ..#.. ..#.. ..#.. ..#..", "U #..# #..# #..# #..# .##.",
            "V #...# #...# .#.#. .#.#. ..#..", "W #...# #...# #.#.# ##.## #...#", "X #..# #..# .##. #..# #..#", "Y #...# .#.#. ..#.. ..#.. ..#..",
            "Z #### ..#. .#.. #... ####", "0 ### #.# #.# #.# ###", "1 .#. ##. .#. .#. ###", "2 ### ..# ### #.. ###", "3 ### ..# .## ..# ###",
            "4 #.# #.# ### ..# ..#", "5 ### #.. ### ..# ###", "6 ### #.. ### #.# ###", "7 ### ..# ..# .#. .#.", "8 ### #.# ### #.# ###",
            "9 ### #.# ### ..# ###", "/ ..# ..# .#. #.. #..", ". # ", ", .# #.", "- ### ... ...", "+ .#. ### .#. ...", "\u00D7 #.# .#. #.# ...",
            "\u21E7 ..#.. .###. ##### ..#.. ..#..", "\u2303 #.#.. .#.#. ..#.# .#.#. #.#..", "\u2191 .#. ### .#. .#. .#.", "\u2193 .#. .#. .#. ### .#.",
            "\u25A4 .###. ##..# ##..# #...# .###.", "\u25A5 .###. #..## #..## #...# .###.", "\u25B2 ...#.. ..##.. .####. .##### ###.## ##..## .####.",
            "\u2423 #...# #...# #####", "( .# #. #. #. .#", ") #. .# .# .# #.", "' # # ... ...", "; .# .. .# #.", "\u00C6 .#### #.#.. ####. #.#.. #.###",
            "\u00D8 .### #.## #### ##.# ###.", "\u00C5 .##. .... .##. #..# #### #..# #..#", "\u00C4 #..# .... .##. #..# #### #..# #..#",
            "\u00D6 #..# .... .##. #..# #..# #..# .##.", "\u00DC #..# .... #..# #..# #..# #..# .##.", "\u00C9 ..#. .... #### #... ###. #... ####",
            "\u00C8 .#.. .... #### #... ###. #... ####",
            // other signs that are on keys somewhere in Europe
            "` #. .# .. .. ..", "= ### ... ### ...", "[ ## #. #. #. ##", "] ## .# .# .# ##", "\\ #.. #.. .#. ..# ..#", "# .#.#. ##### .#.#. ##### .#.#.",
            "< ..# .#. #.. .#. ..#", "> #.. .#. ..# .#. #..", "| # # # # #", "^ .#. #.# ... ... ...", "* #.# .#. #.# ... ...", "& .#.. #.#. .#.. #.## .##.",
            "\" #.# #.# ... ... ...", "_ ###", "$ .### ##.. .##. ..## ###.", ": # . #", "! # # # . #", "~ .#.# #.#. .... ....", "? ##. ..# .#. ... .#.",
            "% #.# ..# .#. #.. #.#", "@ .##. #.## #.## #... .###", "\u00A7 .## #.. .#. ..# ##.", "\u00A8 #.# ... ... ... ...", "\u00B4 .# #. .. .. ..",
            "\u00BD #..#. #.#.. .#.## #...# #..##", "\u00B2 ##. ..# .#. ### ...", "\u00B0 .#. #.# .#. ... ...", "\u00A1 # . # # #",
            "\u00AB .#.# #.#. .#.# ....", "\u00D1 .#.# #.#. #..# ##.# #.## #..# #..#", "\u00C7 .### #... #... #... .### ..#.",
            "\u00C0 .#.. .... .##. #..# #### #..# #..#", "\u00D9 .#.. .... #..# #..# #..# #..# .##.",
            // Cyrillic and Greek letters that look like none of the above
            "\u0411 #### #... ###. #..# ###.", "\u0413 #### #... #... #... #...", "\u0414 .##. .##. #..# #### #..#", "\u0416 #.#.# .###. ..#.. .###. #.#.#",
            "\u0417 ###. ...# .##. ...# ###.", "\u0418 #..# #.## #.## ##.# #..#", "\u041B .### .#.# .#.# .#.# #..#", "\u041F #### #..# #..# #..# #..#",
            "\u0424 ..#.. .###. #.#.# .###. ..#..", "\u0426 #..#. #..#. #..#. ##### ....#", "\u0427 #..# #..# .### ...# ...#",
            "\u0428 #.#.# #.#.# #.#.# #.#.# #####", "\u0429 #.#.#. #.#.#. #.#.#. ###### .....#", "\u042A ##... .#... .###. .#..# .###.",
            "\u042B #...# #...# ###.# #..## ###.#", "\u042C #... #... ###. #..# ###.", "\u042D ###. ...# .### ...# ###.",
            "\u042E #..#. #.#.# ###.# #.#.# #..#.", "\u042F .### #..# .### .#.# #..#", "\u0404 .### #... ###. #... .###", "\u0490 ...# #### #... #... #...",
            "\u0394 ..#.. ..#.. .#.#. .#.#. #####", "\u0398 .##. #..# #### #..# .##.", "\u039B ..#.. ..#.. .#.#. .#.#. #...#",
            "\u039E #### .... .##. .... ####", "\u03A3 #### .#.. ..#. .#.. ####", "\u03A8 #.#.# #.#.# .###. ..#.. ..#..",
            "\u03A9 .###. #...# #...# .#.#. ##.##"
    };

    /** Every letter in its order on the sheet, and how wide it is. */
    static Map<Character, Integer> letters() {
        Map<Character, Integer> all = new LinkedHashMap<>();
        for (String l : LETTERS) {
            int wide = 0;
            for (String row : rows(l)) wide = Math.max(wide, row.lastIndexOf('#') + 1);
            all.put(l.charAt(0), wide);
        }
        return all;
    }

    /** keys: the names of keys in tiny capitals. */
    static Sheet keys() {
        Sheet s = new Sheet(6, 7, KEY_COLS, (LETTERS.length + KEY_COLS - 1) / KEY_COLS);
        for (String l : LETTERS) {
            String[] rows = rows(l);
            s.cell().rows(0, 7 - rows.length, argb(255, 0xFFFFFF), rows);
        }
        return s;
    }

    private static String[] rows(String letter) {
        String[] parts = letter.split(" ");
        return Arrays.copyOfRange(parts, 1, parts.length);
    }
}
