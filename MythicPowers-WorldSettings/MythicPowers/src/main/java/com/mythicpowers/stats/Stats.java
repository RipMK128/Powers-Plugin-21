package com.mythicpowers.stats;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Level;

/**
 * What every player has done (2.0.0): kills, kill streaks, damage, and how well they have mastered each power.
 * /power stats and /power top show it. Saved in stats.yml next to config.yml (not in the players' own data, so the
 * leaderboards know players who are offline too).
 * <p>
 * Mastery is only for show: it never makes an ability stronger.
 */
public final class Stats implements Listener {

    /** The leaderboards (/power top). */
    public enum Kind {
        KILLS("Kills", "player kills"),
        STREAK("Kill streaks", "kills in a row"),
        DAMAGE("Damage", "hearts of damage to players");

        private final String label;
        private final String unit;

        Kind(String label, String unit) {
            this.label = label;
            this.unit = unit;
        }

        public String label() { return label; }

        /** What is counted, like "player kills". */
        public String unit() { return unit; }

        /** A board by the word someone typed (kills, streak, damage...), or null. */
        public static Kind of(String word) {
            for (Kind k : values()) {
                if (k.name().equalsIgnoreCase(word) || k.label.equalsIgnoreCase(word)) return k;
            }
            return null;
        }
    }

    /** One line of a leaderboard. */
    public record Row(String name, double value) {}

    /** Everything kept about one player. */
    private static final class Entry {
        String name = "?";
        int kills;
        int deaths;
        int streak;
        int bestStreak;
        /** How often they ascended, from 2.0.0 to 2.4.0. Nothing counts or shows it anymore: it only stays in the file. */
        int ascensions;
        /** Hearts of damage done to players with abilities. */
        double damage;
        /** Experience with each power they have played. */
        final Map<Power, Double> mastery = new EnumMap<>(Power.class);
        /** The same for powers that were taken out of the plugin (2.9.0): nothing shows it, but it stays in the file. */
        final Map<String, Double> gone = new TreeMap<>();

        Entry copy() {
            Entry e = new Entry();
            e.name = name;
            e.kills = kills;
            e.deaths = deaths;
            e.streak = streak;
            e.bestStreak = bestStreak;
            e.ascensions = ascensions;
            e.damage = damage;
            e.mastery.putAll(mastery);
            e.gone.putAll(gone);
            return e;
        }

        /** True for someone who only ever joined: not worth a place in the file. */
        boolean empty() {
            return kills == 0 && deaths == 0 && bestStreak == 0 && ascensions == 0 && damage < 0.05 && mastery.isEmpty() && gone.isEmpty();
        }

        double value(Kind kind) {
            return switch (kind) {
                case KILLS -> kills;
                case STREAK -> bestStreak;
                case DAMAGE -> Math.round(damage);
            };
        }
    }

    public static final int MAX_LEVEL = 10;
    private static final String[] ROMAN = {"0", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    /** Ticks between two saves of stats.yml (5 minutes). */
    private static final long SAVE_EVERY = 6000L;

    private final MythicPowers plugin;
    private final File file;
    private final Map<UUID, Entry> all = new HashMap<>();
    /** Something changed since the last save. */
    private volatile boolean dirty;
    /** Every picture of the statistics gets a number, so an older one never overwrites a newer one in the file. */
    private long pictures;
    private long written;
    private final Object fileLock = new Object();

    public Stats(MythicPowers plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, SAVE_EVERY, SAVE_EVERY);
    }

    // ------------------------------------------------------------------ what happens in the game

    private Entry entry(Player p) {
        Entry e = all.computeIfAbsent(p.getUniqueId(), k -> new Entry());
        e.name = p.getName();
        return e;
    }

    /** The kills are the same number the player sees everywhere else (PowerManager.kills), so they are copied from there. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Entry s = entry(p);
        int kills = plugin.powers().kills(p);
        if (s.kills != kills) {
            s.kills = kills;
            dirty = true;
        }
    }

    /** An ability of this power did this much damage (HP) to a player. */
    public void damage(Player from, Power power, double hp) {
        if (hp <= 0) return;
        Entry e = entry(from);
        double hearts = hp / 2.0;
        e.damage += hearts;
        dirty = true;
        learn(from, e, power, hearts * num("mastery.xp-per-heart", 1));
    }

