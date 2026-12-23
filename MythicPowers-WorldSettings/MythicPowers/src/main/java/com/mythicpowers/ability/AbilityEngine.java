package com.mythicpowers.ability;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Power;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Uses the abilities (2.10.0: ninety of them, and no two alike). They are in Dark, Sky, Beasts, Earth and Arcane, and all of them are made
 * with what is in Moves. This class knows which one is where, everything that is going on right now, and what has to be put back again:
 * whoever is smaller, bigger or faster for a while, whoever sees the night in the middle of the day, and whoever falls without getting hurt
 * because an ability threw them up there.
 */
public final class AbilityEngine {

    private final MythicPowers plugin;
    private final Moves dark;
    private final Moves sky;
    private final Moves beasts;
    private final Moves earth;
    private final Moves arcane;

    /** The abilities that are going on. */
    private final Set<Moves.Act> acts = new LinkedHashSet<>();

    public AbilityEngine(MythicPowers plugin) {
        this.plugin = plugin;
        dark = new Dark(this);
        sky = new Sky(this);
        beasts = new Beasts(this);
        earth = new Earth(this);
        arcane = new Arcane(this);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    MythicPowers plugin() { return plugin; }

    /** Uses ability 1, ability 2 or the ultimate (3) of a power. False: it didn't work, and there is no cooldown. */
    public boolean cast(Player p, Power power, AbilitySpec spec, int slot, double fx) {
        Cast c = new Cast(plugin, p, power, spec, slot, fx);
        Moves where = switch (power) {
            case EREBUS, NIGHTFALL, WRAITH, UMBRA, REAPER, VAMPIRE -> dark;
            case STARFALL, SERAPH, ODINSON, TENGU, ZEPHYR, VOLT -> sky;
            case EMBER, ASHBORN, DRAKON, DJINN, FENRIR -> beasts;
            case TREMOR, GEODE, GRAVITON, BRAMBLE, GLACIER, TORRENT -> earth;
            case CIPHER, PANDORA, AEON, GRIMOIRE, ECHO, ALCHEMIST, MIASMA -> arcane;
        };
        made.clear();
        try {
            return where.cast(c);
        } catch (RuntimeException | LinkageError ex) {
            // what it had put into the world already doesn't stay there (2.10.1)
            for (Moves.Act act : new ArrayList<>(made)) act.end();
            plugin.displays().undo();
            throw ex;
        } finally {
            made.clear();
        }
    }

    /** What the ability that is just being cast consists of. */
    private final List<Moves.Act> made = new ArrayList<>();

    void made(Moves.Act act) { made.add(act); }

    void begins(Moves.Act act) { acts.add(act); }

    void ends(Moves.Act act) { acts.remove(act); }

    /** How many abilities are going on. */
    public int going() { return acts.size(); }

    /** A player leaves: what they started is over, and whatever it did to them is undone while they are still here. */
    public void left(Player p) {
        for (Moves.Act act : new ArrayList<>(acts)) if (act.c.player().getUniqueId().equals(p.getUniqueId())) act.end();
        for (Change x : new ArrayList<>(changes.values())) if (x.who.getUniqueId().equals(p.getUniqueId())) undo(x);
        falls.remove(p.getUniqueId());
        nights.remove(p.getUniqueId());
    }

    /** MythicPowers is turned off: everything that is going on is over. */
    public void stop() {
        for (Moves.Act act : new ArrayList<>(acts)) act.end();
        for (Change x : new ArrayList<>(changes.values())) undo(x);
        falls.clear();
        for (Night n : nights.values()) n.over();
        nights.clear();
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (Iterator<Fall> it = falls.values().iterator(); it.hasNext(); ) {
            Fall f = it.next();
            if (!f.who.isValid() || f.who.isDead() || now > f.until) {
                it.remove();
                continue;
            }
            f.who.setFallDistance(0f);
            // (not right away: until a player's game answers, the server thinks they still stand where they were)
            if (now > f.from + 15 && f.who.isOnGround()) it.remove();
        }
        for (Iterator<Night> it = nights.values().iterator(); it.hasNext(); ) if (!it.next().tick(now)) it.remove();
        if (!changes.isEmpty()) for (Change x : new ArrayList<>(changes.values())) if (now >= x.until || !x.who.isValid()) undo(x);
    }

    // ------------------------------------------------------------------ falling

    /** Somebody who comes down again: since when, and until when at the latest. */
    private record Fall(LivingEntity who, int from, int until) {}

    private final Map<UUID, Fall> falls = new HashMap<>();

    /**
     * Until they land (10 seconds at most) their fall doesn't count: an ability that lifts or carries somebody only does the damage it says,
     * and nobody's own ability hurts them.
     */
    public void soften(LivingEntity e) {
        int now = Bukkit.getCurrentTick();
        e.setFallDistance(0f);
        falls.put(e.getUniqueId(), new Fall(e, now, now + 200));
    }

    /** True while somebody is in the air because of an ability: a server that doesn't allow flying mustn't throw them out for that. */
    public boolean lifted(Player p) { return falls.containsKey(p.getUniqueId()); }

    // ------------------------------------------------------------------ night

    /**
     * Night for one player, whatever time it is: the sun races down, the stars come out, and in the end the sun races back. Only their own
     * game sees it; for the server, and for everything that burns or spawns, it is still the same time.
     */
    private final class Night {
        private static final long MIDNIGHT = 18000;
        private static final int FALL = 18;
        final Player who;
        final World world;
        /** Another plugin's time for this player (like /ptime), which comes back afterwards. */
        final long own;
        final boolean relative;
        int until;
        private int dark;
        private long shown = -1;

        Night(Player who, int until) {
            this.who = who;
            this.world = who.getWorld();
            this.own = who.getPlayerTimeOffset();
            this.relative = who.isPlayerTimeRelative();
            this.until = until;
        }

        /** @return false when it is day again */
        boolean tick(int now) {
            if (!who.isOnline()) return false;
            if (who.getWorld() != world) {
                over();
                return false;
            }
            dark += now < until ? dark < FALL ? 1 : 0 : -1;
            if (dark <= 0) {
                over();
                return false;
            }
            long day = Math.floorMod(relative ? world.getTime() + own : own, 24000L), way = Math.floorMod(MIDNIGHT - day, 24000L);
            // (the shorter way round: after midnight the sun goes back a little)
            if (way > 14000) way -= 24000;
            double u = dark / (double) FALL;
            long time = Math.floorMod(day + Math.round(way * u * u * (3 - 2 * u)), 24000L);
            who.setPlayerTime(time, false);
            if (time != shown) tell(who, time);
            shown = time;
            return true;
        }

        void over() {
            if (relative && own == 0) who.resetPlayerTime();
            else who.setPlayerTime(own, relative);
        }
    }

    private final Map<UUID, Night> nights = new HashMap<>();

    /** Null until somebody sees the first night, and on a server where it doesn't work. */
    private Clock clock;
    private boolean asked;

    private void tell(Player p, long time) {
        if (!asked) clock = Clock.create(p, plugin.getLogger());
        asked = true;
        if (clock == null) return;
        try {
            clock.tell(p, time);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            clock = null;
        }
    }

    /**
     * Tells a player's game at once what time of day it is for them. (A server only does so once a second: the sun would jump instead of racing
     * down.) Paper's API has no way to do it, so the server's own classes are asked by name, like for the orb that rides its player
     * (fx.Riding). Where that doesn't work the sun jumps.
     */
    private record Clock(Method handle, Constructor<?> message, Field connection, Method send) {

        static Clock create(Player anyone, Logger log) {
            try {
                Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetTimePacket");
                // (how old the world is, what time of day it is, and whether that time goes on)
                Constructor<?> message = packet.getConstructor(long.class, long.class, boolean.class);
                message.setAccessible(true);
                Method handle = anyone.getClass().getMethod("getHandle");
                handle.setAccessible(true);
                Field connection = handle.invoke(anyone).getClass().getField("connection");
                for (Method m : connection.getType().getMethods()) {
                    if (!m.getName().equals("send") || m.getParameterCount() != 1 || !m.getParameterTypes()[0].isAssignableFrom(packet)) continue;
                    m.setAccessible(true);
                    return new Clock(handle, message, connection, m);
                }
                throw new NoSuchMethodException("this server's classes are different");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                log.log(Level.INFO, "Night can't fall smoothly on this server, so it comes all at once (" + ex + ").");
                return null;
            }
        }

        void tell(Player p, long time) throws ReflectiveOperationException {
            Object to = connection.get(handle.invoke(p));
            if (to != null) send.invoke(to, message.newInstance(p.getWorld().getGameTime(), time, false));
        }
    }

    /** It turns dark for everybody within r blocks of a place, for so many ticks (vfx.dark-sky). */
    void night(Location at, double r, int ticks) {
        if (!plugin.getConfig().getBoolean("vfx.dark-sky", true) || at.getWorld().getEnvironment() != World.Environment.NORMAL) return;
        int until = Bukkit.getCurrentTick() + ticks;
        for (Player p : at.getWorld().getPlayers()) {
            // (a roll makes the sky of its player as dark as it wants, and gives them their own time back)
            if (p.getLocation().distanceSquared(at) > r * r || plugin.rolls().isRolling(p)) continue;
            Night n = nights.computeIfAbsent(p.getUniqueId(), id -> new Night(p, until));
            n.until = Math.max(n.until, until);
        }
    }

    // ------------------------------------------------------------------ bigger, smaller, faster

    /** An attribute of somebody that is different for a while. */
    private record Change(LivingEntity who, Attribute what, NamespacedKey key, int until) {}

    private final Map<String, Change> changes = new HashMap<>();

    /**
     * Changes how big or how fast somebody is for so many ticks: by = 0.5 is half as much more, -0.5 half as much. It is no potion effect,
     * and it is never saved with them. Again under the same name before it is over: it just lasts longer.
     */
    void change(LivingEntity e, Attribute what, String name, double by, int ticks) {
        AttributeInstance has = e.getAttribute(what);
        if (has == null) return;
        NamespacedKey key = new NamespacedKey(plugin, name);
        has.removeModifier(key);
        has.addTransientModifier(new AttributeModifier(key, by, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
        String id = e.getUniqueId() + name;
        Change old = changes.get(id);
        int until = Bukkit.getCurrentTick() + Math.max(1, ticks);
        changes.put(id, new Change(e, what, key, old == null ? until : Math.max(until, old.until)));
    }

    /** That is over now. */
    void undo(LivingEntity e, String name) {
        Change x = changes.get(e.getUniqueId() + name);
        if (x != null) undo(x);
    }

    private void undo(Change x) {
        changes.remove(x.who.getUniqueId() + x.key.getKey());
        AttributeInstance has = x.who.getAttribute(x.what);
        if (has != null) has.removeModifier(x.key);
    }
}
