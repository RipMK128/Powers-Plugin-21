package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The admin pages of the settings menu (opened from its main page, or the ⚙ button in /power):
 *  WORLDS     - turn powers on or off in each world (what /power settings does)
 *  PLAYERS    - every online player
 *  PLAYER     - give, reroll or remove one player's power, set their kills, reset cooldowns
 *               (1.29.0), give Reverse Cards
 *  PICK_POWER - choose the power to give, or the one a rigged spin lands on
 */
public final class AdminGui implements Listener {

    enum Screen { WORLDS, PLAYERS, PLAYER, PICK_POWER }

    public static final class Holder implements InventoryHolder {
        final Screen screen;
        final int page;
        /** PLAYER / PICK_POWER: the player being managed. */
        final UUID target;
        /** PICK_POWER: true = the wheel spins and lands on the pick, false = the power is given right away. */
        final boolean rigged;
        final Map<Integer, String> slots = new HashMap<>();
        Inventory inventory;

        Holder(Screen screen, int page, UUID target, boolean rigged) {
            this.screen = screen;
            this.page = page;
            this.target = target;
            this.rigged = rigged;
        }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    private static final String ADMIN = "mythicpowers.admin";
    private static final TextColor GOLD = TextColor.color(0xFFD23F);
    private static final TextColor VALUE = TextColor.color(0x7FDBFF);

    private static final int[] SLOTS = buildSlots();
    private static final int SLOT_HEADER = 4;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_EXTRA = 49;
    private static final int SLOT_NEXT = 50;
    private static final int SLOT_CLOSE = 53;

