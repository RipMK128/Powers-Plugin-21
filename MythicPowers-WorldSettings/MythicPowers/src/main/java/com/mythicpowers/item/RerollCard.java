package com.mythicpowers.item;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.gui.Items;
import com.mythicpowers.gui.Menus;
import com.mythicpowers.power.Heads;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Reverse Card: a craftable item that rerolls your power.
 * Recipe: 8 netherite ingots around 1 nether star (the star the Wither drops).
 * Right-click it to spin the power wheel again (you never get the same power back).
 * It only works in worlds where powers are enabled (/power settings).
 */
public final class RerollCard implements Listener {

    private static final TextColor RED = TextColor.color(0xE8202A);
    private static final TextColor GOLD = TextColor.color(0xFFD23F);
    /**
     * 1.45.2: the custom model data that shows the red reverse card picture from the MythicPowers Resource Pack (on
     * paper; sounds/generate-sounds.js CARD_MODEL). The default of reroll-card.custom-model-data.
     */
    public static final int PACK_MODEL = 7140;

    private final MythicPowers plugin;
    private final NamespacedKey itemKey;
    private final NamespacedKey recipeKey;
    private final Map<UUID, Long> lastUse = new HashMap<>();
    /** Players whose card is used up and whose roll begins in a moment (2.7.0: they get it back if it can't). */
    private final Set<UUID> waiting = new HashSet<>();

