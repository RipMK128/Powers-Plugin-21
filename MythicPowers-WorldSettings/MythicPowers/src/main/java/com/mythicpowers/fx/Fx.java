package com.mythicpowers.fx;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Geometry for light effects: rings, spheres, helixes, stars, jagged lightning, spirals.
 *
 * In "custom" mode (the default) every point is a custom glowing mote of light (see Displays.mote),
 * so there are NO Minecraft particles at all. A per-tick budget keeps big fights from lagging.
 * 2.8.0: with real light (Displays.real) rings, stars, spheres, lines and lightning are one picture each instead of many motes.
 * "vanilla" mode draws the same shapes with coloured dust particles instead (lighter on old PCs).
 */
public final class Fx {

    private Fx() {}

    private static Displays sink;
    private static boolean custom = true;
    private static int budget = 250;
    private static int detail = 2;
    private static int usedTick = -1;
    private static int used = 0;
    /** Displays.load(): 1 = the server is busy (half the motes), 2 = overloaded (a quarter). */
    private static int load = 0;

    public static void load(int level) {
        load = Math.max(0, Math.min(2, level));
    }

    public static void init(Displays displays) {
        sink = displays;
    }

    /**
     * @param customMode true = custom light motes, false = coloured dust particles
     * @param perTick    max custom motes spawned per tick (whole server)
     * @param skip       draw every Nth point of a shape in custom mode (1 = all points)
     */
    public static void configure(boolean customMode, int perTick, int skip) {
        custom = customMode;
        budget = Math.max(10, perTick);
        detail = Math.max(1, Math.min(6, skip));
    }

    private static boolean customOn() {
        return custom && sink != null;
    }

    /** True if whole shapes are drawn as pictures (2.8.0). */
    private static boolean pictures() {
        return customOn() && sink.real();
    }

    private static boolean take() {
        int now = Bukkit.getCurrentTick();
        if (now != usedTick) {
            usedTick = now;
            used = 0;
        }
        if (used >= Math.max(1, budget >> load)) return false;
        used++;
        return true;
    }

    public static Vector up() { return new Vector(0, 1, 0); }

    private static float size(float s) { return Math.max(0.05f, Math.min(4f, s)); }

