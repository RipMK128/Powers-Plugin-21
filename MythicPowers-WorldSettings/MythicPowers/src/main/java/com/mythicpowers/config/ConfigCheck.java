package com.mythicpowers.config;

import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Status;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Looks through config.yml for mistakes after every load: settings that don't exist (typos), values of the wrong kind
 * (text where a number belongs), options that don't exist (an unknown effect name) and numbers out of range. Nothing
 * is changed; every problem says what the plugin does instead, and is shown in the console, after /power reload and
 * on the Problems page of /power config.
 */
public final class ConfigCheck {

    /** One mistake: where it is, what is wrong, and whether the setting doesn't exist at all (it can be deleted). */
    public record Problem(String path, String message, boolean unknown) {}

    private ConfigCheck() {}

    /** Settings that only have a few allowed values. */
    private static final Map<String, List<String>> CHOICES = Map.of(
            "vfx.style", List.of("custom", "vanilla"),
            "vfx.aura-orb-style", List.of("side", "circle"),
            "vfx.aura-orb-side", List.of("left", "right"),
            "hud.style", List.of("tiles", "compact", "full", "classic"),
            "hud.news", List.of("top", "hotbar"),
            "controls.layout", List.of("shift", "classic"),
            "roll.style", List.of("cards", "reel", "awakening", "wheel"),
            "sounds.pack-host", List.of("auto", "github", "self", "url", "none"),
            "sounds.fallback", List.of("vanilla", "none"),
            "sounds.bedrock", List.of("auto", "on", "off"));

    /** Every effect an ability can put on whoever it hits (powers.<name>.abilities.<slot>.effect). */
    public static final List<String> EFFECT_CHOICES = Arrays.stream(Status.values()).map(Enum::name).toList();

    /** Numbers that only make sense between two values: {lowest, highest}. Every other number must be 0 or more. */
    private static final Map<String, double[]> RANGES = Map.ofEntries(
            Map.entry("damage.armor-bypass", new double[]{0, 1}),
            Map.entry("damage.protection.burst-reduction", new double[]{0, 1}),
            Map.entry("damage.protection.no-one-shot-above-percent", new double[]{0, 100}),
            Map.entry("damage.protection.low-health-percent", new double[]{0, 100}),
            Map.entry("passives.cooldown-reduction", new double[]{0, 0.9}),
            Map.entry("vfx.aura-orbs", new double[]{1, 12}),
            // the orb at a player's side (2.2.0): its height above their feet, its size and how far out it floats
            Map.entry("vfx.aura-orb-height", new double[]{0, 4}),
            Map.entry("vfx.aura-orb-size", new double[]{0.05, 2}),
            Map.entry("vfx.aura-orb-distance", new double[]{0.3, 5}),
            // particles a player on Bedrock or old Java gets per update (1.42.0)
            Map.entry("vfx.other-versions-particle-limit", new double[]{1, 1000}),
            // the TCP port the resource pack is sent from where the game's own port can't be used (sounds.game-port)
            Map.entry("sounds.port", new double[]{1, 65535}),
            Map.entry("controls.double-tap-ticks", new double[]{2, Double.MAX_VALUE}),
            // the VoidBorn rarity has a chance in percent, not a weight
            Map.entry("rarity-weights." + Rarity.SECRET.name(), new double[]{0, 100}),
            // potion levels Fenrir's True Form gives its caster (1.29.0): 0 = none, 1 = level I ... 5 = level V
            Map.entry("effects.frenzy-speed-level", new double[]{0, 5}),
            Map.entry("effects.frenzy-strength-level", new double[]{0, 5}),
            Map.entry("effects.frenzy-resistance-level", new double[]{0, 5}));

    /** The allowed values of a setting (ability effects included), or null if it can be anything. */
    public static List<String> choices(String path) {
        List<String> fixed = CHOICES.get(path);
        if (fixed != null) return fixed;
        String[] parts = path.split("\\.");
        if (parts.length == 5 && parts[0].equals("powers") && parts[2].equals("abilities") && parts[4].equals("effect")) {
            return EFFECT_CHOICES;
        }
        return null;
    }

    /** {lowest, highest} a number setting may have (highest = MAX_VALUE if there is no top). */
    public static double[] range(String path) {
        double[] r = RANGES.get(path);
        if (r != null) return r;
        // (-1 = the weight of its rarity, or the cooldown every power has)
        return new double[]{path.startsWith("powers.") && (last(path).equals("roll-weight") || last(path).equals("cooldown")) ? -1 : 0, Double.MAX_VALUE};
    }

    /** True if the plugin knows this setting (it is in its own config.yml or one it fills in itself). */
    public static boolean known(FileConfiguration cfg, String path) {
        Configuration defaults = cfg.getDefaults();
        return path.equals("config-version") || defaults == null || defaults.contains(path);
    }

    // =====================================================================================
    //                                       THE CHECK
    // =====================================================================================

