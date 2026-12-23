package com.mythicpowers.power;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Stores powers (in the player's own data, so it survives restarts), cooldowns, unlocks and casting.
 *
 * An ability goes by its SLOT everywhere: 1 and 2 are the abilities, 3 is the ultimate (Power.ability, keys, cooldowns, unlocks, the
 * HUD, config.yml's powers.<id>.abilities.<slot>). From 1.29.0 to 2.9.4 players could choose what is in a slot out of a longer list.
 */
public final class PowerManager {

    public static final int MAX_SLOTS = Power.SLOTS;

    /** Needed to cast abilities, roll, open the power menu and use Reverse Cards. Everyone has it by default. */
    public static final String USE_PERMISSION = "mythicpowers.use";

    public record Snapshot(Location loc, double health, long time) {}

    private record Flash(Component message, long until) {}

    private final MythicPowers plugin;
    private final NamespacedKey powerKey;
    private final NamespacedKey hudKey;
    /** 2.7.0: whether the keys are under the skill bar's tiles (/power hud keys). */
    private final NamespacedKey hudKeysKey;
    /** 2.8.0: whether a player sees their own orb in first person too (/power orbs view). */
    private final NamespacedKey orbViewKey;
    /** 2.9.2: whether a player has an orb at all (/power orbs), and whether light floats around them (/power particles). */
    private final NamespacedKey orbKey;
    private final NamespacedKey particlesKey;
    private final NamespacedKey killsKey;
    /** The keys a player picked for themselves in /power -> Controls: one set for 3-ability powers, one for 5. */
    private final NamespacedKey keys3Key;
    private final NamespacedKey keys5Key;
    private final Map<String, Combo[]> comboCache = new HashMap<>();
    /** Set for whoever has known their power by the name it had in 2.10.0 and 2.10.1 (see calledUntilNow). */
    private final NamespacedKey newNameToldKey;

    /**
     * When each player last cast each slot (ms, 0 = never). The cooldown is worked out from this and the cooldown in
     * config.yml every time, so changing a cooldown also changes one that is already running.
     */
    private final Map<UUID, long[]> castTimes = new HashMap<>();
    private final Map<String, Long> lastKillPair = new HashMap<>();
    private final Map<UUID, Long> silencedUntil = new HashMap<>();
    private final Map<UUID, Long> rebirthReadyAt = new HashMap<>();
    private final Set<UUID> rolling = new HashSet<>();
    private final Map<UUID, Deque<Snapshot>> history = new HashMap<>();
    private final Map<UUID, Flash> flashes = new HashMap<>();
    private final Map<String, AbilitySpec> specCache = new HashMap<>();
    /** The cooldown of each slot (see slotCooldown), null until somebody asks. */
    private double[] slotCooldowns;
    private final Map<Power, List<Passive.Buff>> buffCache = new EnumMap<>(Power.class);

    public PowerManager(MythicPowers plugin) {
        this.plugin = plugin;
        this.powerKey = new NamespacedKey(plugin, "power");
        this.hudKey = new NamespacedKey(plugin, "hud");
        this.hudKeysKey = new NamespacedKey(plugin, "hud-keys");
        this.orbViewKey = new NamespacedKey(plugin, "orb-view");
        this.orbKey = new NamespacedKey(plugin, "orb");
        this.particlesKey = new NamespacedKey(plugin, "particles");
        this.killsKey = new NamespacedKey(plugin, "kills");
        this.keys3Key = new NamespacedKey(plugin, "keys3");
        this.keys5Key = new NamespacedKey(plugin, "keys5");
        this.newNameToldKey = new NamespacedKey(plugin, "new-name-told");
    }

    /**
     * 2.11.0: what the power of a player was called until now, once, for whoever has known Void as Oblivion or Eclipse as Solaris (2.10.0 and
     * 2.10.1 said so): on their next join they are told that it has its own name again. Null: there is nothing to tell.
     */
    public String calledUntilNow(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(newNameToldKey, PersistentDataType.BYTE)) return null;
        pdc.remove(newNameToldKey);
        Power power = get(p);
        return power == null ? null : power.nameIn210();
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    /** Call after the config is (re)loaded. */
    public void reloadSettings() {
        specCache.clear();
        slotCooldowns = null;
        buffCache.clear();
    }

    // ------------------------------------------------------------------ the whole plugin on/off (/power plugin on|off)

    /**
     * False while an admin has turned MythicPowers off (/power plugin off, plugin.enabled in config.yml). The plugin
     * stays loaded, so it can be turned back on without a restart; nobody loses their power, kills or picks.
     */
    public boolean pluginOn() {
        return cfg().getBoolean("plugin.enabled", true);
    }

    /** Why powers don't work for someone standing in this world right now (MythicPowers is off, or this world is). */
    public String offReason(World world) {
        return pluginOn() ? "Powers are disabled in this world." : "MythicPowers is turned off on this server right now.";
    }

    // ------------------------------------------------------------------ per-world on/off (/power settings)

    /**
     * True if powers work in this world right now: MythicPowers is on (/power plugin) and this world isn't one of the
     * disabled worlds. Every part of the game asks this (casting, passives, the HUD, orbs, rolls, kills, damage), so
     * turning the plugin off stops all of it at once. Worlds are matched by name (case-insensitive), so this works
     * with Multiverse-Core worlds too, including ones that are not loaded right now.
     */
    public boolean worldEnabled(World world) {
        if (!pluginOn()) return false;
        return world == null || worldEnabled(world.getName());
    }

    /** True if this world isn't one of the disabled worlds (the per-world setting only, whether the plugin is on or not). */
    public boolean worldEnabled(String worldName) {
        for (String s : cfg().getStringList("disabled-worlds")) {
            if (s.equalsIgnoreCase(worldName)) return false;
        }
        return true;
    }

    /** Turns powers on or off in a world and saves it to config.yml (disabled-worlds). */
    public void setWorldEnabled(String worldName, boolean enabled) {
        List<String> list = new ArrayList<>(cfg().getStringList("disabled-worlds"));
        list.removeIf(s -> s.equalsIgnoreCase(worldName));
        if (!enabled) list.add(worldName);
        cfg().set("disabled-worlds", list);
        plugin.saveConfig();
    }

    /**
     * Turns powers on or off in a world (the Worlds menu and /power settings) and applies it right away
     * to everyone standing there.
     */
    public void changeWorld(String worldName, boolean enabled) {
        setWorldEnabled(worldName, enabled);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().getName().equalsIgnoreCase(worldName)) continue;
            applyWorld(p);
            // while the whole plugin is off, a world switched on only takes effect once it is back on
            if (!pluginOn()) continue;
            if (enabled) {
                if (has(p)) flash(p, Component.text("✦ Powers are now enabled in this world", NamedTextColor.GREEN), 60);
                plugin.rolls().autoRollIfNeeded(p, 20L);
            } else if (has(p)) {
                p.sendActionBar(Component.text("✖ Powers are now disabled in this world", NamedTextColor.GRAY));
            }
        }
    }

    /** Every world name in disabled-worlds (as written in the config). */
    public List<String> disabledWorlds() {
        return new ArrayList<>(cfg().getStringList("disabled-worlds"));
    }

    /**
     * Brings a player in line with the world they are standing in: in a disabled world their orbs and
     * passive effects are removed; in an enabled world their passive comes back.
     */
    public void applyWorld(Player p) {
        Power power = get(p);
        if (worldEnabled(p.getWorld())) {
            refreshPassive(p);
        } else {
            plugin.aura().remove(p);
            clearPassive(p, power);
        }
    }

    // ------------------------------------------------------------------ config-driven values

    /** False if the server turned this ability off (powers.<id>.abilities.<slot>.enabled). */
    public boolean abilityEnabled(Power power, int slot) {
        return cfg().getBoolean("powers." + power.id() + ".abilities." + slot + ".enabled", true);
    }

    /** A status from its name in config.yml (NONE, SLOW, BURN...), or the fallback if the name is unknown. */
    public static Status status(String name, Status fallback) {
        if (name == null) return fallback;
        for (Status s : Status.values()) {
            if (s.name().equalsIgnoreCase(name.trim())) return s;
        }
        return fallback;
    }

    /**
     * True if this power's passive works: passives.enabled and powers.<id>.passive.enabled. Since 2.4.0 only Void and Eclipse
     * have one (Power.passiveByDefault). Everything a passive does asks this first.
     */
    public boolean passiveOn(Power power) {
        return power != null && cfg().getBoolean("passives.enabled", true)
                && cfg().getBoolean("powers." + power.id() + ".passive.enabled", power.passiveByDefault());
    }

    /**
     * True if passives give their permanent potion effects (passives.potion-effects). On since 2.4.0, for Void and Eclipse:
     * their passive is nothing but potion effects. (From 1.34.0 to 2.3.1 it was off for every power.)
     */
    public boolean passiveEffectsOn() {
        return cfg().getBoolean("passives.potion-effects", true);
    }

    /**
     * True if abilities give potion effects (effects.potion-effects): Slowness, Blindness, Wither, Poison... to whoever
     * they hit, and Resistance, Speed, Strength, Invisibility or Slow Falling to their caster. Off by default since 1.35.0:
     * no power gives anyone a Minecraft effect. What needs none still works: damage, fire, frost, knock-ups, pulls,
     * lifesteal, silence, a Barrier's and a Frenzy's shield, and the caster floating down safely.
     */
    public boolean abilityPotionsOn() {
        return cfg().getBoolean("effects.potion-effects", false);
    }

    /** True if this effect does anything on this server (an effect that is only a potion effect needs effects.potion-effects). */
    public boolean statusWorks(Status s) {
        return s != null && s != Status.NONE && (!s.potionOnly() || abilityPotionsOn());
    }

    /** What an effect does, for the menus: Levitation lifts them up instead while abilities give no potion effects. */
    public String statusLabel(Status s) {
        if (s == Status.LEVITATE && !abilityPotionsOn()) return "Lifts into the air";
        return s.label();
    }

    /** True if this power's passive does anything on this server (menus leave out a passive that doesn't). */
    public boolean hasPassive(Power power) {
        return passiveOn(power) && (power.passive().special() != Passive.Special.NONE || !passiveBuffs(power).isEmpty());
    }

    /**
     * The permanent potion effects a power's passive gives: powers.<id>.passive.effects, like "SPEED 2". None while
     * passives.potion-effects is off. (Whether the power has a passive at all is passiveOn.)
     */
    public List<Passive.Buff> passiveBuffs(Power power) {
        if (!passiveEffectsOn()) return List.of();
        List<Passive.Buff> cached = buffCache.get(power);
        if (cached != null) return cached;
        List<Passive.Buff> out = new ArrayList<>();
        String path = "powers." + power.id() + ".passive.effects";
        if (cfg().isList(path)) {
            for (String s : cfg().getStringList(path)) {
                Passive.Buff b = Passive.parse(s);
                if (b != null) out.add(b);
            }
        } else {
            out.addAll(power.passive().buffs());
        }
        buffCache.put(power, out);
        return out;
    }

    /** Ability 1, ability 2 or the ultimate (3) of a power with every change in config.yml (name, damage, cooldown, radius, range, duration, effect). */
    public AbilitySpec spec(Power power, int slot) {
        String key = power.name() + ":" + slot;
        AbilitySpec cached = specCache.get(key);
        if (cached != null) return cached;
        AbilitySpec b = power.ability(slot);
        String path = "powers." + power.id() + ".abilities." + slot + ".";
        double radius = Math.max(0, cfg().getDouble(path + "radius", b.radius()));
        double range = Math.max(0, cfg().getDouble(path + "range", b.range()));
        if (b.ultimate()) {
            // ultimates.radius-multiplier / range-multiplier change every power's ultimate at once
            radius *= Math.max(0, cfg().getDouble("ultimates.radius-multiplier", 1.0));
            range *= Math.max(0, cfg().getDouble("ultimates.range-multiplier", 1.0));
        }
        // config.yml has the hearts one hit does, nothing on top; the abilities themselves work in HP (2 = 1 heart)
        AbilitySpec s = new AbilitySpec(
                cfg().getString(path + "name", b.name()),
                b.description(),
                // (2.9.4: -1 = the one every power has, see cooldownSeconds)
                Math.max(-1, cfg().getDouble(path + "cooldown", -1)),
                Math.max(0, cfg().getDouble(path + "damage", b.damage() / 2)) * 2,
                b.hasFinale() ? Math.max(0, cfg().getDouble(path + "finale-damage", b.finaleDamage() / 2)) * 2 : 0,
                radius,
                range,
                Math.max(0, cfg().getInt(path + "duration", b.duration())),
                status(cfg().getString(path + "effect"), b.status()),
                b.ultimate(),
                b.meaning());
        specCache.put(key, s);
        return s;
    }

    /** The most one cast may take from one player (damage.max-per-cast), in hearts. 0 = no limit. */
    public double maxPerCast() {
        return Math.max(0, cfg().getDouble("damage.max-per-cast", 7.0));
    }

    /** The most effect intensity any power can have. The two grandest, Void and Eclipse, may go twice as high. */
    public static final double MAX_FX = 10.0;
    public static final double MAX_FX_GRAND = 20.0;

    /** Visual-effect intensity for a power: vfx.intensity x powers.<id>.vfx-intensity. */
    public double fx(Power power) {
        double v = cfg().getDouble("vfx.intensity", 1.0) * cfg().getDouble("powers." + power.id() + ".vfx-intensity", 1.0);
        return Math.max(0.25, Math.min(power.grand() ? MAX_FX_GRAND : MAX_FX, v));
    }

    /** How many seconds ability 1, ability 2 and the ultimate take to recharge at first, whatever the power is (2.9.4). */
    private static final double[] COOLDOWNS = {15, 30, 100};

    /** Where config.yml has the cooldown of a slot, for every power: abilities.ability-1-cooldown, ability-2-cooldown or ultimate-cooldown. */
    public static String cooldownPath(int slot) {
        return "abilities." + (Power.isUltimateSlot(slot) ? "ultimate" : "ability-" + slot) + "-cooldown";
    }

    /** The cooldown of whatever is in this slot, in seconds, unless that ability has one of its own (see cooldownSeconds). */
    private double slotCooldown(int slot) {
        if (slotCooldowns == null) {
            double[] all = new double[Power.SLOTS];
            for (int s = 1; s <= all.length; s++) all[s - 1] = Math.max(0, cfg().getDouble(cooldownPath(s), COOLDOWNS[s - 1]));
            slotCooldowns = all;
        }
        return slotCooldowns[slot - 1];
    }

    /**
     * How many seconds an ability takes to recharge. Every power has the same cooldowns, one for each slot (2.9.4, cooldownPath), but an
     * ability can have one of its own: powers.<id>.abilities.<slot>.cooldown (-1 = it has none). (Only a server that turned Grimoire's or
     * Djinn's old passive back on makes theirs shorter; they are off since 2.4.0.)
     */
    public double cooldownSeconds(Power power, int slot) {
        double cd = spec(power, slot).cooldown();
        if (cd < 0) cd = slotCooldown(slot);
        if (passiveOn(power) && power.passive().special() == Passive.Special.COOLDOWN_REDUCTION) {
            cd *= 1.0 - spellweaverReduction();
        }
        return cd;
    }

    /** An ability's cooldown the way menus and the chat show it, like "15s". */
    public String cooldownText(Power power, int slot) {
        return Text.num(Math.round(cooldownSeconds(power, slot) * 10) / 10.0) + "s";
    }

    // ------------------------------------------------------------------ passive numbers (passives: in config.yml)
    // (2.4.0: only used by a power whose own passive a server turned back on)

    /** Vampire: hearts healed per kill. */
    public double healOnKillHearts() {
        return Math.max(0, cfg().getDouble("passives.heal-on-kill-hearts", 2));
    }

    /** Ashborn: seconds between rebirths. */
    public int rebirthSeconds() {
        return Math.max(0, cfg().getInt("passives.rebirth-cooldown-seconds", 300));
    }

    /** Grimoire's and Djinn's passive (Quickcast, Wishmaster): how much shorter every cooldown is (0.15 = 15%). */
    public double spellweaverReduction() {
        return Math.max(0, Math.min(0.9, cfg().getDouble("passives.cooldown-reduction", 0.15)));
    }

    /**
     * What a power's passive does on this server. The text written in the code is used as long as nothing about the
     * passive was changed in config.yml; otherwise it is built from the real potion effects and numbers.
     */
    public String passiveDescription(Power power) {
        Passive pa = power.passive();
        if (!passiveOn(power)) return "Turned off on this server.";
        List<Passive.Buff> buffs = passiveBuffs(power);
        if (buffs.equals(pa.buffs()) && !specialChanged(pa.special())) return pa.description();
        List<String> parts = new ArrayList<>();
        if (!buffs.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Passive.Buff b : buffs) names.add(Passive.pretty(b));
            parts.add("Permanent " + joinAnd(names));
        }
        String special = specialText(pa.special());
        if (special != null) parts.add(special);
        if (parts.isEmpty()) {
            return passiveEffectsOn() || pa.buffs().isEmpty() ? "Nothing on this server."
                    : "Nothing: it only gave potion effects, and passives give none (passives.potion-effects).";
        }
        return String.join(". ", parts) + ".";
    }

    /** True if the server changed the number a special passive uses. */
    private boolean specialChanged(Passive.Special special) {
        return switch (special) {
            case HEAL_ON_KILL -> healOnKillHearts() != 2;
            case REBIRTH -> rebirthSeconds() != 300;
            case COOLDOWN_REDUCTION -> spellweaverReduction() != 0.15;
            default -> false;
        };
    }

    private String specialText(Passive.Special special) {
        return switch (special) {
            case NONE -> null;
            case NO_FALL -> "You never take fall damage";
            case HEAL_ON_KILL -> "Killing an enemy heals you for " + Text.num(healOnKillHearts()) + "❤";
            case PHOTOSYNTHESIS -> "Heals you half a heart every 2 seconds while you stand in sunlight";
            case POISON_IMMUNE -> "You are immune to poison";
            case COOLDOWN_REDUCTION -> "All your cooldowns are " + Math.round(spellweaverReduction() * 100) + "% shorter";
            case REBIRTH -> rebirthSeconds() == 0 ? "Survive every killing blow and rise from the ashes"
                    : "Once every " + timeText(rebirthSeconds()) + ", survive a killing blow and rise from the ashes";
        };
    }

    /** 300 -> "5 minutes", 90 -> "90 seconds". */
    private static String timeText(int seconds) {
        if (seconds % 60 == 0) {
            int m = seconds / 60;
            return m + (m == 1 ? " minute" : " minutes");
        }
        return seconds + (seconds == 1 ? " second" : " seconds");
    }

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /**
     * What an ability gives its caster while it lasts, in words, or null: only Fenrir's True Form does (effects.frenzy-*-level), like
     * "Speed III, Strength I and Resistance I", or without potion effects "20% less damage and melee hits 1.5❤ stronger".
     */
    public String selfBuffs(Power power, int slot) {
        if (power != Power.FENRIR || !Power.isUltimateSlot(slot)) return null;
        List<String> out = new ArrayList<>();
        int strength = Math.max(0, Math.min(5, cfg().getInt("effects.frenzy-strength-level", 1))), resist = Math.max(0, Math.min(5, cfg().getInt("effects.frenzy-resistance-level", 1)));
        if (abilityPotionsOn()) {
            addBuff(out, "Speed", cfg().getInt("effects.frenzy-speed-level", 3));
            addBuff(out, "Strength", strength);
            addBuff(out, "Resistance", resist);
        } else {
            // 1.35.0, no potion effects: the protection (20% a level off every hit) and harder melee hits
            if (resist > 0) out.add(resist * 20 + "% less damage");
            if (strength > 0) out.add("melee hits " + Text.num(1.5 * strength) + "❤ stronger");
        }
        return out.isEmpty() ? null : joinAnd(out);
    }

    private static void addBuff(List<String> out, String name, int level) {
        int l = Math.max(0, Math.min(ROMAN.length, level));
        if (l > 0) out.add(name + " " + ROMAN[l - 1]);
    }

    /** [a, b, c] -> "a, b and c". */
    private static String joinAnd(List<String> items) {
        if (items.size() <= 1) return String.join("", items);
        return String.join(", ", items.subList(0, items.size() - 1)) + " and " + items.get(items.size() - 1);
    }

    // ------------------------------------------------------------------ power storage

    public Power get(Player p) {
        String id = p.getPersistentDataContainer().get(powerKey, PersistentDataType.STRING);
        return Power.fromId(id);
    }

    public boolean has(Player p) {
        return get(p) != null;
    }

    /**
     * The saved power of a player whose power was taken out of the plugin (twenty in 1.21.0 and twenty in 2.9.0), like "Kitsune",
     * or null if their power still exists or they have none. Such a player counts as having no power. (RollManager gives them a new one.)
     */
    public String removedPower(Player p) {
        String id = p.getPersistentDataContainer().get(powerKey, PersistentDataType.STRING);
        if (id == null || id.isBlank() || Power.fromId(id) != null) return null;
        String lower = id.trim().toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /**
     * The old name of a player's power when it was saved before 1.26.0 gave every power a new name (like "StrikeDown" for
     * Starfall), or null. Their power still works under the old name; saveNewName stores the new one.
     */
    public String renamedFrom(Player p) {
        String id = p.getPersistentDataContainer().get(powerKey, PersistentDataType.STRING);
        Power power = Power.fromId(id);
        if (power == null || id.trim().equalsIgnoreCase(power.name())) return null;
        // (some kept theirs: nothing to tell)
        if (power.oldName().equalsIgnoreCase(power.displayName())) return null;
        return power.oldName();
    }

    /** Saves a player's power again under its current name (see renamedFrom). Nothing else changes. */
    public void saveNewName(Player p) {
        Power power = get(p);
        if (power != null) p.getPersistentDataContainer().set(powerKey, PersistentDataType.STRING, power.name());
    }

    /**
     * Sets (or clears with null) a player's power. The abilities they chose are forgotten too, so a new power (a reroll,
     * or an admin giving one, even the same one again) starts with fresh choices.
     */
    public void set(Player p, Power power) {
        Power old = get(p);
        clearPassive(p, old);
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (power == null) pdc.remove(powerKey);
        else pdc.set(powerKey, PersistentDataType.STRING, power.name());
        castTimes.remove(p.getUniqueId());
        history.remove(p.getUniqueId());
        // 2.3.0: the next power says what it thinks of this one (FirstWords.meet)
        if (old != null) plugin.firstWords().lost(p, old);
        if (power != null && !isRolling(p)) refreshPassive(p);
    }

    /** "Ability 1", "Ability 2" or "Ultimate". */
    public static String slotLabel(int slot) {
        return Power.isUltimateSlot(slot) ? "Ultimate" : "Ability " + slot;
    }

    /** What this player has in a slot, or null if they have no power. */
    public AbilitySpec slotSpec(Player p, int slot) {
        Power power = get(p);
        return power == null ? null : spec(power, slot);
    }

    /** The name of what this player has in a slot ("Ability 2" or "Ultimate" without a power). */
    public String slotName(Player p, int slot) {
        AbilitySpec a = slotSpec(p, slot);
        return a != null ? a.name() : slotLabel(slot);
    }

    /**
     * Until 1.29.0 one power (EREBUS) had 5 abilities, and the keys a player picked for a power with 5 abilities were saved apart
     * (keys5). Every power has 3 now: such a player's own keys for ability 1, ability 2 and the ultimate move over
     * (their old keys for abilities 3 and 4 had no slot left). Anyone else's old 5-key set is simply removed.
     */
    public void moveOldKeys(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        // (2.10.0: what they had chosen, and what they were offered, from when players chose their abilities)
        pdc.remove(new NamespacedKey(plugin, "abilities"));
        pdc.remove(new NamespacedKey(plugin, "offer"));
        // (and that they were told, in 1.40.0, that Umbra is called Eclipse again)
        pdc.remove(new NamespacedKey(plugin, "eclipse-told"));
        String raw = pdc.get(keys5Key, PersistentDataType.STRING);
        if (raw == null) return;
        pdc.remove(keys5Key);
        if (get(p) != Power.EREBUS) return;
        Combo[] five = Combo.parse(raw, 5);
        if (five == null || five.length < 5) return;
        Combo[] three = {five[0], five[1], five[4]};
        pdc.set(keys3Key, PersistentDataType.STRING, Combo.format(three));
    }

    /** True if the player may use powers (mythicpowers.use). */
    public boolean canUse(Player p) { return p.hasPermission(USE_PERMISSION); }

    public boolean isRolling(Player p) { return rolling.contains(p.getUniqueId()); }

    public void setRolling(Player p, boolean value) {
        if (value) rolling.add(p.getUniqueId());
        else rolling.remove(p.getUniqueId());
    }

    // ------------------------------------------------------------------ HUD toggle

    public boolean hudEnabled(Player p) {
        Byte b = p.getPersistentDataContainer().get(hudKey, PersistentDataType.BYTE);
        if (b == null) return cfg().getBoolean("hud.enabled-by-default", true);
        return b == 1;
    }

    public void setHud(Player p, boolean on) {
        p.getPersistentDataContainer().set(hudKey, PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    /** True if the skill bar shows the player's keys under its tiles (/power hud keys; at first hud.keys). */
    public boolean hudKeys(Player p) {
        Byte b = p.getPersistentDataContainer().get(hudKeysKey, PersistentDataType.BYTE);
        return b == null ? cfg().getBoolean("hud.keys", true) : b == 1;
    }

    public void setHudKeys(Player p, boolean on) {
        p.getPersistentDataContainer().set(hudKeysKey, PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    /**
     * True if this player wants their orb at their side (/power orbs; at first everybody has it). Without it nobody sees one around them,
     * and none flares up when they cast. (A server can have no orbs at all: vfx.aura-shards.)
     */
    public boolean orbOn(Player p) {
        Byte b = p.getPersistentDataContainer().get(orbKey, PersistentDataType.BYTE);
        return b == null || b == 1;
    }

    public void setOrb(Player p, boolean on) {
        p.getPersistentDataContainer().set(orbKey, PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    /** True if light floats around this player, also when they cast nothing (/power particles; until they choose, vfx.ambient-particles). */
    public boolean particles(Player p) {
        Byte b = p.getPersistentDataContainer().get(particlesKey, PersistentDataType.BYTE);
        return b == null ? cfg().getBoolean("vfx.ambient-particles", true) : b == 1;
    }

    public void setParticles(Player p, boolean on) {
        p.getPersistentDataContainer().set(particlesKey, PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    /** True if this player sees their own orb in the corner of their view (/power orbs view; at first vfx.aura-orb-own-view). */
    public boolean orbView(Player p) {
        Byte b = p.getPersistentDataContainer().get(orbViewKey, PersistentDataType.BYTE);
        return b == null ? cfg().getBoolean("vfx.aura-orb-own-view", true) : b == 1;
    }

    public void setOrbView(Player p, boolean on) {
        p.getPersistentDataContainer().set(orbViewKey, PersistentDataType.BYTE, (byte) (on ? 1 : 0));
    }

    // ------------------------------------------------------------------ keybinds (/power -> Controls)

    /** True if players may pick their own keys in /power -> Controls (controls.custom-keybinds). */
    public boolean customKeys() {
        return cfg().getBoolean("controls.custom-keybinds", true);
    }

    /**
     * How this player casts each ability of a power with this many abilities: the keys they picked themselves, else the
     * server's (controls.layout), or for a player without a swap-hands key (Bedrock Edition, Java 1.8) the keys they
     * have (controls.bedrock-keys). The array may be shared, so don't change it.
     */
    public Combo[] combos(Player p, int abilityCount) {
        if (p != null && customKeys()) {
            Combo[] own = ownCombos(p, abilityCount);
            if (own != null) return own;
        }
        if (p != null && !Clients.hasSwapKey(p)) return Power.bedrockCombos(abilityCount);
        return Power.defaultCombos(abilityCount);
    }

    public Combo[] combos(Player p, Power power) {
        return combos(p, power.abilityCount());
    }

    /** The key this player casts one ability with. */
    public Combo combo(Player p, Power power, int slot) {
        Combo[] c = combos(p, power);
        return c[Math.max(1, Math.min(c.length, slot)) - 1];
    }

    /** True if this player picked their own keys for powers with this many abilities. */
    public boolean hasOwnCombos(Player p, int abilityCount) {
        return customKeys() && ownCombos(p, abilityCount) != null;
    }

    /**
     * Gives one ability a new key. If another ability had that key, the two swap keys, so one key never casts two
     * abilities. Combo.NONE takes the key away (that ability is then only cast with /power cast).
     */
    public void setCombo(Player p, Power power, int slot, Combo combo) {
        int count = power.abilityCount();
        if (combo == null || slot < 1 || slot > count) return;
        Combo[] keys = combos(p, count).clone();
        Combo old = keys[slot - 1];
        if (combo != Combo.NONE) {
            for (int i = 0; i < keys.length; i++) {
                if (i != slot - 1 && keys[i] == combo) keys[i] = old;
            }
        }
        keys[slot - 1] = combo;
        p.getPersistentDataContainer().set(keysKey(count), PersistentDataType.STRING, Combo.format(keys));
    }

    /** Back to the server's keys (controls.layout) for powers with this many abilities. */
    public void resetCombos(Player p, int abilityCount) {
        p.getPersistentDataContainer().remove(keysKey(abilityCount));
    }

    private Combo[] ownCombos(Player p, int abilityCount) {
        String raw = p.getPersistentDataContainer().get(keysKey(abilityCount), PersistentDataType.STRING);
        if (raw == null) return null;
        Combo[] cached = comboCache.get(abilityCount + ":" + raw);
        if (cached != null) return cached;
        Combo[] parsed = Combo.parse(raw, abilityCount);
        if (parsed != null && comboCache.size() < 512) comboCache.put(abilityCount + ":" + raw, parsed);
        return parsed;
    }

    private NamespacedKey keysKey(int abilityCount) {
        return abilityCount >= 5 ? keys5Key : keys3Key;
    }

    // ------------------------------------------------------------------ kills & unlocks

    public int kills(Player p) {
        Integer k = p.getPersistentDataContainer().get(killsKey, PersistentDataType.INTEGER);
        return k == null ? 0 : k;
    }

    public void setKills(Player p, int kills) {
        p.getPersistentDataContainer().set(killsKey, PersistentDataType.INTEGER, Math.max(0, kills));
    }

    /**
     * Kills needed to use a slot (1, 2 or 3 = the ultimate). powers.<id>.unlock-kills
     * (a list, one number per slot) wins; otherwise unlock.ability-2-kills / unlock.ultimate-kills are used.
     */
    public int requiredKills(Power power, int slot) {
        if (power == null || slot <= 1) return 0;
        String path = "powers." + power.id() + ".unlock-kills";
        if (cfg().isList(path)) {
            List<Integer> list = cfg().getIntegerList(path);
            if (slot - 1 < list.size()) return Math.max(0, list.get(slot - 1));
        }
        int ab2 = Math.max(0, cfg().getInt("unlock.ability-2-kills", 5));
        int ult = Math.max(0, cfg().getInt("unlock.ultimate-kills", 20));
        return Power.isUltimateSlot(slot) ? ult : ab2;
    }

    public boolean unlocked(Player p, int slot) {
        Power power = get(p);
        return power != null && kills(p) >= requiredKills(power, slot);
    }

    /**
     * Counts a kill unless the same killer already got credit for this victim recently (anti kill-farming).
     * @return true if it counted
     */
    public boolean tryCountKill(Player killer, UUID victim) {
        int minutes = cfg().getInt("unlock.same-victim-cooldown-minutes", 5);
        String key = killer.getUniqueId() + ":" + victim;
        long now = System.currentTimeMillis();
        long window = Math.max(0, minutes) * 60_000L;
        // forget kills older than the cooldown, so the list doesn't keep growing
        lastKillPair.values().removeIf(t -> now - t >= window);
        Long last = lastKillPair.get(key);
        if (minutes > 0 && last != null && now - last < window) return false;
        if (minutes > 0) lastKillPair.put(key, now);
        setKills(killer, kills(killer) + 1);
        return true;
    }

    // ------------------------------------------------------------------ cooldowns & silence

    /**
     * Remaining cooldown in seconds for a slot: its cooldown in config.yml (right now, so a change made while
     * it is recharging counts straight away) minus the time since it was cast.
     */
    public double remaining(Player p, int slot) {
        long[] at = castTimes.get(p.getUniqueId());
        if (at == null || slot < 1 || slot > at.length || at[slot - 1] == 0) return 0;
        Power power = get(p);
        if (power == null || slot > power.abilityCount()) return 0;
        long readyAt = at[slot - 1] + Math.round(cooldownSeconds(power, slot) * 1000);
        return Math.max(0, (readyAt - System.currentTimeMillis()) / 1000.0);
    }

    public void resetCooldowns(Player p) {
        castTimes.remove(p.getUniqueId());
    }

    public void silence(Player p, int ticks) {
        long until = System.currentTimeMillis() + ticks * 50L;
        silencedUntil.merge(p.getUniqueId(), until, Math::max);
    }

    public double silenceRemaining(Player p) {
        Long until = silencedUntil.get(p.getUniqueId());
        if (until == null) return 0;
        double rem = (until - System.currentTimeMillis()) / 1000.0;
        if (rem <= 0) {
            silencedUntil.remove(p.getUniqueId());
            return 0;
        }
        return rem;
    }

    // ------------------------------------------------------------------ casting

    /** True while the ability being cast right now missed (set by Cast.miss, read in cast). */
    private boolean castMissed;

    /** The ability being cast right now found nobody to aim at, but still uses its cooldown (see Cast.miss). */
    public void castMissed() {
        castMissed = true;
    }

    public void cast(Player p, int slot) {
        if (!canUse(p)) {
            flash(p, Component.text("✖ You don't have permission to use powers.", NamedTextColor.RED), 30);
            return;
        }
        if (!worldEnabled(p.getWorld())) {
            flash(p, Component.text("✖ " + offReason(p.getWorld()), NamedTextColor.RED), 30);
            return;
        }
        Power power = get(p);
        if (power == null) {
            flash(p, Component.text("✖ You don't have a power yet! Use /power roll", NamedTextColor.RED), 40);
            return;
        }
        if (slot < 1 || slot > power.abilityCount()) return;
        if (isRolling(p) || p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return;

        double sil = silenceRemaining(p);
        if (sil > 0) {
            // (2.7.0: the bar above the hotbar shows what is wrong with a key, and only a player without it gets it in words)
            if (!plugin.hud().deny(p, slot, "")) {
                flash(p, Component.text("⛔ Your powers are silenced! (" + Text.seconds(sil) + ")", NamedTextColor.RED), 20);
            }
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
            return;
        }

        if (kills(p) < requiredKills(power, slot)) {
            int need = requiredKills(power, slot);
            int more = need - kills(p);
            if (!plugin.hud().deny(p, slot, more + (more == 1 ? " more kill" : " more kills"))) {
                flash(p, Component.text("⛓ ", NamedTextColor.GRAY)
                        .append(Component.text(slotName(p, slot), power.theme().text()))
                        .append(Component.text(" is locked: get " + need + " player kills (" + kills(p) + "/" + need + ")",
                                NamedTextColor.GRAY)), 40);
            }
            Sounds.playTo(p, Sound.BLOCK_CHEST_LOCKED, 0.7f, 1.0f);
            return;
        }
        AbilitySpec spec = spec(power, slot);
        if (!abilityEnabled(power, slot)) {
            if (!plugin.hud().deny(p, slot, "Turned off here")) {
                flash(p, Component.text("⛔ ", NamedTextColor.RED)
                        .append(Component.text(spec.name(), power.theme().text()))
                        .append(Component.text(" is turned off on this server.", NamedTextColor.GRAY)), 40);
            }
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
            return;
        }
        double rem = remaining(p, slot);
        if (rem > 0) {
            if (!plugin.hud().deny(p, slot, "")) {
                flash(p, Component.text("⌛ ", NamedTextColor.GRAY)
                        .append(Component.text(spec.name(), power.theme().text()))
                        .append(Component.text(" is on cooldown: " + Text.seconds(rem), NamedTextColor.GRAY)), 20);
            }
            Sounds.playTo(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
            return;
        }

        double fx = fx(power);
        boolean ok;
        castMissed = false;
        try {
            ok = plugin.engine().cast(p, power, spec, slot, fx);
        } catch (RuntimeException | LinkageError ex) {
            plugin.getLogger().log(Level.WARNING, "Error while casting " + spec.name(), ex);
            ok = false;
        }
        // 1.39.0: an ability aimed at nobody still uses its cooldown (abilities.cooldown-on-miss, Cast.miss), but it
        // gets no cast effects: nothing was cast
        boolean missed = castMissed;
        castMissed = false;
        if (!ok) return;
        // the cooldown starts the moment it is cast and lasts exactly its cooldown in config.yml (see remaining)
        castTimes.computeIfAbsent(p.getUniqueId(), k -> new long[MAX_SLOTS])[slot - 1] = System.currentTimeMillis();
        if (missed || !cfg().getBoolean("vfx.cast-effects", true)) return;
        try {
            plugin.displays().castFx(p, power, spec, spec.ultimate(), fx);
        } catch (RuntimeException | LinkageError ex) {
            // (only its looks: the ability goes on, and its cooldown has begun)
            plugin.getLogger().log(Level.WARNING, "Error in the effects of " + spec.name(), ex);
        }
    }

    // ------------------------------------------------------------------ action bar flash messages

    public void flash(Player p, Component message, int ticks) {
        flashes.put(p.getUniqueId(), new Flash(message, System.currentTimeMillis() + ticks * 50L));
        p.sendActionBar(message);
    }

    /** Takes a flash message away now, so the HUD shows again. */
    public void clearFlash(Player p) {
        flashes.remove(p.getUniqueId());
    }

    public Component activeFlash(Player p) {
        Flash f = flashes.get(p.getUniqueId());
        if (f == null) return null;
        if (f.until() < System.currentTimeMillis()) {
            flashes.remove(p.getUniqueId());
            return null;
        }
        return f.message();
    }

    // ------------------------------------------------------------------ passives

    public void refreshPassive(Player p) {
        Power power = get(p);
        boolean active = power != null && !isRolling(p) && passiveOn(power) && worldEnabled(p.getWorld());
        List<Passive.Buff> buffs = active ? passiveBuffs(power) : List.of();
        // Take away passive effects the player shouldn't have (anymore): their power changed, its passive was edited
        // or turned off, or an older version gave it (like the Jump Boost Astral and Nebula had before 1.7.1).
        Set<PotionEffectType> keep = new HashSet<>();
        for (Passive.Buff b : buffs) keep.add(b.type());
        clearPassiveEffects(p, keep);
        if (!active) return;
        Passive pa = power.passive();
        for (Passive.Buff b : buffs) {
            boolean nv = b.type().equals(PotionEffectType.NIGHT_VISION);
            int threshold = nv ? 240 : 60;
            int duration = nv ? 600 : 200;
            PotionEffect cur = p.getPotionEffect(b.type());
            // Given when it is missing, about to run out, or there is only a weaker one (2.4.0: a Strength I potion kept the
            // passive's Strength II away until it ran out; now Minecraft keeps the potion underneath). A stronger one stays.
            if (cur == null || cur.getAmplifier() < b.amplifier()
                    || (cur.getAmplifier() == b.amplifier() && !cur.isInfinite() && cur.getDuration() < threshold)) {
                p.addPotionEffect(new PotionEffect(b.type(), duration, b.amplifier(), true, false, false));
            }
        }
        switch (pa.special()) {
            case PHOTOSYNTHESIS -> {
                // 1.34.0: it heals straight away instead of giving Regeneration (no power gives a Minecraft effect).
                // This runs every 2 seconds (HudTask), so it is half a heart every 2 seconds in sunlight.
                long time = p.getWorld().getTime();
                boolean day = time < 12300 || time > 23850;
                if (day && !p.getWorld().hasStorm() && p.getLocation().getBlock().getLightFromSky() >= 14 && !p.isDead()) {
                    double max = Combat.maxHealth(p);
                    if (p.getHealth() < max) p.setHealth(Math.min(max, p.getHealth() + 1.0));
                }
            }
            case POISON_IMMUNE -> {
                if (p.hasPotionEffect(PotionEffectType.POISON)) p.removePotionEffect(PotionEffectType.POISON);
            }
            default -> { }
        }
    }

    /** Removes every potion effect a passive gave (used when the power changes or powers are off in a world). */
    public void clearPassive(Player p, Power old) {
        clearPassiveEffects(p, Set.of());
    }

    /**
     * Removes potion effects that came from a passive, except the ones in keep. Passive effects are hidden (ambient,
     * no particles, no icon), so potions, beacons and ability effects are never touched.
     */
    private void clearPassiveEffects(Player p, Set<PotionEffectType> keep) {
        for (PotionEffect e : p.getActivePotionEffects()) {
            if (!e.isAmbient() || e.hasParticles() || e.hasIcon()) continue;
            if (keep.contains(e.getType()) || !Passive.isPassiveEffect(e.getType())) continue;
            p.removePotionEffect(e.getType());
        }
    }

    public boolean rebirthReady(Player p) {
        Long at = rebirthReadyAt.get(p.getUniqueId());
        return at == null || at <= System.currentTimeMillis();
    }

    /** Ashborn: seconds until the next rebirth works (0 = it works now). For the bar above the hotbar. */
    public double rebirthRemaining(Player p) {
        Long at = rebirthReadyAt.get(p.getUniqueId());
        if (at == null) return 0;
        return Math.max(0, (at - System.currentTimeMillis()) / 1000.0);
    }

    public void useRebirth(Player p, int seconds) {
        long now = System.currentTimeMillis();
        // cooldowns that are already over are forgotten (kept after logout, so relogging doesn't reset one)
        rebirthReadyAt.values().removeIf(t -> t <= now);
        rebirthReadyAt.put(p.getUniqueId(), now + seconds * 1000L);
    }

    // ------------------------------------------------------------------ Aeon's timeline (Yesterday)

    public void recordHistory(Player p, Power power) {
        if (power != Power.AEON) return;
        // (on the respawn screen there is nothing to remember)
        if (p.isDead()) {
            forgetHistory(p);
            return;
        }
        // as far back as Yesterday reaches (its duration in config.yml), at least 6 seconds
        long keep = Math.max(6000, spec(power, 2).duration() * 50L + 1000);
        Deque<Snapshot> d = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        d.addLast(new Snapshot(p.getLocation(), p.getHealth(), now));
        while (!d.isEmpty() && now - d.peekFirst().time() > keep) d.pollFirst();
    }

    /** The timeline starts over: a player died, and nobody comes running from before that. */
    public void forgetHistory(Player p) {
        history.remove(p.getUniqueId());
    }

    /** Snapshots from ~ms ago up to now (oldest first). Empty if there is no usable history. */
    public List<Snapshot> history(Player p, long ms) {
        Deque<Snapshot> d = history.get(p.getUniqueId());
        if (d == null || d.isEmpty()) return List.of();
        long target = System.currentTimeMillis() - ms;
        List<Snapshot> out = new ArrayList<>();
        Snapshot start = null;
        for (Snapshot s : d) {
            if (s.time() <= target) start = s;
        }
        if (start == null) {
            start = d.peekFirst();
            if (System.currentTimeMillis() - start.time() < 700) return List.of();
        }
        boolean collecting = false;
        for (Snapshot s : d) {
            if (s == start) collecting = true;
            if (collecting) out.add(s);
        }
        return out;
    }

    // ------------------------------------------------------------------ rolling

    /**
     * How much a power counts when a power is rolled (0 = it can't be rolled). For the normal rarities that is its roll
     * weight: powers.<id>.roll-weight, else its rarity's weight in rarity-weights. A VoidBorn power shares the VoidBorn
     * chance with the other one by its roll-weight (or equally), and can't be rolled while that chance is 0.
     */
    public double weight(Power power) {
        return weight(cfg(), power);
    }

    /** The same, straight from a config (used for the comments in config.yml too). */
    public static double weight(Configuration cfg, Power power) {
        if (!cfg.getBoolean("powers." + power.id() + ".enabled", true)) return 0;
        double own = cfg.getDouble("powers." + power.id() + ".roll-weight", -1);
        if (power.rarity() == Rarity.SECRET) {
            if (secretChance(cfg) <= 0) return 0;
            return own < 0 ? 1.0 : own;
        }
        double w = own >= 0 ? own : cfg.getDouble("rarity-weights." + power.rarity().name(), power.rarity().defaultWeight());
        return Math.max(0, w);
    }

    /** The chance in percent that a roll lands on VoidBorn (rarity-weights.SECRET), from 0 to 100. */
    public static double secretChance(Configuration cfg) {
        double c = cfg.getDouble("rarity-weights." + Rarity.SECRET.name(), Rarity.SECRET.defaultWeight());
        return Math.max(0, Math.min(100, c));
    }

    /**
     * The chance (0 to 1) that a new roll lands on this power: VoidBorn gets its straight chance (rarity-weights.SECRET, in
     * percent) and every other power shares the rest by weight. A reroll never lands on the power you already have, so
     * for a reroll the other powers are a little more likely.
     */
    public double chance(Power power) {
        return chance(cfg(), power);
    }

    /** The same, straight from a config. */
    public static double chance(Configuration cfg, Power power) {
        double w = weight(cfg, power);
        if (w <= 0) return 0;
        double secret = 0;
        double normal = 0;
        for (Power p : Power.values()) {
            double x = weight(cfg, p);
            if (p.rarity() == Rarity.SECRET) secret += x;
            else normal += x;
        }
        double share = secretShare(cfg, secret > 0, normal > 0);
        return power.rarity() == Rarity.SECRET ? share * w / secret : (1 - share) * w / normal;
    }

    /** How much of every roll goes to VoidBorn (0 to 1), given whether it and the other rarities have powers to roll. */
    private static double secretShare(Configuration cfg, boolean anySecret, boolean anyNormal) {
        if (!anySecret) return 0;
        if (!anyNormal) return 1;
        return secretChance(cfg) / 100.0;
    }

    /** A random power for a roll, never the one to exclude (the player's current power) unless it's the only one. */
    public Power randomPower(Power exclude) {
        List<Power> pool = new ArrayList<>();
        for (Power p : Power.values()) if (weight(p) > 0) pool.add(p);
        if (pool.isEmpty()) pool.addAll(List.of(Power.values()));
        if (exclude != null && pool.size() > 1) pool.remove(exclude);
        // VoidBorn is decided first, with its own straight chance; the other rarities share the rest by weight
        List<Power> secret = new ArrayList<>();
        List<Power> normal = new ArrayList<>();
        for (Power p : pool) {
            if (p.rarity() == Rarity.SECRET) secret.add(p);
            else normal.add(p);
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double share = secretShare(cfg(), !secret.isEmpty(), !normal.isEmpty());
        return pick(share > 0 && rnd.nextDouble() < share ? secret : normal, rnd);
    }

    /** One power from the list, each as likely as its weight (all equally likely if none has a weight above 0). */
    private Power pick(List<Power> from, ThreadLocalRandom rnd) {
        double[] weights = new double[from.size()];
        double total = 0;
        for (int i = 0; i < from.size(); i++) {
            weights[i] = weight(from.get(i));
            total += weights[i];
        }
        if (total <= 0) return from.get(rnd.nextInt(from.size()));
        double roll = rnd.nextDouble(total);
        for (int i = 0; i < from.size(); i++) {
            roll -= weights[i];
            if (roll < 0) return from.get(i);
        }
        return from.get(from.size() - 1);
    }

    public void cleanup(Player p) {
        UUID id = p.getUniqueId();
        rolling.remove(id);
        flashes.remove(id);
        history.remove(id);
        // (a silence goes on while they are away, like a cooldown: until 2.6.0 leaving and coming back ended it)
        long now = System.currentTimeMillis();
        silencedUntil.values().removeIf(t -> t <= now);
    }
}
