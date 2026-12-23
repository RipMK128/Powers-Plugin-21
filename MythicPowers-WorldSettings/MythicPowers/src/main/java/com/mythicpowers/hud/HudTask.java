package com.mythicpowers.hud;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Aura;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.gui.PowersGui;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Keys;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Runs every 2 ticks: the bar above the hotbar (TileBar, PowerBar), the news at the top (News), passives, aura orbs, ambient
 * motes, Aeon's timeline, live menu refresh.
 */
public final class HudTask extends BukkitRunnable {

    private final MythicPowers plugin;
    /** What every player's abilities are doing, for the bar above the hotbar. */
    private final Skills skills;
    private final News news;
    /** The bar each player was sent last, and the run it was sent in. */
    private final Map<UUID, Sent> sent = new HashMap<>();
    private long tick = 0;

    private record Sent(Component bar, long at) {}

    /** The game fades a line above the hotbar after 2 seconds, so one that doesn't change is sent again after this many runs. */
    private static final int AGAIN = 15;

    public HudTask(MythicPowers plugin) {
        this.plugin = plugin;
        this.skills = new Skills(plugin);
        this.news = new News(plugin);
    }

    @Override
    public void run() {
        tick++;
        skills.next(tick);
        news.next(tick);
        PowerManager pm = plugin.powers();
        // the light that floats around players (not around those who turned it off: /power particles off): every 8 ticks, every 16
        // while the server is busy, and none while it is overloaded (vfx.auto-reduce, see Displays.load)
        int load = plugin.displays().load();
        int ambientEvery = load == 0 ? 4 : 8;
        boolean ambient = load < 2 && tick % ambientEvery == 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            // 1.45.5: one player's error no longer stops the orbs, the bar and the passives of everyone after them
            try {
                tickPlayer(p, pm, ambient);
            } catch (RuntimeException ex) {
                String key = p.getUniqueId() + ":" + ex.getClass().getName() + ":" + ex.getMessage();
                if (reported.add(key)) {
                    plugin.getLogger().log(java.util.logging.Level.WARNING,
                            "The HUD/orbs ran into a problem for " + p.getName() + " (shown once; the others keep working)", ex);
                }
            }
        }
        // forget old reports now and then, so the list can't grow forever
        if (tick % 72000 == 0) reported.clear();
        if (tick % 600 == 0) sent.values().removeIf(s -> tick - s.at() > 600);
    }

    // ------------------------------------------------------------------ for the rest of the plugin (2.7.0)

    /**
     * A key was pressed, but its ability can't be cast: its place on the player's bar turns red and shakes, with a few words next
     * to the bar. The rest of it stays (until 2.6.0 the words took the place of the whole bar).
     * @param note at most about 25 letters ("" = none)
     * @return false if the player doesn't see the bar right now: then it has to be said another way
     */
    public boolean deny(Player p, int slot, String note) {
        if (!sees(p)) return false;
        skills.deny(p, slot, note);
        return true;
    }

    /** An ability in this slot hurt somebody: the bar counts it next to the ability's name (2.8.0). */
    public void dealt(Player p, int slot, double damage) {
        skills.dealt(p, slot, damage);
    }

    /** Low health: the bar glows red for this many ticks. @return false if the player doesn't see the bar right now */
    public boolean alarm(Player p, int ticks) {
        if (!sees(p)) return false;
        skills.alarm(p, ticks);
        return true;
    }

    /** True if the bar shows this player that they are silenced. */
    public boolean showsSilence(Player p) {
        return sees(p);
    }

    /**
     * Something a player should know, at the top of their screen for a few seconds (News).
     * @param share how full its bar is, 0 to 1, or below 0 for one that drains until it goes
     */
    public void news(Player p, Component text, TextColor colour, int ticks, double share) {
        news.show(p, text, colour, ticks, share);
    }

    /** True if this player looks at the bar right now, in one of the styles that react to keys. */
    private boolean sees(Player p) {
        PowerManager pm = plugin.powers();
        return pm.has(p) && !pm.isRolling(p) && pm.worldEnabled(p.getWorld()) && pm.hudEnabled(p) && pm.activeFlash(p) == null
                && p.getGameMode() != GameMode.SPECTATOR && !style().equals("classic");
    }

    /** The plugin stops. */
    public void clear() {
        news.clear();
    }

    /** Problems already written to the log (player, error and message), so one problem isn't logged 10 times a second. */
    private final java.util.Set<String> reported = new java.util.HashSet<>();

    /** One player's part of the tick: their orbs, the bar above the hotbar, passives, ambient light and open menu. */
    private void tickPlayer(Player p, PowerManager pm, boolean ambient) {
        {
            Power power = pm.get(p);
            if (power == null || pm.isRolling(p)) {
                plugin.aura().remove(p);
                return;
            }
            // powers are off in this world (/power settings): no orbs, no HUD, no passives, no effects
            if (!pm.worldEnabled(p.getWorld())) {
                plugin.aura().remove(p);
                return;
            }
            // checked once per player here (it looks at every other player), not once for the orbs and again for the sparks
            boolean vanished = plugin.aura().vanished(p);
            plugin.aura().tick(p, power, tick, vanished);

            sendBar(p, pm, power);
            if (tick % 2 == 0) pm.recordHistory(p, power);
            if (tick % 20 == 0) pm.refreshPassive(p);
            if (ambient && !vanished && pm.particles(p)) ambient(p, power);
            if (tick % 5 == 0) {
                InventoryHolder h = p.getOpenInventory().getTopInventory().getHolder(false);
                if (h instanceof PowersGui.Holder gh && gh.view() == PowersGui.View.MAIN) {
                    try (Clients.View v = Clients.view(p)) {
                        plugin.gui().refresh(p, gh);
                    }
                }
            }
        }
    }

    /** hud.style in config.yml. */
    private String style() {
        return plugin.getConfig().getString("hud.style", "tiles").trim().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * The bar above the hotbar, in the style config.yml picks (hud.style): tiles is the skill bar of 2.7.0 (for players whose game
     * can't show it, compact), compact and full are the text of 1.38.0, classic the plain text from before.
     * 2.7.0: it is only sent when it changed, or before it fades. So what Minecraft itself writes there ("You may not rest now")
     * can be read for a moment, and a player who stands around costs nothing.
     */
    private void sendBar(Player p, PowerManager pm, Power power) {
        Component flash = pm.activeFlash(p);
        if (flash != null) {
            if (tick % 2 == 0) send(p, flash);
            return;
        }
        if (!pm.hudEnabled(p) || p.getGameMode() == GameMode.SPECTATOR) return;
        String style = style();
        boolean tiles = !style.equals("classic") && !style.equals("compact") && !style.equals("full") && plugin.sounds().skillBar(p);
        // (the text bar moves every 4 ticks)
        if (!tiles && tick % 2 != 0) return;
        Skills.Picture pic = skills.look(p, power);
        if (tiles) {
            send(p, TileBar.render(pic, tick, pm.hudKeys(p), Clients.shortKeys(p)));
            return;
        }
        // made for the player's own game (1.42.0): Bedrock gets words for keys, and players without the pack symbols
        try (Clients.View v = Clients.view(p)) {
            send(p, style.equals("classic") ? classicBar(p, power) : PowerBar.render(pic, tick, style.equals("full")));
        }
    }

    private void send(Player p, Component bar) {
        Sent last = sent.get(p.getUniqueId());
        if (last != null && tick - last.at() < AGAIN && last.bar().equals(bar)) return;
        sent.put(p.getUniqueId(), new Sent(bar, tick));
        p.sendActionBar(bar);
    }

    /** The plain text bar from before 1.38.0 (hud.style: classic), with the player's own keys: [orb] ⇧F✔  ⇧F² 4.2s  ⇧F³ ⛓3/20 */
    private Component classicBar(Player p, Power power) {
        PowerManager pm = plugin.powers();
        Theme t = power.theme();
        TextComponent.Builder b = Component.text();
        b.append(Heads.icon(power));
        double sil = pm.silenceRemaining(p);
        if (sil > 0) {
            b.append(Component.text(" ⛔ " + Text.seconds(sil), NamedTextColor.RED));
            return b.build();
        }
        int kills = pm.kills(p);
        Combo[] keys = pm.combos(p, power);
        for (int slot = 1; slot <= power.abilityCount(); slot++) {
            Combo key = keys[slot - 1];
            b.append(Component.text(slot == 1 ? " " : "  "));
            int need = pm.requiredKills(power, slot);
            if (kills < need) {
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text("⛓" + kills + "/" + need, NamedTextColor.DARK_GRAY));
                continue;
            }
            if (!pm.abilityEnabled(power, slot)) {
                b.append(Keys.shortCombo(key, NamedTextColor.DARK_GRAY));
                b.append(Component.text("✖", NamedTextColor.DARK_RED));
                continue;
            }
            double rem = pm.remaining(p, slot);
            if (rem <= 0) {
                b.append(Keys.shortCombo(key, t.text()).decoration(TextDecoration.BOLD, true));
                b.append(Component.text("✔", NamedTextColor.GREEN));
            } else {
                b.append(Keys.shortCombo(key, NamedTextColor.GRAY));
                b.append(Component.text(Text.seconds(rem), NamedTextColor.RED));
            }
        }
        return b.build();
    }

    /** Light around a player who does nothing (PowerManager.particles). It has nothing to do with what their abilities look like. */
    private void ambient(Player p, Power power) {
        if (p.getGameMode() == GameMode.SPECTATOR || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) return;
        Theme t = power.theme();
        double a = tick * 0.25;
        Location base = p.getLocation();
        Location orb = plugin.aura().orbAt(p);
        if (orb != null) {
            // 2.2.0: specks of light come off the orb at their side
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Fx.dust(orb.clone().add(r.nextDouble(-0.25, 0.25), r.nextDouble(-0.3, 0.3), r.nextDouble(-0.25, 0.25)), t.primary(), 0.6f);
            Fx.dust(orb.clone().add(r.nextDouble(-0.25, 0.25), r.nextDouble(-0.3, 0.3), r.nextDouble(-0.25, 0.25)), t.secondary(), 0.5f);
        } else if (!plugin.aura().beside()) {
            // orbs that circle the player (vfx.aura-orb-style: circle): two specks of light circle along
            double y = 0.9 + Math.sin(tick * 0.08) * 0.35;
            Fx.dust(base.clone().add(Math.cos(a) * 0.75, y, Math.sin(a) * 0.75), t.primary(), 0.8f);
            Fx.dust(base.clone().add(Math.cos(a + Math.PI) * 0.75, 1.8 - y, Math.sin(a + Math.PI) * 0.75), t.secondary(), 0.7f);
        }
        if (plugin.powers().fx(power) >= 1.8) {
            // from an effect intensity of 1.8 up (Void, Eclipse and Starfall, or every power if vfx.intensity is raised to 2)
            // a faint ring of the power's colour trails at their feet
            Fx.ring(base.clone().add(0, 0.1, 0), Fx.up(), 0.9, 10, -a, t.accent(), 0.6f);
        }
        // called every 4 runs (8 ticks): a spark every 16 ticks
        if (tick % 8 == 0 && plugin.getConfig().getBoolean("vfx.ambient-sparks", true)) {
            // a spark of the power's colour drifts up around the player
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Location from = base.clone().add(r.nextDouble(-0.6, 0.6), r.nextDouble(0.1, 1.6), r.nextDouble(-0.6, 0.6));
            plugin.displays().spark(from, from.clone().add(0, 0.9, 0), r.nextBoolean() ? t.primary() : t.accent(), 210, 0.12f, 12);
        }
        if (power == Power.STARFALL && tick % 12 == 0) {
            // StrikeDown crackles with little bolts of lightning all the time
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Location from = base.clone().add(r.nextDouble(-1.4, 1.4), 2.6, r.nextDouble(-1.4, 1.4));
            Location to = base.clone().add(r.nextDouble(-0.7, 0.7), 0.3, r.nextDouble(-0.7, 0.7));
            Fx.bolt(from, to, r.nextBoolean() ? t.accent() : t.primary(), 0.7f, 0.25);
        }
        if (power == Power.EREBUS) {
            // Void: a tilted ring of light turns around you, shards of nothing fall around you,
            // dark lightning crackles all the time and a rift of darkness follows your feet
            java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
            Fx.ring(base.clone().add(0, 1.1, 0), new org.bukkit.util.Vector(Math.sin(a * 0.3) * 0.45, 1, Math.cos(a * 0.3) * 0.45),
                    1.3, 16, a * 1.5, t.accent(), 0.8f);
            Location top = base.clone().add(r.nextDouble(-1.3, 1.3), 2.9, r.nextDouble(-1.3, 1.3));
            plugin.displays().spark(top, top.clone().add(0, -2.7, 0), r.nextBoolean() ? t.primary() : t.secondary(), 225, 0.15f, 12);
            if (tick % 8 == 0) {
                Location from = base.clone().add(0, 2.75, 0);
                Location to = base.clone().add(r.nextDouble(-1.6, 1.6), 0.2, r.nextDouble(-1.6, 1.6));
                Fx.bolt(from, to, r.nextBoolean() ? t.accent() : t.primary(), 0.7f, 0.3);
            }
            if (tick % 12 == 0 && !base.clone().add(0, -0.2, 0).getBlock().isPassable()) {
                plugin.displays().floor(base.clone().add(0, 0.05, 0), t.secondary(), 200, 2.2f, 14);
            }
        }
    }
}
