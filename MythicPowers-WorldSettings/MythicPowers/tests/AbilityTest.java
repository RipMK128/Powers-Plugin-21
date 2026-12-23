package com.mythicpowers.test;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.test.MiniServer.Human;
import com.mythicpowers.test.MiniServer.Thing;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * The ninety abilities (2.10.0) on the pretend server: every one of them works, does what its description says, hurts exactly as much as it
 * should, looks the way it should for everybody, and leaves nothing behind and nobody changed, whatever happens in the middle of it.
 * AbilityTest &lt;an empty folder&gt; &lt;src/main/resources&gt; works,damage,does,looks,places,refused,trouble [&lt;part&gt; &lt;of how many&gt;]
 * (one or more of these, with commas between them, for all ninety or for a part of them)
 */
public final class AbilityTest {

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

    /** One of the ninety. */
    private record One(Power power, int slot) {
        AbilitySpec spec() { return pm.spec(power, slot); }

        @Override
        public String toString() { return power.displayName() + "'s " + spec().name(); }
    }

    private static final List<One> ALL = new ArrayList<>();

    static {
        for (Power p : Power.values()) for (int slot = 1; slot <= 3; slot++) ALL.add(new One(p, slot));
    }

    private static int part = 0, parts = 1;

    /** The ones this program looks at (several of them run side by side, and each has as many ultimates, which take the longest). */
    private static List<One> mine() {
        List<One> out = new ArrayList<>();
        for (int i = 0; i < ALL.size(); i++) if ((i / 3 + i % 3) % parts == part) out.add(ALL.get(i));
        return out;
    }

    // ------------------------------------------------------------------ who gets hurt

    /** Somebody was hurt: in which tick, by how many hearts, and whether it was a fall. */
    private record Hit(int tick, String who, double hearts, boolean fall) {}

    private static final List<Hit> HITS = new ArrayList<>();
    private static int now;