    public static List<Problem> run(FileConfiguration cfg) {
        List<Problem> out = new ArrayList<>();
        Configuration defaults = cfg.getDefaults();
        if (defaults == null) return out;
        List<String> unknownRoots = new ArrayList<>();
        for (String path : cfg.getKeys(true)) {
            if (path.equals("config-version")) continue;
            if (!defaults.contains(path)) {
                if (insideAny(path, unknownRoots)) continue;
                unknownRoots.add(path);
                String hint = suggest(defaults, path);
                out.add(new Problem(path, "This setting doesn't exist, so it does nothing."
                        + (hint == null ? "" : " " + hint), true));
                continue;
            }
            if (defaults.isConfigurationSection(path)) {
                if (!cfg.isConfigurationSection(path)) {
                    out.add(new Problem(path, "Should be a section with settings inside, not one value. "
                            + "Everything inside it uses the default.", false));
                }
                continue;
            }
            check(cfg, defaults, path, out);
        }
        return out;
    }

    private static void check(FileConfiguration cfg, Configuration defaults, String path, List<Problem> out) {
        Object def = defaults.get(path);
        Object val = cfg.get(path);
        if (def == null || val == null) return;

        if (path.endsWith(".unlock-kills")) {
            checkUnlock(path, val, out);
            return;
        }
        if (def instanceof Boolean) {
            if (!(val instanceof Boolean)) {
                out.add(new Problem(path, "Should be true or false, not '" + show(val) + "'. Using " + def + ".", false));
            }
            return;
        }
        if (def instanceof Number) {
            if (!(val instanceof Number n)) {
                out.add(new Problem(path, "Should be a number, not '" + show(val) + "'. Using " + show(def) + ".", false));
                return;
            }
            double[] r = range(path);
            double d = n.doubleValue();
            if (d < r[0] || d > r[1]) {
                String allowed = r[1] == Double.MAX_VALUE ? show(r[0]) + " or more" : "from " + show(r[0]) + " to " + show(r[1]);
                out.add(new Problem(path, "Should be " + allowed + ", not " + show(n) + ".", false));
            }
            return;
        }
        if (def instanceof List<?>) {
            if (!(val instanceof List<?> list)) {
                out.add(new Problem(path, "Should be a list, like [a, b], not '" + show(val) + "'.", false));
                return;
            }
            if (path.endsWith(".passive.effects")) {
                for (Object o : list) {
                    if (Passive.parse(String.valueOf(o)) == null) {
                        out.add(new Problem(path, "'" + o + "' isn't a potion effect with a level from 1 to 10, so it is "
                                + "skipped. Like SPEED 2. Effects: " + String.join(", ", Passive.effectNames()) + ".", false));
                    }
                }
            } else if (path.equals("roll.announce-rarities")) {
                for (Object o : list) {
                    if (rarity(String.valueOf(o)) == null) {
                        out.add(new Problem(path, "'" + o + "' isn't a rarity, so it is ignored. Rarities: "
                                + rarityNames() + ".", false));
                    }
                }
            } else if (path.equals("controls.bedrock-keys")) {
                List<String> names = new ArrayList<>();
                for (Object o : list) names.add(String.valueOf(o));
                if (Power.parseKeys(names) == null) {
                    out.add(new Problem(path, "Should be " + Power.SLOTS + " different keys (ability 1, ability 2, the "
                            + "ultimate) from the list in /power keybinds, like [SHIFT_JUMP, DOUBLE_JUMP, DOUBLE_SHIFT]. "
                            + "Using that until it is fixed.", false));
                }
            }
            return;
        }
        // text
        String s = String.valueOf(val).trim();
        List<String> options = choices(path);
        if (options != null && options.stream().noneMatch(o -> o.equalsIgnoreCase(s))) {
            out.add(new Problem(path, "'" + s + "' isn't an option, so " + def + " is used. Options: "
                    + String.join(", ", options) + ".", false));
        }
        if (path.equals("reroll-card.material")) {
            Material m = Material.matchMaterial(s);
            if (m == null || !m.isItem() || m.isAir()) {
                out.add(new Problem(path, "'" + s + "' isn't an item, so the card is made of PAPER.", false));
            }
        }
        if (path.endsWith(".name") && s.isEmpty()) {
            out.add(new Problem(path, "The ability's name is empty, so menus and the HUD show no name.", false));
        }
    }

