package com.mythicpowers.power;

import com.mythicpowers.util.Clients;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MythicPowers' own orbs and icons (2.1.0): a 3D orb for every power, and an icon for every ability and every menu button, and the 3D
 * things abilities are made of (2.10.0: Thing). All of them are made for MythicPowers (sounds/orbs.html: open that page in a browser to
 * see them) and come with the resource pack players get when they join (fx.SoundPack). Until 2.0.0 they were player heads with textures
 * out of Minecraft's head databases. This class kept its name from then, because files on GitHub are only added or replaced.
 * <p>
 * In the game an orb or icon is a firework star with a custom model data number, in the power's colour. With the pack that
 * star looks like the orb; without it (somebody who said no to it, or a pack that is still loading) it is a small star in
 * the power's colour. Inside text (chat, the bar above the hotbar) it is a letter of the pack's own font, which only players
 * who have the pack get (see Clients.view); everyone else sees the power's symbol. Which number and which letter belongs
 * to what is in sounds/icons.txt, written while the jar is built, together with the pack.
 */
public final class Heads {

    private Heads() {}

    /** The menu buttons' icons (see head). */
    public static final String PASSIVE = "PASSIVE";
    public static final String CONTROLS = "CONTROLS";
    public static final String CODEX = "CODEX";
    public static final String BACK = "BACK";
    public static final String CLOSE = "CLOSE";
    public static final String ON = "ON";
    public static final String OFF = "OFF";

    /** The font of the pack that holds the icons for text. */
    private static final Key FONT = Key.key("mythicpowers", "icons");
    /** The colour of an icon that belongs to no power. */
    private static final int BRAND = 0xC9A2FF;

    /**
     * The things abilities are made of (2.10.0): a 3D model each in sounds/orbs.html (the script "props", where it says which way each of
     * them faces). In the game its grid is one block wide, and ability.Moves makes it as big as an ability needs it.
     */
    public enum Thing {
        TOOTH, BLACK_MOON, CHUNK, VOID_SHARD, VOID_HAND, VOID_EYE, MORNINGSTAR, LINK, STAR, DISK, SCISSOR, LANCE, SICKLE_MOON, NAIL, GHOST, LANTERN,
        DAGGER, SUN, MOON, SOLAR_ARCH, DIE, JACKBOX, JESTER, SPRING, CASKET, LID, COAL, VOLCANO, SNOWBALL, ICICLES, COTTAGE, BAT, COFFIN,
        COFFIN_LID, CHALICE, BOULDER, PILLAR, SLAB, CLOUD, WIND, PENDULUM, ROD, CLOCK_HAND, WEIGHT, CRYSTAL, SHARD, CRYSTALS,
        PRISM, PAGE, BOOK, QUILL, PHOENIX, EGG, HAMMER, SERPENT_HEAD, SERPENT_BODY, MASK, FAN, JAW, VINE, TREE, BREAKER,
        TENTACLE, WASP, TOAD, BEAK, COIL, NOTE, MOUTH, FLASK, BREW, GOLD_MAN, DRAGON_HEAD, DRAGON_JAW, DRAGON_NECK, DRAGON,
        SCYTHE, CANDLE, WOLF, FIST, LAMP, SMOKE_MAN, WORM, FEATHER
    }

    /** One orb or icon of the pack: its custom model data number and its letter in the font (a thing has no letter). */
    private record Art(int model, String letter) {}

    private static final Map<Power, Art> POWERS = new EnumMap<>(Power.class);
    /** By power and slot, like "EREBUS_1". */
    private static final Map<String, Art> ABILITIES = new HashMap<>();
    private static final Map<Thing, Art> THINGS = new EnumMap<>(Thing.class);
    private static final Map<String, Art> MENU = new HashMap<>();

    private static final Map<String, Integer> MENU_COLOURS = Map.of(
            PASSIVE, 0xFF5C7A,
            CONTROLS, 0x6FC3FF,
            CODEX, 0xC9A2FF,
            BACK, 0xFFD166,
            CLOSE, 0xFF4B4B,
            ON, 0x5BE37D,
            OFF, 0x9A93A8);

    /** The items already made, by number and colour, and the letters, by letter and colour (the bar needs them all the time). */
    private static final Map<Long, ItemStack> STARS = new ConcurrentHashMap<>();
    private static final Map<String, Component> LETTERS = new ConcurrentHashMap<>();

