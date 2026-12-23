package com.mythicpowers.test;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.test.MiniServer.Human;
import com.mythicpowers.test.MiniServer.Thing;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Plays with the whole plugin on the pretend server (MiniServer): orbs, rolls, the Reverse Card, every menu and command, and the
 * mistakes that were found and fixed, each with a check of its own. (The abilities have a test of their own: AbilityTest.)
 * PlayTest <an empty folder> <src/main/resources> [places,rolls,commands,menus] (one or more of these, with commas between them)
 */
public final class PlayTest {

    private static int ok, bad;

    private static void check(String what, boolean good) {
        if (good) ok++;
        else {
            bad++;
            System.out.println("  FAIL  " + what);
        }
    }

    private static MiniServer s;
    private static MythicPowers plugin;
    private static PowerManager pm;

    /** Somebody with this power who can use all of it right away. */
    private static Human mage(String name, double x, double z, Power power) {
        Human h = s.join(name, x, z);
        s.ticks(6);
        give(h, power);
        return h;
    }

    private static void give(Human h, Power power) {
        pm.set(h.p, power);
        pm.setKills(h.p, 50);
        pm.resetCooldowns(h.p);
        h.health = 20;
        h.v.zero();
    }

    /** Casts and says whether the cooldown began. */
    private static boolean cast(Human h, int slot) {
        pm.resetCooldowns(h.p);
        pm.cast(h.p, slot);
        return pm.remaining(h.p, slot) > 0;
    }

    /** One ability of a power. */
    private record One(Power power, int slot) {
        AbilitySpec spec() { return pm.spec(power, slot); }
    }

    public static void main(String[] args) throws Exception {
        Path home = Files.createTempDirectory(Path.of(args[0]), "server");
        s = new MiniServer(home, Path.of(args[1]));
        plugin = s.plugin;
        pm = plugin.powers();
        plugin.getConfig().set("roll.on-first-join", false);
        check("light floats around players by itself", plugin.getConfig().getBoolean("vfx.ambient-particles") && plugin.getConfig().getBoolean("vfx.ambient-sparks"));
        // (here it would be counted as what an ability left behind)
        plugin.getConfig().set("vfx.ambient-particles", false);
        s.ticks(5);
        check("the server starts: " + s.problems(), s.problems().isEmpty());

        String part = args.length > 2 ? args[2] : "all";
        List<String> parts = List.of(part.split(","));
        long began = System.currentTimeMillis();
        boolean all = part.equals("all");
        if (all || parts.contains("places")) {
            looks();
            lightOnTheGround();
            steps();
            withSomebody();
            tightPlaces();
            orb();
            bare();
            theirs();
        }
        if (all || parts.contains("rolls")) {
            card();
            gone();
            newNames();
            announced();
            rolls();
            silence();
            keys();
            pressing();
            kills();
            trust();
        }
        if (all || parts.contains("commands")) {
            commands();
            cooldowns();
        }
        // (these click on everything there is, settings too, so they come last)
        if (all || parts.contains("menus")) {
            powerScreen();
            codex();
            menus();
        }
        stop(home);

        System.out.println("playing (" + part + "): " + ok + " passed, " + bad + " failed, " + (System.currentTimeMillis() - began) / 1000 + " seconds.");
        System.exit(bad == 0 ? 0 : 1);
    }

    private static void quiet(String when) {
        check(when + ": no errors " + s.problems(), s.problems().isEmpty());
        s.errors.clear();
    }

    /** What a display shows is one of the pictures that only the resource pack has. */
    private static boolean picture(Thing t) {
        return t.set.get("Text") instanceof Component c && c.font() != null && c.font().asString().equals("mythicpowers:light");
    }

    /** Who gets which effects (2.8.1): pictures for whoever has the resource pack, dust for whoever hasn't, and panels where there is an old pack. */
    @SuppressWarnings("unchecked")
    private static void looks() throws Exception {
        Human a = mage("Ann", 0, 0, Power.GLACIER), c = s.join("Cam", 5, 3);
        c.takesPacks = false;
        s.ticks(80);
        check("Ann has the pack, Cam hasn't", plugin.sounds().skillBar(a.p) && !plugin.sounds().skillBar(c.p));
        // whoever has no pack isn't left without any effect where vfx.other-versions-particles is off
        plugin.getConfig().set("vfx.other-versions-particles", false);
        plugin.particleView().reload();
        s.ticks(5);
        a.dust = c.dust = 0;
        cast(a, 1);
        s.ticks(20);
        check("without the pack there is dust, whatever other versions get: " + c.dust, c.dust > 0 && a.dust == 0);
        plugin.getConfig().set("vfx.other-versions-particles", true);
        plugin.particleView().reload();
        s.ticks(100);
        // where players get an old pack through the owner's link, effects are made of panels: they would be dust for everybody
        List<Object> ways = (List<Object>) Fake.get(plugin.sounds(), "ways"), were = new ArrayList<>(ways);
        for (Object way : were.get(0).getClass().getEnumConstants()) {
            ways.clear();
            ways.add(way);
            s.ticks(2);
            boolean link = way.toString().equals("LINK") || way.toString().equals("GITHUB");
            check("a pack without the pictures, by " + way + ": effects are made of " + (plugin.displays().real() ? "light" : "panels"), plugin.displays().real() != link);
        }
        ways.clear();
        ways.addAll(were);
        s.ticks(5);
        check("and of light again", plugin.displays().real());
        quiet("after looking at the effects");
        a.quit();
        c.quit();
    }

    /** The orbs at this player's side: for themselves and for everybody else. */
    private static List<Thing> orbs(Human h) {
        return s.things.stream().filter(t -> !t.living() && plugin.displays().look(t.entity) != null && plugin.displays().look(t.entity).rides() == h.p).toList();
    }

    /** Effects that appear while this many ticks go by and everybody stands around. */
    private static List<Thing> appear(int ticks) {
        return appear(ticks, () -> { });
    }

    /** ...after this happened. */
    private static List<Thing> appear(int ticks, Runnable first) {
        Set<Thing> before = new HashSet<>(s.things);
        List<Thing> made = new ArrayList<>();
        first.run();
        for (int i = 0; i < ticks; i++) {
            s.ticks(1);
            for (Thing t : s.things) if (!t.living() && before.add(t)) made.add(t);
        }
        return made;
    }

    /** How many of these are around somebody. */
    private static int around(List<Thing> made, Human h) {
        return (int) made.stream().filter(t -> Math.hypot(t.x - h.x, t.z - h.z) < 4).count();
    }