    private static void checkUnlock(String path, Object val, List<Problem> out) {
        if (val instanceof String s) {
            if (!s.trim().equalsIgnoreCase("default")) {
                out.add(new Problem(path, "Should be default or a list of kills like [0, 5, 20], not '" + s
                        + "'. Using the unlock: section.", false));
            }
            return;
        }
        if (!(val instanceof List<?> list)) {
            out.add(new Problem(path, "Should be default or a list of kills like [0, 5, 20]. Using the unlock: section.", false));
            return;
        }
        for (Object o : list) {
            if (!(o instanceof Integer || o instanceof Long || o instanceof Short)) {
                out.add(new Problem(path, "'" + o + "' isn't a whole number of kills. Every entry must be one, "
                        + "like [0, 5, 20].", false));
                return;
            }
        }
        String[] parts = path.split("\\.");
        Power power = parts.length >= 2 ? Power.fromId(parts[1]) : null;
        if (power != null && list.size() < power.abilityCount()) {
            out.add(new Problem(path, "Has " + list.size() + " number" + (list.size() == 1 ? "" : "s") + " but every power has "
                    + power.abilityCount() + " slots (ability 1, ability 2, the ultimate). The missing ones use the "
                    + "unlock: section.", false));
        } else if (power != null && list.size() > power.abilityCount()) {
            out.add(new Problem(path, "Has " + list.size() + " numbers but every power has " + power.abilityCount()
                    + " slots now (ability 1, ability 2, the ultimate), so only the first " + power.abilityCount()
                    + " are used.", false));
        }
    }

    // =====================================================================================
    //                                  TELLING SOMEONE
    // =====================================================================================

    /** Sends the problems to a player or the console: up to 8 of them, and a click to the Problems page in game. */
    public static void report(CommandSender to, List<Problem> problems) {
        if (problems.isEmpty()) {
            to.sendMessage(Text.msg("✔ No problems found in config.yml.", NamedTextColor.GREEN));
            return;
        }
        int n = problems.size();
        to.sendMessage(Text.msg(n + " problem" + (n == 1 ? "" : "s") + " in config.yml (the plugin uses the default "
                + "for each one until you fix it):", NamedTextColor.GOLD));
        int shown = 0;
        for (Problem pr : problems) {
            if (shown++ >= 8) {
                to.sendMessage(Component.text("  ... and " + (n - 8) + " more", NamedTextColor.GRAY));
                break;
            }
            to.sendMessage(Component.text("  ⚠ " + pr.path(), NamedTextColor.YELLOW)
                    .append(Component.text(" - " + pr.message(), NamedTextColor.GRAY)));
        }
        if (to instanceof Player) {
            to.sendMessage(Component.text("  » Click here to see and fix them in game", NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.runCommand("/power config problems"))
                    .hoverEvent(HoverEvent.showText(Component.text("/power config problems", NamedTextColor.YELLOW))));
        }
    }

    // =====================================================================================
    //                                       HELPERS
    // =====================================================================================

    private static boolean insideAny(String path, List<String> roots) {
        for (String root : roots) {
            if (path.startsWith(root + ".")) return true;
        }
        return false;
    }

    /**
     * "Did you mean ...?" for an unknown setting: the same name in another section (a line with the wrong indentation,
     * the most common mistake in a YAML file), else the closest name next to it. Null if nothing is close.
     */
    private static String suggest(Configuration defaults, String path) {
        String key = last(path).toLowerCase(Locale.ROOT);
        if (key.length() < 3) return null;
        if (!path.startsWith("powers.")) {
            List<String> same = new ArrayList<>();
            for (String other : defaults.getKeys(true)) {
                if (other.startsWith("powers") || defaults.isConfigurationSection(other)) continue;
                if (last(other).equalsIgnoreCase(key) && !other.equalsIgnoreCase(path)) same.add(other);
            }
            if (same.size() == 1) {
                String other = same.get(0);
                return "Did you mean " + other + "? (Check the indentation: it belongs under "
                        + (parent(other).isEmpty() ? "nothing, at the very left" : parent(other) + ":") + ".)";
            }
            if (same.size() > 1) {
                return "Check the indentation: a setting with this name is in "
                        + String.join(", ", same.subList(0, Math.min(4, same.size()))) + ".";
            }
        }
        String parent = parent(path);
        ConfigurationSection sec = parent.isEmpty() ? defaults : defaults.getConfigurationSection(parent);
        if (sec == null) return null;
        Set<String> siblings = sec.getKeys(false);
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (String s : siblings) {
            int d = distance(key, s.toLowerCase(Locale.ROOT));
            if (d < bestDistance) {
                bestDistance = d;
                best = s;
            }
        }
        if (best == null || bestDistance > Math.max(2, key.length() / 3)) return null;
        return "Did you mean " + (parent.isEmpty() ? best : parent + "." + best) + "?";
    }

    /** How many letters must change to turn a into b (Levenshtein distance). */
    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    private static Rarity rarity(String name) {
        return Rarity.fromName(name);
    }

    private static String rarityNames() {
        List<String> names = new ArrayList<>();
        for (Rarity r : Rarity.values()) names.add(r == Rarity.SECRET ? r.name() + " (" + r.label() + ")" : r.name());
        return String.join(", ", names);
    }

    private static String show(Object v) {
        if (v instanceof Double d) {
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf(d.longValue());
            return String.valueOf(d);
        }
        String s = String.valueOf(v);
        return s.length() > 40 ? s.substring(0, 37) + "..." : s;
    }

    private static String parent(String path) {
        int i = path.lastIndexOf('.');
        return i < 0 ? "" : path.substring(0, i);
    }

    private static String last(String path) {
        int i = path.lastIndexOf('.');
        return i < 0 ? path : path.substring(i + 1);
    }
}
