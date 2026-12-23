package com.mythicpowers.listener;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Power;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "Press a key" in /power keybinds: for a few seconds the next key (or Shift combo) a player presses becomes the key
 * of one ability, instead of doing what it normally does. PlayerListener hands every key to this first.
 *
 * Only keys Minecraft sends to a server can arrive (see Combo). When nothing arrives in time, the player is told how to
 * put a Minecraft control on the key they wanted (Options -> Controls -> Key Binds), so in the end any key works.
 */
public final class KeyCapture {

    /** How long a player has to press the key. */
    private static final int SECONDS = 10;

    private static final class Waiting {
        final Power power;
        final int ability;
        BukkitTask timeout;
        /** Shows the seconds left above the hotbar. */
        BukkitTask countdown;
        /** Taps of the swap key (F) counted so far, and whether Shift was held for them. */
        int swapTaps;
        boolean swapSneak;
        BukkitTask swapTask;
        /** The tick Shift was last pressed and how many quick taps in a row (2 or 3 taps of Shift can be saved). */
        int lastShift = Integer.MIN_VALUE / 2;
        int shiftTaps;
        BukkitTask shiftTask;
        /** The tick each movement key was last pressed, with and without Shift (for double-taps). */
        final int[] taps = PlayerListener.noTaps();
        /** The movement keys held right now (PlayerListener's IN_ bits), and the check for holding Shift a second. */
        int held;
        BukkitTask holdTask;
        /** Shift + clicks for double clicks: [0] left, [1] right. How many, the last tick, the save waiting for a second. */
        final int[] clickCount = new int[2];
        final int[] clickLast = {Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2};
        final BukkitTask[] clickTask = new BukkitTask[2];

        Waiting(Power power, int ability) {
            this.power = power;
            this.ability = ability;
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, Waiting> waiting = new HashMap<>();

    public KeyCapture(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /** True while this player's next key becomes a keybind. */
    public boolean active(Player p) {
        return waiting.containsKey(p.getUniqueId());
    }

    /** Waits for the key this player wants for one ability of their power. */
    public void start(Player p, Power power, int ability) {
        cancel(p);
        Waiting w = new Waiting(power, ability);
        UUID id = p.getUniqueId();
        waiting.put(id, w);
        p.closeInventory();

        // the name of the ability
        String name = plugin.powers().slotName(p, ability);
        p.showTitle(Title.title(
                Component.text("⌨ Press a key", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true),
                Component.text("for " + name, power.theme().text()),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2500), Duration.ofMillis(400))));
        // the menu is closed now, so chat shows which keys work while they press one
        p.sendMessage(Text.msg(Component.text("Keys you can choose for ", NamedTextColor.GRAY)
                .append(Component.text(name, power.theme().text()).decoration(TextDecoration.BOLD, true))
                .append(Component.text(":", NamedTextColor.GRAY))));
        // in the player's own game's words (1.42.0: Bedrock gets "Sneak", and no swap-hands keys it doesn't have)
        try (Clients.View v = Clients.view(p)) {
            for (Component line : Keys.choices(false)) p.sendMessage(Component.text("  ").append(line));
        }
        if (!Clients.bedrock(p)) {
            p.sendMessage(Component.text("  Any other key (like R): put one of these controls on it first in ", NamedTextColor.GRAY)
                    .append(Component.text("Esc → Options → Controls → Key Binds", NamedTextColor.YELLOW))
                    .append(Component.text(".", NamedTextColor.GRAY)));
        }
        p.sendMessage(Component.text("  ⌨ Press your key now (" + SECONDS + " seconds).", NamedTextColor.GREEN)
                .decoration(TextDecoration.BOLD, true));
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.4f);