    /** A kill that counted (not the same victim again too soon, see PowerManager.tryCountKill). */
    public void kill(Player killer, Power power) {
        Entry e = entry(killer);
        e.kills = plugin.powers().kills(killer);
        e.streak++;
        e.bestStreak = Math.max(e.bestStreak, e.streak);
        dirty = true;
        learn(killer, e, power, num("mastery.xp-per-kill", 10));
        if (streaksOn() && announced(e.streak)) announce(killer, e.streak);
    }

    /** A player died: their streak is over, and everyone hears who ended a long one. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent ev) {
        Player victim = ev.getEntity();
        if (!plugin.powers().worldEnabled(victim.getWorld())) return;
        Entry e = entry(victim);
        int streak = e.streak;
        e.deaths++;
        e.streak = 0;
        e.kills = plugin.powers().kills(victim);
        dirty = true;
        if (!streaksOn() || streak < 3) return;
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        tell(Component.text("☠ ", NamedTextColor.DARK_RED)
                .append(Component.text(killer.getName(), NamedTextColor.WHITE))
                .append(Component.text(" ended ", NamedTextColor.GRAY))
                .append(Component.text(victim.getName(), NamedTextColor.WHITE))
                .append(Component.text("'s streak of " + streak + " kills.", NamedTextColor.GRAY)));
    }

    // ------------------------------------------------------------------ streaks

    private double num(String path, double def) {
        return Math.max(0, plugin.getConfig().getDouble(path, def));
    }

    private boolean streaksOn() {
        return plugin.getConfig().getBoolean("streaks.enabled", true);
    }

    /** Streaks worth telling everyone about: 3, then every 5 (5, 10, 15...). */
    private static boolean announced(int streak) {
        return streak == 3 || (streak >= 5 && streak % 5 == 0);
    }

