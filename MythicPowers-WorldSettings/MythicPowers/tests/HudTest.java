package com.mythicpowers.hud;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.test.Fake;
import com.mythicpowers.test.MiniServer;
import com.mythicpowers.test.MiniServer.Human;
import com.mythicpowers.util.Text;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.KeybindComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The skill bar above the hotbar: its font and pictures in the resource pack, measured the way Minecraft measures letters, the
 * bar in every state it can be in, and when it is sent to whom.
 * HudTest <an empty folder> <src/main/resources>
 */
public final class HudTest {

    private static int ok, bad;

    private static void check(String what, boolean good) {
        if (good) ok++;
        else {
            bad++;
            System.out.println("  FAIL  " + what);
        }
    }

    /** How far a letter of the skill bar's fonts moves the next one, measured from the pictures like the game does. */
    private static final Map<Integer, Integer> FONT = new HashMap<>(), LEFT = new HashMap<>(), REST = new HashMap<>();
    /** What a player's game calls their keys. */
    private static final Map<String, String> NAMES = new HashMap<>(Map.of("key.drop", "Q", "key.forward", "W", "key.back", "S", "key.left", "A", "key.right", "D", "key.swapOffhand", "F"));
    private static Path res;

    private static byte[] resource(String name) {
        try {
            Path f = res.resolve(name);
            return Files.exists(f) ? Files.readAllBytes(f) : null;
        } catch (Exception ex) {
            return null;
        }
    }