    /** Reads which number and letter belongs to what (sounds/icons.txt in the jar). Called once, when the plugin starts. */
    public static void load(Plugin plugin) {
        String list;
        try (InputStream in = plugin.getResource("sounds/icons.txt")) {
            if (in == null) {
                plugin.getLogger().warning("This MythicPowers jar was built without its own orbs, so every orb is a plain star. "
                        + "Make sure that sounds/orbs.html and sounds/orbs.js are on GitHub next to generate-sounds.js, and "
                        + "build again.");
                return;
            }
            list = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            plugin.getLogger().warning("Couldn't read MythicPowers' orbs from its jar (" + ex.getMessage() + "), so every orb "
                    + "is a plain star.");
            return;
        }
        // one a line, like: orb EREBUS 7201 E900, ability EREBUS_1 7601 E940 or prop TOOTH 7801 -
        for (String line : list.split("\\R")) {
            String[] part = line.trim().split(" ");
            if (part.length != 4) continue;
            try {
                Art art = new Art(Integer.parseInt(part[2]), part[3].equals("-") ? "" : String.valueOf((char) Integer.parseInt(part[3], 16)));
                switch (part[0]) {
                    case "orb" -> POWERS.put(Power.valueOf(part[1]), art);
                    case "ability" -> ABILITIES.put(part[1], art);
                    case "prop" -> THINGS.put(Thing.valueOf(part[1]), art);
                    case "menu" -> MENU.put(part[1], art);
                    default -> {
                        // a kind this version doesn't know
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // for a power or a thing this version doesn't have
            }
        }
    }

    // ------------------------------------------------------------------ items: in menus, and floating in the world

    /** The power's orb. */
    public static ItemStack of(Power power) {
        return star(POWERS.get(power), power.theme().text().value());
    }

    /** The icon of a power's ability 1, ability 2 or ultimate (3), in the power's colour. */
    public static ItemStack of(Power power, int slot) {
        return star(ability(power, slot), power.theme().text().value());
    }

    /** One of the things abilities are made of. Without the pack it is a star in this colour. */
    public static ItemStack of(Thing thing, int rgb) {
        return star(THINGS.get(thing), rgb);
    }

    private static Art ability(Power power, int slot) { return ABILITIES.get(power.name() + "_" + slot); }

    /** A menu button's icon: one of the names above. */
    public static ItemStack head(String name) {
        return star(MENU.get(name), MENU_COLOURS.getOrDefault(name, BRAND));
    }

    /** A star in that colour (red, green, blue) that the pack turns into the orb or icon (art null = it stays a star). */
    private static ItemStack star(Art art, int rgb) {
        long key = (long) (art == null ? 0 : art.model()) << 24 | rgb & 0xFFFFFF;
        return STARS.computeIfAbsent(key, k -> {
            ItemStack star = new ItemStack(Material.FIREWORK_STAR);
            if (star.getItemMeta() instanceof FireworkEffectMeta meta) {
                meta.setEffect(FireworkEffect.builder().withColor(Color.fromRGB(rgb & 0xFFFFFF)).build());
                if (art != null) meta.setCustomModelData(art.model());
                // without this the game writes "Small Ball" and the colour under its name
                meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
                star.setItemMeta(meta);
            }
            return star;
        }).clone();
    }

    // ------------------------------------------------------------------ icons on the skill bar (2.7.0, hud.TileBar)

    /** The letter of the power's orb in the pack's fonts, or 0 if this jar was built without orbs. */
    public static char letter(Power power) {
        Art art = POWERS.get(power);
        return art == null ? 0 : art.letter().charAt(0);
    }

    /** The letter of an ability's icon, or 0. */
    public static char letter(Power power, int slot) {
        Art art = ability(power, slot);
        return art == null ? 0 : art.letter().charAt(0);
    }

    /** The letter of a heart, or 0. */
    public static char heart() {
        Art art = MENU.get(PASSIVE);
        return art == null ? 0 : art.letter().charAt(0);
    }

    // ------------------------------------------------------------------ icons inside text

    /**
     * The power's orb as a tiny icon inside text, for a player who has the pack (the text has to be built for them: see
     * Clients.view). Everyone else gets the power's symbol in its colour.
     */
    public static Component icon(Power power) {
        Art art = POWERS.get(power);
        if (art == null || !Clients.viewerSeesIcons()) return Component.text(power.glyph(), power.theme().text());
        // (white = in its own colours)
        return letter(art, NamedTextColor.WHITE);
    }

    /** An ability's icon as a tiny symbol inside text, in that colour (a diamond for a player without the pack). */
    public static Component icon(Power power, int slot, TextColor colour) {
        Art art = ability(power, slot);
        if (art == null || !Clients.viewerSeesIcons()) return Component.text("◆", colour);
        return letter(art, colour);
    }

    private static Component letter(Art art, TextColor colour) {
        return LETTERS.computeIfAbsent(art.letter() + colour.value(), k -> Component.text(art.letter(), colour).font(FONT)
                // bold or slanted text around it would smear it, and a shadow makes it muddy
                .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false)
                .shadowColor(ShadowColor.none()));
    }
}
