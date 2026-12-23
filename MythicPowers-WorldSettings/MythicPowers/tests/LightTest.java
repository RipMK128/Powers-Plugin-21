package com.mythicpowers.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mythicpowers.power.Power;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.bukkit.Color;
import org.bukkit.util.Transformation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The pictures that effects are made of (LightFont): the game accepts them, every one shows something, and each is exactly where a
 * text display puts it, measured the way Minecraft 1.21.11 does it. LightTest (no arguments)
 */
public final class LightTest {

    private static int ok, failed;

    private static void check(String what, boolean fine) {
        if (fine) ok++;
        else if (failed++ < 30) System.out.println("  wrong: " + what);
    }

    /** A letter: how far it moves the next one, how far above the line its top is, and how wide and tall it is drawn. */
    private record Letter(int advance, int ascent, float w, float h) {}

    private static final Map<Integer, Letter> FONT = new HashMap<>();

    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        Map<String, byte[]> files = LightFont.files();
        long took = (System.nanoTime() - start) / 1_000_000;
        Map<String, byte[]> again = LightFont.files();
        check("the same files every time", files.keySet().equals(again.keySet()) && files.entrySet().stream().allMatch(e -> Arrays.equals(e.getValue(), again.get(e.getKey()))));
        for (String f : files.keySet()) check(f + " is known as ours", LightFont.mine(f));
        // a server may still send an older pack of its own (sounds.url), so no picture ever gets another letter (2.9.0)
        check("every spark keeps its letter", LightFont.Spark.DOT.letter == 0xE000 && LightFont.Spark.BUBBLE.letter == 0xE00A && LightFont.Spark.NOTE.letter == 0xE00C && LightFont.Spark.GEAR.letter == 0xE00D
                && LightFont.Spark.CLAW.letter == 0xE00F && LightFont.Spark.SMOKE.letter == 0xE010 && LightFont.Spark.HOLE.letter == 0xE012 && LightFont.Spark.PIXEL.letter == 0xE017);
        check("every other picture keeps its letter", LightFont.Pic.GLOW.letter == 0xE020 && LightFont.Pic.RIFT.letter == 0xE031 && LightFont.Pic.RING.letter == 0xE040 && LightFont.Pic.FRAME.letter == 0xE050
                && LightFont.Pic.BEAM.letter == 0xE060 && LightFont.Pic.BOLT.letter == 0xE090 && LightFont.Pic.CROWN.letter == 0xE077 && LightFont.Pic.BALL.letter == 0xE081 && LightFont.Pic.CARD_AURA.letter == 0xE0A5
                && LightFont.Pic.ZODIAC.letter == 0xE0B0 && LightFont.Pic.SAND.letter == 0xE0C3 && LightFont.Pic.CORONA.letter == 0xE0D0 && LightFont.Pic.TEAR.letter == 0xE0D7);