    /** Every player chooses for themselves whether they have an orb, and light around them (2.9.2). */
    private static void theirs() {
        plugin.getConfig().set("vfx.ambient-particles", true);
        Human a = mage("Ann", 0, 0, Power.EREBUS), b = mage("Bob", 12, 0, Power.EREBUS);
        s.ticks(60);
        List<Thing> both = appear(40);
        check("everybody begins with an orb and light around them: " + orbs(a).size() + " " + orbs(b).size() + " " + around(both, a) + " " + around(both, b), pm.orbOn(a.p) && pm.particles(a.p) && orbs(a).size() == 2
                && orbs(b).size() == 2 && around(both, a) > 10 && around(both, b) > 10 && around(both, a) + around(both, b) == both.size());
        // the orb: on, off, off again, and what somebody types who isn't sure
        a.forget();
        s.run(a, "orbs", "off");
        s.ticks(3);
        check("/power orbs off: " + a.chat, a.sees("Orb OFF") && !pm.orbOn(a.p) && orbs(a).isEmpty() && orbs(b).size() == 2);
        s.run(a, "orbs", "off");
        s.ticks(3);
        check("off stays off", !pm.orbOn(a.p) && orbs(a).isEmpty());
        // without one nothing flares up over them when they cast either
        for (int slot : new int[]{1, 2}) {
            Human caster = a;
            pm.resetCooldowns(a.p);
            List<Thing> made = appear(3, () -> pm.cast(caster.p, slot));
            check("a cast without an orb: " + made.size() + " effects", made.size() > 5 && made.stream().noneMatch(t -> t.set.get("ItemStack") == com.mythicpowers.power.Heads.of(Power.EREBUS)));
            s.ticks(200);
            a.put(new Location(s.world, 0, 64, 0));
        }
        a.quit();
        s.ticks(5);
        a = s.join("Ann", 0, 0);
        s.ticks(60);
        check("it is still off when they come back", !pm.orbOn(a.p) && orbs(a).isEmpty());
        give(a, Power.EMBER);
        s.ticks(40);
        check("...and with another power", orbs(a).isEmpty());
        a.forget();
        s.run(a, "orbs", "what");
        check("/power orbs what: " + a.chat, a.sees("Usage") && !pm.orbOn(a.p));
        s.run(a, "orb");
        s.ticks(20);
        check("/power orb alone changes it over: " + a.chat, a.sees("Orb ON") && pm.orbOn(a.p) && orbs(a).size() == 2);
        s.run(a, "orbs", "view", "off");
        s.ticks(20);
        check("/power orbs view off: " + a.chat, a.sees("only at your shoulder") && !pm.orbView(a.p) && pm.orbOn(a.p) && orbs(a).size() == 1);
        s.run(a, "orbs", "view");
        s.ticks(20);
        check("/power orbs view: " + a.chat, a.sees("corner of your view") && pm.orbView(a.p) && orbs(a).size() == 2);
        // the light: gone around the one who doesn't want it, and everybody else keeps theirs
        give(a, Power.EREBUS);
        s.ticks(60);
        a.forget();
        s.run(a, "particles", "off");
        List<Thing> light = appear(60);
        check("/power particles off: " + around(light, a) + " and " + around(light, b) + " effects, " + a.chat, a.sees("Particles OFF") && !pm.particles(a.p) && around(light, a) == 0 && around(light, b) > 20 && orbs(a).size() == 2);
        a.quit();
        s.ticks(5);
        a = s.join("Ann", 0, 0);
        s.ticks(60);
        check("it is still off when they come back", !pm.particles(a.p) && around(appear(60), a) == 0);
        a.forget();
        s.run(a, "particles", "blue");
        check("/power particles blue: " + a.chat, a.sees("Usage") && !pm.particles(a.p));
        s.run(a, "particles");
        check("/power particles alone changes it over", pm.particles(a.p));
        s.run(a, "orbs", "off");
        s.ticks(30);
        check("light without an orb", orbs(a).isEmpty() && around(appear(60), a) > 15);
        a.forget();
        s.run(a, "particles", "on");
        s.ticks(30);
        check("/power particles on: " + a.chat, a.sees("Particles ON") && pm.particles(a.p) && around(appear(60), a) > 15);
        // who has chosen keeps it whatever the server's setting is, and everybody else gets the server's
        plugin.getConfig().set("vfx.ambient-particles", false);
        s.ticks(30);
        light = appear(60);
        check("vfx.ambient-particles is for who hasn't chosen", pm.particles(a.p) && !pm.particles(b.p) && around(light, a) > 15 && around(light, b) == 0);
        s.run(a, "particles", "off");
        plugin.getConfig().set("vfx.ambient-particles", true);
        check("...both ways", !pm.particles(a.p) && pm.particles(b.p));
        plugin.getConfig().set("vfx.ambient-particles", false);
        // a server without orbs has none, whoever wants one
        plugin.getConfig().set("vfx.aura-shards", false);
        a.forget();
        s.run(a, "orbs", "on");
        s.ticks(10);
        check("on a server without orbs: " + a.chat, a.sees("no orbs") && orbs(a).isEmpty() && orbs(b).isEmpty());
        plugin.getConfig().set("vfx.aura-shards", true);
        // orbs that circle players go away and come back the same way
        plugin.getConfig().set("vfx.aura-orb-style", "circle");
        s.run(a, "orbs", "on");
        s.ticks(30);
        int circling = (int) s.things.stream().filter(t -> t.entity instanceof org.bukkit.entity.ItemDisplay && Math.hypot(t.x, t.z) < 3).count();
        a.forget();
        s.run(a, "orbs", "view", "off");
        check("circling orbs have no view of their own: " + a.chat, a.sees("circle you"));
        s.run(a, "orbs", "off");
        s.ticks(5);
        check("three circling orbs (" + circling + ") are gone", circling == 3 && s.things.stream().noneMatch(t -> t.entity instanceof org.bukkit.entity.ItemDisplay && Math.hypot(t.x, t.z) < 3));
        plugin.getConfig().set("vfx.aura-orb-style", "side");
        s.run(a, "orbs", "on");
        // the skill bar does what is typed too
        s.run(a, "hud", "off");
        s.run(a, "hud", "off");
        check("/power hud off twice is off", !pm.hudEnabled(a.p));
        s.run(a, "hud", "on");
        check("/power hud on is on", pm.hudEnabled(a.p));
        check("what Tab suggests: " + s.power.getTabCompleter().onTabComplete(a.p, s.power, "power", new String[]{"orbs", ""}), s.power.getTabCompleter().onTabComplete(a.p, s.power, "power", new String[]{"orbs", ""}).equals(List.of("on", "off", "view"))
                && s.power.getTabCompleter().onTabComplete(a.p, s.power, "power", new String[]{"particles", "o"}).equals(List.of("on", "off"))
                && s.power.getTabCompleter().onTabComplete(a.p, s.power, "power", new String[]{"orbs", "view", ""}).equals(List.of("on", "off")));
        a.quit();
        b.quit();
        s.ticks(60);
        quiet("what players choose");
    }

    /** How many effects float around somebody who stands there for 96 ticks, with each power: the same as in every version until 2.9.0. */
    private static int light(Power p) {
        return switch (p) {
            case EREBUS -> 106;
            case STARFALL -> 58;
            case UMBRA -> 42;
            default -> 30;
        };
    }

    /**
     * Around somebody who turned the light off there is only their orb, whatever their power is and whatever they do (2.9.2). Everybody
     * else has the light that was always there (2.9.3), and their orb leaves a stream of it while they run.
     */
    private static void bare() {
        plugin.getConfig().set("vfx.ambient-particles", true);
        // (they aren't Ann and Bob: what they choose here would stay with them)
        Human a = mage("Ada", 0, 0, Power.EMBER), b = mage("Bea", 3, 3, Power.GLACIER);
        pm.setParticles(b.p, false);
        for (Power p : Power.values()) {
            pm.setParticles(a.p, false);
            a.put(new Location(s.world, 0, 64, 0));
            give(a, p);
            s.ticks(60);
            a.dust = b.dust = 0;
            int made = 0;
            for (int i = 0; i < 200; i++) {
                // they stand, walk, run, jump and sneak
                int now = i;
                made += appear(1, () -> {
                    a.v.setX(now < 40 || now >= 150 ? 0 : now < 90 ? 0.12 : 0.3);
                    if (now == 100) a.v.setY(0.42);
                    a.set.put("Sneaking", now >= 160);
                }).size();
            }
            a.set.put("Sneaking", false);
            check(p.displayName() + ": " + made + " effects and " + (a.dust + b.dust) + " particles around somebody who does nothing with it", made == 0 && a.dust + b.dust == 0);
            pm.setParticles(a.p, true);
            a.put(new Location(s.world, 0, 64, 0));
            a.v.zero();
            s.ticks(20);
            int standing = appear(96).size(), running = 0;
            for (int i = 0; i < 96; i++) running += appear(1, () -> a.v.setX(0.3)).size();
            check(p.displayName() + ": the light that was always there: " + standing + " effects, and " + running + " while they run", standing == light(p) && running == light(p) + 24);
            a.v.zero();
        }
        // an ability is ready again: the orb pops, with a little burst of light for those who want light
        for (boolean on : new boolean[]{true, false}) {
            give(a, Power.EMBER);
            pm.setParticles(a.p, on);
            plugin.getConfig().set("vfx.ambient-particles", on);
            pm.cast(a.p, 1);
            s.ticks(120);
            // (in 16 ticks the light around a player goes through everything it does once)
            int before = appear(16).size(), pop = appear(16, () -> pm.resetCooldowns(a.p)).size();
            check("an ability is ready again, particles " + (on ? "on" : "off") + ": " + before + " effects, then " + pop, on ? before == 5 && pop == 9 : before + pop == 0);
        }
        plugin.getConfig().set("vfx.ambient-particles", true);
        pm.setParticles(a.p, true);
        // the drifting sparks are a part of it that a server can turn off
        s.ticks(60);
        int with = appear(96).size();
        plugin.getConfig().set("vfx.ambient-sparks", false);
        s.ticks(20);
        int without = appear(96).size();
        plugin.getConfig().set("vfx.ambient-sparks", true);
        check("vfx.ambient-sparks: false takes the sparks away, and only them: " + with + ", then " + without, with == light(Power.EMBER) && without == with - 6);
        plugin.getConfig().set("vfx.ambient-particles", false);
        a.quit();
        b.quit();
        s.ticks(60);
        quiet("nothing around a player");
    }

    /** What an ability puts on somebody or over them stays with them while they run, as everybody else sees it (2.8.1). */
    private static void withSomebody() {
        // (how far to the side it belongs, at most: the wheel with the suns is as wide as somebody's arms)
        Map<String, One> all = new TreeMap<>(Map.of("a candle over somebody", new One(Power.REAPER, 2), "a mouth over somebody", new One(Power.ECHO, 2), "stars over somebody", new One(Power.STARFALL, 1),
                "a cloud under somebody", new One(Power.ZEPHYR, 1), "a dragon's phoenix around somebody", new One(Power.ASHBORN, 3)));
        for (Map.Entry<String, One> e : all.entrySet()) {
            One one = e.getValue();
            boolean theirs = one.power == Power.ZEPHYR || one.power == Power.ASHBORN;
            Human a = mage("Ann", 0, 0, one.power), b = mage("Bob", 0, 5, Power.GLACIER);
            a.look(0, 5);
            Human runs = theirs ? a : b, watches = theirs ? b : a;
            Eyes eyes = new Eyes(watches);
            Set<Thing> before = new HashSet<>(s.things);
            boolean cast = cast(a, one.slot);
            double off = 0, most = 0;
            int seen = 0;
            for (int tick = 0; tick < 26; tick++) {
                // (they run to the side, faster and faster)
                if (!theirs) runs.v.setX(Math.min(0.36, tick * 0.05));
                eyes.beat = tick / 13;
                s.ticks(1);
                eyes.tick(s);
                Eyes.Seen there = eyes.people.get(runs);
                if (tick < 8 || there == null) continue;
                for (Thing t : s.things) {
                    if (before.contains(t) || t.living() || !(t.entity instanceof org.bukkit.entity.ItemDisplay) || !(t.set.get("TeleportDuration") instanceof Integer n) || n != com.mythicpowers.fx.Displays.WITH_THEM || !eyes.all.containsKey(t)) continue;
                    double far = Math.hypot(eyes.all.get(t).x - there.x, eyes.all.get(t).z - there.z);
                    off += far;
                    most = Math.max(most, far);
                    seen++;
                }
            }
            check(e.getKey() + " (" + one.spec().name() + "): " + seen + " times, " + Math.round(off / Math.max(1, seen) * 100) + " cm off, at most " + Math.round(most * 100), cast && seen >= 10 && off / seen < 0.08 && most < 0.25);
            a.quit();
            b.quit();
            s.ticks(300);
        }
        quiet("what stays with somebody");
    }