    public RerollCard(MythicPowers plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "reroll_card");
        this.recipeKey = new NamespacedKey(plugin, "reroll_card");
    }

    // ------------------------------------------------------------------ the item

    /** A new Reverse Card. */
    public ItemStack create(int amount) {
        Material mat = Material.matchMaterial(plugin.getConfig().getString("reroll-card.material", "PAPER"));
        if (mat == null || !mat.isItem() || mat.isAir()) mat = Material.PAPER;
        ItemStack it = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.plain(Component.text("⟲ ", GOLD)
                .append(Component.text("REVERSE CARD", RED).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" ⟳", GOLD))));
        meta.lore(List.of(
                Text.plain(Component.text("A red card that flips your fate.", NamedTextColor.GRAY)),
                Component.empty(),
                Text.plain(Component.text("Right-click", NamedTextColor.YELLOW)
                        .append(Component.text(" to reroll your power.", NamedTextColor.GRAY))),
                Text.plain(Component.text("You get a new random power,", NamedTextColor.GRAY)),
                Text.plain(Component.text("never the one you have now.", NamedTextColor.GRAY)),
                Text.plain(Component.text("Your player kills are kept.", NamedTextColor.DARK_GRAY)),
                Component.empty(),
                Text.plain(Component.text("⚠ The card is used up.", RED))));
        meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        Integer model = model();
        if (model != null) meta.setCustomModelData(model);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    /** reroll-card.custom-model-data (the pack's picture by default), or null for none (0). */
    private Integer model() {
        int model = plugin.getConfig().getInt("reroll-card.custom-model-data", PACK_MODEL);
        return model > 0 ? model : null;
    }

    /**
     * 1.45.2: cards a player already has get the picture too: their custom model data follows
     * reroll-card.custom-model-data (cards made before 1.45.2 had none). Only changed cards are touched.
     */
    private void refresh(Player p) {
        Integer want = model();
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            ItemStack it = items[i];
            if (!isCard(it)) continue;
            ItemMeta meta = it.getItemMeta();
            Integer now = meta.hasCustomModelData() ? meta.getCustomModelData() : null;
            if (java.util.Objects.equals(now, want)) continue;
            meta.setCustomModelData(want);
            it.setItemMeta(meta);
            p.getInventory().setItem(i, it);
        }
    }

    public boolean isCard(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------------ recipe

    /** Adds the crafting recipe (if reroll-card.craftable is on). Safe to call again after /power reload. */
    public void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        if (!plugin.getConfig().getBoolean("reroll-card.enabled", true)) return;
        if (!plugin.getConfig().getBoolean("reroll-card.craftable", true)) return;
        ShapedRecipe r = new ShapedRecipe(recipeKey, create(1));
        r.shape("NNN", "NSN", "NNN");
        r.setIngredient('N', Material.NETHERITE_INGOT);
        r.setIngredient('S', Material.NETHER_STAR);
        Bukkit.addRecipe(r);
        for (Player p : Bukkit.getOnlinePlayers()) p.discoverRecipe(recipeKey);
    }

    public void unregisterRecipe() {
        Bukkit.removeRecipe(recipeKey);
    }

    /** Show the recipe in everyone's recipe book, and give the cards they carry the picture (refresh). */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (Bukkit.getRecipe(recipeKey) != null) e.getPlayer().discoverRecipe(recipeKey);
        refresh(e.getPlayer());
    }

    /** Don't let the card be used up as plain paper in other recipes (books, maps...). */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (recipe instanceof ShapedRecipe sr && sr.getKey().equals(recipeKey)) return;
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (isCard(it)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ using it

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        Player p = e.getPlayer();
        // (while they roll, a click picks one of the Cards of Fate: see PlayerListener.onRollingClick)
        if (plugin.powers().isRolling(p) || waiting.contains(p.getUniqueId())) return;
        ItemStack held = p.getInventory().getItem(hand);
        if (!isCard(held)) return;
        // 2.7.0: a chest, a door or a button is what they clicked. Until then opening a chest with the card in hand used it up
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && !p.isSneaking() && opens(e.getClickedBlock())) return;
        e.setCancelled(true);

        // one card per click, even if both hands hold one
        long now = System.currentTimeMillis();
        Long last = lastUse.get(p.getUniqueId());
        if (last != null && now - last < 1000) return;
        lastUse.put(p.getUniqueId(), now);

        if (!plugin.getConfig().getBoolean("reroll-card.enabled", true)) {
            p.sendMessage(Text.msg("Reverse Cards are turned off on this server.", NamedTextColor.RED));
            return;
        }
        if (!plugin.powers().canUse(p)) {
            p.sendMessage(Text.msg("You don't have permission to use powers.", NamedTextColor.RED));
            return;
        }
        if (plugin.rolls().isRolling(p)) {
            p.sendMessage(Text.msg("You're already rolling!", NamedTextColor.RED));
            return;
        }
        if (!plugin.powers().worldEnabled(p.getWorld())) {
            p.sendMessage(Text.msg(plugin.pluginOn() ? "Powers are disabled in this world, so the card won't work here."
                    : "MythicPowers is turned off on this server right now, so the card won't work.", NamedTextColor.RED));
            return;
        }

        // use up one card
        held.setAmount(held.getAmount() - 1);
        p.getInventory().setItem(hand, held.getAmount() <= 0 ? null : held);

        reverseFx(p);
        waiting.add(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // (they left in the meantime: they have their card again, see giveBack)
            if (!p.isOnline() || !waiting.remove(p.getUniqueId())) return;
            boolean started = !p.isDead() && !plugin.rolls().isRolling(p) && plugin.rolls().start(p);
            // e.g. they walked into a disabled world during the effect, or died: give the card back
            if (!started) giveCard(p);
        }, 25L);
    }

    /** True for a block that does something when it is clicked, like a chest or a door. */
    private static boolean opens(Block b) {
        if (b == null) return false;
        Material type = b.getType();
        // (stairs, fences and walls count as such blocks too, but do nothing)
        return type.isInteractable() && !Tag.STAIRS.isTagged(type) && !Tag.FENCES.isTagged(type) && !Tag.WALLS.isTagged(type);
    }

    /** One card into their inventory, or in front of their feet if it is full (or they are dead: it would be lost). */
    private void giveCard(Player p) {
        ItemStack card = create(1);
        if (p.isDead()) {
            p.getWorld().dropItemNaturally(p.getLocation(), card);
            return;
        }
        p.getInventory().addItem(card).values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
    }

    /**
     * 2.7.0: a player leaves (or the server stops) in the second between using a card and the roll: they get the card back.
     * Until then it was gone, and nothing had been rolled.
     */
    public void giveBack(Player p) {
        lastUse.remove(p.getUniqueId());
        if (waiting.remove(p.getUniqueId())) giveCard(p);
    }

    /** The "no u" moment: a spinning red flash, the reverse arrows and a title, then the wheel spins. */
    private void reverseFx(Player p) {
        Location loc = p.getLocation();
        p.showTitle(Title.title(
                Component.text("⟲ REVERSE! ⟳", RED).decoration(TextDecoration.BOLD, true),
                Component.text("Your fate is being rerolled...", NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1200), Duration.ofMillis(300))));
        Sounds.play(loc, Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 1.5f, 0.6f);
        Sounds.play(loc, Sound.ENTITY_EVOKER_CAST_SPELL, SoundCategory.PLAYERS, 1.2f, 1.3f);
        Sounds.play(loc, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1f, 0.7f);

        Color red = Color.fromRGB(0xE8202A);
        Color yellow = Color.fromRGB(0xFFD23F);
        Location mid = loc.clone().add(0, 1, 0);
        plugin.displays().flash(mid, red, 2.6f, 8);
        plugin.displays().pillar(loc, red, 170, 0.8f, 5f, 2, 16);
        plugin.displays().floor(loc.clone().add(0, 0.05, 0), red, 120, 3.2f, 20);
        com.mythicpowers.fx.Fx.expandingRing(plugin, loc.clone().add(0, 0.1, 0), 3.5, 10, red, yellow);
        // two arrows of light chasing each other around the player (the reverse symbol)
        for (int i = 0; i < 24; i++) {
            final int k = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                Location c = p.getLocation().add(0, 1, 0);
                double a = k * 0.45;
                for (int side = 0; side < 2; side++) {
                    double ang = a + side * Math.PI;
                    Location at = c.clone().add(Math.cos(ang) * 1.3, Math.sin(k * 0.3) * 0.3, Math.sin(ang) * 1.3);
                    plugin.displays().sprite(at, side == 0 ? red : yellow, 230, 0.28f, 8);
                }
            }, i);
        }
    }

    // ------------------------------------------------------------------ /power recipe (read-only GUI)

    /** Marks the recipe menu so clicks in it can be blocked. */
    public static final class RecipeHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() { return inventory; }
    }

    private static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    private static final int SLOT_ARROW = 23;
    private static final int SLOT_RESULT = 25;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_CLOSE = 53;

    /** Opens a menu that shows how to craft the Reverse Card. Nothing in it can be taken. */
    public void openRecipe(Player p) {
        RecipeHolder holder = new RecipeHolder();
        Inventory inv = Menus.create(plugin, p, holder, Component.text("⟲ ", GOLD).append(Component.text("Reverse Card Recipe", RED)
                .decoration(TextDecoration.BOLD, true)), RED, Material.RED_STAINED_GLASS_PANE);
        holder.inventory = inv;

        ItemStack ingot = named(Material.NETHERITE_INGOT, Component.text("Netherite Ingot", NamedTextColor.GRAY),
                List.of(Component.text("8 needed, all around the star", NamedTextColor.DARK_GRAY)));
        ItemStack star = named(Material.NETHER_STAR, Component.text("Nether Star", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                List.of(Component.text("Dropped by the Wither", NamedTextColor.GRAY),
                        Component.text("Goes in the middle", NamedTextColor.DARK_GRAY)));
        for (int i = 0; i < GRID.length; i++) inv.setItem(GRID[i], i == 4 ? star : ingot);

        inv.setItem(SLOT_ARROW, named(Material.SPECTRAL_ARROW, Component.text("→ crafts into →", NamedTextColor.YELLOW), List.of()));
        inv.setItem(SLOT_RESULT, create(1));

        boolean enabled = plugin.getConfig().getBoolean("reroll-card.enabled", true);
        boolean craftable = enabled && plugin.getConfig().getBoolean("reroll-card.craftable", true);
        List<Component> info = new java.util.ArrayList<>();
        info.add(Component.text("Use a crafting table.", NamedTextColor.GRAY));
        info.add(Component.text("Right-click the card to reroll", NamedTextColor.GRAY));
        info.add(Component.text("your power (never the same one).", NamedTextColor.GRAY));
        info.add(Component.text("Only works where powers are enabled.", NamedTextColor.DARK_GRAY));
        info.add(Component.empty());
        if (!enabled) info.add(Component.text("✖ Reverse Cards are turned off on this server.", RED));
        else if (!craftable) info.add(Component.text("✖ Crafting is off: only admins can give cards.", RED));
        else info.add(Component.text("✔ Crafting is on. It's also in your recipe book.", NamedTextColor.GREEN));
        inv.setItem(SLOT_INFO, named(Material.KNOWLEDGE_BOOK, Component.text("How it works", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), info));
        inv.setItem(SLOT_CLOSE, Items.item(Heads.head(Heads.CLOSE), Component.text("Close", NamedTextColor.RED).decoration(TextDecoration.BOLD, true), List.of(), false));

        p.openInventory(inv);
        Sounds.playTo(p, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f);
    }

    @EventHandler
    public void onRecipeClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof RecipeHolder)) return;
        e.setCancelled(true);
        if (e.getRawSlot() == SLOT_CLOSE && e.getWhoClicked() instanceof Player p) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        }
    }

    @EventHandler
    public void onRecipeDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof RecipeHolder) e.setCancelled(true);
    }

    private static ItemStack named(Material mat, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.plain(name));
        List<Component> l = new java.util.ArrayList<>();
        for (Component c : lore) l.add(Text.plain(c));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        it.setItemMeta(meta);
        return it;
    }

}