    /** The resource pack of the jar, or (where it isn't built) a small one with a sheet of icons. */
    private static byte[] pack() throws Exception {
        byte[] real = resource("sounds/MythicPowers-Resource-Pack.zip");
        if (real != null) return real;
        BufferedImage icons = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) for (int k = 2; k < 12; k++) icons.setRGB(i % 16 * 16 + k, i / 16 * 16 + k, 0xFF00FF00 + i);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(icons, "png", png);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write("{}".getBytes());
            zip.putNextEntry(new ZipEntry("assets/mythicpowers/textures/font/icons.png"));
            zip.write(png.toByteArray());
        }
        return out.toByteArray();
    }

    private static Map<String, byte[]> files(byte[] zip) throws Exception {
        Map<String, byte[]> out = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) out.put(e.getName(), in.readAllBytes());
        }
        return out;
    }

    private static void font() throws Exception {
        byte[] plain = pack();
        byte[] whole = HudFont.addTo(plain);
        check("the same pack every time", Arrays.equals(whole, HudFont.addTo(plain)));
        check("it is there, once: ", HudFont.isIn(whole) && !HudFont.isIn(plain) && Arrays.equals(files(HudFont.addTo(whole)).get("assets/mythicpowers/font/hud.json"),
                files(whole).get("assets/mythicpowers/font/hud.json")));
        Map<String, byte[]> before = files(plain), after = files(whole);
        for (Map.Entry<String, byte[]> e : before.entrySet()) check(e.getKey() + " is as it was", Arrays.equals(e.getValue(), after.get(e.getKey())));

        JsonArray providers = JsonParser.parseString(new String(after.get("assets/mythicpowers/font/hud.json"), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers");
        for (JsonElement el : providers) {
            JsonObject p = el.getAsJsonObject();
            switch (p.get("type").getAsString()) {
                case "space" -> p.getAsJsonObject("advances").entrySet().forEach(e -> FONT.putIfAbsent(e.getKey().codePointAt(0), e.getValue().getAsInt()));
                case "bitmap" -> {
                    String file = p.get("file").getAsString();
                    byte[] png = after.get("assets/mythicpowers/textures/" + file.substring(file.indexOf(':') + 1));
                    check(file + " is in the pack", png != null);
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
                    JsonArray rows = p.getAsJsonArray("chars");
                    int cols = rows.get(0).getAsString().length();
                    int w = img.getWidth() / cols, h = img.getHeight() / rows.size();
                    check(file + ": every picture has a cell of " + w + " x " + h, w * cols == img.getWidth() && h * rows.size() == img.getHeight());
                    check(file + " is drawn pixel by pixel", p.get("height").getAsInt() == h);
                    check(file + " doesn't start higher than it is tall (the game refuses the whole font then)", p.get("ascent").getAsInt() <= h);
                    for (int r = 0; r < rows.size(); r++) {
                        String row = rows.get(r).getAsString();
                        check(file + ": all rows are as long", row.length() == cols);
                        for (int c = 0; c < cols; c++) {
                            if (row.charAt(c) == 0) continue;
                            int wide = 0;
                            for (int x = w - 1; x >= 0 && wide == 0; x--) for (int y = 0; y < h; y++) if (img.getRGB(c * w + x, r * h + y) >>> 24 != 0) wide = x + 1;
                            FONT.putIfAbsent((int) row.charAt(c), wide + 1);
                        }
                    }
                }
                case "reference" -> check("other letters are Minecraft's", p.get("id").getAsString().equals("minecraft:default"));
                default -> check("a kind of letters the game knows: " + p, false);
            }
        }
        int wrong = 0;
        for (HudFont.Sheet sheet : new HudFont.Sheet[]{HudFont.STAGE, HudFont.CARDS, HudFont.PLACE, HudFont.TURN, HudFont.TILES, HudFont.SWEEP, HudFont.GLOW, HudFont.DIGITS, HudFont.POINT, HudFont.MARKS, HudFont.METER}) {
            for (int i = 0; i < sheet.count(); i++) if (FONT.getOrDefault((int) sheet.letter(i), 0) != sheet.w() + 1) wrong++;
        }
        // an orb keeps its letter for ever, also when powers are taken out: a server may still send an older pack of its own (2.9.0)
        Map<Power, Integer> letters = Map.of(Power.EREBUS, 0xE900, Power.REAPER, 0xE90C, Power.SERAPH, 0xE912, Power.ALCHEMIST, 0xE917, Power.WRAITH, 0xE91D, Power.VOLT, 0xE921, Power.EMBER, 0xE927, Power.TORRENT, 0xE92C);
        letters.forEach((p, letter) -> check(p + "'s orb has the letter it always had: " + Integer.toHexString(Heads.letter(p)), Heads.letter(p) == letter));
        for (Power p : Power.values()) check(p + " has an orb of its own", Heads.letter(p) != 0);
        for (Power p : Power.values()) if (Heads.letter(p) != 0 && FONT.getOrDefault((int) Heads.letter(p), 0) != HudFont.ICON_WIDTH + 1) wrong++;
        for (int i = 0; i < 16; i++) if (FONT.getOrDefault(HudFont.FIRST_EMBLEM + i, 0) != HudFont.EMBLEM + 2) wrong++;
        for (int i = 0; i < HudFont.METER.count(); i++) if (FONT.getOrDefault(HudFont.FIRST_KILLS + i, 0) != HudFont.METER.w() + 1) wrong++;
        check("pictures that aren't as wide as the bar thinks: " + wrong, wrong == 0);
        // the same tiny letters again at other heights (the /power screen)
        for (int y : HudFont.ROWS) {
            JsonArray row = JsonParser.parseString(new String(after.get("assets/mythicpowers/font/" + HudFont.row(y).value() + ".json"), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers");
            Set<Integer> there = new HashSet<>();
            for (JsonElement el : row) {
                JsonObject p = el.getAsJsonObject();
                if (p.has("advances")) {
                    p.getAsJsonObject("advances").entrySet().forEach(e -> there.add(e.getKey().codePointAt(0)));
                    continue;
                }
                check("the letters of row " + y + " are the tiny ones, " + (13 - y) + " above the title's line", p.get("file").getAsString().endsWith("hud_keys.png") && p.get("ascent").getAsInt() - 2 == 13 - y);
                for (JsonElement r : p.getAsJsonArray("chars")) r.getAsString().chars().filter(c -> c != 0).forEach(there::add);
            }
            check("row " + y + " knows all the letters", FONT.keySet().stream().filter(c -> c < 0x2600).allMatch(there::contains));
        }
        for (var f : Map.of("hud_left", LEFT, "hud_rest", REST).entrySet()) {
            JsonArray only = JsonParser.parseString(new String(after.get("assets/mythicpowers/font/" + f.getKey() + ".json"), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers");
            check(f.getKey() + " is only spaces", only.size() == 1 && only.get(0).getAsJsonObject().get("type").getAsString().equals("space"));
            only.get(0).getAsJsonObject().getAsJsonObject("advances").entrySet().forEach(e -> f.getValue().put(e.getKey().codePointAt(0), e.getValue().getAsInt()));
        }
        for (int c = ' '; c < 0x2600; c++) {
            Integer w = FONT.get(c);
            if (w == null) {
                // (letters that no key has: they would come from Minecraft's own font)
                if (LEFT.containsKey(c) || REST.containsKey(c)) check("nobody knows the letter " + (char) c, false);
            } else if (w != HudFont.keyWidth(String.valueOf((char) c)) || LEFT.getOrDefault(c, 99) + REST.getOrDefault(c, 99) != -w || LEFT.get(c) != -(w / 2)) {
                check("the tiny " + (char) c + " is " + w + " wide, not " + HudFont.keyWidth(String.valueOf((char) c)) + ", and goes back by " + LEFT.get(c) + " and " + REST.get(c), false);
            }
        }
        // whatever a key can be called in Europe has a picture, and what is small has none
        for (char c : "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789/.,-+()\u00C6\u00D8\u00C5\u00C4\u00D6\u00DC\u00D1\u00C7\u00C9\u00C8\u00C0\u00D9\u00D2\u00CC\u011E\u015E\u0130\u0141\u0110\u0160\u017D\u010C`=[]\\#<>|^*&\"_$:!~?%@\u00A7\u00A8\u00B4\u00BD\u00B2\u00B0\u00BA\u00A1\u0410\u0411\u0412\u0413\u0414\u0415\u0401\u0416\u0417\u0418\u0419\u041A\u041B\u041C\u041D\u041E\u041F\u0420\u0421\u0422\u0423\u0424\u0425\u0426\u0427\u0428\u0429\u042A\u042B\u042C\u042D\u042E\u042F\u0404\u0406\u0407\u0490\u0391\u0392\u0393\u0394\u0395\u0396\u0397\u0398\u0399\u039A\u039B\u039C\u039D\u039E\u039F\u03A0\u03A1\u03A3\u03A4\u03A5\u03A6\u03A7\u03A8\u03A9".toCharArray()) {
            if (FONT.getOrDefault((int) c, 0) < 2) check("the key " + c + " has a picture", false);
        }
        for (char c : "abcdefghijklmnopqrstuvwxyz \u00E6\u00F8\u00E5\u00E9\u00DF\u0435\u0451\u03AC\u1EA1".toCharArray()) if (FONT.getOrDefault((int) c, -1) != 0) check("the small " + c + " is nothing", false);
        for (int n = -300; n <= 300; n++) {
            StringBuilder b = new StringBuilder();
            HudFont.move(b, n);
            if (b.chars().map(FONT::get).sum() != n) check("moving by " + n, false);
        }
        ok++;
    }

    /** Every picture of the line that was measured last: which one, where it begins and how wide it is. */
    private static final List<int[]> PLACES = new ArrayList<>();
    private static int at;

    /** The pictures of a line, and where they are. */
    private static List<int[]> places(Component line, boolean[] unknown) {
        PLACES.clear();
        at = 0;
        width(line, Style.empty(), unknown);
        return List.copyOf(PLACES);
    }

    /** A bar with three ready abilities that are on this key. */
    private static Component ready(Combo key, boolean named) {
        Skills.Skill[] skills = new Skills.Skill[3];
        for (int s = 0; s < 3; s++) skills[s] = new Skills.Skill(s + 1, false, key, Power.EMBER.ability(s + 1), Skills.State.READY, 0, 0, 50, 0, 1000, 1000, 1000, 0, 1000);
        return TileBar.render(new Skills.Picture(Power.EMBER, skills, 0, 0, "", false, -1, 0), 1, true, named);
    }

    /** Only a player's own game knows what their keys are called: whatever it is, nothing moves, and it is in the middle under its tile. */
    private static void names() {
        boolean[] unknown = new boolean[1];
        for (Combo key : new Combo[]{Combo.SHIFT_F, Combo.SHIFT_F2, Combo.SHIFT_F3}) {
            NAMES.put("key.swapOffhand", "F");
            List<int[]> usual = places(ready(key, true), unknown);
            check("the same as in letters: " + key, usual.stream().map(Arrays::toString).toList().equals(places(ready(key, false), unknown).stream().map(Arrays::toString).toList()));
            for (String name : List.of("F", "Q", "I", "M", "Button 4", "Button 5", "Middle Button", "Left Shift", "Left Control", "Caps Lock", "Page Up", "Keypad 5", "Keypad +", "F12", "Tab", "\u00C6", "\u00D8", "\u00A7", "\u00B4", "'", "<",
                    "Venstre Shift", "Museknapp 4", "Linke Umschalttaste", "\u041B\u0435\u0432\u044B\u0439 Shift", "\u0424", "\u0401", "\u00D2", "\u00BA")) {
                NAMES.put("key.swapOffhand", name);
                Component line = ready(key, true);
                unknown[0] = false;
                List<int[]> now = places(line, unknown);
                check(name + ": every letter is known", !unknown[0]);
                check(name + ": the bar is as wide as always", width(line, Style.empty(), unknown) == 99);
                check(name + ": no tile moves", tiles(now).equals(tiles(usual)));
                // each label, before and after it as well: from its first letter to the end of its last one
                List<int[]> letters = now.stream().filter(l -> l[0] < 0xE000).toList();
                int each = letters.size() / 3;
                for (int s = 0; s < 3; s++) {
                    int from = letters.subList(s * each, s * each + each).stream().mapToInt(l -> l[1]).min().orElse(0), to = letters.subList(s * each, s * each + each).stream().mapToInt(l -> l[1] + l[2] - 1).max().orElse(0);
                    double off = (from + to) / 2.0 - (27 + 25 * s + 11);
                    check(name + " (" + key + ") is " + off + " beside the middle of tile " + (s + 1), Math.abs(off) <= 2);
                    check(name + " (" + key + ") fits under its tile: " + (to - from), to - from <= 28);
                }
            }
        }
        NAMES.put("key.swapOffhand", "F");
    }

    /** A menu's title: the panel lies exactly over the menu, and the words begin where they always do. */
    private static void menuTitle() {
        boolean[] unknown = new boolean[1];
        Component words = Component.text("Void Power");
        List<int[]> pictures = places(MenuLook.title(words, Power.EREBUS.theme().text()), unknown);
        check("the panel and its lines, over the whole menu: " + pictures.stream().map(Arrays::toString).toList(), !unknown[0] && pictures.size() == 2
                && pictures.get(0)[0] == HudFont.MENU.letter(0) && pictures.get(1)[0] == HudFont.MENU_LINES.letter(0) && pictures.stream().allMatch(l -> l[1] == -8 && l[2] == 177));
        check("the words are where they always are", width(MenuLook.title(words, Power.EREBUS.theme().text()), Style.empty(), unknown) == Text.width("Void Power"));
    }

    /** Letters of Minecraft's own that the bar writes: how wide they are there (measured in its font, 1.21.11), with the pixel behind them. */
    private static void plainLetters() {
        for (Map.Entry<String, Integer> e : Map.of("\u2764", 8, "-", 6, ".", 2, "4", 6, "l", 3, "t", 4, "I", 4, "f", 5, " ", 4, "@", 7).entrySet()) {
            check("Minecraft's " + e.getKey() + " is " + e.getValue() + " wide, not " + Text.width(e.getKey()), Text.width(e.getKey()) == e.getValue());
        }
    }

    /** The /power screen: everything is where its buttons are, and nothing is wider than its card. */
    private static void powerScreen() {
        boolean[] unknown = new boolean[1];
        Component words = Component.text("Void Power");
        for (Power p : Power.values()) {
            for (int kills : new int[]{0, 3, 50}) {
                for (int first = 1; first <= 7; first += 3) {
                    List<MenuLook.Card> cards = new ArrayList<>();
                    for (int s = 0; s < 3; s++) {
                        int need = new int[]{0, 5, 20}[s];
                        cards.add(new MenuLook.Card(p.ability(s + 1).name(), s == 2, Combo.values()[(first * 7 + s * 3 + kills) % Combo.values().length], kills < need ? need : 0));
                    }
                    Component title = MenuLook.power(words, p, kills, cards, first % 2 == 0, true);
                    List<int[]> at = places(title, unknown);
                    check(p + ": the words of the title are where they always are", width(title, Style.empty(), new boolean[1]) == Text.width("Void Power"));
                    check(p + ": the stage lies over the whole menu", at.get(0)[0] == HudFont.STAGE.letter(0) && at.get(0)[1] == -8);
                    for (int[] l : at) {
                        if (l[0] >= HudFont.CARDS.letter(0) && l[0] <= HudFont.CARDS.letter(3)) check(p + ": a card is where its button is: " + l[1], Set.of(0, 54, 108).contains(l[1]));
                        if (l[0] >= HudFont.FIRST_EMBLEM && l[0] < HudFont.FIRST_EMBLEM + 16) check(p + ": the circle is in the middle: " + l[1], l[1] == 88 - 52 - 8);
                    }
                    for (MenuLook.Card c : cards) {
                        List<String> lines = MenuLook.lines(c.name());
                        check(c.name() + " fits on its card: " + lines, lines.size() <= 3 && lines.stream().allMatch(l -> l.length() > 1));
                        check(c.name() + " is all there: " + lines, String.join("", lines).replace("-", "").replace(" ", "").equals(c.name().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "")));
                    }
                }
            }
        }
        check("the game knows every letter of the screen", !unknown[0]);
        // every name keeps away from the edges of its card, and is cut where it makes sense (2.10.1: it said SHAT-TERSTAR)
        for (Power p : Power.values()) for (int slot = 1; slot <= 3; slot++) for (String l : MenuLook.lines(MenuLook.plain(p.ability(slot).name()))) check(l + " keeps away from the edges: " + MenuLook.wide(MenuLook.tiny(l)), MenuLook.wide(MenuLook.tiny(l)) - 1 <= HudArt.CARD_W - 6);
        for (String cut : List.of("SHATTER- STAR", "MORNING- STAR", "CONSTEL- LATION", "DRAGON- STRAFE", "HOME- COMING", "EARTH- QUAKE", "YESTER- DAY", "JACK-IN- THE-BOX", "DAWN'S EDGE", "ONE THOUSAND TONS"))
            check(cut + ": " + MenuLook.lines(cut.replace("- ", cut.startsWith("JACK") ? "-" : "")), String.join(" ", MenuLook.lines(cut.replace("- ", cut.startsWith("JACK") ? "-" : ""))).equals(cut));
        // a server can call its abilities anything: signs that the tiny letters don't have are left out, not shown as boxes (2.8.1)
        for (Map.Entry<String, String> e : Map.of("Rock & Roll!", "ROCK", "\u00DCberfall \u2605 2", "2", "\u65E5\u672C\u8A9E", "ABILITY", "Djinn\u2019s Lamp", "LAMP", "  <3  ", "3").entrySet()) {
            boolean[] odd = {false};
            Component title = MenuLook.power(Component.text("x"), Power.EMBER, 50, List.of(new MenuLook.Card(e.getKey(), false, Combo.SHIFT_F, 0), new MenuLook.Card(e.getKey(), false, Combo.SHIFT_F2, 60),
                    new MenuLook.Card(e.getKey(), true, Combo.SHIFT_F3, 0)), false, true);
            places(title, odd);
            String text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(title);
            check("a card called \"" + e.getKey() + "\" has no boxes on it, and still a name", !odd[0] && text.contains(e.getValue()));
        }
    }

    private static List<String> tiles(List<int[]> places) {
        return places.stream().filter(l -> l[0] >= 0xE000).map(Arrays::toString).toList();
    }

    /** How wide the game would think a line is, and whether it knows every letter. */
    private static int width(Component c, Style from, boolean[] unknown) {
        Style st = c.style().merge(from, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        String text = c instanceof TextComponent t ? t.content() : c instanceof KeybindComponent k ? k.keybind().startsWith("key.hotbar.") ? k.keybind().substring(11) : NAMES.getOrDefault(k.keybind(), "?") : "";
        int w = 0;
        // (the rows of the /power screen have the same letters as wide)
        boolean row = st.font() != null && st.font().value().startsWith("hud_row_");
        Map<Integer, Integer> font = HudFont.FONT.equals(st.font()) || row ? FONT : HudFont.LEFT.equals(st.font()) ? LEFT : HudFont.REST.equals(st.font()) ? REST : null;
        if (font != null) {
            for (int i = 0; i < text.length(); i++) {
                Integer one = font.get((int) text.charAt(i));
                if (one == null) unknown[0] = true;
                else {
                    if (one > 0 && font == FONT && text.charAt(i) < '\uF800') PLACES.add(new int[]{text.charAt(i), at + w, one});
                    w += one;
                }
            }
            at += w;
        } else {
            w = Text.width(text) + (st.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE ? text.length() : 0);
            at += w;
        }
        for (Component child : c.children()) w += width(child, st, unknown);
        return w;
    }

    private static void everyState() {
        Random r = new Random(1);
        Power[] powers = Power.values();
        Combo[] keys = Combo.values();
        Set<Integer> tiles = new HashSet<>(), text = new HashSet<>();
        boolean[] unknown = new boolean[1];
        long far = 1_000_000;
        for (int i = 0; i < 6000; i++) {
            Power p = powers[r.nextInt(powers.length)];
            Skills.Skill[] skills = new Skills.Skill[3];
            for (int s = 0; s < 3; s++) {
                AbilitySpec spec = p.ability(s + 1);
                Skills.State state = Skills.State.values()[r.nextInt(Skills.State.values().length)];
                double total = 5 + r.nextInt(300);
                double left = state == Skills.State.COOLING ? Math.max(0.01, total * r.nextDouble()) : 0;
                int need = 1 + r.nextInt(40);
                skills[s] = new Skills.Skill(s + 1, s == 2, keys[r.nextInt(keys.length)], spec, state, left, left / total,
                        state == Skills.State.LOCKED ? r.nextInt(need) : need + 5, need, r.nextBoolean() ? r.nextInt(9) : far, r.nextBoolean() ? r.nextInt(9) : far, r.nextInt(4) == 0 ? r.nextInt(20) : far,
                        r.nextInt(3) == 0 ? r.nextDouble() * 60 : 0, r.nextInt(3) == 0 ? r.nextInt(20) : far);
            }
            Skills.Picture pic = new Skills.Picture(p, skills, r.nextInt(5) == 0 ? r.nextDouble() * 5 : 0, r.nextDouble(), r.nextInt(4) == 0 ? "No target in sight" : "", r.nextInt(5) == 0,
                    r.nextInt(6) == 0 ? r.nextInt(300) : -1, r.nextInt(30));
            tiles.add(width(TileBar.render(pic, r.nextInt(100000), r.nextBoolean(), r.nextInt(4) > 0), Style.empty(), unknown));
            PowerBar.render(pic, r.nextInt(100000), r.nextBoolean());
        }
        check("the skill bar is always as wide: " + tiles, tiles.equals(Set.of(99)));
        check("the game knows every letter of it", !unknown[0]);
        Power p = Power.EMBER;
        for (double left : new double[]{0, 0.3, 2.9, 9.94, 9.99, 10, 57.2, 99.5, 100.1, 179}) {
            Skills.Skill[] skills = new Skills.Skill[3];
            for (int s = 0; s < 3; s++) skills[s] = new Skills.Skill(s + 1, s == 2, Combo.SHIFT_F, p.ability(s + 1), left > 0 ? Skills.State.COOLING : Skills.State.READY, left, left / 200, 50, 0, far, far, far, 0, far);
            text.add(width(PowerBar.render(new Skills.Picture(p, skills, 0, 0, "", false, -1, 0), 8, false), Style.empty(), unknown));
        }
        check("the bar in text doesn't jump either: " + text, text.size() == 1);
    }

    /** What somebody gets who connects to the game's port and sends this, in these pieces. */
    private static byte[] talk(boolean[] letIn, String... pieces) {
        ByteArrayOutputStream got = new ByteArrayOutputStream();
        EmbeddedChannel c = new EmbeddedChannel(new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) {
                // this is where Minecraft would be
                letIn[0] = true;
                ByteBuf b = (ByteBuf) msg;
                while (b.isReadable()) got.write(b.readByte());
                b.release();
            }
        });
        ChannelInitializeListenerHolder.connect(c);
        for (String piece : pieces) c.writeInbound(Unpooled.copiedBuffer(piece, StandardCharsets.ISO_8859_1));
        for (ByteBuf b = c.readOutbound(); b != null; b = c.readOutbound()) {
            while (b.isReadable()) got.write(b.readByte());
            b.release();
        }
        c.close();
        return got.toByteArray();
    }

    /** The resource pack goes out through the game's own port, and players get in as always. */
    private static void door(MiniServer s, Human a) throws Exception {
        check("their game is told once where the pack is: " + a.packs.stream().map(Map.Entry::getKey).toList(), a.packs.size() == 1
                && a.packs.get(0).getKey().matches("http://play\\.example\\.com:25565/MythicPowers-Resource-Pack-[0-9a-f]{8}\\.zip"));
        String path = a.packs.get(0).getKey().replaceFirst("^http://[^/]+", "");
        boolean[] letIn = new boolean[1];
        byte[] all = talk(letIn, "GE", "T " + path + " HTTP/1.1\r\nHost: play.example.com\r\n", "User-Agent: Minecraft Java/1.21.11\r\n\r\n");
        int body = new String(all, StandardCharsets.ISO_8859_1).indexOf("\r\n\r\n") + 4;
        byte[] zip = Arrays.copyOfRange(all, body, all.length);
        check("the game gets the pack through the port it plays on", !letIn[0] && new String(all, 0, body, StandardCharsets.ISO_8859_1).startsWith("HTTP/1.1 200 OK") && HudFont.isIn(zip));
        check("...and it has the checksum the game was told", Arrays.equals(java.security.MessageDigest.getInstance("SHA-1").digest(zip), a.packs.get(0).getValue()));
        check("...and the length the answer says", new String(all, 0, body, StandardCharsets.ISO_8859_1).contains("Content-Length: " + zip.length + "\r\n"));
        check("anything else isn't there", new String(talk(letIn, "GET /server.properties HTTP/1.1\r\n\r\n"), StandardCharsets.ISO_8859_1).startsWith("HTTP/1.1 404") && !letIn[0]);
        // a player's first bytes: how long it is, 0, the version, the address...
        String hello = "G\0\u0086\u0006\u0010play.example.com" + "x".repeat(49);
        check("a player gets in", Arrays.equals(talk(letIn, hello), hello.getBytes(StandardCharsets.ISO_8859_1)) && letIn[0]);
        letIn[0] = false;
        check("...also when it comes in small pieces", Arrays.equals(talk(letIn, "G", "\0\u0086", hello.substring(3)), hello.getBytes(StandardCharsets.ISO_8859_1)) && letIn[0]);
    }

    /** True if a line is the skill bar (and not the one in text). */
    private static boolean isTiles(Component c) {
        return HudFont.FONT.equals(c.font());
    }

    private static void live(Path home) throws Exception {
        MiniServer s = new MiniServer(home, res);
        s.plugin.getConfig().set("roll.on-first-join", false);
        List<Component> bars = new ArrayList<>();
        Human a = s.join("Ann", 0, 0);
        a.takesPacks = false;
        s.ticks(30);
        var pm = s.plugin.powers();
        pm.set(a.p, Power.EMBER);
        pm.setKills(a.p, 50);
        s.ticks(10);
        @SuppressWarnings("unchecked") Map<UUID, Object> sent = (Map<UUID, Object>) Fake.get(s.plugin.hud(), "sent");
        java.util.function.Supplier<Component> now = () -> {
            try {
                Object last = sent.get(a.p.getUniqueId());
                return last == null ? null : (Component) Fake.get(last, "bar");
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        };
        check("without the pack: a bar in text", now.get() != null && !isTiles(now.get()) && MiniServer.plain(now.get()).contains("|||"));
        if (resource("sounds/MythicPowers-Resource-Pack.zip") != null) {
            door(s, a);
            UUID pack = UUID.nameUUIDFromBytes("mythicpowers:sounds".getBytes(StandardCharsets.UTF_8));
            for (var status : List.of(PlayerResourcePackStatusEvent.Status.ACCEPTED, PlayerResourcePackStatusEvent.Status.DOWNLOADED, PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)) {
                s.call(new PlayerResourcePackStatusEvent(a.p, pack, status));
            }
            s.ticks(4);
            check("with the pack: the skill bar", isTiles(now.get()));
            a.forget();
            s.ticks(60);
            check("while nothing happens it is hardly ever sent: " + a.hotbar.size() + " times in 3 seconds", a.hotbar.size() < 16 && a.hotbar.size() >= 2);
            Component ready = now.get();
            pm.cast(a.p, 1);
            s.ticks(2);
            check("a cast shows at once", !now.get().equals(ready));
            pm.setHudKeys(a.p, false);
            s.ticks(2);
            check("without the keys", isTiles(now.get()) && now.get().children().stream().noneMatch(c -> c instanceof KeybindComponent));
            s.plugin.getConfig().set("hud.style", "compact");
            s.ticks(4);
            check("hud.style: compact is text for everybody", !isTiles(now.get()));
            s.plugin.getConfig().set("hud.style", "tiles");
            s.call(new PlayerResourcePackStatusEvent(a.p, pack, PlayerResourcePackStatusEvent.Status.DISCARDED));
            s.ticks(4);
            check("the pack is gone: text again", !isTiles(now.get()));
        } else {
            System.out.println("  (no resource pack here: the skill bar in the game wasn't tried)");
        }

        // what the bar remembers
        Skills skills = new Skills(s.plugin);
        skills.next(1);
        pm.resetCooldowns(a.p);
        skills.look(a.p, Power.EMBER);
        pm.cast(a.p, 1);
        skills.next(2);
        check("just cast", skills.look(a.p, Power.EMBER).skills()[0].cast() == 0);
        pm.resetCooldowns(a.p);
        skills.next(3);
        check("ready again: it flashes", skills.look(a.p, Power.EMBER).skills()[0].ready() == 0);
        pm.cast(a.p, 1);
        skills.next(4);
        skills.look(a.p, Power.EMBER);
        pm.set(a.p, Power.GLACIER);
        skills.next(5);
        check("another power: nothing flashes", Arrays.stream(skills.look(a.p, Power.GLACIER).skills()).noneMatch(k -> k.ready() < 100));
        skills.deny(a.p, 2, "No target");
        skills.next(6);
        Skills.Picture pic = skills.look(a.p, Power.GLACIER);
        check("a refused key", pic.skills()[1].denied() == 1 && pic.skills()[0].denied() > 100 && pic.note().equals("No target"));
        skills.next(6 + Skills.NOTE);
        check("...is forgotten", skills.look(a.p, Power.GLACIER).note().isEmpty());

        // the news
        s.plugin.hud().news(a.p, Component.text("one"), Power.EMBER.theme().text(), 40, -1);
        s.ticks(10);
        float half = a.bars.get(0).progress();
        s.plugin.hud().news(a.p, Component.text("two"), Power.EMBER.theme().text(), 40, 0.5);
        check("news drains, and the next one takes its place: " + half, half < 0.9 && half > 0.6 && a.bars.size() == 1 && MiniServer.plain(a.bars.get(0).name()).equals("two") && a.bars.get(0).progress() == 0.5f);
        s.ticks(60);
        check("...and goes", a.bars.isEmpty());
        s.plugin.getConfig().set("hud.news", "hotbar");
        a.forget();
        s.plugin.hud().news(a.p, Component.text("three"), Power.EMBER.theme().text(), 40, -1);
        check("hud.news: hotbar", a.bars.isEmpty() && a.hotbar.contains("three"));
        s.stop();
        check("the port is Minecraft's alone again", ChannelInitializeListenerHolder.count() == 0);
        check("no errors: " + s.problems(), s.problems().isEmpty());
        check("no warnings: " + s.log.stream().filter(l -> l.startsWith("WARNING") && !l.contains("built without")).toList(), s.log.stream().noneMatch(l -> l.startsWith("WARNING") && !l.contains("built without")));
    }

    public static void main(String[] args) throws Exception {
        res = Path.of(args[1]);
        io.netty.util.internal.logging.InternalLoggerFactory.setDefaultFactory(io.netty.util.internal.logging.JdkLoggerFactory.INSTANCE);
        Heads.load(Fake.of(org.bukkit.plugin.Plugin.class, Map.of("getResource", a -> {
            byte[] f = resource((String) a[0]);
            return f == null ? null : (InputStream) new ByteArrayInputStream(f);
        }, "getLogger", a -> java.util.logging.Logger.getAnonymousLogger())));
        font();
        everyState();
        names();
        menuTitle();
        powerScreen();
        plainLetters();
        live(Files.createTempDirectory(Path.of(args[0]), "server"));
        System.out.println("the skill bar: " + ok + " passed, " + bad + " failed.");
        System.exit(bad == 0 ? 0 : 1);
    }
}
