package com.mythicpowers.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Draws the pictures that effects are made of (2.8.0), when the server starts: sparks of 24 kinds, glows, explosions, rings, magic
 * circles, beams, lightning and what comes out of the dark. LightFont puts them into the resource pack as letters of a font.
 * <p>
 * Everything is white and grey: the game multiplies it with the colour of the text. What is fainter than a tenth can't be seen in
 * the game at all, so every glow ends there. x and y go from -1 to 1 over a picture, y downwards.
 */
final class LightArt {

    private LightArt() {}

    /** One pixel of a picture: how much of it there is (0 to 1) and how bright it is (0 to 1). */
    private interface Ink {
        void at(double x, double y, double[] out);
    }

    /** A picture where only how much of it there is matters: it is all white. */
    private interface Shape {
        double at(double x, double y);
    }

    private static Ink white(Shape s) {
        return (x, y, o) -> {
            o[0] = s.at(x, y);
            o[1] = 1;
        };
    }

    /** A sheet of pictures, each w x h pixels, and an empty column behind each that nobody can see (LightFont counts on it). */
    static final class Sheet {
        final int w;
        final int h;
        final int cols;
        final int rows;
        private final List<Ink> inks = new ArrayList<>();
        private int[] pixels;

        Sheet(int w, int h, int cols, int rows) {
            this.w = w;
            this.h = h;
            this.cols = cols;
            this.rows = rows;
        }

        Sheet add(Ink ink) {
            inks.add(ink);
            return this;
        }

        Sheet add(Shape s) {
            return add(white(s));
        }

        int width() {
            return (w + 1) * cols;
        }

        int height() {
            return h * rows;
        }

        /** How many pictures there are. */
        int count() {
            return inks.size();
        }

        /** Every pixel (alpha, red, green, blue), row by row. Several pictures are drawn at the same time. */
        int[] pixels() {
            if (pixels == null) {
                if (inks.size() > cols * rows) throw new IllegalStateException(inks.size() + " pictures don't fit");
                int[] all = new int[width() * height()];
                IntStream.range(0, inks.size()).parallel().forEach(i -> draw(all, i));
                pixels = all;
            }
            return pixels;
        }