    public static final class Watch implements Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        public void onHurt(EntityDamageEvent e) {
            // (a hit that takes nothing is only a question: Combat.mayHurt)
            if (!e.isCancelled() && e.getDamage() > 0) HITS.add(new Hit(now, e.getEntity().getName(), e.getFinalDamage() / 2, e.getCause() == EntityDamageEvent.DamageCause.FALL));
        }
    }

    private static double hearts(Human h) { return HITS.stream().filter(x -> x.who.equals(h.name) && !x.fall).mapToDouble(Hit::hearts).sum(); }

    private static int hits(Human h) { return (int) HITS.stream().filter(x -> x.who.equals(h.name) && !x.fall).count(); }

    /** In which tick somebody was hurt first (-1: never). */
    private static int first(Human h) { return HITS.stream().filter(x -> x.who.equals(h.name) && !x.fall).mapToInt(Hit::tick).findFirst().orElse(-1); }

    // ------------------------------------------------------------------ playing

    private static Human ann, bob, cam, dan, eva;

    private static Location at(double x, double z) { return new Location(s.world, x, 64, z); }

    /** Somebody stands here, well, with a power, looking this way (0 = to where z is bigger). */
    private static void put(Human h, double x, double z, double yaw) {
        if (h.health <= 0) s.respawn(h, x, z);
        h.health = 20;
        h.v.zero();
        h.falling = 0;
        h.set.remove("FireTicks");
        Location l = at(x, z);
        l.setYaw((float) yaw);
        h.put(l);
    }

    /** Everybody who isn't asked for is far away. */
    private static void away(Human... them) {
        int i = 0;
        for (Human h : them) put(h, 300 + 20 * i++, 300, 0);
    }

    /** They look right at somebody, or at a place. */
    private static void look(Human h, Human to) { look(h, to.p.getLocation().toVector().add(new Vector(0, 0.9 * to.scale(), 0))); }

    private static void look(Human h, Vector to) {
        Vector v = to.clone().subtract(h.p.getEyeLocation().toVector());
        h.yaw = (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
        h.pitch = (float) Math.toDegrees(Math.atan2(-v.getY(), Math.hypot(v.getX(), v.getZ())));
    }

    private static double apart(Human x, Human y) { return Math.hypot(x.x - y.x, x.z - y.z); }

    private static double apart(Human x, Location y) { return Math.hypot(x.x - y.getX(), x.z - y.getZ()); }

    /** Ann gets this power, with everything unlocked and nothing on cooldown. */
    private static void give(Human h, Power power) {
        if (pm.get(h.p) != power) pm.set(h.p, power);
        pm.setKills(h.p, 60);
        pm.resetCooldowns(h.p);
    }

    /** Ann uses this ability. Says whether its cooldown began. */
    private static boolean cast(One one) {
        give(ann, one.power);
        // (what the power's own passive and the change of power did is over)
        HITS.clear();
        now = 0;
        pm.cast(ann.p, one.slot);
        return pm.remaining(ann.p, one.slot) > 0;
    }

    /** So many ticks go by. each happens before every one of them. */
    private static void ticks(int n, IntConsumer each) {
        for (int i = 0; i < n; i++) {
            now++;
            if (each != null) each.accept(now);
            s.ticks(1);
        }
    }

    /** Until nothing of any ability is left, or for this long at most. Says how long it took. */
    private static int over(int most, IntConsumer each) {
        int from = now;
        while (now - from < most && (plugin.engine().going() > 0 || s.effects() > quiet || ann.changed() || bob.changed() || !ann.relative || !bob.relative)) ticks(1, each);
        return now - from;
    }

    /** How many displays are there while nobody does anything (everybody's orbs). */
    private static long quiet;

    /** Everything is the way it was: no light, no things, nobody bigger, faster, hidden, or in the wrong time of day. */
    private static void clean(String what) {
        ticks(12, null);
        grounded(what);
        check(what + " is over: " + plugin.engine().going() + " still going on", plugin.engine().going() == 0);
        check(what + " leaves nothing behind: " + (s.effects() - quiet) + (s.effects() <= quiet ? "" : " " + s.things.stream().filter(t -> !t.living() && !(t.entity instanceof org.bukkit.entity.ItemDisplay && t.y > 65 && t.y < 67)).map(t -> t.type.getSimpleName() + " " + (picture(t) ? letter(t) : MiniServer.plain(t.set.get("Text") instanceof Component c ? c : Component.empty()))
                + " at " + Math.round(t.x) + " " + Math.round(t.y) + " " + Math.round(t.z) + " " + t.set.get("ItemStack")).toList()), s.effects() <= quiet);
        for (Human h : List.of(ann, bob, cam, dan, eva)) {
            check(what + ": nobody left the player list of " + h.name + " for " + h.missing + " ticks", h.missing == 0);
            h.missing = 0;
            check(what + ": " + h.name + " is as big and as fast as before", !h.changed());
            check(what + ": " + h.name + " sees the right time of day: " + h.time + " " + h.relative, h.relative && h.time == 0);
            for (Human o : List.of(ann, bob, cam, dan, eva)) if (h != o) check(what + ": " + h.name + " sees " + o.name, h.shows(o));
        }
        double had = ann.health;
        ann.p.damage(1, DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(bob.p).withDirectEntity(bob.p).build());
        check(what + ": Ann can be hurt again", ann.health < had);
        errors(what);
    }

    private static void errors(String what) {
        check(what + ": no errors " + s.problems(), s.problems().isEmpty());
        s.errors.clear();
    }

    public static void main(String[] args) throws Exception {
        Path home = Files.createTempDirectory(Path.of(args[0]), "server");
        s = new MiniServer(home, Path.of(args[1]));
        plugin = s.plugin;
        pm = plugin.powers();
        plugin.getConfig().set("roll.on-first-join", false);
        plugin.getConfig().set("vfx.ambient-particles", false);
        // (Void and Eclipse make their players stronger, and an ability is ready again with a little burst of light)
        plugin.getConfig().set("vfx.aura-orb-cooldowns", false);
        s.listen(new Watch());
        s.ticks(5);
        if (args.length > 4) {
            part = Integer.parseInt(args[3]);
            parts = Integer.parseInt(args[4]);
        }
        ann = s.join("Ann", 0, 0);
        bob = s.join("Bob", 0, 5);
        cam = s.join("Cam", 300, 300);
        dan = s.join("Dan", 320, 300);
        eva = s.join("Eva", 340, 300);
        hearts = plugin.getConfig().get("damage.max-per-cast");
        check("there are ninety, each with a name of its own", ALL.size() == 90 && ALL.stream().map(o -> o.spec().name()).distinct().count() == 90);
        for (String what : args[2].split(",")) {
            long began = System.currentTimeMillis();
            int good = ok, wrong = bad;
            fresh();
            switch (what) {
                case "works" -> works();
                case "damage" -> damage();
                case "does" -> does();
                case "trouble" -> trouble();
                case "looks" -> looks();
                case "places" -> places();
                case "refused" -> refused();
                case "lake" -> lake();
                default -> throw new IllegalArgumentException(what);
            }
            System.out.println("abilities (" + what + (parts > 1 ? " " + (part + 1) + "/" + parts : "") + "): " + (ok - good) + " passed, " + (bad - wrong) + " failed, " + (System.currentTimeMillis() - began) / 1000 + " seconds.");
        }
        System.exit(bad == 0 ? 0 : 1);
    }

    /** What damage.max-per-cast is on a new server. */
    private static Object hearts;

    /** Everybody is well and has a power, and everything else is like in the beginning, whatever was tested before. */
    private static void fresh() {
        s.clear();
        plugin.getConfig().set("damage.max-per-cast", hearts);
        plugin.getConfig().set("vfx.real-light", true);
        put(ann, 0, 0, 0);
        put(bob, 0, 5, 180);
        away(cam, dan, eva);
        for (Human h : List.of(ann, bob, cam, dan, eva)) give(h, Power.GLACIER);
        forget();
        s.ticks(80);
        quiet = s.effects();
        errors("everybody is there");
    }

    // ------------------------------------------------------------------ every one of them works

    /** Ann uses it at Bob, who stands there: near, far, in between, until it hits him. */
    private static void works() {
        Thing zombie = s.mob(1.4, 6);
        for (One one : mine()) {
            boolean hurt = false;
            for (double far : new double[]{5, 2.2, 9, 1.4, 13}) {
                put(ann, 0, 0, 0);
                put(bob, 0, far, 180);
                zombie.put(at(1.4, far + 1));
                zombie.health = 20;
                zombie.v.zero();
                look(ann, bob);
                ticks(3, null);
                double[] least = {20};
                Set<Double> sizes = new HashSet<>();
                ann.fell = bob.fell = zombie.fell = 0;
                check(one + " can be used", cast(one));
                int took = over(460, k -> {
                    if (bob.health > 0) look(ann, bob);
                    least[0] = Math.min(least[0], bob.health);
                });
                least[0] = Math.min(least[0], bob.health);
                hurt = bob.health < 20;
                check(one + " takes at most 7 hearts from a player: " + hearts(bob), hearts(bob) <= 7.01);
                grounded(one + " at " + far + " blocks");
                double hit = one.spec().damage() / 2, last = one.spec().finaleDamage() / 2, all = 0;
                for (Hit h : HITS) {
                    if (!h.who.equals("Bob") || h.fall) continue;
                    all += h.hearts;
                    // (the last one is what is left of the seven hearts)
                    check(one + ": a hit does " + hit + " or " + last + " hearts, not " + h.hearts, Math.abs(h.hearts - hit) < 0.01 || last > 0 && Math.abs(h.hearts - last) < 0.01 || Math.abs(all - 7) < 0.01);
                }
                check(one + " doesn't let anybody get hurt by falling: Ann " + ann.fell / 2 + ", Bob " + bob.fell / 2 + ", zombie " + zombie.fell / 2, ann.fell + bob.fell + zombie.fell == 0);
                check(one + " is over in good time: " + took + " ticks", took < 400);
                check(one + ": nobody ends up in the ground", !s.world.hasCollisionsIn(ann.box()) && !s.world.hasCollisionsIn(bob.box()));
                clean(one.toString());
                if (hurt) break;
            }
            check(one + " hurts whom it is used at", hurt);
        }
        s.things.remove(zombie);
    }

    // ------------------------------------------------------------------ and hurts exactly as much as it should

    /**
     * What one use of each ability does to somebody who can't be moved, all hits together, without damage.max-per-cast: the same as in 2.9.4,
     * when its abilities were others. In hearts, with how far away they stand (and whether the caster always looks at them).
     */
    private static final String TABLE = """
            EREBUS     5.0/1.5/s   5.0/1.5/a   42.0/1.5/s
            UMBRA      7.8/1.5/s   10.3/1.5/s  39.0/1.5/s
            ZEPHYR     4.0/1.5/s   4.8/1.5/s   12.0/1.5/s
            ODINSON    5.8/1.5/s   4.8/1.5/s   14.0/1.5/s
            ECHO       4.4/1.5/s   4.4/1.5/s   15.7/1.5/s
            STARFALL   4.8/1.5/s   4.8/1.5/s   34.9/1.5/s
            PANDORA    4.8/1.5/s   4.8/1.5/s   15.9/1.5/s
            AEON       4.8/3.0/s   4.8/1.5/s   12.0/1.5/s
            TENGU      4.6/1.5/s   4.0/1.5/s   12.0/1.5/s
            ALCHEMIST  4.4/1.5/s   4.4/1.5/s   11.2/1.5/s
            CIPHER     4.6/1.5/s   4.6/1.5/s   11.2/1.5/s
            EMBER      4.0/1.5/s   10.0/1.5/s  11.0/1.5/s
            GRAVITON   4.4/1.5/s   4.4/1.5/s   13.7/1.5/s
            BRAMBLE    4.0/1.5/s   4.0/1.5/s   10.4/1.5/s
            DRAKON     4.6/1.5/s   4.6/1.5/s   16.0/1.5/s
            SERAPH     4.4/1.5/s   26.0/1.5/s  12.1/1.5/a
            GLACIER    4.0/1.5/s   4.0/1.5/s   10.4/1.5/s
            GEODE      4.2/1.5/s   30.0/1.5/s  10.4/1.5/s
            TORRENT    4.0/1.5/s   4.0/1.5/s   12.5/1.5/s
            REAPER     5.6/1.5/s   4.6/1.5/s   11.2/1.5/s
            NIGHTFALL  5.2/1.5/s   8.8/1.5/s   12.0/1.5/s
            VAMPIRE    4.2/1.5/s   4.2/1.5/s   13.4/1.5/s
            GRIMOIRE   5.7/1.5/s   4.4/1.5/s   14.7/1.5/s
            MIASMA     5.5/1.5/s   4.2/1.5/s   10.2/1.5/s
            FENRIR     4.8/1.5/s   4.8/1.5/s   5.8/1.5/s
            WRAITH     4.2/1.5/s   4.2/1.5/s   12.0/1.5/s
            TREMOR     24.0/1.5/s  4.0/1.5/s   12.0/1.5/s
            ASHBORN    4.6/1.5/s   4.6/1.5/s   14.8/1.5/a
            VOLT       4.2/1.5/s   4.2/1.5/s   12.0/1.5/s
            DJINN      4.8/1.5/s   4.8/1.5/s   12.0/1.5/s
            """;

    private static void damage() {
        plugin.getConfig().set("damage.max-per-cast", 0);
        Map<String, String[]> table = new HashMap<>();
        for (String line : TABLE.lines().toList()) {
            String[] x = line.trim().split("\\s+");
            table.put(x[0], x);
        }
        for (One one : mine()) {
            String[] want = table.get(one.power.name());
            String[] mine = want == null ? null : want[one.slot].split("/");
            check(one + " is in the table", mine != null);
            if (mine == null) continue;
            double far = Double.parseDouble(mine[1]), total = Double.parseDouble(mine[0]);
            boolean aims = mine[2].equals("a");
            // (what is thrown by chance can miss once)
            double did = 0;
            for (int tries = 0; tries < 3 && Math.abs(did - total) > 0.01; tries++) {
                put(ann, 0, 0, 0);
                put(bob, 0, far, 180);
                ann.look(0, far < 2 ? 20 : 6);
                ticks(25, null);
                cast(one);
                over(460, k -> {
                    if (aims) look(ann, bob);
                    put(bob, 0, far, 180);
                });
                did = hearts(bob);
                ticks(20, null);
            }
            check(one + " does " + did + " hearts in all, like the one in 2.9.4: " + total, Math.abs(did - total) < 0.01);
            errors(one.toString());
        }
        for (One one : mine()) {
            double want = one.slot == 1 ? 15 : one.slot == 2 ? 30 : 100;
            check(one + " takes " + pm.cooldownSeconds(one.power, one.slot) + " seconds to recharge", pm.cooldownSeconds(one.power, one.slot) == want);
        }
    }

    // ------------------------------------------------------------------ and does what its description says

    /** What an ability promises: a name for it, and whether it is so. */
    private interface Promise {
        void check(One one, Story t);
    }

    /** What happened while Ann used an ability at Bob: where both of them were in every tick (0 = before). */
    private static final class Story {
        final List<Location> a = new ArrayList<>(), b = new ArrayList<>();

        void write() {
            a.add(ann.at());
            b.add(bob.at());
        }

        double highest(List<Location> of) { return of.stream().mapToDouble(Location::getY).max().orElse(0) - 64; }

        /** How far apart they were in this tick, on the ground. */
        double apart(int k) {
            Location x = a.get(Math.min(k, a.size() - 1)), y = b.get(Math.min(k, b.size() - 1));
            return Math.hypot(x.getX() - y.getX(), x.getZ() - y.getZ());
        }

        /** How far somebody got from where they began. */
        double gone(List<Location> of) {
            double far = 0;
            for (Location l : of) far = Math.max(far, Math.hypot(l.getX() - of.get(0).getX(), l.getZ() - of.get(0).getZ()));
            return far;
        }
    }

    private static One one(Power p, int slot) { return new One(p, slot); }

    /** Ann stands at 0 0 and looks at Bob, who stands so far ahead of her, and uses it. */
    private static Story story(One one, double far) { return story(one, 0, far, true, 460, null); }

    private static Story story(One one, double x, double z, boolean aim, int most, IntConsumer each) {
        put(ann, 0, 0, 0);
        put(bob, x, z, 180);
        look(ann, bob);
        ticks(4, null);
        return go(one, aim, most, each);
    }

    /** The same with everybody where they are. */
    private static Story go(One one, boolean aim, int most, IntConsumer each) {
        Story t = new Story();
        ann.fell = bob.fell = 0;
        if (aim) look(ann, bob);
        t.write();
        check(one + " can be used", cast(one));
        int n = 0;
        while (n++ < most && (plugin.engine().going() > 0 || n < 12)) {
            ticks(1, k -> {
                if (aim && bob.health > 0) look(ann, bob);
                if (each != null) each.accept(k);
            });
            if (bob.health > 0 && bob.health < 8) bob.health = 20;
            t.write();
        }
        errors(one.toString());
        return t;
    }

    /**
     * Nobody hangs in the air for so long that a server would throw them out ("Flying is not enabled on this server": after 80 ticks in which
     * they don't come down). There is some time left, because a real server and a real player's game are never quite in step.
     */
    private static void grounded(String what) {
        for (Human h : List.of(ann, bob)) {
            check(what + ": " + h.name + " is in the air for " + h.floated + " ticks without coming down at all", h.floated <= 60);
            h.floated = 0;
        }
    }

    /** Bob runs this way, whatever happens to him: his game adds that to whatever he is thrown by. */
    private static void runs(Human h, double x, double z) {
        if (h.v.getX() * Math.signum(x) < Math.abs(x)) h.v.setX(h.v.getX() * 0.5 + x);
        if (h.v.getZ() * Math.signum(z) < Math.abs(z)) h.v.setZ(h.v.getZ() * 0.5 + z);
    }

    /** Seconds pass in no time here, so what is remembered of the last few gets the times it would have on a real server. */
    @SuppressWarnings("unchecked")
    private static void age(Human h) {
        try {
            var all = (Map<java.util.UUID, java.util.Deque<PowerManager.Snapshot>>) Fake.get(pm, "history");
            var was = all.get(h.p.getUniqueId());
            if (was == null) return;
            var then = new java.util.ArrayDeque<PowerManager.Snapshot>();
            long at = System.currentTimeMillis() - was.size() * 200L;
            for (PowerManager.Snapshot x : was) then.addLast(new PowerManager.Snapshot(x.loc(), x.health(), at += 200));
            all.put(h.p.getUniqueId(), then);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Night falls smoothly: their games are told a new time of day in every tick, never far from the last one, and nothing while it stays. */
    private static void glides(One o) {
        for (Human h : List.of(ann, bob)) {
            List<Long> all = h.handle.connection.times;
            long far = 0;
            for (int i = 1; i < all.size(); i++) {
                long step = Math.floorMod(all.get(i) - all.get(i - 1), 24000L);
                far = Math.max(far, Math.min(step, 24000 - step));
            }
            check(o + ": the sun glides for " + h.name + ": " + all.size() + " steps, the biggest one " + far, all.size() > 30 && all.size() < 40 && far < 1200);
            all.clear();
        }
    }

    /** Would a server that doesn't allow flying throw them out now, because they have been in the air for too long? */
    private static boolean thrownOut(Human h, org.bukkit.event.player.PlayerKickEvent.Cause why) {
        return !s.call(new org.bukkit.event.player.PlayerKickEvent(h.p, Component.text("Flying is not enabled on this server"), Component.text(h.name + " left"), why)).isCancelled();
    }

    private static boolean silenced(Human h) { return pm.silenceRemaining(h.p) > 0; }

    private static void does() {
        // (so that every hit counts)
        plugin.getConfig().set("damage.max-per-cast", 0);
        Map<String, Runnable> all = new LinkedHashMap<>();
        // Void
        all.put("Maw of Nothing", () -> {
            One o = one(Power.EREBUS, 1);
            put(cam, -4.4, 6, 0);
            Story t = story(o, 0, 6, false, 460, k -> {
                if (k == 1) bob.put(at(2.4, 6));
            });
            check(o + " snaps after 16 ticks: " + first(bob), first(bob) == 16);
            check(o + " drags whoever is inside to the middle: " + bob.x, bob.x < 1.8);
            check(o + " bites nobody beside it: " + hits(cam), hits(cam) == 0);
            away(cam);
        });
        all.put("Between Worlds", () -> {
            One o = one(Power.EREBUS, 2);
            boolean[] seen = {false, true};
            double[] hurt = {0};
            put(cam, 0, 27, 180);
            Story t = story(o, 6, 3, false, 460, k -> {
                ann.look(0, 0);
                if (k < 5 || k > 28) return;
                seen[0] |= bob.shows(ann);
                double had = ann.health;
                ann.p.damage(3, DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(bob.p).withDirectEntity(bob.p).build());
                hurt[0] += had - ann.health;
            });
            check(o + ": nobody sees or hurts her: " + seen[0] + " " + hurt[0], !seen[0] && hurt[0] == 0);
            check(o + ": she flies " + t.gone(t.a), t.gone(t.a) > 15);
            check(o + ": space folds in where she comes back: " + first(cam), first(cam) >= 28 && first(cam) <= 32 && hits(bob) == 0);
            away(cam);
        });
        all.put("The Black Moon", () -> {
            One o = one(Power.EREBUS, 3);
            long[] dark = {0};
            for (Human h : List.of(ann, bob, cam)) h.handle.connection.times.clear();
            Story t = story(o, 0, 6, false, 460, k -> {
                if (!bob.relative) dark[0] = Math.max(dark[0], bob.time);
            });
            check(o + " lifts Bob into the air: " + t.highest(t.b), t.highest(t.b) > 1.8 && t.highest(t.b) < 8);
            check(o + ": night falls over him: " + dark[0], dark[0] == 18000);
            glides(o);
            check(o + " collapses twice: " + HITS.stream().filter(h -> h.hearts > 2.9).count(), hits(bob) > 20);
            // whoever is rolling next to it has a sky of their own (and got the night for ever, if the roll had made it dark already)
            put(cam, 6, 0, 0);
            plugin.rolls().start(cam.p, Power.GLACIER);
            s.ticks(3);
            cam.p.setPlayerTime(18000, false);
            story(o, 0, 6, false, 100, k -> {
                if (k == 30) plugin.rolls().skip(cam.p);
            });
            for (int k = 0; k < 900 && plugin.rolls().isRolling(cam.p); k++) s.ticks(1);
            cam.p.resetPlayerTime();
            ticks(200, null);
            check(o + ": somebody who rolls next to it keeps their own sky: " + cam.handle.connection.times.size() + " " + cam.time + " " + cam.relative, cam.handle.connection.times.isEmpty() && cam.relative && !plugin.rolls().isRolling(cam.p));
            ann.handle.connection.times.clear();
            bob.handle.connection.times.clear();
            away(cam);
        });
        // Starfall
        all.put("Constellation", () -> {
            One o = one(Power.STARFALL, 1);
            put(cam, -5, 9, 180);
            put(dan, 5, 9, 180);
            double before = apart(cam, dan);
            story(o, 0, 12, false, 460, null);
            check(o + " throws them together: " + before + ", then " + apart(cam, dan), hits(bob) == 1 && hits(cam) == 1 && hits(dan) == 1 && apart(cam, dan) < before - 4);
            away(cam, dan);
        });
        all.put("Morningstar", () -> {
            One o = one(Power.STARFALL, 2);
            put(cam, 0, -5, 0);
            boolean[] quietNow = {false};
            Story t = story(o, 0, 4, false, 460, k -> quietNow[0] |= silenced(bob));
            check(o + " swings once around her: " + hits(bob) + " " + hits(cam), hits(bob) == 1 && hits(cam) == 1);
            check(o + " throws them away: " + t.gone(t.b), t.gone(t.b) > 2);
            check(o + " silences them", quietNow[0]);
            away(cam);
        });
        all.put("Zodiac", () -> {
            One o = one(Power.STARFALL, 3);
            story(o, 6);
            check(o + ": lances and then the wheel: " + hits(bob), hits(bob) > 15 && first(bob) > 16);
        });
        // Cipher
        all.put("Save Point", () -> {
            One o = one(Power.CIPHER, 1);
            Story t = story(o, 0, 6, false, 460, k -> {
                if (k < 40) runs(bob, 0.25, 0);
            });
            check(o + " puts Bob back where he stood: he was " + t.gone(t.b) + " away, and is at " + bob.x, t.gone(t.b) > 4 && Math.abs(t.b.get(42).getX()) < 1 && first(bob) == 40);
            // somebody has built a wall there in the meantime (2.10.1)
            int[] stuck = {0};
            story(o, 0, 6, false, 460, k -> {
                if (k < 40) runs(bob, 0.25, 0);
                if (k == 38) for (int x = -1; x <= 0; x++) for (int y = 64; y < 67; y++) for (int z = 5; z <= 6; z++) s.block(x, y, z, Material.STONE);
                if (s.world.hasCollisionsIn(bob.box())) stuck[0]++;
            });
            s.clear();
            check(o + " doesn't put him into a wall: " + stuck[0], stuck[0] == 0 && hits(bob) == 1);
        });
        all.put("Cut and Paste", () -> {
            One o = one(Power.CIPHER, 2);
            story(o, 5);
            check(o + " puts Bob behind her: " + bob.z, bob.z < -1 && hits(bob) == 1);
        });
        all.put("Format", () -> {
            One o = one(Power.CIPHER, 3);
            boolean[] quietNow = {false};
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k > 8) runs(bob, 0.2, 0);
                quietNow[0] |= silenced(bob);
            });
            check(o + " lets nobody out: " + t.b.stream().mapToDouble(Location::getX).max().orElse(0), t.b.subList(0, 78).stream().allMatch(l -> l.getX() < 7) && t.gone(t.b) > 2);
            check(o + ": no power works in there", quietNow[0]);
        });
        // Seraph
        all.put("Dawn's Edge", () -> {
            One o = one(Power.SERAPH, 1);
            put(cam, -7, 5, 0);
            put(dan, 0, -4, 0);
            story(o, 6, 5, false, 460, null);
            HITS.clear();
            put(ann, 0, 0, 0);
            put(bob, 6, 5, 180);
            put(cam, -6, 5, 180);
            go(o, false, 460, null);
            check(o + " cuts from the left (" + first(bob) + ") to the right (" + first(cam) + "), and nobody behind her: " + hits(dan), first(bob) > 0 && first(cam) > first(bob) && hits(dan) == 0);
            away(cam, dan);
        });
        all.put("Halo", () -> {
            One o = one(Power.SERAPH, 2);
            Thing[] arrow = {null};
            Story t = story(o, 0, 7, false, 460, k -> {
                if (k == 20) arrow[0] = s.shot(org.bukkit.entity.Arrow.class, bob, new Location(s.world, 0, 65, 6), new Vector(0, 0, -0.9));
                if (k > 40 && k < 60) runs(bob, 0, -0.3);
            });
            check(o + " burns arrows", arrow[0] != null && !arrow[0].valid);
            check(o + " throws back whoever touches it: " + hits(bob) + ", nearest " + t.b.stream().mapToDouble(l -> l.toVector().distance(new Vector(0, 64, 0))).min().orElse(0), hits(bob) >= 1 && t.b.stream().allMatch(l -> l.getZ() > 1.6));
        });
        all.put("Six Wings", () -> {
            One o = one(Power.SERAPH, 3);
            Story t = story(o, 9);
            check(o + ": she rises " + t.highest(t.a), t.highest(t.a) > 4 && t.highest(t.a) < 7);
            check(o + ": volley after volley hits Bob: " + hits(bob), hits(bob) >= 6);
        });
        // Nightfall
        all.put("Closing Moons", () -> {
            One o = one(Power.NIGHTFALL, 1);
            story(o, 9);
            check(o + " both cut Bob: " + hits(bob), hits(bob) == 2);
        });
        all.put("Shadow Nail", () -> {
            One o = one(Power.NIGHTFALL, 2);
            Story t = story(o, 0, 6, false, 460, k -> {
                if (k > 10) runs(bob, 0.2, 0.2);
            });
            check(o + ": Bob can't get away: " + t.gone(t.b.subList(0, 60)), t.gone(t.b.subList(0, 60)) < 5.2 && hits(bob) == 7);
        });
        all.put("Crimson Hunt", () -> {
            One o = one(Power.NIGHTFALL, 3);
            boolean[] seen = {false};
            story(o, 0, 5, false, 460, k -> {
                if (k > 2 && k < 118) seen[0] |= bob.shows(ann);
            });
            check(o + ": nobody sees her, and her claws find Bob: " + seen[0] + " " + hits(bob), !seen[0] && hits(bob) == 12);
        });
        // Wraith
        all.put("Restless Soul", () -> {
            One o = one(Power.WRAITH, 1);
            // (Bob is far to the side: she turns while it flies)
            Story t = story(o, 12, 12, false, 460, k -> {
                if (k == 1) ann.look(0, 0);
                if (k > 8) look(ann, bob);
            });
            check(o + " goes where she looks: " + first(bob), first(bob) > 10);
        });
        all.put("Behind You", () -> {
            One o = one(Power.WRAITH, 2);
            Story t = story(o, 0, 9, false, 460, null);
            check(o + ": she is behind Bob: " + ann.z, ann.z > 9.5 && t.a.get(1).distance(t.b.get(1)) < 3 && hits(bob) == 1);
        });
        all.put("Funeral March", () -> {
            One o = one(Power.WRAITH, 3);
            for (int x = -9; x <= 9; x++) for (int y = 64; y < 69; y++) s.block(x, y, 4, Material.STONE);
            story(o, 0, 8, false, 460, null);
            s.clear();
            check(o + " goes through walls: " + hits(bob), hits(bob) >= 5);
        });
        // Eclipse
        all.put("Six Suns", () -> {
            One o = one(Power.UMBRA, 1);
            Story t = story(o, 0, 9, true, 460, null);
            check(o + ": one after the other hits Bob: " + hits(bob), hits(bob) == 6);
        });
        all.put("Ring of Fire", () -> {
            One o = one(Power.UMBRA, 2);
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k < 60) runs(bob, 0.2, 0);
            });
            check(o + ": nobody gets out of it: " + t.gone(t.b.subList(0, 60)), t.gone(t.b.subList(0, 60)) < 7 && hits(bob) == 7);
        });
        all.put("Totality", () -> {
            One o = one(Power.UMBRA, 3);
            long[] dark = {0};
            for (Human h : List.of(ann, bob)) h.handle.connection.times.clear();
            // (in the morning: the sun goes back the short way)
            s.day = 24000 + 1000 - s.tick % 24000;
            story(o, 0, 6, false, 460, k -> {
                if (k == 60) dark[0] = bob.time;
            });
            s.day = 6000;
            check(o + ": it turns dark: " + dark[0] + ", and it hits Bob again and again: " + hits(bob), dark[0] == 18000 && hits(bob) > 14);
            glides(o);
        });
        // Pandora
        all.put("Loaded Dice", () -> {
            One o = one(Power.PANDORA, 1);
            story(o, 10);
            check(o + " hits Bob once: " + hits(bob), hits(bob) == 1);
        });
        all.put("Jack-in-the-Box", () -> {
            One o = one(Power.PANDORA, 2);
            Story t = story(o, 0, 8, false, 460, null);
            check(o + " throws Bob into the air after its song: " + first(bob) + " " + t.highest(t.b), first(bob) == 24 && t.highest(t.b) > 1.2);
        });
        all.put("All Evils", () -> {
            One o = one(Power.PANDORA, 3);
            Story t = story(o, 0, 6, false, 460, null);
            check(o + " fly at Bob, and the lid drags him in: " + hits(bob) + " " + t.apart(99), hits(bob) == 14 && t.b.stream().mapToDouble(Location::getZ).min().orElse(9) < 5);
        });
        // Ember
        all.put("Sticky Ember", () -> {
            One o = one(Power.EMBER, 1);
            Story t = story(o, 0, 6, false, 460, k -> {
                if (k > 6 && k < 40) runs(bob, 0.25, 0);
            });
            check(o + " sticks to Bob, wherever he runs: " + bob.x + ", " + hits(bob), hits(bob) == 1 && t.b.get(first(bob)).getX() > 3);
        });
        all.put("Trail of Fire", () -> {
            One o = one(Power.EMBER, 2);
            boolean[] fast = {false};
            Story t = story(o, 0, -3, false, 460, k -> {
                if (k < 100) runs(ann, 0, 0.3);
                if (k < 140) runs(bob, 0, 0.28);
                if (k == 50) fast[0] = ann.changed();
            });
            check(o + ": she runs faster, and Bob, who follows her, burns: " + fast[0] + " " + hits(bob), fast[0] && !ann.changed() && hits(bob) >= 4);
        });
        all.put("Volcano", () -> {
            One o = one(Power.EMBER, 3);
            story(o, 0, 8, false, 460, k -> {
                if (k == 1) bob.put(at(4, 8));
            });
            check(o + " throws bombs at Bob: " + hits(bob), hits(bob) >= 6 && hits(bob) <= 11);
        });
        // Glacier
        all.put("Snowball", () -> {
            One o = one(Power.GLACIER, 1);
            Story t = story(o, 0, 5, false, 460, null);
            check(o + " takes Bob along: " + t.gone(t.b), hits(bob) == 1 && t.gone(t.b) > 5);
        });
        all.put("Black Ice", () -> {
            One o = one(Power.GLACIER, 2);
            Story t = story(o, 0, 7, false, 460, null);
            double slid = 0;
            for (int k = 1; k < 28; k++) slid += t.b.get(k).toVector().distance(t.b.get(k - 1).toVector());
            check(o + ": Bob can't stop sliding: " + slid + ", and flies up: " + t.highest(t.b), slid > 5 && t.highest(t.b) > 0.8 && first(bob) == 29);
        });
        all.put("Snow Globe", () -> {
            One o = one(Power.GLACIER, 3);
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k > 8 && k < 80) runs(bob, 0.2, 0);
            });
            check(o + ": Bob doesn't get out: " + t.gone(t.b.subList(0, 78)) + ", " + hits(bob), t.gone(t.b.subList(0, 78)) < 7 && hits(bob) == 8);
        });
        // Vampire
        all.put("Swarm of Bats", () -> {
            One o = one(Power.VAMPIRE, 1);
            boolean[] seen = {false};
            put(ann, 0, 0, 0);
            Story t = story(o, 0, 6, false, 460, k -> {
                if (k == 1) ann.health = 10;
                if (k > 2 && k < 22) seen[0] |= bob.shows(ann);
            });
            check(o + ": she flies through Bob, bites him once and feels better: " + t.gone(t.a) + " " + hits(bob) + " " + ann.health, !seen[0] && t.gone(t.a) > 9 && hits(bob) == 1 && ann.health > 10);
        });
        all.put("Buried Alive", () -> {
            One o = one(Power.VAMPIRE, 2);
            Story t = story(o, 0, 7, false, 460, k -> {
                if (k == 1) ann.health = 10;
                if (k > 6 && k < 30) runs(bob, 0.2, 0);
            });
            check(o + ": Bob can't leave: " + t.gone(t.b.subList(0, 30)) + ", and she feels better: " + ann.health, t.gone(t.b.subList(0, 30)) < 1.6 && first(bob) == 30 && ann.health > 10);
        });
        all.put("Blood Chalice", () -> {
            One o = one(Power.VAMPIRE, 3);
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k == 1) {
                    ann.health = 6;
                    bob.put(at(5, 8));
                }
            });
            check(o + " drinks from Bob: " + hits(bob) + ", pulls him: " + bob.x + ", and she drinks too: " + ann.health, hits(bob) == 10 && ann.health > 6 && t.b.stream().mapToDouble(Location::getX).min().orElse(9) < 4);
        });
        // Tremor
        all.put("Boulder Belt", () -> {
            One o = one(Power.TREMOR, 1);
            Thing[] arrow = {null};
            story(o, 0, 7, false, 460, k -> {
                if (k == 20) arrow[0] = s.shot(org.bukkit.entity.Arrow.class, bob, new Location(s.world, 0, 65, 6), new Vector(0, 0, -0.9));
                if (k > 40 && k < 70) runs(bob, 0, -0.3);
            });
            check(o + ": arrows break, and it smashes whoever comes close: " + hits(bob), arrow[0] != null && !arrow[0].valid && hits(bob) >= 1);
        });
        all.put("Catapult", () -> {
            One o = one(Power.TREMOR, 2);
            Story t = story(o, 0, 7, false, 460, null);
            check(o + " throws Bob into the sky: " + t.highest(t.b), t.highest(t.b) > 3 && bob.fell == 0);
            put(ann, 0, 0, 0);
            put(bob, 30, 30, 0);
            ann.look(0, 90);
            t = go(o, false, 460, null);
            check(o + " throws her, when she looks at her own feet: " + t.highest(t.a), t.highest(t.a) > 4 && hits(ann) == 0);
            ticks(60, null);
            check(o + ": and she lands softly: " + ann.fell, ann.fell == 0);
        });
        all.put("Earthquake", () -> {
            One o = one(Power.TREMOR, 3);
            put(cam, 4, 0, 0);
            story(o, 0, 5, false, 460, k -> {
                // (Bob hangs in the air)
                bob.put(new Location(s.world, 0, 66, 5));
                bob.v.zero();
            });
            bob.floated = 0;
            check(o + " hits who stands on the ground (" + hits(cam) + "), and nobody in the air (" + hits(bob) + ")", hits(cam) >= 8 && hits(bob) == 0);
            away(cam);
        });
        // Zephyr
        all.put("Skybound", () -> {
            One o = one(Power.ZEPHYR, 1);
            ann.fell = 0;
            Story t = story(o, 0, 3, false, 460, k -> ann.look(0, 5));
            ticks(80, null);
            check(o + ": she flies up " + t.highest(t.a) + ", glides " + t.gone(t.a) + " and lands softly: " + ann.fell, t.highest(t.a) > 5 && t.gone(t.a) > 10 && ann.fell == 0 && hits(bob) == 1 && t.gone(t.b) > 1.5);
        });
        all.put("Deep Breath", () -> {
            One o = one(Power.ZEPHYR, 2);
            Story t = story(o, 0, 7, false, 460, null);
            check(o + ": Bob comes close: " + t.apart(14) + ", and flies: " + t.gone(t.b), t.apart(14) < 4.5 && bob.z > 7.5 && hits(bob) == 2);
        });
        all.put("Jet Stream", () -> {
            One o = one(Power.ZEPHYR, 3);
            Story t = story(o, 0, 6, false, 460, null);
            check(o + " carries Bob along: " + t.gone(t.b) + ", " + hits(bob), t.gone(t.b) > 15 && hits(bob) >= 2);
            put(ann, 0, 0, 0);
            put(bob, 30, 30, 0);
            t = go(o, false, 130, k -> {
                if (k < 20) runs(ann, 0, 0.3);
            });
            check(o + " carries her too: " + t.gone(t.a), t.gone(t.a) > 10);
        });
        // Aeon
        all.put("Pendulum", () -> {
            One o = one(Power.AEON, 1);
            story(o, 4);
            check(o + " swings through Bob once: " + hits(bob), hits(bob) == 1);
        });
        all.put("Yesterday", () -> {
            One o = one(Power.AEON, 2);
            put(ann, -12, 0, 0);
            put(bob, 30, 30, 0);
            give(ann, Power.AEON);
            pm.forgetHistory(ann.p);
            // she walks along, and three seconds later Bob stands where she was
            for (int k = 0; k < 80; k++) {
                ann.x += 0.2;
                s.ticks(1);
            }
            put(bob, -2, 0, 0);
            age(ann);
            Story t = go(o, false, 460, null);
            check(o + " runs through Bob: " + hits(bob) + " after " + first(bob), hits(bob) == 1 && first(bob) > 2);
        });
        all.put("Stroke of Midnight", () -> {
            One o = one(Power.AEON, 3);
            boolean[] slow = {false};
            story(o, 0, 8, false, 460, k -> {
                if (k == 40) slow[0] = bob.changed();
            });
            ticks(10, null);
            check(o + ": Bob is slower on it, and not afterwards: " + slow[0] + " " + bob.changed() + ", " + hits(bob), slow[0] && !bob.changed() && hits(bob) >= 5 && hits(bob) <= 8);
        });
        // Graviton
        all.put("One Thousand Tons", () -> {
            One o = one(Power.GRAVITON, 1);
            story(o, 0, 8, false, 460, k -> {
                if (k == 1) bob.put(at(3.4, 8));
            });
            check(o + " pulls Bob into the crater: " + bob.x + " " + bob.z + " " + HITS, first(bob) == 16 && bob.x < 2.6);
        });
        all.put("Satellite", () -> {
            One o = one(Power.GRAVITON, 2);
            Story t = story(o, 0, 7, false, 460, null);
            double around = 0;
            for (int k = 1; k < 30; k++) {
                Vector x = t.b.get(k - 1).toVector().subtract(t.a.get(k - 1).toVector()), y = t.b.get(k).toVector().subtract(t.a.get(k).toVector());
                around += Math.IEEEremainder(Math.atan2(y.getZ(), y.getX()) - Math.atan2(x.getZ(), x.getX()), 2 * Math.PI);
            }
            ticks(30, null);
            check(o + ": Bob circles her: " + Math.round(Math.toDegrees(around)) + " degrees, and flies " + apart(ann, bob), Math.abs(around) > 5 && apart(ann, bob) > 5 && hits(bob) == 1);
        });
        all.put("Fall Up", () -> {
            One o = one(Power.GRAVITON, 3);
            bob.fell = 0;
            boolean[] stays = {false, false, false};
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k == 60) stays[0] = !thrownOut(bob, org.bukkit.event.player.PlayerKickEvent.Cause.FLYING_PLAYER);
                if (k == 60) stays[1] = thrownOut(bob, org.bukkit.event.player.PlayerKickEvent.Cause.KICK_COMMAND) && thrownOut(cam, org.bukkit.event.player.PlayerKickEvent.Cause.FLYING_PLAYER);
            });
            ticks(20, null);
            stays[2] = thrownOut(bob, org.bukkit.event.player.PlayerKickEvent.Cause.FLYING_PLAYER);
            check(o + ": a server doesn't throw Bob out for hanging there, but for everything else, and afterwards: " + Arrays.toString(stays), stays[0] && stays[1] && stays[2]);
            long up = t.b.stream().filter(l -> l.getY() > 66.5).count();
            check(o + ": Bob hangs in the air for " + up + " ticks, " + t.highest(t.b) + " high, and comes down: " + bob.y, up > 50 && bob.y < 65 && hits(bob) == 11 && bob.fell == 0);
        });
        // Geode
        all.put("Shatterstar", () -> {
            One o = one(Power.GEODE, 1);
            put(cam, -4.6, 17, 180);
            put(dan, 4.6, 17, 180);
            story(o, 0, 18, false, 460, null);
            check(o + " breaks into a fan: " + hits(bob) + " " + hits(cam) + " " + hits(dan), hits(bob) == 1 && hits(cam) == 1 && hits(dan) == 1);
            away(cam, dan);
        });
        all.put("Prism", () -> {
            One o = one(Power.GEODE, 2);
            story(o, 0, 8, false, 460, k -> {
                if (k == 1) bob.put(at(5, 8));
            });
            check(o + ": its beams come round again and again: " + hits(bob), hits(bob) >= 3 && hits(bob) <= 12);
        });
        all.put("Crystal Tide", () -> {
            One o = one(Power.GEODE, 3);
            put(cam, 0, -6, 0);
            story(o, 4);
            check(o + " rolls to every side: " + hits(bob) + " " + hits(cam), hits(bob) >= 4 && hits(cam) >= 4);
            away(cam);
        });
        // Grimoire
        all.put("Paper Cuts", () -> {
            One o = one(Power.GRIMOIRE, 1);
            story(o, 0, 8, false, 460, k -> runs(bob, 0.2, 0));
            check(o + ": three pages follow Bob: " + hits(bob), hits(bob) == 3);
        });
        all.put("Slammed Shut", () -> {
            One o = one(Power.GRIMOIRE, 2);
            boolean[] quietNow = {false};
            story(o, 0, 8, false, 460, k -> quietNow[0] |= silenced(bob));
            check(o + " shuts on Bob and silences him: " + first(bob), first(bob) == 15 && quietNow[0]);
        });
        all.put("The Last Word", () -> {
            One o = one(Power.GRIMOIRE, 3);
            story(o, 0, 6, false, 460, null);
            check(o + ": twelve strokes and the word: " + hits(bob), hits(bob) == 13);
        });
        // Ashborn
        all.put("Firebird", () -> {
            One o = one(Power.ASHBORN, 1);
            put(cam, 0, 13, 180);
            story(o, 0, 6, false, 460, null);
            check(o + " flies through both: " + hits(bob) + " " + hits(cam), hits(bob) == 1 && hits(cam) == 1);
            away(cam);
        });
        all.put("Egg of Rebirth", () -> {
            One o = one(Power.ASHBORN, 2);
            Story t = story(o, 0, 4, false, 460, k -> {
                if (k < 45) runs(ann, -0.3, 0);
                if (k == 30) ann.health = 5;
            });
            check(o + ": she is back at her egg: " + t.gone(t.a) + " away, then " + ann.x + " " + ann.z + ", with " + ann.health, t.gone(t.a) > 6 && Math.abs(ann.x) < 2.2 && Math.abs(ann.z) < 2.5 && ann.health >= 19 && first(bob) == 50);
        });
        all.put("Burning Sky", () -> {
            One o = one(Power.ASHBORN, 3);
            ann.fell = 0;
            Story t = story(o, 0, 9, true, 460, null);
            ticks(40, null);
            check(o + ": she flies " + t.highest(t.a) + " high and " + t.gone(t.a) + " far, fire falls on Bob: " + hits(bob) + ", and she lands softly: " + ann.fell, t.highest(t.a) > 3 && t.gone(t.a) > 5 && hits(bob) >= 4 && ann.fell == 0);
        });
        // Odinson
        all.put("Worthy", () -> {
            One o = one(Power.ODINSON, 1);
            story(o, 0, 9, false, 460, null);
            check(o + " strikes Bob where it lands and on its way home: " + hits(bob), hits(bob) == 2);
        });
        all.put("Bifrost", () -> {
            One o = one(Power.ODINSON, 2);
            Story t = story(o, 0, 14, false, 460, null);
            check(o + " sets her down by Bob: " + ann.z + ", after " + first(bob), ann.z > 11 && first(bob) == 14 && hits(bob) == 1);
        });
        all.put("World Serpent", () -> {
            One o = one(Power.ODINSON, 3);
            Story t = story(o, 0, 9, false, 460, k -> {
                if (k > 12) runs(bob, 0.2, 0);
            });
            check(o + " holds Bob: " + t.gone(t.b.subList(0, 78)) + ", " + hits(bob), t.gone(t.b.subList(0, 78)) < 7 && hits(bob) >= 10);
        });
        // Tengu
        all.put("One Cut", () -> {
            One o = one(Power.TENGU, 1);
            Story t = story(o, 0, 5, false, 460, null);
            check(o + ": she is behind Bob at once: " + t.a.get(2).getZ() + ", and then he is cut: " + first(bob), t.a.get(2).getZ() > 5.6 && first(bob) == 10);
        });
        all.put("Homecoming", () -> {
            One o = one(Power.TENGU, 2);
            story(o, 0, 3, false, 460, null);
            check(o + ": at most four feathers hit Bob: " + hits(bob) + ", on their way back: " + first(bob), hits(bob) == 4 && first(bob) > 17);
        });
        all.put("The Great Tengu", () -> {
            One o = one(Power.TENGU, 3);
            Story t = story(o, 0, 4, true, 460, null);
            check(o + " blows Bob away: " + t.gone(t.b) + ", " + hits(bob), t.gone(t.b) > 4 && hits(bob) >= 3);
        });
        // Bramble
        all.put("Flytrap", () -> {
            One o = one(Power.BRAMBLE, 1);
            put(cam, 40, 40, 0);
            put(ann, 0, 0, 0);
            put(bob, 0, 30, 180);
            look(ann, new Vector(0, 64, 8));
            boolean[] held = {false};
            Story t = go(o, false, 460, k -> {
                if (k == 200) bob.put(at(1.5, 8));
                if (k > 210 && k < 220) runs(bob, 0.2, 0);
            });
            check(o + " waits, and snaps when Bob comes: " + first(bob), first(bob) >= 200 && first(bob) < 212);
        });
        all.put("Vine Swing", () -> {
            One o = one(Power.BRAMBLE, 2);
            Story t = story(o, 0, 14, false, 460, null);
            check(o + " pulls her there: " + t.gone(t.a) + ", and she kicks Bob: " + hits(bob), t.gone(t.a) > 9 && hits(bob) == 1);
        });
        all.put("Angry Forest", () -> {
            One o = one(Power.BRAMBLE, 3);
            Story t = story(o, 0, 9, false, 460, k -> {
                if (k > 12) runs(bob, 0.2, 0);
            });
            check(o + ": its roots hold Bob: " + t.gone(t.b.subList(0, 78)) + ", " + hits(bob), t.gone(t.b.subList(0, 78)) < 8.5 && hits(bob) >= 7);
        });
        // Torrent
        all.put("Bubble", () -> {
            One o = one(Power.TORRENT, 1);
            Story t = story(o, 0, 7, false, 460, null);
            check(o + " floats up with Bob: " + t.highest(t.b), t.highest(t.b) > 2 && hits(bob) == 1 && bob.fell == 0);
        });
        all.put("Surf's Up", () -> {
            One o = one(Power.TORRENT, 2);
            Story t = story(o, 0, 5, false, 460, null);
            check(o + ": she rides " + t.gone(t.a) + ", and Bob goes along: " + t.gone(t.b), t.gone(t.a) > 8 && t.gone(t.b) > 5 && hits(bob) == 1);
        });
        all.put("Kraken", () -> {
            One o = one(Power.TORRENT, 3);
            story(o, 0, 9, false, 460, null);
            check(o + " beats Bob, and squeezes: " + hits(bob), hits(bob) == 11);
        });
        // Miasma
        all.put("Wasps", () -> {
            One o = one(Power.MIASMA, 1);
            Story t = story(o, 0, 6, false, 460, k -> runs(bob, 0.27, 0));
            check(o + " follow Bob wherever he runs: " + t.gone(t.b) + ", " + hits(bob), t.gone(t.b) > 8 && hits(bob) == 5);
        });
        all.put("Plague Toad", () -> {
            One o = one(Power.MIASMA, 2);
            story(o, 5, 9, false, 460, k -> {
                if (k == 1) ann.look(0, 5);
            });
            check(o + " hops after Bob: " + first(bob), hits(bob) == 1 && first(bob) > 8);
        });
        all.put("Creeping Fog", () -> {
            One o = one(Power.MIASMA, 3);
            put(cam, 7, 10, 0);
            story(o, 0, 10, false, 460, null);
            check(o + " grows: Bob is in it from the start (" + first(bob) + "), Cam later (" + first(cam) + ")", hits(bob) >= 5 && first(cam) > first(bob) && hits(cam) >= 1);
            away(cam);
        });
        // Volt
        all.put("Ball Lightning", () -> {
            One o = one(Power.VOLT, 1);
            put(cam, 2, 7, 0);
            put(dan, -2, 9, 0);
            put(eva, 2, 11, 0);
            Thing zombie = s.mob(-2, 13), other = s.mob(0, 16);
            story(o, 0, 5, false, 460, null);
            int struck = (int) HITS.stream().map(Hit::who).distinct().count();
            check(o + " strikes four of them, once each: " + struck + " " + HITS.size(), struck == 4 && HITS.size() == 4);
            s.things.remove(zombie);
            s.things.remove(other);
            away(cam, dan, eva);
        });
        all.put("Live Wire", () -> {
            One o = one(Power.VOLT, 2);
            put(cam, 5, 10, 0);
            put(dan, -3, 13, 0);
            story(o, 0, 6, false, 460, null);
            check(o + " jumps from one to the next: " + first(bob) + " " + first(cam) + " " + first(dan), hits(bob) == 1 && hits(cam) == 1 && hits(dan) == 1 && first(cam) != first(bob));
            check(o + ": she is where the last one is: " + ann.x + " " + ann.z, Math.min(apart(ann, dan), apart(ann, cam)) < 4);
            away(cam, dan);
        });
        all.put("High Voltage", () -> {
            One o = one(Power.VOLT, 3);
            Story t = story(o, 0, 9, false, 460, k -> {
                if (k > 12 && k < 118) runs(bob, 0.2, 0);
            });
            check(o + ": Bob doesn't get out: " + t.gone(t.b.subList(0, 118)) + ", " + hits(bob), t.gone(t.b.subList(0, 118)) < 9 && hits(bob) == 12);
        });
        // Echo
        all.put("Ricochet", () -> {
            One o = one(Power.ECHO, 1);
            // she looks at a wall, and Bob stands far to the side
            for (int x = -12; x <= 12; x++) for (int y = 64; y < 70; y++) s.block(x, y, 9, Material.STONE);
            put(ann, 0, 0, 0);
            put(bob, 7, 1, 0);
            ann.look(0, 0);
            go(o, false, 460, null);
            s.clear();
            check(o + " bounces off the wall and finds Bob: " + first(bob), hits(bob) == 1 && first(bob) > 6);
        });
        all.put("Stolen Voice", () -> {
            One o = one(Power.ECHO, 2);
            put(cam, 3, 9, 0);
            boolean[] quietNow = {false};
            story(o, 0, 8, false, 460, k -> quietNow[0] |= silenced(bob));
            check(o + ": Bob screams, and Cam hears it: " + first(bob) + " " + first(cam), first(bob) == 12 && first(cam) == 12 && quietNow[0]);
            away(cam);
        });
        all.put("Crescendo", () -> {
            One o = one(Power.ECHO, 3);
            put(cam, 0, -8.5, 0);
            story(o, 0, 3, false, 460, null);
            check(o + ": every beat goes further: Bob hears " + hits(bob) + ", Cam " + hits(cam), hits(bob) > hits(cam) && hits(cam) >= 2);
            away(cam);
        });
        // Alchemist
        all.put("Chain Reaction", () -> {
            One o = one(Power.ALCHEMIST, 1);
            for (Human h : List.of(cam, dan, eva)) put(h, h == cam ? 4 : h == dan ? -4 : 0, h == eva ? 12.5 : 8, 0);
            story(o, 0, 8, false, 460, null);
            check(o + " bursts and bursts again: " + hits(bob) + " " + hits(cam) + " " + hits(dan) + " " + hits(eva), hits(bob) == 1 && hits(cam) + hits(dan) + hits(eva) >= 1 && hits(cam) <= 1 && hits(dan) <= 1 && hits(eva) <= 1);
            away(cam, dan, eva);
        });
        all.put("Shrinking Brew", () -> {
            One o = one(Power.ALCHEMIST, 2);
            double[] small = {1};
            story(o, 0, 6, false, 460, k -> small[0] = Math.min(small[0], bob.scale()));
            ticks(110, null);
            check(o + " makes Bob half as big: " + small[0] + ", and he grows again: " + bob.scale(), Math.abs(small[0] - 0.5) < 0.01 && bob.scale() == 1);
        });
        all.put("Midas Touch", () -> {
            One o = one(Power.ALCHEMIST, 3);
            boolean[] slow = {false};
            story(o, 0, 8, false, 460, k -> {
                if (k == 60) slow[0] = bob.changed();
            });
            ticks(10, null);
            check(o + ": Bob gets slower and slower, and then he is free: " + slow[0] + " " + bob.changed(), slow[0] && !bob.changed() && hits(bob) == 8);
        });
        // Drakon
        all.put("Snapping Jaws", () -> {
            One o = one(Power.DRAKON, 1);
            Story t = story(o, 0, 8, false, 460, null);
            check(o + " pull Bob back with them: " + t.apart(0) + ", then " + t.apart(999), hits(bob) == 1 && t.apart(999) < 5);
        });
        all.put("Roar of Dread", () -> {
            One o = one(Power.DRAKON, 2);
            float[] turned = {0};
            Story t = story(o, 0, 4, false, 460, k -> {
                if (k == 4) turned[0] = bob.yaw;
            });
            check(o + ": Bob turns round (" + turned[0] + ") and runs: " + t.gone(t.b), Math.abs(Math.IEEEremainder(turned[0], 360)) < 20 && t.gone(t.b) > 3);
        });
        all.put("Dragonstrafe", () -> {
            One o = one(Power.DRAKON, 3);
            put(cam, 0, 26, 0);
            story(o, 0, 5, false, 460, null);
            check(o + " burns the whole road: Bob from " + first(bob) + ", Cam from " + first(cam), hits(bob) >= 10 && first(cam) > first(bob) && hits(cam) >= 10);
            away(cam);
        });
        // Reaper
        all.put("Harvest", () -> {
            One o = one(Power.REAPER, 1);
            Story t = story(o, 0, 9, false, 460, null);
            check(o + " drags Bob to her feet: " + t.apart(0) + ", then " + t.apart(999) + ", " + hits(bob), t.apart(999) < 6 && hits(bob) == 2);
        });
        all.put("Last Candle", () -> {
            One o = one(Power.REAPER, 2);
            Story t = story(o, 0, 8, false, 460, k -> {
                if (k < 60) runs(bob, 0.27, 0.1);
            });
            check(o + " brings Bob back from " + t.gone(t.b) + " blocks away: " + t.apart(62), t.gone(t.b) > 8 && t.apart(62) < 4 && first(bob) == 60);
        });
        all.put("Death Walks", () -> {
            One o = one(Power.REAPER, 3);
            put(cam, 8, 9, 0);
            story(o, 0, 9, false, 460, null);
            check(o + " from one to the next: " + hits(bob) + " " + hits(cam), hits(bob) >= 2 && hits(cam) >= 2);
            away(cam);
        });
        // Fenrir
        all.put("The Pack", () -> {
            One o = one(Power.FENRIR, 1);
            put(cam, 5, 9, 0);
            put(dan, -5, 9, 0);
            story(o, 0, 8, false, 460, null);
            check(o + ": each wolf bites somebody else: " + hits(bob) + " " + hits(cam) + " " + hits(dan), hits(bob) == 1 && hits(cam) == 1 && hits(dan) == 1);
            away(cam, dan);
        });
        all.put("Over the Shoulder", () -> {
            One o = one(Power.FENRIR, 2);
            Story t = story(o, 0, 7, false, 460, null);
            ticks(30, null);
            check(o + " throws Bob far behind her: she is at " + ann.z + ", he at " + bob.z, bob.z < ann.z - 2 && hits(bob) == 1);
        });
        all.put("True Form", () -> {
            One o = one(Power.FENRIR, 3);
            double[] big = {1};
            story(o, 0, 4, false, 460, k -> big[0] = Math.max(big[0], ann.scale()));
            check(o + ": she is " + big[0] + " times as big for ten seconds, and then she isn't: " + ann.scale(), big[0] > 1.4 && now > 190 && ann.scale() == 1 && hits(bob) == 1);
        });
        // Djinn
        all.put("Genie's Fist", () -> {
            One o = one(Power.DJINN, 1);
            bob.fell = 0;
            Story t = story(o, 0, 5, false, 460, null);
            ticks(30, null);
            check(o + " punches Bob into the distance: " + bob.z, bob.z > 10 && bob.fell == 0);
        });
        all.put("Shell Game", () -> {
            One o = one(Power.DJINN, 2);
            Story t = story(o, 0, 12, false, 460, null);
            check(o + ": the real one is with Bob: " + t.apart(19) + " after " + first(bob), t.apart(19) < 4 && first(bob) == 18);
        });
        all.put("Worm of the Dunes", () -> {
            One o = one(Power.DJINN, 3);
            Story t = story(o, 0, 10, false, 460, null);
            check(o + " bites Bob again and again: " + hits(bob), hits(bob) >= 5 && hits(bob) <= 12);
        });
        check("there is a check for each of the ninety: " + all.size(), all.size() == 90 && ALL.stream().allMatch(o -> all.containsKey(o.spec().name())));
        for (One o : mine()) {
            put(ann, 0, 0, 0);
            put(bob, 0, 5, 180);
            try {
                all.get(o.spec().name()).run();
            } catch (RuntimeException ex) {
                check(o + ": " + ex + " at line " + Arrays.stream(ex.getStackTrace()).filter(x -> x.getClassName().contains("AbilityTest")).findFirst().map(StackTraceElement::getLineNumber).orElse(0), false);
            }
            put(ann, 0, 0, 0);
            put(bob, 0, 5, 180);
            over(460, null);
            ticks(40, null);
            clean(o.toString());
        }
    }

    // ------------------------------------------------------------------ whatever happens in the middle of it

    /** In the middle of every ability somebody dies, leaves or walks through a portal, or the powers are turned off. */
    /** How many abilities are going on that are about Ann herself: how she moves, how big she is, or that nobody sees her. */
    private static int aboutHer() {
        try {
            int n = 0;
            for (Object act : (Set<?>) Fake.get(plugin.engine(), "acts")) if (Boolean.TRUE.equals(Fake.get(act, "self"))) n++;
            return n;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void trouble() {
        String[] what = {"she dies", "she leaves", "she is in the nether", "Bob dies", "Bob leaves", "Bob is in the nether", "powers are turned off", "she gets another power",
                "both are in the nether", "all abilities are stopped"};
        for (int k = 0; k < what.length; k++) {
            for (int when : new int[]{3, 24}) for (One one : mine()) {
                put(ann, 0, 0, 0);
                put(bob, 0, 4, 180);
                look(ann, bob);
                ticks(2, null);
                String name = one + ", " + what[k] + " after " + when + " ticks";
                cast(one);
                ticks(when, null);
                ann.health = bob.health = 20;
                switch (k) {
                    case 0 -> ann.kill();
                    case 1 -> ann.quit();
                    case 2 -> ann.p.teleport(new Location(s.other, 0, 64, 0));
                    case 3 -> bob.kill();
                    case 4 -> bob.quit();
                    case 5 -> bob.p.teleport(new Location(s.other, 0, 64, 0));
                    case 6 -> plugin.getConfig().set("plugin.enabled", false);
                    case 7 -> pm.set(ann.p, one.power == Power.EMBER ? Power.VOLT : Power.EMBER);
                    case 8 -> {
                        ann.p.teleport(new Location(s.other, 0, 64, 0));
                        bob.p.teleport(new Location(s.other, 0, 64, 4));
                    }
                    default -> {
                        plugin.engine().stop();
                        check(name + ": nothing goes on", plugin.engine().going() == 0 && !ann.changed() && !bob.changed() && ann.relative && bob.relative && bob.shows(ann));
                    }
                }
                ticks(2, null);
                if (k <= 2) check(name + ": what is about her is over", aboutHer() == 0);
                ticks(4, null);
                if (k == 0) s.respawn(ann, 60, 60);
                if (k == 3) s.respawn(bob, 60, 60);
                ticks(30, null);
                Location was = ann.at();
                if (k == 1) ann = s.join("Ann", 60, 60);
                if (k == 4) bob = s.join("Bob", 60, 60);
                over(420, null);
                // somebody who was somewhere else by then isn't moved by what is left of the ability
                if (k == 0 || k == 2) check(name + ": she isn't moved anymore: " + was.toVector() + " " + ann.at().toVector(), ann.world == was.getWorld() && ann.at().distance(was) < 0.5);
                plugin.getConfig().set("plugin.enabled", true);
                if (k == 6) plugin.reloadAll();
                if (k == 6) for (String x : List.of("roll.on-first-join", "vfx.ambient-particles", "vfx.aura-orb-cooldowns")) plugin.getConfig().set(x, false);
                put(ann, 0, 0, 0);
                put(bob, 0, 4, 180);
                // (whoever just came back has to get their orb first)
                ticks(60, null);
                over(200, null);
                clean(name);
            }
        }
    }

    // ------------------------------------------------------------------ what it looks like

    /** What a display shows is one of the pictures that only the resource pack has. */
    private static boolean picture(Thing t) {
        return t.set.get("Text") instanceof Component c && c.font() != null && c.font().asString().equals("mythicpowers:light");
    }

    /**
     * Two pictures that lie or float in exactly the same place in somebody's game: it can't tell which is in front, and flickers.
     * @param since how many ticks each pair has been like that
     * @return the ones that have been for so long that somebody notices: their letters, how big they are, and where
     */
    private static List<String> fights(Eyes eyes, Map<Set<Thing>, Integer> since) {
        List<double[]> all = new ArrayList<>();
        List<Thing> who = new ArrayList<>();
        Set<Set<Thing>> pairs = new HashSet<>();
        for (Map.Entry<Thing, Eyes.Seen> e : eyes.all.entrySet()) {
            Thing t = e.getKey();
            Eyes.Seen seen = e.getValue();
            // (what has faded isn't drawn anymore, and nobody sees it in something small)
            if (!picture(t) || seen.shape == null || seen.opacity < 26 || Math.min(seen.shape.getScale().x, seen.shape.getScale().y) < 5) continue;
            org.joml.Vector3f front = new org.joml.Quaternionf(seen.shape.getLeftRotation()).transform(new org.joml.Vector3f(0, 0, 1)), at = seen.shape.getTranslation();
            boolean faces = t.set.get("Billboard") == org.bukkit.entity.Display.Billboard.CENTER;
            if (!faces && Math.abs(front.y) <= 0.98) continue;
            who.add(t);
            all.add(new double[]{faces ? 2 : 1, seen.x, seen.y, seen.z, at.x, at.y, at.z, Math.min(seen.shape.getScale().x, seen.shape.getScale().y) * 0.1, front.x, front.y, front.z});
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                double[] p = all.get(i), q = all.get(j);
                if (p[0] != q[0]) continue;
                // (what lies: in the very same plane, and over each other. Two bolts that slant differently only cross: 2.9.0)
                double x = p[1] + p[4] - q[1] - q[4], y = p[2] + p[5] - q[2] - q[5], z = p[3] + p[6] - q[3] - q[6];
                if (p[0] == 2 ? Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2]) + Math.abs(p[3] - q[3]) + Math.abs(p[6] - q[6]) < 1e-4
                        : p[8] * q[8] + p[9] * q[9] + p[10] * q[10] > 0.99999 && Math.abs(x * p[8] + y * p[9] + z * p[10]) < 1e-4 && Math.hypot(x, z) < (p[7] + q[7]) * 0.7) {
                    Set<Thing> pair = Set.of(who.get(i), who.get(j));
                    pairs.add(pair);
                    if (since.merge(pair, 1, Integer::sum) == 4) out.add(letter(who.get(i)) + " and " + letter(who.get(j)) + String.format(Locale.US, ", %.1f and %.1f blocks wide at %.4f", p[7] * 2, q[7] * 2, p[2] + p[5]));
                }
            }
        }
        since.keySet().retainAll(pairs);
        return out;
    }

    private static String letter(Thing t) {
        StringBuilder all = new StringBuilder();
        text((Component) t.set.get("Text"), all);
        return Integer.toHexString(all.isEmpty() ? 0 : all.charAt(0)).toUpperCase(Locale.ROOT);
    }

    private static void text(Component c, StringBuilder to) {
        if (c instanceof net.kyori.adventure.text.TextComponent t) to.append(t.content());
        for (Component k : c.children()) text(k, to);
    }

    /**
     * What effects are made of (2.8.0): pictures and 3D things for whoever has the resource pack and dust for whoever hasn't, or with
     * vfx.real-light off flat panels for everybody. Whatever it is, it does the same and nothing of it stays behind.
     */
    private static void looks() throws Exception {
        // every sound, icon and thing there is in the code is in the pack
        Path sounds = Path.of(System.getProperty("user.dir")).resolve("src/main/resources/sounds");
        if (part == 0) {
            for (Heads.Thing thing : Heads.Thing.values()) check("the pack has a " + thing, Heads.of(thing, 0xFFFFFF) != null && Heads.of(thing, 0xFFFFFF).getType() != Material.NETHER_STAR);
            for (One one : ALL) check("the pack has an icon for " + one, Heads.letter(one.power, one.slot) != 0);
        }
        Human zoe = s.join("Zoe", 5, 3);
        zoe.takesPacks = false;
        s.ticks(80);
        quiet = s.effects();
        check("Ann has the pack, Zoe hasn't", plugin.sounds().skillBar(ann.p) && !plugin.sounds().skillBar(zoe.p));
        for (boolean real : new boolean[]{true, false}) {
            plugin.getConfig().set("vfx.real-light", real);
            s.ticks(5);
            check("effects are made of " + (real ? "light" : "panels"), plugin.displays().real() == real);
            int most = 0, all = 0;
            String busiest = "";
            for (One one : mine()) {
                String what = one + (real ? " in real light" : " in panels");
                put(ann, 0, 0, 0);
                put(bob, 0, 6, 180);
                put(zoe, 5, 3, 0);
                look(ann, bob);
                ticks(5, null);
                long before = s.effects();
                ann.dust = bob.dust = zoe.dust = 0;
                Set<Thing> seen = new HashSet<>(s.things);
                check(what + ": the cooldown began", cast(one));
                int[] count = new int[3];
                List<String> fights = new ArrayList<>();
                // (what somebody else sees: the caster doesn't get what would be right before their eyes)
                Eyes eyes = new Eyes(bob);
                Map<Set<Thing>, Integer> since = new HashMap<>();
                over(420, k -> {
                    if (bob.health < 8) bob.health = 20;
                    if (real && k < 200) {
                        eyes.tick(s);
                        fights.addAll(fights(eyes, since));
                    }
                    for (Thing t : List.copyOf(s.things)) {
                        if (t.living() || !seen.add(t)) continue;
                        count[2]++;
                        boolean picture = picture(t) || t.entity instanceof org.bukkit.entity.ItemDisplay;
                        if (picture) count[0]++;
                        if (k > 60) continue;
                        // whoever hasn't the pack never gets a picture, and whoever has gets everything
                        boolean toAnn = !s.call(new io.papermc.paper.event.player.PlayerTrackEntityEvent(ann.p, t.entity)).isCancelled();
                        boolean toZoe = !s.call(new io.papermc.paper.event.player.PlayerTrackEntityEvent(zoe.p, t.entity)).isCancelled();
                        if (!toAnn || toZoe && picture(t)) count[1]++;
                    }
                });
                all += count[2];
                check(what + ": " + count[0] + " pictures", count[0] > 0 || !real);
                check(what + ": " + count[1] + " displays that somebody shouldn't get, or doesn't", count[1] == 0);
                check(what + ": no two pictures in exactly the same place " + fights, fights.isEmpty());
                check(what + ": Zoe sees dust instead of the pictures: " + zoe.dust, !real || zoe.dust > 0);
                check(what + ": nobody else gets dust", ann.dust + bob.dust == 0);
                ticks(30, null);
                check(what + ": " + (s.effects() - before) + " effects stay behind", s.effects() <= before);
                errors(what);
            }
            // how many there are at once: that is what makes a fight lag
            for (One one : mine()) {
                put(ann, 0, 0, 0);
                put(bob, 0, 6, 180);
                look(ann, bob);
                long before = s.effects();
                cast(one);
                long[] top = {0};
                over(420, k -> top[0] = Math.max(top[0], s.effects() - before));
                if (top[0] > most) {
                    most = (int) top[0];
                    busiest = one.toString();
                }
                check(one + (real ? " in real light" : " in panels") + ": " + top[0] + " displays at once are no lag", top[0] < 420);
                ticks(20, null);
            }
            System.out.println("  " + (real ? "light" : "panels") + ": " + all + " displays in all, at most " + most + " at once (" + busiest + ")");
        }
        zoe.quit();
        errors("after looking at every ability");
    }

    // ------------------------------------------------------------------ and wherever they are

    /** A tunnel, three blocks wide and three high, that goes round a corner. */
    private static void tunnel() {
        s.clear();
        for (int x = -4; x <= 9; x++) for (int z = -5; z <= 14; z++) {
            boolean free = x >= -1 && x <= 1 && z >= -3 && z <= 12 || z >= 10 && z <= 12 && x >= -1 && x <= 7;
            for (int y = 64; y <= 69; y++) if (!free || y >= 67) s.block(x, y, z, Material.STONE);
        }
    }

    private static void places() {
        // in a cave: nobody ends up in a wall, not even for a moment
        tunnel();
        for (One one : mine()) for (double far : new double[]{3, 7}) {
            put(ann, 0.5, 0.5, 0);
            put(bob, 0.5, 0.5 + far, 180);
            look(ann, bob);
            ticks(3, null);
            cast(one);
            int[] stuck = {0, 0};
            over(420, k -> {
                if (bob.health < 8) bob.health = 20;
                look(ann, bob);
                if (s.world.hasCollisionsIn(ann.box())) stuck[0]++;
                if (s.world.hasCollisionsIn(bob.box())) stuck[1]++;
            });
            check(one + " in a cave: Ann was in a wall for " + stuck[0] + " ticks, Bob for " + stuck[1], stuck[0] + stuck[1] == 0);
            clean(one + " in a cave");
        }
        s.clear();
        // right up, right down, from high up in the air, and all alone
        for (One one : mine()) for (int way = 0; way < 4; way++) {
            String where = List.of("looking up", "looking down", "high in the air", "all alone").get(way);
            put(ann, 0, 0, 0);
            put(bob, way == 3 ? 200 : 0.4, way == 3 ? 200 : 0.4, 180);
            ann.look(0, way == 0 ? -90 : way == 1 ? 90 : 10);
            if (way == 2) {
                ann.put(new Location(s.world, 0, 150, 0, 0, 10));
                bob.put(new Location(s.world, 0, 150, 4, 180, 0));
            }
            ticks(2, null);
            cast(one);
            over(420, k -> {
                if (bob.health < 8) bob.health = 20;
                if (ann.health < 8) ann.health = 20;
            });
            put(ann, 0, 0, 0);
            put(bob, 0, 5, 180);
            clean(one + ", " + where);
        }
        // nothing that flies goes through a wall, however thin (2.7.0)
        List<One> fly = List.of(one(Power.UMBRA, 1), one(Power.EMBER, 1), one(Power.GLACIER, 1), one(Power.GEODE, 1), one(Power.TENGU, 2), one(Power.ODINSON, 1), one(Power.VOLT, 1), one(Power.TORRENT, 1),
                one(Power.ASHBORN, 1), one(Power.DRAKON, 1), one(Power.DJINN, 1), one(Power.NIGHTFALL, 1), one(Power.ALCHEMIST, 1), one(Power.ECHO, 1), one(Power.MIASMA, 2), one(Power.SERAPH, 1), one(Power.SERAPH, 3),
                one(Power.FENRIR, 1), one(Power.ALCHEMIST, 2), one(Power.ZEPHYR, 3));
        for (One one : mine()) {
            if (!fly.contains(one)) continue;
            int through = 0;
            for (int k = 0; k < 8; k++) {
                s.clear();
                for (int x = -14; x <= 14; x++) for (int y = 64; y < 72; y++) s.block(x, y, 4, Material.STONE);
                // from everywhere, so that the steps of the flight fall differently each time
                put(ann, 0.5, -k * 0.17, 0);
                put(bob, 0.5, 6.6 + one.spec().radius(), 180);
                look(ann, bob);
                cast(one);
                over(200, null);
                if (hits(bob) > 0) through++;
                ticks(10, null);
            }
            s.clear();
            check(one + ": " + through + " of 8 went through a wall one block thick", through == 0);
            errors(one + " at a wall");
        }
        // nobody is dragged out of a place where another plugin keeps them safe (2.7.0)
        boolean[] safe = {true};
        s.listen(new Safe(safe));
        for (One one : mine()) {
            double[] moved = new double[2];
            boolean changed = false, quietNow = false;
            for (int round = 0; round < 2; round++) {
                safe[0] = round == 0;
                put(ann, 0, 0, 0);
                put(bob, 0.4, 4.5, 180);
                look(ann, bob);
                ticks(3, null);
                forget();
                Location was = bob.at();
                cast(one);
                double[] far = {0};
                boolean[] odd = {false, false};
                over(200, k -> {
                    if (bob.health < 8) bob.health = 20;
                    look(ann, bob);
                    far[0] = Math.max(far[0], bob.at().distance(was));
                    odd[0] |= bob.changed();
                    odd[1] |= silenced(bob);
                });
                moved[round] = far[0];
                if (round == 0) {
                    changed = odd[0];
                    quietNow = odd[1];
                    check(one + " doesn't hurt Bob where he is safe: " + hits(bob), hits(bob) == 0 && bob.health == 20);
                }
                over(420, null);
                ticks(20, null);
            }
            check(one + " moves somebody who is safe there by " + Math.round(moved[0] * 10) / 10.0 + " blocks (not safe: " + Math.round(moved[1] * 10) / 10.0 + ")", moved[0] < 1.3);
            check(one + " does nothing else to him there: " + changed + " " + quietNow, !changed && !quietNow);
            errors(one + " at a safe place");
        }
        // and nobody's animals are dragged out of their claim (2.10.1)
        safe[0] = true;
        put(bob, 300, 300, 0);
        for (One one : mine()) {
            Thing cow = s.mob(0.4, 4.5);
            put(ann, 0, 0, 0);
            ann.look(0, 12);
            forget();
            ticks(3, null);
            Location was = cow.at();
            double[] far = {0};
            cast(one);
            over(460, k -> far[0] = Math.max(far[0], cow.at().distance(was)));
            check(one + " moves an animal that is safe there by " + Math.round(far[0] * 10) / 10.0 + " blocks, and hurts it: " + cow.health, far[0] < 1.3 && cow.health == 20);
            s.things.remove(cow);
            ticks(20, null);
            errors(one + " at a safe animal");
        }
        safe[0] = false;
    }

    /** Bob swims in a deep lake, and Ann stands on the shore: whatever she does happens on the water and not on its bottom (2.10.1). */
    private static void lake() {
        for (One one : mine()) {
            boolean hurt = false;
            for (double far : new double[]{5, 2.4, 9, 13, 1.7}) {
                for (int x = -16; x <= 16; x++) for (int z = 1; z <= 30; z++) for (int y = 54; y < 64; y++) s.block(x, y, z, Material.WATER);
                put(ann, 0, 0, 0);
                Location swims = new Location(s.world, 0, 62.5, far, 180, 0);
                bob.put(swims);
                bob.v.zero();
                look(ann, bob);
                ticks(2, null);
                cast(one);
                over(460, k -> {
                    bob.put(swims);
                    bob.v.zero();
                    bob.floated = 0;
                    if (bob.health < 8) bob.health = 20;
                    look(ann, bob);
                });
                hurt |= hits(bob) > 0;
                s.clear();
                put(bob, 0, far, 180);
                put(ann, 0, 0, 0);
                ticks(30, null);
                ann.floated = bob.floated = 0;
                if (hurt) break;
            }
            // (an earthquake shakes whoever stands on the ground, and the fire is where Ann walks)
            check(one + " hits somebody who swims", hurt || one.toString().matches(".*(Earthquake|Trail of Fire)"));
            errors(one + " at a lake");
        }
        // what stands on the ground stands on the water, and under it for whoever dives there
        if (part > 0) return;
        for (int x = -16; x <= 16; x++) for (int z = 1; z <= 30; z++) for (int y = 54; y < 64; y++) s.block(x, y, z, Material.WATER);
        for (boolean dives : new boolean[]{false, true}) {
            ann.put(new Location(s.world, 0, dives ? 56 : 64, dives ? 8 : 0, 0, dives ? 30 : 12));
            away(bob);
            Set<Thing> had = new HashSet<>(s.things);
            cast(one(Power.EMBER, 3));
            s.ticks(20);
            double low = s.things.stream().filter(t -> !had.contains(t) && t.entity instanceof org.bukkit.entity.ItemDisplay).mapToDouble(t -> t.y).min().orElse(-1);
            check("a volcano " + (dives ? "at the bottom of the lake, for somebody who dives: " : "on the lake: ") + low, dives ? low > 53 && low < 56 : low > 63 && low < 65);
            plugin.engine().stop();
            s.ticks(40);
        }
        s.clear();
        errors("a volcano in a lake");
    }

    /** Something goes wrong in the middle of a cast: whatever it had begun already is gone, and nobody stays unseen or invulnerable (2.10.1). */
    private static void refused() {
        for (One one : mine()) for (int after : new int[]{1, 3, 9}) {
            put(ann, 0, 0, 0);
            put(bob, 0, 5, 180);
            look(ann, bob);
            ticks(2, null);
            s.refuses = after;
            cast(one);
            ticks(3, null);
            over(460, null);
            s.refuses = 0;
            s.errors.removeIf(ex -> String.valueOf(ex.getMessage()).contains("the world refuses"));
            put(ann, 0, 0, 0);
            put(bob, 0, 5, 180);
            clean(one + " when thing number " + after + " can't be there");
        }
    }

    /** Nobody is silenced anymore, and nobody knows whom another plugin protects (both go by the clock, and here time flies). */
    private static void forget() {
        try {
            ((Map<?, ?>) Fake.get(pm, "silencedUntil")).clear();
            ((Map<?, ?>) Fake.get(plugin.combat(), "safe")).clear();
            ((Map<?, ?>) Fake.get(plugin.combat(), "open")).clear();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Another plugin that protects Bob. */
    public static final class Safe implements Listener {
        private final boolean[] on;

        Safe(boolean[] on) { this.on = on; }

        @EventHandler
        public void onHit(EntityDamageByEntityEvent e) {
            if (on[0] && !(e.getEntity() instanceof Player p && !p.getName().equals("Bob"))) e.setCancelled(true);
        }
    }
}
