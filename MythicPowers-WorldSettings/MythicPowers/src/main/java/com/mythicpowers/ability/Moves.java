package com.mythicpowers.ability;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.combat.Combat;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.Heads.Thing;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Trident;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * What the ninety abilities are made with (2.10.0): the time one goes on (Act), the 3D things out of the pack (Prop), and ways to aim, to
 * push, hold, catch and lift somebody, and to fly. The abilities themselves are in Dark, Sky, Beasts, Earth and Arcane, and AbilityEngine
 * knows which one a power has where.
 * <p>
 * Nothing here changes the world: no blocks are placed or broken, and every thing and every light is gone when its ability is over.
 */
abstract class Moves {

    static final double TAU = Math.PI * 2;

    final MythicPowers plugin;
    final AbilityEngine engine;

    Moves(AbilityEngine engine) {
        this.engine = engine;
        this.plugin = engine.plugin();
    }

    /** Uses the ability of this cast. False: it didn't work, and costs nothing. */
    abstract boolean cast(Cast c);

    final Displays d() { return plugin.displays(); }

    static ThreadLocalRandom rnd() { return ThreadLocalRandom.current(); }

    /** Somewhere between -by and by. */
    static double some(double by) { return by <= 0 ? 0 : ThreadLocalRandom.current().nextDouble(-by, by); }

    // =====================================================================================
    //                                      THE CLOCK
    // =====================================================================================

    /** What an ability does in every tick of its time, from 1 on. */
    interface Step {
        void at(int tick);
    }

    /**
     * The time an ability goes on. It has everything the ability made, and when it is over all of that is gone, or back the way it was: its
     * time is up, its caster left (or died, if it is about them), MythicPowers was turned off, or something in it went wrong.
     */
    final class Act extends BukkitRunnable {
        final Cast c;
        private final World world;
        private final List<Prop> things = new ArrayList<>();
        private final List<Display> lights = new ArrayList<>();
        private final List<Runnable> last = new ArrayList<>();
        private final Map<UUID, Integer> hits = new HashMap<>();
        private final List<Bit> bits = new ArrayList<>();
        private boolean self;
        private boolean hides;
        private boolean safe;
        private boolean over;
        private int ticks;
        private int tick;
        private Step step;

        Act(Cast c) {
            this.c = c;
            this.world = c.player().getWorld();
        }

        /** It is about the caster themselves: it ends when they die or go to another world. */
        Act self() {
            self = true;
            return this;
        }

        /** Once at the end, however it comes. */
        Act last(Runnable r) {
            last.add(r);
            return this;
        }

        /** Starts: step is called in each of the next `ticks` ticks. */
        Act go(int ticks, Step step) {
            this.ticks = Math.max(1, ticks);
            this.step = step;
            engine.begins(this);
            runTaskTimer(plugin, 1L, 1L);
            // (only now that nothing can keep it from ending: nobody may stay unseen)
            if (hides) {
                Player p = c.player();
                boolean out = safe;
                plugin.combat().vanish(p, out);
                last(() -> plugin.combat().appear(p, out));
            }
            return this;
        }

        @Override
        public void run() {
            Player p = c.player();
            tick++;
            if (Bukkit.getPlayer(p.getUniqueId()) == null || self && (p.isDead() || p.getWorld() != world) || !plugin.powers().worldEnabled(world)) {
                end();
                return;
            }
            try {
                step.at(tick);
                bits.removeIf(b -> !b.flies());
            } catch (RuntimeException | LinkageError ex) {
                plugin.getLogger().log(Level.WARNING, "Something went wrong in " + c.spec().name(), ex);
                end();
                d().undo();
                return;
            }
            if (tick >= ticks) end();
        }

        /** It is over now. */
        void end() {
            if (over) return;
            over = true;
            engine.ends(this);
            if (step != null) cancel();
            for (Runnable r : last) {
                try {
                    r.run();
                } catch (RuntimeException | LinkageError ex) {
                    plugin.getLogger().log(Level.WARNING, "Something went wrong at the end of " + c.spec().name(), ex);
                }
            }
            for (Prop thing : things) thing.gone(4);
            d().over(lights, 5);
        }

        boolean over() { return over; }

        /** Counts what somebody gets out of this ability: the number of this hit, or 0 if they have had `most` already. */
        int count(LivingEntity e, int most) {
            int n = hits.getOrDefault(e.getUniqueId(), 0) + 1;
            if (n > most) return 0;
            hits.put(e.getUniqueId(), n);
            return n;
        }

        Color color() { return c.theme().primary(); }