        /** Draws a picture: every pixel is the mean of nine points in it (four in the big ones). */
        private void draw(int[] to, int i) {
            Ink ink = inks.get(i);
            int x0 = i % cols * (w + 1), y0 = i / cols * h, line = width();
            int fine = w > 100 ? 2 : 3;
            double[] o = new double[2];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    double a = 0, g = 0;
                    for (int s = 0; s < fine * fine; s++) {
                        ink.at(((x + (s % fine + 0.5) / fine) / w) * 2 - 1, ((y + (s / fine + 0.5) / fine) / h) * 2 - 1, o);
                        double c = clamp(o[0]);
                        a += c;
                        g += c * clamp(o[1]);
                    }
                    int alpha = (int) Math.round(a / (fine * fine) * 255);
                    if (alpha < 26) continue;
                    int grey = (int) Math.round(g / a * 255);
                    to[(y0 + y) * line + x0 + x] = alpha << 24 | grey * 0x010101;
                }
            }
            // (the last column decides how wide a letter is)
            to[y0 * line + x0 + w] = 0x01000000;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static double sq(double v) {
        return v * v;
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** 0 up to a, 1 from b on, smooth between them (also backwards). */
    private static double smooth(double a, double b, double v) {
        double t = clamp((v - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    private static double hypot(double x, double y) {
        return Math.sqrt(x * x + y * y);
    }

    /** How far a point is from the line between two others. */
    private static double line(double x, double y, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1, dy = y2 - y1, t = clamp(((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy));
        return hypot(x - x1 - t * dx, y - y1 - t * dy);
    }

    private static double angle(double x, double y) {
        return StrictMath.atan2(y, x);
    }

    /** Noise that is the same every time: soft lumps, finer ones on top. */
    private static double lumps(double x, double y, int seed) {
        double sum = 0, a = 0.55;
        for (int o = 0; o < 4; o++) {
            double fx = Math.floor(x), fy = Math.floor(y), u = x - fx, v = y - fy;
            u = u * u * (3 - 2 * u);
            v = v * v * (3 - 2 * v);
            int ix = (int) fx, iy = (int) fy;
            sum += a * ((hash(ix, iy, seed) * (1 - u) + hash(ix + 1, iy, seed) * u) * (1 - v) + (hash(ix, iy + 1, seed) * (1 - u) + hash(ix + 1, iy + 1, seed) * u) * v);
            x = x * 2 + 17.3;
            y = y * 2 + 9.1;
            a *= 0.5;
        }
        return sum;
    }

    private static double hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Lumps that are stretched along a circle: turn = how far around (0 to 1), n = how many there are around it. Its end fits its beginning. */
    private static double around(double turn, int n, double out, int seed) {
        double b = smooth(0.7, 1, turn);
        return lumps(out + 7, turn * n + 20, seed) * (1 - b) + lumps(out + 7, (turn - 1) * n + 20, seed) * b;
    }

    /** A hard shape with a glow around it: d is how far outside of it a point is (below 0: inside). */
    private static double lit(double d, double edge, double glow) {
        double in = smooth(edge, -edge, d);
        return Math.max(in, d > 0 ? 0.5 * StrictMath.exp(-d / glow) : 0.5);
    }

    // ------------------------------------------------------------------ sparks: 32 x 32

    /** The kinds of sparks, in their order on the sheet (LightFont.Spark). */
    static Sheet sparks() {
        Sheet s = new Sheet(32, 32, 8, 3);
        // DOT: a soft light
        s.add((x, y) -> StrictMath.exp(-sq(hypot(x, y) / 0.4)));
        // STAR: four points
        s.add((x, y) -> {
            double v = Math.sqrt(Math.abs(x)) + Math.sqrt(Math.abs(y));
            return Math.max(smooth(1.02, 0.72, v), 0.9 * StrictMath.exp(-sq(hypot(x, y) / 0.26)));
        });
        // FLAME: three tongues of fire, brighter inside
        s.add((x, y, o) -> {
            double d = Math.min(tongue(x, y, 0.1, -0.98, 0.5, 0.16), Math.min(tongue(x, y, -0.5, -0.36, 0.36, -0.1), tongue(x, y, 0.56, -0.18, 0.34, 0.08)));
            double in = tongue(x, y - 0.12, 0.02, -0.4, 0.3, 0.1);
            o[0] = lit(d, 0.05, 0.06);
            o[1] = 0.66 + 0.34 * smooth(0.08, -0.08, in);
        });
        // SNOW: a flake with six arms
        s.add((x, y) -> {
            double r = hypot(x, y), a = Math.abs(((angle(x, y) + 7 * Math.PI) % (Math.PI / 3)) - Math.PI / 6), px = r * StrictMath.cos(Math.PI / 6 - a), py = r * StrictMath.sin(Math.PI / 6 - a);
            double arm = r < 0.92 ? Math.abs(py) - 0.065 : 1;
            double twig = Math.min(line(px, Math.abs(py), 0.42, 0, 0.68, 0.24), line(px, Math.abs(py), 0.66, 0, 0.84, 0.16)) - 0.05;
            return Math.max(smooth(0.05, -0.03, Math.min(arm, twig)), 0.75 * StrictMath.exp(-sq(r / 0.24)));
        });
        // LEAF
        s.add((x, y, o) -> {
            double u = (x - y) * 0.7071, v = (x + y) * 0.7071, w = 0.43 * Math.sqrt(Math.max(0, 1 - sq(u / 0.95))) * (1 - 0.25 * u), d = Math.abs(v) - w;
            o[0] = Math.abs(u) > 0.96 ? 0 : smooth(0.06, -0.04, d);
            double veins = Math.min(Math.abs(v), Math.abs(Math.abs(v) - ((u * 4 + 40) % 1) * 0.25) + 0.03);
            o[1] = 0.62 + 0.38 * smooth(0.02, 0.09, veins);
        });
        // DROP: thick and heavy, with a light on it
        s.add((x, y, o) -> {
            double t = (y + 0.92) / 1.1, d = y > 0.18 ? hypot(x, y - 0.36) - 0.54 : Math.abs(x) - 0.52 * StrictMath.pow(clamp(t), 1.5);
            o[0] = y < -0.92 ? 0 : smooth(0.07, -0.03, d);
            o[1] = 0.7 + 0.3 * smooth(0.3, 0.1, hypot(x + 0.17, y - 0.24)) - 0.25 * smooth(0.35, 0.6, hypot(x, y - 0.36));
        });
        // FEATHER
        s.add((x, y, o) -> {
            double u = (x - y) * 0.7071, v = (x + y) * 0.7071 + 0.12 * u * u, w = 0.27 * Math.sqrt(Math.max(0, 1 - sq((u - 0.1) / 0.85)));
            double cut = ((u * 5.5 - Math.abs(v) * 5 + 40) % 1) < 0.16 && Math.abs(v) > 0.09 ? 1 : 0, quill = u > -1.1 && u < 0.9 ? Math.abs(v) - 0.035 : 1;
            o[0] = Math.max(smooth(0.05, -0.03, Math.abs(v) - w) * (1 - cut), smooth(0.04, -0.02, quill) * (u < -0.95 ? 0 : 1));
            o[1] = quill < 0.01 ? 1 : 0.78 + 0.22 * smooth(-0.6, 0.8, u);
        });
        // ZAP: a little bolt
        s.add((x, y) -> {
            double d = Math.min(Math.min(line(x, y, 0.32, -0.92, -0.24, -0.06), line(x, y, -0.24, -0.06, 0.26, -0.1)), line(x, y, 0.26, -0.1, -0.3, 0.92));
            return lit(d - 0.075, 0.05, 0.12);
        });
        // CRYSTAL: a cut shard
        s.add((x, y, o) -> {
            double u = x * 0.94 + y * 0.34, v = -x * 0.34 + y * 0.94, w = v < -0.35 ? 0.42 * (v + 0.98) / 0.63 : 0.42 * (0.98 - v) / 1.33;
            o[0] = smooth(0.05, -0.03, Math.abs(u) - Math.max(0, w));
            o[1] = u < -0.08 ? 0.72 : u > 0.16 ? 0.55 : 1;
        });
        // SKULL
        s.add((x, y) -> {
            double head = hypot(x * 0.98, y + 0.18) - 0.62, jaw = Math.max(Math.abs(x) - 0.36, Math.abs(y - 0.5) - 0.32), eyes = hypot(Math.abs(x) - 0.27, y + 0.12) - 0.18, nose = hypot(x * 1.5, y - 0.22) - 0.1;
            double teeth = y > 0.5 && Math.abs(Math.abs(x) - 0.13) < 0.035 ? 0 : 1;
            return smooth(0.05, -0.03, Math.min(head, jaw)) * smooth(-0.04, 0.05, eyes) * smooth(-0.03, 0.04, nose) * teeth;
        });
        // BUBBLE
        s.add((x, y) -> {
            double r = hypot(x, y);
            return Math.max(smooth(0.11, 0.03, Math.abs(r - 0.76)), Math.max(r < 0.76 ? 0.16 : 0, smooth(0.2, 0.08, hypot(x + 0.32, y + 0.34))));
        });
        // PETAL
        s.add((x, y, o) -> {
            double t = (y + 0.9) / 1.8, w = t < 0 || t > 1 ? 0 : 0.6 * StrictMath.sin(Math.PI * StrictMath.pow(t, 0.62)), notch = y < -0.7 ? smooth(0.16, 0.02, Math.abs(x)) * 0.9 : 0;
            o[0] = smooth(0.06, -0.03, Math.abs(x) - w) * (1 - notch);
            o[1] = 0.6 + 0.4 * smooth(1, 0.2, t);
        });
        // NOTE
        s.add((x, y) -> {
            double d = Math.min(hypot((x + 0.26) * 0.82, y - 0.6) - 0.27, line(x, y, 0.04, 0.55, 0.04, -0.82) - 0.055);
            return smooth(0.05, -0.02, Math.min(d, line(x, y, 0.04, -0.8, 0.5, -0.28) - 0.09));
        });
        // GEAR
        s.add((x, y) -> {
            double r = hypot(x, y), tooth = StrictMath.cos(angle(x, y) * 8) > 0.05 ? 0.9 : 0.68;
            return smooth(0.04, -0.03, r - tooth) * smooth(-0.03, 0.04, r - 0.28);
        });
        // HEX: a cell of a honeycomb
        s.add((x, y) -> {
            double q = Math.max(Math.abs(y), Math.abs(y) * 0.5 + Math.abs(x) * 0.866);
            return Math.max(smooth(0.13, 0.05, Math.abs(q - 0.72)), q < 0.72 ? 0.3 : 0);
        });
        // CLAW: three cuts
        s.add((x, y) -> {
            double best = 0;
            for (int i = -1; i <= 1; i++) {
                double t = (y + 0.9 + 0.1 * Math.abs(i)) / 1.8, c = 0.5 * i + 0.28 * (t - 0.5) * -1 + 0.12 * StrictMath.sin(t * Math.PI), w = 0.13 * StrictMath.sin(Math.PI * clamp(t));
                best = Math.max(best, smooth(0.05, -0.03, Math.abs(x - c) - w));
            }
            return best;
        });
        // SMOKE
        s.add((x, y, o) -> {
            double r = hypot(x, y), n = lumps(x * 2.1 + 5, y * 2.1 + 5, 3);
            o[0] = 0.85 * smooth(0.95, 0.25, r + (0.5 - n) * 0.9);
            o[1] = 0.55 + 0.45 * n;
        });
        // EMBER: a glowing splinter
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), edge = 0.36 + 0.12 * StrictMath.sin(a * 3 + 1) + 0.09 * StrictMath.sin(a * 5);
            o[0] = lit(r - edge, 0.06, 0.16);
            o[1] = 1;
        });
        // HOLE: light around nothing
        s.add((x, y) -> {
            double r = hypot(x, y);
            return r < 0.5 ? smooth(0.32, 0.5, r) : StrictMath.exp(-sq((r - 0.5) / 0.24));
        });
        // MOON
        s.add((x, y) -> smooth(0.05, -0.03, Math.max(hypot(x, y) - 0.86, 0.72 - hypot(x - 0.42, y + 0.12))));
        // SUN
        s.add((x, y) -> {
            double r = hypot(x, y), ray = Math.abs(((angle(x, y) + 7 * Math.PI) % (Math.PI / 4)) - Math.PI / 8) / (Math.PI / 8);
            return Math.max(smooth(0.42, 0.32, r), r > 0.46 && r < 0.96 ? smooth(0.72 + 0.28 * (r - 0.46) * 2, 0.86 + 0.28 * (r - 0.46) * 2, ray) : 0);
        });
        // RUNE
        s.add((x, y) -> {
            double d = Math.min(Math.min(line(x, y, -0.3, -0.86, -0.3, 0.86), line(x, y, -0.3, -0.8, 0.42, -0.28)), Math.min(line(x, y, 0.42, -0.28, -0.3, 0.16), line(x, y, -0.3, 0.16, 0.4, 0.86)));
            return smooth(0.13, 0.06, d);
        });
        // SWIRL: a curl of wind
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y) + Math.PI, turn = (a / (2 * Math.PI) + r * 1.75 + 10) % 1;
            return r > 0.96 ? 0 : smooth(0.5, 0.2, Math.abs(turn - 0.5) * 2 + 0.12) * smooth(0.98, 0.7, r) * smooth(0, 0.12, r);
        });
        // PIXEL: broken squares
        s.add((x, y) -> {
            int gx = (int) Math.floor((x + 1) * 3), gy = (int) Math.floor((y + 1) * 3);
            boolean on = hash(gx, gy, 11) > 0.52 && Math.abs(x) + Math.abs(y) < 1.45, edge = Math.floorMod((int) Math.floor((x + 1) * 24), 8) == 0 || Math.floorMod((int) Math.floor((y + 1) * 24), 8) == 0;
            return on && !edge ? 1 : 0;
        });
        return s;
    }

    // ------------------------------------------------------------------ glows: 127 x 127

    static Sheet glows() {
        Sheet s = new Sheet(127, 127, 6, 3);
        // GLOW: a big, soft light
        s.add((x, y) -> 0.95 * StrictMath.exp(-sq(hypot(x, y) / 0.52)));
        // FLARE: a light that hurts the eyes
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y), rays = 0;
            for (int i = 0; i < 7; i++) {
                double d = Math.abs(StrictMath.sin((a - i * 0.4488 - 0.3 * hash(i, 1, 5)))) * r, len = 0.55 + 0.45 * hash(i, 2, 5);
                rays = Math.max(rays, smooth(0.045 * (1.1 - r / len), 0, d) * smooth(len, len * 0.3, r));
            }
            return Math.max(StrictMath.exp(-sq(r / 0.3)), 0.85 * rays);
        });
        // ORB: a ball of light with a rim
        s.add((x, y, o) -> {
            double r = hypot(x, y);
            o[0] = r < 0.8 ? 0.72 + 0.28 * smooth(0.55, 0.78, r) : 0.95 * StrictMath.exp(-(r - 0.8) / 0.075);
            o[1] = r < 0.8 ? 0.62 + 0.38 * smooth(0.35, 0.8, r) : 1;
        });
        // SHINE: the light inside an orb
        s.add((x, y) -> Math.max(StrictMath.exp(-sq(hypot(x, y) / 0.3)), 0.75 * StrictMath.exp(-(sq((x + 0.3) / 0.2) + sq((y + 0.36) / 0.13)))));
        // BLAST 1 to 4: a ball of fire that grows, tears open and turns to smoke
        for (int f = 0; f < 4; f++) s.add(blast(f / 3.0));
        // PUFF: a cloud of smoke or dust
        s.add((x, y, o) -> {
            double r = hypot(x, y), n = lumps(x * 2.6 + 3, y * 2.6 + 3, 31);
            o[0] = 0.8 * smooth(0.98, 0.3, r + (0.5 - n) * 0.85);
            o[1] = 0.45 + 0.6 * n - 0.2 * y;
        });
        // SPLASH: what flies off a hit
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y), best = StrictMath.exp(-sq(r / 0.2));
            for (int i = 0; i < 11; i++) {
                double at = i * 0.5712 + 0.35 * hash(i, 4, 6), len = 0.5 + 0.48 * hash(i, 5, 6), da = Math.abs(((a - at) % (2 * Math.PI) + 3 * Math.PI) % (2 * Math.PI) - Math.PI), w = 0.13 * (r / len) * (1.02 - r / len) + 0.012;
                if (r < len && r > 0.12) best = Math.max(best, smooth(w, w * 0.4, da * r));
            }
            return best;
        });
        // SPLAT: something wet that hit the ground
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), d = r - 0.42 - 0.1 * lumps(StrictMath.cos(a) * 2 + 4, StrictMath.sin(a) * 2 + 4, 87);
            for (int i = 0; i < 9; i++) {
                double b = i * 0.698 + 0.4 * hash(i, 1, 88), len = 0.55 + 0.35 * hash(i, 2, 88), w = 0.05 + 0.07 * hash(i, 3, 88), cx = len * StrictMath.cos(b), cy = len * StrictMath.sin(b);
                d = Math.min(d, Math.min(hypot(x - cx, y - cy) - w, line(x, y, 0, 0, cx, cy) - w * 0.42));
            }
            o[0] = smooth(0.025, -0.02, d) * 0.92;
            o[1] = 0.72 + 0.28 * smooth(0.1, 0, Math.abs(d + 0.06)) - 0.15 * smooth(0, -0.4, d);
        });
        // HALO: a soft ring
        s.add((x, y) -> {
            double r = hypot(x, y);
            return Math.max(0.9 * StrictMath.exp(-sq((r - 0.62) / 0.13)), 0.4 * StrictMath.exp(-sq(r / 0.5)));
        });
        // DISC: a full, dark ball that nothing shines through
        s.add((x, y) -> {
            double r = hypot(x, y);
            return r < 0.84 ? 1 : StrictMath.exp(-(r - 0.84) / 0.05);
        });
        // SHELL: a bubble of light around something, almost clear in the middle
        s.add((x, y) -> {
            double r = hypot(x, y), n = lumps(x * 3 + 2, y * 3 + 2, 71);
            return r > 0.95 ? smooth(1, 0.95, r) * 0.9 : 0.1 + 0.8 * StrictMath.pow(r / 0.95, 5) + 0.16 * smooth(0.55, 0.75, n) + 0.3 * StrictMath.exp(-(sq((x + 0.42) / 0.2) + sq((y + 0.48) / 0.14)));
        });
        // SKULL, a big one: it looks at you
        s.add((x, y, o) -> {
            double ax = Math.abs(x), brow = hypot(x * 0.96, (y + 0.24) * 1.02) - 0.68, cheek = Math.max(ax - 0.44, Math.abs(y - 0.3) - 0.24) - 0.06 * smooth(0.6, 0.2, y), jaw = Math.max(ax - 0.36 + 0.1 * smooth(0.6, 0.9, y), Math.abs(y - 0.66) - 0.24);
            double head = Math.min(brow, Math.min(cheek, jaw));
            // (eyes that are pulled down on the inside, so it looks angry)
            double ex = ax - 0.3, ey = y + 0.08 + 0.35 * (0.3 - ax), eyes = hypot(ex * 0.95, ey * 1.2) - 0.2, nose = Math.max(ax * 1.7 - (y - 0.12) * 0.75, Math.abs(y - 0.24) - 0.13);
            double teeth = y > 0.5 && y < 0.82 && (Math.abs(ax - 0.09) < 0.022 || Math.abs(ax - 0.24) < 0.022) || Math.abs(y - 0.655) < 0.02 && ax < 0.34 ? 0 : 1;
            o[0] = lit(head, 0.03, 0.07) * smooth(-0.03, 0.03, eyes) * smooth(-0.02, 0.03, nose) * teeth;
            // (and light deep in the eyes)
            o[0] = Math.max(o[0], 0.95 * StrictMath.exp(-(sq(ex / 0.07) + sq(ey / 0.07))));
            o[1] = 0.7 + 0.3 * smooth(-0.02, -0.3, head) - 0.18 * lumps(x * 4 + 3, y * 4 + 3, 81) + 0.1;
        });
        // EYE: wide open, with a slit
        s.add((x, y, o) -> {
            double lid = Math.max(hypot(x, y - 0.55) - 1.08, hypot(x, y + 0.55) - 1.08), r = hypot(x, y), a = angle(x, y), slit = Math.abs(x) - 0.075 * Math.sqrt(Math.max(0, 1 - sq(y / 0.4)));
            double iris = r < 0.43 ? 0.72 + 0.28 * lumps(StrictMath.cos(a) * 5 + 9, r * 3, 83) : 0;
            double open = smooth(0.02, -0.02, lid);
            o[0] = Math.max(lit(Math.abs(lid) - 0.025, 0.025, 0.05), open * Math.max(iris, r < 0.43 ? 0 : 0.22 + 0.2 * StrictMath.exp(-(r - 0.43) / 0.1)));
            if (r < 0.42 && Math.abs(y) < 0.4) o[0] *= smooth(-0.01, 0.03, slit);
            o[1] = 1;
        });
        // TARGET: somebody is marked
        s.add((x, y) -> {
            double r = hypot(x, y), a = Math.abs(((angle(x, y) + 4 * Math.PI) % (Math.PI / 2)) - Math.PI / 4), best = r > 0.3 ? smooth(0.05, 0.02, Math.abs(r - 0.66)) * smooth(0.18, 0.3, Math.PI / 4 - a) : 0;
            double tip = Math.min(Math.abs(x), Math.abs(y)), far = Math.max(Math.abs(x), Math.abs(y));
            best = Math.max(best, far > 0.42 && far < 0.98 ? smooth(0.02, 0, tip - 0.11 * (far - 0.42) / 0.56) : 0);
            return Math.max(best, smooth(0.09, 0.05, r));
        });
        // RIFT: space torn open
        s.add((x, y, o) -> {
            double edge = 0.05 * StrictMath.sin(y * 9 + 1) + 0.05 * StrictMath.sin(y * 21), w = 0.3 * StrictMath.pow(Math.max(0, 1 - sq(y / 0.97)), 0.8), d = Math.abs(x - edge) - w * (0.85 + 0.3 * lumps(3, y * 5 + 6, 85));
            o[0] = d < -0.09 ? 0.93 : d < 0 ? 1 : 0.7 * StrictMath.exp(-d / 0.09) * smooth(1, 0.8, Math.abs(y));
            o[1] = d < -0.09 ? 0.04 + 0.1 * smooth(-0.3, -0.09, d) : 1;
        });
        return s;
    }

    /** One moment of an explosion (0 = it starts, 1 = only smoke is left): a ball of fire that swells, tears open and cools down. */
    private static Ink blast(double age) {
        double size = 0.5 + 0.42 * StrictMath.pow(age, 0.7);
        return (x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), ca = StrictMath.cos(a), sa = StrictMath.sin(a);
            // its edge bulges, and what is in it bulges with it
            double edge = size * (0.74 + 0.24 * bulge(ca * 1.5 + 5, sa * 1.5 + 5, 101) + 0.12 * lumps(ca * 4 + 5, sa * 4 + 5, 102)), q = r / edge;
            double k = 2.7 / size, n = bulge(x * k + 5 - ca * q * 0.8, y * k + 5 - sa * q * 0.8 + age, 103), fire = 0.65 * n + 0.35 * lumps(x * k * 2.2 + 4, y * k * 2.2 + 4, 104);
            double heat = 1.25 - 0.55 * q * q - 0.75 * age, holes = age < 0.3 ? 0 : smooth(0.36 + 0.3 * age, 0.22 + 0.3 * age, fire + 0.18 * (1 - q)) * age;
            o[0] = smooth(1, 0.86, q) * (1 - 0.95 * holes) * (1 - 0.22 * age);
            // (light around it while it is hot)
            if (age < 0.6) o[0] = Math.max(o[0], (0.62 - age * 0.8) * StrictMath.exp(-Math.max(0, r - edge * 0.92) / (0.13 * size / 0.5)));
            o[1] = q > 1 ? 1 : heat * (0.42 + 0.85 * fire) + 0.12;
        };
    }

    /** Noise like the top of a cloud: round bulges with dark lines between them. */
    private static double bulge(double x, double y, int seed) {
        double best = 9, second = 9;
        int fx = (int) Math.floor(x), fy = (int) Math.floor(y);
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                double d = hypot(fx + i + 0.15 + 0.7 * hash(fx + i, fy + j, seed) - x, fy + j + 0.15 + 0.7 * hash(fx + i, fy + j, seed + 1) - y);
                if (d < best) {
                    second = best;
                    best = d;
                } else if (d < second) second = d;
            }
        }
        return clamp(1.05 - best * best * 1.1) * (0.6 + 0.4 * smooth(0, 0.3, second - best));
    }

    // ------------------------------------------------------------------ rings and magic circles: 255 x 255 (with the empty column 256, the most a letter may have)

    static Sheet rings() {
        Sheet s = new Sheet(255, 255, 4, 4);
        // RING: a thin, sharp ring with light around it
        s.add((x, y) -> {
            double d = Math.abs(hypot(x, y) - 0.9);
            return Math.max(smooth(0.016, 0.006, d), 0.55 * StrictMath.exp(-d / 0.03));
        });
        // WAVE: a shock wave, hard outside and soft inside
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y), n = lumps(StrictMath.cos(a) * 4 + 8, StrictMath.sin(a) * 4 + 8, 41), edge = 0.93 - 0.05 * n;
            return r > edge ? smooth(edge + 0.03, edge, r) : StrictMath.pow(clamp((r - 0.42 - 0.2 * n) / (edge - 0.42 - 0.2 * n)), 2.4) * (0.75 + 0.25 * n);
        });
        // ARCS: a ring of power that turns: long and short arcs
        s.add((x, y) -> {
            double r = hypot(x, y), t = (angle(x, y) / (2 * Math.PI) + 1.5) % 1, best = 0;
            double[][] arcs = {{0.92, 0.0, 0.3, 0.028}, {0.92, 0.36, 0.62, 0.028}, {0.92, 0.7, 0.94, 0.028}, {0.8, 0.12, 0.5, 0.014}, {0.8, 0.6, 0.88, 0.014}, {0.72, 0.3, 0.42, 0.02}, {0.72, 0.8, 0.95, 0.02}};
            for (double[] c : arcs) if (t > c[1] && t < c[2]) best = Math.max(best, smooth(c[3] + 0.018, c[3] * 0.5, Math.abs(r - c[0])) * smooth(0, 0.03, t - c[1]) * smooth(0, 0.03, c[2] - t));
            return Math.max(best, 0.45 * StrictMath.exp(-Math.abs(r - 0.92) / 0.04));
        });
        // POOL: light on the ground
        s.add((x, y) -> {
            double r = hypot(x, y), n = lumps(x * 3 + 4, y * 3 + 4, 43);
            return Math.max(0.62 * smooth(1, 0.15, r + (0.5 - n) * 0.35), 0.85 * StrictMath.exp(-sq((r - 0.86) / 0.05)) * (0.4 + 0.6 * n));
        });
        // STAR5 and STAR7: what is drawn on the ground before something comes
        s.add((x, y) -> Math.max(star(x, y, 5, 2, 0.93, 0.016, 0), 0.4 * star(x, y, 5, 2, 0.93, 0.05, 0)));
        s.add((x, y) -> Math.max(star(x, y, 7, 3, 0.93, 0.014, 0), 0.4 * star(x, y, 7, 3, 0.93, 0.045, 0)));
        // CRACKS: the ground breaks open
        List<double[]> cracks = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            double a = i * 0.698 + 0.5 * hash(i, 1, 95), px = 0, py = 0, len = 0.6 + 0.36 * hash(i, 2, 95);
            for (int k = 1; k <= 5; k++) {
                double b = a + (hash(i, k, 96) - 0.5) * 0.8, nx = StrictMath.cos(b) * len * k / 5, ny = StrictMath.sin(b) * len * k / 5, side = b + (k == 2 ? 0.9 : -0.9);
                cracks.add(new double[]{px, py, nx, ny, 1.25 - k / 5.0});
                if (k == 2 || k == 3) cracks.add(new double[]{nx, ny, nx + 0.2 * StrictMath.cos(side), ny + 0.2 * StrictMath.sin(side), 0.5});
                px = nx;
                py = ny;
            }
        }
        s.add((x, y) -> {
            double d = 9;
            for (double[] c : cracks) d = Math.min(d, line(x, y, c[0], c[1], c[2], c[3]) / c[4]);
            return Math.max(smooth(0.035, 0.015, d), 0.5 * StrictMath.exp(-d / 0.05) * smooth(1, 0.5, hypot(x, y)));
        });
        // WHIRL: everything turns around the middle and falls in
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), t = (a / (2 * Math.PI) * 3 - StrictMath.log(r + 0.04) * 1.35 + 40) % 1, n = lumps(StrictMath.cos(a) * 3 + 5, StrictMath.sin(a) * 3 + 5 + r * 4, 97);
            o[0] = r > 0.98 ? 0 : smooth(0.98, 0.6, r) * smooth(0.06, 0.2, r) * (0.18 + 0.85 * smooth(0.5, 0.08, Math.abs(t - 0.5)) * (0.55 + 0.6 * n));
            o[1] = 0.6 + 0.4 * smooth(0.9, 0.2, r);
        });
        // CUT: the edge of a blade that flies towards the top of the picture, and the air it tears open behind it
        s.add((x, y, o) -> {
            double ax = Math.abs(x), edge = -0.86 + 0.9 * x * x, back = y - edge, tip = ax >= 1 ? 0 : StrictMath.pow(1 - ax * ax * ax, 0.7);
            double air = 0.75 * StrictMath.exp(-Math.max(0, back) / (0.05 + 0.24 * tip)) * (0.45 + 0.75 * lumps(x * 14 + 5, y * 1.6 + 5, 111)) * smooth(1.15 * tip, 0.3 * tip, back);
            o[0] = tip * (back < 0 ? 0.7 * StrictMath.exp(back / 0.025) : Math.max(smooth(0.11 * tip + 0.012, 0.035 * tip, back), air));
            o[1] = back < 0.1 ? 1 : 0.7;
        });
        // FAN: what is breathed or blown out of the bottom of the picture
        s.add((x, y, o) -> {
            double r = hypot(x, 1 - y) / 2, a = StrictMath.atan2(x, 1.02 - y) / 0.4636, n = lumps(a * 5 + 8, r * 4.5 + 3, 113), fine = lumps(a * 13 + 8, r * 3 + 3, 114);
            double side = smooth(1, 0.55, Math.abs(a) + 0.25 * (0.5 - n)), out = smooth(1, 0.55, r + 0.3 * (0.5 - n));
            o[0] = r < 0.02 ? 0 : side * out * smooth(0, 0.1, r) * (0.3 + 0.95 * fine * (0.6 + n));
            o[1] = clamp(1.15 - 0.55 * r - 0.35 * Math.abs(a) * r + 0.3 * (n - 0.5));
        });
        // SAW: blades that turn around a middle
        s.add((x, y, o) -> {
            double r = hypot(x, y), t = ((angle(x, y) / (2 * Math.PI) + 2) * 4 + r * 1.5) % 1, w = 0.52 * smooth(0.98, 0.3, r), d = t - w;
            double blade = r > 0.26 && r < 0.97 && t < w ? smooth(0, 0.05, t) * smooth(0, -0.08, d) : 0, trail = r > 0.3 && r < 0.95 ? 0.55 * StrictMath.exp(-Math.max(0, d) / 0.16) * smooth(0.95, 0.6, r) : 0;
            o[0] = Math.max(Math.max(blade, trail), smooth(0.03, 0.012, Math.abs(r - 0.25)));
            o[1] = blade > 0.5 ? 0.62 + 0.38 * smooth(0.16, 0, t) + 0.2 * smooth(0.1, 0, -d) : 0.85;
        });
        // WING 1 and 2: a wing of light, wide open: the right one, and the left one (it grows out of the side of the picture)
        List<double[]> feathers = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            int n = 11 - 2 * row;
            for (int i = 0; i < n; i++) {
                // from the arm of the wing, which goes up and out, down and to the side
                double t = (i + 0.5) / n, turn = 1.62 - 1.42 * t * t;
                feathers.add(new double[]{0.05 + 0.86 * t, 0.16 - 0.95 * StrictMath.sin(t * 2.1) * (0.8 - 0.12 * t), StrictMath.cos(turn), StrictMath.sin(turn), (0.98 - 0.26 * row) * (0.62 + 0.38 * StrictMath.sin(t * 2.6 + 0.25)), row});
            }
        }
        double[][] bones = new double[13][];
        for (int i = 0; i < bones.length; i++) {
            double t = i / 12.0;
            bones[i] = new double[]{0.05 + 0.86 * t, 0.16 - 0.95 * StrictMath.sin(t * 2.1) * (0.8 - 0.12 * t), 0.05 * (1 - 0.5 * t)};
        }
        for (int left = 0; left < 2; left++) {
            double way = left == 0 ? 1 : -1;
            s.add((x0, y0, o) -> {
                double ax = 0.02 + 0.7 * (way * x0 + 1), y = y0 * 1.16 + 0.02, best = 0, shade = 1;
                for (double[] f : feathers) {
                    double u = (ax - f[0]) * f[2] + (y - f[1]) * f[3], v = -(ax - f[0]) * f[3] + (y - f[1]) * f[2], k = u / f[4];
                    if (k < -0.05 || k > 1 || Math.abs(v) > 0.2) continue;
                    double w = 0.058 * (1 + 0.4 * f[5]) * Math.sqrt(Math.max(0, 1 - Math.max(0, k) * k * k)), d = Math.abs(v - 0.05 * k * k) - w, a = smooth(0.01, -0.006, d) * (0.95 - 0.3 * k);
                    if (a < best * 0.7) continue;
                    shade = 0.6 + 0.4 * smooth(-w, 0, d) + 0.14 * f[5];
                    best = Math.max(best, a);
                }
                // the arm itself, over the feathers
                double arm = 9;
                for (int i = 0; i + 1 < bones.length; i++) arm = Math.min(arm, line(ax, y, bones[i][0], bones[i][1], bones[i + 1][0], bones[i + 1][1]) - bones[i][2]);
                double on = smooth(0.01, -0.006, arm);
                o[0] = Math.max(best, on);
                o[1] = shade * (1 - on) + on * (0.8 + 0.2 * smooth(0, -0.04, arm));
            });
        }
        return s;
    }

    // ------------------------------------------------------------------ the zodiac: 127 x 127, and floors: 255 x 255 (2.10.0)

    /** Points along an arc (angles go clockwise from the right, because y goes down). */
    private static double[][] arc(double cx, double cy, double rx, double ry, double from, double to) {
        int n = Math.max(3, (int) Math.ceil(Math.abs(to - from) * 3.5));
        double[][] out = new double[n + 1][];
        for (int i = 0; i <= n; i++) {
            double a = from + (to - from) * i / n;
            out[i] = new double[]{cx + rx * StrictMath.cos(a), cy + ry * StrictMath.sin(a)};
        }
        return out;
    }

    private static double[][] path(double... xy) {
        double[][] out = new double[xy.length / 2][];
        for (int i = 0; i < out.length; i++) out[i] = new double[]{xy[2 * i], xy[2 * i + 1]};
        return out;
    }

    /** A sign that is written with light. */
    private static Shape written(double[][]... paths) {
        return (x, y) -> {
            double d = 9;
            for (double[][] p : paths) for (int i = 0; i + 1 < p.length; i++) d = Math.min(d, line(x, y, p[i][0], p[i][1], p[i + 1][0], p[i + 1][1]));
            return lit(d - 0.055, 0.03, 0.1);
        };
    }

    /** The twelve signs of the zodiac, from Aries to Pisces. */
    static Sheet zodiac() {
        double pi = Math.PI;
        Sheet s = new Sheet(127, 127, 4, 3);
        s.add(written(path(0, 0.8, 0, -0.25), arc(-0.33, -0.25, 0.33, 0.4, 0, -pi - 0.9), arc(0.33, -0.25, 0.33, 0.4, pi, 2 * pi + 0.9)));
        s.add(written(arc(0, 0.33, 0.43, 0.43, 0, 2 * pi), arc(0, -0.66, 0.55, 0.56, 0.05, pi - 0.05)));
        s.add(written(path(-0.26, -0.55, -0.26, 0.55), path(0.26, -0.55, 0.26, 0.55), arc(0, -1.36, 0.95, 0.82, 0.86, pi - 0.86), arc(0, 1.36, 0.95, 0.82, -0.86, -pi + 0.86)));
        s.add(written(arc(-0.44, -0.2, 0.2, 0.2, 0, 2 * pi), arc(0.44, 0.2, 0.2, 0.2, 0, 2 * pi), arc(0.06, -0.14, 0.7, 0.46, -pi, -0.35), arc(-0.06, 0.14, 0.7, 0.46, 0, pi - 0.35)));
        s.add(written(arc(-0.44, 0.2, 0.2, 0.2, 0, 2 * pi), arc(0.02, -0.3, 0.42, 0.42, 2.45, 2 * pi + 0.35), path(0.42, -0.16, 0.24, 0.45), arc(0.46, 0.5, 0.22, 0.22, pi + 0.2, 0.2)));
        s.add(written(path(-0.7, -0.5, -0.6, -0.4, -0.6, 0.5), arc(-0.42, -0.35, 0.18, 0.2, -pi, 0), path(-0.24, -0.35, -0.24, 0.5), arc(-0.06, -0.35, 0.18, 0.2, -pi, 0), path(0.12, -0.35, 0.12, 0.45, 0.26, 0.72),
                arc(0.32, -0.02, 0.24, 0.28, -pi + 0.4, 0.4), path(0.54, 0.09, 0.3, 0.45, -0.02, 0.78)));
        s.add(written(path(-0.75, 0.62, 0.75, 0.62), path(-0.75, 0.28, -0.3, 0.28), arc(0, -0.06, 0.44, 0.44, 2.3, 2 * pi + 0.84), path(0.3, 0.28, 0.75, 0.28)));
        s.add(written(path(-0.72, -0.5, -0.62, -0.4, -0.62, 0.5), arc(-0.44, -0.35, 0.18, 0.2, -pi, 0), path(-0.26, -0.35, -0.26, 0.5), arc(-0.08, -0.35, 0.18, 0.2, -pi, 0), path(0.1, -0.35, 0.1, 0.4),
                arc(0.34, 0.4, 0.24, 0.24, pi, 0.4), path(0.56, 0.5, 0.74, 0.3), path(0.5, 0.26, 0.76, 0.26, 0.78, 0.52)));
        s.add(written(path(-0.66, 0.66, 0.66, -0.66), path(0.1, -0.68, 0.68, -0.68, 0.68, -0.1), path(-0.5, 0.02, -0.02, 0.5)));
        s.add(written(path(-0.76, -0.52, -0.62, -0.42, -0.42, 0.3, -0.14, -0.42, 0, -0.42, 0.04, 0.3), arc(0.32, 0.26, 0.28, 0.28, -pi, pi), path(0.04, 0.3, -0.04, 0.62, -0.24, 0.78)));
        double[][] wave = {{-0.8, 0.13}, {-0.48, -0.14}, {-0.24, 0.13}, {0.08, -0.14}, {0.32, 0.13}, {0.64, -0.14}, {0.82, 0.06}}, up = new double[7][], down = new double[7][];
        for (int i = 0; i < wave.length; i++) {
            up[i] = new double[]{wave[i][0], wave[i][1] - 0.26};
            down[i] = new double[]{wave[i][0], wave[i][1] + 0.26};
        }
        s.add(written(up, down));
        s.add(written(arc(-1.0, 0, 0.72, 0.95, -0.85, 0.85), arc(1.0, 0, 0.72, 0.95, pi - 0.85, pi + 0.85), path(-0.6, 0, 0.6, 0)));
        return s;
    }

    /** What lies on the ground (or stands in the air) as big as an ability is: the face of a clock, a grid, black ice and sand. */
    static Sheet floors() {
        Sheet s = new Sheet(255, 255, 4, 1);
        // CLOCK: rings, sixty minutes and the hours in Roman numbers, each of them read from the middle
        String[] hours = {"XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y) + Math.PI / 2, best = Math.max(smooth(0.014, 0.004, Math.abs(r - 0.95)), Math.max(smooth(0.01, 0.003, Math.abs(r - 0.9)), smooth(0.012, 0.004, Math.abs(r - 0.58))));
            double minute = ((a / (2 * Math.PI) * 60 + 120.5) % 1 - 0.5) / 60 * 2 * Math.PI * r;
            if (r > 0.9 && r < 0.95) best = Math.max(best, smooth(0.011, 0.005, Math.abs(minute)));
            int hour = Math.floorMod((int) Math.round(a / (2 * Math.PI) * 12), 12);
            double at = hour * Math.PI / 6 - Math.PI / 2, u = (-x * StrictMath.sin(at) + y * StrictMath.cos(at)), v = 0.74 - (x * StrictMath.cos(at) + y * StrictMath.sin(at));
            if (Math.abs(v) < 0.16) {
                String h = hours[hour];
                double[] wide = new double[h.length()];
                double all = 0, d = 9;
                for (int i = 0; i < wide.length; i++) all += wide[i] = h.charAt(i) == 'I' ? 0.055 : 0.11;
                double left = -all / 2;
                for (int i = 0; i < wide.length; i++) {
                    double m = left + wide[i] / 2, w = 0.042;
                    d = Math.min(d, switch (h.charAt(i)) {
                        case 'I' -> line(u, v, m, -0.1, m, 0.1);
                        case 'V' -> Math.min(line(u, v, m - w, -0.1, m, 0.1), line(u, v, m + w, -0.1, m, 0.1));
                        default -> Math.min(line(u, v, m - w, -0.1, m + w, 0.1), line(u, v, m + w, -0.1, m - w, 0.1));
                    });
                    left += wide[i];
                }
                best = Math.max(best, Math.max(smooth(0.016, 0.008, d), 0.4 * StrictMath.exp(-d / 0.02)));
            }
            return Math.max(best, r < 0.97 ? 0.13 + 0.1 * smooth(0.6, 0.2, r) : 0);
        });
        // GRID: a square of fine lines with bright corners
        s.add((x, y) -> {
            double ax = Math.abs(x), ay = Math.abs(y), far = Math.max(ax, ay);
            if (far > 0.98) return 0;
            double cell = Math.min(Math.abs((x + 1) * 5 - Math.rint((x + 1) * 5)), Math.abs((y + 1) * 5 - Math.rint((y + 1) * 5))) / 5;
            double corner = Math.min(ax, ay) > 0.7 ? smooth(0.05, 0.03, Math.abs(far - 0.92)) : 0;
            return Math.max(Math.max(corner, smooth(0.025, 0.012, Math.abs(far - 0.94))), Math.max(0.55 * smooth(0.012, 0.005, cell), 0.13));
        });
        // ICE: dark and smooth, with frost at its edge and white cracks in it
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), edge = 0.93 - 0.1 * lumps(StrictMath.cos(a) * 3 + 6, StrictMath.sin(a) * 3 + 6, 121), n = lumps(x * 3 + 7, y * 3 + 7, 122), fine = lumps(x * 9 + 7, y * 9 + 7, 123);
            double crack = Math.min(Math.abs(n - 0.47), Math.abs(lumps(x * 2.2 + 21, y * 2.2 + 3, 124) - 0.5)), frost = smooth(edge - 0.3, edge, r + 0.2 * (fine - 0.5));
            o[0] = smooth(edge + 0.01, edge - 0.02, r) * Math.max(0.62, Math.max(frost, smooth(0.022, 0.006, crack)));
            o[1] = Math.max(0.24 + 0.16 * n, Math.max(frost * (0.75 + 0.3 * fine), smooth(0.02, 0.004, crack)));
        });
        // SAND: ripples of the wind
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), edge = 0.95 - 0.12 * lumps(StrictMath.cos(a) * 4 + 6, StrictMath.sin(a) * 4 + 6, 131), n = lumps(x * 2 + 5, y * 2 + 5, 132);
            double ripple = 0.5 + 0.5 * StrictMath.sin(y * 26 + 9 * n + 3 * StrictMath.sin(x * 4)), grain = hash((int) Math.floor((x + 1) * 127), (int) Math.floor((y + 1) * 127), 133);
            o[0] = smooth(edge, edge - 0.16, r + 0.1 * (grain - 0.5)) * 0.97;
            o[1] = 0.62 + 0.26 * ripple + 0.12 * grain;
        });
        return s;
    }

    // ------------------------------------------------------------------ the wonders of Void and Eclipse: 255 x 255 (2.10.0)

    /** What only the two grandest powers have: the sun's corona, light that falls into a black hole, a throat full of teeth... */
    static Sheet wonders() {
        Sheet s = new Sheet(255, 255, 4, 2);
        // CORONA: flames all around something half as wide as the picture
        s.add((x, y, o) -> {
            double r = hypot(x, y), q = (r - 0.5) / 0.49, a = angle(x, y) + 0.42 * q, ca = StrictMath.cos(a), sa = StrictMath.sin(a);
            double tall = 0.18 + 1.05 * StrictMath.pow(lumps(ca * 3.4 + 9, sa * 3.4 + 9, 201), 1.5), tongue = lumps(ca * 9 + 20 + q, sa * 9 + 20 - q, 202), fine = lumps(ca * 22 + 40 + q * 2, sa * 22 + 40, 203);
            double fire = smooth(tall * 1.15, tall * 0.35, q + 0.35 * (0.5 - tongue)) * (0.4 + 0.95 * (0.6 * tongue + 0.4 * fine));
            o[0] = q < -0.06 ? 0 : q < 0 ? smooth(-0.06, 0, q) : Math.max(fire * smooth(1, 0.86, q), StrictMath.exp(-q / 0.055));
            o[1] = clamp(1.1 - 0.62 * q / Math.max(0.2, tall) + 0.25 * (fine - 0.5));
        });
        // STREAMERS: the long, silky light around an eclipse, as nobody ever sees it otherwise
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), ca = StrictMath.cos(a), sa = StrictMath.sin(a), far = StrictMath.pow(lumps(ca * 1.7 + 6, sa * 1.7 + 6, 211), 1.6), silk = lumps(ca * 26 + 40, sa * 26 + 40, 212), soft = lumps(ca * 8 + 20, sa * 8 + 20, 213);
            double q = Math.max(0, r - 0.25), light = StrictMath.exp(-q / (0.05 + 0.5 * far)) * (0.3 + 0.55 * soft + 0.75 * silk * smooth(0, 0.2, q));
            o[0] = r < 0.235 ? 0 : Math.max(light * smooth(1, 0.8, r), smooth(0.02, 0.006, Math.abs(r - 0.25)));
            o[1] = clamp(1.12 - 0.5 * q);
        });
        // ACCRETION: what falls into a black hole, seen from above: it glows brightest right before it is gone
        s.add((x, y, o) -> {
            double r = hypot(x, y), turn = ((angle(x, y) + 2.1 * StrictMath.log(r + 0.02)) / (2 * Math.PI) + 40) % 1, n = around(turn, 3, r * 13, 221), fine = around(turn, 5, r * 36, 222);
            double streak = 0.58 * n + 0.42 * fine, body = smooth(0.3, 0.34, r) * smooth(1, 0.42, r + 0.34 * (0.5 - n)) * (0.12 + 1.35 * smooth(0.28, 0.72, streak));
            o[0] = Math.max(body, r > 0.29 ? StrictMath.exp(-sq((r - 0.345) / 0.022)) : 0);
            o[1] = clamp(1.25 - 0.85 * (r - 0.32) + 0.5 * (streak - 0.5));
        });
        // LENS: light that a black hole bends around itself, a thin ring, and over it what is really behind it
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y), up = Math.max(0, -StrictMath.sin(a)), down = Math.max(0, StrictMath.sin(a)), n = lumps(StrictMath.cos(a) * 3 + r * 13 + 9, StrictMath.sin(a) * 3 + 9 - r * 9, 231);
            double wide = 0.035 + 0.24 * StrictMath.pow(up, 0.8) + 0.08 * down, q = (r - 0.53) / wide, arch = r < 0.525 ? 0 : smooth(1.1, 0.1, q) * (0.35 + 0.85 * n) * smooth(0, 0.08, r - 0.525);
            o[0] = Math.max(Math.max(smooth(0.016, 0.005, Math.abs(r - 0.5)), 0.75 * StrictMath.exp(-Math.abs(r - 0.5) / 0.028)), arch * smooth(0.99, 0.86, r));
            o[1] = clamp(1.1 - 0.4 * Math.max(0, q));
        });
        // THROAT: down into something that is hungry
        s.add((x, y, o) -> {
            double r = hypot(x, y), a = angle(x, y) + 4 * Math.PI, n = lumps(x * 5 + 7, y * 5 + 7, 241), g = 0.52 * StrictMath.pow(clamp(r), 1.4) * (0.45 + n);
            // folds that run down into it, and rings of muscle around it
            g *= 0.62 + 0.38 * StrictMath.cos(a * 18 + 5 * r) * smooth(0.12, 0.5, r);
            g *= 0.75 + 0.25 * StrictMath.cos(StrictMath.log(r + 0.03) * 17);
            double[][] rows = {{0.965, 0.3, 18, 0}, {0.68, 0.22, 14, 0.5}, {0.46, 0.155, 11, 0.2}, {0.3, 0.1, 8, 0.7}};
            for (double[] row : rows) {
                double part = 2 * Math.PI / row[2], turn = (a / part + row[3]) % 1 - 0.5, tip = (row[0] - r) / row[1], bow = 0.1 * StrictMath.sin(tip * 2.6), w = 0.33 * StrictMath.pow(clamp(1 - tip), 0.62);
                turn -= bow;
                if (tip < 0 || tip > 1 || Math.abs(turn) > w) continue;
                // (light on one side of every tooth, shadow on the other, and dark where it grows out)
                g = (0.55 + 0.42 * smooth(w, -w, turn)) * (0.5 + 0.5 * smooth(0, 0.35, tip)) * (0.35 + 0.65 * row[0]) + 0.1 * smooth(0.6, 1, tip);
            }
            o[0] = smooth(1, 0.965, r);
            o[1] = clamp(g * smooth(0.05, 0.28, r));
        });
        // SUNWHEEL: rays, straight ones and ones that burn, between rings with signs
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y) + 4 * Math.PI, best = Math.max(Math.max(smooth(0.018, 0.006, Math.abs(r - 0.965)), smooth(0.012, 0.004, Math.abs(r - 0.915))), Math.max(smooth(0.014, 0.005, Math.abs(r - 0.76)), smooth(0.014, 0.005, Math.abs(r - 0.33))));
            // twelve suns between the outer rings, and a line between each two
            double part = Math.PI / 6, u = (((a / part) % 1) - 0.5) * part * 0.838, v = r - 0.838, sun = hypot(u, v), beam = angle(u, v);
            best = Math.max(best, Math.max(smooth(0.034, 0.026, sun), smooth(0.012, 0.004, Math.abs(sun - 0.052) + 0.02 * smooth(0.2, -0.2, StrictMath.cos(beam * 8)))));
            double w = (((a / part + 0.5) % 1) - 0.5) * part * r;
            if (r > 0.785 && r < 0.89) best = Math.max(best, smooth(0.011, 0.004, Math.abs(w)));
            // eight straight rays and eight burning ones
            double eighth = Math.PI / 4, q = (r - 0.33) / 0.41;
            if (q > 0 && q < 1) {
                double ray = Math.abs(((a / eighth) % 1) - 0.5) * eighth * r, wave = Math.abs((((a + 0.13 * StrictMath.sin(q * 9.5)) / eighth + 0.5) % 1) - 0.5) * eighth * r, thick = 0.105 * (1 - q), thin = 0.062 * StrictMath.pow(1 - q, 0.7);
                best = Math.max(best, Math.max(ray < thick ? 0.45 + 0.55 * smooth(0.018, 0.004, thick - ray) + 0.4 * smooth(0.012, 0.003, ray) : 0, smooth(0.012, -0.004, wave - thin) * 0.92));
            }
            // its heart: a star in a ring, and light in the middle
            best = Math.max(best, r < 0.33 ? Math.max(star(x, y, 8, 3, 0.31, 0.011, 0), Math.max(smooth(0.012, 0.004, Math.abs(r - 0.13)), 0.95 * StrictMath.exp(-sq(r / 0.075)))) : 0);
            return Math.max(best, r < 0.965 ? 0.12 + 0.14 * smooth(0.5, 0, Math.abs(r - 0.55)) : 0.45 * StrictMath.exp(-(r - 0.965) / 0.018));
        });
        // COSMOS: stars and clouds of gas all around whoever is in the middle, where nothing is in their way
        List<double[]> stars = new ArrayList<>();
        for (int i = 0; i < 260; i++) stars.add(new double[]{hash(i, 1, 251) * 2 - 1, hash(i, 2, 251) * 2 - 1, 0.004 + 0.016 * StrictMath.pow(hash(i, 3, 251), 6), 0.55 + 0.45 * hash(i, 4, 251)});
        s.add((x, y, o) -> {
            double far = Math.max(hypot(x, y) * 0.86, Math.max(Math.abs(x), Math.abs(y))), n = lumps(x * 2.2 + 7, y * 2.2 + 7, 252), m = lumps(x * 5 + 2 * n + 7, y * 5 + 7, 253), edge = smooth(0.34, 0.92, far + 0.3 * (n - 0.5)), star = 0;
            for (double[] k : stars) {
                double dx = Math.abs(x - k[0]), dy = Math.abs(y - k[1]);
                if (dx > 0.09 || dy > 0.09) continue;
                star = Math.max(star, k[3] * Math.max(smooth(k[2] * 1.4, k[2] * 0.5, hypot(dx, dy)), k[2] < 0.012 ? 0 : 0.8 * Math.max(StrictMath.exp(-dx / 0.022) * smooth(0.004, 0.001, dy), StrictMath.exp(-dy / 0.022) * smooth(0.004, 0.001, dx))));
            }
            star *= smooth(0.3, 0.6, far);
            o[0] = Math.max(edge * 0.94, star);
            o[1] = Math.max(0.05 + 0.5 * smooth(0.42, 0.85, 0.55 * n + 0.45 * m) * (0.5 + 0.6 * m), star);
        });
        // TEAR: space is torn open, and behind it there are other stars
        s.add((x, y, o) -> {
            double jag = 0.07 * StrictMath.sin(y * 7 + 1) + 0.045 * StrictMath.sin(y * 17 + 2) + 0.02 * StrictMath.sin(y * 41), w = 0.27 * StrictMath.pow(Math.max(0, 1 - sq(y / 0.95)), 0.75) * (0.7 + 0.6 * lumps(5, y * 6 + 8, 261)), d = Math.abs(x - jag) - w;
            double star = 0;
            for (double[] k : stars) {
                double dx = x - k[0] * 0.5, dy = y - k[1], size = k[2] * 1.9;
                if (d < 0 && Math.abs(dx) < size && Math.abs(dy) < size) star = Math.max(star, k[3] * smooth(size, k[2] * 0.6, hypot(dx, dy)));
            }
            // (cracks that run away from it)
            double crack = 9;
            for (int i = 0; i < 9; i++) {
                double at = -0.72 + i * 0.18, side = i % 2 == 0 ? 1 : -1, from = 0.07 * StrictMath.sin(at * 7 + 1) + side * 0.2 * (1 - at * at), mx = from + side * (0.13 + 0.12 * hash(i, 1, 262)), my = at + 0.09 * (hash(i, 2, 262) - 0.5), ex = mx + side * (0.1 + 0.2 * hash(i, 3, 262)), ey = my + 0.24 * (hash(i, 4, 262) - 0.5);
                crack = Math.min(crack, Math.min(line(x, y, from, at, mx, my) - 0.006, line(x, y, mx, my, ex, ey)));
            }
            double gas = lumps(x * 6 + 9, y * 4 + 9, 263);
            o[0] = d < 0 ? 0.97 : Math.max(0.85 * StrictMath.exp(-d / 0.05) * smooth(1, 0.8, Math.abs(y)), smooth(0.014, 0.004, crack));
            o[1] = d < 0 ? Math.max(Math.max(0.04 + 0.3 * smooth(0.5, 0.8, gas), star), smooth(-0.05, -0.008, d)) : 1;
        });
        return s;
    }

    /**
     * Magic circles, two pictures each: the frame, and what is inside it (so they can have two colours and turn against each
     * other). 0 the arcane, 1 fire, 2 frost, 3 the void, 4 holy light, 5 the wild, 6 iron and thunder, 7 the dead.
     */
    static Sheet circles() {
        return circles(255);
    }

    /** The same as big as a menu needs them (LightFont.emblems). */
    static Sheet circles(int size) {
        Sheet s = new Sheet(size, size, 4, 4);
        for (int kind = 0; kind < 8; kind++) {
            int k = kind;
            // the frame: two rings with signs between them
            s.add((x, y) -> {
                double r = hypot(x, y), a = angle(x, y), best = Math.max(smooth(0.022, 0.008, Math.abs(r - 0.95)), smooth(0.02, 0.006, Math.abs(r - 0.76)));
                int signs = new int[]{12, 9, 12, 7, 12, 8, 16, 13}[k];
                double part = 2 * Math.PI / signs, turn = ((a + 4 * Math.PI) % part) / part, u = (turn - 0.5) * part * 0.855, v = r - 0.855;
                int which = (int) Math.floor(((a + 4 * Math.PI) % (2 * Math.PI)) / part);
                best = Math.max(best, smooth(0.024, 0.009, sign(u / 0.075, v / 0.075, which * 7 + k * 31) * 0.075));
                // (points on the outer ring)
                if (k == 1 || k == 5) best = Math.max(best, smooth(0.02, 0, Math.abs(u) - 0.05 * (1 - (r - 0.95) / 0.05)) * (r > 0.95 && r < 1 ? 1 : 0));
                return Math.max(best, 0.28 * StrictMath.exp(-Math.abs(r - 0.95) / 0.03));
            });
            s.add((x, y) -> {
                double r = hypot(x, y), a = angle(x, y);
                return r > 0.76 ? 0 : switch (k) {
                    case 0 -> star(x, y, 6, 2, 0.72, 0.014, Math.max(smooth(0.02, 0.006, Math.abs(r - 0.41)), smooth(0.02, 0.006, Math.abs(r - 0.18))));
                    case 1 -> {
                        // tongues of fire around a burning core
                        double t = ((a + 4 * Math.PI) % (Math.PI / 4)) / (Math.PI / 4) - 0.5, q = (r - 0.28) / 0.44, w = 0.34 * (1 - q) * (q > 0 && q < 1 ? 1 : 0), bend = 0.22 * StrictMath.sin(q * 3.2);
                        yield Math.max(q > 0 && q < 1 ? smooth(0.05, 0, Math.abs(Math.abs(t - bend) - w)) : 0, Math.max(smooth(0.02, 0.006, Math.abs(r - 0.27)), smooth(0.17, 0.05, r)));
                    }
                    case 2 -> {
                        double b = Math.abs(((a + 7 * Math.PI) % (Math.PI / 3)) - Math.PI / 6), px = r * StrictMath.cos(Math.PI / 6 - b), py = Math.abs(r * StrictMath.sin(Math.PI / 6 - b));
                        double d = Math.min(py, Math.min(line(px, py, 0.3, 0, 0.44, 0.14), Math.min(line(px, py, 0.46, 0, 0.6, 0.15), line(px, py, 0.6, 0, 0.7, 0.1))));
                        yield Math.max(r < 0.73 ? smooth(0.024, 0.008, d) : 0, smooth(0.02, 0.006, Math.abs(r - 0.2)));
                    }
                    case 3 -> {
                        // everything falls into the middle
                        double t = (a / (2 * Math.PI) * 5 + StrictMath.log(r + 0.05) * 1.7 + 40) % 1;
                        yield Math.max(smooth(0.14, 0.03, Math.abs(t - 0.5) * (0.4 + r)) * smooth(0.2, 0.3, r), StrictMath.exp(-sq((r - 0.2) / 0.03)));
                    }
                    case 4 -> {
                        double t = Math.abs(((a + 4 * Math.PI) % (Math.PI / 6)) / (Math.PI / 6) - 0.5) * 2;
                        yield Math.max(r > 0.36 && r < 0.72 ? smooth(1.02 - 0.5 * (r - 0.36) / 0.36, 0.98 - 0.5 * (r - 0.36) / 0.36, 1 - t + 0.5) * 0.9 * smooth(0.72, 0.66, r) : 0, Math.max(smooth(0.02, 0.006, Math.abs(r - 0.34)), star(x, y, 4, 1, 0.3, 0.014, 0)));
                    }
                    case 5 -> {
                        // three claws and thorns
                        double t = ((a + 4 * Math.PI + r * 1.6) % (2 * Math.PI / 3)) / (2 * Math.PI / 3), w = 0.1 * smooth(0.74, 0.2, r);
                        double thorn = Math.abs(((a * 9 / Math.PI + 90) % 1) - 0.5) * 2;
                        yield Math.max(smooth(0.05, 0, Math.abs(t - 0.5) - w) * smooth(0.12, 0.2, r), r > 0.62 ? smooth(1.05 - (0.76 - r) / 0.14, 0.9 - (0.76 - r) / 0.14, thorn) : 0);
                    }
                    case 6 -> {
                        double tooth = StrictMath.cos(a * 12) > 0 ? 0.6 : 0.52;
                        yield Math.max(smooth(0.022, 0.006, Math.abs(r - tooth)), Math.max(smooth(0.02, 0.006, Math.abs(r - 0.3)), star(x, y, 3, 1, 0.5, 0.013, 0) * (r > 0.3 ? 1 : 0.0)));
                    }
                    default -> {
                        // an eye that doesn't close
                        double lid = Math.max(hypot(x, y - 0.34) - 0.62, hypot(x, y + 0.34) - 0.62), slit = Math.abs(x) - 0.05 * Math.sqrt(Math.max(0, 1 - sq(y / 0.24)));
                        yield Math.max(smooth(0.024, 0.008, Math.abs(lid)), Math.max(smooth(0.022, 0.007, Math.abs(r - 0.25)), Math.max(Math.abs(y) < 0.24 ? smooth(0.03, 0, slit) : 0, star(x, y, 5, 2, 0.74, 0.011, 0) * (lid > 0 ? 0.9 : 0))));
                    }
                };
            });
        }
        return s;
    }

    /** The lines of a star with this many points. */
    private static double star(double x, double y, int points, int skip, double r, double w, double more) {
        double d = 9;
        double[][] c = CORNERS[points];
        for (int i = 0; i < points; i++) {
            d = Math.min(d, line(x, y, r * c[i][0], r * c[i][1], r * c[i + skip][0], r * c[i + skip][1]));
        }
        return Math.max(more, smooth(w * 1.7, w * 0.5, d));
    }

    /** Where the points of a star with 3 to 8 of them are, and the first few again (worked out once, not for every pixel). */
    private static final double[][][] CORNERS = corners();

    private static double[][][] corners() {
        double[][][] all = new double[9][][];
        for (int points = 3; points <= 8; points++) {
            all[points] = new double[points + 4][];
            for (int i = 0; i < points + 4; i++) {
                double a = i * 2 * Math.PI / points - Math.PI / 2;
                all[points][i] = new double[]{StrictMath.cos(a), StrictMath.sin(a)};
            }
        }
        return all;
    }

    /** How far a point is from an old sign (every n is another one), as big as from -1 to 1. */
    private static double sign(double x, double y, int n) {
        double d = line(x, y, 0, -0.9, 0, 0.9);
        for (double[] c : SIGNS[n]) d = Math.min(d, line(x, y, 0, c[0], c[1], c[2]));
        return d;
    }

    /** The strokes of every old sign: where each begins on its stem, and where it ends. */
    private static final double[][][] SIGNS = signs();

    private static double[][][] signs() {
        double[][][] all = new double[16 * 7 + 7 * 31 + 1][3][];
        for (int n = 0; n < all.length; n++) {
            Random r = new Random(n * 7919L + 13);
            for (int i = 0; i < 3; i++) {
                double from = r.nextInt(5) * 0.45 - 0.9, to = r.nextInt(5) * 0.45 - 0.9;
                all[n][i] = new double[]{from, r.nextBoolean() ? 0.62 : -0.62, to};
            }
        }
        return all;
    }

    // ------------------------------------------------------------------ beams: 63 x 252

    static Sheet strips() {
        Sheet s = new Sheet(63, 252, 4, 1);
        // BEAM: the light around it, and its hot middle (y is 1 where it starts)
        s.add((x, y) -> (0.72 + 0.3 * lumps(x * 2 + 5, y * 9 + 5, 51)) * StrictMath.exp(-sq(x / (0.52 - 0.3 * smooth(0.8, 1, y)))) * smooth(1, 0.84, y) * smooth(-1, -0.95, y));
        s.add((x, y) -> StrictMath.exp(-sq(x / (0.24 + 0.07 * lumps(3, y * 7 + 5, 52) - 0.12 * smooth(0.8, 1, y)))) * smooth(1, 0.88, y) * smooth(-1, -0.96, y));
        // PILLAR: the same, but it thins out towards the top
        s.add((x, y) -> smooth(-1, -0.1, y) * (0.68 + 0.36 * lumps(x * 3 + 5, y * 6 + 5, 53)) * StrictMath.exp(-sq(x / (0.4 + 0.12 * (y + 1) / 2))));
        s.add((x, y) -> smooth(-0.98, 0.1, y) * StrictMath.exp(-sq(x / (0.13 + 0.1 * (y + 1) / 2))));
        return s;
    }

    /** Lightning, 64 x 256: four bolts with light around them, and the same four again without: their white hearts. */
    static Sheet bolts() {
        Sheet s = new Sheet(64, 256, 4, 2);
        for (int k = 0; k < 8; k++) {
            Random r = new Random(100 + k % 4);
            boolean heart = k >= 4;
            // (a picture is four times as tall as it is wide: y goes from -4 to 4 here)
            double[] way = zigzag(r, 6, 0.95), px = new double[25];
            for (int i = 0; i < px.length; i++) px[i] = i % 4 == 0 ? way[i / 4] : 0;
            for (int step = 2; step > 0; step /= 2) {
                for (int i = step; i < px.length; i += 2 * step) px[i] = (px[i - step] + px[i + step]) / 2 + (r.nextDouble() - 0.5) * 0.17 * step;
            }
            List<double[]> forks = new ArrayList<>();
            for (int b = 0; b < 4; b++) {
                int at = 3 + b * 5 + r.nextInt(3);
                double x0 = px[at], y0 = -4 + at / 3.0, side = r.nextBoolean() ? 1 : -1;
                int length = 3 + r.nextInt(4);
                for (int i = 0; i < length; i++) {
                    double x1 = Math.max(-0.96, Math.min(0.96, x0 + side * (0.05 + 0.2 * r.nextDouble()))), y1 = y0 + 0.16 + 0.2 * r.nextDouble();
                    forks.add(new double[]{x0, y0, x1, y1, 0.034 * (1 - 0.8 * i / length)});
                    x0 = x1;
                    y0 = y1;
                }
            }
            s.add((x, y) -> {
                double v = y * 4, d = 9, f = 9;
                for (int i = Math.max(0, (int) ((v + 4) * 3) - 2); i < Math.min(px.length - 1, (int) ((v + 4) * 3) + 3); i++) d = Math.min(d, line(x, v, px[i], -4 + i / 3.0, px[i + 1], -4 + (i + 1) / 3.0));
                for (double[] c : forks) if (Math.abs(v - c[1]) < 0.9) f = Math.min(f, line(x, v, c[0], c[1], c[2], c[3]) / c[4]);
                if (heart) return Math.max(smooth(0.05, 0.02, d), 0.9 * smooth(0.9, 0.3, f)) * smooth(4, 3.9, Math.abs(v));
                return smooth(4, 3.7, Math.abs(v)) * Math.max(Math.max(smooth(0.085, 0.05, d), 0.62 * StrictMath.exp(-d / 0.12)), Math.max(0.95 * smooth(1.6, 0.7, f), 0.4 * StrictMath.exp(-f / 3)));
            });
        }
        return s;
    }

    /** n + 1 places left and right of the middle; it starts and ends in the middle. */
    private static double[] zigzag(Random r, int n, double wide) {
        double[] x = new double[n + 1];
        for (int i = 1; i < n; i++) x[i] = Math.max(-0.62, Math.min(0.62, x[i - 1] * 0.35 + (r.nextDouble() - 0.5) * wide));
        return x;
    }

    // ------------------------------------------------------------------ figures: 127 x 254

    static Sheet figures() {
        Sheet s = new Sheet(127, 254, 3, 3);
        // WRAITH: a hood with nothing in it but two eyes, and rags that end in smoke
        s.add((x, y, o) -> {
            double v = (y + 1) * 2, n = lumps(x * 2.6 + 4, y * 5 + 4, 61), sway = 0.1 * StrictMath.sin(v * 2.1 + 0.4) * smooth(1.2, 3.8, v);
            double u = x - sway, w = v < 0.78 ? 0.4 * Math.sqrt(Math.max(0, 1 - sq((0.78 - v) / 0.72))) : v < 1.3 ? 0.4 + 0.2 * smooth(0.85, 1.3, v) : 0.6 - 0.09 * (v - 1.3);
            double rags = 0.34 * Math.abs(StrictMath.sin(u * 8 + 0.6)) + 0.4 * n, d = Math.abs(u) - w * (0.94 + 0.16 * n);
            double face = hypot(u / 0.25, (v - 0.72) / 0.33);
            o[0] = (v < 0.06 ? 0 : smooth(0.07, -0.05, d)) * smooth(3.95, 2.5, v + rags) * (0.72 + 0.34 * n);
            o[1] = 0.62 + 0.38 * smooth(-0.22, 0.02, d) - 0.22 * smooth(0.45, 0.62, n) * smooth(1, 1.4, v);
            if (face < 1.12) {
                double in = smooth(1.12, 0.92, face), eyes = StrictMath.exp(-sq(hypot((Math.abs(u) - 0.105) / 0.05, (v - 0.72 - 0.35 * (0.105 - Math.abs(u))) / 0.045)));
                o[1] = o[1] * (1 - in) + in * Math.max(0.05, eyes);
                o[0] = Math.max(o[0], in * 0.95);
            }
        });
        // PERSON: somebody who was there a moment ago, shaped like Minecraft's people (LightFont.PERSON: how tall the picture is)
        s.add((x, y, o) -> {
            double v = (y + 1) * 1.2 - 0.12, ax = Math.abs(x) * 0.6;
            double d = Math.min(Math.max(ax - 0.234, Math.abs(v - 0.234) - 0.234), Math.min(Math.max(ax - 0.234, Math.abs(v - 0.82) - 0.352), Math.min(Math.max(Math.abs(ax - 0.35) - 0.105, Math.abs(v - 0.82) - 0.352), Math.max(Math.abs(ax - 0.12) - 0.108, Math.abs(v - 1.523) - 0.352))));
            double n = lumps(x * 3 + 4, y * 12 + 4, 62);
            o[0] = (d < 0 ? 0.42 + 0.5 * smooth(-0.08, 0, d) + 0.25 * (n - 0.5) : 0.9 * StrictMath.exp(-d / 0.035)) * smooth(2.05, 1.5, v + 0.3 * n);
            o[1] = 0.8 + 0.2 * smooth(-0.08, 0, d);
        });
        // CLAWS: three long cuts through the air
        s.add((x, y) -> {
            double best = 0;
            for (int i = -1; i <= 1; i++) {
                double t = (y + 0.94 + 0.08 * Math.abs(i)) / 1.88, c = 0.55 * i + 0.5 * sq(t - 0.5) - 0.12, w = 0.15 * StrictMath.pow(StrictMath.sin(Math.PI * clamp(t)), 0.8);
                best = Math.max(best, lit(Math.abs(x - c) - w, 0.05, 0.05) * smooth(0, 0.08, t) * smooth(1, 0.92, t));
            }
            return best;
        });
        // SPIKES: they shoot out of the ground
        s.add((x, y, o) -> {
            double[][] all = {{0.0, 0.0, 0.3, 1.0}, {-0.42, -0.28, 0.24, 0.66}, {0.44, 0.3, 0.25, 0.74}, {-0.7, -0.24, 0.18, 0.36}, {0.74, 0.2, 0.17, 0.42}};
            o[0] = 0;
            o[1] = 1;
            for (int i = all.length - 1; i >= 0; i--) {
                double[] c = all[i];
                double t = (1 - y) / (2 * c[3]), mid = c[0] + c[1] * t * 0.55, w = c[2] * (1 - t) * (t < 0.12 ? 0.86 + t : 0.98), d = Math.abs(x - mid) - w;
                if (t > 1 || d > 0.05) continue;
                double in = smooth(0.03, -0.02, d);
                o[0] = Math.max(o[0], in);
                // one side is lit, the other isn't, and light runs along the edge between them
                double side = (x - mid) / Math.max(0.02, w), shade = Math.abs(side + 0.15) < 0.09 ? 1 : side < -0.15 ? 0.82 : 0.5;
                if (in > 0.5) o[1] = shade * (0.72 + 0.3 * t) + 0.12 * (lumps(x * 6 + 3, y * 9 + 3, 63) - 0.5);
            }
        });
        // HAND: something reaches up out of the ground
        s.add((x, y, o) -> {
            double d = 9;
            // the arm, the palm and five fingers with three bones each
            d = Math.min(d, line(x, y * 2, 0.05, 2.1, -0.02, 0.62) - 0.17 + 0.03 * StrictMath.sin(y * 14));
            d = Math.min(d, hypot(x * 1.0, (y * 2 - 0.3) * 0.82) - 0.35);
            double[][] f = {{-0.3, 0.32, -0.66, 0.02, -0.8, -0.42, -0.62, -0.72}, {-0.24, 0.05, -0.42, -0.62, -0.38, -1.2, -0.16, -1.52}, {-0.04, -0.02, -0.08, -0.82, 0.02, -1.46, 0.2, -1.84}, {0.16, 0.02, 0.28, -0.72, 0.4, -1.3, 0.5, -1.64}, {0.3, 0.14, 0.58, -0.4, 0.74, -0.84, 0.7, -1.16}};
            double joints = 9;
            for (double[] c : f) for (int k = 0; k < 3; k++) {
                d = Math.min(d, line(x, y * 2, c[k * 2], c[k * 2 + 1], c[k * 2 + 2], c[k * 2 + 3]) - (0.105 - 0.026 * k));
                joints = Math.min(joints, hypot(x - c[k * 2 + 2], y * 2 - c[k * 2 + 3]) - 0.085);
            }
            d = Math.min(d, joints);
            double n = lumps(x * 5 + 2, y * 9 + 2, 64);
            o[0] = lit(d, 0.03, 0.06) * smooth(1, 0.72, y);
            o[1] = 0.55 + 0.45 * smooth(-0.13, 0.01, d) - 0.3 * (n - 0.5) + (joints < 0 ? 0.15 : 0);
        });
        // FUNNEL 1 and 2: a whirlwind, wide at its top
        for (int k = 0; k < 2; k++) {
            double turn = k * 0.5;
            int seed = 121 + k;
            s.add((x, y, o) -> {
                double v = (y + 1) / 2, sway = 0.09 * StrictMath.sin(v * 7 + turn * 3) * (0.4 + v), u = x - sway, w = 0.13 + 0.8 * StrictMath.pow(1 - v, 1.35), q = u / w;
                // bands of wind that run around it, so they bend down in the middle
                double round = Math.sqrt(Math.max(0, 1 - q * q)), t = (v * 9 - round * 0.9 * w - q * 0.35 + turn + 4) % 1, n = lumps(q * 2 + 4 + turn * 5, v * 9 + 4, seed);
                double band = smooth(0.5, 0.12, Math.abs(t - 0.5)) * (0.5 + 0.8 * n);
                o[0] = Math.abs(q) > 1 ? 0 : (0.2 + 0.75 * band) * (0.55 + 0.45 * smooth(0.35, 0.9, Math.abs(q))) * smooth(1, 0.9, Math.abs(q)) * smooth(0, 0.12, v) * smooth(1, 0.94, v);
                o[1] = 0.62 + 0.38 * band;
            });
        }
        // CROWN 1 and 2: a fire on the ground, it flickers between the two
        for (int k = 0; k < 2; k++) {
            int seed = 98 + 10 * k;
            s.add((x, y, o) -> {
                double v = y * 2, d = 9, in = 9, n = lumps(x * 3 + 5, y * 5 + 5 + seed, 125);
                for (int i = 0; i < 6; i++) {
                    double at = -0.66 + 0.264 * i, top = -1.85 + 1.5 * hash(i, 2, seed) + 0.9 * Math.abs(at), lean = 0.34 * (hash(i, 1, seed) - 0.5), bend = 0.5 * (hash(i, 3, seed) - 0.5), w = 0.2 + 0.07 * hash(i, 4, seed);
                    d = Math.min(d, tongue(x, v, at * 0.9 + lean, top, w, bend, at, 1.55));
                    in = Math.min(in, tongue(x, v, at * 0.8 + lean * 0.5, top * 0.35 + 0.75, w * 0.62, bend * 0.6, at * 0.9, 1.6));
                }
                d += 0.12 * (n - 0.5);
                o[0] = (d < 0 ? 0.55 + 0.45 * smooth(-1.2, 0.9, v) : 0.5 * StrictMath.exp(-d / 0.05)) * smooth(2, 1.6, v);
                o[1] = Math.max(0.5 + 0.18 * smooth(-1.5, 1.4, v) + 0.16 * (n - 0.5), smooth(0.05, -0.07, in));
            });
        }
        return s;
    }

    // ------------------------------------------------------------------ for panels: LightFont.Pic.LIGHT and the bars

    /** Round lights that fill the place of a flat panel (Displays.quadTf): twice as tall as they are wide here, round in the game. */
    static Sheet panels() {
        Sheet s = new Sheet(128, 256, 2, 1);
        // LIGHT: a soft light. (Its edge is a little uneven, like a real glow: the game cuts off what is fainter than a tenth, and that
        // would be a perfect circle around a big halo.)
        s.add((x, y) -> {
            double a = angle(x, y), n = lumps(StrictMath.cos(a) * 2.6 + 9, StrictMath.sin(a) * 2.6 + 9, 75);
            return Math.min(1, 1.1 * StrictMath.exp(-sq(hypot(x, y) / (0.5 + 0.1 * n))));
        });
        // BALL: the same with a rim, for something that burns
        s.add((x, y) -> {
            double r = hypot(x, y), a = angle(x, y), n = lumps(StrictMath.cos(a) * 3 + 6, StrictMath.sin(a) * 3 + 6, 72), edge = 0.66 + 0.1 * n;
            return r < edge ? 0.5 + 0.5 * smooth(0.2, edge, r) : StrictMath.exp(-(r - edge) / 0.11);
        });
        return s;
    }

    /** Bars that fill the place of a flat panel, a little wider than it: 32 x 40 pixels, however tall they are in the game. */
    static Sheet bars() {
        Sheet s = new Sheet(32, 40, 6, 1);
        // BAR: a bar of light, and its hot middle
        s.add((x, y) -> 0.92 * StrictMath.exp(-sq(x / 0.5)) * smooth(-1, -0.86, y));
        s.add((x, y) -> StrictMath.exp(-sq(x / 0.22)) * smooth(-1, -0.8, y));
        // BLADE: a stake with a tip, lit from one side
        s.add((x, y, o) -> {
            double t = (y + 1) / 2, w = t < 0.16 ? 0.62 * t / 0.16 : 0.62, d = Math.abs(x) - w;
            o[0] = smooth(0.06, -0.04, d);
            o[1] = Math.abs(x + 0.12) < 0.1 ? 1 : x < -0.12 ? 0.8 : 0.5;
        });
        // VEIL: light that runs down like water, for walls
        s.add((x, y) -> smooth(-1, -0.9, y) * smooth(1, 0.72, Math.abs(x)) * (0.34 + 0.75 * lumps(x * 7 + 3, y * 1.4 + 3, 73)));
        // RAY: a beam that lasts, with two soft ends, and its hot middle
        s.add((x, y) -> (0.7 + 0.3 * lumps(x * 3 + 5, y * 5 + 5, 74)) * StrictMath.exp(-sq(x / 0.5)) * smooth(1, 0.8, y) * smooth(-1, -0.94, y));
        s.add((x, y) -> StrictMath.exp(-sq(x / 0.21)) * smooth(1, 0.84, y) * smooth(-1, -0.95, y));
        return s;
    }

    // ------------------------------------------------------------------ the Cards of Fate: 127 x 254

    /** How wide a card is, compared with how tall: the pictures are narrower than that and get stretched (Displays.quadTf). */
    private static final double CARD = 0.64;

    /** How far a point is from the edge of a rounded box this big (below 0: inside). */
    private static double box(double x, double y, double w, double h, double round) {
        double dx = Math.abs(x) - w + round, dy = Math.abs(y) - h + round;
        return hypot(Math.max(0, dx), Math.max(0, dy)) + Math.min(0, Math.max(dx, dy)) - round;
    }

    /** A thin line where d is 0. */
    private static double thin(double d, double w) {
        return smooth(w, w * 0.45, Math.abs(d));
    }

    static Sheet cards() {
        Sheet s = new Sheet(127, 254, 3, 2);
        // FRAME: the metal edge of a card, with a thin line inside it and a jewel in every corner
        s.add((x0, y, o) -> {
            double x = x0 * CARD, d = box(x, y, CARD - 0.005, 0.995, 0.09), edge = smooth(0.006, -0.006, d) * smooth(-0.062, -0.05, d), line = thin(d + 0.105, 0.011);
            double cx = Math.abs(x) - (CARD - 0.155), cy = Math.abs(y) - 0.845, jewel = Math.abs(cx) + Math.abs(cy) - 0.05, curl = Math.max(thin(hypot(cx - 0.05, cy - 0.05) - 0.12, 0.011) * (cx < 0.02 && cy < 0.02 ? 1 : 0), thin(hypot(cx + 0.1, cy - 0.04) - 0.045, 0.009));
            o[0] = Math.max(Math.max(edge, line * (cx > -0.06 && cy > -0.06 ? 0 : 1)), Math.max(smooth(0.012, -0.004, jewel), curl));
            // (lit from the upper left, like polished metal)
            double light = 0.5 + 0.5 * StrictMath.sin((x * 1.3 + y) * 5.5 + 1), bevel = smooth(-0.056, -0.028, d) * smooth(0, -0.026, d);
            o[1] = edge > 0.4 ? 0.5 + 0.28 * light + 0.32 * bevel : jewel < 0 ? 0.75 + 0.35 * smooth(0, -0.04, jewel - cx * 0.4) : 0.85;
        });
        // BODY: what a card is made of: dark, a little worn, darker towards its edges
        s.add((x0, y, o) -> {
            double x = x0 * CARD, d = box(x, y, CARD - 0.005, 0.995, 0.09), n = lumps(x * 5 + 7, y * 5 + 7, 131), fine = lumps(x * 26 + 7, y * 26 + 7, 132);
            o[0] = smooth(0.006, -0.006, d);
            o[1] = 0.62 + 0.42 * smooth(1.25, 0.1, hypot(x * 1.15, y)) + 0.16 * (n - 0.5) + 0.12 * (fine - 0.5);
        });
        // WEAVE: the pattern on the back of a card, diamonds with a dot in each, clear in the middle
        s.add((x0, y, o) -> {
            double x = x0 * CARD, d = box(x, y, CARD - 0.13, 0.87, 0.05), a = (x + y) * 5.2, b = (x - y) * 5.2, u = Math.abs(a - Math.rint(a)), v = Math.abs(b - Math.rint(b)), r = hypot(x, y);
            double cu = a - Math.floor(a) - 0.5, cv = b - Math.floor(b) - 0.5;
            o[0] = d > 0 ? 0 : Math.max(smooth(0.075, 0.03, Math.min(u, v)) * 0.8, smooth(0.13, 0.07, hypot(cu, cv))) * smooth(0.46, 0.56, r) * smooth(0, -0.04, d);
            o[1] = 1;
        });
        // SEAL: what is engraved in the middle of the back: a sun around an eye, two moons and stars
        s.add((x0, y, o) -> {
            double x = x0 * CARD, r = hypot(x, y), a = angle(x, y), best = Math.max(thin(r - 0.43, 0.014), Math.max(thin(r - 0.3, 0.011), 0.8 * thin(r - 0.465, 0.008)));
            double ray = Math.abs(((a + 4 * Math.PI) % (Math.PI / 8)) / (Math.PI / 8) - 0.5) * 2, k = (r - 0.31) / 0.11;
            if (k > 0 && k < 1) best = Math.max(best, smooth(0.95 - 0.9 * k, 0.8 - 0.9 * k, 1 - (1 - ray)));
            double my = Math.abs(y) - 0.665, moon = Math.max(hypot(x, my) - 0.1, 0.085 - hypot(x - 0.045, my + 0.012));
            best = Math.max(best, smooth(0.008, -0.004, moon));
            for (int i = 0; i < 2; i++) {
                double sx = Math.abs(x) - (i == 0 ? 0.36 : 0.2), sy = Math.abs(y) - (i == 0 ? 0.6 : 0.8), st = Math.sqrt(Math.abs(sx)) + Math.sqrt(Math.abs(sy)), big = i == 0 ? 0.3 : 0.22;
                best = Math.max(best, smooth(big, big * 0.75, st));
            }
            o[0] = Math.max(best, 0.22 * StrictMath.exp(-Math.abs(r - 0.4) / 0.05));
            o[1] = 0.8 + 0.2 * StrictMath.sin((x + y) * 9);
        });
        // WINDOW: the front of a card: rays behind what it shows, an arch around it, a jewel on top and a ribbon for its name
        s.add((x0, y, o) -> {
            double x = x0 * CARD, cy = y + 0.17, r = hypot(x, cy), a = angle(x, cy);
            double arch = y < -0.17 ? r - 0.47 : Math.abs(x) - 0.47, foot = y - 0.47, line = Math.max(arch, foot);
            double ray = Math.abs(((a + 4 * Math.PI) % (Math.PI / 10)) / (Math.PI / 10) - 0.5) * 2, best = line < 0 ? (0.1 + 0.3 * smooth(0.55, 0.35, ray)) * smooth(0.62, 0.1, r) : 0;
            best = Math.max(best, Math.max(thin(line, 0.02), 0.7 * thin(line + 0.045, 0.009)));
            double gem = Math.abs(x) * 1.25 + Math.abs(y + 0.72) - 0.085;
            best = Math.max(best, Math.max(smooth(0.008, -0.006, gem), 0.5 * StrictMath.exp(-Math.max(0, gem) / 0.03)));
            // the ribbon, cut in at its two ends
            double ribbon = Math.max(Math.abs(y - 0.69) - 0.15, Math.abs(x) - 0.54 + 0.3 * Math.max(0, 0.07 - Math.abs(y - 0.69)));
            o[0] = Math.max(best, ribbon < 0 ? 0.55 : 0);
            o[0] = Math.max(o[0], thin(ribbon, 0.014));
            o[1] = ribbon < -0.012 ? 0.3 : 1;
        });
        // AURA: soft light behind a card
        s.add((x0, y, o) -> {
            double d = box(x0 * CARD, y, CARD - 0.28, 0.72, 0.12);
            o[0] = d < 0 ? 1 : StrictMath.pow(clamp(1 - d / 0.28), 1.7);
            o[1] = 1;
        });
        return s;
    }

    /**
     * How far a point is from a flame's tongue: it stands on (0, 0.55) or on the given place, and its tip is at tx, ty.
     * @param w    how wide it is
     * @param bend how far it bends to the side on its way up
     */
    private static double tongue(double x, double y, double tx, double ty, double w, double bend) {
        return tongue(x, y, tx, ty, w, bend, tx * 0.35, 0.52);
    }

    private static double tongue(double x, double y, double tx, double ty, double w, double bend, double bx, double by) {
        // t: 0 at the tip, 1 at the middle of its round bottom
        double t = (y - ty) / (by - ty);
        if (t < 0) return hypot(x - tx, y - ty);
        if (t >= 1) return hypot(x - bx, y - by) - w;
        double mid = tx + (bx - tx) * t + bend * StrictMath.sin(t * Math.PI) * (t < 0.5 ? 1 : 0.6 + 0.8 * (1 - t));
        return Math.abs(x - mid) - w * StrictMath.pow(t, 0.8);
    }
}
