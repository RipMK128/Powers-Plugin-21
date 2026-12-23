package com.mythicpowers.test;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.test.MiniServer.Human;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Everything at once (2.8.1): eight players on the pretend server who join, fight, roll, die, leave, click in menus, walk through
 * portals and change settings at random, for a long time. Whatever they do, nothing goes wrong, and once they have all left nothing
 * is in the world or in the plugin's memory anymore. The same number always gives the same story.
 * ChaosTest &lt;an empty folder&gt; &lt;src/main/resources&gt; &lt;number&gt; &lt;ticks&gt;
 */
public final class ChaosTest {

    private static final String[] NAMES = {"Ann", "Bob", "Cam", "Dan", "Eva", "Fin", "Gus", "Hal"};
    private static final ClickType[] CLICKS = {ClickType.LEFT, ClickType.LEFT, ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.NUMBER_KEY, ClickType.DROP};
    private static final String[][] DOORS = {{}, {}, {"keybinds"}, {"trust"}, {"recipe"}, {"config"}, {"settings"}, {"stats"}, {"top"}, {"config", "hud"}, {"orb"}, {"orbs", "on"}, {"orbs", "off"}, {"orbs", "view"}, {"particles"}, {"particles", "on"}, {"hud"}};

    private static MiniServer s;
    private static MythicPowers plugin;
    private static PowerManager pm;
    private static Random r;
    private static final Human[] ALL = new Human[NAMES.length];
    /** The last things that happened, for when something goes wrong. */
    private static final Deque<String> STORY = new ArrayDeque<>();
    private static final Map<String, String> WRONG = new TreeMap<>();

    public static void main(String[] args) throws Exception {
        s = new MiniServer(Files.createTempDirectory(Path.of(args[0]), "server"), Path.of(args[1]));
        plugin = s.plugin;
        pm = plugin.powers();
        r = new Random(Long.parseLong(args[2]));
        int ticks = Integer.parseInt(args[3]), did = 0;
        s.ticks(5);
        for (int t = 0; t < ticks; t++) {
            for (int n = 0; n < 2; n++) {
                int i = r.nextInt(ALL.length);
                String what = ALL[i] == null ? come(i) : ALL[i].health <= 0 ? dead(i) : act(i);
                if (what == null) continue;
                did++;
                STORY.addLast(NAMES[i] + " " + what);
                if (STORY.size() > 12) STORY.removeFirst();
            }
            s.ticks(1);
            for (String p : s.problems()) WRONG.putIfAbsent(p, String.join(", ", STORY));
            s.errors.clear();
        }
        plugin.getConfig().set("plugin.enabled", true);
        for (Human h : ALL) if (h != null) h.quit();
        s.ticks(1500);
        for (String p : s.problems()) WRONG.putIfAbsent("when everybody had left: " + p, "");
        // (Minecraft shows no name over somebody whom something rides: only their own game may hear of their orb)
        for (Human h : s.everybody()) {
            for (var told : h.handle.connection.got) if (told.vehicle() != h.handle.id && told.passengers().length > 0) WRONG.put("somebody else's name isn't shown in " + h.name + "'s game", "");
        }
        if (s.effects() > 0) WRONG.put(s.effects() + " effects are left when everybody has gone", "");
        // (a few lists are only emptied when they are needed again, or after some minutes by the clock)
        Map<String, Integer> kept = new TreeMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        remembered(plugin, kept, seen, 0);
        for (Object listener : s.listeners()) remembered(listener, kept, seen, 0);
        for (String list : List.of("Displays.looks", "Displays.live", "Displays.expiry", "Displays.queue", "Aura.orbs", "RollManager.sessions", "PowerManager.rolling", "PowerManager.history", "PowerManager.flashes",
                "Combat.shields", "Combat.furies", "Combat.recent", "Combat.unseen", "Combat.untouchable", "AbilityEngine.acts", "AbilityEngine.falls", "AbilityEngine.changes", "AbilityEngine.nights", "News.all", "KeyCapture.waiting", "FirstWords.speeches", "RerollCard.waiting", "PlayerListener.taps", "PlayerListener.sneakWait", "PlayerListener.lastAttack",
                "PlayerListener.lastUse", "PlayerListener.lastDrop", "PlayerListener.lastInput", "PlayerListener.lastSneakPress", "PlayerListener.sneakTaps", "PlayerListener.clickTaps", "PlayerListener.sneakDownAt")) {
            if (!kept.containsKey(list)) WRONG.put("there is no list " + list + " anymore: this test has to know", "");
            else if (kept.get(list) > 0) WRONG.put(list + " still has " + kept.get(list) + " entries when everybody has gone", "");
        }
        WRONG.forEach((what, story) -> System.out.println("  FAIL  " + what + (story.isEmpty() ? "" : "\n        after: " + story)));
        System.out.println("chaos " + args[2] + ": " + did + " things happened in " + ticks + " ticks, " + WRONG.size() + " kinds of problems.");
        System.exit(WRONG.isEmpty() ? 0 : 1);
    }