        /** A thing out of the pack, size blocks big, right there. */
        Prop thing(Thing what, Location at, double size) {
            Prop p = new Prop(what, at, (float) size, new Quaternionf(), color());
            things.add(p);
            return p;
        }

        /** The same, turned like this from the start. */
        Prop thing(Thing what, Location at, double size, Quaternionf turn) {
            Prop p = new Prop(what, at, (float) size, turn, color());
            things.add(p);
            return p;
        }

        /** A thing that stands on its place: the bottom of its grid is there. */
        Prop standing(Thing what, Location at, double size, Quaternionf turn) {
            return thing(what, at, size, turn).hold(0, -0.5f, 0);
        }

        /**
         * A piece of something that flies out of a place, turns over and over, falls, lies there for a moment and shrinks away.
         * @param heavy how much faster it falls in every tick
         */
        void fling(Thing what, Location from, double size, Vector v, double heavy, int ticks) {
            bits.add(new Bit(thing(what, from, size, yaw(rnd().nextDouble(TAU)).rotateX((float) some(2))), from.clone(), v.clone(), heavy, ticks));
        }

        /** Only the caster sees this light. */
        <T extends Display> T mine(T light) {
            if (light == null) return null;
            light.setVisibleByDefault(false);
            c.player().showEntity(plugin, light);
            return light;
        }

        /** Everybody sees this but the caster: it would be right before their eyes. */
        <T extends Display> T theirs(T light) {
            if (light != null) c.player().hideEntity(plugin, light);
            return light;
        }

        /** Light that this ability keeps until its end. */
        <T extends Display> T keep(T light) {
            if (light != null) lights.add(light);
            return light;
        }

        <T extends Display> List<T> keep(List<T> light) {
            lights.addAll(light);
            return light;
        }

        /** A beam of light that this ability aims anew all the time. */
        Ray ray(Location at, Color color, int alpha) {
            return new Ray(this, at, color, alpha);
        }

        /** A flame (or whatever else grows for this power) that stands on its place and can be moved, or null with flat effects. */
        TextDisplay flame(Location at, LightFont.Pic pic, Color color, float wide, float tall) {
            TextDisplay f = d().sign(up(at, tall / 2), pic, color, 235, Displays.pictureTf(new Quaternionf(), wide, tall, 2), Display.Billboard.VERTICAL, 0);
            if (f != null) f.setTeleportDuration(2);
            return keep(f);
        }

        /** Nobody sees the caster from its beginning to its end. safe: and nothing can hurt them. */
        Act hide(boolean safe) {
            hides = true;
            this.safe = safe;
            return this;
        }
    }

    final Act act(Cast c) {
        Act a = new Act(c);
        engine.made(a);
        return a;
    }

    /** Once, in so many ticks, unless the caster has left by then. */
    final void later(Cast c, int ticks, Runnable what) {
        act(c).go(ticks, k -> {
            if (k >= ticks) what.run();
        });
    }

    // =====================================================================================
    //                                       THINGS
    // =====================================================================================

    /** One of the 3D things out of the pack, somewhere in the world. */
    final class Prop {
        final ItemDisplay d;
        private final int born = Bukkit.getCurrentTick();
        private final Vector3f hold = new Vector3f();
        private final Vector3f scale;
        private Quaternionf turn;

        private Prop(Thing what, Location at, float size, Quaternionf turn, Color color) {
            this.scale = new Vector3f(Math.max(0.01f, size));
            this.turn = new Quaternionf(turn);
            this.d = d().thing(at, what, color, shape());
        }

        private Transformation shape() {
            Vector3f to = turn.transform(new Vector3f(hold).mul(scale).negate());
            return new Transformation(to, new Quaternionf(turn), new Vector3f(scale), new Quaternionf());
        }

        /** Which point of it is at its place, and what it turns around: 0 0 0 is its middle, 0 -0.5 0 the bottom of its grid. */
        Prop hold(float x, float y, float z) {
            hold.set(x, y, z);
            d.setTransformation(shape());
            return this;
        }

        /** It goes there, in so many ticks. */
        Prop to(Location at, int ticks) {
            if (!d.isValid()) return this;
            d.setTeleportDuration(Math.max(0, Math.min(59, ticks)));
            Location l = at.clone();
            l.setYaw(0f);
            l.setPitch(0f);
            d.teleport(l);
            return this;
        }

        /** It turns like this and gets this size, in so many ticks. */
        Prop pose(Quaternionf turn, double size, int ticks) {
            this.turn = new Quaternionf(turn);
            return stretch(size, size, size, ticks);
        }

        Prop turn(Quaternionf turn, int ticks) {
            this.turn = new Quaternionf(turn);
            return shape(ticks);
        }

        Prop size(double size, int ticks) { return stretch(size, size, size, ticks); }