    /** What comes out of the ground around somebody who casts an ultimate stands on it, also where there is a step (2.8.1). */
    private static void steps() {
        for (Power power : new Power[]{Power.GLACIER, Power.BRAMBLE, Power.EMBER}) {
            Human a = mage("Ann", 0, 0, power);
            s.clear();
            for (int x = 1; x <= 12; x++) for (int z = -12; z <= 12; z++) s.block(x, 64, z, Material.STONE);
            a.put(new Location(s.world, 0, 64, 0, 0, 5));
            cast(a, 3);
            s.ticks(6);
            int grown = 0, wrong = 0;
            for (Thing t : s.things) {
                if (t.living() || !picture(t) || t.x > 12) continue;
                char what = MiniServer.plain((Component) t.set.get("Text")).charAt(0);
                // (spikes, hands and flames: LightFont's figures)
                if (what < '\uE073' || what > '\uE078' || t.set.get("Billboard") != org.bukkit.entity.Display.Billboard.VERTICAL) continue;
                grown++;
                double top = t.x >= 1 && Math.abs(t.z) < 12 ? 65 : 64;
                if (Math.abs(t.y - top) > 0.15) wrong++;
            }
            check(power + ": " + wrong + " of " + grown + " things that come out of the ground don't stand on it", grown >= 7 && wrong == 0);
            a.quit();
            s.ticks(260);
        }
        s.clear();
        quiet("where the ground has a step");
    }

    /** Light on the ground lies on what is there, slabs, carpets and snow too (2.7.0). */
    private static void lightOnTheGround() {
        Map<Material, Double> tops = Map.of(Material.STONE, 65.0, Material.STONE_SLAB, 64.5, Material.WHITE_CARPET, 64.0625, Material.SNOW, 64.125, Material.AIR, 64.0);
        for (Map.Entry<Material, Double> e : tops.entrySet()) {
            // (the face of a clock, on the ground where she looks)
            Human a = mage("Ann", 0, 0, Power.AEON);
            s.clear();
            for (int x = -9; x <= 9; x++) for (int z = 2; z <= 20; z++) s.block(x, 64, z, e.getKey());
            a.look(0, 9);
            cast(a, 3);
            s.ticks(2);
            double clock = s.things.stream().filter(t -> !t.living() && t.z > 2.1 && picture(t) && MiniServer.plain((Component) t.set.get("Text")).charAt(0) == '\uE0C0').mapToDouble(t -> t.y).max().orElse(0);
            check("light on " + e.getKey() + " is at " + clock, clock > e.getValue() + 0.03 && clock < e.getValue() + 0.25);
            a.quit();
            s.ticks(120);
        }
        s.clear();
        quiet("light on the ground");
    }

    /** Nobody who is suddenly somewhere else ends up half inside a wall (2.7.0). */
    private static void tightPlaces() {
        for (One one : List.of(new One(Power.TENGU, 1), new One(Power.VOLT, 2), new One(Power.ODINSON, 2))) {
            Human a = mage("Ann", 0, 0, one.power);
            int stuck = 0, went = 0;
            for (int k = 0; k < 40; k++) {
                s.clear();
                // a long wall right beside the way
                for (int z = -2; z <= 30; z++) for (int y = 64; y < 68; y++) s.block(1, y, z, Material.STONE);
                a.put(new Location(s.world, 0.69 - k * 0.01, 64, 0, -(k % 5) * 0.8f, k % 7 - 3));
                a.v.zero();
                Location from = a.at();
                cast(a, one.slot);
                s.ticks(20);
                if (a.at().distance(from) > 1) went++;
                if (s.world.hasCollisionsIn(a.box())) stuck++;
                s.ticks(20);
            }
            check(one.spec().name() + " along a wall: " + went + " of 40 went somewhere, " + stuck + " ended in the wall", went >= 35 && stuck == 0);
            s.clear();
            a.quit();
            s.ticks(100);
        }
        // she leaves an egg and walks away, and somebody fills the place it stands in
        Human a = mage("Ann", 0.5, 0.5, Power.ASHBORN);
        cast(a, 2);
        for (int i = 0; i < 40; i++) {
            a.x += 0.2;
            s.ticks(1);
        }
        for (int y = 64; y < 67; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 3; z++) s.block(x, y, z, Material.STONE);
        s.ticks(20);
        check("an egg in a place that was filled in: she is at " + a.at().toVector() + ", free: " + !s.world.hasCollisionsIn(a.box()), !s.world.hasCollisionsIn(a.box()));
        s.clear();
        a.quit();
        s.ticks(100);
        quiet("tight places");
    }

    /** The player's own orb and the one others see (nothing else of the plugin stays at a player for good). */
    private static List<Thing> orbsOf(Eyes eyes) {
        return eyes.all.keySet().stream().filter(t -> t.entity instanceof org.bukkit.entity.ItemDisplay).toList();
    }