        for (JsonElement el : JsonParser.parseString(new String(files.get(LightFont.JSON), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers")) {
            JsonObject p = el.getAsJsonObject();
            if (p.get("type").getAsString().equals("space")) {
                p.getAsJsonObject("advances").entrySet().forEach(e -> FONT.put(e.getKey().codePointAt(0), new Letter(e.getValue().getAsInt(), 0, 0, 0)));
                continue;
            }
            String file = p.get("file").getAsString();
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(files.get("assets/mythicpowers/textures/" + file.substring(file.indexOf(':') + 1))));
            JsonArray rows = p.getAsJsonArray("chars");
            int cols = rows.get(0).getAsString().length(), w = img.getWidth() / cols, h = img.getHeight() / rows.size(), height = p.get("height").getAsInt(), ascent = p.get("ascent").getAsInt();
            check(file + ": cells of " + w + " x " + h, w * cols == img.getWidth() && h * rows.size() == img.getHeight());
            check(file + ": no letter is bigger than the game takes (256)", w <= 256 && h <= 256);
            check(file + " doesn't start higher than it is tall (the game refuses the whole font then)", ascent <= height);
            float scale = (float) height / h;
            for (int r = 0; r < rows.size(); r++) {
                check(file + ": all rows are as long", rows.get(r).getAsString().length() == cols);
                for (int c = 0; c < cols; c++) {
                    int letter = rows.get(r).getAsString().charAt(c);
                    if (letter == 0) continue;
                    int wide = 0, seen = 0, last = 0;
                    for (int x = w - 1; x >= 0; x--) {
                        for (int y = 0; y < h; y++) {
                            int a = img.getRGB(c * w + x, r * h + y) >>> 24;
                            if (a != 0 && wide == 0) wide = x + 1;
                            if (a >= 26) seen++;
                            if (a >= 26 && x == w - 1) last++;
                        }
                    }
                    check(file + " " + Integer.toHexString(letter) + " shows something: " + seen, seen > w * h / 200);
                    check(file + " " + Integer.toHexString(letter) + ": its last column is empty but for one point nobody sees", wide == w && last == 0);
                    check(file + " " + Integer.toHexString(letter) + " is there once", FONT.put(letter, new Letter((int) (0.5f + wide * scale) + 1, ascent, (w - 1) * scale, height)) == null);
                }
            }
        }

        // every picture is where its shape says, alone and with another one on top
        for (LightFont.Spark s : LightFont.Spark.values()) {
            free(s + "", LightFont.of(s, Color.RED), 1, 1);
            free(s + " with light", LightFont.of(LightFont.Pic.GLOW, Color.RED, s, Color.WHITE), 2, 1);
            free(s + " twice", LightFont.of(s, Color.RED, s, Color.WHITE), 2, 1);
        }
        for (LightFont.Pic p : LightFont.Pic.values()) {
            int kinds = switch (p) {
                case BLAST, BOLT, BOLT_CORE -> 4;
                case FRAME, SIGN -> 8;
                case FUNNEL, CROWN, WING -> 2;
                case ZODIAC -> 12;
                default -> 1;
            };
            for (int n = 0; n < kinds; n++) {
                Component one = LightFont.of(p, n, Color.RED);
                if (p.panel) panel(p + " " + n, one, p, 1);
                else free(p + " " + n, one, 1, Math.round(p.h / p.w));
            }
        }
        panel("BAR with its middle", LightFont.of(LightFont.Pic.BAR, Color.RED, LightFont.Pic.BAR_CORE, Color.WHITE), LightFont.Pic.BAR, 2);
        panel("RAY with its middle", LightFont.of(LightFont.Pic.RAY, Color.RED, LightFont.Pic.RAY_CORE, Color.WHITE), LightFont.Pic.RAY, 2);
        for (int[] pair : new int[][]{{0, 1}, {2, 3}}) {
            free("a beam and its middle", LightFont.of(pair[0] == 0 ? LightFont.Pic.BEAM : LightFont.Pic.PILLAR, Color.RED, pair[1] == 1 ? LightFont.Pic.BEAM_CORE : LightFont.Pic.PILLAR_CORE, Color.WHITE), 2, 4);
        }
        // what a shape says: a free picture of 3 x 6 blocks turned on its side with its middle 2 blocks up
        Transformation tf = Displays.free(new Quaternionf().rotationZ((float) Math.PI / 2), 3f, 6f, 2, new Vector3f(0, 2, 0));
        float[] box = box(LightFont.of(LightFont.Pic.WRAITH, Color.RED), tf);
        check("3 x 6 blocks on its side, 2 blocks up: " + Arrays.toString(box), near(box, -3, 0.5f, 3, 3.5f));

        // of two pictures at the same place the bigger one is a little further away: two that are exactly as far away flicker
        Transformation[][] pairs = {{Displays.roundTf(2f), Displays.roundTf(3f)}, {Displays.quadTf(new Quaternionf(), 1f, 1f, new Vector3f()), Displays.quadTf(new Quaternionf(), 1.5f, 1.5f, new Vector3f())},
                {Displays.pictureTf(new Quaternionf(), 1f, 1f, 1), Displays.pictureTf(new Quaternionf(), 1.5f, 1.5f, 1)}};
        for (Transformation[] two : pairs) {
            float behind = two[0].getTranslation().z - two[1].getTranslation().z;
            check("the bigger one is a hair behind the smaller one: " + behind, behind > 0.0005f && behind < 0.01f);
        }

        for (Power p : Power.values()) {
            check(p + " has sparks and a circle", LightFont.spark(p) != null && LightFont.circle(p) >= 0 && LightFont.circle(p) < 8 && LightFont.spark(p.theme()) == LightFont.spark(p)
                    && LightFont.circle(p.theme()) == LightFont.circle(p));
        }
        check("a theme of nobody has stars", LightFont.spark((com.mythicpowers.power.Theme) null) == LightFont.Spark.STAR);
        int size = files.values().stream().mapToInt(f -> f.length).sum() / 1024;
        System.out.println("light: " + ok + " passed, " + failed + " failed (" + files.size() + " files, " + size + " KB, drawn in " + took + " ms).");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static boolean near(float[] box, float... want) {
        for (int i = 0; i < 4; i++) if (Math.abs(box[i] - want[i]) > 0.002f * Math.max(1, Math.abs(want[i]))) return false;
        return true;
    }

    /** A free picture at scale 1 is a fifth of a block wide, `times` as tall, with its middle at the display. */
    private static void free(String what, Component text, int layers, int times) {
        for (float[] b : boxes(text, new Matrix4f())) check(what + " has its middle at the display: " + Arrays.toString(b), near(b, -0.1f, -0.1f * times, 0.1f, 0.1f * times));
        check(what + " has " + layers + " pictures", boxes(text, new Matrix4f()).size() == layers);
    }

    /** A panel's picture has the middle of a flat panel, whatever its shape, and is as big as the panel or a little bigger. */
    private static void panel(String what, Component text, LightFont.Pic p, int layers) {
        Transformation tf = Displays.quadTf(new Quaternionf(), 2f, 3f, new Vector3f(1, 5, 0));
        List<float[]> all = boxes(text, matrix(tf));
        check(what + " has " + layers + " pictures", all.size() == layers);
        boolean card = p.name().startsWith("CARD_"), bar = p.name().matches("BAR.*|BLADE|VEIL|RAY.*");
        float w = card ? 2f : 3.2f, h = card || bar ? 3f : 4.8f;
        for (float[] b : all) check(what + " in the place of a panel of 2 x 3 at 1, 5: " + Arrays.toString(b), near(b, 1 - w / 2, 5 - h / 2, 1 + w / 2, 5 + h / 2));
    }

    private static float[] box(Component text, Transformation tf) {
        return boxes(text, matrix(tf)).get(0);
    }

    private static Matrix4f matrix(Transformation tf) {
        return new Matrix4f().translation(tf.getTranslation()).rotate(tf.getLeftRotation()).scale(tf.getScale()).rotate(tf.getRightRotation());
    }

    /** Where the pictures of a text are drawn by a text display: left, bottom, right and top, in blocks. */
    private static List<float[]> boxes(Component text, Matrix4f tf) {
        StringBuilder all = new StringBuilder();
        read(text, all);
        int width = 0;
        for (int i = 0; i < all.length(); i++) {
            Letter l = FONT.get((int) all.charAt(i));
            check("the font has the letter " + Integer.toHexString(all.charAt(i)), l != null);
            if (l != null) width += l.advance();
        }
        // net.minecraft.client.renderer.entity.DisplayRenderer$TextDisplayRenderer
        Matrix4f m = new Matrix4f(tf).rotateY((float) Math.PI).scale(-0.025f, -0.025f, -0.025f).translate(1f - width / 2f, -9f, 0f);
        List<float[]> out = new ArrayList<>();
        float x = 0;
        for (int i = 0; i < all.length(); i++) {
            Letter l = FONT.get((int) all.charAt(i));
            if (l == null) continue;
            if (l.w() > 0) {
                float top = 7 - l.ascent();
                float[] b = {9e9f, 9e9f, -9e9f, -9e9f};
                for (int c = 0; c < 4; c++) {
                    Vector3f v = m.transformPosition(new Vector3f(c % 2 == 0 ? x : x + l.w(), c < 2 ? top : top + l.h(), 0f));
                    b[0] = Math.min(b[0], v.x);
                    b[1] = Math.min(b[1], v.y);
                    b[2] = Math.max(b[2], v.x);
                    b[3] = Math.max(b[3], v.y);
                }
                out.add(b);
            }
            x += l.advance();
        }
        return out;
    }

    private static void read(Component c, StringBuilder to) {
        if (c instanceof TextComponent t) to.append(t.content());
        for (Component child : c.children()) read(child, to);
    }
}
