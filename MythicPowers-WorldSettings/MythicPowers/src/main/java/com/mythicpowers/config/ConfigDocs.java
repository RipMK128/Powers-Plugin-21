package com.mythicpowers.config;

import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Status;
import com.mythicpowers.util.Text;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * What every per-power setting means. config.yml gets these as comments above every power and ability (and at the end
 * of every ability line), rebuilt each time the file loads so they always match the numbers in it; /power config shows
 * the same explanations. Only comments are written here: no number is ever changed.
 */
public final class ConfigDocs {

    private ConfigDocs() {}

    /** Comment lines are wrapped to about this many characters. */
    private static final int WIDTH = 100;

    private static final String RULE = "=".repeat(98);

    // =====================================================================================
    //                                    ROLL CHANCES
    // =====================================================================================

    /** A power's roll weight straight from the config (the same rule as PowerManager.weight). */
    public static double weight(Configuration cfg, Power power) {
        return PowerManager.weight(cfg, power);
    }

    /** "1.0% (about 1 in 100)", or "never (it can't be rolled)". The same odds as PowerManager.chance. */
    public static String chance(Configuration cfg, Power power) {
        double c = PowerManager.chance(cfg, power);
        if (c <= 0) return "never (it can't be rolled)";
        double pct = c * 100.0;
        return String.format(Locale.US, pct < 0.1 ? "%.3f%%" : "%.1f%%", pct)
                + " (about 1 in " + String.format(Locale.US, "%,d", Math.max(1, Math.round(1 / c))) + ")";
    }

    // =====================================================================================
    //                              COMMENTS IN config.yml
    // =====================================================================================