    private static int[] buildSlots() {
        int[] s = new int[28];
        int i = 0;
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) s[i++] = row * 9 + col;
        }
        return s;
    }

    private final MythicPowers plugin;

    public AdminGui(MythicPowers plugin) {
        this.plugin = plugin;
    }

    // =====================================================================================
    //                                        WORLDS
    // =====================================================================================

    /** Every world (vanilla and Multiverse, plus turned-off worlds that aren't loaded): click to switch powers. */
    public void openWorlds(Player p, int page) {
        Map<String, World> worlds = new LinkedHashMap<>();
        for (World w : Bukkit.getWorlds()) worlds.put(w.getName(), w);
        for (String name : plugin.powers().disabledWorlds()) {
            boolean known = false;
            for (String n : worlds.keySet()) {
                if (n.equalsIgnoreCase(name)) known = true;
            }
            if (!known) worlds.put(name, null);
        }
        List<String> names = new ArrayList<>(worlds.keySet());
        int pages = Math.max(1, (names.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(Screen.WORLDS, page, null, false);
        Inventory inv = menu(p, h, "Worlds", "Settings");
        List<Component> about = new ArrayList<>(List.of(Component.text("Click a world to turn powers on or off.", NamedTextColor.GRAY),
                Component.text("Off = no rolls, abilities, passives,", NamedTextColor.GRAY),
                Component.text("HUD or orbs there. Players keep their", NamedTextColor.GRAY),
                Component.text("power for the worlds where it's on.", NamedTextColor.GRAY)));
        if (!plugin.pluginOn()) {
            // the whole plugin is off (/power plugin off): no world has powers until it is back on
            about.add(Component.empty());
            about.add(Component.text("⚠ MythicPowers itself is OFF right now,", NamedTextColor.RED));
            about.add(Component.text("so powers work nowhere. Turn it on:", NamedTextColor.RED));
            about.add(Component.text("/power plugin on", NamedTextColor.YELLOW));
        }
        inv.setItem(SLOT_HEADER, Items.item(Material.GRASS_BLOCK,
                Component.text("🌍 Worlds", GOLD).decoration(TextDecoration.BOLD, true), about, true));
        String here = p.getWorld().getName();
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= names.size()) break;
            String name = names.get(index);
            setButton(inv, h, SLOTS[i], "world:" + name, worldItem(name, worlds.get(name), name.equals(here)));
        }
        setButton(inv, h, SLOT_EXTRA, "add", Items.item(Material.NAME_TAG,
                Component.text("＋ A world that isn't loaded", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Turn powers off in a world that isn't", NamedTextColor.GRAY),
                        Component.text("loaded yet (like a Multiverse world).", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click, then type its name in chat", NamedTextColor.YELLOW)), false));
        pageButtons(inv, page, pages);
        p.openInventory(inv);
    }

    private ItemStack worldItem(String name, World w, boolean here) {
        boolean on = plugin.powers().worldEnabled(name);
        Material icon = Material.GRAY_DYE;
        String kind = "not loaded";
        if (w != null) {
            switch (w.getEnvironment()) {
                case NETHER -> { icon = Material.NETHERRACK; kind = "Nether"; }
                case THE_END -> { icon = Material.END_STONE; kind = "End"; }
                case NORMAL -> { icon = Material.GRASS_BLOCK; kind = "Overworld"; }
                default -> { icon = Material.MAP; kind = "Custom"; }
            }
            kind += " · " + w.getPlayers().size() + " online";
        }
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Powers: ", NamedTextColor.GRAY)
                .append(on ? Component.text("ON", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                        : Component.text("OFF", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)));
        lore.add(Component.text(kind, NamedTextColor.DARK_GRAY));
        if (here) lore.add(Component.text("← you are here", NamedTextColor.GOLD));
        lore.add(Component.empty());
        lore.add(Component.text(on ? "Click to turn powers OFF here" : "Click to turn powers ON here", NamedTextColor.YELLOW));
        return Items.item(icon, Component.text(name, on ? NamedTextColor.GREEN : NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                lore, on);
    }

    private void worldClick(Player p, Holder h, String action) {
        if (action.equals("add")) {
            plugin.configGui().prompt(p, List.of(Text.msg("Type the name of the world where powers should be OFF.", NamedTextColor.GRAY),
                            Component.text("  Use the world's folder name, like ", NamedTextColor.GRAY)
                                    .append(Component.text("lobby", NamedTextColor.YELLOW))),
                    text -> {
                        String name = loadedName(text.trim());
                        switchWorld(p, name, false);
                        openWorlds(p, h.page);
                    },
                    () -> openWorlds(p, h.page));
            return;
        }
        if (!action.startsWith("world:")) return;
        String name = action.substring(6);
        switchWorld(p, name, !plugin.powers().worldEnabled(name));
        later(() -> openWorlds(p, h.page));
    }

    private void switchWorld(Player p, String name, boolean on) {
        plugin.powers().changeWorld(name, on);
        p.sendMessage(Text.msg(Component.text("Powers are now ", NamedTextColor.GRAY)
                .append(on ? Component.text("ENABLED", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                        : Component.text("DISABLED", NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" in ", NamedTextColor.GRAY))
                .append(Component.text(name, NamedTextColor.WHITE))
                .append(Component.text(".", NamedTextColor.GRAY))));
        plugin.warnIfUnsaved(p);
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, on ? 1.6f : 0.9f);
    }

    /** The real name of a loaded world, whatever capital letters were typed (else the text as typed). */
    private static String loadedName(String typed) {
        for (World w : Bukkit.getWorlds()) {
            if (w.getName().equalsIgnoreCase(typed)) return w.getName();
        }
        return typed;
    }

    // =====================================================================================
    //                                        PLAYERS
    // =====================================================================================

    /** Every online player: click one to manage their power. */
    public void openPlayers(Player p, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(Comparator.comparing(x -> x.getName().toLowerCase()));
        int pages = Math.max(1, (online.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(Screen.PLAYERS, page, null, false);
        Inventory inv = menu(p, h, "Players", "Settings");
        inv.setItem(SLOT_HEADER, Items.item(Material.PLAYER_HEAD,
                Component.text("👥 Players", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Click a player to give, reroll or", NamedTextColor.GRAY),
                        Component.text("remove their power, set their kills,", NamedTextColor.GRAY),
                        Component.text("reset cooldowns,", NamedTextColor.GRAY),
                        Component.text("or give Reverse Cards.", NamedTextColor.GRAY)), true));
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= online.size()) break;
            Player t = online.get(index);
            List<Component> lore = playerLore(t);
            lore.add(Component.empty());
            lore.add(Component.text("Click to manage", NamedTextColor.YELLOW));
            setButton(inv, h, SLOTS[i], "player:" + t.getUniqueId(),
                    Items.item(headOf(t), Component.text(t.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), lore, false));
        }
        pageButtons(inv, page, pages);
        p.openInventory(inv);
    }

    private List<Component> playerLore(Player t) {
        List<Component> lore = new ArrayList<>();
        Power power = plugin.powers().get(t);
        if (power == null) {
            lore.add(Component.text("Power: none yet", NamedTextColor.GRAY));
        } else {
            lore.add(Component.text("Power: ", NamedTextColor.GRAY).append(power.title()));
            lore.add(power.rarity().display());
            for (int slot = 1; slot <= Power.SLOTS; slot++) {
                com.mythicpowers.power.AbilitySpec a = plugin.powers().slotSpec(t, slot);
                lore.add(Component.text((Power.isUltimateSlot(slot) ? " ✦ " : " • "), NamedTextColor.DARK_GRAY)
                        .append(Component.text(a.name(), power.theme().text())));
            }
        }
        lore.add(Component.text("Player kills: ", NamedTextColor.GRAY).append(Component.text(plugin.powers().kills(t), VALUE)));
        boolean on = plugin.powers().worldEnabled(t.getWorld());
        lore.add(Component.text("In " + t.getWorld().getName() + (on ? "" : " (powers off)"), NamedTextColor.DARK_GRAY));
        if (plugin.rolls().isRolling(t)) lore.add(Component.text("⟳ Rolling a power right now", NamedTextColor.GOLD));
        return lore;
    }

    private static ItemStack headOf(Player t) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        if (it.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(t);
            it.setItemMeta(meta);
        }
        return it;
    }

    private void playersClick(Player p, String action) {
        if (!action.startsWith("player:")) return;
        UUID id = UUID.fromString(action.substring(7));
        click(p);
        later(() -> openPlayer(p, id));
    }

    // =====================================================================================
    //                                      ONE PLAYER
    // =====================================================================================

    public void openPlayer(Player p, UUID id) {
        Player t = Bukkit.getPlayer(id);
        if (t == null) {
            p.sendMessage(Text.msg("That player is not online anymore.", NamedTextColor.RED));
            openPlayers(p, 0);
            return;
        }
        Holder h = new Holder(Screen.PLAYER, 0, id, false);
        Inventory inv = menu(p, h, t.getName(), "Players");
        inv.setItem(SLOT_HEADER, Items.item(headOf(t), Component.text(t.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                playerLore(t), false));
        boolean hasPower = plugin.powers().has(t);

        setButton(inv, h, 19, "give", Items.item(Material.NETHER_STAR,
                Component.text("✦ Give a power", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Pick the power " + t.getName() + " gets.", NamedTextColor.GRAY),
                        Component.text("They get it right away.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to pick", NamedTextColor.YELLOW)), false));
        setButton(inv, h, 20, "reroll", Items.item(Material.ENDER_EYE,
                Component.text("⟳ Reroll", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Roll a new random power for them", NamedTextColor.GRAY),
                        Component.text("(never the one they have now).", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to roll", NamedTextColor.YELLOW)), false));
        setButton(inv, h, 21, "rigged", Items.item(Material.TARGET,
                Component.text("🎯 Rigged reroll", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("The roll plays as usual, but always", NamedTextColor.GRAY),
                        Component.text("ends on the power you pick.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to pick", NamedTextColor.YELLOW)), false));
        if (hasPower) {
            setButton(inv, h, 22, "remove", Items.item(Material.BARRIER,
                    Component.text("✖ Remove power", NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                    List.of(Component.text("They can roll again with /power.", NamedTextColor.GRAY),
                            Component.empty(),
                            Component.text("Shift+click to remove", NamedTextColor.YELLOW)), false));
        }
        setButton(inv, h, 23, "cooldowns", Items.item(Material.CLOCK,
                Component.text("⌛ Reset cooldowns", GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Every ability is ready again.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Click to reset", NamedTextColor.YELLOW)), false));
        int kills = plugin.powers().kills(t);
        setButton(inv, h, 24, "kills", Items.item(Material.IRON_SWORD,
                Component.text("⚔ Player kills: " + kills, GOLD).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Kills unlock the stronger abilities.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Left click: +1 · Right click: -1", NamedTextColor.YELLOW),
                        Component.text("Shift+click: +10 / -10", NamedTextColor.YELLOW)), false));
        setButton(inv, h, 25, "card", Items.item(Material.PAPER,
                Component.text("⟲ Give a Reverse Card", NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("The card rerolls their power when", NamedTextColor.GRAY),
                        Component.text("they right-click it.", NamedTextColor.GRAY),
                        Component.empty(),
                        Component.text("Left click: 1 card", NamedTextColor.YELLOW),
                        Component.text("Shift+click: 16 cards", NamedTextColor.YELLOW)), true));
        p.openInventory(inv);
    }

    private void playerClick(Player p, Holder h, String action, ClickType click) {
        Player t = Bukkit.getPlayer(h.target);
        if (t == null) {
            p.sendMessage(Text.msg("That player is not online anymore.", NamedTextColor.RED));
            later(() -> openPlayers(p, 0));
            return;
        }
        Runnable again = () -> openPlayer(p, h.target);
        switch (action) {
            case "give" -> {
                click(p);
                later(() -> openPicker(p, h.target, false));
            }
            case "rigged" -> {
                click(p);
                later(() -> openPicker(p, h.target, true));
            }
            case "reroll" -> spin(p, t, null);
            case "remove" -> {
                if (!click.isShiftClick()) {
                    p.sendMessage(Text.msg("Shift+click to remove " + t.getName() + "'s power.", NamedTextColor.YELLOW));
                    return;
                }
                if (plugin.rolls().isRolling(t)) {
                    p.sendMessage(Text.msg(t.getName() + " is rolling right now, try again in a moment.", NamedTextColor.RED));
                    return;
                }
                plugin.powers().set(t, null);
                p.sendMessage(Text.msg("Removed " + t.getName() + "'s power. They can roll again with /power.", NamedTextColor.GREEN));
                if (!t.equals(p)) t.sendMessage(Text.msg("Your power was removed. Type /power roll to spin again!", NamedTextColor.YELLOW));
                done(p);
                later(again);
            }
            case "cooldowns" -> {
                plugin.powers().resetCooldowns(t);
                p.sendMessage(Text.msg("Reset cooldowns for " + t.getName() + ".", NamedTextColor.GREEN));
                done(p);
                later(again);
            }
            case "kills" -> {
                int delta = (click.isShiftClick() ? 10 : 1) * (click.isRightClick() ? -1 : 1);
                plugin.powers().setKills(t, plugin.powers().kills(t) + delta);
                click(p);
                later(again);
            }
            case "card" -> {
                int amount = click.isShiftClick() ? 16 : 1;
                t.getInventory().addItem(plugin.rerollCard().create(amount))
                        .values().forEach(left -> t.getWorld().dropItemNaturally(t.getLocation(), left));
                p.sendMessage(Text.msg("Gave " + t.getName() + " " + amount + " Reverse Card" + (amount == 1 ? "" : "s") + ".", NamedTextColor.GREEN));
                done(p);
                later(again);
            }
            default -> { }
        }
    }

    /** Spins the wheel for a player (forced = the power it lands on, null = random). */
    private void spin(Player p, Player t, Power forced) {
        if (plugin.rolls().isRolling(t)) {
            p.sendMessage(Text.msg(t.getName() + " is already rolling.", NamedTextColor.RED));
            return;
        }
        if (!plugin.powers().worldEnabled(t.getWorld())) {
            p.sendMessage(Text.msg(plugin.pluginOn() ? t.getName() + " is in " + t.getWorld().getName()
                    + ", where powers are disabled. They can't roll there."
                    : "MythicPowers is turned off, so nobody can roll. Turn it on with /power plugin on.", NamedTextColor.RED));
            return;
        }
        UUID id = t.getUniqueId();
        boolean self = t.equals(p);
        later(() -> {
            // your own spin happens in front of you, so the menu closes first
            if (self) p.closeInventory();
            if (!t.isOnline() || !plugin.rolls().start(t, forced)) return;
            if (forced == null) {
                p.sendMessage(Text.msg("Rerolling " + t.getName() + "'s power...", NamedTextColor.GREEN));
            } else {
                p.sendMessage(Text.msg(Component.text("Rerolling " + t.getName() + "'s power. The roll will end on ", NamedTextColor.GREEN)
                        .append(forced.title())));
            }
            if (!self) openPlayer(p, id);
        });
    }

    // =====================================================================================
    //                                    PICK A POWER
    // =====================================================================================

    public void openPicker(Player p, UUID id, boolean rigged) {
        openPicker(p, id, rigged, 0);
    }

    public void openPicker(Player p, UUID id, boolean rigged, int page) {
        Player t = Bukkit.getPlayer(id);
        if (t == null) {
            p.sendMessage(Text.msg("That player is not online anymore.", NamedTextColor.RED));
            openPlayers(p, 0);
            return;
        }
        Power own = plugin.powers().get(t);
        List<Power> sorted = new ArrayList<>(List.of(Power.values()));
        sorted.sort(Comparator.comparingInt((Power x) -> -x.rarity().ordinal()).thenComparing(Power::displayName));

        // the VoidBorn powers in the top row of every page, every other power in the grid below, 28 to a page (like the Codex)
        List<Power> crown = PowersGui.crown(sorted);
        List<Power> grid = new ArrayList<>(sorted.subList(crown.size(), sorted.size()));
        int[] crownSlots = PowersGui.crownSlots(crown.size());
        int pages = Math.max(1, (grid.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(pages - 1, page));

        Holder h = new Holder(Screen.PICK_POWER, page, id, rigged);
        Inventory inv = menu(p, h, (rigged ? "Rig: " : "Give: ") + t.getName(), t.getName());
        for (int i = 0; i < crown.size(); i++) pickButton(inv, h, crownSlots[i], crown.get(i), own, rigged);
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= grid.size()) break;
            pickButton(inv, h, SLOTS[i], grid.get(index), own, rigged);
        }
        pageButtons(inv, page, pages);
        p.openInventory(inv);
    }

    private static void pickButton(Inventory inv, Holder h, int slot, Power pw, Power own, boolean rigged) {
        List<Component> lore = new ArrayList<>();
        lore.add(pw.rarity().display());
        if (pw == own) lore.add(Component.text("★ They have this one now", NamedTextColor.GOLD));
        lore.add(Component.empty());
        lore.add(Component.text(rigged ? "Click: the roll ends on this" : "Click to give this power", NamedTextColor.YELLOW));
        setButton(inv, h, slot, "power:" + pw.name(), Items.item(Heads.of(pw), pw.title(), lore, pw == own));
    }

    private void pickerClick(Player p, Holder h, String action) {
        if (!action.startsWith("power:")) return;
        Power pw = Power.fromId(action.substring(6));
        Player t = Bukkit.getPlayer(h.target);
        if (pw == null) return;
        if (t == null) {
            p.sendMessage(Text.msg("That player is not online anymore.", NamedTextColor.RED));
            later(() -> openPlayers(p, 0));
            return;
        }
        if (h.rigged) {
            spin(p, t, pw);
            return;
        }
        if (plugin.rolls().isRolling(t)) {
            p.sendMessage(Text.msg(t.getName() + " is rolling right now, try again in a moment.", NamedTextColor.RED));
            return;
        }
        plugin.powers().set(t, pw);
        if (plugin.powers().worldEnabled(t.getWorld())) {
            Reveal.play(plugin, t, pw, false);
        } else {
            t.sendMessage(Text.msg(Component.text("Your power is now ", NamedTextColor.GRAY).append(pw.title())
                    .append(Component.text(plugin.pluginOn() ? ". It works in worlds where powers are enabled."
                            : ". It works once MythicPowers is turned back on.", NamedTextColor.GRAY))));
        }
        p.sendMessage(Text.msg(Component.text("Set " + t.getName() + "'s power to ", NamedTextColor.GREEN).append(pw.title())));
        done(p);
        UUID id = h.target;
        later(() -> openPlayer(p, id));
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
        if (slot == SLOT_CLOSE) {
            later(p::closeInventory);
            return;
        }
        if (slot == SLOT_BACK) {
            click(p);
            switch (h.screen) {
                case WORLDS, PLAYERS -> later(() -> plugin.configGui().open(p, "", 0));
                case PLAYER -> later(() -> openPlayers(p, 0));
                case PICK_POWER -> later(() -> openPlayer(p, h.target));
            }
            return;
        }
        boolean paged = h.screen == Screen.WORLDS || h.screen == Screen.PLAYERS || h.screen == Screen.PICK_POWER;
        if (paged && (slot == SLOT_PREV || slot == SLOT_NEXT)) {
            int to = h.page + (slot == SLOT_PREV ? -1 : 1);
            if (h.screen == Screen.WORLDS) later(() -> openWorlds(p, to));
            else if (h.screen == Screen.PLAYERS) later(() -> openPlayers(p, to));
            else later(() -> openPicker(p, h.target, h.rigged, to));
            return;
        }
        String action = h.slots.get(slot);
        if (action == null) return;
        switch (h.screen) {
            case WORLDS -> worldClick(p, h, action);
            case PLAYERS -> playersClick(p, action);
            case PLAYER -> playerClick(p, h, action, e.getClick());
            case PICK_POWER -> pickerClick(p, h, action);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }

    // =====================================================================================
    //                                      HELPERS
    // =====================================================================================

    /** A fresh menu with the purple frame, Back and Close. */
    private Inventory menu(Player p, Holder h, String title, String backTo) {
        if (title.length() > 30) title = title.substring(0, 29) + "…";
        Inventory inv = Menus.create(plugin, p, h, Component.text("⚙ ", GOLD).append(Component.text(title, Text.BRAND).decoration(TextDecoration.BOLD, true)),
                Text.BRAND, Material.PURPLE_STAINED_GLASS_PANE);
        h.inventory = inv;
        inv.setItem(SLOT_BACK, Items.item(Heads.head(Heads.BACK),
                Component.text("← Back", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("to " + backTo, NamedTextColor.GRAY)), false));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE),
                Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));
        return inv;
    }

    private static void pageButtons(Inventory inv, int page, int pages) {
        if (page > 0) {
            inv.setItem(SLOT_PREV, Items.item(Material.ARROW, Component.text("← Previous page", NamedTextColor.YELLOW), List.of(), false));
        }
        if (page < pages - 1) {
            inv.setItem(SLOT_NEXT, Items.item(Material.ARROW, Component.text("Next page →", NamedTextColor.YELLOW), List.of(), false));
        }
    }

    private static void setButton(Inventory inv, Holder h, int slot, String action, ItemStack item) {
        inv.setItem(slot, item);
        h.slots.put(slot, action);
    }

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    private static void click(Player p) {
        Sounds.playTo(p, Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
    }

    private static void done(Player p) {
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
    }
}