        /** Another size in every direction of its own. */
        Prop stretch(double x, double y, double z, int ticks) {
            scale.set((float) Math.max(0.01, x), (float) Math.max(0.01, y), (float) Math.max(0.01, z));
            return shape(ticks);
        }

        /** It grows out of nothing to the size it has. */
        Prop grow(int ticks) {
            Transformation full = shape();
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(turn), new Vector3f(0.01f), new Quaternionf()));
            d().animate(d, full, ticks, 1);
            return this;
        }

        private Prop shape(int ticks) {
            if (!d.isValid()) return this;
            Transformation to = shape();
            // (what was only just made has no shape in anybody's game yet that it could come from)
            if (Bukkit.getCurrentTick() == born) {
                d().animate(d, to, ticks, 1);
                return this;
            }
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(Math.max(0, ticks));
            d.setTransformation(to);
            return this;
        }

        /** Somebody doesn't see it: it would be right before their eyes. */
        Prop notFor(Player p) {
            p.hideEntity(plugin, d);
            return this;
        }

        Location at() { return d.getLocation(); }

        double size() { return scale.y; }

        /** It shrinks away. */
        void gone(int ticks) {
            if (!d.isValid()) return;
            d().animate(d, new Transformation(new Vector3f(), new Quaternionf(turn), new Vector3f(0.01f), new Quaternionf()), ticks, 1);
            d().until(d, ticks + 2);
        }

        /** It is gone at once (it broke, or burst). */
        void burst() {
            d().remove(d);
        }
    }

    /** A piece of something that flies through the air (Act.fling). */
    private final class Bit {
        private final Prop what;
        private final Location at;
        private final Vector v;
        private final double heavy;
        private final int life;
        private final Vector3f axis = new Vector3f((float) some(1), (float) some(1), (float) some(1) + 0.01f).normalize();
        private final float spin = 0.35f + 0.5f * rnd().nextFloat();
        private final Quaternionf turned;
        private int age;
        private boolean lies;

        private Bit(Prop what, Location at, Vector v, double heavy, int life) {
            this.what = what;
            this.at = at;
            this.v = v;
            this.heavy = heavy;
            this.life = life;
            this.turned = new Quaternionf(what.turn);
        }

        /** @return false when it is gone */
        private boolean flies() {
            if (++age >= life) {
                what.gone(5);
                return false;
            }
            if (lies || age % 2 != 1) return true;
            for (int i = 0; i < 2 && !lies; i++) {
                Location next = at.clone().add(v), wall = wall(at, next);
                v.setY(v.getY() - heavy).multiply(0.985);
                Location to = wall != null ? wall : next;
                at.setX(to.getX());
                at.setY(to.getY());
                at.setZ(to.getZ());
                lies = wall != null;
            }
            what.to(at, 2).turn(new Quaternionf(turned).rotateAxis(spin * age, axis), 2);
            return true;
        }
    }

    /** A picture that faces whoever looks, like a corona: it opens in `come` ticks and stays until its ability is over. Null with flat effects. */
    final TextDisplay face(Act a, Location at, LightFont.Pic pic, Color color, int opacity, double size, int come) {
        TextDisplay d = a.keep(d().sign(at, pic, color, 40, Displays.faceTf(0f, (float) size * 0.1f), Display.Billboard.CENTER, 0));
        face(d, 0, size, opacity, come);
        return d;
    }

    /** It turns like a wheel to this angle, and gets this size, in so many ticks. */
    final void face(TextDisplay d, double turn, double size, int opacity, int ticks) {
        if (d != null && d.isValid()) d().fade(d, Displays.faceTf((float) turn, (float) size), opacity, Math.max(1, ticks), 1);
    }

    /** Light that is somewhere else now, in so many ticks. */
    static void shift(Display d, Location to, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setTeleportDuration(ticks);
        d.teleport(to);
    }

    static void shift(List<? extends Display> all, Location to, int ticks) { for (Display d : all) shift(d, to, ticks); }

    /** A beam of light from one place to another. */
    final class Ray {
        private final List<TextDisplay> panels = new ArrayList<>(4);

        private Ray(Act a, Location at, Color color, int alpha) {
            for (int i = 0; i < 4; i++) {
                TextDisplay q = d().light(at, LightFont.Pic.RAY, color, alpha, Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), Display.Billboard.FIXED, 0);
                panels.add(a.keep(q));
            }
        }

        /** It goes from here so far in this direction, in so many ticks. */
        void aim(Location from, Vector dir, double length, double width, int ticks) {
            Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
            if (d.lengthSquared() < 1e-6f) return;
            d.normalize();
            float len = (float) Math.max(0.1, length);
            Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d);
            Vector3f mid = new Vector3f(d).mul(len / 2f);
            Location at = from.clone();
            at.setYaw(0f);
            at.setPitch(0f);
            for (int i = 0; i < panels.size(); i++) {
                TextDisplay q = panels.get(i);
                if (!q.isValid()) continue;
                q.setTeleportDuration(Math.max(1, ticks));
                q.teleport(at);
                q.setInterpolationDelay(0);
                q.setInterpolationDuration(Math.max(1, ticks));
                q.setTransformation(Displays.quadTf(new Quaternionf(base).rotateY(i * 1.5708f), (float) width, len, mid));
            }
        }

        /** Somebody doesn't see it: it would be right before their eyes. */
        Ray notFor(Player p) {
            for (TextDisplay q : panels) p.hideEntity(plugin, q);
            return this;
        }

        void between(Location a, Location b, double width, int ticks) {
            aim(a, b.toVector().subtract(a.toVector()), a.distance(b), width, ticks);
        }
    }

    // ------------------------------------------------------------------ how a thing is turned

    /** Turned around its upright axis, so that its front looks this way. */
    static Quaternionf yaw(Vector dir) { return new Quaternionf().rotationY((float) Math.atan2(dir.getX(), dir.getZ())); }

    static Quaternionf yaw(double angle) { return new Quaternionf().rotationY((float) angle); }

    /** Its front looks this way, up and down too. */
    static Quaternionf along(Vector dir) {
        double flat = Math.hypot(dir.getX(), dir.getZ());
        return new Quaternionf().rotationYXZ((float) Math.atan2(dir.getX(), dir.getZ()), (float) Math.atan2(-dir.getY(), flat), 0f);
    }

    /** Its own right side (x) points this way, and its top (y) that way, as far as both are possible. */
    static Quaternionf axes(Vector x, Vector y) {
        Vector3f a = new Vector3f((float) x.getX(), (float) x.getY(), (float) x.getZ()).normalize(), b = new Vector3f((float) y.getX(), (float) y.getY(), (float) y.getZ());
        Vector3f c = new Vector3f(a).cross(b);
        if (c.lengthSquared() < 1e-6f) c.set(0, 0, 1);
        c.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(a, new Vector3f(c).cross(a), c));
    }

    /** The angle (around the upright axis) that a direction has for yaw. */
    static double angle(Vector dir) { return Math.atan2(dir.getX(), dir.getZ()); }

    // =====================================================================================
    //                                       PLACES
    // =====================================================================================

    /** A place on a flat circle around another one. Angle 0 is east (x), a quarter further south (z). */
    static Location round(Location mid, double r, double angle) { return mid.clone().add(Math.cos(angle) * r, 0, Math.sin(angle) * r); }

    static Location up(Location l, double by) { return l.clone().add(0, by, 0); }

    /** The way somebody looks, without up and down. */
    static Vector flat(Location l) {
        Vector v = l.getDirection().setY(0);
        return v.lengthSquared() < 1e-4 ? new Vector(0, 0, 1) : v.normalize();
    }

    /** From one place to another: a direction of length 1 (up if both are the same). */
    static Vector way(Location from, Location to) {
        Vector v = to.toVector().subtract(from.toVector());
        return v.lengthSquared() < 1e-6 ? Fx.up() : v.normalize();
    }

    /** To the right of this direction. */
    static Vector right(Vector dir) {
        Vector v = new Vector(-dir.getZ(), 0, dir.getX());
        return v.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : v.normalize();
    }

    /** Away from a place, flat (somewhere if they are right on it). */
    static Vector away(Location from, LivingEntity e) {
        Vector v = e.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 1e-4) {
            double a = rnd().nextDouble(TAU);
            return new Vector(Math.cos(a), 0, Math.sin(a));
        }
        return v.normalize();
    }

    static double flatDistance(Location a, Location b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    /** How far a point is from the line between two others. */
    static double fromLine(Vector p, Vector a, Vector b) {
        Vector ab = b.clone().subtract(a);
        double len2 = ab.lengthSquared();
        if (len2 < 1e-9) return p.distance(a);
        double t = Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / len2));
        return p.distance(a.clone().add(ab.multiply(t)));
    }

    /** What the caster looks at: a wall, an enemy, or the end of the ability's reach. */
    final Location look(Cast c, double range) {
        Player p = c.player();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        // (from above, the surface of the water is the end, not the bottom of the lake)
        FluidCollisionMode water = eye.getBlock().isLiquid() ? FluidCollisionMode.NEVER : FluidCollisionMode.ALWAYS;
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, Math.max(0.5, range), water, true, 0.4, e -> plugin.combat().canHit(p, e));
        if (r == null) return eye.clone().add(dir.multiply(range));
        Location at = r.getHitPosition().toLocation(p.getWorld());
        return r.getHitBlock() != null && r.getHitBlock().isLiquid() ? up(at, 0.2) : at;
    }

    /** The ground where the caster looks. */
    final Location spot(Cast c) { return ground(look(c, c.spec().range()), 12); }

    /**
     * The ground under a place (or the place itself, if there is none so close). 2.7.0: right onto what is there, a slab, a carpet or snow
     * too.
     */
    static Location ground(Location l, int maxDown) {
        Location x = l.clone();
        x.setYaw(0f);
        x.setPitch(0f);
        for (int i = 0; i < 3 && !x.getBlock().isPassable(); i++) x.add(0, 1, 0);
        // (whoever swims has their head over the water, whoever dives hasn't)
        boolean dives = x.getBlock().isLiquid();
        for (int i = 1; i <= 2 && dives; i++) if (!up(x, i).getBlock().isLiquid()) {
            x.add(0, i, 0);
            dives = false;
        }
        for (int i = 0; i < maxDown; i++) {
            Block below = x.clone().add(0, -0.05, 0).getBlock();
            if (!dives && below.isLiquid()) {
                x.setY(below.getY() + 0.9);
                return x;
            }
            if (!below.isPassable()) {
                double top = below.getBoundingBox().getMaxY();
                x.setY(top > below.getY() && top < below.getY() + 1.0 ? top : below.getY() + 1.0);
                // (one layer of snow is no obstacle, so it isn't the ground)
                Block at = x.getBlock();
                if (at.getType() == Material.SNOW && at.getY() == x.getY()) x.add(0, 0.125, 0);
                return x;
            }
            x.add(0, -1, 0);
        }
        Location same = l.clone();
        same.setYaw(0f);
        same.setPitch(0f);
        return same;
    }

    /** The ground at this place, if it is at most three blocks higher or lower: for what runs over the ground. */
    static Location step(Location at) { return ground(up(at, 1.2), 4); }

    /** Where something that flies from one place to the next hits a wall (a hair in front of it), or null. */
    static Location wall(Location from, Location to) {
        RayTraceResult hit = wallHit(from, to);
        if (hit == null) return null;
        Vector way = to.toVector().subtract(from.toVector());
        Vector at = hit.getHitPosition().subtract(way.multiply(Math.min(1, 0.05 / way.length())));
        return new Location(from.getWorld(), at.getX(), at.getY(), at.getZ());
    }

    static RayTraceResult wallHit(Location from, Location to) {
        Vector way = to.toVector().subtract(from.toVector());
        double length = way.length();
        return length < 1e-6 ? null : from.getWorld().rayTraceBlocks(from, way, length, FluidCollisionMode.NEVER, true);
    }

    /** Steps away from a wall that a player would stand in with one shoulder. */
    private static final double[][] ASIDE = {{0, 0}, {0.3, 0}, {-0.3, 0}, {0, 0.3}, {0, -0.3}};

    /** A place for somebody's feet at this spot or a little above it, with room for all of them, or null. */
    static Location room(LivingEntity e, Location feet) {
        for (double[] aside : ASIDE) {
            for (double up = 0; up <= 1.01; up += 0.25) {
                Location test = feet.clone().add(aside[0], up, aside[1]);
                if (fits(e, test, 1)) return test;
            }
        }
        return null;
    }

    /** True if nothing solid is where they would stand, if they were this many times as big. */
    static boolean fits(LivingEntity e, Location feet, double big) {
        double half = e.getWidth() / 2 * big - 0.001, tall = Math.max(e.getHeight(), e instanceof Player ? 3 * e.getWidth() : 0) * big - 0.001;
        return feet.getWorld() != null && !feet.getWorld().hasCollisionsIn(new BoundingBox(feet.getX() - half, feet.getY() + 0.001, feet.getZ() - half,
                feet.getX() + half, feet.getY() + tall, feet.getZ() + half));
    }

    /** How far somebody can go this way from a place before there is no room for them (at most `far`), and stand there. Null: nowhere. */
    static Location reach(LivingEntity e, Location feet, Vector dir, double far) {
        Vector n = dir.clone().normalize();
        Location middle = up(feet, Math.min(1, e.getHeight() / 2));
        RayTraceResult hit = wallHit(middle, middle.clone().add(n.clone().multiply(far)));
        double max = hit == null ? far : Math.max(0, hit.getHitPosition().distance(middle.toVector()) - 0.6);
        for (double at = max; at >= 0.9; at -= 0.5) {
            Location there = room(e, feet.clone().add(n.clone().multiply(at)));
            if (there != null) return there;
        }
        return null;
    }

    // =====================================================================================
    //                                       PEOPLE
    // =====================================================================================

    static Location middle(LivingEntity e) { return Combat.center(e); }

    static boolean there(LivingEntity e) { return e != null && e.isValid() && !e.isDead(); }

    /** The enemy the caster looks at, or the one closest to where they look. Null: nobody is there. */
    final LivingEntity aimed(Cast c, double range) {
        Player p = c.player();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceEntities(eye, dir, range, 1.0, e -> plugin.combat().canHit(p, e));
        if (r != null && r.getHitEntity() instanceof LivingEntity le) {
            RayTraceResult b = p.getWorld().rayTraceBlocks(eye, dir, eye.distance(middle(le)), FluidCollisionMode.NEVER, true);
            if (b == null) return le;
        }
        List<LivingEntity> cone = ahead(c, range, 0.94, 1);
        return cone.isEmpty() ? null : cone.get(0);
    }

    /** The closest enemies in front of the caster that they can see. wide: 1 = right where they look, 0.5 = 60 degrees to each side. */
    final List<LivingEntity> ahead(Cast c, double range, double wide, int most) {
        Player p = c.player();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : c.enemies(eye, range)) {
            Vector to = middle(e).toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 1e-4 || to.normalize().dot(dir) < wide || !p.hasLineOfSight(e)) continue;
            out.add(e);
        }
        return closest(out, eye, most);
    }

    /** The closest enemies around a place. */
    final List<LivingEntity> nearest(Cast c, Location at, double r, int most) { return closest(c.enemies(at, r), at, most); }

    private static List<LivingEntity> closest(List<LivingEntity> all, Location at, int most) {
        all.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(at)));
        return all.size() > most ? new ArrayList<>(all.subList(0, most)) : all;
    }

    /** The closest enemy around a place that this is true for, or null. */
    final LivingEntity nearest(Cast c, Location at, double r, Predicate<LivingEntity> only) {
        LivingEntity best = null;
        double least = Double.MAX_VALUE;
        for (LivingEntity e : c.enemies(at, r)) {
            double far = middle(e).distanceSquared(at);
            if (far < least && only.test(e)) {
                least = far;
                best = e;
            }
        }
        return best;
    }

    /** Enemies in an upright round tower (a circle on the ground, and what is above it), who don't have to be close to its middle. */
    final List<LivingEntity> tower(Cast c, Location mid, double r, double below, double above) {
        List<LivingEntity> out = c.enemies(up(mid, (above - below) / 2), Math.hypot(r, (above + below) / 2) + 1);
        out.removeIf(e -> {
            Location l = e.getLocation();
            return flatDistance(l, mid) > r + e.getWidth() / 2 || l.getY() > mid.getY() + above || l.getY() + e.getHeight() < mid.getY() - below;
        });
        return out;
    }

    /** Enemies along a line, at most this far from it. */
    final List<LivingEntity> line(Cast c, Location from, Location to, double wide) {
        Vector a = from.toVector(), b = to.toVector();
        List<LivingEntity> out = c.enemies(from.clone().add(to).multiply(0.5), a.distance(b) / 2 + wide + 2);
        out.removeIf(e -> fromLine(middle(e).toVector(), a, b) > wide + e.getWidth() / 2);
        return out;
    }

    // ------------------------------------------------------------------ pushing, pulling, holding

    /** Throws somebody this way, as hard as this cast may (Cast.grip). */
    static void push(Cast c, LivingEntity e, Vector v) {
        double g = c.grip(e);
        if (g <= 0) return;
        e.setVelocity(g >= 1 ? v : e.getVelocity().multiply(1 - g).add(v.clone().multiply(g)));
    }

    /** Pulls somebody a little further toward a place in every tick; they can still run against it. */
    static void pull(Cast c, LivingEntity e, Location to, double hard) {
        double g = c.grip(e);
        Vector v = to.toVector().subtract(middle(e).toVector());
        double far = v.length();
        if (g <= 0 || far < 0.8) return;
        e.setVelocity(e.getVelocity().multiply(0.8).add(v.multiply(hard * g / far)));
    }

    /** Takes somebody along: they are where this place is, in every tick anew. */
    final void carry(Cast c, LivingEntity e, Location to, double fast) {
        double g = c.grip(e);
        if (g <= 0) return;
        Vector v = to.toVector().subtract(e.getLocation().toVector()).multiply(0.45);
        if (v.lengthSquared() > fast * fast) v.normalize().multiply(fast);
        e.setVelocity(v.multiply(g));
        engine.soften(e);
    }

    /** Keeps somebody where this place is: they can't walk away from it (they still fall). */
    static void hold(Cast c, LivingEntity e, Location anchor) {
        double g = c.grip(e);
        if (g <= 0) return;
        Vector off = anchor.toVector().subtract(e.getLocation().toVector()).setY(0), v = e.getVelocity();
        if (off.lengthSquared() > 0.36) {
            // the further away, the harder the pull, but never so hard that it flings them
            Vector back = off.multiply(Math.min(0.35, 1.1 / off.length()));
            e.setVelocity(back.setY(Math.min(0.1, v.getY())));
        } else {
            e.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
        }
    }

    /** Nobody inside gets out: whoever comes close to the edge is pushed back in. */
    static void fence(Cast c, LivingEntity e, Location mid, double r) {
        Vector in = mid.toVector().subtract(e.getLocation().toVector()).setY(0);
        double far = in.length(), over = far - (r - 0.7), g = c.grip(e);
        if (over <= 0 || far < 1e-3 || g <= 0) return;
        e.setVelocity(in.multiply(Math.min(0.95, 0.22 + over * 0.5) * g / far).setY(Math.max(-0.5, Math.min(0.1, e.getVelocity().getY()))));
    }

    /**
     * Arrows and the like that come close to a place break (or burn) in the air, but not the caster's own. Whatever somebody may want back,
     * a trident or a pearl, bounces off instead. met: which ones have been seen to already.
     */
    final void ward(Cast c, Location mid, double r, Set<UUID> met, Sound sound) {
        for (Entity en : mid.getWorld().getNearbyEntities(mid, r + 1.2, r + 1.2, r + 1.2)) {
            if (!(en instanceof Projectile shot) || shot.getShooter() instanceof Player by && by.equals(c.player()) || met.contains(en.getUniqueId())) continue;
            Location at = en.getLocation();
            Vector v = shot.getVelocity(), n = at.toVector().subtract(mid.toVector());
            if (n.lengthSquared() > (r + 0.9) * (r + 0.9) || v.lengthSquared() < 0.03) continue;
            met.add(en.getUniqueId());
            if (en instanceof AbstractArrow && !(en instanceof Trident)) en.remove();
            else {
                if (n.lengthSquared() < 1e-4) n = v.clone().multiply(-1);
                n.normalize();
                double into = v.dot(n);
                if (into < 0) shot.setVelocity(v.subtract(n.multiply(2 * into)).multiply(0.8));
            }
            d().flash(at, c.theme().accent(), 1.4f, 6);
            d().burst(at, c.theme(), 5, 0.8, 7);
            c.sound(at, sound, 0.9f, 1.4f);
        }
    }

    /** Out of whatever they sit in: nobody is thrown or carried off together with a horse. */
    static void dismount(LivingEntity e) {
        if (e.isInsideVehicle()) e.leaveVehicle();
        if (e instanceof Player p && p.isGliding()) p.setGliding(false);
    }

    /** The caster flies this way, as long as somebody calls this in every tick. Their fall doesn't count, now and when they land. */
    final void fly(Player p, Vector v) {
        p.setVelocity(v);
        engine.soften(p);
    }

    /** The caster hangs in the air at this height. */
    final void hover(Player p, double y, int tick) {
        double by = y - p.getLocation().getY();
        fly(p, p.getVelocity().multiply(0.4).setY(afloat(Math.max(-0.25, Math.min(0.75, by * 0.3 + 0.03)), tick)));
    }

    /**
     * How fast somebody who is kept in the air goes up or down in this tick: as fast as they should, but every second they sink a little.
     * (A server that doesn't allow flying throws out every player who doesn't come down at all for four seconds.)
     */
    static double afloat(double up, int tick) { return tick % 20 == 19 ? Math.min(-0.1, up) : up; }

    /** Teleports the caster (they keep looking the same way), or says why it doesn't work. */
    final boolean bring(Player p, Location to) {
        dismount(p);
        Location l = to.clone(), from = p.getLocation();
        l.setYaw(from.getYaw());
        l.setPitch(from.getPitch());
        if (!p.teleport(l)) return false;
        engine.soften(p);
        return true;
    }

    // =====================================================================================
    //                                       LIGHT
    // =====================================================================================

    /** True on every third hit of an ability that hits again and again, and on the first: then it does what its effect does. */
    static boolean third(int n) { return n % 3 == 1; }

    final void ring(Location at, double r, double turn, Color c, float size) { Fx.ring(at, Fx.up(), r, Math.max(14, (int) (r * 7)), turn, c, size); }

    /** Sparks of the power around a place. */
    final void sparks(Cast c, Location at, int many, double around, float size, int life) {
        Theme t = c.theme();
        for (int i = 0; i < many; i++) d().sprite(t, at.clone().add(some(around), some(around), some(around)), i % 3 == 0 ? t.accent() : i % 3 == 1 ? t.primary() : t.secondary(), 225, size, life);
    }

    /** Sparks that fly from around a place into it (or out of it, if `in` is smaller than `out`). */
    final void stream(Cast c, Location mid, double out, double in, int many, int ticks) {
        Theme t = c.theme();
        for (int i = 0; i < many; i++) {
            Vector v = new Vector(rnd().nextGaussian(), rnd().nextGaussian(), rnd().nextGaussian());
            if (v.lengthSquared() < 1e-4) v = Fx.up();
            v.normalize();
            d().spark(t, mid.clone().add(v.clone().multiply(out)), mid.clone().add(v.multiply(in)), i % 2 == 0 ? t.accent() : t.primary(), 235, 0.24f, ticks);
        }
    }

    /**
     * The hit explosion: a ball of fire in the power's colours that turns to smoke, its sparks, a shock wave and, near the ground, light on
     * it and cracks that glow for a while.
     */
    final void impact(Cast c, Location l, double scale) {
        Theme t = c.theme();
        boolean grand = c.power().grand(), real = d().real();
        Location g = ground(l.clone(), 3);
        boolean near = l.getY() - g.getY() < 2.5;
        if (near) {
            d().floor(up(g, 0.04), t.secondary(), 120, (float) (1.4 + scale * 1.4), 14);
            if (scale >= 1.0) d().cracks(up(g, 0.05), t, (float) (1.6 + scale * 1.5), 34);
        }
        d().shockwave(near ? up(g, 0.25) : l, t, 0.2, 1.2 + 1.6 * scale, c.n((int) (8 + 3 * scale)), 8, 0.2f);
        d().burst(l, t, c.n((int) (6 + 4 * scale)), 0.9 + 0.9 * scale, 10);
        if (real) {
            d().blast(l, t, (float) (1.3 + 1.2 * scale), 11);
            if (LightFont.spark(c.power()) == LightFont.Spark.CLAW) d().claws(l, t, (float) (1.6 + 0.9 * scale));
        } else {
            Fx.sphere(l, 0.4 + 0.5 * scale, (int) (20 + 14 * scale), t.primary(), 1.4f);
            d().flash(l, t.accent(), (float) (1.2 + scale), 6);
        }
        if (c.fx() >= 1.8) d().burst(l, t, c.n(4), 1.4 + 1.2 * scale, 14);
        if (plugin.getConfig().getBoolean("vfx.hit-rings", true)) {
            d().pulse(l, t.accent(), 0.5f, (float) (grand ? 8 + scale * 10 : 6 + scale * 6), 220, 7, 1, 9);
        }
        if (c.power() == Power.STARFALL) d().strike(g, t.primary(), t.accent(), 0.35f, 14, 8);
        if (c.power() == Power.EREBUS) voidImpact(c, l, g, scale);
        c.sound(l, t.impact(), 1.0f, (float) (0.8 + rnd().nextDouble() * 0.4));
    }

    /** Void: every blow also tears a small black hole open, and lightning made of nothing lashes out of it. */
    private void voidImpact(Cast c, Location l, Location g, double scale) {
        Theme t = c.theme();
        d().voidHole(l, t, (float) (0.6 + 0.35 * scale), 10 + (int) (scale * 4));
        d().strike(g, Displays.VOID_BLACK, t.primary(), (float) (0.3 + 0.12 * scale), 16, 6);
        double reach = 1.5 + scale * 1.2;
        for (int i = 0; i < 3; i++) Fx.bolt(l, up(round(g, reach, rnd().nextDouble(TAU)), 0.2), i % 2 == 0 ? t.accent() : t.primary(), 0.9f, 0.4);
        d().burst(l, t, c.n(6), 1.6 + scale, 12);
        d().pulse(l, t.primary(), 0.5f, (float) (12 + scale * 14), 230, 8, 2, 11);
    }

    /** Every enemy here is hit once, and thrown away from the middle. Returns whom it hurt. */
    final List<LivingEntity> blow(Cast c, Collection<LivingEntity> whom, Location from, double damage, boolean effect, double out, double up) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (LivingEntity e : whom) {
            if (!c.hit(e, damage, effect)) continue;
            hurt.add(e);
            if (out != 0 || up != 0) {
                Vector v = away(from, e).multiply(out);
                e.setVelocity(v.setY(Math.max(up, e.getVelocity().getY())));
                if (up > 0.5) engine.soften(e);
            }
        }
        return hurt;
    }
}