    private static String come(int i) {
        if (r.nextInt(5) > 0) return null;
        Human h = ALL[i] = s.join(NAMES[i], r.nextInt(9) - 4, r.nextInt(9) - 4);
        h.takesPacks = r.nextInt(4) > 0;
        h.op = r.nextInt(3) == 0;
        return "joins";
    }

    private static String dead(int i) {
        Human h = ALL[i];
        if (r.nextInt(6) == 0) {
            s.respawn(h, r.nextInt(9) - 4, r.nextInt(9) - 4);
            s.call(new PlayerRespawnEvent(h.p, h.at(), false, false, false, PlayerRespawnEvent.RespawnReason.DEATH));
            return "respawns";
        }
        if (r.nextInt(30) > 0) return null;
        h.quit();
        ALL[i] = null;
        return "leaves while dead";
    }

    private static String act(int i) {
        Human h = ALL[i], other = ALL[r.nextInt(ALL.length)];
        boolean two = other != null && other != h && other.health > 0;
        switch (r.nextInt(42)) {
            case 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12 -> {
                int slot = 1 + r.nextInt(3);
                if (r.nextInt(4) > 0) pm.resetCooldowns(h.p);
                pm.cast(h.p, slot);
                return "casts ability " + slot + " of " + pm.get(h.p);
            }
            case 13, 14, 15, 16 -> {
                h.put(new Location(h.world, r.nextInt(17) - 8, 64 + (r.nextInt(4) == 0 ? r.nextInt(12) : 0), r.nextInt(17) - 8, r.nextInt(360), r.nextInt(150) - 75));
                return "moves";
            }
            case 17 -> {
                h.p.teleport(new Location(h.world == s.world ? s.other : s.world, r.nextInt(9), 64, r.nextInt(9)));
                return "goes through a portal";
            }
            case 18 -> {
                if (r.nextInt(8) == 0) {
                    // (the plugin was updated while they were there, and their power isn't in it anymore: 2.9.0)
                    h.p.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, "power"), org.bukkit.persistence.PersistentDataType.STRING, "GRYPHON");
                    return "has a power that is gone";
                }
                Power p = Power.values()[r.nextInt(Power.values().length)];
                pm.set(h.p, p);
                return "gets " + p;
            }
            case 19, 20 -> {
                pm.setKills(h.p, r.nextInt(40));
                return "has " + pm.kills(h.p) + " kills";
            }
            case 21 -> {
                h.kill();
                return "dies";
            }
            case 22 -> {
                if (r.nextInt(3) > 0) return null;
                h.quit();
                ALL[i] = null;
                return "leaves";
            }
            case 23 -> {
                String style = List.of("cards", "reel", "awakening", "wheel").get(r.nextInt(4));
                plugin.getConfig().set("roll.style", style);
                return "rolls (" + style + "): " + plugin.rolls().start(h.p, r.nextInt(3) == 0 ? Power.values()[r.nextInt(Power.values().length)] : null);
            }
            case 24, 25 -> {
                plugin.rolls().press(h.p);
                return "clicks";
            }
            case 26 -> {
                if (r.nextInt(3) > 0) return null;
                plugin.rolls().skip(h.p);
                return "skips a roll";
            }
            case 27 -> {
                String[] door = DOORS[r.nextInt(DOORS.length)];
                s.run(h, door);
                return "types /power " + String.join(" ", door);
            }
            case 28, 29, 30, 31 -> {
                if (MiniServer.menu(h) == null) return null;
                int slot = r.nextInt(MiniServer.menu(h).slots().length);
                String on = MiniServer.name(MiniServer.menu(h).slots()[slot]);
                InventoryClickEvent e = s.call(new InventoryClickEvent(h.view, InventoryType.SlotType.CONTAINER, slot, CLICKS[r.nextInt(CLICKS.length)], InventoryAction.PICKUP_ALL));
                if (!e.isCancelled()) WRONG.put("\"" + on + "\" could be taken out of a menu", String.join(", ", STORY));
                return "clicks on \"" + on + "\"";
            }
            case 32 -> {
                h.p.closeInventory();
                return "closes a menu";
            }
            case 33 -> {
                boolean on = r.nextBoolean();
                if (on) h.p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 100 + r.nextInt(200), 0));
                else h.p.removePotionEffect(PotionEffectType.INVISIBILITY);
                return on ? "is invisible" : "is visible";
            }
            case 34 -> {
                h.set.put("GameMode", GameMode.values()[r.nextInt(GameMode.values().length)]);
                return "is in " + h.set.get("GameMode");
            }
            case 35 -> {
                boolean on = r.nextBoolean();
                h.set.put("Sneaking", on);
                s.call(new PlayerToggleSneakEvent(h.p, on));
                return on ? "sneaks" : "stands up";
            }
            case 36 -> {
                return r.nextBoolean() ? setting() : null;
            }
            case 37 -> {
                h.bag.slots()[0] = plugin.rerollCard().create(1);
                s.call(new PlayerInteractEvent(h.p, Action.RIGHT_CLICK_AIR, h.p.getInventory().getItem(EquipmentSlot.HAND), null, BlockFace.UP, EquipmentSlot.HAND));
                return "uses a Reverse Card";
            }
            case 38 -> {
                if (!two) return null;
                if (r.nextInt(3) == 0) other.health = 0.5;
                other.p.damage(1 + r.nextInt(6), DamageSource.builder(DamageType.MAGIC).withCausingEntity(h.p).withDirectEntity(h.p).build());
                return "hits " + other.name;
            }
            case 39 -> {
                if (!two) return null;
                s.run(h, r.nextBoolean() ? "trust" : "untrust", other.name);
                return "trusts " + other.name + ", or not";
            }
            case 40 -> {
                pm.silence(h.p, 1 + r.nextInt(3));
                return "is silenced";
            }
            default -> {
                if (!two) return null;
                boolean on = r.nextBoolean();
                if (on) h.p.showEntity(plugin, other.p);
                else h.p.hideEntity(plugin, other.p);
                return (on ? "sees " : "doesn't see ") + other.name;
            }
        }
    }

    /** An admin changes something, and sometimes reloads the plugin. */
    private static String setting() {
        Object[][] all = {{"vfx.real-light", r.nextInt(4) > 0}, {"vfx.aura-orb-style", r.nextInt(3) == 0 ? "circle" : "side"}, {"vfx.aura-shards", r.nextInt(5) > 0}, {"vfx.aura-orb-own-view", r.nextBoolean()},
                {"vfx.aura-orb-side", r.nextBoolean() ? "left" : "right"}, {"vfx.aura-orb-glow", r.nextBoolean()}, {"vfx.ambient-particles", r.nextBoolean()}, {"vfx.max-live-effects", r.nextInt(5) == 0 ? 60 : 1200}, {"vfx.other-versions-particles", r.nextBoolean()},
                {"hud.style", r.nextBoolean() ? "tiles" : "compact"}, {"hud.menus", r.nextBoolean()}, {"vfx.dark-sky", r.nextInt(4) > 0}, {"roll.on-first-join", r.nextBoolean()},
                {"plugin.enabled", r.nextInt(8) > 0}, {"disabled-worlds", r.nextInt(6) == 0 ? List.of("world_nether") : List.of()}};
        Object[] one = all[r.nextInt(all.length)];
        plugin.getConfig().set((String) one[0], one[1]);
        if (r.nextInt(3) > 0) return "sets " + one[0] + " to " + one[1];
        plugin.saveConfig();
        plugin.reloadAll();
        return "sets " + one[0] + " to " + one[1] + " and reloads";
    }

    /** How much is in every map and list of the plugin. */
    private static void remembered(Object o, Map<String, Integer> out, Set<Object> seen, int deep) throws IllegalAccessException {
        if (o == null || deep > 4 || !o.getClass().getName().startsWith("com.mythicpowers") || o.getClass().isEnum() || !seen.add(o)) return;
        for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            Object v = f.get(o);
            String name = o.getClass().getSimpleName() + "." + f.getName();
            if (v instanceof Map<?, ?> m) out.put(name, m.size());
            else if (v instanceof Collection<?> c) out.put(name, c.size());
            else remembered(v, out, seen, deep + 1);
        }
    }
}
