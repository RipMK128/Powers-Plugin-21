package com.mythicpowers;

import com.mythicpowers.ability.AbilityEngine;
import com.mythicpowers.chat.FirstWords;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.combat.Trust;
import com.mythicpowers.command.PowerCommand;
import com.mythicpowers.config.ConfigCheck;
import com.mythicpowers.config.ConfigDocs;
import com.mythicpowers.fx.Aura;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.ParticleView;
import com.mythicpowers.fx.SoundPack;
import com.mythicpowers.gui.AdminGui;
import com.mythicpowers.gui.ConfigGui;
import com.mythicpowers.gui.GuiListener;
import com.mythicpowers.gui.PowersGui;
import com.mythicpowers.gui.RollManager;
import com.mythicpowers.hud.HudTask;
import com.mythicpowers.stats.Stats;
import com.mythicpowers.item.RerollCard;
import com.mythicpowers.listener.KeyCapture;
import com.mythicpowers.listener.PlayerListener;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Passive;
import com.mythicpowers.power.Power;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.format.NamedTextColor;
import com.mythicpowers.power.Rarity;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.mythicpowers.power.PowerManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MythicPowers extends JavaPlugin {

    /** What the game says when it asks players to take the resource pack (the default of sounds.prompt). */
    public static final String PACK_PROMPT = "MythicPowers Resource Pack: every power's own orbs, light, icons and sounds (about 6 MB).";

    private Displays displays;
    private Combat combat;
    private PowerManager powers;
    private AbilityEngine engine;
    private RollManager rolls;
    private PowersGui gui;
    private HudTask hud;
    private Aura aura;
    private RerollCard rerollCard;
    private ConfigGui configGui;
    private AdminGui adminGui;
    /** "Press a key" in /power keybinds. */
    private KeyCapture keyCapture;
    /** /power trust: whom each player's abilities leave alone. */
    private Trust trust;
    /** The resource pack with every power's own orb, the icons (2.1.0) and every sound (1.41.0), and who has it. */
    private SoundPack sounds;
    /** The effects as particles for players whose game can't show display entities (1.42.0: Bedrock, old Java). */
    private ParticleView particleView;
    /** 2.0.0: kill streaks, mastery and everyone's statistics (see Stats). */
    private Stats stats;
    /** 2.3.0: what a power says to a player who gets it. */
    private FirstWords firstWords;
    /**
     * True while config.yml has a mistake that YAML can't read. The plugin then keeps the settings it has
     * (the defaults, if it happened at startup) and never saves over the file, so a typo can't wipe it.
     */
    private boolean configBroken;
    /** Mistakes found in config.yml at the last load (ConfigCheck): shown in the console, on reload and in /power config. */
    private List<ConfigCheck.Problem> configProblems = List.of();
    /** Whether MythicPowers was on (plugin.enabled) at the last load, so a switch is noticed however it was made. */
    private boolean pluginWasOn = true;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configBroken = !configReadable();
        if (configBroken) {
            getLogger().severe("MythicPowers runs on its DEFAULT settings until config.yml is fixed. Your file was not changed.");
        }
        applyDefaults();
        // 2.1.0: every power's own orb and the icons, before anything shows one (they are in the resource pack: SoundPack)
        Heads.load(this);

        displays = new Displays(this);
        Fx.init(displays);
        particleView = new ParticleView(this, displays);
        aura = new Aura(this);
        trust = new Trust(this);
        combat = new Combat(this);
        powers = new PowerManager(this);
        stats = new Stats(this);
        engine = new AbilityEngine(this);
        rolls = new RollManager(this);
        gui = new PowersGui(this);
        rerollCard = new RerollCard(this);
        configGui = new ConfigGui(this);
        adminGui = new AdminGui(this);
        keyCapture = new KeyCapture(this);
        firstWords = new FirstWords(this);
        sounds = new SoundPack(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(sounds, this);
        pm.registerEvents(particleView, this);
        pm.registerEvents(combat, this);
        pm.registerEvents(rerollCard, this);
        pm.registerEvents(configGui, this);
        pm.registerEvents(adminGui, this);
        rerollCard.registerRecipe();
        pm.registerEvents(stats, this);
        pm.registerEvents(new PlayerListener(this), this);
        pm.registerEvents(new GuiListener(this), this);

        PowerCommand cmd = new PowerCommand(this);
        PluginCommand pc = getCommand("power");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        hud = new HudTask(this);
        hud.runTaskTimer(this, 20L, 2L);
        // the orbs, the icons and every sound are the plugin's own: the pack goes out to everyone online now, and on join
        sounds.start();

        for (Player p : Bukkit.getOnlinePlayers()) powers.applyWorld(p);
        if (pm.getPlugin("Multiverse-Core") != null) {
            getLogger().info("Multiverse-Core found: use /power settings to turn powers on or off per world.");
        }
        getLogger().info("MythicPowers enabled with " + Power.values().length + " powers.");
        pluginWasOn = powers.pluginOn();
        if (!pluginWasOn) {
            getLogger().warning("MythicPowers is turned OFF (plugin.enabled: false in config.yml): nobody can use powers. "
                    + "Turn it on with /power plugin on.");
        }
    }

    // ------------------------------------------------------------------ turning the whole plugin on and off

    /**
     * Turns MythicPowers on or off for the whole server (/power plugin on|off, or the switch at the top of /power config)
     * and saves it to config.yml (plugin.enabled), so it stays that way after a restart. The plugin stays loaded, so
     * nothing has to be deleted from the plugins folder. See pluginSwitched for what happens.
     */
    public void setPluginOn(boolean on) {
        getConfig().set("plugin.enabled", on);
        saveConfig();
        reloadAll();
    }

    /** True while MythicPowers is on (plugin.enabled). */
    public boolean pluginOn() {
        return powers == null || powers.pluginOn();
    }

    /**
     * What happens the moment MythicPowers is turned off or on, however that happened (the command, the settings menu,
     * Undo, or config.yml changed by hand and /power reload). Players keep their power, kills, picks, keys and trusted
     * players either way.
     * Off: rolls that are playing stop (the power they rolled stays theirs), the orbs and passive effects go away,
     * the power menus close for everyone but admins, and every key does its normal Minecraft job again. Abilities that
     * were already cast fade out by themselves and can't hurt anyone anymore.
     * On: passives and orbs come back, players without a power get their roll, and anyone with an ability to choose gets
     * the choice menu.
     */
    private void pluginSwitched(boolean on) {
        getLogger().info("MythicPowers was turned " + (on ? "ON." : "OFF (it stays loaded; /power plugin on turns it back on)."));
        if (!on) {
            rolls.shutdown();
            aura.removeAll();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            powers.applyWorld(p);
            if (on) {
                powers.flash(p, net.kyori.adventure.text.Component.text("✦ MythicPowers is on again", NamedTextColor.GREEN), 60);
                rolls.autoRollIfNeeded(p, 20L);
                continue;
            }
            keyCapture.cancel(p);
            powers.clearFlash(p);
            if (!p.hasPermission("mythicpowers.admin")) {
                Object top = p.getOpenInventory().getTopInventory().getHolder(false);
                if (top instanceof PowersGui.Holder) p.closeInventory();
            }
            p.sendActionBar(net.kyori.adventure.text.Component.text("✖ MythicPowers was turned off", NamedTextColor.GRAY));
        }
    }

    @Override
    public void onDisable() {
        if (hud != null) {
            hud.clear();
            try {
                hud.cancel();
            } catch (IllegalStateException ignored) {
            }
        }
        // 2.10.0: abilities that are going on end, so nobody stays unseen, small or big
        if (engine != null) engine.stop();
        if (rolls != null) rolls.shutdown();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (rerollCard != null) rerollCard.giveBack(p);
            // 2.7.0: an open menu closes. After a /reload nobody watched over it anymore, and its items could be taken out
            if (isMenu(p.getOpenInventory().getTopInventory().getHolder(false))) p.closeInventory();
        }
        if (rerollCard != null) rerollCard.unregisterRecipe();
        if (aura != null) aura.removeAll();
        if (stats != null) stats.close();
        if (displays != null) displays.cleanup();
        if (sounds != null) sounds.stop();
    }

    /** True for the holder of one of MythicPowers' own menus. */
    private static boolean isMenu(Object holder) {
        return holder instanceof PowersGui.Holder || holder instanceof ConfigGui.Holder
                || holder instanceof AdminGui.Holder || holder instanceof RerollCard.RecipeHolder;
    }

    public Aura aura() { return aura; }

    /** 2.7.0: the bar above the hotbar, and the news at the top of the screen. */
    public HudTask hud() { return hud; }

    /** 2.0.0: kill streaks, mastery and the statistics. */
    public Stats stats() { return stats; }

    /** 2.3.0: what a power says to a player who gets it. */
    public FirstWords firstWords() { return firstWords; }

    public SoundPack sounds() { return sounds; }

    public ParticleView particleView() { return particleView; }

    /**
     * Reloads config.yml from disk and re-applies everything.
     * @return false if config.yml has a mistake: then the settings already loaded are kept and the file is not touched
     */
    public boolean reloadAll() {
        boolean readable = configReadable();
        configBroken = !readable;
        if (readable) reloadConfig();
        applyDefaults(); // saves only if the file could be read
        // a changed pack setting sends the pack again the new way (or takes it away: sounds.pack-host none)
        if (sounds != null) sounds.reload();
        if (powers != null) {
            // disabled-worlds may have been edited by hand
            for (Player p : Bukkit.getOnlinePlayers()) powers.applyWorld(p);
            // so may plugin.enabled (or it was switched in /power config, or by /power plugin on|off)
            boolean on = powers.pluginOn();
            if (on != pluginWasOn) {
                pluginWasOn = on;
                pluginSwitched(on);
            }
        }
        if (rerollCard != null) rerollCard.registerRecipe();
        return readable;
    }

    /** True while config.yml can't be read: changes work, but are not saved. */
    public boolean configBroken() { return configBroken; }

    /** Tells an admin that a change works for now but could not be saved, because config.yml has a mistake. */
    public void warnIfUnsaved(CommandSender to) {
        if (!configBroken) return;
        to.sendMessage(Text.msg("This works for now but was NOT saved: config.yml has a mistake (see the console). "
                + "Fix the file, then run /power reload.", NamedTextColor.YELLOW));
    }

    /** Never writes over a config.yml that only failed to load because of a mistake in it. */
    @Override
    public void saveConfig() {
        if (configBroken) return;
        super.saveConfig();
    }

    /** False (with the reason in the console) if config.yml has a mistake that YAML can't read. */
    private boolean configReadable() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) return true;
        try {
            new YamlConfiguration().load(file);
            return true;
        } catch (IOException | InvalidConfigurationException ex) {
            getLogger().severe("config.yml has a mistake and can't be read, so it was not loaded or changed: " + ex.getMessage());
            getLogger().severe("Fix it (often a missing space after ':' or a wrong indent), then run /power reload.");
            return false;
        }
    }

    public RerollCard rerollCard() { return rerollCard; }
    public ConfigGui configGui() { return configGui; }
    public AdminGui adminGui() { return adminGui; }
    public KeyCapture keyCapture() { return keyCapture; }
    public Trust trust() { return trust; }

    /**
     * Writes a settings section for every power (and every ability) into config.yml,
     * plus any new options, without touching values the owner already changed.
     */
    public void applyDefaults() {
        FileConfiguration cfg = getConfig();
        // Every step below up to 1.25 works on the folders powers had before 1.26.0 renamed them all (powers.strikedown,
        // powers.chaos...): the 1.26.0 step moves them to the new names (Power.oldId -> Power.id).
        int version = cfg.getInt("config-version", 1);
        // Void was called Erebus from 1.26.0 to 1.33.0 and Oblivion in 2.10.0 and 2.10.1, Eclipse Umbra from 1.26.0 to 1.39.0 and Solaris in
        // 2.10.0 and 2.10.1. Their folders and the settings named after them get their own names first, so every step below finds them where
        // Power.id() says (see ownNames).
        if (version < 63) ownNames(cfg, version);
        // 1.2.0 rebuilt Eclipse as a 5-ability power. The 3-ability settings in an older
        // config.yml would override the new abilities, so they are replaced once (they have no ability 4).
        if (version < 24 && !cfg.contains("powers.eclipse.abilities.4", true)) cfg.set("powers.eclipse", null);
        // 1.3.0 made the top rarity's effects much stronger and 1.4.0 raised StrikeDown's again. A config.yml
        // from before still holds the old effect strengths; they are raised once, only if the owner never changed them.
        if (version < 2) {
            replaceOldDefault(cfg, "powers.void.vfx-intensity", 2.0, 3.0);
            replaceOldDefault(cfg, "powers.eclipse.vfx-intensity", 2.25, 3.0);
            replaceOldDefault(cfg, "powers.strikedown.vfx-intensity", 2.5, 6.0);
        }
        if (version < 3) {
            replaceOldDefault(cfg, "powers.strikedown.vfx-intensity", 4.5, 6.0);
            cfg.set("config-version", 3);
        }
        // 1.7.0 gave every power more visual effects and made abilities hit harder (with matching damage caps).
        if (version < 6) {
            replaceOldDefault(cfg, "vfx.intensity", 1.5, 2.0);
            replaceOldDefault(cfg, "damage.multiplier", 1.0, 1.5);
            replaceOldDefault(cfg, "damage.protection.max-per-hit", 8.0, 10.0);
            replaceOldDefault(cfg, "damage.protection.burst-cap", 14.0, 18.0);
            cfg.set("config-version", 6);
        }
        // 1.10.0: rarer powers hit much harder (and their max damage per hit grows with their rarity), and the burst
        // cap no longer shrinks hits to 0.1 hearts. Only settings still at their old defaults are changed.
        if (version < 7) {
            String rm = "damage.rarity-multipliers.";
            replaceOldDefault(cfg, rm + "COMMON", 0.9, 1.0);
            replaceOldDefault(cfg, rm + "RARE", 1.0, 1.2);
            replaceOldDefault(cfg, rm + "EPIC", 1.1, 1.4);
            replaceOldDefault(cfg, rm + "LEGENDARY", 1.2, 1.6);
            replaceOldDefault(cfg, rm + "MYTHIC", 1.35, 1.8);
            replaceOldDefault(cfg, rm + "VOIDBORN", 1.5, 2.0);
            String pr = "damage.protection.";
            replaceOldDefault(cfg, pr + "max-per-hit", 10.0, 8.0);
            replaceOldDefault(cfg, pr + "burst-cap", 18.0, 20.0);
            replaceOldDefault(cfg, pr + "burst-reduction", 0.7, 0.5);
            // the old comments in config.yml describe the old rules, so they are swapped for the new ones
            setComment(cfg, "damage.rarity-multipliers",
                    "Rarer powers hit harder: Common is the weakest, Voidborn the strongest. Every ability's damage is",
                    "multiplied by its power's rarity, and so is the max damage one hit can do (protection.max-per-hit).");
            setComment(cfg, pr + "max-per-hit",
                    "Max damage of one ability hit for a power with rarity multiplier 1.0 (8 = 4 hearts).",
                    "Rarer powers get this times their rarity multiplier: Common 4, Rare 4.8, Epic 5.6,",
                    "Legendary 6.4, Mythic 7.2 and Voidborn 8 hearts per hit. 0 = no limit.");
            setComment(cfg, pr + "burst-cap",
                    "After taking burst-cap ability damage within burst-window-seconds,",
                    "any more ability damage in that window is reduced by burst-reduction (0.5 = 50% less).");
            // (min-per-hit itself comes from the plugin's own config.yml: in hearts since 1.13.0)
            cfg.set("config-version", 7);
        }
        // 1.11.0 made Void the strongest power there is: harder, faster abilities, a real passive, a higher damage cap
        // and by far the most visual effects. Only Void settings still at their old defaults are changed.
        if (version < 8) {
            String v = "powers.void.";
            replaceOldDefault(cfg, v + "vfx-intensity", 3.0, defaultVfx(Power.EREBUS));
            // (since 1.13.0 this multiplier is part of each ability's damage, see convertDamage)
            replaceOldDefault(cfg, v + "damage-multiplier", 1.0, 1.25);
            String fx = v + "passive.effects";
            if (cfg.contains(fx, true) && cfg.isList(fx) && cfg.getStringList(fx).isEmpty()) {
                List<String> effects = new ArrayList<>();
                for (Passive.Buff buff : Power.EREBUS.passive().buffs()) effects.add(Passive.format(buff));
                cfg.set(fx, effects);
            }
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal, 2.0 = double (default).",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Lower it if a big fight makes players lag.");
            setComment(cfg, "damage.protection.max-per-hit",
                    "Max damage of one ability hit for a power with rarity multiplier 1.0 (8 = 4 hearts).",
                    "Rarer powers get this times their rarity multiplier: Common 4, Rare 4.8, Epic 5.6,",
                    "Legendary 6.4, Mythic 7.2 and Voidborn 8 hearts per hit. A power whose own damage-multiplier",
                    "is above 1 gets that much more too (Void: 1.25, so 10 hearts). 0 = no limit.");
            cfg.set("config-version", 8);
        }
        // Void's passive briefly also had Resistance I and Regeneration I; they were taken out again. A config.yml that
        // still has exactly that old list gets the new one (a list the owner changed is left alone).
        if (version < 9) {
            String fx = "powers.void.passive.effects";
            List<String> old = List.of("SPEED 2", "STRENGTH 3", "RESISTANCE 1", "REGENERATION 1", "FIRE_RESISTANCE 1");
            if (cfg.contains(fx, true) && cfg.getStringList(fx).equals(old)) {
                List<String> effects = new ArrayList<>();
                for (Passive.Buff buff : Power.EREBUS.passive().buffs()) effects.add(Passive.format(buff));
                cfg.set(fx, effects);
            }
            cfg.set("config-version", 9);
        }
        // 1.12.0: the effects made big fights lag. The per-tick limits are much lower and a new limit caps how many
        // effects can be on screen at once. Only limits still at their old defaults are lowered.
        if (version < 10) {
            replaceOldDefault(cfg, "vfx.max-sparks-per-tick", 500, 150);
            replaceOldDefault(cfg, "vfx.void-extra-sparks-per-tick", 1000, 100);
            replaceOldDefault(cfg, "vfx.custom-particles-per-tick", 250, 100);
            if (!cfg.contains("vfx.max-live-effects", true)) cfg.set("vfx.max-live-effects", 2000);
            setComment(cfg, "vfx.custom-particles-per-tick",
                    "Max custom light motes created per tick for the whole server (keeps huge fights smooth).");
            setComment(cfg, "vfx.max-sparks-per-tick",
                    "Max sparks of light made per tick for the whole server (the flying sparks in bursts, shockwaves and trails).",
                    "Every spark is a small entity sent to every player nearby, so extra ones are skipped to stop lag.",
                    "Lower it if big fights lag, raise it for even more effects. 0 = no limit.");
            setComment(cfg, "vfx.void-extra-sparks-per-tick",
                    "Void is the strongest power and has by far the most effects: once max-sparks-per-tick is used up,",
                    "Void's bursts and shockwaves may still make this many more per tick. 0 = no extra.");
            setComment(cfg, "vfx.max-live-effects",
                    "Max small effects (sparks, motes, glows) on screen at once in the whole server. When there are this many,",
                    "new ones are skipped until some fade. This is what stops huge fights from lagging. 0 = no limit.");
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal, 2.0 = double (default).",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Above 2.0 the effects grow more slowly",
                    "(Void's 20 makes about 6x the sparks of 1.0, not 20x). Lower it if a big fight makes players lag.");
            cfg.set("config-version", 10);
        }
        // 1.13.0: damage and cooldowns are simply what config.yml says (see convertDamage)
        if (version < 11) {
            convertDamage(cfg);
            cfg.set("config-version", 11);
        }
        // 1.15.0: nothing makes a hit bigger or smaller than its number anymore (see exactDamage)
        if (version < 12) {
            exactDamage(cfg);
            cfg.set("config-version", 12);
        }
        // 1.16.0: vfx.max-live-effects now also covers beams, pillars, flashes, floor glows and Void's black holes
        if (version < 13) {
            setComment(cfg, "vfx.max-live-effects",
                    "Max effects on screen at once in the whole server: sparks, motes and glows, and also beams, pillars, flashes,",
                    "floor glows and Void's black holes. When there are this many, new ones are skipped until some fade (only how",
                    "an ability looks, never what it does). This is what stops huge fights from lagging. 0 = no limit.");
            cfg.set("config-version", 13);
        }
        // 1.17.1: F swaps items between your hands like normal again, and abilities are cast by holding Shift and tapping
        // F (controls.layout: shift). The old controls, where F alone casts, are still there as controls.layout: classic.
        if (version < 15) {
            if (!cfg.contains("controls.layout", true)) cfg.set("controls.layout", "shift");
            setComment(cfg, "controls.swap-hands",
                    "true = abilities are cast with the Swap Item With Offhand key (F), in the layout below.",
                    "false = F never casts and always swaps hands; players use /power cast <slot> instead.");
            setComment(cfg, "controls.layout", CONTROLS_LAYOUT_COMMENT);
            cfg.set("config-version", 15);
        }
        // 1.18.0: every player can pick their own key for each ability with /power keybinds (controls.custom-keybinds),
        // and a double-tap of Shift, Shift + Jump and Shift + Sprint can cast too
        if (version < 16) {
            if (!cfg.contains("controls.custom-keybinds", true)) cfg.set("controls.custom-keybinds", true);
            setComment(cfg, "controls.swap-hands",
                    "true = keys cast abilities (the layout below, or each player's own keys).",
                    "false = no key casts and F always swaps hands; players use /power cast <slot> instead.");
            setComment(cfg, "controls.double-tap-ticks",
                    "How fast double/triple taps must be, in ticks (6 = 0.3 seconds). Also used for a double-tap of Shift.");
            setComment(cfg, "controls.layout", CONTROLS_LAYOUT_COMMENT);
            setComment(cfg, "controls.custom-keybinds", CUSTOM_KEYBINDS_COMMENT);
            cfg.set("config-version", 16);
        }
        // 1.19.0: /power trust. A player's abilities never hurt the players they trust (trust.enabled, trust.max-trusted)
        if (version < 17) {
            if (!cfg.contains("trust.enabled", true)) cfg.set("trust.enabled", true);
            if (!cfg.contains("trust.max-trusted", true)) cfg.set("trust.max-trusted", 0);
            setComment(cfg, "trust.enabled",
                    "true = players can trust other players with /power trust <name> (or /power -> Trusted Players).",
                    "Their abilities then never hurt the players they trust: no damage, effects, pulls or knockback,",
                    "and their pets are safe too. It works one way: the other player has to trust them back.",
                    "false = abilities hurt everyone again (the lists are kept for when you turn it back on).");
            setComment(cfg, "trust.max-trusted", "The most players one player can trust. 0 = no limit.");
            cfg.set("config-version", 17);
        }
        // 1.20.0: nothing one-shots and weaker powers hit harder. One cast never takes more than damage.max-per-cast
        // from a player, Common to Mythic hit harder (Common 3 instead of 2, Voidborn stays 4.5), Void and StrikeDown
        // have Strength I instead of III and II, and far fewer effects by default plus vfx.auto-reduce against lag.
        // Like every update, only numbers the owner never changed move to the new ones.
        if (version < 18) {
            replaceListIfOld(cfg, "powers.void.passive.effects",
                    List.of("SPEED 2", "STRENGTH 3", "FIRE_RESISTANCE 1"), passiveList(Power.EREBUS));
            replaceListIfOld(cfg, "powers.strikedown.passive.effects",
                    List.of("SPEED 2", "FIRE_RESISTANCE 1", "STRENGTH 2"), passiveList(Power.STARFALL));
            replaceOldDefault(cfg, "vfx.intensity", 2.0, 1.0);
            replaceOldDefault(cfg, "vfx.custom-particles-per-tick", 100, 40);
            replaceOldDefault(cfg, "vfx.custom-particle-spacing", 2, 3);
            replaceOldDefault(cfg, "vfx.max-sparks-per-tick", 150, 50);
            replaceOldDefault(cfg, "vfx.void-extra-sparks-per-tick", 100, 25);
            replaceOldDefault(cfg, "vfx.max-live-effects", 2000, 800);
            replaceOldDefault(cfg, "vfx.aura-orbs", 6, 3);
            if (!cfg.contains("damage.max-per-cast", true)) cfg.set("damage.max-per-cast", 7.0);
            if (!cfg.contains("vfx.auto-reduce", true)) cfg.set("vfx.auto-reduce", true);
            setComment(cfg, "damage.max-per-cast",
                    "The most one ability cast can take from one player, in hearts (a player has 10). Every hit of the cast counts",
                    "together (pulses, bolts, the final blast...), so no ability can kill a player from full health, but two can.",
                    "Mobs aren't limited. 0 = no limit.");
            setComment(cfg, "vfx.auto-reduce",
                    "true = when the server can't keep up, effects are cut down by themselves until it recovers: while a tick takes",
                    "40 ms or more on average every limit above is halved, from 50 ms (the server is behind) it is quartered and the",
                    "light that always floats around players pauses. Only how things look changes, never what abilities do.");
            setComment(cfg, "vfx.intensity",
                    "How much of every visual effect there is: 1.0 = normal (default), 2.0 = double.",
                    "From 1.8 up every power also gets extra layers (twin beams, double implosions, a halo on every cast).",
                    "Each power multiplies this by its own vfx-intensity (Eclipse 3.0, StrikeDown 6.0, Void 10.0).",
                    "The total is capped at 10, except Void, which goes up to 20. Above 2.0 the effects grow more slowly",
                    "(Void's 10 makes about 4.5x the sparks of a normal power). Lower it if a big fight makes players lag.");
            setComment(cfg, "vfx.aura-orbs",
                    "How many orbs circle each player (1-12), the same for every power. Every orb is an entity that follows its",
                    "player and is sent to everyone nearby, so fewer orbs = less lag where many players stand together.");
            cfg.set("config-version", 18);
        }
        // 1.21.0: twenty powers were taken out. Their settings are cleared once, so config.yml and /power config don't
        // keep folders for powers that no longer exist. Players who had one of them get a new spin (RollManager).
        if (version < 19) {
            for (String removed : REMOVED_IN_1_21) cfg.set("powers." + removed, null);
            setComment(cfg, "passives.heal-on-kill-hearts", "Blood: hearts healed per kill.");
            cfg.set("config-version", 19);
        }
        // 1.22.0: config.yml was rewritten to be easy to edit by hand: a header with the units and a table of contents,
        // numbered sections, and every setting says what it does and its default. A copy of the old file is kept
        // (config-before-1.22.yml), then the new explanations replace the old comments once. No value changes.
        if (version < 20) {
            backupConfig("config-before-1.22.yml");
            ConfigDocs.refreshComments(cfg);
            cfg.set("config-version", 20);
        }
        // 1.23.0: the roll became the Awakening (roll.style, roll.skippable, roll.dramatic-sky...).
        // The roll section's explanations (and the header's table of contents) are refreshed once; the new settings
        // get theirs from fillMissingComments below. No value changes.
        if (version < 21) {
            ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "reroll-card");
            cfg.set("config-version", 21);
        }
        // 1.24.0: 13 more keys players can pick for their abilities (/power keybinds). The controls section's
        // explanations list them, so they are refreshed once. No value changes.
        if (version < 22) {
            ConfigDocs.refreshComments(cfg, "controls");
            cfg.set("config-version", 22);
        }
        // 1.25.0: 18 more keys (the sprint key as a second modifier, double clicks, holding Shift): the controls
        // section's explanations list them, so they are refreshed once more. No value changes.
        if (version < 23) {
            ConfigDocs.refreshComments(cfg, "controls");
            cfg.set("config-version", 23);
        }
        // 1.26.0: every power has a new name (StrikeDown is Starfall, Chaos Pandora...). Every power's folder moves to its new name
        // with all its numbers; see renamePowers.
        if (version < 24) {
            backupConfig("config-before-1.26.yml");
            renamePowers(cfg);
            cfg.set("config-version", 24);
        }
        // 1.27.0: passives.spellweaver-cooldown-reduction is now passives.cooldown-reduction (the Spellweaver passive is Quickcast now)
        if (version < 25) {
            moveSetting(cfg, "passives.spellweaver-cooldown-reduction", "passives.cooldown-reduction");
            ConfigDocs.refreshComments(cfg, "damage.death-messages", "passives");
            cfg.set("config-version", 25);
        }
        // 1.28.0: Umbra and Starfall have 3 abilities like every Mythic power (they had 5), so their lists of kills are shorter
        // (see shrinkToThree). Also new: dying can reset a player's kills (unlock.reset-kills-on-death, off by default; its
        // explanation comes from fillMissingComments).
        if (version < 26) {
            shrinkToThree(cfg);
            ConfigDocs.refreshComments(cfg, "unlock");
            cfg.set("config-version", 26);
        }
        // 1.29.0: Erebus has 3 slots like every power (it had 5), so its old 5-number unlock-kills list is cut to 3 (see
        // threeSlots), and the explanations that still talked about 5 abilities are rewritten (comments only).
        if (version < 27) {
            threeSlots(cfg);
            ConfigDocs.refreshComments(cfg, "unlock", "ultimates", "controls", "effects");
            cfg.set("config-version", 27);
        }
        // 1.30.0: plugin.enabled turns all of MythicPowers on or off (/power plugin on|off) without removing it. The
        // header's table of contents gets its line; the setting itself and its explanation come from the defaults.
        if (version < 28) {
            ConfigDocs.refreshComments(cfg, "plugin");
            cfg.set("config-version", 28);
        }
        // 1.30.0 too: Bukkit adds a new section at the very end of an existing file, so plugin:
        // ended up at the bottom, under every power. Once, every section moves to where a new config.yml has it (plugin:
        // at the top). It runs below, after the new settings are in the file: see ConfigDocs.sortSections.
        // (Later updates bring new sections too, 1.39.0 abilities:, 1.41.0 sounds:, 2.0.0 ascension:, streaks: and mastery:,
        // 2.3.0 chat: and 2.6.0 first-words:, so it runs once more for every file older than that.)
        boolean sortSections = version < 54;
        if (version < 29) cfg.set("config-version", 29);
        // The first build of 1.31.0 had at most 5 hearts per cast, Wither and Poison level I and every Resistance protecting. A
        // config.yml it already updated (version 30) gets the real numbers, again only where nobody changed them.
        if (version == 30) {
            replaceOldDefault(cfg, "damage.max-per-cast", 5.0, 7.0);
            replaceOldDefault(cfg, "effects.wither-level", 1, 2);
            replaceOldDefault(cfg, "effects.poison-level", 1, 2);
            replaceOldDefault(cfg, "damage.resistance-protects", true, false);
            ConfigDocs.refreshComments(cfg, "damage.max-per-cast", "damage.resistance-protects", "effects.wither-seconds",
                    "effects.poison-seconds");
        }
        if (version < 31) cfg.set("config-version", 31);
        // 1.32.0: ten new powers (Bramble, Torrent, Miasma, Volt, Echo, Alchemist, Drakon, Reaper, Fenrir, Djinn). Their
        // folders and every ability's numbers come from the defaults below; the explanations that list powers by name
        // (rarity-weights, and the passives Reaper and Djinn now share) are refreshed once (comments only).
        if (version < 32) {
            ConfigDocs.refreshComments(cfg, "rarity-weights", "passives.heal-on-kill-hearts", "passives.cooldown-reduction");
            cfg.set("config-version", 32);
        }
        // 1.34.0: no passive gives a potion effect anymore (the new passives.potion-effects, off). The explanations that talk about
        // them are rewritten once (comments only).
        if (version < 33) {
            ConfigDocs.refreshComments(cfg, "plugin", "roll", "rarity-weights", "damage", "passives", "vfx");
            cfg.set("config-version", 33);
        }
        // 1.35.0: abilities give no potion effects anymore either (the new effects.potion-effects, off): not to the
        // players they hit and not to their caster. The effects section's explanations say which effects that turns
        // off and what Barriers and Frenzies do without them, so they are rewritten once (comments only).
        if (version < 34) {
            ConfigDocs.refreshComments(cfg, "effects");
            cfg.set("config-version", 34);
        }
        // 1.36.0: a new roll, the Reel of Fate (roll.style: reel), is the default. A server that still has the old
        // default (awakening) gets the reel once; one that picked the wheel keeps it, and awakening can be picked again.
        // The roll section's explanations are rewritten once (they describe the reel now).
        if (version < 35) {
            if ("awakening".equalsIgnoreCase(cfg.getString("roll.style", "awakening").trim())) cfg.set("roll.style", "reel");
            ConfigDocs.refreshComments(cfg, "roll");
            cfg.set("config-version", 35);
        }
        // 1.37.0: the orbs came alive (fx.Aura, fx.Orbit): every power flies them in its own pattern, each orb shows one
        // of the player's abilities (vfx.aura-orb-cooldowns) with a chime when it is ready (vfx.aura-orb-chime), casts
        // flare them out. The explanations of the orb settings are rewritten once (comments only; the two new settings
        // get theirs from fillMissingComments).
        if (version < 36) {
            ConfigDocs.refreshComments(cfg, "vfx.aura-shards", "vfx.aura-orbs", "vfx.aura-orb-distance");
            cfg.set("config-version", 36);
        }
        // 1.38.0: a new bar above the hotbar (hud.PowerBar): every ability's icon and a charge meter with lights,
        // flashes and a shining READY for the ultimate. compact and full are the new bar, and hud.style: classic is
        // the old text bar. The hud section's explanation of the styles is rewritten once (comments only).
        if (version < 37) {
            ConfigDocs.refreshComments(cfg, "hud");
            cfg.set("config-version", 37);
        }
        // 1.39.0: an ability aimed at someone that misses (nobody where you aimed) still goes on cooldown, in the new
        // abilities: section (abilities.cooldown-on-miss, on). The section is moved above powers: by sortSections below and
        // gets its explanation from fillMissingComments; this refreshes the list of sections at the top of the file.
        if (version < 38) {
            ConfigDocs.refreshComments(cfg, "abilities");
            cfg.set("config-version", 38);
        }
        // 1.40.0: twenty new powers came, five each for Legendary, Epic, Rare and Common (2.9.0 took them out again, see below). The
        // explanations that name powers by rarity are rewritten once (comments only).
        if (version < 39) {
            ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "passives", "vfx.intensity");
            cfg.set("config-version", 39);
        }
        // 1.41.0: every sound the plugin plays is its own (fx.Sounds, fx.SoundPack), in the new sounds: section. It is
        // moved above powers: by sortSections below and gets its explanations from fillMissingComments; this refreshes
        // the list of sections at the top of the file (powers: is number 16 now).
        if (version < 40) {
            ConfigDocs.refreshComments(cfg, "sounds");
            cfg.set("config-version", 40);
        }
        // 1.43.0: the Reel of Fate became a slot machine the player plays (roll.interactive: the lever and the stop), with
        // a near miss, a rarity climb, the power's name forged letter by letter and confetti. The roll section's
        // explanations are rewritten once (comments only; roll.interactive gets its own from fillMissingComments).
        if (version < 41) {
            ConfigDocs.refreshComments(cfg, "roll");
            cfg.set("config-version", 41);
        }
        // 1.44.0: a new roll, the Cards of Fate (roll.style: cards), is the default: the player picks one of five cards.
        // A server that still has the old default (reel) gets the cards once; one that picked awakening or wheel keeps
        // it, and reel can be picked again. The roll section's explanations are rewritten once (comments only).
        if (version < 42) {
            if ("reel".equalsIgnoreCase(cfg.getString("roll.style", "reel").trim())) cfg.set("roll.style", "cards");
            ConfigDocs.refreshComments(cfg, "roll");
            cfg.set("config-version", 42);
        }
        // 1.45.0: every power has as many orbs and no orb glows anymore (vfx.aura-orb-glow, new and off; it gets its explanation from
        // fillMissingComments). The explanations of the orb settings are rewritten once (comments only).
        if (version < 43) {
            ConfigDocs.refreshComments(cfg, "vfx.aura-orbs", "vfx.aura-orb-cooldowns", "vfx.glow-outlines");
            cfg.set("config-version", 43);
        }
        // 1.45.2: the MythicPowers Resource Pack has a red reverse card picture for the Reverse Card (custom model data
        // 7140 on paper). A server that still has the old default (0, no picture) gets it once; another number (a server's
        // own pack) stays. The explanations of the card's item and picture are rewritten once (comments only).
        if (version < 44) {
            if (cfg.getInt("reroll-card.custom-model-data", 0) == 0) {
                cfg.set("reroll-card.custom-model-data", com.mythicpowers.item.RerollCard.PACK_MODEL);
            }
            ConfigDocs.refreshComments(cfg, "reroll-card.material", "reroll-card.custom-model-data");
            cfg.set("config-version", 44);
        }
        // 1.45.3: Bedrock players see the card's picture too (through Geyser): its explanation says so (comments only).
        if (version < 45) {
            ConfigDocs.refreshComments(cfg, "reroll-card.custom-model-data");
            cfg.set("config-version", 45);
        }
        // 1.45.4: every orb looks the same (size, light, path) whatever its ability does; it only pops when the ability
        // is ready again. The explanation of vfx.aura-orb-cooldowns is rewritten once (comments only).
        if (version < 46) {
            ConfigDocs.refreshComments(cfg, "vfx.aura-orb-cooldowns");
            cfg.set("config-version", 46);
        }
        // 2.0.0 "Ascension": the ascension, streaks and mastery sections are new (the defaults come from config.yml inside the
        // jar, so they are written by copyDefaults), and the list at the top of the file names them now (2.5.0 took ascending out
        // again, see below)
        if (version < 47) {
            ConfigDocs.refreshComments(cfg);
            cfg.set("config-version", 47);
        }
        // 2.1.0: every power has its own 3D orb instead of a Minecraft head (power.Heads), in the same resource pack as the
        // sounds, and the pack goes through the game's own port (sounds.game-port, new). The orbs around players are a little
        // bigger so their shapes show, and the question the game asks names the orbs: both only where the old default still
        // is. The explanations that speak of the orbs and the pack are rewritten once (comments only).
        if (version < 48) {
            replaceOldDefault(cfg, "vfx.aura-orb-size", 0.28, 0.34);
            if ("MythicPowers Resource Pack: every power's own sounds (about 2 MB).".equals(cfg.getString("sounds.prompt", "").trim())) {
                cfg.set("sounds.prompt", PACK_PROMPT);
            }
            ConfigDocs.refreshComments(cfg, "sounds", "vfx.aura-shards", "vfx.aura-orb-size");
            cfg.set("config-version", 48);
        }
        // 2.2.0: every player has one orb at their left side now, which doesn't spin and points the way they look, instead of
        // three that circle them (fx.Aura; vfx.aura-orb-style, -side and -height are new and get their explanations from
        // fillMissingComments). One orb is bigger than one of three was: only where the old default still is. The
        // explanations of the other orb settings are rewritten once (comments only).
        if (version < 49) {
            replaceOldDefault(cfg, "vfx.aura-orb-size", 0.34, 0.65);
            ConfigDocs.refreshComments(cfg, "vfx.ambient-particles", "vfx.aura-shards", "vfx.aura-orbs", "vfx.aura-orb-size",
                    "vfx.aura-orb-distance", "vfx.aura-orb-cooldowns", "vfx.aura-orb-glow", "vfx.cast-crown", "vfx.glow-outlines");
            cfg.set("config-version", 49);
        }
        // 2.3.0: talking to your power, in the new chat: section (2.6.0 took it out again, see below)
        if (version < 50) cfg.set("config-version", 50);
        // 2.4.0: only the VoidBorn powers, Void and Eclipse, have a passive (Power.passiveByDefault), and it is four potion
        // effects: Fire Resistance II, Strength II, Speed II and Dolphin's Grace II. Every other power's passive is switched
        // off, whatever it was, so a server that already has a config.yml changes over once by itself. (A power that isn't in
        // the file yet gets the same from the defaults below.) The explanations of the section are rewritten (comments only).
        if (version < 51) {
            cfg.set("passives.enabled", true);
            cfg.set("passives.potion-effects", true);
            for (Power p : Power.values()) {
                String b = "powers." + p.id();
                if (!cfg.contains(b, true)) continue;
                cfg.set(b + ".passive.enabled", p.passiveByDefault());
                if (p.passiveByDefault()) cfg.set(b + ".passive.effects", passiveList(p));
            }
            ConfigDocs.refreshComments(cfg, "passives");
            cfg.set("config-version", 51);
        }
        // 2.5.0: powers heard their player's voice (chat.microphone)
        if (version < 52) cfg.set("config-version", 52);
        // 2.5.0: ascending is gone (souls, forms, wings, gifts), and with it the bounty on a streak and the experience for
        // ascending. Its settings leave the file too, or they would be reported as settings that don't exist
        if (version < 53) {
            cfg.set("ascension", null);
            cfg.set("streaks.bounty-souls", null);
            cfg.set("mastery.xp-per-ascension", null);
            ConfigDocs.refreshComments(cfg, "streaks", "mastery");
            cfg.set("config-version", 53);
        }
        // 2.6.0: nobody talks to their power anymore. What is left of the chat: section are the first words of a power, and they
        // have a section of their own, first-words:, with what the admin had set. sortSections below puts it in its place.
        if (version < 54) {
            if (cfg.contains("chat", true)) {
                cfg.set("first-words.enabled", cfg.getBoolean("chat.enabled", true) && cfg.getBoolean("chat.first-words", true));
                cfg.set("first-words.on-screen", cfg.getBoolean("chat.first-words-on-screen", true));
                cfg.set("first-words.sound", cfg.getBoolean("chat.sound", true));
                cfg.set("first-words.orb-speaks", cfg.getBoolean("chat.orb-speaks", true));
                cfg.set("chat", null);
            }
            ConfigDocs.refreshComments(cfg, "first-words");
            cfg.set("config-version", 54);
        }
        // 2.7.0: a skill bar with a tile for every ability (hud.TileBar, hud.style: tiles) instead of a line of text. A server that
        // still has the old default (compact) gets it by itself; players whose game can't show it keep the text.
        if (version < 55) {
            replaceOldDefault(cfg, "hud.style", "compact", "tiles");
            ConfigDocs.refreshComments(cfg, "hud");
            cfg.set("config-version", 55);
        }
        // 2.8.0: effects of real light (vfx.real-light) and an orb that rides its player (vfx.aura-orb-own-view): both are new and on.
        // The pack is bigger, so its question says so, if it is still the usual one; the explanations around them are rewritten.
        if (version < 56) {
            replaceOldDefault(cfg, "sounds.prompt", "MythicPowers Resource Pack: every power's own orbs, icons and sounds (about 3 MB).", PACK_PROMPT);
            ConfigDocs.refreshComments(cfg, "vfx", "sounds", "roll.style");
            cfg.set("config-version", 56);
        }
        // 2.9.0: thirty powers again. The twenty of 1.40.0 were taken out: a copy of the file is kept, then their folders leave it,
        // and the weights change so that every rarity stays as likely as it was (see thirtyPowers). Players who had one of them get a
        // new power for free (RollManager). The explanations that name powers are rewritten once (comments only).
        if (version < 57) {
            backupConfig("config-before-2.9.yml");
            thirtyPowers(cfg, version >= 39);
            // (the pack is smaller without their orbs and sounds)
            replaceOldDefault(cfg, "sounds.prompt", "MythicPowers Resource Pack: every power's own orbs, light, icons and sounds (about 5 MB).", PACK_PROMPT);
            ConfigDocs.refreshComments(cfg, "roll.signature-endings", "rarity-weights", "passives", "sounds.prompt");
            cfg.set("config-version", 57);
        }
        // 2.9.1: the light that was always around every player was off (2.9.3 turned it on again, see below)
        if (version < 58) cfg.set("config-version", 58);
        // 2.9.2: every player chooses for themselves whether they have an orb and light around them (/power orbs, /power particles). The
        // explanations of these settings say so (comments only).
        if (version < 59) {
            ConfigDocs.refreshComments(cfg, "vfx.auto-reduce", "vfx.aura-shards", "vfx.aura-orb-own-view", "vfx.aura-orb-cooldowns");
            cfg.set("config-version", 59);
        }
        // 2.9.3: the light is around every player again, like it always was, and whoever doesn't want it turns it off (/power particles).
        // 2.9.1 and 2.9.2 wrote false into the file by themselves, so it is true again there, and vfx.ambient-sparks, which they took
        // out, comes back (materialize). In an older file both are still what the admin wants.
        if (version < 60) {
            if (version >= 58) replaceOldDefault(cfg, "vfx.ambient-particles", false, true);
            ConfigDocs.refreshComments(cfg, "vfx.ambient-particles", "vfx.ambient-sparks");
            cfg.set("config-version", 60);
        }
        // 2.9.4: every power has the same cooldowns: 15 seconds for ability 1, 30 for ability 2 and 100 for the ultimate (abilities.
        // ability-1-cooldown...). An ability has one of its own only if somebody gives it one after that (see newAbilities).
        if (version < 61) {
            ConfigDocs.refreshComments(cfg, "abilities");
            cfg.set("config-version", 61);
        }
        // 2.10.0: ninety new abilities, three for every power, and nobody chooses them out of a longer list anymore (choices:). A copy of
        // the file is kept, then the old abilities leave it (see newAbilities). Eclipse's light is as grand as Void's.
        if (version < 62) {
            backupConfig("config-before-2.10.yml");
            newAbilities(cfg, version);
            replaceOldDefault(cfg, "powers.eclipse.vfx-intensity", 3.0, defaultVfx(Power.UMBRA));
            cfg.set("choices", null);
            // (what the abilities called Barrier gave their caster: none of the ninety is one)
            cfg.set("effects.barrier-resistance-level", null);
            // (the pack is bigger: it has the pictures and icons of ninety new abilities)
            replaceOldDefault(cfg, "sounds.prompt", "MythicPowers Resource Pack: every power's own orbs, light, icons and sounds (about 4 MB).", PACK_PROMPT);
            ConfigDocs.refreshComments(cfg, "plugin", "roll", "rarity-weights", "unlock", "damage", "ultimates", "effects", "passives", "abilities", "vfx", "first-words", "sounds");
            cfg.set("config-version", 62);
        }
        // 2.11.0: Void and Eclipse are VoidBorn again, the rarity with a chance of its own (rarity-weights.SECRET). Only a file of 2.10.0 or
        // 2.10.1, where they were Mythic, has to change for that (see voidBornAgain); a copy of it is kept.
        if (version < 63) {
            if (version == 62) {
                backupConfig("config-before-2.11.yml");
                voidBornAgain(cfg);
                ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "damage", "passives", "vfx", "first-words");
            }
            cfg.set("config-version", 63);
        }
        // Reverse Card (craftable reroll) - added for servers that already have a config.yml
        cfg.addDefault("reroll-card.enabled", true);
        cfg.addDefault("reroll-card.craftable", true);
        cfg.addDefault("reroll-card.material", "PAPER");
        cfg.addDefault("reroll-card.custom-model-data", com.mythicpowers.item.RerollCard.PACK_MODEL);
        // Void's own roll intro (1.11.0), and the extra share of sparks of the two powers with the grandest effects
        cfg.addDefault("roll.void-intro", true);
        cfg.addDefault("vfx.void-extra-sparks-per-tick", 25);
        // the most small effects on screen at once (1.12.0)
        cfg.addDefault("vfx.max-live-effects", 800);
        // which keys cast abilities (1.17.1): shift = F swaps hands like normal, Shift + F taps cast
        cfg.addDefault("controls.layout", "shift");
        // every player picks their own keys with /power keybinds (1.18.0)
        cfg.addDefault("controls.custom-keybinds", true);
        // /power trust (1.19.0)
        cfg.addDefault("trust.enabled", true);
        cfg.addDefault("trust.max-trusted", 0);
        // dying resets your kills, when the server wants that (1.28.0)
        cfg.addDefault("unlock.reset-kills-on-death", false);
        // all of MythicPowers on or off, without removing it (1.30.0, /power plugin on|off)
        cfg.addDefault("plugin.enabled", true);
        // the passives of Void and Eclipse are potion effects (2.4.0); abilities give none (1.35.0)
        cfg.addDefault("passives.potion-effects", true);
        cfg.addDefault("effects.potion-effects", false);
        // what Fenrir's True Form gives its caster while it lasts (1.29.0)
        cfg.addDefault("effects.frenzy-speed-level", 3);
        cfg.addDefault("effects.frenzy-strength-level", 1);
        cfg.addDefault("effects.frenzy-resistance-level", 1);
        // no one-shots, and effects that back off when the server lags (1.20.0)
        cfg.addDefault("damage.max-per-cast", 7.0);
        cfg.addDefault("vfx.auto-reduce", true);
        // effects of real light, and your own orb in the corner of your own view (2.8.0)
        cfg.addDefault("vfx.real-light", true);
        cfg.addDefault("vfx.aura-orb-own-view", true);
        // one orb at every player's left side instead of orbs that circle them (2.2.0)
        cfg.addDefault("vfx.aura-orb-style", "side");
        cfg.addDefault("vfx.aura-orb-side", "left");
        cfg.addDefault("vfx.aura-orb-height", 1.45);
        // the orb pops when an ability is ready again, with a chime (1.37.0)
        cfg.addDefault("vfx.aura-orb-cooldowns", true);
        cfg.addDefault("vfx.aura-orb-chime", true);
        cfg.addDefault("vfx.aura-orb-glow", false);
        // how long ability 1, ability 2 and the ultimate of every power take to recharge (2.9.4)
        cfg.addDefault("abilities.ability-1-cooldown", 15);
        cfg.addDefault("abilities.ability-2-cooldown", 30);
        cfg.addDefault("abilities.ultimate-cooldown", 100);
        // a missed aimed ability still uses its cooldown (1.39.0)
        cfg.addDefault("abilities.cooldown-on-miss", true);
        // every sound (1.41.0), orb and icon (2.1.0) is MythicPowers' own, sent to players in a resource pack
        cfg.addDefault("sounds.enabled", true);
        cfg.addDefault("sounds.pack-host", "auto");
        cfg.addDefault("sounds.game-port", true);
        cfg.addDefault("sounds.port", 8164);
        cfg.addDefault("sounds.address", "");
        cfg.addDefault("sounds.url", "");
        cfg.addDefault("sounds.prompt", PACK_PROMPT);
        cfg.addDefault("sounds.required", true);
        cfg.addDefault("sounds.fallback", "vanilla");
        cfg.addDefault("sounds.bedrock", "auto");
        // what a power says to a player who gets it (2.3.0)
        cfg.addDefault("first-words.enabled", true);
        cfg.addDefault("first-words.on-screen", true);
        cfg.addDefault("first-words.sound", true);
        cfg.addDefault("first-words.orb-speaks", true);
        // the Reel of Fate is played: a click pulls the lever and another stops the reel (1.43.0)
        cfg.addDefault("roll.interactive", true);
        // players on other Minecraft versions (1.42.0): the keys of those without F, and the effects as particles
        cfg.addDefault("controls.bedrock-keys", List.of("SHIFT_JUMP", "DOUBLE_JUMP", "DOUBLE_SHIFT"));
        cfg.addDefault("vfx.other-versions-particles", true);
        cfg.addDefault("vfx.other-versions-particle-limit", 60);
        for (Power p : Power.values()) {
            String b = "powers." + p.id();
            cfg.addDefault(b + ".enabled", true);
            cfg.addDefault(b + ".roll-weight", -1.0);
            // (Void and Eclipse make ten times the effects of a normal power and Starfall six times, on top of vfx.intensity)
            cfg.addDefault(b + ".vfx-intensity", defaultVfx(p));
            // kills needed for ability 2 and the ultimate: default = the unlock: section (every power has 3 slots)
            cfg.addDefault(b + ".unlock-kills", "default");
            // the passive: on/off (2.4.0: on for Void and Eclipse only) and its permanent potion effects, like "SPEED 2"
            cfg.addDefault(b + ".passive.enabled", p.passiveByDefault());
            List<String> effects = new ArrayList<>();
            for (Passive.Buff buff : p.passive().buffs()) effects.add(Passive.format(buff));
            cfg.addDefault(b + ".passive.effects", effects);
            // its two abilities and its ultimate
            for (int slot = 1; slot <= p.abilityCount(); slot++) {
                for (Map.Entry<String, Object> e : abilityDefaults(p.ability(slot)).entrySet()) cfg.addDefault(b + ".abilities." + slot + "." + e.getKey(), e.getValue());
            }
        }
        cfg.options().copyDefaults(true);
        // every setting is written into the file, with an explanation above and beside every power and ability
        ConfigDocs.materialize(cfg);
        if (sortSections) ConfigDocs.sortSections(cfg);
        // (2.8.0 put two new settings in the middle of vfx, 2.9.3 one that had been taken out, and two powers have their old names again:
        // what gets another name is at the end of its section at first)
        if (version < 63) for (String section : List.of("roll", "vfx", "powers")) ConfigDocs.sortKeys(cfg, section);
        // (and 2.9.4 three at the top of abilities)
        if (version < 61) ConfigDocs.sortKeys(cfg, "abilities");
        ConfigDocs.fillMissingComments(cfg);
        ConfigDocs.comment(cfg);
        saveConfig();
        checkConfig();
        Fx.configure(!"vanilla".equalsIgnoreCase(cfg.getString("vfx.style", "custom")),
                cfg.getInt("vfx.custom-particles-per-tick", 40),
                cfg.getInt("vfx.custom-particle-spacing", 3));
        Power.useShiftLayout(!"classic".equalsIgnoreCase(cfg.getString("controls.layout", "shift").trim()));
        // the keys players without a swap-hands key start with (1.42.0: Bedrock Edition and Java 1.8)
        Power.useBedrockKeys(cfg.getStringList("controls.bedrock-keys"));
        if (particleView != null) particleView.reload();
        if (powers != null) powers.reloadSettings();
    }

    /**
     * Looks for mistakes in config.yml (ConfigCheck) and writes them to the console, but only when they changed since the
     * last check, so changes made in /power config don't repeat the same warnings.
     */
    private void checkConfig() {
        List<ConfigCheck.Problem> found = configBroken ? List.of() : ConfigCheck.run(getConfig());
        if (found.equals(configProblems)) return;
        configProblems = List.copyOf(found);
        if (found.isEmpty()) return;
        getLogger().warning(found.size() + " problem" + (found.size() == 1 ? "" : "s")
                + " in config.yml (the default is used for each until it is fixed; /power config -> Problems shows them too):");
        for (ConfigCheck.Problem pr : found) getLogger().warning("  " + pr.path() + ": " + pr.message());
    }

    /** The mistakes found in config.yml the last time it was loaded (empty if there are none). */
    public List<ConfigCheck.Problem> configProblems() { return configProblems; }

    /** Keeps a copy of config.yml as it is on disk right now (before an update changes it). */
    private void backupConfig(String name) {
        File file = new File(getDataFolder(), "config.yml");
        if (configBroken || !file.isFile()) return;
        try {
            Files.copy(file.toPath(), new File(getDataFolder(), name).toPath(), StandardCopyOption.REPLACE_EXISTING);
            getLogger().info("Saved a copy of your old config.yml as " + name + ".");
        } catch (IOException ex) {
            getLogger().warning("Couldn't save a copy of config.yml (" + ex.getMessage() + ").");
        }
    }

    /** The comment above controls.layout (the same text as in the plugin's own config.yml). */
    private static final String[] CONTROLS_LAYOUT_COMMENT = {
            "The keys every player starts with. Players can change their own with /power keybinds.",
            "shift (default): F swaps hands like normal. Hold Shift and tap F once for ability 1,",
            "twice for ability 2, three times for the ultimate.",
            "classic: F alone casts too and can't swap hands. F = ability 1, Shift+F = ability 2,",
            "Shift+F F = ultimate."};

    /** The comment above controls.custom-keybinds (the same text as in the plugin's own config.yml). */
    private static final String[] CUSTOM_KEYBINDS_COMMENT = {
            "true = every player can pick their own key for each ability with /power keybinds (or /power -> Controls):",
            "\"Press a key\" saves whatever they press, or they pick from the list: Shift + F taps, F taps, Shift + 1-9,",
            "Shift + Q, Shift + left click, a double-tap of Shift, Shift + Jump, Shift + Sprint, or no key.",
            "Any other key (like R) works once they put a Minecraft control on it (Options -> Controls -> Key Binds).",
            "Their keys are saved and stay when they log out.",
            "false = everybody uses the layout above; /power keybinds only shows the keys."};

    /** The powers taken out in 1.21.0, as their folder names under powers: in config.yml. */
    private static final String[] REMOVED_IN_1_21 = {
            "astral", "tempest", "verdant", "tidal", "fate", "gorgon", "soul", "venom", "nebula", "abyss",
            "quantum", "nightmare", "prism", "anansi", "hydra", "quetzalcoatl", "anubis", "ouroboros", "banshee", "kitsune"
    };

    /** The powers that 1.40.0 added and 2.9.0 took out, by their rarity: their folder names under powers: in config.yml. */
    private static final Map<Rarity, List<String>> REMOVED_IN_2_9 = Map.of(
            Rarity.COMMON, List.of("spore", "hive", "forge", "reef", "crow"),
            Rarity.RARE, List.of("lodestone", "puppeteer", "sandman", "wisp", "ooze"),
            Rarity.EPIC, List.of("valkyrie", "siren", "minotaur", "wendigo", "clockwork"),
            Rarity.LEGENDARY, List.of("leviathan", "cerberus", "gryphon", "behemoth", "manticore"));

    /** The roll weights every server started with until 2.8.1. */
    private static final Map<Rarity, Integer> WEIGHTS_BEFORE_2_9 = Map.of(
            Rarity.COMMON, 40, Rarity.RARE, 28, Rarity.EPIC, 18, Rarity.LEGENDARY, 9, Rarity.MYTHIC, 4);

    /** Visual-effect intensity each power starts with: Void and Eclipse by far the most, then Starfall, then everyone else. */
    private static double defaultVfx(Power p) {
        return p.grand() ? 10.0 : p == Power.STARFALL ? 6.0 : 1.0;
    }

    /**
     * 1.26.0 (see applyDefaults): moves every power's folder (powers.strikedown -> powers.starfall...) and the settings named
     * after a power to the new names, keeping every number.
     */
    private static void renamePowers(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            moveFolder(cfg, "powers." + p.oldId(), "powers." + p.id());
        }
        moveSetting(cfg, "roll.strikedown-intro", "roll.starfall-intro");
        // VoidBorn (VOIDBORN then) has a straight chance in percent since 1.26.0, not a weight per power: 1 roll in 100
        cfg.set("rarity-weights.VOIDBORN", null);
        cfg.set("rarity-weights." + Rarity.SECRET.name(), Rarity.SECRET.defaultWeight());
        if (cfg.isList("roll.announce-rarities")) {
            List<String> names = new ArrayList<>();
            for (String s : cfg.getStringList("roll.announce-rarities")) {
                Rarity r = Rarity.fromName(s);
                String name = r != null ? r.name() : s;
                if (!names.contains(name)) names.add(name);
            }
            cfg.set("roll.announce-rarities", names);
        }
        // the explanations that name powers are rewritten once (comments only, no value changes)
        ConfigDocs.refreshComments(cfg, "roll", "rarity-weights", "unlock", "ultimates", "passives", "controls", "vfx");
    }

    /**
     * Void and Eclipse have been called a lot of things (see applyDefaults): their folders and the settings named after them get the names
     * they have now, keeping every number. Whichever name a file of its time (its config-version) really used comes first.
     */
    private static void ownNames(FileConfiguration cfg, int version) {
        for (String was : version >= 62 ? List.of("oblivion", "erebus") : version >= 24 && version < 33 ? List.of("erebus", "void") : List.of("void", "erebus")) {
            moveFolder(cfg, "powers." + was, "powers." + Power.EREBUS.id());
            moveSetting(cfg, "roll." + was + "-intro", "roll.void-intro");
            moveSetting(cfg, "vfx." + was + "-extra-sparks-per-tick", "vfx.void-extra-sparks-per-tick");
        }
        for (String was : version >= 62 ? List.of("solaris", "umbra") : version >= 24 && version < 39 ? List.of("umbra", "eclipse") : List.of("eclipse", "umbra")) {
            moveFolder(cfg, "powers." + was, "powers." + Power.UMBRA.id());
            moveSetting(cfg, "roll." + was + "-intro", "roll.eclipse-intro");
        }
    }

    /**
     * 2.11.0 (see applyDefaults): a file of 2.10.0 or 2.10.1 gets the VoidBorn rarity back. 2.10.0 had taken its chance and the weights of its
     * two powers out: if the file from before that is still there (config-before-2.10.yml), they are what they were in it. A weight that one
     * of them got next to all the other Mythic powers means nothing between the two of them.
     */
    private void voidBornAgain(FileConfiguration cfg) {
        File file = new File(getDataFolder(), "config-before-2.10.yml");
        YamlConfiguration before = file.isFile() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        double chance = before.getDouble("rarity-weights." + Rarity.SECRET.name(), Rarity.SECRET.defaultWeight());
        cfg.set("rarity-weights." + Rarity.SECRET.name(), chance);
        for (Power p : new Power[]{Power.EREBUS, Power.UMBRA}) {
            String weight = "powers." + p.id() + ".roll-weight";
            double was = before.getDouble(weight, -1);
            // (0 = never: unless 2.10.0 wrote that because nobody could get them anyway, somebody has turned this power off since)
            boolean off = cfg.getDouble(weight, -1) == 0 && chance > 0;
            cfg.set(weight, off ? 0.0 : was);
        }
        if (cfg.getStringList("roll.announce-rarities").equals(List.of("LEGENDARY", "MYTHIC"))) cfg.set("roll.announce-rarities", List.of("LEGENDARY", "MYTHIC", "SECRET"));
    }

    /** Where a power's folder is in the steps up to 1.25: under its old name, but these two have moved already (newNames). */
    private static String folderThen(Power p) {
        return p == Power.EREBUS || p == Power.UMBRA ? p.id() : p.oldId();
    }

    /** Gives a folder a new name and keeps everything in it (unless the new name is in the file already: then the old one just goes). */
    private static void moveFolder(FileConfiguration cfg, String from, String to) {
        if (from.equals(to) || !cfg.isConfigurationSection(from)) return;
        ConfigurationSection old = cfg.getConfigurationSection(from);
        if (old != null && !cfg.contains(to, true)) {
            for (String key : old.getKeys(true)) {
                if (old.isConfigurationSection(key)) continue;
                Object value = old.get(key);
                cfg.set(to + "." + key, value instanceof List<?> list ? new ArrayList<>(list) : value);
            }
        }
        cfg.set(from, null);
    }

    /**
     * 2.9.0 (see applyDefaults): the twenty powers of 1.40.0 leave the file. A weight counts once for every power of its rarity, so
     * without them a Mythic power would suddenly be almost twice as likely. That is why each weight goes up until its whole rarity is
     * as likely as before, also where the owner had changed numbers: 40 for each of eleven Common powers is 73 for each of six.
     * @param had true if the file is from a version with those powers (an older one keeps its numbers, unless they are the usual ones)
     */
    private static void thirtyPowers(FileConfiguration cfg, boolean had) {
        boolean usual = true;
        for (Map.Entry<Rarity, Integer> e : WEIGHTS_BEFORE_2_9.entrySet()) {
            if (cfg.getDouble("rarity-weights." + e.getKey().name(), e.getValue()) != e.getValue()) usual = false;
        }
        for (Map.Entry<Rarity, List<String>> e : REMOVED_IN_2_9.entrySet()) {
            String path = "rarity-weights." + e.getKey().name();
            double each = Math.max(0, cfg.getDouble(path, WEIGHTS_BEFORE_2_9.get(e.getKey())));
            // what the powers that go away counted for has to come from the ones that stay and have no weight of their own
            double lost = 0;
            for (String removed : e.getValue()) lost += weightBefore(cfg, removed, each);
            int stay = 0;
            for (Power p : Power.values()) {
                if (p.rarity() == e.getKey() && cfg.getBoolean("powers." + p.id() + ".enabled", true)
                        && cfg.getDouble("powers." + p.id() + ".roll-weight", -1) < 0) stay++;
            }
            if ((had || usual) && lost > 0 && stay > 0) {
                double now = each + lost / stay;
                if (now >= 10) cfg.set(path, (int) Math.round(now));
                else cfg.set(path, Math.round(now * 100) / 100.0);
            }
            for (String removed : e.getValue()) cfg.set("powers." + removed, null);
        }
    }

    /** What a power that is gone counted for in a roll: nothing if it was off, else its own roll-weight or its rarity's weight. */
    private static double weightBefore(FileConfiguration cfg, String id, double rarity) {
        if (!cfg.getBoolean("powers." + id + ".enabled", true)) return 0;
        double own = cfg.getDouble("powers." + id + ".roll-weight", -1);
        return own >= 0 ? own : rarity;
    }

    /** Gives a setting a new name and keeps its value (unless the new name is in the file already). */
    private static void moveSetting(FileConfiguration cfg, String from, String to) {
        if (from.equals(to) || !cfg.contains(from, true)) return;
        if (!cfg.contains(to, true)) cfg.set(to, cfg.get(from));
        cfg.set(from, null);
    }

    /**
     * 1.28.0 (see applyDefaults): Umbra and Starfall have 3 abilities instead of 5. A 5-number unlock-kills list keeps the numbers of
     * the abilities that were left ("default" if it was the old default).
     */
    private static void shrinkToThree(FileConfiguration cfg) {
        shrink(cfg, Power.UMBRA, 4);
        shrink(cfg, Power.STARFALL, 3);
    }

    /** @param second the ability that became ability 2 (ability 1 stayed, and number 5 became the ultimate) */
    private static void shrink(FileConfiguration cfg, Power p, int second) {
        String unlock = "powers." + p.id() + ".unlock-kills";
        if (!cfg.isList(unlock)) return;
        List<Integer> list = cfg.getIntegerList(unlock);
        if (list.equals(List.of(0, 5, 10, 15, 25))) {
            cfg.set(unlock, "default");
        } else if (list.size() >= 5) {
            cfg.set(unlock, List.of(list.get(0), list.get(second - 1), list.get(4)));
        }
    }

    /**
     * 1.29.0 (see applyDefaults): every power has 3 slots (one had 5). A 5-number unlock-kills list (that one's) becomes
     * "default" when it is still the old default [0, 5, 10, 15, 25]; otherwise it keeps the numbers of ability 1,
     * ability 2 and the ultimate (its first, second and last number). A longer list on any other power is cut the same way.
     */
    private static void threeSlots(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            String unlock = "powers." + p.id() + ".unlock-kills";
            if (!cfg.isList(unlock)) continue;
            List<Integer> list = cfg.getIntegerList(unlock);
            if (list.equals(List.of(0, 5, 10, 15, 25))) {
                cfg.set(unlock, "default");
            } else if (list.size() > Power.SLOTS) {
                cfg.set(unlock, List.of(list.get(0), list.get(1), list.get(list.size() - 1)));
            }
        }
    }

    /**
     * 2.10.0 (see applyDefaults): every power has three new abilities. The folders of the old ones (eight a power, ten for one) leave the
     * file. What the admin had set about how hard ability 1, ability 2 and the ultimate hit, whether they are on, and (since 2.9.4) a
     * cooldown of their own stays; names, sizes, times and effects are the new ones'.
     * @param version the file's: until 1.40.0 the damage meant something else, so the numbers of an older file start over
     */
    private static void newAbilities(FileConfiguration cfg, int version) {
        for (Power p : Power.values()) {
            String base = "powers." + p.id() + ".abilities";
            if (!cfg.isConfigurationSection(base)) continue;
            List<Map<String, Object>> old = new ArrayList<>();
            for (int slot = 1; slot <= p.abilityCount(); slot++) {
                // (Void's first ultimate was number 5)
                old.add(leaves(cfg, base + "." + (p == Power.EREBUS && Power.isUltimateSlot(slot) ? 5 : slot)));
            }
            cfg.set(base, null);
            for (int slot = 1; slot <= p.abilityCount(); slot++) {
                for (Map.Entry<String, Object> e : abilityDefaults(p.ability(slot)).entrySet()) {
                    boolean stays = switch (e.getKey()) {
                        case "enabled" -> true;
                        case "damage", "finale-damage" -> version >= 39;
                        case "cooldown" -> version >= 61;
                        default -> false;
                    };
                    cfg.set(base + "." + slot + "." + e.getKey(), stays ? old.get(slot - 1).getOrDefault(e.getKey(), e.getValue()) : e.getValue());
                }
            }
        }
    }

    /** An ability's settings in config.yml the way they start, in their order. Only what it uses is there. */
    private static Map<String, Object> abilityDefaults(AbilitySpec a) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", true);
        out.put("name", a.name());
        // in hearts: exactly what one hit does, and the big last blow of an ability that ends with one
        out.put("damage", a.damage() / 2);
        if (a.hasFinale()) out.put("finale-damage", a.finaleDamage() / 2);
        // in seconds, counted from the cast; -1 = the same as in every power (abilities.ability-1-cooldown...)
        out.put("cooldown", -1.0);
        if (a.radiusHelp() != null) out.put("radius", a.radius());
        if (a.rangeHelp() != null) out.put("range", a.range());
        if (a.durationHelp() != null) out.put("duration", a.duration());
        // what it does to whoever it hits: NONE, SLOW, ROOT, BLIND, BURN...
        out.put("effect", a.status().name());
        return out;
    }

    /** Every value inside a folder, by its path inside that folder (lists copied). Empty if the folder isn't there. */
    private static Map<String, Object> leaves(FileConfiguration cfg, String path) {
        Map<String, Object> out = new LinkedHashMap<>();
        ConfigurationSection sec = cfg.getConfigurationSection(path);
        if (sec == null) return out;
        for (String key : sec.getKeys(true)) {
            if (sec.isConfigurationSection(key)) continue;
            Object value = sec.get(key);
            out.put(key, value instanceof List<?> list ? new ArrayList<>(list) : value);
        }
        return out;
    }

    /**
     * Up to 1.12 an ability's damage was a base number in HP that every hit multiplied by damage.multiplier, by its power's rarity and by the
     * power's damage-multiplier, and then cut down to damage.protection.max-per-hit; cooldowns had multipliers too. Now an ability's damage is
     * the hearts one hit really does. (What single abilities had in such an old file starts over: see newAbilities.)
     */
    private static void convertDamage(FileConfiguration cfg) {
        for (Power p : Power.values()) {
            cfg.set("powers." + folderThen(p) + ".damage-multiplier", null);
            cfg.set("powers." + folderThen(p) + ".cooldown-multiplier", null);
        }
        cfg.set("damage.multiplier", null);
        cfg.set("damage.rarity-multipliers", null);
        cfg.set("damage.protection.max-per-hit", null);
        cfg.set("cooldowns", null);
        // the rest of the protection is in hearts now too
        for (String key : new String[]{"min-per-hit", "burst-cap", "leave-health"}) {
            String path = "damage.protection." + key;
            if (cfg.contains(path, true)) cfg.set(path, Math.round(cfg.getDouble(path) / 2.0 * 100) / 100.0);
        }
        setComment(cfg, "damage",
                "Every ability's damage is set in its power's folder (powers.<name>.abilities.<slot>.damage), in hearts:",
                "exactly what one hit does, nothing is multiplied on top. Cooldowns there are the real seconds.");
        setComment(cfg, "damage.protection",
                "Abilities hurt (players will need to heal), but nobody gets instantly deleted:",
                "you always get a chance to run, heal or fight back. Everything here is in hearts.",
                "(How much one hit of a power can do is that power's own max-damage-per-hit.)");
        setComment(cfg, "damage.protection.burst-cap",
                "After taking this many hearts of ability damage within burst-window-seconds,",
                "any more ability damage in that window is reduced by burst-reduction (0.5 = 50% less).");
        setComment(cfg, "damage.protection.min-per-hit",
                "The burst cap never makes a hit smaller than this many hearts, so abilities",
                "always take a real chunk of health instead of 0.1 hearts. 0 = off.");
        setComment(cfg, "damage.protection.leave-health",
                "The hearts a player is left with instead of dying to one hit.");
        // the explanation of the powers section at the bottom of config.yml
        try {
            if (cfg.getDefaults() instanceof FileConfiguration defaults && !defaults.options().getFooter().isEmpty()) {
                cfg.options().setFooter(defaults.options().getFooter());
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /**
     * Up to 1.14 a hit could still end up bigger or smaller than its number: each power's max-damage-per-hit cut big hits down on players,
     * and the protection (burst cap, no one-shots) shrank hits in a fight. Now every hit does exactly its number: max-damage-per-hit is gone,
     * and the protection is off (unless the owner had changed it; it can be turned back on in /power config).
     */
    private static void exactDamage(FileConfiguration cfg) {
        for (Power p : Power.values()) cfg.set("powers." + folderThen(p) + ".max-damage-per-hit", null);
        replaceOldDefault(cfg, "damage.protection.enabled", true, false);
        setComment(cfg, "damage",
                "Every ability's damage is set in its power's folder (powers.<name>.abilities.<slot>.damage), in hearts:",
                "exactly what one hit does, to players and mobs alike. Abilities that end in a big final blast also have",
                "finale-damage: exactly what that blast does. Cooldowns there are the real seconds.");
        setComment(cfg, "damage.protection",
                "Optional protection against fast kills. It is OFF by default, because it makes some hits smaller than",
                "their damage number. Everything here is in hearts.");
        setComment(cfg, "damage.protection.enabled",
                "false = every hit does exactly its damage (default).",
                "true  = after burst-cap hearts in burst-window-seconds further hits are reduced, and a player above",
                "        no-one-shot-above-percent health can't die to one hit.");
        // the explanation of the powers section at the bottom of config.yml
        try {
            if (cfg.getDefaults() instanceof FileConfiguration defaults && !defaults.options().getFooter().isEmpty()) {
                cfg.options().setFooter(defaults.options().getFooter());
            }
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /** A power's passive effects the way config.yml lists them, like "SPEED 2". */
    private static List<String> passiveList(Power p) {
        List<String> out = new ArrayList<>();
        for (Passive.Buff buff : p.passive().buffs()) out.add(Passive.format(buff));
        return out;
    }

    /** Sets a list to its new default if it still holds the old one exactly (any letter case). */
    private static void replaceListIfOld(FileConfiguration cfg, String path, List<String> oldValue, List<String> newValue) {
        if (!cfg.isList(path)) return;
        List<String> have = new ArrayList<>();
        for (String s : cfg.getStringList(path)) have.add(s.trim().toUpperCase(java.util.Locale.ROOT));
        List<String> old = new ArrayList<>();
        for (String s : oldValue) old.add(s.toUpperCase(java.util.Locale.ROOT));
        if (have.equals(old)) cfg.set(path, newValue);
    }

    /** Replaces the comment above a setting in config.yml (only if the setting is in the file). */
    private static void setComment(FileConfiguration cfg, String path, String... lines) {
        if (!cfg.contains(path, true)) return;
        try {
            cfg.setComments(path, List.of(lines));
        } catch (RuntimeException ignored) {
            // comments are only a bonus
        }
    }

    /** Changes a setting to its new default, but only if it still has the old default (the owner never touched it). */
    private static void replaceOldDefault(FileConfiguration cfg, String path, double oldValue, double newValue) {
        if (cfg.contains(path, true) && cfg.getDouble(path) == oldValue) cfg.set(path, newValue);
    }

    /** The same for whole numbers (durations and counts), so they stay whole numbers in config.yml. */
    private static void replaceOldDefault(FileConfiguration cfg, String path, int oldValue, int newValue) {
        if (cfg.contains(path, true) && cfg.getDouble(path) == oldValue) cfg.set(path, newValue);
    }

    /** The same for words. */
    private static void replaceOldDefault(FileConfiguration cfg, String path, String oldValue, String newValue) {
        if (cfg.contains(path, true) && oldValue.equalsIgnoreCase(String.valueOf(cfg.get(path)).trim())) cfg.set(path, newValue);
    }

    /** The same for on/off settings. */
    private static void replaceOldDefault(FileConfiguration cfg, String path, boolean oldValue, boolean newValue) {
        if (cfg.contains(path, true) && cfg.isBoolean(path) && cfg.getBoolean(path) == oldValue) cfg.set(path, newValue);
    }

    public Displays displays() { return displays; }
    public Combat combat() { return combat; }
    public PowerManager powers() { return powers; }
    public AbilityEngine engine() { return engine; }
    public RollManager rolls() { return rolls; }
    public PowersGui gui() { return gui; }
}
