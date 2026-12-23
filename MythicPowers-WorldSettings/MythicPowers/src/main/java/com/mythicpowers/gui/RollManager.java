package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.Power;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Starts and tracks the in-world power rolls: the Cards of Fate (roll.style: cards, the default since 1.44.0), the
 * Reel of Fate (roll.style: reel, the default from 1.36.0 to 1.43.0), the Awakening (roll.style: awakening) or the
 * classic wheel (roll.style: wheel). Players whose game can't show them get TitleRoll on their screen.
 */
public final class RollManager {

    /** The longest a first roll waits for the resource pack, in ticks (the player may be reading the game's question). */
    private static final int PACK_WAIT = 1200;

    private final MythicPowers plugin;
    private final Map<UUID, RollAnimation> sessions = new HashMap<>();

    public RollManager(MythicPowers plugin) {
        this.plugin = plugin;
    }

    public boolean isRolling(Player p) {
        return sessions.containsKey(p.getUniqueId());
    }

    /** Starts a normal spin that lands on a random power. */
    public boolean start(Player p) {
        return start(p, null);
    }

    /**
     * Starts the roll. The result is decided (and saved) up front so quitting or skipping mid-roll can't be abused.
     * @param forced the power the roll ends on (/power reroll set), or null for a random one
     * @return false if the roll could not start (already rolling, or powers are off in this world)
     */
    public boolean start(Player p, Power forced) {
        if (sessions.containsKey(p.getUniqueId())) return false;
        if (!plugin.powers().worldEnabled(p.getWorld())) {
            p.sendMessage(Text.msg(plugin.pluginOn() ? "Powers are disabled in this world, so you can't roll here."
                    : "MythicPowers is turned off on this server right now, so you can't roll.", NamedTextColor.RED));
            return false;
        }
        // the power menu (for the power they are about to lose) closes before the roll
        Object top = p.getOpenInventory().getTopInventory().getHolder(false);
        if (top instanceof PowersGui.Holder) p.closeInventory();
        Power current = plugin.powers().get(p);
        // their very first power (not a reroll, and not a power that was taken out of the plugin)
        boolean first = current == null && plugin.powers().removedPower(p) == null;
        Power result = forced != null ? forced : plugin.powers().randomPower(current);
        plugin.powers().setRolling(p, true);
        plugin.powers().set(p, result);
        // roll.style: cards (the Cards of Fate, the default since 1.44.0), reel (the Reel of Fate), awakening or wheel
        String style = plugin.getConfig().getString("roll.style", "cards").trim().toLowerCase(java.util.Locale.ROOT);
        RollAnimation session = null;
        try {
            if (plugin.particleView().active(p)) {
                // 1.42.0: their game can't show the rolls in the world (Bedrock, Java before 1.19.4): it plays on the screen
                // (1.44.0: as cards to pick from with the Cards of Fate)
                session = new TitleRoll(plugin, this, p, result, !style.equals("reel") && !style.equals("wheel")
                        && !style.equals("awakening"));
            } else {
                session = switch (style) {
                    case "reel" -> new ReelSession(plugin, this, p, result, first, false);
                    case "wheel" -> new RollSession(plugin, this, p, result);
                    case "awakening" -> new AwakeningSession(plugin, this, p, result, first);
                    default -> new ReelSession(plugin, this, p, result, first, true);
                };
            }
            sessions.put(p.getUniqueId(), session);
            // its text is for the player who rolls (not for an admin whose command started it)
            try (Clients.View v = Clients.view(p)) {
                session.begin();
            }
        } catch (RuntimeException ex) {
            // 1.45.5: the roll's show broke while starting. Without this the player stayed "rolling" until they left:
            // frozen, unable to cast and unable to be hurt. Their new power is already saved, so they simply get it.
            plugin.getLogger().log(java.util.logging.Level.WARNING,
                    "The " + style + " roll for " + p.getName() + " could not start, so they get their power right away", ex);
            sessions.remove(p.getUniqueId());
            if (session != null) {
                try {
                    session.stop();
                    session.cleanup();
                } catch (RuntimeException ignored) {
                    // half-built show: whatever it did spawn is removed with the other displays on shutdown
                }
            }
            plugin.powers().setRolling(p, false);
            p.sendMessage(Text.msg(net.kyori.adventure.text.Component.text("Your new power is ", NamedTextColor.GRAY)
                    .append(result.title()).append(net.kyori.adventure.text.Component.text("!", NamedTextColor.GRAY))));
            // (2.3.0: it still says its first words, like after a reveal)
            plugin.firstWords().meet(p, result);
        }
        return true;
    }

    /** The player sneaked while rolling: skip to the end, if roll.skippable allows it. They still get the same power. */
    public void skip(Player p) {
        RollAnimation s = sessions.get(p.getUniqueId());
        if (s != null && plugin.getConfig().getBoolean("roll.skippable", true)) s.skip();
    }

    /**
     * The player clicked while rolling (1.43.0): the Reel of Fate pulls its lever or stops the reel, the Cards of Fate
     * pick the card they look at (roll.interactive). It never changes which power they get.
     */
    public void press(Player p) {
        RollAnimation s = sessions.get(p.getUniqueId());
        if (s != null) s.press();
    }

    /**
     * Spins a player who has no power yet (roll.on-first-join), after a delay, but only once they
     * are standing in a world where powers are enabled. Called on join and when changing worlds.
     * A player whose power was taken out of the plugin always gets a new one, even with roll.on-first-join off. Nothing else about them
     * changes: they keep their kills, so what they had unlocked stays unlocked.
     * 2.1.0: it also waits until their game has the resource pack (or they said no to it): the powers' orbs are in it.
     */
    public void autoRollIfNeeded(Player p, long delayTicks) {
        autoRoll(p, delayTicks, PACK_WAIT);
    }

    private void autoRoll(Player p, long delayTicks, int patience) {
        boolean lostPower = plugin.powers().removedPower(p) != null;
        if (!lostPower && !plugin.getConfig().getBoolean("roll.on-first-join", true)) return;
        if (plugin.powers().has(p) || isRolling(p) || !plugin.powers().canUse(p)) return;
        if (!plugin.powers().worldEnabled(p.getWorld())) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || plugin.powers().has(p) || isRolling(p)) return;
            if (!plugin.powers().worldEnabled(p.getWorld())) return;
            if (p.isDead()) {
                // 2.7.0: they look at the "You died!" screen: the roll waits until they are back
                autoRoll(p, 20L, patience);
                return;
            }
            if (patience > 0 && plugin.sounds().pending(p)) {
                autoRoll(p, 20L, patience - 20);
                return;
            }
            String removed = plugin.powers().removedPower(p);
            if (removed != null) {
                p.sendMessage(Text.msg("Your power, " + removed + ", isn't in MythicPowers anymore. You get a new one for free, and you keep "
                        + "all your kills!", NamedTextColor.GOLD));
            }
            start(p);
        }, Math.max(1, delayTicks));
    }

    void finished(Player p) {
        sessions.remove(p.getUniqueId());
    }

    public void onQuit(Player p) {
        RollAnimation s = sessions.remove(p.getUniqueId());
        if (s != null) {
            s.stop();
            s.cleanup();
        }
        plugin.powers().setRolling(p, false);
    }

    public void shutdown() {
        for (RollAnimation s : new ArrayList<>(sessions.values())) {
            s.stop();
            s.cleanup();
            plugin.powers().setRolling(s.player(), false);
        }
        sessions.clear();
    }
}
