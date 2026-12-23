package com.mythicpowers.combat;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /power trust: every player's own list of players their abilities leave alone. A trusted player gets no damage, no
 * effects, no pulls and no knockback from that player's abilities, and neither do their tamed pets (Combat.canHit).
 * It works one way: trusting someone doesn't make them trust you back.
 *
 * Saved on the player who trusts (their player data, like their keybinds), so it stays when they log out, and kept in
 * memory while they are online.
 */
public final class Trust {

    private final MythicPowers plugin;
    private final NamespacedKey key;
    /** Online players' lists, read from their player data the first time they are needed. */
    private final Map<UUID, Set<UUID>> cache = new HashMap<>();

    public Trust(MythicPowers plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "trusted");
    }

    /** trust.enabled: players may trust each other. Off = abilities hit everyone, trusted or not. */
    public boolean enabled() {
        return plugin.getConfig().getBoolean("trust.enabled", true);
    }

    /** trust.max-trusted: the most players one player may trust. 0 = no limit. */
    public int max() {
        return Math.max(0, plugin.getConfig().getInt("trust.max-trusted", 0));
    }

    /** True if this caster's abilities must leave this player (or a pet of theirs) alone. */
    public boolean trusts(Player caster, UUID other) {
        return enabled() && set(caster).contains(other);
    }

    /** Everyone this player trusts, in the order they trusted them. */
    public List<UUID> trusted(Player p) {
        return new ArrayList<>(set(p));
    }

    /** When a player leaves: their list is read from their player data again next time. */
    public void forget(UUID id) {
        cache.remove(id);
    }

    private Set<UUID> set(Player p) {
        return cache.computeIfAbsent(p.getUniqueId(), id -> load(p));
    }

    private Set<UUID> load(Player p) {
        Set<UUID> out = new LinkedHashSet<>();
        String raw = p.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) return out;
        for (String part : raw.split(",")) {
            try {
                out.add(UUID.fromString(part.trim()));
            } catch (IllegalArgumentException ignored) {
                // a broken entry is skipped
            }
        }
        return out;
    }

    private void save(Player p, Set<UUID> set) {
        if (set.isEmpty()) {
            p.getPersistentDataContainer().remove(key);
            return;
        }
        StringBuilder b = new StringBuilder();
        for (UUID id : set) {
            if (b.length() > 0) b.append(',');
            b.append(id);
        }
        p.getPersistentDataContainer().set(key, PersistentDataType.STRING, b.toString());
    }

    // ------------------------------------------------------------------ trusting (the command and the menu)

    /** The player with this name: online, or someone who has played here before. Null if nobody has that name. */
    public static OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    /** A player's name for messages and menus, also while they are offline. */
    public static String name(UUID id) {
        Player online = Bukkit.getPlayer(id);
        if (online != null) return online.getName();
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name != null ? name : id.toString().substring(0, 8);
    }

    /** Trusts a player, and tells both of them. True if they are trusted now and weren't before. */
    public boolean trust(Player p, OfflinePlayer target) {
        if (!enabled()) {
            p.sendMessage(Text.msg("Trusting players is turned off on this server.", NamedTextColor.RED));
            return false;
        }
        UUID id = target.getUniqueId();
        String name = target.getName() != null ? target.getName() : name(id);
        if (id.equals(p.getUniqueId())) {
            p.sendMessage(Text.msg("You can't trust yourself: your abilities never hit you anyway.", NamedTextColor.RED));
            return false;
        }
        Set<UUID> set = set(p);
        if (set.contains(id)) {
            p.sendMessage(Text.msg(name + " is already trusted: your abilities don't hurt them.", NamedTextColor.YELLOW));
            return false;
        }
        int max = max();
        if (max > 0 && set.size() >= max) {
            p.sendMessage(Text.msg("You can trust at most " + max + " players. Stop trusting someone first: /power untrust <name>",
                    NamedTextColor.RED));
            return false;
        }
        set.add(id);
        save(p, set);
        p.sendMessage(Text.msg(Component.text("✔ You trust ", NamedTextColor.GREEN)
                .append(Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" now: your abilities won't hurt them.", NamedTextColor.GREEN))));
        Sounds.playTo(p, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);

        Player other = target.getPlayer();
        if (other != null) {
            Component msg = Component.text(p.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)
                    .append(Component.text(" trusts you: their abilities won't hurt you.", NamedTextColor.GREEN));
            if (!set(other).contains(p.getUniqueId())) {
                msg = msg.append(Component.text(" "))
                        .append(Component.text("[Trust them back]", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true)
                                .clickEvent(ClickEvent.runCommand("/power trust " + p.getName()))
                                .hoverEvent(HoverEvent.showText(Component.text("Click so your abilities won't hurt "
                                        + p.getName() + " either", NamedTextColor.YELLOW))));
            }
            other.sendMessage(Text.msg(msg));
        }
        return true;
    }

    /** Stops trusting a player, and tells both of them. True if they were trusted. */
    public boolean untrust(Player p, UUID id) {
        Set<UUID> set = set(p);
        String name = name(id);
        if (!set.remove(id)) {
            p.sendMessage(Text.msg("You don't trust " + name + ".", NamedTextColor.YELLOW));
            return false;
        }
        save(p, set);
        p.sendMessage(Text.msg(Component.text("You don't trust ", NamedTextColor.GRAY)
                .append(Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" anymore: your abilities can hurt them again.", NamedTextColor.GRAY))));
        Player other = Bukkit.getPlayer(id);
        if (other != null) {
            other.sendMessage(Text.msg(Component.text(p.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)
                    .append(Component.text(" doesn't trust you anymore: their abilities can hurt you again.", NamedTextColor.GOLD))));
        }
        return true;
    }
}
