package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Keys;
import org.bukkit.Color;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** The big "you awakened X" moment after a spin, plus the info card used by /power info. */
public final class Reveal {

    private Reveal() {}

    public static void play(MythicPowers plugin, Player p, Power power, boolean announce) {
        Theme t = power.theme();
        plugin.powers().refreshPassive(p);

        p.showTitle(Title.title(
                Component.text(power.glyph() + " " + power.displayName().toUpperCase() + " " + power.glyph(), t.text())
                        .decoration(TextDecoration.BOLD, true),
                power.rarity().display(),
                Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(3000), Duration.ofMillis(1000))));

        // made for the player's own game (1.42.0: key names on Bedrock, the power's symbol for players without the pack)
        try (Clients.View v = Clients.view(p)) {
            for (Component line : card(p, power)) p.sendMessage(line);
        }

        Location loc = p.getLocation();
        Sounds.play(loc, t.cast(), SoundCategory.PLAYERS, 1.5f, 0.8f);
        Sounds.play(loc, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 1.2f, 0.7f);
        Sounds.play(loc, Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1.2f, 1.2f);

        plugin.displays().runeCircle(loc.clone().add(0, 0.4, 0), t, 2.2, 8, 70, 1.6f, 0);
        plugin.displays().shockwave(loc.clone().add(0, 1, 0), t, 0.4, 4.5, 24, 10, 0.3f);
        plugin.displays().pillar(loc, t.primary(), 120, 1.8f, 20f, 4, 30);
        plugin.displays().pillar(loc, t.accent(), 240, 0.5f, 22f, 3, 28);
        plugin.displays().floor(loc.clone().add(0, 0.04, 0), t.secondary(), 80, 5f, 50);
        plugin.displays().flash(loc.clone().add(0, 1, 0), org.bukkit.Color.WHITE, 3f, 8);
        Fx.expandingRing(plugin, loc.clone().add(0, 0.1, 0), 4.5, 10, t.primary(), t.secondary());

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (tick > 40 || !p.isOnline()) {
                    cancel();
                    return;
                }
                Location base = p.getLocation();
                Fx.column(base, 3.2, 0.9 - tick * 0.012, tick * 0.35, t.primary(), t.accent(), 1.1f);
                if (tick % 5 == 0) Fx.ring(base.clone().add(0, 0.1, 0), Fx.up(), 1.6, 24, tick * 0.2, t.secondary(), 1.2f);
                if (tick == 20) Fx.sphere(base.clone().add(0, 1, 0), 1.8, 80, t.primary(), 1.4f);
            }
        }.runTaskTimer(plugin, 1L, 1L);

        if (power.rarity() == Rarity.SECRET) {
            // the rarest rolls in the game: the whole server finds out, whatever roll.announce-rarities says
            plugin.displays().shockwave(loc.clone().add(0, 1, 0), t, 0.4, 9, 48, 14, 0.45f);
            plugin.displays().pillar(loc, t.primary(), 110, 4f, 60f, 4, 60);
            plugin.displays().pillar(loc, Color.WHITE, 245, 1f, 64f, 3, 55);
            plugin.displays().burst(loc.clone().add(0, 1.5, 0), t, 40, 5, 18);
            plugin.displays().runeCircle(loc.clone().add(0, 0.4, 0), t, 4.5, 12, 100, 2.4f, 0);
            if (announce) {
                Title everyone = Title.title(
                        Component.text(power.glyph() + " " + Rarity.SECRET.label() + " HAS AWAKENED " + power.glyph(), t.text())
                                .decoration(TextDecoration.BOLD, true),
                        Component.text(p.getName() + " rolled " + power.displayName() + ", the rarest power in existence", NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(4000), Duration.ofMillis(1200)));
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (other.equals(p)) continue;
                    other.showTitle(everyone);
                    Sounds.playTo(other, Sound.ENTITY_WITHER_SPAWN, 0.5f, 0.6f);
                }
            }
        }

        if (announce) {
            List<String> rarities = plugin.getConfig().getStringList("roll.announce-rarities");
            boolean listed = rarities.stream().anyMatch(r -> Rarity.fromName(r) == power.rarity());
            if (listed || power.rarity() == Rarity.SECRET) {
                Bukkit.broadcast(Text.prefix()
                        .append(Component.text(p.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                        .append(Component.text(" has awakened the ", NamedTextColor.GRAY))
                        .append(Component.text(power.rarity().label().toUpperCase(), power.rarity().color()).decoration(TextDecoration.BOLD, true))
                        .append(Component.text(" power of ", NamedTextColor.GRAY))
                        .append(power.title())
                        .append(Component.text("!", NamedTextColor.GRAY)));
            }
        }

        // 2.3.0: and the power says what it thinks of its new player
        plugin.firstWords().meet(p, power);
    }

    /** The power in chat, with the viewer's own keys (null = the server's keys). */
    public static List<Component> card(Player viewer, Power power) {
        Theme t = power.theme();
        List<Component> out = new ArrayList<>();
        Component bar = Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", t.text()).decoration(TextDecoration.STRIKETHROUGH, false);
        out.add(bar);
        out.add(Component.text("  ").append(Heads.icon(power)).append(Component.text(" "))
                .append(power.title()).append(Component.text("  ")).append(power.rarity().display()));
        out.add(Component.text("  " + power.lore(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
        out.add(Component.empty());
        MythicPowers plugin = MythicPowers.getPlugin(MythicPowers.class);
        for (int slot = 1; slot <= power.abilityCount(); slot++) {
            boolean ult = Power.isUltimateSlot(slot);
            int need = plugin.powers().requiredKills(power, slot);
            Component key = Keys.combo(plugin.powers().combo(viewer, power, slot), NamedTextColor.YELLOW);
            AbilitySpec a = plugin.powers().spec(power, slot);
            Component name = Component.text((ult ? "✦ " : "• ") + a.name(), t.text())
                    .decoration(TextDecoration.BOLD, ult)
                    .hoverEvent(HoverEvent.showText(Component.text(a.description(), NamedTextColor.GRAY)));
            Component line = Component.text("  ").append(key)
                    .append(Component.text(" "))
                    .append(name)
                    .append(Component.text("  " + Text.hearts(a.damage())
                            + (a.hasFinale() ? " (last blow " + Text.hearts(a.finaleDamage()) + ")" : "") + " · "
                            + plugin.powers().cooldownText(power, slot), NamedTextColor.GRAY));
            if (need > 0) line = line.append(Component.text("  ⛓ " + need + " kills", NamedTextColor.DARK_GRAY));
            out.add(line);
        }
        double perCast = plugin.powers().maxPerCast();
        if (perCast > 0) {
            out.add(Component.text("  ✋ One cast never takes more than " + Text.hearts(perCast * 2) + " from a player",
                    NamedTextColor.DARK_GRAY));
        }
        // (a passive that does nothing on this server, like one that only gave potion effects, isn't shown)
        if (plugin.powers().hasPassive(power)) {
            out.add(Component.text("  Passive: ", NamedTextColor.DARK_GRAY)
                    .append(Component.text(power.passive().name(), t.text()))
                    .append(Component.text(" — " + plugin.powers().passiveDescription(power), NamedTextColor.GRAY)));
        }
        out.add(Component.empty());
        out.add(Component.text("  ▶ Click here or type /powers to open your power menu", NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand("/power")));
        if (viewer != null && plugin.getConfig().getBoolean("controls.swap-hands", true) && plugin.powers().customKeys()) {
            out.add(Component.text("  ⌨ Click here or type /power keybinds to change your keys", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/power keybinds"))
                    .hoverEvent(HoverEvent.showText(Keys.choicesHover())));
        }
        out.add(bar);
        return out;
    }
}
