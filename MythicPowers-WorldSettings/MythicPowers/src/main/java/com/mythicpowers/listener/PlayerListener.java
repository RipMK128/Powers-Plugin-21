package com.mythicpowers.listener;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerListener implements Listener {

    /** Taps of the swap-offhand key that are still waiting to see if more taps follow. */
    private static final class Taps {
        final boolean sneak;
        int count;
        BukkitTask task;

        Taps(boolean sneak) {
            this.sneak = sneak;
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, Taps> taps = new HashMap<>();
    /** The last tick each player hit something, used an item or block, dropped an item or clicked in an inventory. */
    private final Map<UUID, Integer> lastAttack = new HashMap<>();
    private final Map<UUID, Integer> lastUse = new HashMap<>();
    private final Map<UUID, Integer> lastDrop = new HashMap<>();
    private final Map<UUID, Integer> lastInventoryClick = new HashMap<>();
    /** Which of the sneak, jump and sprint keys each player held in their last input (IN_* bits). */
    private final Map<UUID, Integer> lastInput = new HashMap<>();
    /** The tick each player last pressed sneak, to spot a double or triple tap of Shift. */
    private final Map<UUID, Integer> lastSneakPress = new HashMap<>();
    /** How many times in a row each player tapped Shift, and the double-tap waiting to see if a third tap comes. */
    private final Map<UUID, Integer> sneakTaps = new HashMap<>();
    private final Map<UUID, BukkitTask> sneakWait = new HashMap<>();
    /** The tick each player last pressed each movement key, with and without Shift (for double-taps). */
    private final Map<UUID, int[]> tapTicks = new HashMap<>();
    /** The tick of each player's last Shift + right click that cast (the game asks once per hand). */
    private final Map<UUID, Integer> lastShiftUse = new HashMap<>();
    /** The movement keys in a PlayerInputEvent, as bits (KeyCapture reads them too). */
    static final int IN_SNEAK = 1, IN_JUMP = 2, IN_SPRINT = 4, IN_FORWARD = 8, IN_BACK = 16, IN_LEFT = 32, IN_RIGHT = 64;
    /** The keys that can be double-tapped (Shift has its own counting, for triple taps). */
    static final int[] TAP_KEYS = {IN_JUMP, IN_SPRINT, IN_FORWARD, IN_BACK, IN_LEFT, IN_RIGHT};
    /** Walking in any direction. */
    static final int MOVE_KEYS = IN_FORWARD | IN_BACK | IN_LEFT | IN_RIGHT;
    /** How long Shift must be held for HOLD_SHIFT, in ticks. */
    static final int HOLD_TICKS = 20;

    /** Shift + clicks counted for double clicks: [0] left clicks, [1] right clicks. */
    private static final class ClickTaps {
        int count;
        int last = Integer.MIN_VALUE / 2;
        BukkitTask task;
    }

    private final Map<UUID, ClickTaps[]> clickTaps = new HashMap<>();
    /** The tick each player last started holding Shift (for HOLD_SHIFT). */
    private final Map<UUID, Integer> sneakDownAt = new HashMap<>();

    /** The combo key behind a movement bit. */
    static Combo.Key keyOf(int bit) {
        return switch (bit) {
            case IN_JUMP -> Combo.Key.JUMP;
            case IN_SPRINT -> Combo.Key.SPRINT;
            case IN_FORWARD -> Combo.Key.FORWARD;
            case IN_BACK -> Combo.Key.BACK;
            case IN_LEFT -> Combo.Key.LEFT;
            case IN_RIGHT -> Combo.Key.RIGHT;
            default -> Combo.Key.SNEAK;
        };
    }

    /** Where a movement bit (with or without Shift) keeps its last tap in a tick array of 16. */
    static int tapIndex(int bit, boolean shift) {
        return Integer.numberOfTrailingZeros(bit) * 2 + (shift ? 1 : 0);
    }

    /** A tick array where nothing was tapped yet. */
    static int[] noTaps() {
        int[] t = new int[16];
        java.util.Arrays.fill(t, Integer.MIN_VALUE / 2);
        return t;
    }

    public PlayerListener(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /** Powers are turned on in the world this player is standing in (/power settings). */
    private boolean on(Player p) {
        return plugin.powers().worldEnabled(p.getWorld());
    }

    // ------------------------------------------------------------------ join / quit

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.powers().applyWorld(p);
        }, 5L);
        // only spins in a world where powers are enabled; otherwise it waits until they go to one
        plugin.rolls().autoRollIfNeeded(p, plugin.getConfig().getLong("roll.delay-ticks", 40));
        // 1.29.0: every power has 3 slots, so the keys of a player whose power had 5 abilities move to the 3 it has now
        plugin.powers().moveOldKeys(p);
        // 1.26.0 gave every power a new name: a player whose power was saved under its old name is told the new one
        // (once: it is saved under the new name right away)
        // 2.11.0: and whoever knows Void as Oblivion or Eclipse as Solaris (2.10.0 and 2.10.1) that it has its own name again
        String saved = plugin.powers().renamedFrom(p), until = plugin.powers().calledUntilNow(p), oldName = saved != null ? saved : until;
        Power renamed = plugin.powers().get(p);
        if (oldName != null && renamed != null) {
            if (saved != null) plugin.powers().saveNewName(p);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                p.sendMessage(Text.msg(Component.text("Your power " + oldName + (saved != null ? " has a new name: " : " is called "), NamedTextColor.GOLD)
                        .append(renamed.title())
                        .append(Component.text(saved != null ? "." : " again, and it is " + renamed.rarity().label() + " again.", NamedTextColor.GOLD))));
            }, 80L);
        }
        // admins are reminded that MythicPowers is turned off (/power plugin off), with a click that turns it back on
        if (p.hasPermission("mythicpowers.admin") && !plugin.pluginOn()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || plugin.pluginOn()) return;
                p.sendMessage(Text.msg(Component.text("MythicPowers is turned OFF: nobody can use powers. ", NamedTextColor.GOLD)
                        .append(Component.text("[Turn it on]", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                                .clickEvent(ClickEvent.runCommand("/power plugin on"))
                                .hoverEvent(HoverEvent.showText(Component.text("/power plugin on", NamedTextColor.YELLOW))))));
            }, 40L);
        }
        // admins hear about mistakes in config.yml (a click opens the Problems page of /power config)
        if (p.hasPermission("mythicpowers.admin") && !plugin.configProblems().isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                int n = plugin.configProblems().size();
                if (!p.isOnline() || n == 0) return;
                p.sendMessage(Text.msg(Component.text(n + " problem" + (n == 1 ? "" : "s") + " in config.yml. ", NamedTextColor.GOLD)
                        .append(Component.text("[See them]", NamedTextColor.AQUA)
                                .clickEvent(ClickEvent.runCommand("/power config problems"))
                                .hoverEvent(HoverEvent.showText(Component.text("/power config problems", NamedTextColor.YELLOW))))));
            }, 60L);
        }
    }

    /**
     * A server that doesn't allow flying (allow-flight in server.properties) throws out whoever is in the air for four seconds without
     * coming down: not because of an ability. (Nobody hangs still for that long, see Moves.afloat, but a bad connection can make it look so.)
     */
    @EventHandler(ignoreCancelled = true)
    public void onKick(PlayerKickEvent e) {
        if (e.getCause() == PlayerKickEvent.Cause.FLYING_PLAYER && plugin.engine().lifted(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID quitter = e.getPlayer().getUniqueId();
        // (while they are still here: whoever is hidden, small or big for a moment must not stay that way)
        plugin.engine().left(e.getPlayer());
        Taps pending = taps.remove(quitter);
        if (pending != null && pending.task != null) pending.task.cancel();
        lastAttack.remove(quitter);
        lastUse.remove(quitter);
        lastDrop.remove(quitter);
        lastInventoryClick.remove(quitter);
        lastInput.remove(quitter);
        lastSneakPress.remove(quitter);
        sneakTaps.remove(quitter);
        BukkitTask sneakPending = sneakWait.remove(quitter);
        if (sneakPending != null) sneakPending.cancel();
        tapTicks.remove(quitter);
        lastShiftUse.remove(quitter);
        sneakDownAt.remove(quitter);
        ClickTaps[] clicks = clickTaps.remove(quitter);
        if (clicks != null) {
            for (ClickTaps c : clicks) {
                if (c.task != null) c.task.cancel();
            }
        }
        plugin.keyCapture().forget(quitter);
        plugin.trust().forget(quitter);
        plugin.firstWords().forget(e.getPlayer());
        plugin.aura().remove(e.getPlayer());
        plugin.combat().forget(e.getPlayer().getUniqueId());
        plugin.rerollCard().giveBack(e.getPlayer());
        plugin.rolls().onQuit(e.getPlayer());
        plugin.powers().cleanup(e.getPlayer());
    }

    // ------------------------------------------------------------------ changing worlds (Multiverse, portals, /mv tp...)

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        boolean wasOn = plugin.powers().worldEnabled(e.getFrom());
        boolean nowOn = on(p);
        Taps pending = taps.remove(p.getUniqueId());
        if (pending != null && pending.task != null) pending.task.cancel();
        // 1.45.5: the other key taps still waiting (Shift taps, Shift + double clicks) are dropped too, so a combo
        // started in one world never casts in the next one
        BukkitTask sneakPending = sneakWait.remove(p.getUniqueId());
        if (sneakPending != null) sneakPending.cancel();
        sneakTaps.remove(p.getUniqueId());
        ClickTaps[] clicks = clickTaps.remove(p.getUniqueId());
        if (clicks != null) {
            for (ClickTaps c : clicks) {
                if (c != null && c.task != null) c.task.cancel();
            }
        }

        plugin.powers().applyWorld(p);
        if (nowOn) {
            if (!wasOn && plugin.powers().has(p)) {
                plugin.powers().flash(p, Component.text("✦ Your powers are active again", NamedTextColor.GREEN), 60);
            }
            plugin.rolls().autoRollIfNeeded(p, 20L);
        } else if (wasOn && plugin.powers().has(p)) {
            p.sendActionBar(Component.text("✖ Powers are disabled in this world", NamedTextColor.GRAY));
        }
    }

    // ------------------------------------------------------------------ controls
    //  Every player casts with their own keys (/power keybinds), else the server's (controls.layout):
    //  Shift controls (the default): F on its own swaps hands like normal.
    //    Every power:  Shift+F -> 1   Shift+F F -> 2   Shift+F F F -> ultimate (3)
    //    (5 abilities, until 1.29.0: Shift+F -> 1   Shift+F F -> 2   Shift+F F F -> 3   F F F -> 4   F F -> ultimate (5)
    //  Classic controls: F always casts, so it never swaps hands.
    //    Every power:  F -> 1   Shift+F -> 2   Shift+F F -> ultimate (3)
    //    (5 abilities, until 1.29.0: F -> 1   Shift+F -> 2   Shift+F F F -> 3   Shift+F F -> 4   F F -> ultimate (5)
    //  A player may also pick Shift + Q (drop key), Shift + left click at the air, Shift + right click at the air,
    //  Shift + Jump, Shift + Sprint, Shift + a hotbar key (1-9), Shift + the mouse wheel up or down, 2 or 3 taps of
    //  Shift, Shift + a double-tap of W, A, S or D, a double-tap of A, S or D (a dash), a double-tap of Jump or Sprint,
    //  or no key at all (/power cast).
    //  While "Press a key" waits for a player's new key (KeyCapture), every key goes there first and casts nothing.

    /** How fast double and triple taps must be, in ticks (controls.double-tap-ticks). */
    private int tapWindow() {
        return Math.max(2, plugin.getConfig().getInt("controls.double-tap-ticks", 6));
    }

    /**
     * The tap window for this player's Sneak taps (1.42.0): a Bedrock player gets at least half a second (10 ticks).
     * On phones Sneak is a button tapped on and off, so tapping Sneak twice takes three taps, and touch screens and
     * Geyser add a little delay.
     */
    private int tapWindow(Player p) {
        int window = tapWindow();
        return Clients.bedrock(p) ? Math.max(10, window) : window;
    }

    /** The player's power if their keys may cast it right now (keys on, powers on in this world, permission), else null. */
    private Power castable(Player p) {
        if (!plugin.getConfig().getBoolean("controls.swap-hands", true)) return null;
        // in a disabled world (or without mythicpowers.use) every key does its normal job
        if (!on(p) || !plugin.powers().canUse(p)) return null;
        return plugin.powers().get(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        boolean sneak = p.isSneaking();
        // the sprint key + F is a key of its own (when nothing uses it, F does what it always does)
        if (!sneak && sprintHeld(p)) {
            if (plugin.keyCapture().direct(p, Combo.SPRINT_F)) {
                e.setCancelled(true);
                return;
            }
            Power power = castable(p);
            int slot = power == null ? 0 : Combo.slotOf(plugin.powers().combos(p, power), Combo.SPRINT_F);
            if (slot > 0) {
                e.setCancelled(true);
                plugin.powers().cast(p, slot);
                return;
            }
        }
        if (plugin.keyCapture().swap(p, sneak, tapWindow())) {
            e.setCancelled(true);
            return;
        }
        Power power = castable(p);
        if (power == null) return;
        Combo[] keys = plugin.powers().combos(p, power);

        UUID id = p.getUniqueId();
        Taps state = taps.get(id);
        if (state != null && state.sneak != sneak) {
            // switched sneak mid-combo: fire what was tapped so far, start fresh
            if (state.task != null) state.task.cancel();
            taps.remove(id);
            fire(p, power, state.sneak, state.count);
            state = null;
        }
        int max = Combo.maxTaps(keys, sneak);
        // no ability uses this key like this, so it swaps hands like normal
        if (max <= 0) return;
        if (state == null) {
            state = new Taps(sneak);
            taps.put(id, state);
        }
        state.count++;
        // When one tap casts nothing (only double or triple taps do), the first tap swaps hands like normal and the
        // second swaps them back, so a double tap casts without moving anything. Every other tap is cancelled.
        boolean singleSwaps = Combo.slotFor(keys, sneak, 1) == 0;
        if (!singleSwaps || state.count > 2) e.setCancelled(true);
        if (state.task != null) state.task.cancel();

        if (state.count >= max) {
            taps.remove(id);
            fire(p, power, sneak, state.count);
            return;
        }
        int window = tapWindow();
        final Taps waiting = state;
        state.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (taps.get(id) == waiting) taps.remove(id);
            if (p.isOnline()) fire(p, power, waiting.sneak, waiting.count);
        }, window);
    }

    /** Casts what this many taps of the swap key do with the player's keys. */
    private void fire(Player p, Power power, boolean sneak, int count) {
        // their power may have changed while the taps were counted
        if (plugin.powers().get(p) != power) return;
        int slot = Combo.slotFor(plugin.powers().combos(p, power), sneak, count);
        if (slot > 0) plugin.powers().cast(p, slot);
    }

    /**
     * True while the player holds the sprint key (Ctrl), as their game last reported it. With "toggle sprint" on, the
     * game reports it as held the whole time sprinting is toggled on.
     */
    private boolean sprintHeld(Player p) {
        Integer in = lastInput.get(p.getUniqueId());
        return in != null && (in & IN_SPRINT) != 0;
    }

    /** Shift + Q or the sprint key + Q (the drop key), for players who gave it to an ability. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        int now = Bukkit.getCurrentTick();
        lastDrop.put(id, now);
        // Q over a slot, or an item thrown out of an open inventory, isn't the drop key
        if (recent(lastInventoryClick, id, now)) return;
        boolean sneak = p.isSneaking();
        boolean sprint = !sneak && sprintHeld(p);
        if (sprint && plugin.keyCapture().direct(p, Combo.SPRINT_Q)) {
            e.setCancelled(true);
            return;
        }
        if (plugin.keyCapture().drop(p, sneak)) {
            e.setCancelled(true);
            return;
        }
        if (!sneak && !sprint) return;
        Power power = castable(p);
        if (power == null) return;
        int slot = Combo.slotOf(plugin.powers().combos(p, power), sneak ? Combo.SHIFT_Q : Combo.SPRINT_Q);
        if (slot <= 0) return;
        e.setCancelled(true);
        plugin.powers().cast(p, slot);
    }

    /** A left click at the air with Shift (once or twice) or with the sprint key, for players who gave it to an ability. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        int now = Bukkit.getCurrentTick();
        Action action = e.getAction();
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            lastUse.put(id, now);
            return;
        }
        if (action != Action.LEFT_CLICK_AIR) return;
        // the arm also swings after hitting something, using an item or dropping one: that isn't a click at the air
        if (recent(lastAttack, id, now) || recent(lastUse, id, now) || recent(lastDrop, id, now)) return;
        boolean sneak = p.isSneaking();
        boolean sprint = !sneak && sprintHeld(p);
        if (sprint && plugin.keyCapture().direct(p, Combo.SPRINT_CLICK)) return;
        if (plugin.keyCapture().click(p, sneak, tapWindow())) return;
        if (!sneak && !sprint) return;
        Power power = castable(p);
        if (power == null) return;
        Combo[] keys = plugin.powers().combos(p, power);
        if (sprint) castIf(p, keys, Combo.SPRINT_CLICK);
        else clickTap(p, power, keys, 0, Combo.SHIFT_CLICK, Combo.SHIFT_CLICK2, now);
    }

    /**
     * A Shift + click (side 0 = left, 1 = right): one click casts `single`, two quick ones cast `dbl`. With only one of
     * them in use it casts at once; with both, a single click waits one tap window to see if a second click comes.
     */
    private void clickTap(Player p, Power power, Combo[] keys, int side, Combo single, Combo dbl, int now) {
        int one = Combo.slotOf(keys, single);
        int two = Combo.slotOf(keys, dbl);
        if (one <= 0 && two <= 0) return;
        ClickTaps t = clickTaps.computeIfAbsent(p.getUniqueId(), k -> new ClickTaps[]{new ClickTaps(), new ClickTaps()})[side];
        t.count = now - t.last <= tapWindow() ? t.count + 1 : 1;
        t.last = now;
        if (t.task != null) {
            t.task.cancel();
            t.task = null;
        }
        if (two <= 0) {
            // no double click in use: every click casts at once
            t.count = 0;
            plugin.powers().cast(p, one);
            return;
        }
        if (t.count >= 2) {
            t.count = 0;
            t.last = Integer.MIN_VALUE / 2;
            plugin.powers().cast(p, two);
            return;
        }
        if (one > 0) {
            ClickTaps waiting = t;
            t.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                waiting.task = null;
                waiting.count = 0;
                if (p.isOnline() && plugin.powers().get(p) == power && on(p)) plugin.powers().cast(p, one);
            }, tapWindow() + 1L);
        }
    }

    /**
     * The movement keys (forward, back, left, right, sneak, jump, sprint), for players who gave an ability 2 or 3 taps
     * of Shift, Shift + Jump, Shift + Sprint, a double-tap of Jump or Sprint, or a double-tap of a movement key (with or
     * without Shift). The game sends the keys a player holds every time one changes, so a key counts when it goes down.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInput(PlayerInputEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Input in = e.getInput();
        int held = (in.isSneak() ? IN_SNEAK : 0) | (in.isJump() ? IN_JUMP : 0) | (in.isSprint() ? IN_SPRINT : 0)
                | (in.isForward() ? IN_FORWARD : 0) | (in.isBackward() ? IN_BACK : 0)
                | (in.isLeft() ? IN_LEFT : 0) | (in.isRight() ? IN_RIGHT : 0);
        Integer before = lastInput.put(id, held);
        int pressed = held & ~(before == null ? 0 : before);
        if (plugin.keyCapture().active(p)) {
            // every change goes there, letting go of a key too (holding Shift for a second needs to know)
            plugin.keyCapture().input(p, pressed, held, tapWindow(p));
            return;
        }
        if (pressed == 0) return;
        Power power = castable(p);
        if (power == null) return;
        Combo[] keys = plugin.powers().combos(p, power);
        boolean shift = (held & IN_SNEAK) != 0;
        int now = Bukkit.getCurrentTick();

        if ((pressed & IN_SNEAK) != 0) {
            sneakTap(p, power, keys, now);
            holdShift(p, power, keys, now);
        }
        // with Shift held, Jump and Sprint cast at once
        if (shift && (pressed & IN_JUMP) != 0) castIf(p, keys, Combo.SHIFT_JUMP);
        if (shift && (pressed & IN_SPRINT) != 0) castIf(p, keys, Combo.SHIFT_SPRINT);
        // double-taps: Jump and Sprint on their own, and the movement keys with or without Shift
        for (int bit : TAP_KEYS) {
            if ((pressed & bit) == 0) continue;
            boolean jumpOrSprint = bit == IN_JUMP || bit == IN_SPRINT;
            if (jumpOrSprint && shift) continue;
            // (the normal window: a longer one would make jumping fast cast Jump-twice abilities by mistake)
            if (!doubleTap(id, bit, shift, now, tapWindow())) continue;
            Combo combo = Combo.of(keyOf(bit), shift, 2);
            if (combo != null) castIf(p, keys, combo);
        }
    }

    /**
     * Shift went down: if the player gave HOLD_SHIFT to an ability, it casts once Shift has been held for a second
     * without walking (pressing it again, letting go or walking cancels it).
     */
    private void holdShift(Player p, Power power, Combo[] keys, int now) {
        int slot = Combo.slotOf(keys, Combo.HOLD_SHIFT);
        if (slot <= 0) return;
        UUID id = p.getUniqueId();
        sneakDownAt.put(id, now);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Integer since = sneakDownAt.get(id);
            Integer held = lastInput.get(id);
            if (since == null || since != now || held == null || !p.isOnline()) return;
            if ((held & IN_SNEAK) == 0 || (held & MOVE_KEYS) != 0) return;
            if (plugin.powers().get(p) != power || !on(p)) return;
            sneakDownAt.remove(id);
            plugin.powers().cast(p, slot);
        }, HOLD_TICKS);
    }

    /** Casts the ability this combo is the key of, if any. */
    private void castIf(Player p, Combo[] keys, Combo combo) {
        int slot = Combo.slotOf(keys, combo);
        if (slot > 0) plugin.powers().cast(p, slot);
    }

    /** True if this press of a key is the second one within the tap window (a third press starts a new double-tap). */
    private boolean doubleTap(UUID id, int bit, boolean shift, int now, int window) {
        int[] ticks = tapTicks.computeIfAbsent(id, k -> noTaps());
        int i = tapIndex(bit, shift);
        if (now - ticks[i] <= window) {
            ticks[i] = Integer.MIN_VALUE / 2;
            return true;
        }
        ticks[i] = now;
        return false;
    }

    /**
     * Shift was tapped: 2 taps cast DOUBLE_SHIFT and 3 cast TRIPLE_SHIFT. A double-tap casts at once, unless the player
     * also uses a triple tap: then it waits one tap window to see if a third tap comes.
     */
    private void sneakTap(Player p, Power power, Combo[] keys, int now) {
        UUID id = p.getUniqueId();
        int two = Combo.slotOf(keys, Combo.DOUBLE_SHIFT);
        int three = Combo.slotOf(keys, Combo.TRIPLE_SHIFT);
        if (two <= 0 && three <= 0) return;
        Integer last = lastSneakPress.put(id, now);
        int count = last != null && now - last <= tapWindow(p) ? sneakTaps.getOrDefault(id, 1) + 1 : 1;
        sneakTaps.put(id, count);
        BukkitTask pending = sneakWait.remove(id);
        if (pending != null) pending.cancel();
        if (count >= 3) {
            // a fourth tap starts over
            sneakTaps.remove(id);
            lastSneakPress.remove(id);
            if (three > 0) plugin.powers().cast(p, three);
            return;
        }
        if (count != 2) return;
        if (three <= 0) {
            // nothing uses a third tap, so the double-tap casts right away
            sneakTaps.remove(id);
            lastSneakPress.remove(id);
            plugin.powers().cast(p, two);
        } else if (two > 0) {
            sneakWait.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
                sneakWait.remove(id);
                sneakTaps.remove(id);
                if (p.isOnline() && plugin.powers().get(p) == power) plugin.powers().cast(p, two);
            }, tapWindow(p) + 1));
        }
    }

    /**
     * Shift + a hotbar key (1-9) or Shift + the mouse wheel, for players who gave it to an ability: while they sneak,
     * it casts and the selected slot stays where it was. Scrolling onto a slot looks like pressing its key to the
     * server, so a hotbar key that casts wins; any other move by one slot counts as a scroll (down = to the right).
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHotbar(PlayerItemHeldEvent e) {
        // the game also sends the slot it already had (after a cancelled change): that is no key
        if (e.getNewSlot() == e.getPreviousSlot()) return;
        Player p = e.getPlayer();
        boolean sneak = p.isSneaking();
        boolean sprint = !sneak && sprintHeld(p);
        int number = e.getNewSlot() + 1;
        int step = Math.floorMod(e.getNewSlot() - e.getPreviousSlot(), 9);
        if (plugin.keyCapture().active(p)) {
            if (plugin.keyCapture().hotbar(p, sneak, sprint, number, step)) e.setCancelled(true);
            return;
        }
        if (!sneak && !sprint) return;
        Power power = castable(p);
        if (power == null) return;
        Combo[] keys = plugin.powers().combos(p, power);
        Combo combo = sneak ? Combo.hotbar(number) : Combo.sprintHotbar(number);
        int slot = combo == null ? 0 : Combo.slotOf(keys, combo);
        if (slot <= 0 && (step == 1 || step == 8)) {
            Combo.Key wheel = step == 1 ? Combo.Key.SCROLL_DOWN : Combo.Key.SCROLL_UP;
            Combo scroll = sneak ? Combo.of(wheel, true, 1) : Combo.sprintOf(wheel);
            slot = scroll == null ? 0 : Combo.slotOf(keys, scroll);
        }
        if (slot <= 0) return;
        e.setCancelled(true);
        plugin.powers().cast(p, slot);
    }

    /**
     * A right click at the air (holding an item: with an empty hand the game sends nothing) with Shift (once or twice)
     * or with the sprint key, for players who gave it to an ability. The item isn't used then. Right clicks on blocks
     * are left alone, so building still works.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onUseAir(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR) return;
        Player p = e.getPlayer();
        // the Reverse Card keeps working
        if (plugin.rerollCard().isCard(e.getItem())) return;
        UUID id = p.getUniqueId();
        int now = Bukkit.getCurrentTick();
        Integer last = lastShiftUse.get(id);
        if (last != null && last == now) {
            // the same click again, for the other hand: it was already used here
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        boolean sneak = p.isSneaking();
        boolean sprint = !sneak && sprintHeld(p);
        if (plugin.keyCapture().active(p)) {
            if (e.getHand() != EquipmentSlot.HAND && !sneak && !sprint) return;
            if (sprint) plugin.keyCapture().direct(p, Combo.SPRINT_USE);
            else plugin.keyCapture().use(p, sneak, tapWindow());
            lastShiftUse.put(id, now);
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (!sneak && !sprint) return;
        Power power = castable(p);
        if (power == null) return;
        Combo[] keys = plugin.powers().combos(p, power);
        if (sprint) {
            int slot = Combo.slotOf(keys, Combo.SPRINT_USE);
            if (slot <= 0) return;
            lastShiftUse.put(id, now);
            e.setUseItemInHand(Event.Result.DENY);
            plugin.powers().cast(p, slot);
            return;
        }
        if (Combo.slotOf(keys, Combo.SHIFT_USE) <= 0 && Combo.slotOf(keys, Combo.SHIFT_USE2) <= 0) return;
        lastShiftUse.put(id, now);
        e.setUseItemInHand(Event.Result.DENY);
        clickTap(p, power, keys, 1, Combo.SHIFT_USE, Combo.SHIFT_USE2, now);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        lastAttack.put(e.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUseEntity(PlayerInteractEntityEvent e) {
        lastUse.put(e.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) lastInventoryClick.put(p.getUniqueId(), Bukkit.getCurrentTick());
    }

    /** True if the tick saved for this player is this tick or the one before. */
    private static boolean recent(Map<UUID, Integer> ticks, UUID id, int now) {
        Integer t = ticks.get(id);
        return t != null && now - t <= 1;
    }

    /** Somebody begins to see an orb: if it is their own, their game has to hear that it rides them (2.8.0, Aura.ride). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent e) {
        if (e.getEntity() instanceof ItemDisplay) plugin.aura().seenBy(e.getPlayer(), e.getEntity());
    }

    // ------------------------------------------------------------------ while rolling

    /** Keep the player in front of the roll (they can still look around and jump). */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!plugin.powers().isRolling(e.getPlayer())) return;
        Location from = e.getFrom();
        Location to = e.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ()) return;
        Location fixed = to.clone();
        fixed.setX(from.getX());
        fixed.setZ(from.getZ());
        e.setTo(fixed);
    }

    /** Sneaking while the roll plays skips to the end (roll.skippable). The power is the same either way. */
    @EventHandler(ignoreCancelled = true)
    public void onRollingSneak(PlayerToggleSneakEvent e) {
        if (!e.isSneaking() || !plugin.powers().isRolling(e.getPlayer())) return;
        plugin.rolls().skip(e.getPlayer());
    }

    /**
     * A click while the roll plays (1.43.0): it pulls the Reel of Fate's lever or stops the reel, or picks one of the
     * Cards of Fate (1.44.0, roll.interactive). Nothing is broken, placed, used or hit while rolling. A right click
     * comes once for each hand: only the main hand counts.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRollingClick(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL || !plugin.powers().isRolling(e.getPlayer())) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) plugin.rolls().press(e.getPlayer());
    }

    /** 2.7.0: a click on a villager, a horse or an item frame is one on the roll too, and does nothing else. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRollingClickEntity(PlayerInteractEntityEvent e) {
        if (!plugin.powers().isRolling(e.getPlayer())) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) plugin.rolls().press(e.getPlayer());
    }

    /** The same for armor stands, which hear of a click in a way of their own. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRollingClickAt(PlayerInteractAtEntityEvent e) {
        if (plugin.powers().isRolling(e.getPlayer())) e.setCancelled(true);
    }

    /** Hitting someone while rolling counts as a click on the roll, and doesn't hit them. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRollingHit(PrePlayerAttackEntityEvent e) {
        if (!plugin.powers().isRolling(e.getPlayer())) return;
        e.setCancelled(true);
        plugin.rolls().press(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRollingDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !plugin.powers().isRolling(p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        e.setCancelled(true);
    }

    // ------------------------------------------------------------------ kills & unlocks

    /**
     * Someone died. Late, so a death that another plugin cancels (duels, revives) counts for nothing, but before Stats
     * (MONITOR), which saves the victim's kills after a reset.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onKill(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead instanceof Player victim) {
            // unlock.reset-kills-on-death: a player who dies starts their kills over (before the killer's kill is counted)
            resetKillsOnDeath(victim);
            // no Rewind back to before their death
            plugin.powers().forgetHistory(victim);
        }
        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead)) return;
        // kills in a disabled world don't heal, show effects or count toward unlocks
        if (!on(killer)) return;
        Power power = plugin.powers().get(killer);
        boolean passives = plugin.powers().passiveOn(power);

        // Blood passive: heal on kill
        if (passives && power != null && power.passive().special() == Passive.Special.HEAL_ON_KILL) {
            Combat.heal(killer, plugin.powers().healOnKillHearts() * 2);
            Theme t = power.theme();
            Fx.column(killer.getLocation(), 2.2, 0.6, 0, t.primary(), t.accent(), 1.1f);
            Fx.line(dead.getLocation().add(0, 1, 0), killer.getLocation().add(0, 1, 0), 0.4, t.primary(), 1.0f);
            Sounds.playTo(killer, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.4f);
        }

        boolean isPlayer = dead instanceof Player;
        if (isPlayer && power != null && plugin.getConfig().getBoolean("vfx.kill-effects", true)) {
            plugin.displays().killFx(dead.getLocation(), power);
        }
        if (!isPlayer && !plugin.getConfig().getBoolean("unlock.count-mob-kills", false)) return;
        countKill(killer, dead.getUniqueId(), power, isPlayer);
    }

    /**
     * With unlock.reset-kills-on-death on, a player who dies loses every kill they had, so their abilities lock again
     * until they get the kills back. Only deaths in worlds where powers are on count (like kills).
     */
    private void resetKillsOnDeath(Player victim) {
        if (!plugin.getConfig().getBoolean("unlock.reset-kills-on-death", false) || !on(victim)) return;
        int had = plugin.powers().kills(victim);
        if (had <= 0) return;
        plugin.powers().setKills(victim, 0);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!victim.isOnline()) return;
            victim.sendMessage(Text.msg(Component.text("☠ You died, so your " + had + (had == 1 ? " kill was" : " kills were")
                    + " reset to 0. Get kills again to unlock your abilities.", NamedTextColor.RED)));
        }, 20L);
    }

    private void countKill(Player killer, UUID victim, Power power, boolean player) {
        PowerManager pm = plugin.powers();
        int before = pm.kills(killer);
        int maxNeed = 0;
        if (power != null) {
            for (int s = 1; s <= power.abilityCount(); s++) maxNeed = Math.max(maxNeed, pm.requiredKills(power, s));
        }
        if (!pm.tryCountKill(killer, victim)) {
            if (power != null && before < maxNeed) {
                plugin.hud().news(killer, Component.text("⚔ Kill not counted: you killed this player too recently", NamedTextColor.GRAY),
                        NamedTextColor.GRAY, 60, -1);
            }
            return;
        }
        // 2.0.0: the statistics (kill streaks, mastery) count the same kill, players only
        if (player) plugin.stats().kill(killer, power);
        int after = before + 1;
        if (power == null) return;

        // celebrate the highest slot this kill unlocked
        int unlockedSlot = 0;
        for (int s = 2; s <= power.abilityCount(); s++) {
            int need = pm.requiredKills(power, s);
            if (before < need && after >= need) unlockedSlot = s;
        }
        if (unlockedSlot != 0) {
            celebrateUnlock(killer, power, unlockedSlot);
            return;
        }

        // otherwise show progress toward the next locked ability
        for (int s = 2; s <= power.abilityCount(); s++) {
            int need = pm.requiredKills(power, s);
            if (after < need) {
                // (2.7.0: a bar at the top that is as full as the way there)
                plugin.hud().news(killer, Component.text("⚔ Kill! ", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)
                        .append(Component.text(after + "/" + need + " to unlock ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                        .append(Component.text(pm.slotName(killer, s), power.theme().text()).decoration(TextDecoration.BOLD, false)),
                        power.theme().text(), 80, after / (double) need);
                return;
            }
        }
    }

    private void celebrateUnlock(Player p, Power power, int slot) {
        Theme t = power.theme();
        boolean ult = Power.isUltimateSlot(slot);
        Combo combo = plugin.powers().combo(p, power, slot);
        // the key in the player's own game's words (1.42.0: Bedrock gets "Sneak", not "key.sneak")
        Component key;
        Component keyName;
        try (Clients.View v = Clients.view(p)) {
            key = Keys.howTo(combo, slot, NamedTextColor.YELLOW);
            keyName = Keys.combo(combo, NamedTextColor.YELLOW);
        }
        AbilitySpec a = plugin.powers().slotSpec(p, slot);

        p.showTitle(Title.title(
                Component.text(ult ? "✦ ULTIMATE UNLOCKED ✦" : "✦ ABILITY UNLOCKED ✦", t.text()).decoration(TextDecoration.BOLD, true),
                Component.text(a.name() + "  ", NamedTextColor.WHITE).append(keyName),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(3000), Duration.ofMillis(800))));
        p.sendMessage(Text.msg(Component.text("You unlocked ", NamedTextColor.GRAY)
                .append(Component.text(a.name(), t.text()).decoration(TextDecoration.BOLD, true))
                .append(Component.text("! ", NamedTextColor.GRAY))
                .append(key)
                .append(Component.text(" to use it.", NamedTextColor.GRAY))));

        Location loc = p.getLocation();
        Sounds.play(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1f, 1.1f);
        Sounds.play(loc, t.cast(), SoundCategory.PLAYERS, 1.2f, 1f);
        plugin.displays().shockwave(loc.clone().add(0, 1, 0), t, 0.4, 4.0, 22, 9, 0.3f);
        plugin.displays().pillar(loc, t.accent(), 230, 0.6f, 14f, 3, 24);
        plugin.displays().flash(loc.clone().add(0, 1, 0), t.accent(), 2.5f, 7);
        plugin.displays().runeCircle(loc.clone().add(0, 0.3, 0), t, 1.8, 6, 50, 1.6f, 0);
        Fx.column(loc, 3.5, 0.9, 0, t.primary(), t.accent(), 1.3f);
        Fx.expandingRing(plugin, loc.clone().add(0, 0.1, 0), 4.0, 10, t.primary(), t.secondary());
    }

    // ------------------------------------------------------------------ passives
    // (2.4.0: only Void and Eclipse have a passive, and it is potion effects only: PowerManager.refreshPassive. What is
    // here, and the heal on a kill above, is for a server that turns another power's old passive back on)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (!on(p)) return;
        Power power = plugin.powers().get(p);
        if (plugin.powers().passiveOn(power) && power.passive().special() == Passive.Special.NO_FALL) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!on(p)) return;
        Power power = plugin.powers().get(p);
        if (!plugin.powers().passiveOn(power) || power.passive().special() != Passive.Special.REBIRTH) return;
        // the final damage is what is left after absorption hearts soaked up their part, so only health counts here
        if (e.getFinalDamage() < p.getHealth()) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        PlayerInventory inv = p.getInventory();
        if (inv.getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || inv.getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return;
        if (!plugin.powers().rebirthReady(p)) return;

        e.setCancelled(true);
        plugin.powers().useRebirth(p, plugin.powers().rebirthSeconds());
        p.setHealth(Math.min(Combat.maxHealth(p), 10.0));
        p.setFireTicks(0);
        // the short boost after rising (Regeneration II, Fire Resistance, Resistance IV) only while passives give
        // potion effects (passives.potion-effects)
        if (plugin.powers().passiveEffectsOn()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1, false, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 200, 0, false, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 3, false, false, true));
        }

        Theme t = power.theme();
        Location loc = p.getLocation();
        Sounds.play(loc, Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1.2f, 0.8f);
        Sounds.play(loc, Sound.ENTITY_ENDER_DRAGON_FLAP, SoundCategory.PLAYERS, 1.5f, 0.7f);
        plugin.displays().shockwave(loc.clone().add(0, 1, 0), t, 0.4, 5, 28, 10, 0.35f);
        plugin.displays().pillar(loc, t.primary(), 140, 2.0f, 18f, 3, 26);
        plugin.displays().burst(loc.clone().add(0, 1, 0), t, 20, 2.5, 12);
        plugin.displays().runeCircle(loc.clone().add(0, 0.3, 0), t, 2.0, 6, 40, 1.8f, 0);
        Fx.column(loc, 4, 1.0, 0, t.primary(), t.secondary(), 1.6f);
        Fx.sphere(loc.clone().add(0, 1, 0), 2.0, 90, t.accent(), 1.5f);
        p.showTitle(Title.title(
                Component.text("❂ REBIRTH ❂", t.text()).decoration(TextDecoration.BOLD, true),
                Component.text("You rose from the ashes", NamedTextColor.GOLD),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(500))));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getNewEffect() == null || !PotionEffectType.POISON.equals(e.getModifiedType())) return;
        if (!on(p)) return;
        Power power = plugin.powers().get(p);
        if (plugin.powers().passiveOn(power) && power.passive().special() == Passive.Special.POISON_IMMUNE) e.setCancelled(true);
    }
}