    /**
     * The orb at a player's side (2.8.0): whatever they do it is always there, at the same spot in the corner of their view, never in
     * a wall, and everybody else sees one at their shoulder.
     */
    private static void orb() {
        Human a = mage("Ann", 0, 0, Power.EMBER), b = mage("Bob", 3, 6, Power.GLACIER);
        b.quit();
        s.ticks(5);
        b = s.join("Bob", 3, 6);
        Eyes own = new Eyes(a), other = new Eyes(b);
        Runnable tick = () -> {
            s.ticks(1);
            own.tick(s);
            other.tick(s);
        };
        for (int i = 0; i < 60; i++) tick.run();
        List<Thing> seen = orbsOf(own).stream().filter(t -> !t.entity.isVisibleByDefault()).toList();
        check("they see one orb of theirs: " + seen.size(), seen.size() == 1 && own.rides(seen.get(0)));
        Vector3f home = own.seen(seen.get(0));
        double side = Math.toDegrees(Math.atan2(home.x, home.z)), up = Math.toDegrees(Math.atan2(home.y, home.z));
        check("in the upper left corner of their view, also in first person: " + Math.round(side) + " and " + Math.round(up) + " degrees", side > 30 && side < 46 && up > 14 && up < 26);
        // they run, turn, jump, stop and fly for a while: where is it in their view, every tick?
        double worst = 0, wobble = 0, away = 0, most = 0;
        int missing = 0, nameless = 0;
        Random r = new Random(5);
        float turn = 0;
        for (int i = 0; i < 900; i++) {
            if (i % 40 == 0) turn = i < 450 ? 0 : (r.nextFloat() - 0.5f) * 8;
            a.yaw += turn;
            double way = Math.toRadians(a.yaw) + (i / 60 % 3 - 1) * 0.8, speed = i / 100 % 4 == 3 ? 0 : i / 100 % 4 == 2 ? 1.6 : 0.28;
            a.v.setX(-Math.sin(way) * speed).setZ(Math.cos(way) * speed);
            if (i % 25 == 0 && a.ground()) a.v.setY(0.42);
            other.beat = i / 450;
            tick.run();
            // somebody else watches: the orb stays at their shoulder, and their name over their head (2.8.1)
            Human watched = a;
            double off = orbsOf(other).stream().filter(t -> t.entity.isVisibleByDefault()).mapToDouble(t -> other.beside(watched, t).distance(0.85f, 1.45f, -0.1f)).min().orElse(99);
            away += off / 900;
            // (no real player gets from 0 to 32 blocks a second at once, or turns around in full flight)
            if (i % 100 > 5 && i % 60 > 5) most = Math.max(most, off);
            if (!other.shows(a)) nameless++;
            Thing it = orbsOf(own).stream().filter(t -> !t.entity.isVisibleByDefault()).findFirst().orElse(null);
            if (it == null) {
                missing++;
                continue;
            }
            Vector3f at = own.seen(it);
            double now = Math.toDegrees(Math.atan2(at.x, at.z));
            if (i < 450) worst = Math.max(worst, Math.max(Math.abs(now - side), Math.abs(Math.toDegrees(Math.atan2(at.y, at.z)) - up)));
            else wobble = Math.max(wobble, Math.abs(now - side));
        }
        check("running, jumping and flying straight on it stays at that spot: at most " + Math.round(worst * 10) / 10.0 + " degrees off", worst < 3);
        check("while they turn it swings along: at most " + Math.round(wobble) + " degrees behind", wobble < 40);
        check("it was gone for " + missing + " of 900 ticks", missing == 0);
        check("for everybody else it is at their shoulder all the time: " + Math.round(away * 100) + " cm off, at most " + Math.round(most * 100), away < 0.08 && most < 0.2);
        check("everybody else saw no name over them for " + nameless + " of 900 ticks", nameless == 0);

        // teleports near and far, other worlds, a death: it is back at once
        a.yaw = 0;
        String[] what = {"ender pearl", "/home", "the nether", "back", "/power hud", "invisible"};
        Location[] to = {new Location(s.world, a.x + 20, 64, a.z), new Location(s.world, 5000, 64, 5000), new Location(s.other, 10, 64, 10), new Location(s.world, 0, 64, 0)};
        for (int k = 0; k < what.length; k++) {
            if (k < to.length) a.p.teleport(to[k]);
            if (k == 5) a.p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY, 9999, 0));
            int gone = 0;
            for (int i = 0; i < 40; i++) {
                tick.run();
                if (orbsOf(own).stream().noneMatch(t -> !t.entity.isVisibleByDefault() && own.seen(t).length() < 4 && own.all.get(t).shape.getScale().x > 0.1)) gone++;
            }
            check(what[k] + ": the orb was gone for " + gone + " ticks", gone <= 4);
        }
        b.put(new Location(s.world, 2, 64, 5));
        for (int i = 0; i < 20; i++) tick.run();
        check("somebody else doesn't see the orb of an invisible player", orbsOf(other).stream().noneMatch(t -> other.middle(t).distance((float) a.x, (float) a.y + 1, (float) a.z) < 3));
        a.p.removePotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY);
        for (int i = 0; i < 30; i++) tick.run();
        List<Thing> theirs = orbsOf(other).stream().filter(t -> other.middle(t).distance((float) a.x, (float) a.y + 1, (float) a.z) < 3).toList();
        check("...and then they see one again, at the shoulder: " + theirs.size(), theirs.size() == 1 && !other.rides(theirs.get(0)) && other.shows(a) && Math.abs(other.middle(theirs.get(0)).x - a.x - 0.85) < 0.1);

        // in a tunnel one block wide, along walls and in corners: never in a block, and it looks the same to them
        int inside = 0;
        double off = 0, size = 0;
        for (int k = 0; k < 30; k++) {
            s.clear();
            for (int z = -3; z <= 12; z++) for (int y = 64; y < 67; y++) {
                s.block(k % 3 == 0 ? 1 : k % 3 == 1 ? 2 : 1, y, z, Material.STONE);
                s.block(k % 3 == 2 ? 0 : -1, y, z, k % 3 == 2 ? Material.AIR : Material.STONE);
            }
            if (k % 2 == 0) for (int x = -2; x <= 3; x++) for (int y = 64; y < 67; y++) s.block(x, y, 2, Material.STONE);
            a.put(new Location(s.world, 0.5, 64, 0.5, k * 11 % 60 - 30, k * 7 % 50 - 25));
            for (int i = 0; i < 24; i++) tick.run();
            Thing it = orbsOf(own).stream().filter(t -> !t.entity.isVisibleByDefault()).findFirst().orElseThrow();
            Vector3f at = own.middle(it), view = own.seen(it);
            if (!s.world.getBlockAt((int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z)).isPassable()) inside++;
            off = Math.max(off, Math.abs(Math.toDegrees(Math.atan2(view.x, view.z)) - side));
            size = Math.max(size, Math.abs(own.all.get(it).shape.getScale().x / view.length() - 0.65 * 0.62 / home.length()) / (0.65 * 0.62 / home.length()));
        }
        s.clear();
        check("in tunnels and corners it was in a wall " + inside + " of 30 times", inside == 0);
        check("...and looks the same to them: at most " + Math.round(off) + " degrees and " + Math.round(size * 100) + "% of its size off", off < 6 && size < 0.1);
        // without it in their view
        pm.setOrbView(a.p, false);
        for (int i = 0; i < 20; i++) tick.run();
        List<Thing> one = orbsOf(own).stream().filter(t -> own.middle(t).distance((float) a.x, (float) a.y + 1, (float) a.z) < 3).toList();
        check("/power orbs view: only the one at the shoulder: " + one.size(), one.size() == 1 && own.seen(one.get(0)).z < 0.2 && own.rides(one.get(0)) && !other.rides(one.get(0)));
        pm.setOrbView(a.p, true);
        // a server without orbs at players' sides says so, and changes nothing (2.8.1)
        for (Object[] none : new Object[][]{{"vfx.aura-shards", false}, {"vfx.aura-orb-style", "circle"}}) {
            Object was = plugin.getConfig().get((String) none[0]);
            plugin.getConfig().set((String) none[0], none[1]);
            a.forget();
            s.run(a, "orbs", "view");
            check("/power orbs view with " + none[0] + ": " + none[1] + ": " + a.chat, a.sees(none[0].equals("vfx.aura-shards") ? "no orbs" : "circle you") && pm.orbView(a.p) && pm.orbOn(a.p));
            plugin.getConfig().set((String) none[0], was);
        }
        a.quit();
        b.quit();
        s.ticks(20);
        quiet("the orb");
    }

    private static void click(Human h, Action action, Material block, EquipmentSlot hand) {
        ItemStack held = h.p.getInventory().getItem(hand);
        if (block != null) s.block(3, 64, 3, block);
        s.call(new PlayerInteractEvent(h.p, action, held, block == null ? null : s.world.getBlockAt(3, 64, 3), BlockFace.UP, hand));
        s.clear();
    }

    /** The Reverse Card: never lost, and only used up when it is meant (2.7.0). */
    private static void card() throws Exception {
        Human a = mage("Ann", 0, 0, Power.EMBER);
        Material paper = plugin.rerollCard().create(1).getType();
        Runnable fresh = () -> {
            java.util.Arrays.fill(a.bag.slots(), null);
            a.bag.slots()[0] = plugin.rerollCard().create(2);
            plugin.rerollCard().giveBack(a.p);
        };
        fresh.run();
        for (Material m : new Material[]{Material.CHEST, Material.OAK_DOOR, Material.CRAFTING_TABLE, Material.STONE_BUTTON}) {
            click(a, Action.RIGHT_CLICK_BLOCK, m, EquipmentSlot.HAND);
            s.ticks(30);
            check("opening a " + m + " with the card in hand uses nothing up", a.bag.count(paper) == 2 && pm.get(a.p) == Power.EMBER && !pm.isRolling(a.p));
        }
        // on the ground, in the air, on stairs: that is what it is for
        click(a, Action.RIGHT_CLICK_BLOCK, Material.OAK_STAIRS, EquipmentSlot.HAND);
        check("the card is used up", a.bag.count(paper) == 1);
        s.ticks(26);
        check("...and the roll begins", pm.isRolling(a.p) && pm.get(a.p) != Power.EMBER);
        a.forget();
        for (int i = 0; i < 400 && pm.isRolling(a.p); i++) {
            // (a card only listens once a second, and here a second takes no time)
            ((Map<?, ?>) Fake.get(plugin.rerollCard(), "lastUse")).clear();
            click(a, Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND);
            s.ticks(1);
        }
        check("clicking on the roll with a card in hand says nothing: " + a.chat.stream().filter(l -> l.contains("already")).count(), !a.sees("already rolling"));
        check("...and doesn't use it", a.bag.count(paper) == 1 && !pm.isRolling(a.p));

        fresh.run();
        give(a, Power.EMBER);
        click(a, Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND);
        s.ticks(8);
        a.quit();
        s.ticks(40);
        Human back = s.join("Ann", 0, 0);
        s.ticks(10);
        check("leaving right after using a card: it is back: " + back.bag.count(paper) + ", and nothing was rolled: " + pm.get(back.p), back.bag.count(paper) == 2 && pm.get(back.p) == Power.EMBER);

        click(back, Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND);
        s.ticks(5);
        back.health = 0;
        s.dropped.clear();
        s.ticks(30);
        check("dying right after using a card: it lies on the ground", s.dropped.size() == 1 && !pm.isRolling(back.p));
        s.respawn(back, 0, 0);
        back.quit();
        quiet("the Reverse Card");
    }

    /** Void and Eclipse have their own names again (2.11.0): whoever has one of them keeps it, and hears of it once if they know it by another. */
    private static void newNames() throws Exception {
        org.bukkit.NamespacedKey key = (org.bukkit.NamespacedKey) Fake.get(pm, "powerKey"), told = (org.bukkit.NamespacedKey) Fake.get(pm, "newNameToldKey");
        // (EREBUS and UMBRA is what the game saved for them since 1.26.0, VOID what it saved before; 2.10.0 also saved whom it had told the other name)
        for (String[] x : new String[][]{{"EREBUS", "Oblivion", "Void"}, {"UMBRA", "Solaris", "Eclipse"}, {"EREBUS", null, "Void"}, {"UMBRA", null, "Eclipse"}, {"VOID", null, "Void"}, {"STRIKEDOWN", "StrikeDown", "Starfall"}, {"EMBER", null, "Ember"}}) {
            boolean now210 = x[1] != null && x[1].matches("Oblivion|Solaris");
            String name = x[2] + (now210 ? "210" : x[0].charAt(0));
            Human a = s.join(name, 0, 0);
            a.p.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.STRING, x[0]);
            // (somebody who rolled something else since then has nothing to hear)
            if (now210 || x[0].equals("EMBER")) a.p.getPersistentDataContainer().set(told, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
            pm.setKills(a.p, 21);
            a.quit();
            s.ticks(5);
            a = s.join(name, 0, 0);
            a.forget();
            s.ticks(100);
            check(name + " has " + x[2] + ", and all their kills: " + a.chat, pm.get(a.p) != null && pm.get(a.p).displayName().equals(x[2]) && pm.kills(a.p) == 21 && !pm.isRolling(a.p));
            check(name + " hears " + (x[1] == null ? "nothing" : "of the name") + ": " + a.chat, x[1] == null ? !a.sees("Your power ") : a.sees("Your power " + x[1] + (now210 ? " is called " : " has a new name: ")) && a.sees(x[2]) && a.sees("again, and it is VoidBorn again.") == now210);
            a.quit();
            s.ticks(5);
            a = s.join(name, 0, 0);
            a.forget();
            s.ticks(100);
            check(name + " hears of it only once: " + a.chat, !a.sees("Your power "));
            a.quit();
        }
        for (Power p : List.of(Power.EREBUS, Power.UMBRA)) {
            Human a = mage("New" + p, 0, 0, p);
            a.quit();
            s.ticks(5);
            a = s.join("New" + p, 0, 0);
            a.forget();
            s.ticks(100);
            check("whoever gets " + p.displayName() + " now never knew it by another name: " + a.chat, !a.sees("Your power "));
            check(p.displayName() + " is VoidBorn, with its passive", p.rarity() == com.mythicpowers.power.Rarity.SECRET && p.rarity().label().equals("VoidBorn") && pm.hasPassive(p) && !pm.hasPassive(Power.PANDORA));
            a.quit();
        }
        // how often each of them is rolled: VoidBorn 1 time in 100, whatever the others are
        int rolls = 200000;
        Map<Power, Integer> got = new HashMap<>();
        for (int i = 0; i < rolls; i++) got.merge(pm.randomPower(null), 1, Integer::sum);
        for (Power p : Power.values()) {
            double want = pm.chance(p), have = got.getOrDefault(p, 0) / (double) rolls;
            check(p.displayName() + " comes up as often as the menus say: " + want + " " + have, Math.abs(want - have) < 5 * Math.sqrt(want / rolls) && (p.rarity() != com.mythicpowers.power.Rarity.SECRET || want == 0.005));
        }
        s.ticks(20);
        quiet("the names");
    }

    /** Everybody hears of a VoidBorn or Mythic roll, and sees a VoidBorn one in big letters; a Common one is nobody's business. */
    private static void announced() {
        Human a = s.join("Lucky", 0, 0), b = s.join("Other", 5, 5);
        s.ticks(20);
        for (Power p : List.of(Power.EREBUS, Power.UMBRA, Power.PANDORA, Power.REAPER, Power.EMBER)) {
            s.broadcasts.clear();
            b.forget();
            plugin.rolls().start(a.p, p);
            for (int i = 0; i < 1500 && pm.isRolling(a.p); i++) {
                plugin.rolls().press(a.p);
                s.ticks(1);
            }
            s.ticks(60);
            String rarity = p.rarity().label().toUpperCase(Locale.ROOT);
            boolean loud = p.rarity().ordinal() >= com.mythicpowers.power.Rarity.LEGENDARY.ordinal(), title = p.rarity() == com.mythicpowers.power.Rarity.SECRET;
            check(p.displayName() + " was rolled: " + s.broadcasts, pm.get(a.p) == p && loud == s.broadcasts.stream().anyMatch(l -> l.contains("Lucky") && l.contains(rarity) && l.contains(p.displayName())));
            check(p.displayName() + ": the others' screens: " + b.titles, title == b.titles.stream().anyMatch(l -> l.contains("VoidBorn HAS AWAKENED") && l.contains("Lucky rolled " + p.displayName() + ", the rarest power in existence")));
        }
        a.quit();
        b.quit();
        s.ticks(300);
        quiet("rolls that everybody hears of");
    }

    /** Somebody whose power was taken out of the plugin (2.9.0) gets a new one for free when they come back, and keeps their kills. */
    private static void gone() throws Exception {
        org.bukkit.NamespacedKey key = (org.bukkit.NamespacedKey) Fake.get(pm, "powerKey");
        for (String power : List.of("SPORE", "MANTICORE", "WISP", "Kitsune")) {
            String name = power.charAt(0) + power.substring(1).toLowerCase();
            Human a = s.join("Old" + name, 0, 0);
            a.p.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.STRING, power);
            pm.setKills(a.p, 33);
            check(name + " is gone", pm.get(a.p) == null && name.equals(pm.removedPower(a.p)));
            // (nothing breaks while they have none)
            for (int slot = 1; slot <= 3; slot++) pm.cast(a.p, slot);
            plugin.gui().openCodex(a.p);
            s.ticks(10);
            a.quit();
            s.ticks(5);
            quiet(name + " before the new roll");
            a = s.join("Old" + name, 0, 0);
            int waited = 0;
            while (!pm.isRolling(a.p) && waited++ < 400) s.ticks(1);
            check(name + ": a new roll begins by itself after " + waited + " ticks, also where first rolls are off", pm.isRolling(a.p) && !plugin.getConfig().getBoolean("roll.on-first-join"));
            check(name + ": and they know why", a.sees("Your power, " + name + ", isn't in MythicPowers anymore. You get a new one for free, and you keep all your kills!"));
            for (int i = 0; i < 1500 && pm.isRolling(a.p); i++) s.ticks(1);
            Power now = pm.get(a.p);
            check(name + ": they have a new power (" + now + ") and all their kills (" + pm.kills(a.p) + ")", now != null && pm.kills(a.p) == 33 && pm.removedPower(a.p) == null);
            check(name + ": everything they had unlocked is unlocked", now != null && pm.unlocked(a.p, 2) && pm.unlocked(a.p, 3));
            a.quit();
            s.ticks(5);
            a = s.join("Old" + name, 0, 0);
            s.ticks(400);
            check(name + ": it happens once", !pm.isRolling(a.p) && pm.get(a.p) == now);
            a.quit();
            s.ticks(50);
            quiet(name + " is replaced");
        }
    }

    /** Rolls of every kind, with people who do silly things. */
    private static void rolls() {
        for (String style : List.of("cards", "reel", "awakening", "wheel")) {
            plugin.getConfig().set("roll.style", style);
            for (int k = 0; k < 6; k++) {
                Human a = s.join("Roller" + k, 0, 0);
                s.ticks(5);
                boolean began = plugin.rolls().start(a.p, k == 0 ? Power.EREBUS : k == 1 ? Power.STARFALL : k == 2 ? Power.UMBRA : null);
                check(style + ": the roll begins", began && pm.isRolling(a.p));
                a.health = 20;
                int most = 0;
                for (int i = 0; i < 1500 && pm.isRolling(a.p); i++) {
                    if (k == 3 && i % 7 == 0) plugin.rolls().press(a.p);
                    if (k == 4 && i == 60) plugin.rolls().skip(a.p);
                    if (k == 5 && i == 50) a.p.teleport(new Location(s.world, 500, 64, 500));
                    if (i == 30) a.p.damage(5, (org.bukkit.damage.DamageSource) null);
                    s.ticks(1);
                    most = i;
                }
                check(style + ": nothing hurts somebody who rolls", a.health == 20);
                check(style + ": it is over after " + most + " ticks (" + (k == 5 ? "teleported away" : k == 4 ? "skipped" : "") + ")", !pm.isRolling(a.p) && (k != 5 || most < 55));
                check(style + ": and they know what they have", a.sees(pm.get(a.p).displayName()) || a.sees(pm.get(a.p).displayName().toUpperCase()));
                s.ticks(150);
                check(style + ": nothing is left: " + s.effects() + ", " + a.bars.size() + " bars", s.effects() <= 2 && a.bars.isEmpty());
                a.quit();
                quiet("rolling " + style);
            }
        }
        // in the middle of a roll they walk through a portal, die, leave, or something about the server changes
        String[] what = {"into the nether", "dies", "leaves", "becomes a spectator", "powers are turned off", "powers are turned off in this world", "effects get the other look", "the resource pack is gone"};
        for (String style : List.of("cards", "reel", "awakening", "wheel")) {
            plugin.getConfig().set("roll.style", style);
            for (int k = 0; k < what.length; k++) {
                for (int when : new int[]{2, 40, 110, 190}) {
                    Human a = s.join("Trouble", 0, 0);
                    s.ticks(35);
                    a.health = 20;
                    if (pm.isRolling(a.p) || !plugin.rolls().start(a.p, when == 190 ? Power.EREBUS : null)) check(style + ": the roll begins", false);
                    Power got = pm.get(a.p);
                    s.ticks(when);
                    boolean still = pm.isRolling(a.p);
                    switch (k) {
                        case 0 -> a.p.teleport(new Location(s.other, 0, 64, 0));
                        case 1 -> a.kill();
                        case 2 -> a.quit();
                        case 3 -> a.set.put("GameMode", GameMode.SPECTATOR);
                        case 4 -> plugin.getConfig().set("plugin.enabled", false);
                        case 5 -> plugin.getConfig().set("disabled-worlds", List.of("world"));
                        case 6 -> plugin.getConfig().set("vfx.real-light", false);
                        default -> s.call(new org.bukkit.event.player.PlayerResourcePackStatusEvent(a.p, UUID.nameUUIDFromBytes("mythicpowers:sounds".getBytes()), org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.DISCARDED));
                    }
                    s.ticks(20);
                    if (k == 1) s.respawn(a, 9, 9);
                    s.ticks(1200);
                    String name = style + ", " + what[k] + " after " + when + " ticks" + (still ? "" : " (it was over)");
                    check(name + ": it is over", !pm.isRolling(a.p));
                    plugin.getConfig().set("plugin.enabled", true);
                    plugin.getConfig().set("disabled-worlds", List.of());
                    plugin.getConfig().set("vfx.real-light", true);
                    s.ticks(150);
                    check(name + ": nothing is left: " + s.effects() + ", " + a.bars.size() + " bars", s.effects() <= 2 && (k == 2 || a.bars.isEmpty()));
                    check(name + ": they have the power it was for: " + pm.get(a.p) + ", " + got, pm.get(a.p) == got);
                    quiet(name);
                    if (k != 2) a.quit();
                    a.set.clear();
                    s.ticks(5);
                }
            }
        }
        plugin.getConfig().set("roll.style", "cards");
        // a villager, a horse, an item frame next to somebody who rolls
        Human a = s.join("Roller", 0, 0);
        s.ticks(5);
        Thing horse = s.mob(1, 1);
        plugin.rolls().start(a.p, null);
        s.ticks(5);
        PlayerInteractEntityEvent on = s.call(new PlayerInteractEntityEvent(a.p, horse.entity, EquipmentSlot.HAND));
        check("somebody who rolls can't get on a horse", on.isCancelled());
        s.things.remove(horse);
        a.quit();
        s.ticks(5);
        // somebody who joins while they look at the "You died!" screen
        plugin.getConfig().set("roll.on-first-join", true);
        Human d = s.join("Ghost", 0, 0);
        d.health = 0;
        s.ticks(200);
        check("a first roll waits for somebody who is dead", !pm.isRolling(d.p) && !pm.has(d.p));
        s.respawn(d, 0, 0);
        s.ticks(60);
        check("...and begins when they are back", pm.isRolling(d.p));
        d.quit();
        plugin.getConfig().set("roll.on-first-join", false);
        s.ticks(5);
        quiet("rolls");
    }

    /** Leaving and coming back doesn't end a silence (2.7.0). */
    private static void silence() {
        Human a = mage("Silent", 0, 0, Power.EMBER);
        pm.silence(a.p, 200);
        a.quit();
        a = s.join("Silent", 0, 0);
        check("still silenced after coming back: " + pm.silenceRemaining(a.p), pm.silenceRemaining(a.p) > 8);
        check("...so nothing can be cast", !cast(a, 1));
        a.quit();
        quiet("silence");
    }

    /** A key that can't cast says why, and the bar stays. */
    private static void keys() {
        Human a = mage("Ann", 0, 0, Power.EMBER);
        s.ticks(10);
        cast(a, 1);
        s.ticks(4);
        a.forget();
        pm.cast(a.p, 1);
        s.ticks(20);
        check("too early: the bar is still there: " + a.hotbar.get(0), a.hotbar.stream().noneMatch(l -> l.contains("cooldown")) && !a.hotbar.isEmpty());
        a.forget();
        pm.setHud(a.p, false);
        pm.cast(a.p, 1);
        s.ticks(4);
        check("too early without the bar: in words " + a.hotbar, a.sees("is on cooldown"));
        pm.setHud(a.p, true);
        s.slowly(24);
        a.set.put("GameMode", GameMode.SPECTATOR);
        a.forget();
        s.ticks(60);
        check("no bar for a spectator", a.hotbar.isEmpty());
        a.set.put("GameMode", GameMode.SURVIVAL);
        // a kill is news at the top of the screen
        pm.setKills(a.p, 1);
        Human b = mage("Bob", 0, 3, Power.GLACIER);
        b.health = 0.5;
        b.p.damage(5, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MAGIC).withCausingEntity(a.p).withDirectEntity(a.p).build());
        s.ticks(2);
        check("a kill: " + a.bars.stream().map(x -> MiniServer.plain(x.name()) + " " + x.progress()).toList(), a.bars.size() == 1 && MiniServer.plain(a.bars.get(0).name()).contains("2/5")
                && Math.abs(a.bars.get(0).progress() - 0.4) < 0.01);
        s.ticks(120);
        check("...which goes by itself", a.bars.isEmpty());
        s.respawn(b, 0, 3);
        b.quit();
        a.quit();
        s.ticks(5);
        quiet("keys");
    }

    /** Presses F this often, with or without sneaking. @return true if one of them swapped what they hold, like in Minecraft */
    private static boolean tapF(Human h, int times, boolean sneak) {
        boolean swapped = false;
        if (sneak) {
            h.set.put("Sneaking", true);
            s.call(new org.bukkit.event.player.PlayerToggleSneakEvent(h.p, true));
        }
        for (int i = 0; i < times; i++) {
            s.slowly(2);
            swapped |= !s.call(new org.bukkit.event.player.PlayerSwapHandItemsEvent(h.p, new ItemStack(Material.DIAMOND_SWORD), new ItemStack(Material.SHIELD))).isCancelled();
        }
        s.slowly(12);
        if (sneak) {
            h.set.put("Sneaking", false);
            s.call(new org.bukkit.event.player.PlayerToggleSneakEvent(h.p, false));
        }
        return swapped;
    }

    /** Hold Shift and tap F one, two or three times. */
    private static void pressing() {
        Human a = mage("Ann", 0, 0, Power.EMBER);
        a.look(0, 20);
        for (int taps = 1; taps <= 3; taps++) {
            pm.resetCooldowns(a.p);
            boolean swapped = tapF(a, taps, true);
            for (int slot = 1; slot <= 3; slot++) check(taps + " taps: ability " + slot + " is " + (slot == taps ? "cast" : "not cast"), pm.remaining(a.p, slot) > 0 == (slot == taps));
            check(taps + " taps: the hands stay as they are", !swapped);
            s.ticks(200);
        }
        pm.resetCooldowns(a.p);
        check("F alone swaps hands, like in Minecraft", tapF(a, 1, false) && pm.remaining(a.p, 1) == 0);
        // somebody without a power, and where powers are off
        plugin.getConfig().set("disabled-worlds", List.of("world"));
        check("Shift + F swaps hands where powers are off", tapF(a, 1, true) && pm.remaining(a.p, 1) == 0);
        plugin.getConfig().set("disabled-worlds", List.of());
        a.quit();
        s.ticks(300);
        quiet("pressing keys");
    }

    private static void slay(Human killer, Human victim) {
        victim.health = 0.5;
        victim.p.damage(5, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MAGIC).withCausingEntity(killer.p).withDirectEntity(killer.p).build());
        s.respawn(victim, 0, 3);
    }

    /** Player kills unlock the second ability and the ultimate, each player only once in a while. */
    private static void kills() {
        Human a = mage("Slayer", 0, 0, Power.EMBER);
        pm.setKills(a.p, 0);
        List<Human> others = new ArrayList<>();
        for (int i = 0; i < 20; i++) others.add(mage("Victim" + i, 0, 3, Power.GLACIER));
        check("at first only ability 1", cast(a, 1) && !cast(a, 2) && !cast(a, 3));
        for (int i = 0; i < 20; i++) {
            if (i == 5) check("5 kills: ability 2", cast(a, 2) && !cast(a, 3));
            a.forget();
            slay(a, others.get(i));
            if (i == 4) check("...and it says so: " + a.titles + a.chat, a.sees(pm.spec(Power.EMBER, 2).name()));
            if (i == 2) {
                slay(a, others.get(i));
                check("the same player again doesn't count: " + pm.kills(a.p), pm.kills(a.p) == 3 && a.sees("too recently"));
            }
        }
        check("20 kills: " + pm.kills(a.p) + ", the ultimate", pm.kills(a.p) == 20 && cast(a, 3));
        check("a streak of 20 on the bar", plugin.stats().streak(a.p) == 20);
        a.kill();
        check("...which ends when they die", plugin.stats().streak(a.p) == 0 && pm.kills(a.p) == 20);
        s.respawn(a, 0, 0);
        for (Human o : others) o.quit();
        a.quit();
        s.ticks(300);
        quiet("kills");
    }

    /** Whom you trust your abilities never hurt or move. */
    private static void trust() {
        Human a = mage("Ann", 0, 0, Power.EMBER), b = s.join("Bob", 0, 5);
        a.look(0, 12);
        s.run(a, "trust", "Bob");
        int hurt = 0, moved = 0;
        for (Power power : Power.values()) {
            for (int slot = 1; slot <= 3; slot++) {
                give(a, power);
                a.put(new Location(s.world, 0, 64, 0, 0, 12));
                s.respawn(b, 0, 5);
                b.v.zero();
                cast(a, slot);
                s.ticks(110);
                if (b.health < 20) hurt++;
                if (b.at().distance(new Location(s.world, 0, 64, 5)) > 0.6) moved++;
            }
        }
        check("every ability at somebody who is trusted: " + hurt + " hurt them, " + moved + " moved them", hurt == 0 && moved == 0);
        s.run(a, "untrust", "Bob");
        give(a, Power.EMBER);
        a.put(new Location(s.world, 0, 64, 0, 0, 12));
        s.respawn(b, 0, 5);
        cast(a, 1);
        s.ticks(30);
        check("and after /power untrust they are hurt again", b.health < 20);
        a.quit();
        b.quit();
        s.ticks(300);
        quiet("trust");
    }

    /** The /power screen (2.8.0): every button is on its place, does what it says, and the same without the resource pack. */
    private static void powerScreen() {
        for (boolean dark : new boolean[]{true, false}) {
            String look = dark ? "the /power screen" : "the grey /power menu";
            plugin.getConfig().set("hud.menus", dark);
            plugin.getConfig().set("vfx.ambient-particles", true);
            Human a = mage("Screen" + dark, 0, 0, Power.EREBUS);
            s.ticks(80);
            s.run(a);
            s.ticks(2);
            ItemStack[] slots = MiniServer.menu(a).slots();
            Map<Integer, String> want = new HashMap<>(Map.of(4, "Void", 2, "Passive", 6, "Controls", 19, pm.spec(Power.EREBUS, 1).name(), 22, pm.spec(Power.EREBUS, 2).name(),
                    25, pm.spec(Power.EREBUS, 3).name(), 45, "Skill bar", 47, "Trusted Players", 49, "Power Codex", 53, "Close"));
            want.put(46, "Particles: ON");
            for (Map.Entry<Integer, String> e : want.entrySet()) {
                ItemStack it = slots[e.getKey()];
                check(look + ": button " + e.getKey() + " is " + e.getValue() + ", not " + (it == null ? "nothing" : MiniServer.name(it)), it != null && MiniServer.name(it).toLowerCase(java.util.Locale.ROOT).contains(e.getValue().toLowerCase(java.util.Locale.ROOT)));
            }
            if (dark) for (int i = 0; i < 54; i++) check(look + " has nothing at " + i, want.containsKey(i) || slots[i] == null);
            String title = MiniServer.title(a);
            check(look + ": its title: " + title, title.contains("Void Power") && title.contains("KILLS") == dark && title.contains("BLACK") == dark);
            check(look + ": a right-click on the orb hides it from its own player", pm.orbView(a.p) && pm.orbOn(a.p));
            press(a, 4, ClickType.RIGHT);
            s.ticks(2);
            check(look + ": ...only that", !pm.orbView(a.p) && pm.orbOn(a.p) && MiniServer.title(a).contains("Void Power"));
            press(a, 4, ClickType.RIGHT);
            s.ticks(2);
            check(look + ": and another one shows it again", pm.orbView(a.p));
            press(a, 4, ClickType.LEFT);
            s.ticks(4);
            check(look + ": a click on the orb turns it off", !pm.orbOn(a.p) && orbs(a).isEmpty() && MiniServer.title(a).contains("Void Power"));
            press(a, 4, ClickType.RIGHT);
            s.ticks(2);
            check(look + ": without one there is no view to change", pm.orbView(a.p) && !pm.orbOn(a.p));
            press(a, 4, ClickType.LEFT);
            s.ticks(20);
            check(look + ": and another click turns it on", pm.orbOn(a.p) && orbs(a).size() == 2);
            press(a, 46, ClickType.LEFT);
            s.ticks(2);
            check(look + ": a click on the particles turns them off", !pm.particles(a.p) && MiniServer.name(MiniServer.menu(a).slots()[46]).equals("Particles: OFF"));
            press(a, 46, ClickType.LEFT);
            s.ticks(2);
            check(look + ": and on again", pm.particles(a.p) && MiniServer.name(MiniServer.menu(a).slots()[46]).equals("Particles: ON"));
            pm.setParticles(a.p, false);
            plugin.getConfig().set("vfx.ambient-particles", false);
            press(a, 6, ClickType.LEFT);
            s.ticks(2);
            check(look + ": the mouse opens the keys: " + MiniServer.title(a), MiniServer.title(a).contains("Keybinds"));
            s.run(a);
            s.ticks(2);
            press(a, 49, ClickType.LEFT);
            s.ticks(2);
            check(look + ": the book opens the codex: " + MiniServer.title(a), MiniServer.title(a).contains("Codex"));
            // while an ability recharges its button says so, on the same place, and it stays up to date by itself
            s.run(a);
            s.ticks(2);
            pm.cast(a.p, 1);
            s.ticks(30);
            check(look + " is still open and up to date", MiniServer.menu(a) != null && MiniServer.menu(a).slots()[19] != null);
            // and a locked one says how many kills it takes
            a.p.closeInventory();
            pm.setKills(a.p, 1);
            s.run(a);
            s.ticks(2);
            if (dark) check(look + ": locked abilities say how many kills: " + MiniServer.title(a), MiniServer.title(a).contains("1/" + pm.requiredKills(Power.EREBUS, 3)));
            quiet(look);
            a.p.closeInventory();
            a.quit();
            s.ticks(10);
        }
        plugin.getConfig().set("hud.menus", true);
    }

    /** The Codex: all thirty powers on one page, the Mythic ones in the top row (2.10.0). */
    private static void codex() {
        for (boolean dark : new boolean[]{true, false}) {
            plugin.getConfig().set("hud.menus", dark);
            Human a = mage("Reader" + dark, 0, 0, Power.UMBRA);
            a.op = true;
            s.ticks(60);
            plugin.gui().openCodex(a.p);
            s.ticks(2);
            ItemStack[] slots = MiniServer.menu(a).slots();
            Map<Power, Integer> where = new HashMap<>();
            for (int i = 0; i < 45; i++) for (Power p : Power.values()) if (slots[i] != null && MiniServer.name(slots[i]).contains(p.displayName())) check(p.displayName() + " is there once: " + i + " " + where.get(p), where.put(p, i) == null);
            check("every power is on one page: " + where.size(), where.size() == Power.values().length && slots[48] == null | !dark && slots[50] == null | !dark);
            for (Map.Entry<Power, Integer> e : where.entrySet()) check(e.getKey().displayName() + " is in the right row: " + e.getValue(), e.getValue() < 9 == (e.getKey().rarity() == com.mythicpowers.power.Rarity.SECRET));
            check("the same on both sides", where.values().stream().filter(i -> i < 9).allMatch(i -> where.containsValue(8 - i)));
            press(a, where.get(Power.EREBUS), ClickType.LEFT);
            s.ticks(2);
            check("a click opens it: " + MiniServer.title(a), MiniServer.title(a).contains("Void"));
            a.p.closeInventory();
            s.run(a, "list");
            check("/power list has six rarities, and Void and Eclipse", List.of("COMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "VOIDBORN", "Void", "Eclipse").stream().allMatch(a::sees) && !a.sees("Oblivion") && !a.sees("Solaris"));
            // what an admin gives somebody
            s.run(a, "set", a.name, "void");
            check("/power set ... void gives Void", pm.get(a.p) == Power.EREBUS);
            s.run(a, "set", a.name, "solaris");
            check("/power set ... solaris gives Eclipse", pm.get(a.p) == Power.UMBRA);
            a.quit();
            s.ticks(20);
        }
        plugin.getConfig().set("hud.menus", true);
        quiet("the codex");
    }

    private static void press(Human h, int slot, ClickType click) {
        s.call(new InventoryClickEvent(h.view, InventoryType.SlotType.CONTAINER, slot, click, InventoryAction.PICKUP_ALL));
    }

    /** What an item says under its name. */
    private static String lore(ItemStack it) {
        List<Component> all = it == null || it.getItemMeta() == null ? null : it.getItemMeta().lore();
        StringBuilder b = new StringBuilder();
        if (all != null) for (Component c : all) b.append(MiniServer.plain(c)).append('\n');
        return b.toString();
    }

    /** Where the button with this name is in the menu that somebody looks at (changed settings have a pencil in front), or -1. */
    private static int button(Human h, String name) {
        ItemStack[] all = MiniServer.menu(h) == null ? new ItemStack[0] : MiniServer.menu(h).slots();
        for (int i = 0; i < all.length; i++) if (all[i] != null && MiniServer.name(all[i]).replace("✎ ", "").equals(name)) return i;
        return -1;
    }

    private static String button(Human h, int at) {
        return at < 0 ? "not there" : lore(MiniServer.menu(h).slots()[at]);
    }

    /** True if ability 1, ability 2 and the ultimate of every power take this long. */
    private static boolean everyPower(double one, double two, double three) {
        double[] want = {one, two, three};
        for (Power p : Power.values()) for (int slot = 1; slot <= 3; slot++) if (pm.cooldownSeconds(p, slot) != want[slot - 1]) return false;
        return true;
    }

    /** Every power has the same cooldowns: 15 seconds for ability 1, 30 for ability 2 and 100 for the ultimate (2.9.4). */
    private static void cooldowns() {
        plugin.reloadAll();
        int[] want = {15, 30, 100}, cards = {19, 22, 25};
        Human a = mage("Cora", 0, 0, Power.EMBER), b = mage("Dan", 0, 5, Power.GLACIER);
        a.op = true;
        for (Power p : Power.values()) {
            give(a, p);
            a.forget();
            s.run(a, "info");
            check(p.displayName() + " says so in the chat", a.sees("· 15s") && a.sees("· 30s") && a.sees("· 100s"));
            s.run(a);
            s.ticks(2);
            for (int slot = 1; slot <= 3; slot++) {
                String says = button(a, cards[slot - 1]);
                check(p.displayName() + ": its menu says " + want[slot - 1] + " seconds for ability " + slot + ": " + says, says.contains("Cooldown: " + want[slot - 1] + "s\n"));
            }
            a.p.closeInventory();
            for (int slot = 1; slot <= 3; slot++) {
                a.put(new Location(s.world, 0, 64, 0));
                b.put(new Location(s.world, 0, 64, 5, 180, 0));
                b.health = 20;
                s.ticks(10);
                boolean began = cast(a, slot);
                double left = pm.remaining(a.p, slot);
                check(p.displayName() + ": ability " + slot + " can be used again in " + left + " seconds", began && left <= want[slot - 1] && left > want[slot - 1] - 2);
            }
        }
        check("every power has the same", everyPower(15, 30, 100));
        // an admin changes it for all of them at once, also for a cooldown that is already running
        give(a, Power.EMBER);
        cast(a, 1);
        s.run(a, "config", "abilities");
        s.ticks(2);
        int at = button(a, "Ability 1 Cooldown");
        check("the settings menu has it: " + button(a, at), button(a, at).contains("Now: 15  seconds"));
        press(a, at, ClickType.LEFT);
        s.ticks(2);
        double left = pm.remaining(a.p, 1);
        check("a click makes it 16 seconds in every power, for a running one too: " + left, everyPower(16, 30, 100) && left > 14.5 && left <= 16);
        press(a, button(a, "Ultimate Cooldown"), ClickType.RIGHT);
        s.ticks(2);
        check("...and the ultimate 99", everyPower(16, 30, 99));
        press(a, button(a, "Ability 1 Cooldown"), ClickType.SHIFT_RIGHT);
        s.ticks(2);
        press(a, button(a, "Ultimate Cooldown"), ClickType.SHIFT_RIGHT);
        s.ticks(2);
        check("reset: like at first", everyPower(15, 30, 100));
        // one ability can have a number of its own
        String own = "powers.ember.abilities.1.cooldown";
        s.run(a, "config", "powers.ember.abilities.1");
        s.ticks(2);
        at = button(a, "Cooldown");
        check("Ember's is like in every power: " + button(a, at), button(a, at).contains("Now: 15s  (like every power)") && button(a, at).contains("reset (like every power)") && !button(a, at).contains("Changed"));
        press(a, at, ClickType.LEFT);
        s.ticks(2);
        check("a click there gives it one of its own: " + button(a, at), pm.cooldownSeconds(Power.EMBER, 1) == 16 && pm.cooldownSeconds(Power.GLACIER, 1) == 15 && button(a, at).contains("Now: 16.0  seconds")
                && button(a, at).contains("Changed from the default (like every power)"));
        plugin.getConfig().set("abilities.ability-1-cooldown", 40);
        plugin.saveConfig();
        plugin.reloadAll();
        check("...which stays when the others change", pm.cooldownSeconds(Power.EMBER, 1) == 16 && pm.cooldownSeconds(Power.GLACIER, 1) == 40);
        plugin.getConfig().set("abilities.ability-1-cooldown", 15);
        plugin.getConfig().set(own, 0.0);
        plugin.saveConfig();
        plugin.reloadAll();
        press(a, at, ClickType.RIGHT);
        s.ticks(2);
        check("nothing is shorter than no cooldown at all: " + plugin.getConfig().get(own), plugin.getConfig().getDouble(own) == 0 && !cast(a, 1));
        press(a, at, ClickType.SHIFT_LEFT);
        s.ticks(2);
        press(a, 23, ClickType.LEFT);
        s.ticks(2);
        check("the number pad adds to it: " + plugin.getConfig().get(own), plugin.getConfig().getDouble(own) == 0.1);
        press(a, button(a, "↺ Reset to the default"), ClickType.LEFT);
        s.ticks(2);
        check("...and Reset makes it like in every power again: " + plugin.getConfig().get(own), plugin.getConfig().getDouble(own) == -1 && everyPower(15, 30, 100));
        press(a, 24, ClickType.LEFT);
        s.ticks(2);
        check("the number pad begins at 15 then: " + plugin.getConfig().get(own), plugin.getConfig().getDouble(own) == 16);
        a.p.closeInventory();
        plugin.getConfig().set(own, "fast");
        plugin.saveConfig();
        plugin.reloadAll();
        check("a word instead of a number is reported, and changes nothing: " + plugin.configProblems(), plugin.configProblems().size() == 1 && plugin.configProblems().get(0).path().equals(own) && everyPower(15, 30, 100));
        plugin.getConfig().set(own, -1.0);
        plugin.saveConfig();
        plugin.reloadAll();
        check("-1 is no mistake: " + plugin.configProblems(), plugin.configProblems().isEmpty());
        a.op = false;
        a.quit();
        b.quit();
        s.ticks(400);
        quiet("cooldowns");
    }

    /** Clicks on everything in every menu, for long, and nothing can ever be taken out. */
    private static void menus() {
        Random random = new Random(7);
        ClickType[] clicks = {ClickType.LEFT, ClickType.LEFT, ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT, ClickType.NUMBER_KEY, ClickType.DROP, ClickType.DOUBLE_CLICK};
        Map<String, Integer> seen = new TreeMap<>();
        for (int round = 0; round < 2; round++) {
            Human a = mage("Menu" + round, 0, 0, Power.EREBUS);
            a.op = round == 1;
            Human b = mage("Bob", 0, 3, Power.EMBER);
            boolean taken = false, put = false;
            // (in the first round without the dark look of 2.7.0, like for players without the resource pack)
            plugin.getConfig().set("hud.menus", round == 1);
            int empty = 0;
            List<String[]> doors = List.of(new String[]{}, new String[]{"keybinds"}, new String[]{"trust"}, new String[]{"recipe"}, new String[]{"config"}, new String[]{"settings"},
                    new String[]{"config", "power", "erebus"}, new String[]{"config", "search", "damage"}, new String[]{"config", "changes"}, new String[]{"config", "problems"}, new String[]{"config", "hud"});
            for (int i = 0; i < (round == 0 ? 500 : 1800); i++) {
                if (MiniServer.menu(a) == null) {
                    if (pm.isRolling(a.p)) s.ticks(400);
                    if (!pm.has(a.p)) give(a, Power.EREBUS);
                    s.run(a, doors.get(random.nextInt(doors.size())));
                    s.ticks(2);
                    continue;
                }
                seen.merge(MiniServer.title(a).replaceAll("[\\uE000-\\uF8FF]", "").replaceAll("[0-9/]+", "#").trim(), 1, Integer::sum);
                for (ItemStack x : MiniServer.menu(a).slots()) if (x == null) empty++;
                // nothing of theirs can be put into a menu either: with shift from their own things, with a number key, or by drawing
                ClickType with = clicks[random.nextInt(clicks.length)];
                InventoryClickEvent own = new InventoryClickEvent(a.view, InventoryType.SlotType.CONTAINER, 54 + random.nextInt(36), with, InventoryAction.MOVE_TO_OTHER_INVENTORY);
                InventoryDragEvent drag = new InventoryDragEvent(a.view, null, new ItemStack(Material.DIRT), false, Map.of(random.nextInt(54), new ItemStack(Material.DIRT)));
                String was = MiniServer.title(a);
                s.call(own);
                s.call(drag);
                if (!own.isCancelled() || !drag.isCancelled()) {
                    if (!put) System.out.println("  something can be put into \"" + was + "\" (" + own.isCancelled() + ", " + drag.isCancelled() + ")");
                    put = true;
                }
                if (MiniServer.menu(a) == null) continue;
                int slot = random.nextInt(MiniServer.menu(a).slots().length);
                ItemStack it = MiniServer.menu(a).slots()[slot];
                if (it == null || MiniServer.name(it).isBlank()) continue;
                InventoryClickEvent e = new InventoryClickEvent(a.view, InventoryType.SlotType.CONTAINER, slot, clicks[random.nextInt(clicks.length)], InventoryAction.PICKUP_ALL);
                s.call(e);
                if (!e.isCancelled()) taken = true;
                s.ticks(2);
                if (!s.problems().isEmpty()) System.out.println("  after a click on \"" + MiniServer.name(it) + "\"");
                quiet("a click in a menu");
            }
            check("nothing can be taken out of a menu", !taken);
            check("nothing can be put into one", !put);
            check(round == 0 ? "the old look has glass between the buttons" : "the dark look has nothing between the buttons", (empty > 0) == (round == 1 && plugin.sounds().skillBar(a.p)));
            b.quit();
            a.quit();
            s.ticks(10);
        }
        // (whatever they clicked on: the powers are on again)
        plugin.getConfig().set("plugin.enabled", true);
        plugin.getConfig().set("disabled-worlds", new ArrayList<String>());
        check("the menus were all open: " + seen.keySet(), seen.size() > 25);
        System.out.println("  " + seen.size() + " different menus were open");
    }

    /** Every command, right and wrong, by players and admins. */
    private static void commands() {
        Random random = new Random(3);
        plugin.reloadAll();
        Human a = mage("Ann", 0, 0, Power.EMBER);
        Human b = mage("Bob", 0, 3, Power.GLACIER);
        List<String> first = List.of("help", "info", "list", "cast", "choose", "keybinds", "trust", "untrust", "trusted", "hud", "orb", "orbs", "particles", "roll", "recipe", "pack", "version", "stats", "top", "reroll", "set",
                "reset", "resetcd", "resetpicks", "kills", "reload", "settings", "givecard", "config", "plugin", "nonsense", "keys", "sounds");
        List<String> more = List.of("Bob", "Ann", "Nobody", "1", "2", "3", "99", "-5", "x", "erebus", "ember", "set", "on", "off", "toggle", "list", "enable", "disable", "view", "world", "keys", "kills", "streak",
                "damage", "hud", "power", "search", "status", "");
        for (int round = 0; round < 2; round++) {
            a.op = round == 1;
            for (int i = 0; i < 700; i++) {
                List<String> words = new ArrayList<>(List.of(first.get(random.nextInt(first.size()))));
                for (int k = random.nextInt(4); k > 0; k--) words.add(more.get(random.nextInt(more.size())));
                String[] line = words.toArray(String[]::new);
                s.run(a, line);
                try {
                    s.power.getTabCompleter().onTabComplete(a.p, s.power, "power", line);
                } catch (RuntimeException ex) {
                    s.errors.add(ex);
                }
                if (i % 9 == 0) s.ticks(3);
                quiet("/power " + String.join(" ", words));
            }
        }
        a.op = true;
        s.run(a, "plugin", "on");
        s.run(a, "settings", "enable", "world");
        s.ticks(900);
        a.forget();
        pm.setHudKeys(a.p, true);
        s.run(a, "hud", "keys");
        check("/power hud keys: " + a.chat, a.sees("keys") && !pm.hudKeys(a.p));
        a.forget();
        s.run(a, "stats", "bOB");
        check("/power stats knows how a name is written: " + a.chat.get(0), a.sees("Statistics of Bob"));
        b.health = 0;
        a.forget();
        s.run(a, "reroll", "Bob");
        check("/power reroll for somebody who is dead: " + a.chat, a.sees("is dead right now") && !pm.isRolling(b.p));
        s.respawn(b, 0, 3);
        a.quit();
        b.quit();
        quiet("commands");
    }

    /** The server stops or reloads: no menu stays open, no effect stays, a used card comes back (2.7.0). */
    private static void stop(Path home) throws Exception {
        Human a = s.join("Ann", 0, 0);
        give(a, Power.EREBUS);
        s.ticks(2);
        s.run(a);
        s.ticks(2);
        check("a menu is open: " + MiniServer.title(a) + " " + a.chat + " on " + plugin.getConfig().get("plugin.enabled") + " " + plugin.getConfig().get("disabled-worlds"), MiniServer.menu(a) != null);
        Human c = mage("Card", 5, 5, Power.EMBER);
        c.bag.slots()[0] = plugin.rerollCard().create(1);
        click(c, Action.RIGHT_CLICK_AIR, null, EquipmentSlot.HAND);
        s.ticks(3);
        Human r = s.join("Roller", 9, 9);
        plugin.rolls().start(r.p, null);
        s.ticks(20);
        s.stop();
        check("the menu is closed", MiniServer.menu(a) == null);
        check("the card is back", c.bag.count(plugin.rerollCard().create(1).getType()) == 1);
        check("no effect stays: " + s.effects(), s.effects() == 0);
        check("no bar stays", r.bars.isEmpty() && a.bars.isEmpty());
        check("the statistics are saved", Files.exists(home.resolve("stats.yml")));
        quiet("stopping");
    }
}