        // the seconds left, above the hotbar (a flash, so the cooldown HUD doesn't cover it)
        final int[] left = {SECONDS};
        w.countdown = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (waiting.get(id) != w || !p.isOnline() || left[0] <= 0) return;
            plugin.powers().flash(p, Component.text("⌨ Press your key for ", NamedTextColor.YELLOW)
                    .append(Component.text(name, power.theme().text()).decoration(TextDecoration.BOLD, true))
                    .append(Component.text("  " + left[0] + "s", NamedTextColor.WHITE)), 30);
            left[0]--;
        }, 0L, 20L);
        w.timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (waiting.get(id) == w && p.isOnline()) timeout(p, w);
        }, SECONDS * 20L);
    }

    /** Stops waiting for this player's key (nothing is saved). */
    public void cancel(Player p) {
        if (forget(p.getUniqueId())) plugin.powers().clearFlash(p);
    }

    /** Stops waiting (also when a player leaves). True if this player was waiting. */
    public boolean forget(UUID id) {
        Waiting w = waiting.remove(id);
        if (w == null) return false;
        if (w.timeout != null) w.timeout.cancel();
        if (w.countdown != null) w.countdown.cancel();
        if (w.swapTask != null) w.swapTask.cancel();
        if (w.shiftTask != null) w.shiftTask.cancel();
        if (w.holdTask != null) w.holdTask.cancel();
        for (BukkitTask t : w.clickTask) {
            if (t != null) t.cancel();
        }
        return true;
    }

    /** A key PlayerListener already knows completely (like the sprint key + F): saved at once. True if it was waiting. */
    public boolean direct(Player p, Combo combo) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return false;
        save(p, w, combo);
        return true;
    }

    // ------------------------------------------------------------------ keys (from PlayerListener)

    /** The swap key (F). Counted like a cast, so 1-3 taps can be saved. True = it was used here (don't swap hands). */
    public boolean swap(Player p, boolean sneak, int tapWindow) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return false;
        if (w.swapTaps > 0 && w.swapSneak != sneak) {
            // Shift changed between taps: save what was tapped so far
            save(p, w, Combo.swap(w.swapSneak, w.swapTaps));
            return true;
        }
        w.swapSneak = sneak;
        w.swapTaps++;
        if (w.swapTask != null) w.swapTask.cancel();
        if (w.swapTaps >= 3) {
            save(p, w, Combo.swap(sneak, 3));
            return true;
        }
        UUID id = p.getUniqueId();
        w.swapTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (waiting.get(id) == w && p.isOnline()) save(p, w, Combo.swap(w.swapSneak, w.swapTaps));
        }, tapWindow);
        return true;
    }

    /** The drop key (Q). True = it was used here (don't drop the item). (The sprint key + Q comes through direct.) */
    public boolean drop(Player p, boolean sneak) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return false;
        if (sneak) {
            save(p, w, Combo.SHIFT_Q);
        } else {
            try (Clients.View v = Clients.view(p)) {
                hint(p, Component.text("Q on its own drops items: hold ", NamedTextColor.GOLD)
                        .append(Keys.sneak()).append(Component.text(" or ", NamedTextColor.GOLD)).append(Keys.sprint())
                        .append(Component.text(" with it.", NamedTextColor.GOLD)));
            }
        }
        return true;
    }

    /** A left click at the air: with Shift once or twice (side 0). True = it was used here. */
    public boolean click(Player p, boolean sneak, int tapWindow) {
        return click(p, sneak, tapWindow, 0);
    }

    /** A right click at the air (only sent while holding an item): with Shift once or twice. True = it was used here. */
    public boolean use(Player p, boolean sneak, int tapWindow) {
        return click(p, sneak, tapWindow, 1);
    }

    /**
     * A click (side 0 = left, 1 = right). With Shift: one click is saved after a moment, unless a second click comes in
     * time, which saves the double click. Without Shift: a tip (a click on its own attacks or uses items).
     */
    private boolean click(Player p, boolean sneak, int tapWindow, int side) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return false;
        if (!sneak) {
            try (Clients.View v = Clients.view(p)) {
                hint(p, Component.text(side == 0 ? "A click on its own attacks: hold " : "A right click on its own uses items: hold ",
                                NamedTextColor.GOLD).append(Keys.sneak()).append(Component.text(" or ", NamedTextColor.GOLD))
                        .append(Keys.sprint()).append(Component.text(" with it.", NamedTextColor.GOLD)));
            }
            return true;
        }
        int now = Bukkit.getCurrentTick();
        w.clickCount[side] = now - w.clickLast[side] <= tapWindow ? w.clickCount[side] + 1 : 1;
        w.clickLast[side] = now;
        if (w.clickTask[side] != null) w.clickTask[side].cancel();
        w.clickTask[side] = null;
        if (w.clickCount[side] >= 2) {
            save(p, w, side == 0 ? Combo.SHIFT_CLICK2 : Combo.SHIFT_USE2);
            return true;
        }
        UUID id = p.getUniqueId();
        Combo single = side == 0 ? Combo.SHIFT_CLICK : Combo.SHIFT_USE;
        w.clickTask[side] = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (waiting.get(id) == w && p.isOnline()) save(p, w, single);
        }, tapWindow + 1L);
        return true;
    }

    /**
     * A hotbar key (1-9) or the mouse wheel, with Shift or the sprint key. step = how far the selection moved (1 = one
     * slot right, 8 = one slot left). A move by one slot is saved as a scroll (the server can't tell it from the hotbar
     * key next to the selected slot, so the player is told to pick that key from the list if that was it). True = it was
     * used here (don't change the selected slot).
     */
    public boolean hotbar(Player p, boolean sneak, boolean sprint, int number, int step) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return false;
        Combo c = sneak ? Combo.hotbar(number) : sprint ? Combo.sprintHotbar(number) : null;
        if (c == null) {
            try (Clients.View v = Clients.view(p)) {
                hint(p, Component.text("Number keys and the mouse wheel pick your hotbar slot: hold ", NamedTextColor.GOLD)
                        .append(Keys.sneak()).append(Component.text(" or ", NamedTextColor.GOLD)).append(Keys.sprint())
                        .append(Component.text(" with them.", NamedTextColor.GOLD)));
            }
            return false;
        }
        if (step == 1 || step == 8) {
            Combo.Key wheel = step == 1 ? Combo.Key.SCROLL_DOWN : Combo.Key.SCROLL_UP;
            Combo scroll = sneak ? Combo.of(wheel, true, 1) : Combo.sprintOf(wheel);
            if (scroll != null) {
                Component note;
                try (Clients.View v = Clients.view(p)) {
                    note = Component.text("  (Pressed hotbar key " + number + " instead of scrolling? Pick ", NamedTextColor.GRAY)
                            .append(Keys.combo(c, NamedTextColor.YELLOW))
                            .append(Component.text(" from the list in /power keybinds.)", NamedTextColor.GRAY));
                }
                save(p, w, scroll, note);
                return true;
            }
        }
        save(p, w, c);
        return true;
    }

    /**
     * Movement keys going down (pressed) and the keys held right now (held), as PlayerListener's IN_ bits: 2 or 3 taps
     * of Shift, Shift + Jump or Sprint, a double-tap of Jump or Sprint, or a double-tap of a movement key.
     */
    public void input(Player p, int pressed, int held, int tapWindow) {
        Waiting w = waiting.get(p.getUniqueId());
        if (w == null) return;
        w.held = held;
        int now = Bukkit.getCurrentTick();
        boolean shift = (held & PlayerListener.IN_SNEAK) != 0;
        if ((pressed & PlayerListener.IN_SNEAK) != 0) {
            // one tap of Shift is just Shift: two are saved after a moment (unless a third comes), three at once
            w.shiftTaps = now - w.lastShift <= tapWindow ? w.shiftTaps + 1 : 1;
            w.lastShift = now;
            if (w.shiftTask != null) w.shiftTask.cancel();
            w.shiftTask = null;
            if (w.holdTask != null) w.holdTask.cancel();
            w.holdTask = null;
            UUID id = p.getUniqueId();
            if (w.shiftTaps >= 3) {
                save(p, w, Combo.TRIPLE_SHIFT);
            } else if (w.shiftTaps == 2) {
                w.shiftTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (waiting.get(id) == w && p.isOnline()) save(p, w, Combo.DOUBLE_SHIFT);
                }, tapWindow + 1L);
            } else {
                // one press: held for a second without walking (and nothing else pressed) is HOLD_SHIFT
                int pressAt = now;
                w.holdTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (waiting.get(id) != w || !p.isOnline() || w.lastShift != pressAt) return;
                    if ((w.held & PlayerListener.IN_SNEAK) == 0 || (w.held & PlayerListener.MOVE_KEYS) != 0) return;
                    save(p, w, Combo.HOLD_SHIFT);
                }, PlayerListener.HOLD_TICKS);
            }
            return;
        }
        // with Shift held, Jump and Sprint count at once
        if (shift && (pressed & PlayerListener.IN_JUMP) != 0) {
            save(p, w, Combo.SHIFT_JUMP);
            return;
        }
        if (shift && (pressed & PlayerListener.IN_SPRINT) != 0) {
            save(p, w, Combo.SHIFT_SPRINT);
            return;
        }
        for (int bit : PlayerListener.TAP_KEYS) {
            if ((pressed & bit) == 0) continue;
            int i = PlayerListener.tapIndex(bit, shift);
            if (now - w.taps[i] > tapWindow) {
                // the first tap: wait for the second
                w.taps[i] = now;
                continue;
            }
            w.taps[i] = Integer.MIN_VALUE / 2;
            Combo c = Combo.of(PlayerListener.keyOf(bit), shift, 2);
            if (c != null) {
                save(p, w, c);
            } else {
                try (Clients.View v = Clients.view(p)) {
                    hint(p, Component.text("Double-tapping ", NamedTextColor.GOLD).append(Keys.forward())
                            .append(Component.text(" is how you sprint: hold ", NamedTextColor.GOLD)).append(Keys.sneak())
                            .append(Component.text(" with it.", NamedTextColor.GOLD)));
                }
            }
            return;
        }
    }

    // ------------------------------------------------------------------ saving

    private void save(Player p, Waiting w, Combo combo) {
        save(p, w, combo, null);
    }

    /** Saves the key, tells the player (plus the note, if there is one) and reopens their keybinds. */
    private void save(Player p, Waiting w, Combo combo, Component note) {
        forget(p.getUniqueId());
        Power power = plugin.powers().get(p);
        if (power != w.power || w.ability > power.abilityCount() || !plugin.powers().customKeys()) {
            plugin.powers().clearFlash(p);
            p.sendMessage(Text.msg("Nothing was saved: your power or the server's settings changed. Try /power keybinds again.",
                    NamedTextColor.RED));
            return;
        }
        Combo[] before = plugin.powers().combos(p, power);
        Combo old = before[w.ability - 1];
        int other = Combo.slotOf(before, combo);
        plugin.powers().setCombo(p, power, w.ability, combo);

        String name = plugin.powers().slotName(p, w.ability);
        // the keys in the player's own game's words (1.42.0: Bedrock gets "Sneak + Jump")
        Component newKey;
        Component oldKey;
        try (Clients.View v = Clients.view(p)) {
            newKey = Keys.combo(combo, NamedTextColor.YELLOW);
            oldKey = Keys.combo(old, NamedTextColor.YELLOW);
        }
        Component msg = Component.text("✔ ", NamedTextColor.GREEN)
                .append(Component.text(name, power.theme().text()).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" is now on ", NamedTextColor.GRAY))
                .append(newKey);
        if (other > 0 && other != w.ability) {
            msg = msg.append(Component.text(". " + plugin.powers().slotName(p, other) + " had it, so it gets ", NamedTextColor.GRAY))
                    .append(oldKey);
        }
        p.sendMessage(Text.msg(msg));
        if (note != null) p.sendMessage(note);
        // replaces the countdown above the hotbar
        plugin.powers().flash(p, Component.text("✔ " + name + ": ", NamedTextColor.GREEN).append(newKey), 40);
        p.showTitle(Title.title(Component.text("✔ Saved", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true),
                newKey,
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1200), Duration.ofMillis(300))));
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            try (Clients.View v = Clients.view(p)) {
                plugin.gui().openKeys(p);
            }
        });
    }

    /** Nothing the server can see was pressed in time: explain how to use any key. */
    private void timeout(Player p, Waiting w) {
        if (w.swapTaps > 0) {
            save(p, w, Combo.swap(w.swapSneak, w.swapTaps));
            return;
        }
        if (w.shiftTask != null && w.shiftTaps == 2) {
            // a double-tap of Shift was still waiting to see if a third tap came
            save(p, w, Combo.DOUBLE_SHIFT);
            return;
        }
        for (int side = 0; side < 2; side++) {
            if (w.clickTask[side] != null && w.clickCount[side] == 1) {
                // one Shift + click was still waiting to see if a second click came
                save(p, w, side == 0 ? Combo.SHIFT_CLICK : Combo.SHIFT_USE);
                return;
            }
        }
        forget(p.getUniqueId());
        String name = plugin.powers().get(p) == w.power ? plugin.powers().slotName(p, Math.min(w.ability, w.power.abilityCount()))
                : "your ability";
        plugin.powers().flash(p, Component.text("✖ No key arrived, so nothing changed (see chat)", NamedTextColor.RED), 60);
        p.sendMessage(Text.msg(Component.text("No key arrived for " + name + ", so nothing changed.", NamedTextColor.RED)));
        if (Clients.bedrock(p)) {
            // (1.42.0) Bedrock: the actions every device has, in words
            p.sendMessage(Component.text("  Your game only sends some actions to the server: ", NamedTextColor.GRAY)
                    .append(Component.text("Sneak, Jump, Sprint, walking, Drop, Attack, Use", NamedTextColor.YELLOW))
                    .append(Component.text(" and picking a hotbar slot. Hold ", NamedTextColor.GRAY))
                    .append(Component.text("Sneak", NamedTextColor.YELLOW))
                    .append(Component.text(" with one of them, or tap Sneak or Jump twice quickly.", NamedTextColor.GRAY)));
        } else {
            p.sendMessage(Component.text("  Minecraft only sends some keys to a server: ", NamedTextColor.GRAY)
                    .append(Keys.offhand().color(NamedTextColor.YELLOW)).append(Component.text(", ", NamedTextColor.GRAY))
                    .append(Keys.drop().color(NamedTextColor.YELLOW)).append(Component.text(", ", NamedTextColor.GRAY))
                    .append(Keys.sneak().color(NamedTextColor.YELLOW)).append(Component.text(", ", NamedTextColor.GRAY))
                    .append(Keys.jump().color(NamedTextColor.YELLOW)).append(Component.text(", ", NamedTextColor.GRAY))
                    .append(Keys.sprint().color(NamedTextColor.YELLOW)).append(Component.text(", the movement keys (", NamedTextColor.GRAY))
                    .append(Keys.forward().color(NamedTextColor.YELLOW)).append(Keys.left().color(NamedTextColor.YELLOW))
                    .append(Keys.back().color(NamedTextColor.YELLOW)).append(Keys.right().color(NamedTextColor.YELLOW))
                    .append(Component.text("), clicks, the mouse wheel and your hotbar keys.", NamedTextColor.GRAY)));
            p.sendMessage(Component.text("  To use any other key (like R), put a control on it first: ", NamedTextColor.GRAY)
                    .append(Component.text("Esc → Options → Controls → Key Binds", NamedTextColor.YELLOW))
                    .append(Component.text(", for example \"Swap Item With Offhand\" on R. Then press R here.", NamedTextColor.GRAY)));
        }
        p.sendMessage(Component.text("  ▶ Click here to try again", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true)
                .clickEvent(ClickEvent.runCommand("/power keybinds")));
        Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
    }

    /** A short tip above the hotbar while waiting. */
    private void hint(Player p, Component text) {
        plugin.powers().flash(p, text, 50);
    }
}
