package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.config.ConfigCheck;
import com.mythicpowers.config.ConfigDocs;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Status;
import com.mythicpowers.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The admin menu: EVERY setting in config.yml, plus worlds, players and reload, all in one place.
 * Open it with the ⚙ button in the /power menu (or /power config). It reads the config itself, so every
 * section, every power and every ability shows up automatically.
 *
 *  folders   - click to open; a power shows its abilities' numbers, an ability its damage, cooldown, size and effect
 *  on/off    - click to switch
 *  numbers   - left click +, right click -, shift+left click opens a number pad (bigger steps, reset, exact value)
 *  choices   - (vfx.style, every ability's effect...) left click next, right click previous
 *  lists     - their own click menus: passive potion effects, unlock kills, announced rarities, worlds
 *  text      - (ability names, the card's item) click and type it in chat: the only thing that needs typing
 *  anything  - shift+right click resets it to the default value (or deletes a setting that doesn't exist)
 *
 * Every list page also has a toolbar: Search (any setting by a word), Changed settings (everything that isn't at its
 * default), Undo (the last 30 changes of this admin), Problems (mistakes ConfigCheck found in config.yml), and in a
 * folder with changes, "Reset this folder". Changed settings are gold with a ✎, folders say how many changed inside.
 *
 * Every change is saved to config.yml and applied right away (same as /power reload).
 */
public final class ConfigGui implements Listener {

    /** Which page of the menu a Holder shows. */
    enum Screen { LIST, NUMBER, RARITIES, EFFECTS, UNLOCK }

    public static final class Holder implements InventoryHolder {
        final Screen screen;
        /** LIST: the folder shown ("" = the main page). Editors: the setting being edited. */
        final String path;
        final int page;
        /** Editors: the folder (and its page) that Back goes to. */
        final String back;
        final int backPage;
        final Map<Integer, String> slots = new HashMap<>();
        Inventory inventory;

        Holder(Screen screen, String path, int page, String back, int backPage) {
            this.screen = screen;
            this.path = path;
            this.page = page;
            this.back = back;
            this.backPage = backPage;
        }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    /** Something typed in chat is waiting: what to do with the text, and how to get back after "cancel". */
    private record Pending(Consumer<String> handler, Runnable back) {}

    /** One setting as it was before a change (null = it wasn't in config.yml). */
    private record Change(String path, Object old) {}

    /** One thing Undo can take back: what it was (for the button and chat) and every setting it changed. */
    private record Undo(String what, List<Change> changes) {}

    private static final TextColor GOLD = TextColor.color(0xFFD23F);
    private static final TextColor VALUE = TextColor.color(0x7FDBFF);
    private static final String ADMIN = "mythicpowers.admin";

    private static final int[] SLOTS = buildSlots();
    private static final int SLOT_HEADER = 4;
    private static final int SLOT_VALUE = 22;
    private static final int SLOT_RESET = 39;
    private static final int SLOT_EXTRA = 41;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_HELP = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    /** The toolbar at the bottom of every list page, and the "reset this folder" button at the top right. */
    private static final int SLOT_SEARCH = 46;
    private static final int SLOT_CHANGES = 47;
    private static final int SLOT_UNDO = 51;
    private static final int SLOT_PROBLEMS = 52;
    private static final int SLOT_FOLDER_RESET = 8;

    /** How many changes per admin Undo remembers. */
    private static final int MAX_UNDO = 30;

    /** Buttons on the main page that aren't settings in config.yml. */
    private static final String PLAYERS = "#players";
    private static final String RELOAD = "#reload";
    /** The ON/OFF switch for all of MythicPowers (plugin.enabled), first on the main page. */
    private static final String SWITCH = "#plugin";
    /** disabled-worlds is shown as the Worlds menu. */
    private static final String WORLDS = "disabled-worlds";

    /** The toolbar's buttons (actions, like the paths of settings). */
    private static final String TOOL_SEARCH = "#search";
    private static final String TOOL_CHANGES = "#changes";
    private static final String TOOL_PROBLEMS = "#problems";
    private static final String TOOL_UNDO = "#undo";
    private static final String TOOL_RESET_FOLDER = "#resetfolder";
    /** An entry of the Problems page: "#problem:" + the path of the setting. */
    private static final String PROBLEM = "#problem:";

    /**
     * Pages that aren't a folder of config.yml. They are opened like a folder (open(p, path, page)), so Back, the page
     * arrows and every editor find their way back to them.
     */
    private static final String SEARCH = "?search:";
    private static final String CHANGES = "?changes";
    private static final String PROBLEMS = "?problems";

    /** Icons for the passive potion effects menu. */
    private static final Map<String, Material> EFFECT_ICONS = Map.ofEntries(
            Map.entry("SPEED", Material.SUGAR),
            Map.entry("HASTE", Material.GOLDEN_PICKAXE),
            Map.entry("STRENGTH", Material.BLAZE_POWDER),
            Map.entry("RESISTANCE", Material.IRON_CHESTPLATE),
            Map.entry("REGENERATION", Material.GHAST_TEAR),
            Map.entry("FIRE_RESISTANCE", Material.MAGMA_CREAM),
            Map.entry("NIGHT_VISION", Material.GOLDEN_CARROT),
            Map.entry("JUMP_BOOST", Material.RABBIT_FOOT),
            Map.entry("WATER_BREATHING", Material.PUFFERFISH),
            Map.entry("DOLPHINS_GRACE", Material.HEART_OF_THE_SEA),
            Map.entry("CONDUIT_POWER", Material.CONDUIT),
            Map.entry("SLOW_FALLING", Material.PHANTOM_MEMBRANE),
            Map.entry("INVISIBILITY", Material.FERMENTED_SPIDER_EYE),
            Map.entry("SATURATION", Material.COOKED_BEEF),
            Map.entry("LUCK", Material.EMERALD),
            Map.entry("HERO_OF_THE_VILLAGE", Material.BELL),
            Map.entry("GLOWING", Material.SPECTRAL_ARROW));

    /** The allowed values of a setting, or null if it can be anything (the same list ConfigCheck checks the file with). */
    private static List<String> choices(String full) {
        return ConfigCheck.choices(full);
    }

    private static int indexOf(List<String> options, String value) {
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).equalsIgnoreCase(value)) return i;
        }
        return -1;
    }

    /**
     * Explanations for the settings config.yml has no comment on, so every setting in the menu says what it does.
     * (Every power's and every ability's settings are explained further down, in describe.)
     */
    private static final Map<String, String> GENERAL = Map.ofEntries(
            Map.entry("roll", "How a player gets their power: when the roll plays, how it looks (the Cards of Fate, the "
                    + "Reel of Fate, the Awakening or the classic wheel), whether players pick their card or pull the "
                    + "reel's lever and stop it themselves (Interactive), whether it can be skipped, each power's ending "
                    + "and the fireworks, and which rolls are announced to the whole server."),
            Map.entry("rarity-weights", "How likely each rarity is when a power is rolled. The weight is per power: higher = more "
                    + "common. VoidBorn (Secret) is different: a straight chance in percent (1 = 1 roll in 100). "
                    + "Every power's folder in Powers shows its exact roll chance."),
            Map.entry("unlock", "Player kills needed to unlock ability 2 and the ultimate, which kills count, and whether "
                    + "dying resets them."),
            Map.entry("plugin", "All of MythicPowers at once: on or off for the whole server (/power plugin on|off)."),
            Map.entry("plugin.enabled", "Off = nobody can use powers anywhere (no rolls, abilities, passives, HUD or orbs), "
                    + "but the plugin stays installed and players keep their power and kills. On = back to normal."),
            Map.entry("effects", "What abilities do to the enemies they hit: how long slow, burn, poison and the rest "
                    + "last, and how strong they are, and whether abilities give potion effects at all (Potion Effects, "
                    + "off since 1.35.0)."),
            Map.entry("reroll-card", "The Reverse Card: a craftable item that rerolls your power when you right-click it."),
            Map.entry("damage", "Who abilities can hit, armor, and the optional protection against fast kills. "
                    + "How hard each ability hits is set per ability, in Powers."),
            Map.entry("damage.affect-players", "On = abilities can hurt players."),
            Map.entry("damage.affect-mobs", "On = abilities can hurt mobs."),
            Map.entry("damage.protection.enabled", "Off (default) = every hit does exactly its damage. On = the burst cap "
                    + "and the no-one-shot rule below make some hits on players smaller than their number."),
            Map.entry("damage.protection.burst-window-seconds", "How many seconds count as one burst of damage (see Burst Cap)."),
            Map.entry("damage.protection.burst-reduction", "How much ability damage over the burst cap is reduced. 0.5 = 50% less."),
            Map.entry("damage.protection.min-per-hit", "The burst cap never makes a hit smaller than this many hearts. 0 = off."),
            Map.entry("damage.protection.no-one-shot-above-percent", "Above this % health, a player can't be killed by a single hit."),
            Map.entry("damage.protection.leave-health", "The hearts a player is left with instead of dying to one hit."),
            Map.entry("damage.protection.adrenaline", "On = a burst of speed at low health to help players escape."),
            Map.entry("damage.protection.adrenaline-seconds", "How long the speed burst lasts."),
            Map.entry("damage.protection.adrenaline-cooldown-seconds", "How long before a player can get the speed burst again."),
            Map.entry("unlock.ability-2-kills", "Player kills needed to unlock ability 2, for powers whose unlock kills are \"default\"."),
            Map.entry("unlock.ultimate-kills", "Player kills needed to unlock the ultimate, for powers whose unlock kills are \"default\"."),
            Map.entry("ultimates", "Every power's ultimate at once: how big it is and how far away you can cast it."),
            Map.entry("ultimates.radius-multiplier", "Makes every power's ultimate bigger or smaller at once. "
                    + "1.0 = normal, 2.0 = double the radius. Each ultimate's own radius is multiplied by this."),
            Map.entry("ultimates.range-multiplier", "Changes every power's ultimate range at once (1.0 = normal). "
                    + "For ultimates that happen around you it is how far away you can cast them; for Starfall "
                    + "it is how far its meteors reach."),
            Map.entry("effects.silence-seconds", "How long a silenced player can't use their powers."),
            Map.entry("passives", "The always-on bonus of " + Power.withPassive() + ": Fire Resistance II, Strength II, "
                    + "Speed II and Dolphin's Grace II. No other power has a passive (since 2.4.0). Each power's own is in Powers › "
                    + "its folder › Passive."),
            Map.entry("controls", "The keys players start with to cast abilities, whether F still swaps items between hands, "
                    + "whether players may pick their own keys (/power keybinds), and the keys of players who have no F "
                    + "(Bedrock Edition and Java 1.8: Bedrock Keys)."),
            Map.entry("trust", "Players can trust each other (/power trust) so their abilities don't hurt them."),
            Map.entry("hud", "The skill bar above the hotbar: a tile for every ability (Style: tiles, or as text: compact, full "
                    + "with names, classic), the keys under it, where news goes (News: top or hotbar), and the dark look of "
                    + "every menu (Menus)."),
            Map.entry("abilities", "Rules for every ability: how many seconds ability 1, ability 2 and the ultimate take to recharge, "
                    + "the same for every power, and whether an ability aimed at someone still goes on cooldown when it misses "
                    + "(Cooldown On Miss, on)."),
            Map.entry("sounds", "The MythicPowers Resource Pack: every power's own 3D orb, every icon and every sound are made "
                    + "for this plugin, and players get them when they join. Where they download the pack from, what the game "
                    + "asks them, whether they must take it (Required, on), whether the sounds are used, what players "
                    + "without it hear, and Bedrock players (through Geyser: they get a Bedrock version of the pack)."),
            Map.entry("vfx", "Visual effects: how many there are, which ones show, and the orb at every player's side: "
                    + "which side, how high, how far out and how big (Aura Orb...). "
                    + "Players on Bedrock Edition or old Java see them as particles (Other Versions Particles)."),
            Map.entry("vfx.ultimate-announce-radius", "How close players must be to see an ultimate announced, in blocks."),
            Map.entry("reroll-card.enabled", "Off = the Reverse Card can't be used or crafted."),
            Map.entry("streaks", "Kill streaks: kills in a row without dying are counted and announced to everyone."),
            Map.entry("mastery", "Mastery: the experience a player gets with each power, from level I to X. It is only for show (/power stats)."),
            Map.entry("first-words", "What a power says to a player who just got it (2.3.0): the rarer it is, the prouder. On or off, whether "
                    + "it is on the screen too, its voice, and whether its orb moves along."),
            Map.entry("powers", "One folder per power: on/off, roll chance, visual effects, unlock kills, "
                    + "and every ability with its damage (in hearts) and cooldown (in seconds)."));

    /** Icons for the big sections. */
    private static final Map<String, Material> SECTION_ICONS = Map.ofEntries(
            Map.entry("roll", Material.NETHER_STAR),
            Map.entry("rarity-weights", Material.GOLD_INGOT),
            Map.entry("unlock", Material.IRON_BARS),
            Map.entry("damage", Material.NETHERITE_SWORD),
            Map.entry("protection", Material.SHIELD),
            Map.entry("ultimates", Material.DRAGON_EGG),
            Map.entry("effects", Material.POTION),
            Map.entry("passives", Material.TOTEM_OF_UNDYING),
            Map.entry("controls", Material.LEVER),
            Map.entry("trust", Material.LEAD),
            Map.entry("hud", Material.ITEM_FRAME),
            Map.entry("vfx", Material.FIREWORK_ROCKET),
            Map.entry("reroll-card", Material.PAPER),
            Map.entry("powers", Material.ENCHANTED_BOOK),
            Map.entry("abilities", Material.BLAZE_POWDER),
            Map.entry("sounds", Material.NOTE_BLOCK),
            Map.entry("streaks", Material.BLAZE_POWDER),
            Map.entry("mastery", Material.ENCHANTED_BOOK),
            Map.entry("first-words", Material.OAK_SIGN));

    private static int[] buildSlots() {
        int[] s = new int[28];
        int i = 0;
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) s[i++] = row * 9 + col;
        }
        return s;
    }

    private final MythicPowers plugin;
    private final Map<UUID, Pending> typing = new ConcurrentHashMap<>();
    /** What each admin changed in this menu, newest first, so Undo can put it back. */
    private final Map<UUID, Deque<Undo>> history = new HashMap<>();

    public ConfigGui(MythicPowers plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    // =====================================================================================
    //                              THE SETTINGS LIST (folders)
    // =====================================================================================

    /**
     * Opens a folder of settings ("" = the main page with every section, worlds, players and reload), or one of the
     * pages that aren't a folder: SEARCH + words, CHANGES or PROBLEMS.
     */
    public void open(Player p, String path, int page) {
        if (path != null && path.startsWith("?")) {
            openSpecial(p, path, page);
            return;
        }
        FileConfiguration cfg = cfg();
        if (path == null) path = "";
        ConfigurationSection sec = path.isEmpty() ? cfg : cfg.getConfigurationSection(path);
        if (sec == null) {
            path = "";
            sec = cfg;
        }
        List<String> keys = new ArrayList<>(sec.getKeys(false));
        keys.remove("config-version"); // internal upgrade marker, not a setting
        if (path.isEmpty()) {
            // the plugin's ON/OFF switch comes first, as a button (its folder would only hold that one setting)
            keys.remove("plugin");
            keys.add(0, SWITCH);
            keys.add(PLAYERS);
            keys.add(RELOAD);
        }
        int pages = Math.max(1, (keys.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(Screen.LIST, path, page, parent(path), 0);
        Inventory inv = menu(p, h, path.isEmpty() ? "MythicPowers Settings" : crumb(path),
                path.isEmpty() ? null : (parent(path).isEmpty() ? "Settings" : crumb(parent(path))));

        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= keys.size()) break;
            String key = keys.get(index);
            String full = key.startsWith("#") || path.isEmpty() ? key : path + "." + key;
            inv.setItem(SLOTS[i], item(full));
            h.slots.put(SLOTS[i], full);
        }

        List<Component> about = new ArrayList<>();
        about.add(Component.text("Every change is saved to config.yml", NamedTextColor.GRAY));
        about.add(Component.text("and works right away.", NamedTextColor.GRAY));
        about.add(Component.empty());
        int changedHere = changedSettings(path).size();
        about.add(changedHere == 0
                ? Component.text("Everything here is at its default", NamedTextColor.DARK_GRAY)
                : Component.text("✎ " + changedHere + " setting" + (changedHere == 1 ? "" : "s") + " changed in here", GOLD));
        if (path.isEmpty()) {
            int problems = plugin.configProblems().size();
            about.add(problems == 0
                    ? Component.text("✔ No problems in config.yml", NamedTextColor.GREEN)
                    : Component.text("⚠ " + problems + " problem" + (problems == 1 ? "" : "s") + " in config.yml", NamedTextColor.RED));
        }
        about.add(Component.text("Page " + (page + 1) + "/" + pages + " · " + keys.size() + " entries", NamedTextColor.DARK_GRAY));
        inv.setItem(SLOT_HEADER, Items.item(Material.COMPARATOR,
                Component.text("⚙ " + (path.isEmpty() ? "MythicPowers Settings" : crumb(path)), GOLD).decoration(TextDecoration.BOLD, true),
                about, true));
        pageArrows(inv, page, pages);
        if (!path.isEmpty() && changedHere > 0) {
            setButton(inv, h, SLOT_FOLDER_RESET, TOOL_RESET_FOLDER, Items.item(Material.HONEY_BOTTLE,
                    Component.text("↺ Reset this folder", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text(changedHere + " changed setting" + (changedHere == 1 ? "" : "s") + " in here", NamedTextColor.GRAY),
                            Component.text("go back to their defaults.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text("Shift+click to reset", NamedTextColor.YELLOW),
                            Component.text("(Undo can bring them back)", NamedTextColor.DARK_GRAY)), false));
        }
        toolbar(p, inv, h);
        p.openInventory(inv);
    }

    private static void pageArrows(Inventory inv, int page, int pages) {
        if (page > 0) {
            inv.setItem(SLOT_PREV, Items.item(Material.ARROW, Component.text("← Previous page", NamedTextColor.YELLOW),
                    List.of(Component.text("Page " + page + " of " + pages, NamedTextColor.GRAY)), false));
        }
        if (page < pages - 1) {
            inv.setItem(SLOT_NEXT, Items.item(Material.ARROW, Component.text("Next page →", NamedTextColor.YELLOW),
                    List.of(Component.text("Page " + (page + 2) + " of " + pages, NamedTextColor.GRAY)), false));
        }
    }

    /**
     * The bottom row of every list page: Search, Changed settings, How to use, Undo and Problems.
     * (Back, the page arrows and Close sit between them.)
     */
    private void toolbar(Player p, Inventory inv, Holder h) {
        setButton(inv, h, SLOT_SEARCH, TOOL_SEARCH, Items.item(Material.SPYGLASS,
                Component.text("🔍 Search", NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Find any setting by a word, like", NamedTextColor.GRAY),
                        Component.text("cooldown, void, burn, orbs or lag.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click, then type it in chat", NamedTextColor.YELLOW)), false));
        int changed = changedSettings("").size();
        setButton(inv, h, SLOT_CHANGES, TOOL_CHANGES, Items.item(Material.WRITABLE_BOOK,
                Component.text("✎ Changed settings", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text(changed == 0 ? "Everything is at its default." : changed + " setting" + (changed == 1 ? "" : "s")
                                + " differ from the default.", NamedTextColor.GRAY),
                        Component.text("Each one can be reset from there.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to see them", NamedTextColor.YELLOW)), changed > 0));
        inv.setItem(SLOT_HELP, helpItem());
        Deque<Undo> undo = history.get(p.getUniqueId());
        if (undo != null && !undo.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("Takes back your last change:", NamedTextColor.GRAY));
            for (String line : Text.wrap(undo.peek().what(), 36)) lore.add(Component.text(line, VALUE));
            if (undo.size() > 1) lore.add(Component.text("(" + (undo.size() - 1) + " more before it)", NamedTextColor.DARK_GRAY));
            lore.add(Component.empty());
            lore.add(Component.text("Click to undo", NamedTextColor.YELLOW));
            setButton(inv, h, SLOT_UNDO, TOOL_UNDO, Items.item(Material.RECOVERY_COMPASS,
                    Component.text("↶ Undo", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true), lore, false));
        }
        int problems = plugin.configProblems().size();
        setButton(inv, h, SLOT_PROBLEMS, TOOL_PROBLEMS, problems == 0
                ? Items.item(Material.LIME_DYE, Component.text("✔ No problems", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true),
                        List.of(Component.text("config.yml has no mistakes.", NamedTextColor.GRAY)), false)
                : Items.item(Material.REDSTONE_TORCH,
                        Component.text("⚠ " + problems + " problem" + (problems == 1 ? "" : "s"), NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                        List.of(Component.text("Mistakes in config.yml: typos, wrong", NamedTextColor.GRAY),
                                Component.text("values, settings that don't exist.", NamedTextColor.GRAY),
                                Component.text("Each one uses its default until fixed.", NamedTextColor.GRAY),
                                Component.empty(),
                                Component.text("Click to see and fix them", NamedTextColor.YELLOW)), true));
    }

    private static ItemStack helpItem() {
        return Items.item(Material.KNOWLEDGE_BOOK,
                Component.text("How to use", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                List.of(
                        Component.text("Folders: ", NamedTextColor.YELLOW).append(Component.text("click to open", NamedTextColor.GRAY)),
                        Component.text("On/off: ", NamedTextColor.YELLOW).append(Component.text("click to switch", NamedTextColor.GRAY)),
                        Component.text("Numbers: ", NamedTextColor.YELLOW).append(Component.text("left +, right -", NamedTextColor.GRAY)),
                        Component.text("   shift+left: ", NamedTextColor.YELLOW).append(Component.text("number pad", NamedTextColor.GRAY)),
                        Component.text("Choices: ", NamedTextColor.YELLOW).append(Component.text("left next, right back", NamedTextColor.GRAY)),
                        Component.text("Lists: ", NamedTextColor.YELLOW).append(Component.text("click to open their menu", NamedTextColor.GRAY)),
                        Component.text("Names: ", NamedTextColor.YELLOW).append(Component.text("click and type in chat", NamedTextColor.GRAY)),
                        Component.text("Shift+right: ", NamedTextColor.YELLOW).append(Component.text("reset to the default", NamedTextColor.GRAY)),
                        Component.empty(),
                        Component.text("✎ gold = changed from the default", GOLD),
                        Component.text("🔍 Search · ✎ Changes · ↶ Undo · ⚠ Problems", NamedTextColor.GRAY),
                        Component.text("   are in the bottom row of every page.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Damage is in hearts: exactly what one hit does.", NamedTextColor.DARK_GRAY),
                        Component.text("Cooldowns are in seconds: exactly how long.", NamedTextColor.DARK_GRAY),
                        Component.text("Durations are in ticks: 20 = 1 second.", NamedTextColor.DARK_GRAY),
                        Component.text("You can also edit config.yml by hand and /power reload.", NamedTextColor.DARK_GRAY)), false);
    }

    // =====================================================================================
    //                     SEARCH, CHANGED SETTINGS AND PROBLEMS (not folders)
    // =====================================================================================

    private void openSpecial(Player p, String path, int page) {
        List<String> entries = new ArrayList<>();
        List<Component> about = new ArrayList<>();
        String title;
        Material icon;
        if (path.startsWith(SEARCH)) {
            String query = path.substring(SEARCH.length()).trim();
            entries.addAll(search(query));
            title = "Search: " + query;
            icon = Material.SPYGLASS;
            about.add(Component.text(entries.isEmpty() ? "Nothing found for \"" + query + "\"."
                    : entries.size() + " found for \"" + query + "\".", NamedTextColor.GRAY));
            about.add(Component.text("Click the spyglass below to search again.", NamedTextColor.DARK_GRAY));
        } else if (path.equals(CHANGES)) {
            entries.addAll(changedSettings(""));
            title = "Changed settings";
            icon = Material.WRITABLE_BOOK;
            about.add(Component.text(entries.isEmpty() ? "Everything is at its default."
                    : entries.size() + " setting" + (entries.size() == 1 ? "" : "s") + " differ from the default.", NamedTextColor.GRAY));
            about.add(Component.text("Shift+right click one to reset it.", NamedTextColor.DARK_GRAY));
        } else if (path.equals(PROBLEMS)) {
            for (ConfigCheck.Problem pr : plugin.configProblems()) {
                if (!entries.contains(PROBLEM + pr.path())) entries.add(PROBLEM + pr.path());
            }
            title = "Problems";
            icon = entries.isEmpty() ? Material.LIME_DYE : Material.REDSTONE_TORCH;
            about.add(Component.text(entries.isEmpty() ? "config.yml has no mistakes." : "Mistakes found in config.yml.", NamedTextColor.GRAY));
            about.add(Component.text("Each one uses its default until it's fixed.", NamedTextColor.DARK_GRAY));
            about.add(Component.text("Fix them here, or in the file and /power reload.", NamedTextColor.DARK_GRAY));
        } else {
            open(p, "", 0);
            return;
        }
        int pages = Math.max(1, (entries.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(Screen.LIST, path, page, "", 0);
        Inventory inv = menu(p, h, title, "Settings");
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= entries.size()) break;
            String entry = entries.get(index);
            inv.setItem(SLOTS[i], entry.startsWith(PROBLEM) ? problemItem(entry.substring(PROBLEM.length())) : item(entry, true));
            h.slots.put(SLOTS[i], entry);
        }
        about.add(Component.empty());
        about.add(Component.text("Page " + (page + 1) + "/" + pages, NamedTextColor.DARK_GRAY));
        inv.setItem(SLOT_HEADER, Items.item(icon, Component.text(title, GOLD).decoration(TextDecoration.BOLD, true), about, true));
        pageArrows(inv, page, pages);
        toolbar(p, inv, h);
        p.openInventory(inv);
    }

    /** Asks for words to search for, then shows every setting that has all of them. */
    private void askSearch(Player p, Runnable back) {
        prompt(p, List.of(Text.msg("Type what you're looking for, like cooldown, void, burn, orbs or lag.", NamedTextColor.GRAY),
                        Component.text("  It looks at every setting's name, its folder and what it does.", NamedTextColor.DARK_GRAY)),
                text -> open(p, SEARCH + text.trim(), 0), back);
    }

    /** Every setting (or folder) whose path, folder names or explanation has all the words. */
    private List<String> search(String query) {
        List<String> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return out;
        String[] words = q.split("\\s+");
        FileConfiguration cfg = cfg();
        for (String full : cfg.getKeys(true)) {
            if (full.equals("config-version")) continue;
            StringBuilder hay = new StringBuilder(full).append(' ').append(crumb(full));
            AbilitySpec a = abilityAt(full);
            if (a != null) hay.append(' ').append(a.name()).append(' ').append(a.description());
            if (!full.startsWith("powers")) hay.append(' ').append(String.join(" ", comments(full)));
            String text = hay.toString().toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String w : words) {
                if (!text.contains(w)) {
                    all = false;
                    break;
                }
            }
            if (all) out.add(full);
        }
        // a folder that matches stands for everything inside it
        List<String> folders = new ArrayList<>();
        for (String f : out) {
            if (cfg.isConfigurationSection(f)) folders.add(f);
        }
        out.removeIf(f -> insideAny(f, folders));
        return out;
    }

    private static boolean insideAny(String path, List<String> folders) {
        for (String folder : folders) {
            if (path.startsWith(folder + ".")) return true;
        }
        return false;
    }

    /** Every setting in a folder ("" = everywhere) that isn't at its default. */
    private List<String> changedSettings(String folder) {
        List<String> out = new ArrayList<>();
        FileConfiguration cfg = cfg();
        for (String full : cfg.getKeys(true)) {
            if (!folder.isEmpty() && !full.startsWith(folder + ".")) continue;
            if (full.equals("config-version") || cfg.isConfigurationSection(full)) continue;
            if (changed(full)) out.add(full);
        }
        return out;
    }

    /** True if a setting has a default and isn't at it. */
    private boolean changed(String full) {
        Object def = defaultOf(full);
        return def != null && !same(cfg().get(full), def);
    }

    /** Equal settings: numbers by value (5 = 5.0), text without caring about capitals, lists item by item. */
    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return Math.abs(x.doubleValue() - y.doubleValue()) < 1e-9;
        if (a instanceof String x && b instanceof String y) return x.trim().equalsIgnoreCase(y.trim());
        if (a instanceof List<?> x && b instanceof List<?> y) {
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) {
                if (!same(x.get(i), y.get(i))) return false;
            }
            return true;
        }
        return Objects.equals(a, b);
    }

    /** One entry of the Problems page: what's wrong with that setting, and how to get to it. */
    private ItemStack problemItem(String path) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(path, NamedTextColor.DARK_AQUA));
        boolean unknown = false;
        for (ConfigCheck.Problem pr : plugin.configProblems()) {
            if (!pr.path().equals(path)) continue;
            unknown |= pr.unknown();
            for (String line : Text.wrap(pr.message(), 40)) lore.add(Component.text(line, NamedTextColor.GRAY));
        }
        lore.add(Component.empty());
        lore.add(Component.text("Click: go to it", NamedTextColor.YELLOW));
        if (unknown) lore.add(Component.text("Shift+right click: delete it", NamedTextColor.YELLOW));
        return Items.item(unknown ? Material.BARRIER : Material.REDSTONE_TORCH,
                Component.text("⚠ " + label(path), NamedTextColor.RED).decoration(TextDecoration.BOLD, true), lore, false);
    }

    /** A click on a problem: open the folder it is in, or delete a setting that doesn't exist (shift+right click). */
    private void problemClick(Player p, String path, ClickType click, Runnable here) {
        boolean unknown = !ConfigCheck.known(cfg(), path);
        if (unknown && click == ClickType.SHIFT_RIGHT) {
            apply(p, path, null, here);
            return;
        }
        String folder = !unknown && cfg().isConfigurationSection(path) ? path : parent(path);
        click(p);
        later(() -> open(p, folder, 0));
    }

    /** A power, its abilities and each ability at a glance: damage, cooldown, size, duration and effect. */
    private List<Component> summary(String full) {
        List<Component> out = new ArrayList<>();
        String[] parts = full.split("\\.");
        if (parts.length < 2 || !parts[0].equals("powers")) return out;
        Power power = Power.fromId(parts[1]);
        if (power == null) return out;
        PowerManager pm = plugin.powers();
        if (parts.length == 2 || (parts.length == 3 && parts[2].equals("abilities"))) {
            if (parts.length == 2 && !cfg().getBoolean(full + ".enabled", true)) {
                out.add(Component.text("✖ Turned off: nobody can roll it", NamedTextColor.RED));
            }
            for (int slot = 1; slot <= power.abilityCount(); slot++) {
                AbilitySpec a = pm.spec(power, slot);
                boolean on = pm.abilityEnabled(power, slot);
                out.add(Component.text(slot + ". " + (a.ultimate() ? "✦ " : "• ") + a.name(),
                                on ? power.theme().text() : NamedTextColor.DARK_GRAY)
                        .append(Component.text("  ❤" + Text.num(a.damage() / 2.0) + "  ⌛" + pm.cooldownText(power, slot) + (on ? "" : "  (off)"), NamedTextColor.GRAY)));
            }
            return out;
        }
        if (parts.length != 4 || !parts[2].equals("abilities")) return out;
        int slot;
        try {
            slot = Integer.parseInt(parts[3]);
        } catch (NumberFormatException ex) {
            return out;
        }
        if (slot < 1 || slot > power.abilityCount()) return out;
        AbilitySpec a = pm.spec(power, slot);
        if (!pm.abilityEnabled(power, slot)) out.add(Component.text("✖ Turned off: nobody can use it", NamedTextColor.RED));
        out.add(stat("❤ ", Text.num(a.damage() / 2.0) + " hearts " + a.meaning().hit()));
        if (a.hasFinale()) out.add(stat("✸ ", Text.num(a.finaleDamage() / 2.0) + " hearts " + a.meaning().finale()));
        out.add(stat("⌛ ", pm.cooldownText(power, slot) + " cooldown"));
        StringBuilder size = new StringBuilder();
        if (a.radiusHelp() != null) size.append("radius ").append(Text.num(a.radius()));
        if (a.rangeHelp() != null) size.append(size.length() > 0 ? " · " : "").append("range ").append(Text.num(a.range()));
        if (size.length() > 0) out.add(stat("◎ ", size + " blocks"));
        String dur = a.durationShort();
        if (!dur.isEmpty()) out.add(stat("⏱ ", dur));
        if (a.status() != Status.NONE) {
            out.add(stat("✧ ", pm.statusLabel(a.status())
                    + (pm.statusWorks(a.status()) ? "" : " (off: a potion effect, Effects › Potion Effects)")));
        }
        return out;
    }

    private static Component stat(String icon, String text) {
        return Component.text(icon, GOLD).append(Component.text(text, VALUE));
    }

    /** Where Back goes from an editor: the folder's name, or the page it came from. */
    private String backName(String back) {
        if (back.isEmpty()) return "Settings";
        if (back.startsWith(SEARCH)) return "Search";
        if (back.equals(CHANGES)) return "Changed settings";
        if (back.equals(PROBLEMS)) return "Problems";
        return crumb(back);
    }

    /** One entry of the settings list. */
    private ItemStack item(String full) {
        return item(full, false);
    }

    /** One entry of a list. where = also say which folder it is in (search results and changed settings). */
    private ItemStack item(String full, boolean where) {
        if (full.equals(SWITCH)) {
            boolean on = plugin.pluginOn();
            return Items.item(on ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    Component.text("⏻ MythicPowers: " + (on ? "ON" : "OFF"), on ? NamedTextColor.GREEN : NamedTextColor.RED)
                            .decoration(TextDecoration.BOLD, true),
                    List.of(Component.text(on ? "Powers work for everyone." : "Nobody can use powers right now.", NamedTextColor.GRAY),
                            Component.text("Off = no rolls, abilities, passives, HUD", NamedTextColor.GRAY),
                            Component.text("or orbs anywhere. Players keep their", NamedTextColor.GRAY),
                            Component.text("power and kills, and the plugin", NamedTextColor.GRAY),
                            Component.text("stays installed.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text(on ? "Shift+click to turn it OFF" : "Click to turn it ON", NamedTextColor.YELLOW),
                            Component.text("(or /power plugin " + (on ? "off" : "on") + ")", NamedTextColor.DARK_GRAY)), !on);
        }
        if (full.equals(PLAYERS)) {
            return Items.item(Material.PLAYER_HEAD, Component.text("👥 Players", GOLD).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Give, reroll or remove a player's power,", NamedTextColor.GRAY),
                            Component.text("set their kills, reset their cooldowns", NamedTextColor.GRAY),
                            Component.text("and hand out Reverse Cards.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text(Bukkit.getOnlinePlayers().size() + " online", NamedTextColor.DARK_GRAY),
                            Component.text("Click to open", NamedTextColor.YELLOW)), false);
        }
        if (full.equals(RELOAD)) {
            return Items.item(Material.WRITABLE_BOOK, Component.text("⟳ Reload config.yml", GOLD).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Reads config.yml again, after you", NamedTextColor.GRAY),
                            Component.text("edited the file by hand.", NamedTextColor.GRAY),
                            Component.text("(Changes in this menu work right away.)", NamedTextColor.DARK_GRAY),
                            Component.empty(),
                            Component.text("Click to reload", NamedTextColor.YELLOW)), false);
        }
        if (full.equals(WORLDS)) {
            int off = plugin.powers().disabledWorlds().size();
            return Items.item(Material.GRASS_BLOCK, Component.text("🌍 Worlds", GOLD).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Turn powers on or off in each world", NamedTextColor.GRAY),
                            Component.text("(Multiverse worlds too).", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text(off == 0 ? "Powers are on in every world" : "Powers are off in " + off + " world" + (off == 1 ? "" : "s"),
                                    NamedTextColor.DARK_GRAY),
                            Component.text("Click to open", NamedTextColor.YELLOW)), false);
        }

        FileConfiguration cfg = cfg();
        String key = last(full);
        Object v = cfg.get(full);
        List<Component> lore = new ArrayList<>();
        if (where) {
            lore.add(Component.text("📁 " + (parent(full).isEmpty() ? "Settings" : crumb(parent(full))), NamedTextColor.DARK_AQUA));
        }
        for (String c : comments(full)) lore.add(Component.text(c, NamedTextColor.DARK_GRAY));
        if (!lore.isEmpty()) lore.add(Component.empty());

        if (cfg.isConfigurationSection(full)) {
            ConfigurationSection sec = cfg.getConfigurationSection(full);
            int size = sec == null ? 0 : sec.getKeys(false).size();
            Power power = parent(full).equals("powers") ? Power.fromId(key) : null;
            if (power != null) {
                // a power's folder also says how likely it is to be rolled
                double c = plugin.powers().chance(power);
                if (c <= 0) {
                    lore.add(Component.text("✖ Can't be rolled", NamedTextColor.RED));
                } else {
                    double pct = c * 100.0;
                    lore.add(Component.text("Roll chance: ", NamedTextColor.GRAY).append(Component.text(
                            String.format(Locale.US, pct < 0.1 ? "%.3f%%" : "%.1f%%", pct)
                                    + "  (about 1 in " + String.format(Locale.US, "%,d", Math.max(1, Math.round(1 / c))) + ")", VALUE)));
                }
            }
            // a power, its abilities and each ability show their numbers at a glance
            List<Component> glance = summary(full);
            if (!glance.isEmpty()) {
                lore.addAll(glance);
                lore.add(Component.empty());
            }
            lore.add(Component.text(size + " settings inside", NamedTextColor.GRAY));
            int changedInside = changedSettings(full).size();
            if (changedInside > 0) lore.add(Component.text("✎ " + changedInside + " changed inside", GOLD));
            boolean known = ConfigCheck.known(cfg, full);
            if (!known) lore.add(Component.text("⚠ This folder doesn't exist in MythicPowers: it does nothing", NamedTextColor.RED));
            lore.add(Component.empty());
            lore.add(Component.text("Click to open", NamedTextColor.YELLOW));
            if (!known) lore.add(Component.text("Shift+right click: delete it", NamedTextColor.YELLOW));
            return Items.item(sectionIcon(full), Component.text("📁 " + label(full), known ? GOLD : NamedTextColor.RED)
                    .decoration(TextDecoration.BOLD, true), lore, false);
        }

        boolean edited = changed(full);
        Component name = Component.text((edited ? "✎ " : "") + label(full), edited ? GOLD : NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, true);
        if (full.endsWith(".passive.effects")) {
            lore.add(Component.text("Now:", NamedTextColor.GRAY));
            List<String> list = cfg.getStringList(full);
            if (list.isEmpty()) lore.add(Component.text("  (no potion effects)", NamedTextColor.DARK_GRAY));
            for (String s : list) {
                Passive.Buff b = Passive.parse(s);
                lore.add(Component.text("  • " + (b == null ? s : Passive.pretty(b)), VALUE));
            }
            lore.add(Component.empty());
            lore.add(Component.text("Click to pick the effects", NamedTextColor.YELLOW));
            addReset(lore, full);
            return Items.item(Material.BREWING_STAND, name, lore, false);
        }
        if (full.endsWith(".unlock-kills")) {
            Power power = powerOf(full);
            if (power != null) {
                lore.add(Component.text(cfg.isList(full) ? "Now (its own numbers):" : "Now (from the Unlock section):", NamedTextColor.GRAY));
                for (int slot = 2; slot <= power.abilityCount(); slot++) {
                    lore.add(Component.text("  " + PowerManager.slotLabel(slot) + ": "
                            + plugin.powers().requiredKills(power, slot) + " kills", VALUE));
                }
            }
            lore.add(Component.empty());
            lore.add(Component.text("Click to change", NamedTextColor.YELLOW));
            addReset(lore, full);
            return Items.item(Material.SKELETON_SKULL, name, lore, false);
        }
        if (full.equals("roll.announce-rarities")) {
            lore.add(Component.text("Now:", NamedTextColor.GRAY));
            List<String> list = cfg.getStringList(full);
            if (list.isEmpty()) lore.add(Component.text("  (none)", NamedTextColor.DARK_GRAY));
            for (String s : list) lore.add(Component.text("  • " + s, VALUE));
            lore.add(Component.empty());
            lore.add(Component.text("Click to pick the rarities", NamedTextColor.YELLOW));
            addReset(lore, full);
            return Items.item(Material.BELL, name, lore, false);
        }
        if (v instanceof Boolean b) {
            lore.add(Component.text("Now: ", NamedTextColor.GRAY)
                    .append(b ? Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                            : Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)));
            lore.add(Component.empty());
            lore.add(Component.text("Click to switch", NamedTextColor.YELLOW));
            addReset(lore, full);
            return Items.item(Heads.head(b ? Heads.ON : Heads.OFF), name, lore, false);
        }
        if (v instanceof Number n) {
            lore.add(Component.text("Now: ", NamedTextColor.GRAY).append(Component.text(now(full, n), VALUE).decoration(TextDecoration.BOLD, true))
                    .append(Component.text(hint(full, n), NamedTextColor.DARK_GRAY)));
            lore.add(Component.empty());
            String step = fmt(step(from(full, n)));
            lore.add(Component.text("Left click: +" + step, NamedTextColor.YELLOW));
            lore.add(Component.text("Right click: -" + step, NamedTextColor.YELLOW));
            lore.add(Component.text("Shift+left click: number pad", NamedTextColor.YELLOW));
            addReset(lore, full);
            return Items.item(numberIcon(key), name, lore, false);
        }
        if (v instanceof List<?> list) {
            lore.add(Component.text("Now (" + list.size() + "):", NamedTextColor.GRAY));
            if (list.isEmpty()) lore.add(Component.text("  (empty)", NamedTextColor.DARK_GRAY));
            for (int i = 0; i < Math.min(8, list.size()); i++) {
                lore.add(Component.text("  • " + list.get(i), VALUE));
            }
            if (list.size() > 8) lore.add(Component.text("  … and " + (list.size() - 8) + " more", NamedTextColor.DARK_GRAY));
            lore.add(Component.empty());
            lore.add(Component.text("Click to type a new list", NamedTextColor.YELLOW));
            lore.add(Component.text("(separate items with commas)", NamedTextColor.DARK_GRAY));
            addReset(lore, full);
            return Items.item(Material.WRITABLE_BOOK, name, lore, false);
        }
        // text (or anything else)
        String s = String.valueOf(v);
        lore.add(Component.text("Now: ", NamedTextColor.GRAY).append(Component.text(s, VALUE).decoration(TextDecoration.BOLD, true)));
        lore.add(Component.empty());
        List<String> choices = choices(full);
        if (choices != null) {
            for (String line : Text.wrap("Options: " + String.join(", ", choices), 40)) {
                lore.add(Component.text(line, NamedTextColor.DARK_GRAY));
            }
            lore.add(Component.text("Left click: next · Right click: previous", NamedTextColor.YELLOW));
            lore.add(Component.text("Shift+left click: type it", NamedTextColor.YELLOW));
        } else {
            lore.add(Component.text("Click to type a new value in chat", NamedTextColor.YELLOW));
        }
        addReset(lore, full);
        return Items.item(Material.NAME_TAG, name, lore, false);
    }

    /** The last lines of a setting: changed or not, how to reset it, or that it doesn't exist. */
    private void addReset(List<Component> lore, String full) {
        Object def = defaultOf(full);
        if (def == null) {
            if (!ConfigCheck.known(cfg(), full)) {
                lore.add(Component.text("⚠ This setting doesn't exist in MythicPowers: it does nothing", NamedTextColor.RED));
                lore.add(Component.text("Shift+right click: delete it", NamedTextColor.YELLOW));
            }
            return;
        }
        if (changed(full)) lore.add(Component.text("✎ Changed from the default (" + shortValue(full, def) + ")", GOLD));
        lore.add(Component.text("Shift+right click: reset (" + shortValue(full, def) + ")", NamedTextColor.DARK_GRAY));
    }

    private ItemStack sectionIcon(String full) {
        String parent = parent(full);
        String key = last(full);
        if (parent.equals("powers")) {
            Power p = Power.fromId(key);
            if (p != null) return Heads.of(p);
        }
        if (parent.endsWith(".abilities")) {
            Power p = Power.fromId(last(parent(parent)));
            try {
                int slot = Integer.parseInt(key);
                if (p != null && slot >= 1 && slot <= p.abilityCount()) return Heads.of(p, slot);
            } catch (NumberFormatException ignored) {
                // not a slot number
            }
        }
        if (key.equals("passive") && parent.startsWith("powers.")) return Heads.head(Heads.PASSIVE);
        return new ItemStack(SECTION_ICONS.getOrDefault(key, Material.CHEST));
    }

    private static Material numberIcon(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.contains("damage") || k.contains("per-hit") || k.contains("burst")) return Material.IRON_SWORD;
        if (k.contains("cooldown") || k.contains("seconds") || k.contains("ticks") || k.contains("duration")) return Material.CLOCK;
        if (k.contains("radius") || k.contains("range")) return Material.SPYGLASS;
        if (k.contains("weight")) return Material.GOLD_NUGGET;
        if (k.contains("intensity") || k.contains("particle") || k.contains("spark")) return Material.GLOWSTONE_DUST;
        if (k.contains("kills")) return Material.SKELETON_SKULL;
        if (k.contains("percent") || k.contains("health") || k.contains("hearts")) return Material.GLISTERING_MELON_SLICE;
        if (k.contains("multiplier") || k.contains("reduction") || k.contains("bypass")) return Material.REPEATER;
        return Material.COMPARATOR;
    }

    /** Extra explanation after a number, e.g. "3.0  hearts" for damage or "60  (3s)" for ticks. */
    private static String hint(String full, Number n) {
        String k = last(full).toLowerCase(Locale.ROOT);
        if (k.equals("damage") || k.equals("finale-damage") || k.equals("min-per-hit") || k.equals("burst-cap")
                || k.equals("leave-health")) {
            return "  hearts";
        }
        String seconds = "  (" + Text.num(n.doubleValue() / 20.0) + "s)";
        if (k.equals("duration")) {
            // an ability's duration is a time for most of them, but for some it is how many there are of something
            AbilitySpec a = abilityAt(full);
            if (a == null) return "  (" + Text.num(n.doubleValue() / 20.0) + "s if it's a time)";
            return a.timed() ? seconds : "";
        }
        if (k.endsWith("-ticks")) return seconds;
        if (likeEveryPower(full, n)) return "  (like every power)";
        if (k.equals("cooldown") || k.endsWith("-cooldown") || k.endsWith("-seconds")) return "  seconds";
        if (k.equals("radius") || k.equals("range")) return "  blocks";
        return "";
    }

    // =====================================================================================
    //                                       CLICKS
    // =====================================================================================

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!p.hasPermission(ADMIN)) {
            later(p::closeInventory);
            return;
        }
        int slot = e.getRawSlot();
        ClickType click = e.getClick();
        if (slot == SLOT_CLOSE) {
            later(p::closeInventory);
            return;
        }
        if (slot == SLOT_BACK) {
            if (h.screen != Screen.LIST) {
                click(p);
                later(() -> open(p, h.back, h.backPage));
            } else if (!h.path.isEmpty()) {
                click(p);
                // search, changed settings and problems go back to the main page
                later(() -> open(p, h.path.startsWith("?") ? "" : parent(h.path), 0));
            }
            return;
        }
        if (h.screen == Screen.LIST && slot == SLOT_PREV) {
            later(() -> open(p, h.path, h.page - 1));
            return;
        }
        if (h.screen == Screen.LIST && slot == SLOT_NEXT) {
            later(() -> open(p, h.path, h.page + 1));
            return;
        }
        String action = h.slots.get(slot);
        if (action == null) return;
        switch (h.screen) {
            case LIST -> handle(p, h, action, click);
            case NUMBER -> numberClick(p, h, action);
            case RARITIES -> rarityClick(p, h, action);
            case EFFECTS -> effectClick(p, h, action, click);
            case UNLOCK -> unlockClick(p, h, action, click);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }

    /** A click on an entry of the settings list (or a toolbar button). */
    private void handle(Player p, Holder h, String full, ClickType click) {
        Runnable here = () -> open(p, h.path, h.page);
        switch (full) {
            case TOOL_SEARCH -> {
                askSearch(p, here);
                return;
            }
            case TOOL_CHANGES -> {
                click(p);
                later(() -> open(p, CHANGES, 0));
                return;
            }
            case TOOL_PROBLEMS -> {
                click(p);
                later(() -> open(p, PROBLEMS, 0));
                return;
            }
            case TOOL_UNDO -> {
                undo(p, here);
                return;
            }
            case TOOL_RESET_FOLDER -> {
                resetFolder(p, h.path, click, here);
                return;
            }
            default -> { }
        }
        if (full.startsWith(PROBLEM)) {
            problemClick(p, full.substring(PROBLEM.length()), click, here);
            return;
        }
        if (full.equals(SWITCH)) {
            boolean on = plugin.pluginOn();
            // turning everything off takes a shift+click, so it can't happen by accident
            if (on && !click.isShiftClick()) {
                p.sendMessage(Text.msg("Shift+click to turn MythicPowers off for everyone.", NamedTextColor.YELLOW));
                return;
            }
            plugin.setPluginOn(!on);
            p.sendMessage(Text.msg(Component.text("MythicPowers is now ", NamedTextColor.GRAY)
                    .append(on ? Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)
                            : Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true))
                    .append(Component.text(on ? ". Turn it back on here or with /power plugin on." : ".", NamedTextColor.GRAY))));
            plugin.warnIfUnsaved(p);
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, on ? 0.8f : 1.6f);
            later(here);
            return;
        }
        if (full.equals(PLAYERS)) {
            click(p);
            later(() -> plugin.adminGui().openPlayers(p, 0));
            return;
        }
        if (full.equals(WORLDS)) {
            click(p);
            later(() -> plugin.adminGui().openWorlds(p, 0));
            return;
        }
        if (full.equals(RELOAD)) {
            if (plugin.reloadAll()) {
                p.sendMessage(Text.msg("config.yml reloaded.", NamedTextColor.GREEN));
                ConfigCheck.report(p, plugin.configProblems());
                Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
            } else {
                p.sendMessage(Text.msg("config.yml has a mistake and can't be read (the console says where). "
                        + "Nothing was reloaded and the file was not changed.", NamedTextColor.RED));
                Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
            }
            later(here);
            return;
        }
        FileConfiguration cfg = cfg();
        // a setting or folder that doesn't exist in MythicPowers (a typo in config.yml): shift+right click deletes it
        if (click == ClickType.SHIFT_RIGHT && !ConfigCheck.known(cfg, full)) {
            apply(p, full, null, here);
            return;
        }
        if (cfg.isConfigurationSection(full)) {
            click(p);
            later(() -> open(p, full, 0));
            return;
        }
        if (click == ClickType.SHIFT_RIGHT) {
            resetTo(p, full, here);
            return;
        }
        // lists get their own click menus
        if (full.endsWith(".passive.effects")) {
            click(p);
            later(() -> openEffects(p, full, h.path, h.page));
            return;
        }
        if (full.endsWith(".unlock-kills")) {
            click(p);
            later(() -> openUnlock(p, full, h.path, h.page));
            return;
        }
        if (full.equals("roll.announce-rarities")) {
            click(p);
            later(() -> openRarities(p, full, h.path, h.page));
            return;
        }
        Object v = cfg.get(full);
        if (v instanceof Boolean b) {
            apply(p, full, !b, here);
        } else if (v instanceof Number n) {
            if (click == ClickType.SHIFT_LEFT) {
                click(p);
                later(() -> openNumber(p, full, h.path, h.page));
                return;
            }
            int dir = click.isRightClick() ? -1 : 1;
            Number from = from(full, n);
            apply(p, full, clampNumber(full, v, from.doubleValue() + dir * step(from).doubleValue()), here);
        } else if (v instanceof String s && choices(full) != null) {
            if (click == ClickType.SHIFT_LEFT) {
                askSetting(p, full, here);
                return;
            }
            List<String> options = choices(full);
            int i = Math.max(0, indexOf(options, s));
            int next = Math.floorMod(i + (click.isRightClick() ? -1 : 1), options.size());
            apply(p, full, options.get(next), here);
        } else {
            askSetting(p, full, here);
        }
    }

    private static boolean isWhole(Object v) {
        return v instanceof Integer || v instanceof Long || v instanceof Short || v instanceof Byte;
    }

    /** True for an ability without a cooldown of its own (2.9.4: -1): it has the one every power has (the Abilities section). */
    private static boolean likeEveryPower(String full, Object v) {
        return v instanceof Number n && n.doubleValue() < 0 && last(full).equals("cooldown") && abilityAt(full) != null;
    }

    /** The number a click changes: the setting's, or the cooldown an ability has now if it has none of its own. */
    private Number from(String full, Number n) {
        if (!likeEveryPower(full, n)) return n;
        return cfg().getDouble(PowerManager.cooldownPath(Integer.parseInt(last(parent(full)))));
    }

    /** What a number setting is now, the way the menu shows it: "15s" for an ability that recharges like in every power. */
    private String now(String full, Number n) {
        return likeEveryPower(full, n) ? plugin.powers().cooldownText(powerOf(full), Integer.parseInt(last(parent(full)))) : fmt(n);
    }

    /** How much one click changes a number. */
    private static Number step(Object v) {
        if (isWhole(v)) return 1;
        double a = Math.abs(((Number) v).doubleValue());
        if (a >= 10) return 1.0;
        if (a >= 2) return 0.5;
        return 0.1;
    }

    /**
     * A new value for a number setting: rounded, kept inside what the setting allows (ConfigCheck.range, so the menu
     * can never make a value the Problems page would complain about), and whole if the setting is whole.
     */
    private static Object clampNumber(String full, Object old, double next) {
        double[] r = ConfigCheck.range(full);
        // (-1 isn't a cooldown one gets to by clicking: Reset puts it back)
        double least = abilityAt(full) != null && last(full).equals("cooldown") ? 0 : r[0];
        next = Math.max(least, Math.min(r[1], Math.round(next * 100.0) / 100.0));
        return isWhole(old) ? (Object) (int) Math.round(next) : (Object) next;
    }

    /** "0 or more", "from 0 to 1"... for a number setting. */
    private static String allowed(String full) {
        double[] r = ConfigCheck.range(full);
        return r[1] == Double.MAX_VALUE ? fmt(r[0]) + " or more" : "from " + fmt(r[0]) + " to " + fmt(r[1]);
    }

    // =====================================================================================
    //                                   THE NUMBER PAD
    // =====================================================================================

    /** Big and small steps, reset and "type an exact number" for one number setting. */
    private void openNumber(Player p, String full, String back, int backPage) {
        Object v = cfg().get(full);
        if (!(v instanceof Number n)) {
            open(p, back, backPage);
            return;
        }
        boolean whole = isWhole(v);
        Holder h = new Holder(Screen.NUMBER, full, 0, back, backPage);
        Inventory inv = menu(p, h, label(full), backName(back));
        inv.setItem(SLOT_HEADER, infoItem(full, List.of()));

        double[] steps = whole ? new double[]{1, 10, 100} : new double[]{0.1, 1, 10};
        int[] minus = {21, 20, 19};
        int[] plus = {23, 24, 25};
        for (int i = 0; i < 3; i++) {
            setButton(inv, h, minus[i], "add:" + (-steps[i]), stepButton(-steps[i], whole));
            setButton(inv, h, plus[i], "add:" + steps[i], stepButton(steps[i], whole));
        }
        if (!whole) {
            setButton(inv, h, 30, "add:-0.01", stepButton(-0.01, false));
            setButton(inv, h, 32, "add:0.01", stepButton(0.01, false));
        }
        setButton(inv, h, SLOT_VALUE, "type", Items.item(numberIcon(last(full)),
                Component.text(now(full, n), VALUE).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Now" + hint(full, n), NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to type an exact number", NamedTextColor.YELLOW)), true));
        Object def = defaultOf(full);
        if (def != null) {
            setButton(inv, h, SLOT_RESET, "reset", Items.item(Material.HONEY_BOTTLE,
                    Component.text("↺ Reset to the default", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("Default: " + shortValue(full, def), NamedTextColor.GRAY)), false));
        }
        setButton(inv, h, SLOT_EXTRA, "type", Items.item(Material.NAME_TAG,
                Component.text("⌨ Type an exact number", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Type it in chat, like 2.5", NamedTextColor.GRAY)), false));
        p.openInventory(inv);
    }

    private static ItemStack stepButton(double delta, boolean whole) {
        boolean add = delta > 0;
        double a = Math.abs(delta);
        String amount = whole ? String.valueOf(Math.round(a)) : fmt(a);
        return Items.item(add ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                Component.text((add ? "+" : "-") + amount, add ? NamedTextColor.GREEN : NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Click to " + (add ? "add " : "take away ") + amount, NamedTextColor.GRAY)), false);
    }

    private void numberClick(Player p, Holder h, String action) {
        String full = h.path;
        Runnable again = () -> openNumber(p, full, h.back, h.backPage);
        if (action.equals("reset")) {
            resetTo(p, full, again);
        } else if (action.equals("type")) {
            askSetting(p, full, again);
        } else if (action.startsWith("add:")) {
            Object v = cfg().get(full);
            if (!(v instanceof Number n)) {
                later(() -> open(p, h.back, h.backPage));
                return;
            }
            double delta = Double.parseDouble(action.substring(4));
            apply(p, full, clampNumber(full, v, from(full, n).doubleValue() + delta), again);
        }
    }

    // =====================================================================================
    //                         ROLLS ANNOUNCED TO EVERYONE (roll.announce-rarities)
    // =====================================================================================

    private void openRarities(Player p, String full, String back, int backPage) {
        Holder h = new Holder(Screen.RARITIES, full, 0, back, backPage);
        Inventory inv = menu(p, h, label(full), backName(back));
        inv.setItem(SLOT_HEADER, infoItem(full, List.of(Component.text("Click a rarity to switch it.", NamedTextColor.YELLOW))));
        List<String> now = cfg().getStringList(full);
        Rarity[] all = Rarity.values();
        for (int i = 0; i < all.length; i++) {
            Rarity r = all[all.length - 1 - i];
            boolean on = listed(now, r);
            setButton(inv, h, 20 + i, "rarity:" + r.name(), Items.item(r.pane(), r.display(),
                    List.of(Component.text("Announced to everyone: ", NamedTextColor.GRAY)
                                    .append(on ? Component.text("YES", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                                            : Component.text("NO", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)),
                            Component.empty(),
                            Component.text("Click to switch", NamedTextColor.YELLOW)), on));
        }
        addResetButton(inv, h, full);
        p.openInventory(inv);
    }

    private void rarityClick(Player p, Holder h, String action) {
        String full = h.path;
        Runnable again = () -> openRarities(p, full, h.back, h.backPage);
        if (action.equals("reset")) {
            resetTo(p, full, again);
            return;
        }
        if (!action.startsWith("rarity:")) return;
        String picked = action.substring(7);
        List<String> now = cfg().getStringList(full);
        List<String> out = new ArrayList<>();
        for (Rarity r : Rarity.values()) {
            boolean on = listed(now, r);
            if (r.name().equals(picked)) on = !on;
            if (on) out.add(r.name());
        }
        apply(p, full, out, again);
    }

    /** True if the list names this rarity (SECRET may also be written ??? or the old VOIDBORN). */
    private static boolean listed(List<String> list, Rarity r) {
        for (String s : list) {
            if (Rarity.fromName(s) == r) return true;
        }
        return false;
    }

    private static boolean contains(List<String> list, String value) {
        for (String s : list) {
            if (s.equalsIgnoreCase(value)) return true;
        }
        return false;
    }

    // =====================================================================================
    //                    A POWER'S PASSIVE POTION EFFECTS (powers.<id>.passive.effects)
    // =====================================================================================

    private void openEffects(Player p, String full, String back, int backPage) {
        Holder h = new Holder(Screen.EFFECTS, full, 0, back, backPage);
        Inventory inv = menu(p, h, label(full), backName(back));
        inv.setItem(SLOT_HEADER, infoItem(full, List.of(
                Component.text("Left click: +1 level", NamedTextColor.YELLOW),
                Component.text("Right click: -1 level (0 = off)", NamedTextColor.YELLOW))));
        Map<String, Integer> levels = effectLevels(full);
        int i = 0;
        for (String name : Passive.effectNames()) {
            if (i >= SLOTS.length) break;
            setButton(inv, h, SLOTS[i++], "effect:" + name, effectItem(name, levels.getOrDefault(name, 0)));
        }
        addResetButton(inv, h, full);
        setButton(inv, h, SLOT_EXTRA, "clear", Items.item(Material.MILK_BUCKET,
                Component.text("✖ No potion effects", NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Takes every effect away from this passive.", NamedTextColor.GRAY)), false));
        p.openInventory(inv);
    }

    private ItemStack effectItem(String name, int level) {
        Passive.Buff any = Passive.parse(name);
        String shown = level > 0 && any != null ? Passive.pretty(new Passive.Buff(any.type(), level - 1)) : titleCase(name);
        ItemStack it = Items.item(EFFECT_ICONS.getOrDefault(name, Material.POTION),
                Component.text(shown, level > 0 ? NamedTextColor.GREEN : NamedTextColor.GRAY).decoration(TextDecoration.BOLD, true),
                List.of(Component.text(level > 0 ? "Level " + level : "Off", level > 0 ? VALUE : NamedTextColor.DARK_GRAY),
                        Component.empty(),
                        Component.text("Left click: +1 level", NamedTextColor.YELLOW),
                        Component.text("Right click: -1 level", NamedTextColor.YELLOW)), level > 0);
        if (level > 1) it.setAmount(Math.min(64, level));
        return it;
    }

    /** SPEED -> 2 for "SPEED 2", in the order config.yml lists them. */
    private Map<String, Integer> effectLevels(String full) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String s : cfg().getStringList(full)) {
            Passive.Buff b = Passive.parse(s);
            if (b != null) out.put(Passive.name(b.type()), b.amplifier() + 1);
        }
        return out;
    }

    private void effectClick(Player p, Holder h, String action, ClickType click) {
        String full = h.path;
        Runnable again = () -> openEffects(p, full, h.back, h.backPage);
        if (action.equals("reset")) {
            resetTo(p, full, again);
            return;
        }
        if (action.equals("clear")) {
            apply(p, full, new ArrayList<String>(), again);
            return;
        }
        if (!action.startsWith("effect:")) return;
        String name = action.substring(7);
        Map<String, Integer> levels = effectLevels(full);
        int level = levels.getOrDefault(name, 0) + (click.isRightClick() ? -1 : 1);
        levels.put(name, Math.max(0, Math.min(10, level)));
        List<String> out = new ArrayList<>();
        for (String n : Passive.effectNames()) {
            int l = levels.getOrDefault(n, 0);
            if (l > 0) out.add(n + " " + l);
        }
        apply(p, full, out, again);
    }

    // =====================================================================================
    //                         KILLS NEEDED PER ABILITY (powers.<id>.unlock-kills)
    // =====================================================================================

    private void openUnlock(Player p, String full, String back, int backPage) {
        Power power = powerOf(full);
        if (power == null) {
            open(p, back, backPage);
            return;
        }
        Holder h = new Holder(Screen.UNLOCK, full, 0, back, backPage);
        Inventory inv = menu(p, h, label(full), backName(back));
        inv.setItem(SLOT_HEADER, infoItem(full, List.of(
                Component.text(cfg().isList(full) ? "Uses its own numbers" : "Uses the Unlock section's numbers", VALUE),
                Component.text("Left click +1 · Right click -1", NamedTextColor.YELLOW),
                Component.text("Shift+click: +5 / -5", NamedTextColor.YELLOW))));
        int[] where = {20, 22, 24};
        for (int slot = 1; slot <= power.abilityCount() && slot <= where.length; slot++) {
            Component name = Component.text(PowerManager.slotLabel(slot) + ": " + plugin.powers().spec(power, slot).name(), power.theme().text()).decoration(TextDecoration.BOLD, true);
            if (slot == 1) {
                inv.setItem(where[0], Items.item(Heads.of(power, slot), name,
                        List.of(Component.text("Always unlocked", NamedTextColor.GREEN)), false));
                continue;
            }
            int need = plugin.powers().requiredKills(power, slot);
            setButton(inv, h, where[slot - 1], "kill:" + slot, Items.item(Heads.of(power, slot), name,
                    List.of(Component.text("Kills needed: ", NamedTextColor.GRAY).append(Component.text(need, VALUE).decoration(TextDecoration.BOLD, true)),
                            Component.empty(),
                            Component.text("Left click: +1 · Right click: -1", NamedTextColor.YELLOW),
                            Component.text("Shift+click: +5 / -5", NamedTextColor.YELLOW)), false));
        }
        addResetButton(inv, h, full);
        setButton(inv, h, SLOT_EXTRA, "default", Items.item(Material.BOOK,
                Component.text("Use the Unlock section", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Ability 2 and the ultimate then use", NamedTextColor.GRAY),
                        Component.text("Unlock › Ability 2 Kills / Ultimate Kills.", NamedTextColor.GRAY)), false));
        p.openInventory(inv);
    }

    private void unlockClick(Player p, Holder h, String action, ClickType click) {
        String full = h.path;
        Runnable again = () -> openUnlock(p, full, h.back, h.backPage);
        Power power = powerOf(full);
        if (power == null) return;
        if (action.equals("reset")) {
            resetTo(p, full, again);
            return;
        }
        if (action.equals("default")) {
            apply(p, full, "default", again);
            return;
        }
        if (!action.startsWith("kill:")) return;
        int slot = Integer.parseInt(action.substring(5));
        // start from what is in use right now (its own list or the Unlock section), one number per ability
        List<Integer> kills = new ArrayList<>();
        for (int s = 1; s <= power.abilityCount(); s++) kills.add(s == 1 ? 0 : plugin.powers().requiredKills(power, s));
        int delta = (click.isShiftClick() ? 5 : 1) * (click.isRightClick() ? -1 : 1);
        kills.set(slot - 1, Math.max(0, kills.get(slot - 1) + delta));
        apply(p, full, kills, again);
    }

    /** powers.void.unlock-kills -> Void. */
    private static Power powerOf(String full) {
        String[] parts = full.split("\\.");
        return parts.length >= 2 && parts[0].equals("powers") ? Power.fromId(parts[1]) : null;
    }

    // =====================================================================================
    //                                  TYPING IN CHAT
    // =====================================================================================

    /**
     * Asks the player to type something in chat (only for what clicks can't do: names, exact numbers, world names).
     * The handler gets the text on the main thread; back reopens the menu after "cancel".
     */
    public void prompt(Player p, List<Component> lines, Consumer<String> handler, Runnable back) {
        typing.put(p.getUniqueId(), new Pending(handler, back));
        later(p::closeInventory);
        Sounds.playTo(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        for (Component line : lines) p.sendMessage(line);
        p.sendMessage(Component.text("  Type ", NamedTextColor.GRAY).append(Component.text("cancel", NamedTextColor.RED))
                .append(Component.text(" to go back without changing anything.", NamedTextColor.GRAY)));
    }

    /** Opening one of the menus instead of typing: nothing is waited for anymore, so their next chat line is just chat. */
    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        InventoryHolder holder = e.getInventory().getHolder(false);
        if (holder instanceof Holder || holder instanceof AdminGui.Holder || holder instanceof PowersGui.Holder) {
            typing.remove(e.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Pending pd = typing.remove(e.getPlayer().getUniqueId());
        if (pd == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            if (text.isEmpty() || text.equalsIgnoreCase("cancel")) {
                p.sendMessage(Text.msg("Nothing was changed.", NamedTextColor.GRAY));
                pd.back().run();
                return;
            }
            pd.handler().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        typing.remove(e.getPlayer().getUniqueId());
        history.remove(e.getPlayer().getUniqueId());
    }

    /** Type a new value for one setting. */
    private void askSetting(Player p, String full, Runnable back) {
        Object v = cfg().get(full);
        List<Component> lines = new ArrayList<>();
        lines.add(Text.msg(Component.text("Type the new value for ", NamedTextColor.GRAY)
                .append(Component.text(label(full), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" in chat.", NamedTextColor.GRAY))));
        lines.add(Component.text("  Now: ", NamedTextColor.GRAY).append(Component.text(shortValue(full, v), VALUE)));
        List<String> choices = choices(full);
        if (choices != null) {
            lines.add(Component.text("  Options: ", NamedTextColor.GRAY).append(Component.text(String.join(", ", choices), NamedTextColor.YELLOW)));
        } else if (v instanceof Number) {
            lines.add(Component.text("  A number, like 2.5", NamedTextColor.GRAY));
        } else if (v instanceof List<?>) {
            lines.add(Component.text("  Separate items with commas, e.g. ", NamedTextColor.GRAY)
                    .append(Component.text("world_nether, lobby", NamedTextColor.YELLOW)));
        } else if (full.equals("reroll-card.material")) {
            lines.add(Component.text("  An item name, like ", NamedTextColor.GRAY).append(Component.text("PAPER", NamedTextColor.YELLOW))
                    .append(Component.text(" or ", NamedTextColor.GRAY)).append(Component.text("NAME_TAG", NamedTextColor.YELLOW)));
        }
        prompt(p, lines, text -> typedSetting(p, full, text, back), back);
    }

    private void typedSetting(Player p, String full, String text, Runnable back) {
        Object old = cfg().get(full);
        Object value;
        try {
            List<String> choices = choices(full);
            if (choices != null) {
                int i = indexOf(choices, text.trim());
                if (i < 0) throw new IllegalArgumentException("Use one of: " + String.join(", ", choices));
                value = choices.get(i);
            } else if (old instanceof Number) {
                double d = Double.parseDouble(text.replace(",", "."));
                double[] r = ConfigCheck.range(full);
                if (Double.isNaN(d) || Double.isInfinite(d) || d < r[0] || d > r[1]) throw new NumberFormatException();
                value = isWhole(old) && !text.contains(".") && !text.contains(",") ? (Object) (int) Math.round(d) : (Object) d;
            } else if (old instanceof List<?>) {
                value = parseList(text);
            } else if (full.equals("reroll-card.material")) {
                Material m = Material.matchMaterial(text);
                if (m == null || !m.isItem() || m.isAir()) throw new IllegalArgumentException("Unknown item: " + text);
                value = m.name();
            } else {
                value = text;
            }
        } catch (NumberFormatException ex) {
            p.sendMessage(Text.msg("That's not a valid number (use " + allowed(full) + ").", NamedTextColor.RED));
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
            back.run();
            return;
        } catch (IllegalArgumentException ex) {
            p.sendMessage(Text.msg(String.valueOf(ex.getMessage()), NamedTextColor.RED));
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
            back.run();
            return;
        }
        apply(p, full, value, back);
    }

    /** "a, b, c" -> a list. All whole numbers -> a number list. */
    private static List<Object> parseList(String text) {
        List<String> parts = new ArrayList<>();
        boolean allNumbers = true;
        for (String part : text.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            parts.add(t);
            try {
                Integer.parseInt(t);
            } catch (NumberFormatException ex) {
                allNumbers = false;
            }
        }
        List<Object> out = new ArrayList<>();
        for (String t : parts) out.add(allNumbers ? (Object) Integer.parseInt(t) : t);
        return out;
    }

    // =====================================================================================
    //                                       SAVING
    // =====================================================================================

    /** Saves one setting (null = delete it), applies it (like /power reload) and reopens the menu. Undo can take it back. */
    private void apply(Player p, String full, Object value, Runnable reopen) {
        Map<String, Object> one = new LinkedHashMap<>();
        one.put(full, value);
        String what = (full.contains(".") ? crumb(parent(full)) + " › " : "") + label(full)
                + (value == null ? " deleted" : " → " + shortValue(full, value));
        applyAll(p, what, one, reopen);
    }

    /** Saves several settings at once as one change (one Undo brings them all back). */
    private void applyAll(Player p, String what, Map<String, Object> values, Runnable reopen) {
        FileConfiguration cfg = cfg();
        List<Change> changes = new ArrayList<>();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String path = e.getKey();
            changes.add(new Change(path, cfg.contains(path, true) ? snapshot(cfg.get(path)) : null));
            cfg.set(path, e.getValue());
        }
        plugin.saveConfig();
        plugin.reloadAll();
        Deque<Undo> undo = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        undo.push(new Undo(what, changes));
        while (undo.size() > MAX_UNDO) undo.removeLast();
        p.sendMessage(Text.msg(Component.text(what, NamedTextColor.WHITE)));
        plugin.warnIfUnsaved(p);
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
        plugin.getLogger().info(p.getName() + " changed config.yml: " + what + " " + values.keySet());
        later(reopen);
    }

    /** Puts back what this admin's last change replaced. */
    private void undo(Player p, Runnable reopen) {
        Deque<Undo> undo = history.get(p.getUniqueId());
        if (undo == null || undo.isEmpty()) {
            p.sendMessage(Text.msg("There is nothing to undo.", NamedTextColor.GRAY));
            return;
        }
        Undo last = undo.pop();
        FileConfiguration cfg = cfg();
        for (Change c : last.changes()) cfg.set(c.path(), c.old());
        plugin.saveConfig();
        plugin.reloadAll();
        p.sendMessage(Text.msg(Component.text("↶ Undone: ", NamedTextColor.GRAY).append(Component.text(last.what(), NamedTextColor.WHITE))));
        plugin.warnIfUnsaved(p);
        Sounds.playTo(p, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.0f);
        plugin.getLogger().info(p.getName() + " undid a config.yml change: " + last.what());
        later(reopen);
    }

    /** Every changed setting in a folder back to its default, as one change (shift+click, so it can't happen by accident). */
    private void resetFolder(Player p, String folder, ClickType click, Runnable reopen) {
        List<String> paths = changedSettings(folder);
        if (paths.isEmpty()) return;
        if (!click.isShiftClick()) {
            p.sendMessage(Text.msg("Shift+click to put the " + paths.size() + " changed setting" + (paths.size() == 1 ? "" : "s")
                    + " in " + crumb(folder) + " back to their defaults (Undo can bring them back).", NamedTextColor.YELLOW));
            return;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        for (String path : paths) values.put(path, snapshot(defaultOf(path)));
        applyAll(p, crumb(folder) + ": " + paths.size() + " setting" + (paths.size() == 1 ? "" : "s") + " reset to default",
                values, reopen);
    }

    /** A copy of a value that later changes can't touch (a folder becomes a plain map, which config.yml saves the same way). */
    private static Object snapshot(Object v) {
        if (v instanceof ConfigurationSection s) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (String k : s.getKeys(false)) m.put(k, snapshot(s.get(k)));
            return m;
        }
        if (v instanceof List<?> l) return new ArrayList<>(l);
        return v;
    }

    private void resetTo(Player p, String full, Runnable reopen) {
        Object def = defaultOf(full);
        if (def == null) {
            if (!ConfigCheck.known(cfg(), full)) {
                apply(p, full, null, reopen);
                return;
            }
            p.sendMessage(Text.msg("This setting has no default value.", NamedTextColor.RED));
            return;
        }
        apply(p, full, snapshot(def), reopen);
    }

    // =====================================================================================
    //                                      HELPERS
    // =====================================================================================

    /** A fresh menu with the purple frame, Close, and (if backTo isn't null) a Back button. */
    private Inventory menu(Player p, Holder h, String title, String backTo) {
        if (title.length() > 30) title = "…" + title.substring(title.length() - 29);
        Inventory inv = Menus.create(plugin, p, h, Component.text("⚙ ", GOLD).append(Component.text(title, Text.BRAND).decoration(TextDecoration.BOLD, true)),
                Text.BRAND, Material.PURPLE_STAINED_GLASS_PANE);
        h.inventory = inv;
        if (backTo != null) {
            inv.setItem(SLOT_BACK, Items.item(Heads.head(Heads.BACK),
                    Component.text("← Back", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("to " + backTo, NamedTextColor.GRAY)), false));
        }
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        return inv;
    }

    private static void setButton(Inventory inv, Holder h, int slot, String action, ItemStack item) {
        inv.setItem(slot, item);
        h.slots.put(slot, action);
    }

    private void addResetButton(Inventory inv, Holder h, String full) {
        Object def = defaultOf(full);
        if (def == null) return;
        setButton(inv, h, SLOT_RESET, "reset", Items.item(Material.HONEY_BOTTLE,
                Component.text("↺ Reset to the default", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Default: " + shortValue(def), NamedTextColor.GRAY)), false));
    }

    /** The item at the top of an editor: the setting's name and what it does. */
    private ItemStack infoItem(String full, List<Component> extra) {
        List<Component> lore = new ArrayList<>();
        for (String c : comments(full)) lore.add(Component.text(c, NamedTextColor.GRAY));
        if (!extra.isEmpty()) {
            if (!lore.isEmpty()) lore.add(Component.empty());
            lore.addAll(extra);
        }
        return Items.item(Material.COMPARATOR, Component.text("⚙ " + label(full), GOLD).decoration(TextDecoration.BOLD, true), lore, true);
    }

    private Object defaultOf(String full) {
        Configuration defaults = cfg().getDefaults();
        if (defaults == null || defaults.isConfigurationSection(full)) return null;
        return defaults.get(full);
    }

    /**
     * What a setting does: its comment in the server's config.yml, else the comment in the plugin's own config.yml
     * (settings added by an update have no comment in an older file), else a built-in explanation.
     */
    private List<String> comments(String full) {
        List<String> raw = new ArrayList<>();
        String general = full.contains(".") ? null : GENERAL.get(full);
        if (general != null) {
            // the big sections: a short description instead of the banner config.yml has above them
            raw.add(general);
        } else if (full.startsWith("powers.")) {
            // config.yml's comments there are written by ConfigDocs from the same explanations as describe()
            raw.addAll(describe(full));
        } else {
            try {
                raw.addAll(cfg().getComments(full));
                raw.addAll(cfg().getInlineComments(full));
                Configuration defaults = cfg().getDefaults();
                if (blank(raw) && defaults != null) {
                    raw.addAll(defaults.getComments(full));
                    raw.addAll(defaults.getInlineComments(full));
                }
            } catch (RuntimeException ignored) {
                // comments are only a bonus
            }
            if (blank(raw)) raw.addAll(describe(full));
        }
        List<String> out = new ArrayList<>();
        for (String c : raw) {
            if (c == null || c.isBlank()) continue;
            String t = c.trim();
            // leave out the file's divider lines and its "Default: ..." lines (the menu shows the default itself)
            if (t.startsWith("Default:") || t.chars().allMatch(ch -> ch == '-' || ch == '=' || ch == ' ')) continue;
            out.addAll(Text.wrap(t, 40));
        }
        if (out.size() > 12) {
            out = new ArrayList<>(out.subList(0, 12));
            out.add("…");
        }
        return out;
    }

    private static boolean blank(List<String> lines) {
        for (String s : lines) {
            if (s != null && !s.isBlank()) return false;
        }
        return true;
    }

    /** Built-in explanations: general settings without a comment, every power, every ability and their settings. */
    private List<String> describe(String full) {
        String general = GENERAL.get(full);
        if (general != null) return List.of(general);
        String[] parts = full.split("\\.");
        String key = last(full);
        String parent = parent(full);

        Rarity rarity = rarity(key);
        if (rarity == Rarity.SECRET && parent.equals("rarity-weights")) {
            List<String> names = new ArrayList<>();
            for (Power pw : Power.values()) if (pw.rarity() == Rarity.SECRET) names.add(pw.displayName());
            return List.of("The chance in percent that a roll lands on " + Rarity.SECRET.label() + " ("
                    + String.join(" and ", names) + ", who share it): "
                    + "1 = 1 roll in 100, 0 = never, 100 = always. It is decided first, whatever the other weights are; "
                    + "they share the rest.");
        }
        if (rarity != null && parent.equals("rarity-weights")) {
            return List.of("How likely each " + rarity.label() + " power is when a power is rolled (higher = more common). "
                    + "A power's own roll weight overrides this.");
        }
        if (parent.equals("effects")) {
            // slow-seconds, slow-level, knockup-strength...: the effect is the part before the last dash
            int dash = key.lastIndexOf('-');
            Status status = dash > 0 ? PowerManager.status(key.substring(0, dash), null) : null;
            if (status != null) {
                String label = status.label();
                if (key.endsWith("-seconds")) return List.of("How long " + label + " lasts on whoever an ability hits, in seconds.");
                if (key.endsWith("-level")) return List.of("How strong " + label + " is: 1 = level I, 2 = level II.");
                if (key.endsWith("-strength")) return List.of("How hard " + label + " throws enemies. Higher = further.");
            }
        }
        if (parts.length < 2 || !parts[0].equals("powers")) return List.of();
        Power power = Power.fromId(parts[1]);
        if (power == null) return List.of();

        if (parts.length == 2) {
            return List.of(power.rarity().starString() + " " + power.rarity().label() + " · 2 abilities and an ultimate", passiveText(power));
        }
        if (parts.length == 3) {
            return switch (key) {
                case "enabled" -> List.of("Off = nobody can roll this power anymore.");
                case "roll-weight" -> power.rarity() == Rarity.SECRET
                        ? List.of("-1 = it gets the " + Rarity.SECRET.label() + " chance (Rarity Weights › "
                        + Rarity.SECRET.label() + "), 0 = never. With more than one " + Rarity.SECRET.label()
                        + " power, a higher number gets a bigger share of that chance.")
                        : List.of("How likely this power is to be rolled. -1 = use its rarity's weight "
                        + "(Rarity Weights), 0 = never, higher = more common.");
                case "vfx-intensity" -> List.of("How many visual effects this power makes. 1.0 = normal. "
                        + "It is multiplied by the global Vfx Intensity and capped at 10 ("
                        + Power.withPassive() + ": 20).");
                case "unlock-kills" -> List.of("Player kills needed for each of the 3 slots (ability 1, ability 2, the "
                        + "ultimate). \"default\" = use the Unlock section.");
                case "abilities" -> List.of("Its 2 abilities and its ultimate: on/off, name, damage, cooldown, how big it is and how far "
                        + "and how long it goes, and the effect it puts on enemies.");
                case "passive" -> List.of(passiveText(power), "Turn it on or off here, or change its potion effects.");
                default -> List.of();
            };
        }
        if (parts.length == 4 && parts[2].equals("passive")) {
            List<String> defaults = new ArrayList<>();
            for (Passive.Buff b : power.passive().buffs()) defaults.add(Passive.format(b));
            return switch (key) {
                case "enabled" -> power.passiveByDefault()
                        ? List.of("Off = this power has no passive at all.")
                        : List.of("Off (default) = this power has no passive: only " + Power.withPassive() + " have one.",
                                "On = it gets the one it had until 2.3.1 back: " + power.passive().name() + ". "
                                        + power.passive().description());
                case "effects" -> List.of("Permanent potion effects (2 = level II)"
                                + (!plugin.powers().passiveOn(power) ? ", only used while this passive is on (it is off)."
                                : plugin.powers().passiveEffectsOn() ? "."
                                : ", only used while Passives › Potion Effects is on (it is off)."),
                        "Default: " + (defaults.isEmpty() ? "none" : String.join(", ", defaults)) + ".");
                default -> List.of();
            };
        }
        AbilitySpec a = parts.length >= 4 && parts[2].equals("abilities") ? abilityAt(power, parts[3]) : null;
        if (a == null) return List.of();
        if (parts.length == 4) {
            return List.of(a.ultimate() ? "The ultimate" : "Ability " + parts[3], a.description());
        }
        String help = switch (key) {
            case "enabled" -> "Off = nobody can use it (casting it just says it's turned off).";
            case "effect" -> "What it does to whoever it hits (default: " + a.status().name() + "). "
                    + "How long and how strong each effect is, is set in the Effects section. SLOW, ROOT, BLIND, "
                    + "DARKNESS, WITHER, POISON, WEAKNESS, NAUSEA and GLOW are potion effects: they only happen while "
                    + "Effects › Potion Effects is on.";
            case "name" -> "The name shown in menus, on the HUD and in death messages.";
            case "damage" -> "Hearts of damage " + a.meaning().hit() + ". This is exactly what one hit does, "
                    + "to players and mobs: nothing is multiplied on top or capped."
                    + (a.hasFinale() ? " Its last blow has its own number: Finale Damage." : "");
            case "finale-damage" -> a.hasFinale()
                    ? "Hearts of damage " + a.meaning().finale() + ". This is exactly what that last blow does, "
                    + "to players and mobs."
                    : "Not used by this ability.";
            case "cooldown" -> "Seconds until it can be used again, counted from the moment it is cast. It is the same in every power "
                    + "(Settings › Abilities); a number set here is only for this ability. A change counts straight away, even for a "
                    + "cooldown that is already running"
                    + (plugin.powers().passiveOn(power) && power.passive().special() == Passive.Special.COOLDOWN_REDUCTION
                    ? " (this power's passive makes it shorter)." : ".");
            // the same explanations config.yml has at the end of these lines (ConfigDocs)
            case "radius" -> a.radiusHelp();
            case "range" -> a.rangeHelp();
            case "duration" -> a.durationHelp();
            default -> "";
        };
        return help == null ? List.of("Not used by this ability.") : help.isEmpty() ? List.of() : List.of(help);
    }

    /** A power's passive in one line, or that it has none (2.4.0: only the VoidBorn powers have one). */
    private String passiveText(Power power) {
        PowerManager pm = plugin.powers();
        if (pm.hasPassive(power)) return "Passive: " + power.passive().name() + ". " + pm.passiveDescription(power);
        return power.passiveByDefault() ? "Passive: " + power.passive().name() + " (turned off)."
                : "No passive: only " + Power.withPassive() + " have one.";
    }

    /** The ability (as written in the code) a path like powers.void.abilities.2(.damage) belongs to, or null. */
    private static AbilitySpec abilityAt(String full) {
        String[] parts = full.split("\\.");
        if (parts.length < 4 || !parts[0].equals("powers") || !parts[2].equals("abilities")) return null;
        Power power = Power.fromId(parts[1]);
        return power == null ? null : abilityAt(power, parts[3]);
    }

    private static AbilitySpec abilityAt(Power power, String slotText) {
        try {
            int slot = Integer.parseInt(slotText);
            return slot >= 1 && slot <= power.abilityCount() ? power.ability(slot) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Rarity rarity(String name) {
        for (Rarity r : Rarity.values()) {
            if (r.name().equalsIgnoreCase(name)) return r;
        }
        return null;
    }

    /** A readable name: power names for powers, "2. Ability: Halo" for abilities, else Title Case. */
    private String label(String full) {
        String key = last(full);
        String parent = parent(full);
        if (parent.equals("rarity-weights") && rarity(key) == Rarity.SECRET) return Rarity.SECRET.label() + " (Secret)";
        if (parent.equals("powers")) {
            Power p = Power.fromId(key);
            if (p != null) return p.glyph() + " " + p.displayName();
        }
        if (parent.endsWith(".abilities")) {
            Power p = Power.fromId(last(parent(parent)));
            try {
                int slot = Integer.parseInt(key);
                if (p != null && slot >= 1 && slot <= p.abilityCount()) {
                    AbilitySpec a = plugin.powers().spec(p, slot);
                    return slot + ". " + (a.ultimate() ? "Ultimate" : "Ability") + ": " + a.name();
                }
            } catch (NumberFormatException ignored) {
                // not a slot number
            }
        }
        return titleCase(key);
    }

    /** slow-seconds / NIGHT_VISION -> Slow Seconds / Night Vision. */
    private static String titleCase(String key) {
        StringBuilder b = new StringBuilder();
        for (String w : key.toLowerCase(Locale.ROOT).split("[-_]")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(switch (w) {
                case "hud", "vfx", "url" -> w.toUpperCase(Locale.ROOT);
                case "pvp" -> "PvP";
                default -> Character.toUpperCase(w.charAt(0)) + w.substring(1);
            });
        }
        return b.length() == 0 ? key : b.toString();
    }

    private String crumb(String path) {
        StringBuilder b = new StringBuilder();
        String sofar = "";
        for (String part : path.split("\\.")) {
            sofar = sofar.isEmpty() ? part : sofar + "." + part;
            if (b.length() > 0) b.append(" › ");
            b.append(label(sofar));
        }
        return b.toString();
    }

    private static String parent(String path) {
        int i = path.lastIndexOf('.');
        return i < 0 ? "" : path.substring(0, i);
    }

    private static String last(String path) {
        int i = path.lastIndexOf('.');
        return i < 0 ? path : path.substring(i + 1);
    }

    private static String fmt(Number n) {
        if (isWhole(n)) return String.valueOf(n.longValue());
        double d = n.doubleValue();
        if (d == Math.rint(d)) return String.format(Locale.US, "%.1f", d);
        return String.format(Locale.US, "%.2f", d).replaceAll("0+$", "");
    }

    /** The same for one setting: "like every power" for an ability without a cooldown of its own. */
    private static String shortValue(String full, Object v) {
        return likeEveryPower(full, v) ? "like every power" : shortValue(v);
    }

    private static String shortValue(Object v) {
        if (v instanceof Number n) return fmt(n);
        if (v instanceof List<?> l) {
            String s = l.toString();
            return s.length() > 60 ? s.substring(0, 57) + "...]" : s;
        }
        String s = String.valueOf(v);
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    private static void click(Player p) {
        Sounds.playTo(p, Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
    }
}