    /**
     * Copies every default value that isn't in the file yet into it. Bukkit only keeps comments for settings that are
     * really in the file, so this makes the comments below stick on the very first start too.
     */
    public static void materialize(FileConfiguration cfg) {
        Configuration defaults = cfg.getDefaults();
        if (defaults == null) return;
        for (String path : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(path) || cfg.contains(path, true)) continue;
            Object value = defaults.get(path);
            cfg.set(path, value instanceof List<?> list ? new ArrayList<>(list) : value);
        }
    }

    /**
     * Puts the sections of config.yml in the order of the plugin's own config.yml: plugin: first, then roll:,
     * rarity-weights:, unlock: and so on, with powers: last. Bukkit writes a section that an update brings
     * (plugin: in 1.30.0) at the very end of an existing file, under every power; this moves each one
     * to where a new config.yml has it, so the list at the top of the file matches. Every value and every comment stays
     * as it is, and sections the plugin doesn't know keep their place at the end. Used once (1.30.0, see applyDefaults).
     */
    public static void sortSections(FileConfiguration cfg) {
        sort(cfg, cfg, cfg.getDefaults(), true);
    }

    /**
     * Puts the settings of one section in the order of the config.yml in the jar (2.8.0): a new setting is written at the end of
     * its section, far away from the ones it belongs to. Values and explanations stay as they are.
     */
    public static void sortKeys(FileConfiguration cfg, String section) {
        Configuration def = cfg.getDefaults();
        if (def == null) return;
        sort(cfg, cfg.getConfigurationSection(section), def.getConfigurationSection(section), false);
    }

    /** @param apart true = with a blank line above everything but the first */
    private static void sort(FileConfiguration cfg, ConfigurationSection in, ConfigurationSection def, boolean apart) {
        if (in == null || def == null) return;
        // with copyDefaults on, getKeys lists the defaults' order: it is off for a moment to see the file's own order
        boolean copy = cfg.options().copyDefaults();
        cfg.options().copyDefaults(false);
        try {
            List<String> now = new ArrayList<>(in.getKeys(false));
            List<String> order = new ArrayList<>();
            for (String key : def.getKeys(false)) {
                if (now.contains(key)) order.add(key);
            }
            for (String key : now) {
                if (!order.contains(key)) order.add(key);
            }
            if (order.equals(now)) return;
            // everything is read first and only then moved, so nothing can get lost halfway
            List<Object> values = new ArrayList<>();
            List<List<String>> above = new ArrayList<>();
            List<List<String>> beside = new ArrayList<>();
            for (String key : order) {
                values.add(in.get(key));
                above.add(new ArrayList<>(in.getComments(key)));
                beside.add(new ArrayList<>(in.getInlineComments(key)));
            }
            for (String key : order) in.set(key, null);
            for (int i = 0; i < order.size(); i++) {
                String key = order.get(i);
                in.set(key, values.get(i));
                List<String> comments = above.get(i);
                if (apart && i > 0 && !comments.isEmpty() && comments.get(0) != null) comments.add(0, null);
                in.setComments(key, comments);
                in.setInlineComments(key, beside.get(i));
            }
        } finally {
            cfg.options().copyDefaults(copy);
        }
    }

    /** Writes the explanation above powers: and above and beside every power and ability setting. */
    public static void comment(FileConfiguration cfg) {
        try {
            if (cfg.contains("powers", true)) cfg.setComments("powers", powersHeader());
            for (Power power : Power.values()) commentPower(cfg, power);
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /*
     * Bukkit writes every comment line as "# " + the line, so the lines here don't start with a space of their own
     * (null = an empty line, "" = a line with only #).
     */
    private static List<String> powersHeader() {
        List<String> c = new ArrayList<>();
        c.add(null);
        c.add(RULE);
        c.add("18. POWERS - every power and every ability (filled in by the plugin)");
        c.add(RULE);
        c.add("Change any number below, save, then /power reload (or change it in game: /power config -> Powers).");
        c.add("The comments in this section are written by the plugin each time it loads, so they always match");
        c.add("the numbers. Your numbers are never changed; only these comments are rewritten.");
        c.add("");
        c.add("Every power:");
        c.add("  enabled: false            nobody can roll it anymore");
        c.add("  roll-weight: -1           -1 = use rarity-weights, 0 = never, higher = more common");
        c.add("  vfx-intensity: 1.0        how many visual effects it makes (times vfx.intensity, max 10; "
                + Power.withPassive() + " 20)");
        c.add("  unlock-kills: default     player kills needed for ability 1, ability 2 and the ultimate, like [0, 5, 20];");
        c.add("                            default = the unlock: section");
        c.add("  passive.enabled: false    no passive at all. Since 2.4.0 only " + Power.withPassive() + " have one");
        c.add("  passive.effects           permanent potion effects, like [SPEED 2, STRENGTH 1] (2 = level II); [] = none.");
        c.add("                            Only used while passive.enabled is true");
        c.add("");
        c.add("Every ability. Every power has three of its own: 1 and 2 are its abilities, 3 is its ultimate.");
        c.add("  enabled: false   nobody can use it");
        c.add("  name             shown in menus, on the HUD and in death messages");
        c.add("  damage           hearts: exactly what one hit does, to players and mobs, straight through any armor");
        c.add("  finale-damage    hearts of the big last blow (only abilities that end with one)");
        c.add("  cooldown         -1 = the same as in every power (see 14. ABILITIES above). Any other number is seconds, only for this");
        c.add("                   ability, counted from the moment it is cast");
        c.add("  radius, range    blocks (what they mean depends on the ability: see the note at the end of the line)");
        c.add("  duration         ticks (20 = 1 second), or how many there are of something: the note says which");
        c.add("                   (an ability that doesn't need one of these three doesn't have it)");
        c.add("  effect           what it does to whoever it hits (how long and how strong: the effects: section):");
        StringBuilder names = new StringBuilder();
        List<String> lines = new ArrayList<>();
        for (Status s : Status.values()) {
            String next = names.length() == 0 ? s.name() : names + ", " + s.name();
            if (next.length() > 80) {
                lines.add(names + ",");
                names = new StringBuilder(s.name());
            } else {
                names = new StringBuilder(next);
            }
        }
        if (names.length() > 0) lines.add(names.toString());
        for (String l : lines) c.add("                   " + l);
        return c;
    }

    private static void commentPower(FileConfiguration cfg, Power power) {
        String base = "powers." + power.id();
        if (!cfg.contains(base, true)) return;
        Rarity r = power.rarity();

        List<String> head = new ArrayList<>();
        head.add(null);
        head.add(RULE);
        head.add(power.glyph() + " " + power.displayName().toUpperCase(Locale.ROOT) + "  -  " + r.label() + " ("
                + "★".repeat(r.stars()) + ")  -  roll chance " + chance(cfg, power));
        head.add(RULE);
        head.addAll(Text.wrap(power.lore(), WIDTH));
        cfg.setComments(base, head);

        inline(cfg, base + ".enabled", "false = nobody can roll this power");
        inline(cfg, base + ".roll-weight", r == Rarity.SECRET
                ? "-1 = the " + r.label() + " chance in rarity-weights.SECRET; 0 = never (shares that chance with any other "
                        + r.label() + " power)"
                : "-1 = the " + r.label() + " weight in rarity-weights; 0 = never; higher = more common");
        inline(cfg, base + ".vfx-intensity", "visual effects (x vfx.intensity), max " + (power.grand() ? "20" : "10"));
        inline(cfg, base + ".unlock-kills", "kills for ability 1, ability 2 and the ultimate, like [0, 5, 20]; default = the unlock: section");

        // 2.4.0: only the VoidBorn powers have a passive. The others keep the folder of the one they had, switched off, and
        // the comment above it says so (and what turning it back on would give)
        Passive pa = power.passive();
        boolean on = cfg.getBoolean(base + ".passive.enabled", power.passiveByDefault());
        boolean effects = cfg.getBoolean("passives.potion-effects", true);
        if (cfg.contains(base + ".passive", true)) {
            String about = pa.name() + " - " + pa.description();
            String text = !on && !power.passiveByDefault()
                    ? "No passive: only " + Power.withPassive() + " have one. (enabled: true would give this power the one it had "
                            + "until 2.3.1 back: " + about + ")"
                    : "Passive: " + about + (!effects && !pa.buffs().isEmpty()
                            ? " (Its potion effects are off: passives.potion-effects is false.)" : "");
            cfg.setComments(base + ".passive", Text.wrap(text, WIDTH));
        }
        inline(cfg, base + ".passive.enabled", "false = this power has no passive");
        List<String> defaults = new ArrayList<>();
        for (Passive.Buff b : pa.buffs()) defaults.add(Passive.format(b));
        inline(cfg, base + ".passive.effects", "like SPEED 2 (2 = level II); default " + (defaults.isEmpty() ? "[]" : defaults.toString())
                + (!on ? "; only used while enabled is true" : effects ? "" : "; only used while passives.potion-effects is true"));

        for (int slot = 1; slot <= power.abilityCount(); slot++) commentAbility(cfg, power, slot);
    }

    private static void commentAbility(FileConfiguration cfg, Power power, int slot) {
        String path = "powers." + power.id() + ".abilities." + slot;
        if (!cfg.contains(path, true)) return;
        AbilitySpec a = power.ability(slot);
        String name = cfg.getString(path + ".name", a.name());

        List<String> head = new ArrayList<>();
        head.add(null);
        String title = "--- " + slot + ". " + (a.ultimate() ? "Ultimate: " : "Ability: ") + name + " ";
        head.add(title + "-".repeat(Math.max(3, 98 - title.length())));
        head.addAll(Text.wrap(a.description(), WIDTH));
        boolean potions = cfg.getBoolean("effects.potion-effects", false);
        if (power == Power.FENRIR && a.ultimate()) {
            head.add(potions ? "While it lasts you get Speed, Strength and Resistance: their levels are effects.frenzy-*-level."
                    : "While it lasts you take less damage and your melee hits are stronger (effects.frenzy-*-level).");
        }
        cfg.setComments(path, head);

        inline(cfg, path + ".damage", "hearts " + a.meaning().hit());
        if (a.hasFinale()) inline(cfg, path + ".finale-damage", "hearts " + a.meaning().finale());
        inline(cfg, path + ".cooldown", "-1 = " + Text.num(cfg.getDouble(PowerManager.cooldownPath(slot))) + " seconds, like every power ("
                + PowerManager.cooldownPath(slot) + "); or its own number of seconds");
        if (a.radiusHelp() != null) inline(cfg, path + ".radius", a.radiusHelp());
        if (a.rangeHelp() != null) inline(cfg, path + ".range", a.rangeHelp());
        if (a.durationHelp() != null) {
            inline(cfg, path + ".duration", a.durationHelp()
                    + (a.timed() ? " Now " + Text.num(cfg.getInt(path + ".duration", a.duration()) / 20.0) + " s." : ""));
        }
        Status st = status(cfg.getString(path + ".effect"), a.status());
        String effect = st == Status.NONE ? "no extra effect"
                : !potions && st.potionOnly() ? st.label() + ": a potion effect, off (effects.potion-effects is false)"
                : !potions && st == Status.LEVITATE ? "lifts whoever it hits into the air"
                : st.label() + " on whoever it hits";
        inline(cfg, path + ".effect", effect);
    }

    private static void inline(FileConfiguration cfg, String path, String text) {
        if (cfg.contains(path, true)) cfg.setInlineComments(path, List.of(text));
    }

    private static Status status(String name, Status fallback) {
        if (name == null) return fallback;
        for (Status s : Status.values()) {
            if (s.name().equalsIgnoreCase(name.trim())) return s;
        }
        return fallback;
    }

    // =====================================================================================
    //                       THE GENERAL COMMENTS (from the jar's config.yml)
    // =====================================================================================

    /**
     * Gives every setting that has no comment in the server's file the plugin's own explanation (from the config.yml
     * inside the jar). A setting added by an update is written into an older file without one, so this is how it gets
     * explained. Comments the owner wrote are never touched. Runs on every load.
     */
    public static void fillMissingComments(FileConfiguration cfg) {
        if (!(cfg.getDefaults() instanceof FileConfiguration def)) return;
        try {
            for (String path : def.getKeys(true)) {
                if (path.startsWith("powers") || !cfg.contains(path, true)) continue;
                List<String> theirs = def.getComments(path);
                if (theirs.isEmpty() || !blank(cfg.getComments(path))) continue;
                cfg.setComments(path, theirs);
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    private static boolean blank(List<String> lines) {
        for (String s : lines) {
            if (s != null && !s.isBlank()) return false;
        }
        return true;
    }

    /**
     * Copies the plugin's own explanations (the comments in the config.yml inside the jar) onto the server's file, for
     * every setting both have, plus the header at the top. Used once when the explanations were rewritten.
     * @param only the sections to refresh (like "roll"); none = every setting, and the footer too
     */
    public static void refreshComments(FileConfiguration cfg, String... only) {
        if (!(cfg.getDefaults() instanceof FileConfiguration def)) return;
        try {
            Map<String, List<String>> block = new LinkedHashMap<>();
            for (String path : def.getKeys(true)) {
                if (path.startsWith("powers") || !inside(path, only)) continue;
                block.put(path, def.getComments(path));
            }
            for (Map.Entry<String, List<String>> e : block.entrySet()) {
                if (!cfg.contains(e.getKey(), true)) continue;
                cfg.setComments(e.getKey(), e.getValue());
                cfg.setInlineComments(e.getKey(), def.getInlineComments(e.getKey()));
            }
            cfg.options().setHeader(def.options().getHeader());
            if (only.length == 0) cfg.options().setFooter(def.options().getFooter());
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /** True if the path is one of the sections or inside one (no sections = everything). */
    private static boolean inside(String path, String... sections) {
        if (sections.length == 0) return true;
        for (String s : sections) {
            if (path.equals(s) || path.startsWith(s + ".")) return true;
        }
        return false;
    }
}