    private void announce(Player killer, int streak) {
        tell(Component.text("☠ ", NamedTextColor.DARK_RED)
                .append(Component.text(killer.getName(), NamedTextColor.WHITE))
                .append(Component.text(" has killed ", NamedTextColor.GRAY))
                .append(Component.text(streak + " players in a row", NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                .append(Component.text(".", NamedTextColor.GRAY)));
        Sounds.play(killer.getLocation(), Sound.ENTITY_RAVAGER_ROAR, SoundCategory.PLAYERS, 1.1f, 0.6f);
    }

    /** A chat line for everyone (streaks.announce). */
    private void tell(Component line) {
        if (!plugin.getConfig().getBoolean("streaks.announce", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(Text.msg(line));
    }

    // ------------------------------------------------------------------ mastery

    public boolean masteryOn() {
        return plugin.getConfig().getBoolean("mastery.enabled", true);
    }

    /** All the experience a level takes: 40 for the first, 80 more for the second, 120 more for the third... */
    private double xpFor(int level) {
        return Math.max(1, plugin.getConfig().getDouble("mastery.xp-per-level", 40)) * level * (level + 1) / 2.0;
    }

    private int level(double xp) {
        int level = 0;
        while (level < MAX_LEVEL && xp >= xpFor(level + 1)) level++;
        return level;
    }

    /** "IV" (or "0"). */
    public static String roman(int level) {
        return ROMAN[Math.max(0, Math.min(MAX_LEVEL, level))];
    }

    /** How far this player is from their next level with a power, 0 to 1 (1 at the last level). */
    public double masteryProgress(Player p, Power power) {
        Entry e = all.get(p.getUniqueId());
        double xp = e == null ? 0 : e.mastery.getOrDefault(power, 0.0);
        int level = level(xp);
        if (level >= MAX_LEVEL) return 1;
        double from = xpFor(level);
        return Math.max(0, Math.min(1, (xp - from) / Math.max(1, xpFor(level + 1) - from)));
    }

    private void learn(Player p, Entry e, Power power, double xp) {
        if (power == null || xp <= 0 || !masteryOn()) return;
        double before = e.mastery.getOrDefault(power, 0.0);
        e.mastery.put(power, before + xp);
        int level = level(before + xp);
        if (level <= level(before)) return;
        Theme t = power.theme();
        p.sendMessage(Text.msg(Component.text("Your mastery of ", NamedTextColor.GRAY)
                .append(power.title())
                .append(Component.text(" is now ", NamedTextColor.GRAY))
                .append(Component.text(roman(level), t.text()).decoration(TextDecoration.BOLD, true))
                .append(Component.text(".", NamedTextColor.GRAY))));
        Location at = p.getLocation();
        Sounds.playTo(p, at, Sound.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 0.9f, 0.9f);
        plugin.displays().shockwave(at.clone().add(0, 0.3, 0), t, 0.4, 2.6, 14, 9, 0.2f);
    }

    // ------------------------------------------------------------------ showing it

    /** How many players in a row this player has killed since they last died (0 while kill streaks are off). */
    public int streak(Player p) {
        Entry e = all.get(p.getUniqueId());
        return e == null || !streaksOn() ? 0 : e.streak;
    }

    /** What a player who is online did, one line each. */
    public List<Component> lines(Player p) {
        return lines(entry(p));
    }

    /** A player's name the way they write it, or the word itself if nobody with that name has statistics. */
    public String nameOf(String word) {
        for (Entry e : all.values()) {
            if (e.name.equalsIgnoreCase(word)) return e.name;
        }
        return word;
    }

    /** The same for anyone who ever played here, by name; null if nobody with that name has statistics. */
    public List<Component> lines(String name) {
        for (Entry e : all.values()) {
            if (e.name.equalsIgnoreCase(name)) return lines(e);
        }
        return null;
    }

    private List<Component> lines(Entry e) {
        List<Component> out = new ArrayList<>();
        double ratio = e.kills / (double) Math.max(1, e.deaths);
        out.add(line("Player kills", e.kills + " (" + e.deaths + (e.deaths == 1 ? " death, " : " deaths, ")
                + Text.num(Math.round(ratio * 10) / 10.0) + " per death)"));
        if (streaksOn()) out.add(line("Kill streak", e.streak + " (best " + e.bestStreak + ")"));
        out.add(line("Damage to players", Text.num(Math.round(e.damage)) + " hearts"));
        if (masteryOn() && !e.mastery.isEmpty()) {
            List<Map.Entry<Power, Double>> best = new ArrayList<>(e.mastery.entrySet());
            best.sort(Map.Entry.<Power, Double>comparingByValue().reversed());
            for (Map.Entry<Power, Double> m : best.subList(0, Math.min(3, best.size()))) {
                int level = level(m.getValue());
                Component next = level >= MAX_LEVEL ? Component.text(" (mastered)", NamedTextColor.GOLD)
                        : Component.text(" (" + (int) (double) m.getValue() + "/" + (int) xpFor(level + 1) + ")", NamedTextColor.DARK_GRAY);
                out.add(Component.text("Mastery of ", NamedTextColor.GRAY)
                        .append(Component.text(m.getKey().displayName(), m.getKey().theme().text()))
                        .append(Component.text(": ", NamedTextColor.GRAY))
                        .append(Component.text(roman(level), NamedTextColor.WHITE))
                        .append(next));
            }
        }
        return out;
    }

    private static Component line(String what, String value) {
        return Component.text(what + ": ", NamedTextColor.GRAY).append(Component.text(value, NamedTextColor.WHITE));
    }

    /** The best players of a leaderboard, the best one first. Nobody with 0 is on it. */
    public List<Row> top(Kind kind, int count) {
        List<Row> rows = new ArrayList<>();
        for (Entry e : all.values()) {
            double v = e.value(kind);
            if (v > 0) rows.add(new Row(e.name, v));
        }
        rows.sort(Comparator.comparingDouble(Row::value).reversed().thenComparing(Row::name));
        return new ArrayList<>(rows.subList(0, Math.min(count, rows.size())));
    }

    /** The names of everyone with statistics, for tab completion. */
    public List<String> names() {
        List<String> out = new ArrayList<>();
        for (Entry e : all.values()) out.add(e.name);
        return out;
    }

    // ------------------------------------------------------------------ stats.yml

    private void load() {
        if (!file.isFile()) return;
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (IOException | InvalidConfigurationException ex) {
            // kept under another name, so the next save can't wipe what might still be saved from it
            File broken = new File(file.getParentFile(), "stats-broken-" + System.currentTimeMillis() + ".yml");
            boolean moved = file.renameTo(broken);
            plugin.getLogger().log(Level.WARNING, "stats.yml can't be read, so the statistics start from zero"
                    + (moved ? " (the old file is now " + broken.getName() + ")" : ""), ex);
            return;
        }
        ConfigurationSection players = y.getConfigurationSection("players");
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            ConfigurationSection s = players.getConfigurationSection(key);
            if (s == null) continue;
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            Entry e = new Entry();
            e.name = s.getString("name", "?");
            e.kills = s.getInt("kills");
            e.deaths = s.getInt("deaths");
            e.streak = s.getInt("streak");
            e.bestStreak = s.getInt("best-streak");
            e.ascensions = s.getInt("ascensions");
            e.damage = s.getDouble("damage");
            ConfigurationSection m = s.getConfigurationSection("mastery");
            if (m != null) {
                for (String power : m.getKeys(false)) {
                    Power known = Power.fromId(power);
                    if (known != null) e.mastery.put(known, m.getDouble(power));
                    else e.gone.put(power, m.getDouble(power));
                }
            }
            all.put(id, e);
        }
    }

    /** A picture of everything right now, so the file can be written while the game goes on. */
    private Map<UUID, Entry> picture() {
        Map<UUID, Entry> copy = new HashMap<>();
        for (Map.Entry<UUID, Entry> en : all.entrySet()) {
            if (!en.getValue().empty()) copy.put(en.getKey(), en.getValue().copy());
        }
        return copy;
    }

    /** Saves stats.yml without holding up the server (only if something changed). */
    public void save() {
        if (!dirty) return;
        dirty = false;
        Map<UUID, Entry> copy = picture();
        long number = ++pictures;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(copy, number));
    }

    /** Saves stats.yml right now: the server is stopping. */
    public void close() {
        // the last automatic save may not have reached the file yet, and the server drops it when it stops
        boolean waiting;
        synchronized (fileLock) {
            waiting = pictures > written;
        }
        if (!dirty && !waiting) return;
        dirty = false;
        write(picture(), ++pictures);
    }

    private void write(Map<UUID, Entry> copy, long number) {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Entry> en : copy.entrySet()) {
            Entry e = en.getValue();
            ConfigurationSection s = y.createSection("players." + en.getKey());
            s.set("name", e.name);
            s.set("kills", e.kills);
            s.set("deaths", e.deaths);
            s.set("streak", e.streak);
            s.set("best-streak", e.bestStreak);
            s.set("damage", Math.round(e.damage * 10) / 10.0);
            if (e.ascensions > 0) s.set("ascensions", e.ascensions);
            for (Map.Entry<Power, Double> m : e.mastery.entrySet()) {
                s.set("mastery." + m.getKey().name(), Math.round(m.getValue() * 10) / 10.0);
            }
            e.gone.forEach((power, xp) -> s.set("mastery." + power, xp));
        }
        String text = "# MythicPowers saves every player's statistics here (/power stats and /power top show them).\n"
                + "# Change nothing while the server is running: it writes this file again every few minutes.\n" + y.saveToString();
        synchronized (fileLock) {
            if (number <= written) return;
            try {
                Files.createDirectories(file.getParentFile().toPath());
                // first a file of its own, then in place of the old one: a crash halfway never leaves half a file
                Path fresh = new File(file.getParentFile(), "stats.yml.new").toPath();
                Files.writeString(fresh, text, StandardCharsets.UTF_8);
                Files.move(fresh, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                written = number;
            } catch (IOException ex) {
                dirty = true;
                plugin.getLogger().log(Level.WARNING, "stats.yml could not be saved", ex);
            }
        }
    }
}