    /** One point of light. */
    private static void point(Location l, Color c, float size) {
        if (customOn()) {
            if (take()) sink.mote(l, c, size);
            return;
        }
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size(size)));
    }

    private static boolean skipPoint(int i) {
        return customOn() && i % detail != 0;
    }

    public static void dust(Location l, Color c, float size) {
        point(l, c, size);
    }

    public static void dust(Location l, Color c, float size, int count, double spread) {
        if (customOn()) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            int n = Math.max(1, Math.min(4, (count + 1) / 2));
            for (int i = 0; i < n; i++) {
                point(spread <= 0 ? l : l.clone().add(r.nextDouble(-spread, spread), r.nextDouble(-spread, spread), r.nextDouble(-spread, spread)), c, size);
            }
            return;
        }
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(Particle.DUST, l, count, spread, spread, spread, 0, new Particle.DustOptions(c, size(size)));
    }

    /** Light that is half one colour, half another. */
    public static void fade(Location l, Color from, Color to, float size, int count, double spread) {
        if (customOn()) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            int n = Math.max(1, Math.min(4, (count + 1) / 2));
            for (int i = 0; i < n; i++) {
                point(spread <= 0 ? l : l.clone().add(r.nextDouble(-spread, spread), r.nextDouble(-spread, spread), r.nextDouble(-spread, spread)),
                        i % 2 == 0 ? from : to, size);
            }
            return;
        }
        World w = l.getWorld();
        if (w == null) return;
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, l, count, spread, spread, spread, 0,
                new Particle.DustTransition(from, to, size(size)));
    }

    /** Two unit vectors perpendicular to the normal (and to each other). */
    public static Vector[] basis(Vector normal) {
        Vector n = normal.clone();
        if (n.lengthSquared() < 1e-6) n = up();
        n.normalize();
        Vector ref = Math.abs(n.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = n.getCrossProduct(ref).normalize();
        Vector v = n.getCrossProduct(u).normalize();
        return new Vector[]{u, v};
    }

    public static Location around(Location c, Vector[] b, double angle, double r) {
        return c.clone()
                .add(b[0].clone().multiply(Math.cos(angle) * r))
                .add(b[1].clone().multiply(Math.sin(angle) * r));
    }

    public static void ring(Location center, Vector normal, double r, int points, double phase, Color col, float size) {
        if (pictures()) {
            // (a ring of a few points is one that turns: arcs show that)
            if (take()) sink.ring(center, normal, r, points <= 12 || r < 0.8, phase, col, size);
            return;
        }
        Vector[] b = basis(normal);
        for (int i = 0; i < points; i++) {
            if (skipPoint(i)) continue;
            double a = phase + i * Math.PI * 2 / points;
            point(around(center, b, a, r), col, size);
        }
    }

    /** Evenly spread points over a sphere (fibonacci lattice). */
    public static void sphere(Location c, double r, int points, Color col, float size) {
        if (pictures()) {
            if (take()) sink.shell(c, r, col, size);
            return;
        }
        for (int i = 0; i < points; i++) {
            if (customOn() && i % (detail * 2) != 0) continue;
            double y = 1 - (i / (double) Math.max(1, points - 1)) * 2;
            double rad = Math.sqrt(Math.max(0, 1 - y * y));
            double theta = i * 2.399963;
            point(c.clone().add(Math.cos(theta) * rad * r, y * r, Math.sin(theta) * rad * r), col, size);
        }
    }

    public static void line(Location a, Location b, double step, Color col, float size) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 1e-4) return;
        if (pictures()) {
            if (take()) sink.ray(a, d, len, col, size);
            return;
        }
        d.multiply(1.0 / len);
        double st = customOn() ? step * (1 + detail) : step;
        for (double s = 0; s <= len; s += st) {
            point(a.clone().add(d.clone().multiply(s)), col, size);
        }
    }

    public static void helix(Location start, Vector dir, double length, double r, double turns, double phase,
                             Color col, float size) {
        Vector[] b = basis(dir);
        Vector d = dir.clone().normalize();
        int pts = Math.max(8, (int) (length * 6));
        for (int i = 0; i <= pts; i++) {
            if (skipPoint(i)) continue;
            double s = i / (double) pts;
            double a = phase + s * turns * Math.PI * 2;
            Location p = start.clone().add(d.clone().multiply(s * length));
            point(around(p, b, a, r), col, size);
        }
    }

    /** Jagged lightning bolt. */
    public static void bolt(Location a, Location b, Color col, float size, double jag) {
        if (pictures()) {
            if (take()) sink.lightning(a, b, col, size, jag);
            return;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        int segs = Math.max(3, (int) (len / 1.2));
        Location prev = a.clone();
        for (int i = 1; i <= segs; i++) {
            Location next;
            if (i == segs) next = b.clone();
            else next = a.clone().add(d.clone().multiply(i / (double) segs))
                    .add(r.nextDouble(-jag, jag), r.nextDouble(-jag, jag), r.nextDouble(-jag, jag));
            line(prev, next, 0.22, col, size);
            prev = next;
        }
    }

    /** Star polygon (pentagram, heptagram...). */
    public static void star(Location c, Vector normal, double r, int points, double rotation, Color col, float size) {
        if (pictures()) {
            if (take()) sink.star(c, normal, r, points, rotation, col);
            return;
        }
        Vector[] b = basis(normal);
        int skip = Math.max(2, (points - 1) / 2);
        for (int i = 0; i < points; i++) {
            Location p1 = around(c, b, rotation + i * Math.PI * 2 / points, r);
            Location p2 = around(c, b, rotation + ((i + skip) % points) * Math.PI * 2 / points, r);
            line(p1, p2, 0.3, col, size);
        }
    }

    /** Rising double spiral. */
    public static void column(Location base, double height, double r, double phase, Color a, Color b, float size) {
        int pts = Math.max(10, (int) (height * 8));
        for (int i = 0; i <= pts; i++) {
            if (skipPoint(i)) continue;
            double s = i / (double) pts;
            double ang = phase + s * Math.PI * 4;
            double y = s * height;
            point(base.clone().add(Math.cos(ang) * r, y, Math.sin(ang) * r), a, size);
            point(base.clone().add(Math.cos(ang + Math.PI) * r, y, Math.sin(ang + Math.PI) * r), b, size);
        }
    }

    /** Animated ring that grows outward over a few ticks. */
    public static void expandingRing(Plugin plugin, Location center, double maxR, int ticks, Color a, Color b) {
        if (pictures()) {
            if (take()) sink.rings(center, maxR, ticks, a, b);
            return;
        }
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double r = maxR * t / (double) ticks;
                int pts = Math.max(12, (int) (r * 7));
                ring(center, up(), r, pts, t * 0.2, a, 1.6f);
                ring(center.clone().add(0, 0.15, 0), up(), r * 0.92, pts, -t * 0.2, b, 1.0f);
                if (t >= ticks) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }
}
