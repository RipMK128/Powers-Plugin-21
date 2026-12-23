package com.mythicpowers.ability;

import com.mythicpowers.combat.Combat;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads.Thing;
import com.mythicpowers.power.Theme;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

/** The abilities of Void, Nightfall, Wraith, Eclipse, Reaper and Vampire (2.10.0). */
final class Dark extends Moves {

    Dark(AbilityEngine engine) {
        super(engine);
    }

    @Override
    boolean cast(Cast c) {
        int slot = c.slot();
        return switch (c.power()) {
            case EREBUS -> slot == 1 ? maw(c) : slot == 2 ? betweenWorlds(c) : blackMoon(c);
            case NIGHTFALL -> slot == 1 ? closingMoons(c) : slot == 2 ? shadowNail(c) : crimsonHunt(c);
            case WRAITH -> slot == 1 ? restlessSoul(c) : slot == 2 ? behindYou(c) : funeralMarch(c);
            case UMBRA -> slot == 1 ? sixSuns(c) : slot == 2 ? ringOfFire(c) : totality(c);
            case REAPER -> slot == 1 ? harvest(c) : slot == 2 ? lastCandle(c) : deathWalks(c);
            case VAMPIRE -> slot == 1 ? swarm(c) : slot == 2 ? buriedAlive(c) : bloodChalice(c);
            default -> false;
        };
    }

    // =====================================================================================
    //                                        VOID
    // =====================================================================================

    /** Light as pale as a tooth in the dark. */
    private static final Color PALE = Color.fromRGB(0xBCA4EC);

    /**
     * Maw of Nothing: the ground opens its mouth where you look, with two rows of teeth and eyes around it. Hands reach out of it, it snaps
     * shut, and everyone inside is dragged to the middle.
     */
    private boolean maw(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1, s.radius());
        int snap = Math.max(6, s.duration()), many = 12, more = 9;
        Act a = act(c);
        TextDisplay dark = a.keep(d().floor(up(at, 0.04), Displays.VOID_BLACK, 235, (float) (r * 3), 0));
        List<TextDisplay> disk = a.keep(d().carpet(up(at, 0.06), LightFont.Pic.ACCRETION, t.primary(), 235, 0f, (float) (r * 4.4), 7, 0));
        List<TextDisplay> throat = a.keep(d().carpet(up(at, 0.09), LightFont.Pic.THROAT, PALE, 255, 0f, (float) (r * 2.3), 5, 0));
        List<Prop> teeth = new ArrayList<>(), eyes = new ArrayList<>();
        // (none of them right between the caster and whoever is in there)
        Vector back = way(at, p.getLocation());
        double first = Math.atan2(back.getZ(), back.getX()) + Math.PI / many;
        for (int i = 0; i < many; i++) {
            double w = first + i * TAU / many;
            Prop tooth = a.standing(Thing.TOOTH, up(round(at, r, w), -2.6), i % 2 == 0 ? 3 : 2.1, inward(at, w, -0.55));
            tooth.to(up(round(at, r, w), -0.1), Math.max(3, snap - 5));
            teeth.add(close(p, round(at, r, w), 2.6) ? tooth.notFor(p) : tooth);
        }
        for (int i = 0; i < more; i++) {
            double w = first + (i + 0.5) * TAU / more;
            Prop tooth = a.standing(Thing.TOOTH, up(round(at, r * 0.62, w), -1.8), 1.35, inward(at, w, -0.3));
            teeth.add(close(p, round(at, r * 0.62, w), 1.8) ? tooth.notFor(p) : tooth);
        }
        for (int i = 0; i < 5; i++) {
            double w = first + Math.PI * (0.32 + 0.34 * i);
            Prop eye = a.thing(Thing.VOID_EYE, up(round(at, r * 1.42, w), 1.5 + 0.9 * ((i * 2) % 3)), 1.15 + 0.3 * (i % 2), yaw(way(round(at, 1, w), at)));
            eye.stretch(eye.size(), 0.02, eye.size(), 0);
            eyes.add(eye);
        }
        double[] wide = new double[eyes.size()];
        for (int i = 0; i < wide.length; i++) wide[i] = 1.15 + 0.3 * (i % 2);
        record Hand(Prop what, LivingEntity on, Location at) {}
        List<Hand> hands = new ArrayList<>();
        c.sound(at, t.cast(), 1.4f, 0.6f);
        c.sound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1.4f, 0.6f);
        a.go(snap + 30, k -> {
            if (k < snap) {
                if (k % 5 == 1) {
                    // it breathes and turns, against what falls into it
                    d().spread(throat, k * 0.05f, (float) (r * (k % 10 == 1 ? 2.42 : 2.28)), 255, 5);
                    d().spread(disk, -k * 0.11f, (float) (r * 4.4), 235, 5);
                }
                if (k == Math.max(2, snap - 11)) for (int i = many; i < teeth.size(); i++) teeth.get(i).to(up(round(at, r * 0.62, first + (i - many + 0.5) * TAU / more), -0.05), 5);
                for (int i = 0; i < eyes.size(); i++) if (k == 3 + i) {
                    eyes.get(i).stretch(wide[i], wide[i], wide[i], 4);
                    c.sound(eyes.get(i).at(), Sound.ENTITY_SLIME_SQUISH, 0.7f, 0.6f);
                }
                if (k == Math.max(3, snap - 11)) {
                    // a hand for each of them, or a few that find nobody
                    for (LivingEntity e : nearest(c, up(at, 1), r + 0.5, 6)) hands.add(new Hand(claw(a, e.getLocation(), way(e.getLocation(), at)), e, e.getLocation()));
                    for (int i = hands.size(); i < 3; i++) {
                        Location l = round(at, r * 0.55, rnd().nextDouble(TAU));
                        hands.add(new Hand(claw(a, l, way(l, at)), null, l));
                    }
                }
                for (Hand h : hands) if (h.on != null && there(h.on) && h.on.getWorld() == at.getWorld() && k > snap - 6) h.what.to(up(grab(h.on.getLocation(), way(h.on.getLocation(), at)), -0.1), Displays.WITH_THEM);
                if (k % 2 == 0) {
                    ring(up(at, 0.12), r, -k * 0.2, t.primary(), 1.2f);
                    Location edge = up(round(at, r * 1.7, rnd().nextDouble(TAU)), 0.4);
                    d().spark(t, edge, at, t.accent(), 230, 0.28f, 7);
                    // the eyes follow whoever is closest
                    for (Prop eye : eyes) {
                        LivingEntity e = nearest(c, eye.at(), 12, x -> true);
                        eye.turn(along(way(eye.at(), e != null ? middle(e) : up(at, 0.5))), 3);
                    }
                }
                if (k == snap - 4) c.sound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.9f, 0.6f);
                return;
            }
            if (k == snap) {
                for (int i = 0; i < teeth.size(); i++) {
                    double w = i < many ? first + i * TAU / many : first + (i - many + 0.5) * TAU / more;
                    teeth.get(i).to(up(round(at, r * (i < many ? 0.55 : 0.3), w), 0.05), 2).turn(inward(at, w, 0.62f), 2);
                }
                for (LivingEntity e : tower(c, at, r, 1.5, 3.5)) {
                    if (!c.hit(e, s.damage())) continue;
                    Vector in = at.toVector().subtract(e.getLocation().toVector()).setY(0);
                    e.setVelocity(in.multiply(0.3).setY(0.18));
                }
                for (Hand h : hands) h.what.to(up(h.what.at().add(at).multiply(0.5), -3.2), 5);
                impact(c, up(at, 1), 1.3);
                d().cracks(up(at, 0.05), t, (float) (r * 3.4), 26);
                d().pillar(at, Displays.VOID_BLACK, 240, 1.5f, 15f, 2, 15);
                d().pillar(at, t.primary(), 150, 3f, 17f, 2, 17);
                // what it had in its mouth: a wave of light over the ground, and splinters of the night
                d().spread(disk, -4f, (float) (r * 8.5), 30, 9);
                d().over(disk, 10);
                for (int i = 0; i < 9; i++) {
                    double w = i * TAU / 9 + some(0.3);
                    a.fling(Thing.VOID_SHARD, up(at, 0.9), 0.7 + rnd().nextDouble(0.6), new Vector(Math.cos(w) * 0.3, 0.34 + rnd().nextDouble(0.24), Math.sin(w) * 0.3), 0.045, 25);
                }
                c.sound(at, Sound.ENTITY_PHANTOM_BITE, 1.8f, 0.5f);
                c.sound(at, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.8f, 0.6f);
            }
            if (k == snap + 3) for (int i = 0; i < eyes.size(); i++) eyes.get(i).stretch(wide[i], 0.02, wide[i], 3);
            if (k == snap + 7) {
                for (int i = 0; i < teeth.size(); i++) {
                    Prop tooth = teeth.get(i);
                    tooth.to(up(tooth.at(), -3), 8);
                }
                // it closes like an eye
                if (dark != null) d().over(List.of(dark), 9);
                d().spread(throat, 3.2f, 0.15f, 255, 8);
                for (Prop eye : eyes) eye.gone(2);
            }
        });
        return true;
    }

    /** True if this place is so close to somebody that what stands there would hide everything from them. */
    private static boolean close(Player p, Location l, double far) { return l.getWorld() == p.getWorld() && flatDistance(l, p.getLocation()) < far; }

    /** A tooth of the Maw: this far out of the upright, its point toward the middle. */
    private static Quaternionf inward(Location at, double w, double lean) { return yaw(way(round(at, 1, w), at)).rotateX((float) lean); }

    /** A hand comes out of the ground behind somebody and closes over them. */
    private Prop claw(Act a, Location feet, Vector in) {
        Location at = grab(feet, in);
        Prop hand = a.standing(Thing.VOID_HAND, up(at, -3), 3, yaw(in.lengthSquared() < 1e-3 || Math.abs(in.getY()) > 0.9 ? new Vector(0, 0, 1) : in));
        hand.to(up(at, -0.1), 5);
        d().smoke(up(at, 0.3), Displays.VOID_BLACK, 1.4f, 14);
        return hand;
    }

    private static Location grab(Location feet, Vector in) { return ground(feet, 3).subtract(in.clone().setY(0).multiply(0.75)); }

    /**
     * Between Worlds: you break like glass and are gone from this world for a moment. You fly where you look, among stars, and what is left of
     * you is a wound in the air. Where you come back, space folds in on everyone.
     */
    private boolean betweenWorlds(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = p.getLocation();
        int gone = Math.max(5, s.duration());
        double r = Math.max(1, s.radius());
        dismount(p);
        broken(c, from);
        c.sound(from, t.cast(), 1.2f, 1.6f);
        c.sound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
        c.sound(from, Sound.BLOCK_GLASS_BREAK, 1f, 0.5f);
        Act a = act(c).self().hide(true);
        // what the others see of them: a hole in the world, with light that falls into it
        Location mid = up(from, 1);
        Prop hole = a.thing(Thing.BLACK_MOON, mid, 0.95).grow(3).notFor(p);
        TextDisplay lens = a.theirs(face(a, mid, LightFont.Pic.LENS, Displays.lit(t.accent(), 0.3), 255, 2.1, 3));
        List<TextDisplay> disk = a.keep(d().screen(mid, new Vector(0.35, 1, 0.2), LightFont.Pic.ACCRETION, 0, t.primary(), 245, 0f, 3.2f, 3, 0));
        for (TextDisplay x : disk) a.theirs(x);
        // and what they see: the stars between the worlds, and this one only through a window
        List<TextDisplay> stars = new ArrayList<>();
        double box = 7.5;
        Vector[] sides = {new Vector(1, 0, 0), new Vector(-1, 0, 0), new Vector(0, 0, 1), new Vector(0, 0, -1), new Vector(0, 1, 0), new Vector(0, -1, 0)};
        for (Vector v : sides) stars.add(a.mine(a.keep(d().sign(up(from, 1.6).add(v.clone().multiply(box)), LightFont.Pic.COSMOS, Displays.lit(t.primary(), 0.45), 225,
                Displays.pictureTf(looking(v.clone().multiply(-1)), (float) (2.06 * box), (float) (2.06 * box), 1), Display.Billboard.FIXED, 0))));
        Location[] last = {mid.clone()};
        a.go(gone, k -> {
            Vector look = p.getEyeLocation().getDirection();
            fly(p, look.clone().multiply(k < 3 ? 0.5 : 0.95).setY(Math.max(-0.9, look.getY() * (k < 3 ? 0.5 : 0.95) + 0.02)));
            Location m = up(p.getLocation(), 1);
            hole.to(m, Displays.WITH_THEM);
            shift(lens, m, Displays.WITH_THEM);
            shift(disk, m, Displays.WITH_THEM);
            for (int i = 0; i < stars.size(); i++) shift(stars.get(i), up(m, 0.6).add(sides[i].clone().multiply(box)), 1);
            if (k % 5 == 0) d().lean(disk, new Vector(0.35 * Math.cos(k * 0.2), 1, 0.35 * Math.sin(k * 0.2)), k * 0.5f, 3.2f, 245, 5);
            // the world tears where they fly, and heals again behind them
            if (k % 2 == 0) {
                if (last[0].distanceSquared(m) > 0.4) wound(c, last[0], m, 20);
                last[0] = m;
                d().sprite(t, m.clone().add(some(0.6), some(0.6), some(0.6)), t.secondary(), 200, 0.3f, 9);
            }
            if (k == gone - 6) c.sound(m, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.2f, 0.6f);
            if (k > gone - 6 && k % 2 == 0) stream(c, m, r, 0.4, c.n(3), 5);
            if (k == gone) comeBack(c, m, r);
        });
        return true;
    }

    /** Space folds in on everyone where the caster comes back. */
    private void comeBack(Cast c, Location m, double r) {
        Player p = c.player();
        Theme t = c.theme();
        broken(c, p.getLocation());
        impact(c, m, 1.6);
        d().shockwave(m, t, r, 0.3, c.n(18), 5, 0.3f);
        c.sound(m, Sound.ENTITY_ENDERMAN_TELEPORT, 1.2f, 0.8f);
        c.sound(m, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.9f, 0.6f);
        for (LivingEntity e : c.enemies(m, r)) {
            if (!c.hit(e, c.spec().damage())) continue;
            Vector in = m.toVector().subtract(middle(e).toVector()).setY(0);
            e.setVelocity(in.multiply(0.22).setY(0.42));
        }
        // a ball of nothing swells up and falls into itself (nobody sees that from inside: not the caster)
        Act a = act(c);
        Prop hole = a.thing(Thing.BLACK_MOON, m, 0.2).notFor(p);
        hole.size(r * 1.25, 4);
        TextDisplay lens = a.theirs(face(a, m, LightFont.Pic.LENS, Displays.lit(t.accent(), 0.3), 255, r * 2.5, 4));
        shells(a, m, t, r * 0.5, r * 3, 11);
        a.go(16, k -> {
            if (k == 6) {
                hole.size(0.05, 5);
                face(lens, 2, 0.2, 255, 5);
            }
            if (k == 11) {
                hole.burst();
                d().flash(m, Color.WHITE, 3.4f, 5);
                d().burst(m, t, c.n(12), 2.4, 11);
            }
        });
    }

    /** Somebody breaks like a window: splinters in the shape of a body, and space stays torn open there for a moment. */
    private void broken(Cast c, Location feet) {
        Theme t = c.theme();
        Location m = up(feet, 1.2);
        d().ghost(feet, t.primary(), 14);
        d().voidHole(up(feet, 1), t, 1.6f, 16);
        d().pulse(m, t.accent(), 0.5f, 26f, 230, 8, 1, 10);
        Act a = act(c);
        TextDisplay tear = a.keep(d().sign(m, LightFont.Pic.TEAR, Displays.lit(t.primary(), 0.35), 255, Displays.pictureTf(new Quaternionf(), 0.2f, 3.4f, 1), Display.Billboard.VERTICAL, 0));
        for (int i = 0; i < 13; i++) {
            double w = rnd().nextDouble(TAU), fast = 0.14 + rnd().nextDouble(0.24);
            a.fling(Thing.VOID_SHARD, up(feet, 0.2 + i * 0.13).add(Math.cos(w) * 0.25, 0, Math.sin(w) * 0.25), 0.4 + rnd().nextDouble(0.45), new Vector(Math.cos(w) * fast, 0.1 + rnd().nextDouble(0.26), Math.sin(w) * fast), 0.035, 24);
        }
        a.go(30, k -> {
            if (tear == null) return;
            if (k == 1) d().fade(tear, Displays.pictureTf(new Quaternionf(), 4.2f, 4.6f, 1), 255, 3, 1);
            if (k == 5) d().fade(tear, Displays.pictureTf(new Quaternionf(), 3.4f, 4.3f, 1), 255, 15, 1);
            if (k == 21) d().fade(tear, Displays.pictureTf(new Quaternionf(), 0.05f, 3.9f, 1), 200, 5, 1);
        });
    }

    /** Space tears open along a line, seen from both sides, and heals again. */
    private void wound(Cast c, Location from, Location to, int life) {
        if (!d().real()) {
            d().voidHole(to, c.theme(), 0.35f, 8);
            return;
        }
        Vector dir = way(from, to), across = right(dir).crossProduct(dir).normalize();
        float tall = (float) from.distance(to) * 1.5f, wide = tall * 0.95f;
        Location m = from.clone().add(to).multiply(0.5);
        Act a = act(c);
        List<TextDisplay> both = new ArrayList<>();
        List<Quaternionf> turns = List.of(axes(across, dir), axes(across.clone().multiply(-1), dir));
        for (Quaternionf q : turns) both.add(a.keep(d().sign(m, LightFont.Pic.TEAR, Displays.lit(c.theme().primary(), 0.3), 255, Displays.pictureTf(q, 0.1f, tall, 1), Display.Billboard.FIXED, 0)));
        a.go(life, k -> {
            for (int i = 0; i < both.size(); i++) {
                if (k == 1) d().fade(both.get(i), Displays.pictureTf(turns.get(i), wide, tall, 1), 255, 2, 1);
                if (k == 4) d().fade(both.get(i), Displays.pictureTf(turns.get(i), 0.04f, tall, 1), 215, life - 5, 1);
            }
        });
    }

    /** A picture turned so that its front looks this way. */
    private static Quaternionf looking(Vector dir) { return new Quaternionf().rotationTo(new Vector3f(0f, 0f, 1f), new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize()); }

    /** Three rings of light, each lying differently, burst out of a place: together they look like a ball. */
    private void shells(Act a, Location at, Theme t, double from, double to, int ticks) {
        Vector[] lies = {new Vector(0.15, 1, 0.1), new Vector(1, 0.35, 0.3), new Vector(-0.35, 0.4, 1)};
        for (int i = 0; i < lies.length; i++) {
            List<TextDisplay> x = a.keep(d().screen(at, lies[i], LightFont.Pic.ACCRETION, 0, i == 1 ? t.accent() : t.primary(), 255, 0f, (float) from, 1, ticks + 4));
            for (TextDisplay one : x) one.setTeleportDuration(0);
            Vector n = lies[i];
            float turn = i == 1 ? -1.6f : 1.6f;
            later(a.c, 2, () -> d().lean(x, n, turn, (float) to, 24, ticks));
        }
    }

    /**
     * The Black Moon: night falls, and a black hole sinks out of the sky. It tears pieces out of the ground and lifts everyone under it,
     * strikes at them with lightning made of nothing, and collapses twice.
     */
    private boolean blackMoon(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location base = ground(p.getLocation(), 20);
        double r = Math.max(2, s.radius()), size = 11, ball = size * 0.94;
        int dur = Math.max(20, s.duration()), come = 18;
        Act a = act(c);
        // (a little ahead, where the caster sees it too without looking up all the time)
        Vector ahead = flat(p.getLocation()).multiply(Math.min(10, r * 0.66));
        Location high = up(base, 31).add(ahead);
        Prop moon = a.thing(Thing.BLACK_MOON, high, size).grow(14);
        Color pale = Displays.lit(t.accent(), 0.25);
        List<TextDisplay> disk = a.keep(d().screen(high, Fx.up(), LightFont.Pic.ACCRETION, 0, Displays.lit(t.primary(), 0.12), 250, 0f, (float) (ball * 3.7), 14, 0));
        List<TextDisplay> inner = a.keep(d().screen(up(high, 0.12), Fx.up(), LightFont.Pic.ACCRETION, 0, pale, 235, 0f, (float) (ball * 2.7), 14, 0));
        TextDisplay lens = face(a, high, LightFont.Pic.LENS, pale, 255, ball * 2.08, 14), flames = face(a, high, LightFont.Pic.CORONA, t.primary(), 235, ball * 2.02, 14);
        List<TextDisplay> ground = a.keep(d().carpet(up(base, 0.07), LightFont.Pic.ACCRETION, t.primary(), 120, 0f, (float) (r * 2.2), 14, 0));
        TextDisplay dark = a.keep(d().floor(up(base, 0.05), t.secondary(), 210, (float) (r * 1.8), 0));
        c.sound(base, Sound.BLOCK_END_PORTAL_SPAWN, 1.2f, 0.4f);
        c.sound(base, Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.5f);
        Location[] at = {high};
        /** A piece of the ground on its way into the moon. */
        record Piece(Prop what, double angle, double far, double y, double size, int start, int ticks) {}
        List<Piece> pieces = new ArrayList<>();
        Map<UUID, Ray> threads = new HashMap<>();
        engine.night(base, 80, come + dur + 12);
        a.go(come + dur + 46, k -> {
            int t2 = k - come;
            // it sinks: quickly out of the sky, then slower and slower
            double left = Math.max(0, 1 - k / (double) (come + dur));
            if (t2 <= dur && k % 2 == 0) {
                at[0] = up(base, 10 + 21 * left * left).add(ahead);
                moon.to(at[0], 2);
                shift(disk, at[0], 2);
                shift(inner, up(at[0], 0.12), 2);
                shift(lens, at[0], 2);
                shift(flames, at[0], 2);
                if (k % 10 == 0) {
                    // (the disk sways, and what is close to the hole turns faster)
                    Vector lies = new Vector(0.3 * Math.sin(k * 0.021), 1, 0.3 * Math.cos(k * 0.021));
                    boolean beat = t2 % 20 == 0;
                    moon.turn(yaw(k * 0.02).rotateX(0.3f), 10);
                    d().lean(disk, lies, -k * 0.05f, (float) (ball * (beat ? 3.85 : 3.65)), 250, 10);
                    d().lean(inner, lies, -k * 0.11f, (float) (ball * 2.7), 235, 10);
                    face(lens, 0, ball * (beat ? 2.16 : 2.06), 255, 10);
                    face(flames, k * 0.03, ball * (beat ? 2.12 : 2), 235, 10);
                    d().spread(ground, -k * 0.045f, (float) (r * 2.2), 120, 10);
                }
            }
            for (int i = 0; i < pieces.size(); i++) {
                Piece x = pieces.get(i);
                double u = (k - x.start) / (double) x.ticks;
                if (u >= 1 || t2 > dur) {
                    x.what.gone(3);
                    pieces.remove(i--);
                    continue;
                }
                if (k % 2 != 0) continue;
                // around and around, higher and closer, and then it is gone
                double w = x.angle + 3.1 * u * u, out = x.far * Math.pow(1 - u, 0.8), y = x.y + (at[0].getY() - x.y) * Math.pow(u, 1.7);
                Location to = round(base, out, w).add(ahead.clone().multiply(Math.pow(u, 1.7)));
                to.setY(y);
                x.what.to(to, 2).pose(yaw(w * 2).rotateX((float) u * 2.6f), x.size * Math.min(1, (1 - u) * 3), 2);
            }
            if (t2 < 1) {
                if (k % 3 == 0) stream(c, at[0], r, 4, Math.min(8, c.n(2)), 9);
                return;
            }
            if (t2 <= dur) {
                if (t2 % 9 == 1 && t2 < dur - 30) {
                    // the ground breaks, and a piece of it goes up
                    double w = rnd().nextDouble(TAU), far = r * (0.35 + 0.6 * rnd().nextDouble()), big = 1.3 + rnd().nextDouble(1.6);
                    Location g = ground(up(round(base, far, w), 1), 5);
                    pieces.add(new Piece(a.thing(Thing.CHUNK, up(g, -big * 0.7), big, yaw(w)), w, far, g.getY() - big * 0.6, big, k, 46));
                    d().cracks(up(g, 0.05), t, 3.4f, 40);
                    for (int i = 0; i < 3; i++) d().smoke(up(g, 0.3).add(some(0.8), 0, some(0.8)), Color.fromRGB(0x5A4A3A), 1.6f, 18);
                    c.sound(g, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.6f, 0.7f);
                }
                // off the ground, and slowly around under it
                List<LivingEntity> under = tower(c, base, r, 5, 24);
                for (LivingEntity e : under) {
                    double g = c.grip(e);
                    if (g <= 0) continue;
                    Location l = e.getLocation();
                    Vector in = base.toVector().subtract(l.toVector()).setY(0);
                    double far = in.length();
                    Vector v = e.getVelocity().multiply(0.7);
                    if (far > 1.5) v.add(in.clone().multiply(0.055 / far)).add(right(in).multiply(0.05));
                    double want = base.getY() + 2.6 + Math.sin(t2 * 0.12 + far) * 0.6;
                    v.setY(afloat(Math.max(-0.25, Math.min(0.32, (want - l.getY()) * 0.16)), t2));
                    e.setVelocity(g >= 1 ? v : e.getVelocity().multiply(1 - g).add(v.multiply(g)));
                    engine.soften(e);
                }
                // a thread of light from each of them up into the hole
                if (k % 2 == 0) {
                    Set<UUID> held = new HashSet<>();
                    for (LivingEntity e : under) {
                        if (held.size() >= 6 || !held.add(e.getUniqueId())) break;
                        threads.computeIfAbsent(e.getUniqueId(), id -> a.ray(middle(e), t.accent(), 170)).between(middle(e), up(at[0], -ball * 0.4), 0.09 + 0.05 * Math.sin(k * 0.7), 2);
                    }
                    for (Map.Entry<UUID, Ray> x : threads.entrySet()) if (!held.contains(x.getKey())) x.getValue().aim(at[0], Fx.up(), 0.1, 0.005, 1);
                }
                if (t2 % 10 == 0) {
                    int n = t2 / 10;
                    for (LivingEntity e : under) c.hit(e, s.damage(), third(n));
                    d().shockwave(up(base, 0.3), t, r, 1.5, c.n(14), 9, 0.28f);
                    d().pulse(at[0], t.primary(), 1f, 80f, 220, 10, 1, 12);
                    c.sound(base, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.5f);
                }
                if (t2 % 13 == 3 || t2 % 13 == 9) {
                    // lightning made of nothing strikes the three closest to its middle
                    for (LivingEntity e : nearest(c, up(base, 2), r + 2, 3)) {
                        Fx.bolt(up(at[0], -4), middle(e), t.accent(), 1.2f, 0.7);
                        c.hit(e, s.damage(), false);
                    }
                    d().strike(round(base, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), Displays.VOID_BLACK, t.primary(), 0.4f, 14, 7);
                }
                return;
            }
            int end = t2 - dur;
            if (end == 1) {
                // it eats its own light
                for (Ray x : threads.values()) x.aim(at[0], Fx.up(), 0.1, 0.005, 1);
                moon.size(size * 0.12, 7);
                d().collapse(disk, 7);
                d().collapse(inner, 6);
                face(flames, 3, 0.4, 255, 7);
                face(lens, 0, ball * 0.5, 255, 7);
                stream(c, at[0], r * 0.8, 0.4, c.n(16), 7);
                c.sound(base, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 2f, 0.4f);
            }
            if (end == 8) {
                collapse(c, base, at[0], r, false);
                shells(a, at[0], t, 2, r * 2.6, 9);
                moon.pose(yaw(2), size * 0.8, 4);
                face(lens, 0, ball * 1.75, 255, 4);
                face(flames, 4, ball * 1.7, 255, 4);
            }
            if (end == 13) {
                moon.size(size * 0.1, 3);
                face(lens, 0, 0.5, 255, 3);
                face(flames, 6, 0.3, 255, 3);
            }
            if (end == 16) {
                moon.burst();
                collapse(c, base, at[0], r, true);
                // and everything it ate comes out again
                d().flash(at[0], Color.WHITE, 15f, 8);
                d().glare(at[0], t.accent(), 30f, 3, 18);
                shells(a, at[0], t, 3, r * 4.6, 13);
                d().spread(ground, 2f, (float) (r * 4.2), 24, 12);
                d().over(ground, 13);
                if (dark != null) d().over(List.of(dark), 12);
                for (int i = 0; i < 20; i++) {
                    double w = i * TAU / 20 + some(0.2), fast = 0.35 + rnd().nextDouble(0.55);
                    a.fling(i % 4 == 0 ? Thing.CHUNK : Thing.VOID_SHARD, at[0], i % 4 == 0 ? 1.4 : 1.1 + rnd().nextDouble(1.3), new Vector(Math.cos(w) * fast, 0.1 + rnd().nextDouble(0.5), Math.sin(w) * fast), 0.05, 29);
                }
                for (int i = 0; i < 6; i++) d().strike(round(base, r * 0.6, i * TAU / 6 + 0.3), Displays.VOID_BLACK, t.primary(), 0.9f, 18, 11);
            }
        });
        return true;
    }

    private void collapse(Cast c, Location base, Location moon, double r, boolean second) {
        Theme t = c.theme();
        impact(c, second ? up(base, 1.2) : moon, second ? 3 : 2);
        d().voidHole(moon, t, second ? 5f : 3f, 14);
        d().shockwave(up(base, 0.4), t, 0.5, r, c.n(26), 10, 0.36f);
        d().pulse(moon, t.accent(), 2f, second ? 170f : 110f, 235, 11, 1, 13);
        c.sound(base, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.6f, second ? 0.5f : 0.7f);
        c.sound(base, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, 0.5f);
        for (LivingEntity e : blow(c, tower(c, base, r, 5, 24), base, c.spec().finaleDamage(), true, second ? 0.8 : 0.1, second ? 0.45 : 0.1)) engine.soften(e);
    }

    // =====================================================================================
    //                                       NIGHTFALL
    // =====================================================================================

    /** Closing Moons: two crescents fly out to both sides and close on the place you look at. */
    private boolean closingMoons(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = up(p.getLocation(), 1.1), to = look(c, s.range());
        Vector span = to.toVector().subtract(from.toVector());
        double far = Math.max(3, span.length()), wide = Math.min(6.5, 1.5 + far * 0.4), r = Math.max(0.5, s.radius());
        Vector ahead = span.lengthSquared() < 0.01 ? flat(from) : span.clone().normalize();
        Location end = from.clone().add(ahead.clone().multiply(far));
        int ticks = (int) Math.max(9, far / 1.15);
        Vector side = right(ahead);
        c.sound(from, t.cast(), 1.1f, 1.3f);
        c.sound(from, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.6f);
        Act a = act(c);
        List<Step> both = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            double way = i == 0 ? 1 : -1;
            Prop moon = a.thing(Thing.SICKLE_MOON, from, 2.9, along(ahead).rotateZ((float) (0.5 * way)));
            moon.grow(3);
            Location[] at = {from.clone()};
            boolean[] broke = {false};
            Set<UUID> cut = new HashSet<>();
            both.add(k -> {
                if (broke[0]) return;
                double u = k / (double) ticks;
                Location next = from.clone().add(ahead.clone().multiply(far * Math.min(1, u))).add(side.clone().multiply(way * wide * Math.sin(Math.PI * Math.min(1.16, u))));
                Location wall = wall(at[0], next);
                Vector dir = next.toVector().subtract(at[0].toVector());
                if (dir.lengthSquared() > 1e-4) moon.turn(along(dir).rotateZ((float) (way * (0.55 - 1.1 * u))), 1);
                moon.to(wall != null ? wall : next, 1);
                d().sprite(t, at[0].clone().add(some(0.7), some(0.2), some(0.7)), k % 2 == 0 ? t.primary() : t.accent(), 220, 0.4f, 9);
                for (LivingEntity e : line(c, at[0], next, r)) {
                    if (!cut.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                    e.setVelocity(side.clone().multiply(-way * 0.35).setY(0.22));
                    c.sound(middle(e), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.2f);
                }
                at[0] = next;
                if (wall != null) {
                    broke[0] = true;
                    moon.burst();
                    impact(c, wall, 0.5);
                }
            });
        }
        a.go(ticks + 4, k -> {
            for (Step x : both) x.at(k);
            if (k == ticks) {
                // they meet like a pair of jaws
                d().flash(end, t.accent(), 2.4f, 7);
                d().burst(end, t, c.n(10), 1.8, 10);
                d().pulse(end, t.primary(), 0.5f, 14f, 230, 7, 1, 9);
                c.sound(end, Sound.ITEM_TRIDENT_HIT, 1.4f, 0.6f);
            }
        });
        return true;
    }

    /** Shadow Nail: nails somebody's shadow to the ground; they can't get away from it. */
    private boolean shadowNail(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int dur = Math.max(10, s.duration());
        double r = Math.max(1, s.radius());
        // (their shadow falls to the side, so that the nail stands beside them)
        Vector f = flat(c.player().getLocation());
        Location at = ground(e.getLocation().add(right(f).multiply(1.15)).add(f.clone().multiply(0.5)), 8);
        Act a = act(c);
        Prop nail = a.standing(Thing.NAIL, up(at, 7), 2.6, yaw(0.4).rotateX(0.12f));
        nail.to(up(at, -0.35), 4);
        TextDisplay shadow = a.keep(d().sign(up(at, 0.09), LightFont.Pic.PERSON_SHAPE, Displays.VOID_BLACK, 245, shade(e.getLocation(), at), Display.Billboard.FIXED, 0));
        c.sound(at, t.cast(), 1f, 0.8f);
        a.go(dur + 2, k -> {
            if (!there(e) || e.getWorld() != at.getWorld() || flatDistance(e.getLocation(), at) > r + 9) {
                a.end();
                return;
            }
            Location feet = ground(e.getLocation(), 4);
            if (k == 4) {
                c.sound(at, Sound.BLOCK_ANVIL_LAND, 1.1f, 0.7f);
                c.sound(at, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 1f, 0.6f);
                d().cracks(up(at, 0.05), t, 3f, 40);
                d().shockwave(up(at, 0.2), t, 0.2, 2, c.n(10), 6, 0.2f);
            }
            if (k >= 4) {
                fence(c, e, at, r);
                if (shadow != null && k % 2 == 0) {
                    shadow.setTeleportDuration(3);
                    shadow.teleport(feet.clone().add(at).multiply(0.5).add(0, 0.09, 0));
                    d().animate(shadow, shade(feet, at), 3, 1);
                }
                if (k % 4 == 0) {
                    // their shadow tears at the nail
                    d().sprite(t, up(at, 0.4).add(some(0.3), some(0.3), some(0.3)), t.primary(), 230, 0.25f, 8);
                    ring(up(at, 0.1), r, k * 0.1, t.primary(), 0.8f);
                }
            }
            if (k <= dur && k % 10 == 0) {
                c.hit(e, s.damage(), third(k / 10));
                nail.to(up(at, -0.35 - 0.4 * k / dur), 3);
                c.sound(at, Sound.ENTITY_IRON_GOLEM_ATTACK, 0.7f, 1.4f);
            }
            if (k == dur + 2) {
                nail.burst();
                impact(c, up(at, 0.6), 1.2);
                if (c.hit(e, s.finaleDamage())) e.setVelocity(away(at, e).multiply(0.5).setY(0.45));
            }
        });
        return true;
    }

    /** A shadow that lies on the ground, from somebody's feet to the nail in it. */
    private static Transformation shade(Location feet, Location nail) {
        Vector v = nail.toVector().subtract(feet.toVector()).setY(0);
        double far = v.length();
        if (far < 0.05) v = new Vector(1, 0, 0);
        v.normalize();
        return Displays.pictureTf(axes(v.getCrossProduct(Fx.up()), v), 1.9f, (float) (far * 1.15 + 1.5), 2);
    }

    /** Crimson Hunt: a red moon, nobody sees you, and your claws find the three closest again and again. */
    private boolean crimsonHunt(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(2, s.radius());
        int dur = Math.max(10, s.duration());
        // (it stands where the caster looks, so that they see it too)
        Vector rise = flat(p.getLocation()).multiply(19).setY(11);
        Location sky = p.getLocation().add(rise);
        Act a = act(c).self().hide(false);
        a.keep(d().glare(sky, t.primary(), 13f, 12, dur + 10));
        TextDisplay moon = a.keep(d().roundOrb(sky, Color.fromRGB(0xE0203C), 34f, 255, 0));
        d().smoke(up(p.getLocation(), 1), t.secondary(), 3f, 16);
        d().ghost(p.getLocation(), t.secondary(), 14);
        for (int i = 0; i < 6; i++) d().smoke(up(p.getLocation(), 0.4 + i * 0.3).add(some(0.5), 0, some(0.5)), t.secondary(), 1.6f, 16);
        c.sound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.4f, 0.5f);
        c.sound(p.getLocation(), Sound.ENTITY_WITHER_SHOOT, 1f, 0.5f);
        a.go(dur, k -> {
            Location l = p.getLocation();
            if (k % 20 == 0) {
                moon.setTeleportDuration(20);
                moon.teleport(l.clone().add(rise));
                c.sound(l, Sound.ENTITY_WARDEN_HEARTBEAT, 1.4f, 0.6f);
            }
            if (k % 4 == 0) d().sprite(t, up(l, 0.2).add(some(0.5), 0, some(0.5)), t.secondary(), 160, 0.35f, 12);
            if (k % 10 != 0) return;
            for (LivingEntity e : nearest(c, up(l, 1), r, 3)) {
                Location m = middle(e);
                if (!c.hit(e, s.damage(), third(k / 10))) continue;
                d().claws(m, t, 2.6f);
                Vector dir = way(up(l, 1), m);
                d().beam(up(l, 1), dir, up(l, 1).distance(m), Displays.VOID_BLACK, 190, 0.2f, 6);
                d().over(d().crescent(m.clone().subtract(dir.clone().multiply(0.4)), dir, t, 2.6f, (float) some(0.9)), 7);
                d().burst(m, t, c.n(5), 1.1, 8);
                c.sound(m, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f + rnd().nextFloat() * 0.3f);
            }
        });
        a.last(() -> {
            if (!p.isOnline()) return;
            d().smoke(up(p.getLocation(), 1), t.secondary(), 2.6f, 14);
            c.sound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1f, 0.6f);
        });
        return true;
    }

    // =====================================================================================
    //                                        WRAITH
    // =====================================================================================

    /** Restless Soul: a ghost that flies where you look, and screams at the first one it finds. */
    private boolean restlessSoul(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location eye = p.getEyeLocation();
        Vector[] dir = {eye.getDirection().normalize()};
        Location at = eye.clone().add(dir[0].clone().multiply(1.2)).subtract(0, 0.4, 0);
        double fast = 0.75, r = Math.max(1, s.radius());
        int ticks = (int) Math.max(6, s.range() / fast);
        Act a = act(c).self();
        Prop ghost = a.thing(Thing.GHOST, at, 1.9, along(dir[0])).grow(4);
        c.sound(at, t.cast(), 1f, 0.7f);
        a.go(ticks, k -> {
            dir[0] = dir[0].multiply(0.72).add(way(at, look(c, 45)).multiply(0.28));
            if (dir[0].lengthSquared() < 1e-4) dir[0] = p.getEyeLocation().getDirection();
            dir[0].normalize();
            Location before = at.clone();
            at.add(dir[0].clone().multiply(fast));
            ghost.to(at, 1).turn(along(dir[0]).rotateZ((float) Math.sin(k * 0.4) * 0.15f), 2);
            d().sprite(t, before.add(some(0.3), some(0.4), some(0.3)), k % 2 == 0 ? t.primary() : t.accent(), 200, 0.35f, 12);
            if (k % 3 == 0) d().smoke(before, t.secondary(), 0.9f, 14);
            if (k % 12 == 1) c.sound(at, Sound.ENTITY_VEX_CHARGE, 0.8f, 0.5f + k * 0.01f);
            LivingEntity found = nearest(c, at, 1.1, e -> true);
            if (found == null && k < ticks) return;
            ghost.size(4.4, 3);
            scream(c, at, r);
            for (LivingEntity e : blow(c, c.enemies(at, r), at, s.damage(), true, 0.55, 0.3)) d().hitStar(middle(e), t);
            a.end();
        });
        return true;
    }

    private void scream(Cast c, Location at, double r) {
        Theme t = c.theme();
        for (int i = 0; i < 3; i++) d().pulse(at, i == 1 ? t.accent() : t.primary(), 0.5f, (float) (r * (7 + 3 * i)), 220, 8, 1 + 3 * i, 12 + 3 * i);
        d().wraith(ground(at, 4), t, 4.5f, 22);
        impact(c, at, 1.1);
        c.sound(at, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 1.3f, 0.7f);
        c.sound(at, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1f, 1.4f);
    }

    /** Behind You: out of the shadows right behind the enemy you look at, and a stab. */
    private boolean behindYou(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        Location feet = e.getLocation(), from = p.getLocation(), there = null;
        double back = Math.atan2(-flat(feet).getZ(), -flat(feet).getX());
        for (double turn : new double[]{0, 0.7, -0.7, 1.4, -1.4, 2.4, -2.4, Math.PI}) {
            Location spot = round(feet, 1.35 + e.getWidth() / 2, back + turn);
            Location test = room(p, spot);
            if (test != null && wall(up(feet, 1), up(test, 1)) == null) {
                there = test;
                break;
            }
        }
        if (there == null) return c.fail("No space there!");
        Vector to = feet.toVector().subtract(there.toVector()).setY(0);
        there.setDirection(to.lengthSquared() < 1e-4 ? flat(feet) : to.normalize());
        dismount(p);
        for (int i = 0; i < 5; i++) d().smoke(up(from, 0.3 + i * 0.35).add(some(0.4), 0, some(0.4)), t.secondary(), 1.5f, 15);
        d().ghost(from, t.secondary(), 16);
        if (!p.teleport(there)) return c.fail("You can't get there!");
        engine.soften(p);
        c.sound(from, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 0.7f);
        c.sound(there, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.7f);
        d().floor(up(there, 0.04), Displays.VOID_BLACK, 210, 2.4f, 16);
        for (int i = 0; i < 4; i++) d().smoke(up(there, 0.3 + i * 0.4).add(some(0.4), 0, some(0.4)), t.secondary(), 1.3f, 13);
        Location goal = there;
        Vector dir = way(up(there, 1.2), middle(e));
        Act a = act(c).self();
        Prop blade = a.thing(Thing.DAGGER, up(goal, 1.3).add(dir.clone().multiply(0.4)), 1.7, along(dir));
        a.go(9, k -> {
            if (k == 1) blade.to(middle(e).subtract(dir.clone().multiply(0.35)), 2);
            if (k == 2) {
                Location m = middle(e);
                impact(c, m, 0.9);
                d().over(d().crescent(m, dir, t, 2.8f, 0.8f), 7);
                c.sound(m, Sound.ITEM_TRIDENT_HIT, 1.1f, 1.2f);
                Set<LivingEntity> near = new HashSet<>(c.enemies(up(goal, 1), Math.max(0.5, s.radius())));
                if (there(e) && e.getWorld() == goal.getWorld()) near.add(e);
                for (LivingEntity x : near) if (c.hit(x, s.damage())) x.setVelocity(dir.clone().multiply(0.5).setY(0.25));
            }
        });
        return true;
    }

    /** Funeral March: rows of ghosts with lanterns march past you and straight on, through everyone in their way. */
    private boolean funeralMarch(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector dir = flat(p.getLocation()), side = right(dir);
        double r = Math.max(1, s.radius()), fast = 0.7, far = Math.max(3, s.range()) + 4;
        int rows = Math.max(1, Math.min(40, s.duration())), every = 6, walk = (int) Math.ceil(far / fast);
        Location start = ground(p.getLocation(), 6).subtract(dir.clone().multiply(4));
        Act a = act(c);
        /** One row: whom it has hurt already, how high it walks, and its ghosts. */
        final class Row {
            final Set<UUID> hurt = new HashSet<>();
            final List<Prop> all = new ArrayList<>();
            double y = start.getY();
        }
        Row[] all = new Row[rows];
        c.sound(p.getLocation(), Sound.BLOCK_BELL_RESONATE, 1.6f, 0.5f);
        a.go((rows - 1) * every + walk + 2, k -> {
            for (int i = 0; i < rows; i++) {
                int age = k - 1 - i * every;
                if (age < 0 || age > walk) continue;
                Location mid = start.clone().add(dir.clone().multiply(age * fast));
                if (age == 0) {
                    all[i] = new Row();
                    for (int g = 0; g < 4; g++) {
                        Prop x = a.standing(g == 3 ? Thing.LANTERN : Thing.GHOST, mid, g == 3 ? 0.9 : 2.1, yaw(dir)).grow(8);
                        all[i].all.add(x);
                    }
                    if (i % 2 == 0) c.sound(mid, Sound.BLOCK_BELL_RESONATE, 1.2f, 0.45f);
                    c.sound(mid, t.cast(), 0.5f, 0.5f);
                }
                Row row = all[i];
                if (age % 2 == 0) {
                    Location g = mid.clone();
                    g.setY(row.y);
                    Location on = step(g);
                    if (Math.abs(on.getY() - row.y) < 3) row.y = on.getY();
                    for (int n = 0; n < row.all.size(); n++) {
                        Prop x = row.all.get(n);
                        if (age >= walk - 5) {
                            if (age >= walk - 1) continue;
                            x.size(0.05, 5);
                        }
                        double off = n == 3 ? 0.62 : (n - 1) * r * 0.62, sway = Math.sin(age * 0.35 + i + n) * 0.12;
                        // (around the caster, not through their head)
                        Vector past = mid.toVector().subtract(p.getLocation().toVector());
                        if (n > 0 && Math.abs(past.dot(dir)) < 3.2 && Math.abs(past.dot(side) + off) < 1.2) off += (i % 2 == 0 ? 1.25 : -1.25) * Math.min(1, 3.2 - Math.abs(past.dot(dir)));
                        Location to = mid.clone().add(side.clone().multiply(off)).add(dir.clone().multiply(n == 3 ? 0.9 : 0));
                        to.setY(row.y + 0.15 + (n == 3 ? 0.8 : 0) + sway);
                        x.to(to, 2);
                    }
                    if (age % 6 == 0) d().sprite(t, up(mid, 1).add(side.clone().multiply(some(r))), t.accent(), 170, 0.35f, 14);
                }
                Location here = mid.clone();
                here.setY(row.y);
                for (LivingEntity e : c.enemies(up(here, 1.2), r + 1.5)) {
                    Vector v = e.getLocation().toVector().subtract(here.toVector());
                    if (Math.abs(v.dot(dir)) > 1 + e.getWidth() / 2 || Math.abs(v.dot(side)) > r + e.getWidth() / 2 || v.getY() > 3 || v.getY() < -3 || !row.hurt.add(e.getUniqueId())) continue;
                    if (c.hit(e, s.damage(), third(i + 1))) e.setVelocity(e.getVelocity().add(dir.clone().multiply(0.16)));
                }
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        ECLIPSE
    // =====================================================================================

    private static final Color GOLD = Color.fromRGB(0xFFD24A);

    /** Six Suns: a wheel of light turns behind your shoulders with six suns on it, and one after the other flies where you look. */
    private boolean sixSuns(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int many = Math.max(1, Math.min(24, s.duration())), every = 5;
        double r = Math.max(0.4, s.radius()), fast = 2.4, size = 0.78;
        Act a = act(c).self();
        Location mid = hub(p);
        // (all of it is behind them: the others see it, and they see the suns come over their shoulders)
        List<TextDisplay> wheel = a.keep(d().screen(mid, flat(p.getLocation()), LightFont.Pic.SUNWHEEL, 0, GOLD, 235, 0f, 4.6f, 4, 0));
        List<TextDisplay> back = a.keep(d().screen(mid, flat(p.getLocation()), LightFont.Pic.CORONA, 0, t.primary(), 150, 0f, 7.6f, 5, 0));
        List<Prop> suns = new ArrayList<>();
        List<TextDisplay> crowns = new ArrayList<>();
        List<Ray> tails = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            suns.add(a.thing(Thing.SUN, rack(p, i, many, 0), size).grow(4));
            crowns.add(face(a, rack(p, i, many, 0), LightFont.Pic.CORONA, t.primary(), 245, size * 2.1, 4));
        }
        c.sound(p.getLocation(), t.cast(), 1.1f, 1.3f);
        c.sound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.7f);
        int flight = (int) Math.ceil(s.range() / fast);
        Location[] at = new Location[many];
        Vector[] dir = new Vector[many];
        boolean[] done = new boolean[many];
        a.go(many * every + flight + 24, k -> {
            if (k <= many * every + 2) {
                Location h = hub(p);
                Vector f = flat(p.getLocation());
                shift(wheel, h, Displays.WITH_THEM);
                shift(back, h, Displays.WITH_THEM);
                if (k % 2 == 0) {
                    d().lean(wheel, f, k * 0.09f, 4.6f, 235, 2);
                    d().lean(back, f, -k * 0.06f, 7.6f, 150, 2);
                }
            } else if (k == many * every + 3) {
                d().over(wheel, 6);
                d().over(back, 6);
            }
            for (int i = 0; i < many; i++) {
                if (done[i]) continue;
                int age = k - (i + 1) * every;
                Prop x = suns.get(i);
                TextDisplay crown = crowns.get(i);
                if (age < 0) {
                    Location to = rack(p, i, many, k);
                    x.to(to, Displays.WITH_THEM);
                    shift(crown, to, Displays.WITH_THEM);
                    if (k % 4 == 0) face(crown, k * 0.12, size * 2.1, 245, 4);
                    continue;
                }
                if (age == 0) {
                    at[i] = rack(p, i, many, k);
                    dir[i] = way(at[i], look(c, s.range()));
                    x.size(size * 1.7, 3);
                    face(crown, 3, size * 3.6, 255, 3);
                    tails.add(a.ray(at[i], t.primary(), 235));
                    c.sound(at[i], Sound.ENTITY_BLAZE_SHOOT, 0.9f, 1.2f + i * 0.08f);
                    d().flash(at[i], Color.WHITE, 1.8f, 5);
                }
                Location next = at[i].clone().add(dir[i].clone().multiply(fast)), wall = wall(at[i], next);
                Location to = wall == null ? next : wall;
                boolean hits = wall != null || age >= flight || !line(c, at[i], to, 0.55).isEmpty();
                if (hits && wall == null && age < flight) {
                    // (it goes off at whoever it hit, not a step behind them)
                    LivingEntity e = nearest(c, at[i], fast + 1.5, o -> true);
                    if (e != null) to = middle(e);
                }
                x.to(to, 1);
                shift(crown, to, 1);
                Ray tail = tails.get(i);
                double behind = Math.min(5.5, (age + 1) * fast - 2);
                tail.aim(to.clone().subtract(dir[i].clone().multiply(behind)), dir[i], behind, size * 1.15, 1);
                d().spark(t, at[i], to, t.accent(), 230, 0.34f, 7);
                at[i] = to;
                if (!hits) continue;
                done[i] = true;
                x.burst();
                d().remove(crown);
                tail.aim(to, dir[i], 0.1, 0.005, 1);
                nova(a, to, r, i);
                for (LivingEntity e : c.enemies(to, r)) c.hit(e, s.damage(), third(i + 1));
            }
        });
        return true;
    }

    /** The middle of the wheel behind the caster's shoulders. */
    private static Location hub(Player p) { return up(p.getLocation(), 1.55).subtract(flat(p.getLocation()).multiply(0.95)); }

    /** Where one of the suns is on that wheel. */
    private static Location rack(Player p, int i, int many, int k) {
        double w = i * TAU / many + k * 0.045;
        return hub(p).add(right(flat(p.getLocation())).multiply(Math.cos(w) * 1.72)).add(0, Math.sin(w) * 1.72, 0).subtract(flat(p.getLocation()).multiply(0.12));
    }

    /** One of the six suns goes off: its corona bursts, and where it hit the ground a sun burns on it and fire leaps out. */
    private void nova(Act a, Location at, double r, int n) {
        Cast c = a.c;
        Theme t = c.theme();
        d().flash(at, Color.WHITE, 3.2f, 5);
        d().blast(at, t, (float) (r * 1.9), 10);
        d().burst(at, t, c.n(6), 1.7, 10);
        d().pulse(at, GOLD, 0.6f, 20f, 235, 7, 1, 9);
        TextDisplay crown = d().sign(at, LightFont.Pic.CORONA, Displays.lit(t.primary(), 0.2), 255, Displays.faceTf(0f, (float) r * 0.8f), Display.Billboard.CENTER, 13);
        face(crown, 1.4, r * 4.2, 30, 9);
        Location g = ground(at, 3);
        if (at.getY() - g.getY() < 2.6) {
            List<TextDisplay> sun = d().carpet(up(g, 0.07), LightFont.Pic.SUNWHEEL, t.primary(), 245, n * 0.5f, (float) (r * 2.6), 3, 40);
            later(c, 17, () -> d().over(sun, 6));
            Prop arch = a.standing(Thing.SOLAR_ARCH, up(g, -0.1), 2.6, yaw(n * 1.9));
            arch.stretch(2.6, 0.1, 2.6, 0);
            later(c, 1, () -> arch.stretch(3, 3.4, 3, 4));
            later(c, 9, () -> arch.stretch(3.4, 0.05, 3, 6));
            later(c, 16, arch::burst);
        }
        c.sound(at, t.impact(), 0.8f, 1.3f);
    }

    /**
     * Ring of Fire: a small eclipse hangs over the place where you look, and a wall of fire closes in under it, with arches of fire that leap
     * out of it like on the sun.
     */
    private boolean ringOfFire(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c), sun = up(at, 7);
        double r0 = Math.max(1.5, s.radius()), size = 2.7;
        int dur = Math.max(10, s.duration()), many = d().real() ? 16 : 0, arches = 5;
        Vector toEye = way(sun, p.getEyeLocation()), side = right(toEye);
        Act a = act(c);
        Prop star = a.thing(Thing.SUN, sun, size).grow(6);
        Location shade = sun.clone().add(toEye.clone().multiply(size * 0.16));
        Prop moon = a.thing(Thing.MOON, shade.clone().add(side.clone().multiply(size * 1.5)), size * 1.09).grow(6);
        moon.to(shade, 14);
        TextDisplay crown = face(a, sun, LightFont.Pic.CORONA, t.primary(), 255, size * 1.9, 8), crown2 = face(a, sun, LightFont.Pic.CORONA, GOLD, 215, size * 1.75, 8), silk = face(a, sun, LightFont.Pic.STREAMERS, t.accent(), 200, size * 3.4, 12);
        List<TextDisplay> fire = new ArrayList<>(), heat = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            fire.add(a.flame(round(at, r0, i * TAU / many), LightFont.Pic.CROWN, i % 2 == 0 ? t.primary() : Displays.lit(t.primary(), 0.25), 2.5f, 3.3f));
            heat.add(a.flame(round(at, r0 - 0.35, (i + 0.5) * TAU / many), LightFont.Pic.CROWN, Displays.lit(GOLD, 0.45), 1.5f, 1.3f));
        }
        // light falls from the edge of the sun onto the ring: a cage of rays
        List<Ray> cage = new ArrayList<>();
        for (int i = 0; i < 8; i++) cage.add(a.ray(sun, i % 2 == 0 ? t.primary() : GOLD, 150));
        List<TextDisplay> sigil = a.keep(d().carpet(up(at, 0.08), LightFont.Pic.SUNWHEEL, t.primary(), 235, 0f, (float) (r0 * 2.05), 8, 0));
        a.keep(d().floor(up(at, 0.05), Displays.VOID_BLACK, 185, (float) (r0 * 2), 0));
        List<Prop> arch = new ArrayList<>();
        for (int i = 0; i < arches; i++) {
            Prop x = a.standing(Thing.SOLAR_ARCH, at, 2.8, yaw(0));
            x.stretch(2.8, 0.02, 2.8, 0);
            arch.add(x);
        }
        a.keep(d().glare(sun, t.accent(), 6.5f, 14, dur + 8));
        c.sound(at, t.cast(), 1.2f, 0.7f);
        c.sound(at, Sound.BLOCK_BEACON_ACTIVATE, 1f, 0.6f);
        Set<UUID> inside = new HashSet<>();
        a.go(dur + 30, k -> {
            if (k == dur + 7) {
                star.burst();
                moon.burst();
                for (TextDisplay x : new TextDisplay[]{crown, crown2, silk}) if (x != null) d().remove(x);
                sunburst(a, at, r0);
                blow(c, tower(c, at, Math.max(2.5, r0 * 0.5), 1.5, 4), at, s.finaleDamage(), true, 0.8, 0.4);
                return;
            }
            if (k > dur) {
                if (k == dur + 1) {
                    // the eclipse falls
                    Location low = up(at, 1);
                    star.to(low, 6);
                    moon.to(low, 6);
                    shift(crown, low, 6);
                    shift(crown2, low, 6);
                    shift(silk, low, 6);
                    d().over(fire, 5);
                    d().over(heat, 5);
                    for (Ray x : cage) x.aim(sun, Fx.up(), 0.1, 0.005, 3);
                    d().spread(sigil, k * 0.03f + 2f, (float) (r0 * 2.05), 255, 6);
                }
                return;
            }
            double r = r0 + (0.9 - r0) * k / dur;
            for (LivingEntity e : tower(c, at, r0 + 2, 1.5, 4)) {
                if (flatDistance(e.getLocation(), at) <= r + 0.4) inside.add(e.getUniqueId());
                if (inside.contains(e.getUniqueId())) fence(c, e, at, Math.max(1.1, r));
            }
            if (k % 2 == 0) {
                for (int i = 0; i < fire.size(); i++) {
                    Location hot = round(at, r, i * TAU / many + k * 0.035), low = round(at, Math.max(0.3, r - 0.35), (i + 0.5) * TAU / many + k * 0.035);
                    // (not right before the caster's eyes)
                    shift(fire.get(i), up(hot, close(p, hot, 2.1) ? -0.4 : 1.62), 2);
                    shift(heat.get(i), up(low, 0.63), 2);
                }
                for (int i = 0; i < cage.size(); i++) {
                    double w = i * TAU / cage.size() + k * 0.035;
                    cage.get(i).between(round(sun, size * 0.42, w), up(round(at, r, w), 0.2), 0.16, 2);
                }
                if (k % 4 == 0 || !d().real()) ring(up(at, 0.15), r, k * 0.15, t.primary(), 1.4f);
                d().sprite(t, up(round(at, r, rnd().nextDouble(TAU)), rnd().nextDouble(0.2, 2.6)), t.accent(), 230, 0.3f, 9);
            }
            if (k % 8 == 0) {
                face(crown, k * 0.05, size * (k % 16 == 0 ? 2.05 : 1.85), 255, 8);
                face(crown2, -k * 0.07, size * (k % 16 == 0 ? 1.75 : 1.9), 215, 8);
                face(silk, k * 0.012, size * 3.4, 200, 8);
                d().spread(sigil, k * 0.03f, (float) (r * 2.05), 235, 8);
                // the flames flicker
                for (int i = 0; i < fire.size(); i++) if (fire.get(i) != null && fire.get(i).isValid()) d().animate(fire.get(i), Displays.pictureTf(new Quaternionf(), 2.3f + rnd().nextFloat() * 0.5f, 2.8f + rnd().nextFloat() * 1.3f, 2), 7, 1);
            }
            for (int i = 0; i < arches; i++) {
                // one arch after the other leaps out of the ring and falls back
                int beat = (k + i * 5) % 25;
                Prop x = arch.get(i);
                if (beat == 1) {
                    double w = i * TAU / arches + rnd().nextDouble(0.9) + k * 0.035;
                    if (close(p, round(at, r, w), 3)) w += 2.2;
                    x.to(up(round(at, r, w), -0.15), 0).turn(yaw(-w), 0);
                }
                if (beat == 3) x.stretch(3.4, 3.8, 3, 7);
                if (beat == 13) x.stretch(3.9, 0.02, 3, 8);
            }
            if (k % 10 == 0) {
                d().shockwave(up(at, 0.3), t, r, 0.4, c.n(10), 7, 0.22f);
                d().pulse(sun, t.primary(), 2f, 26f, 210, 8, 1, 10);
                c.sound(at, Sound.ITEM_FIRECHARGE_USE, 0.8f, 0.6f + k / (float) dur * 0.6f);
                for (LivingEntity e : tower(c, at, r + 0.6, 1.5, 4)) c.hit(e, s.damage(), third(k / 10));
            }
        });
        return true;
    }

    /** The eclipse has fallen: a pillar of sunfire, a corona that rolls over the ground, and arches of fire all around. */
    private void sunburst(Act a, Location at, double r) {
        Cast c = a.c;
        Theme t = c.theme();
        boolean inside = close(c.player(), at, 4.5);
        impact(c, up(at, 1), 2);
        d().flash(up(at, 1.2), Color.WHITE, 6f, 7);
        d().strike(at, t.primary(), t.accent(), 1.1f, 14, 9);
        for (TextDisplay x : new TextDisplay[]{d().pillar(at, t.primary(), 210, 3.4f, 22f, 3, 18), d().pillar(at, Color.WHITE, 240, 1.4f, 24f, 2, 14)}) if (inside) a.theirs(x);
        d().shockwave(up(at, 0.3), t, 0.4, r, c.n(18), 9, 0.3f);
        rolls(a, at, r, 11);
        for (int i = 0; i < 6; i++) {
            Location foot = up(round(at, r * 0.5, i * TAU / 6), -0.15);
            Prop x = a.standing(Thing.SOLAR_ARCH, foot, 3.4, yaw(-i * TAU / 6 + 0.5));
            x.stretch(3, 0.05, 3, 0);
            if (close(c.player(), foot, 2.6)) x.notFor(c.player());
            int first = 1 + i % 3;
            later(c, first, () -> x.stretch(3.8, 4.8, 3.4, 5));
            later(c, first + 9, () -> x.stretch(4.6, 0.02, 3.4, 8));
        }
        c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 0.7f);
        c.sound(at, Sound.ENTITY_BLAZE_SHOOT, 1.4f, 0.5f);
    }

    /** Two coronas roll over the ground, out of a place. */
    private void rolls(Act a, Location at, double r, int ticks) {
        Theme t = a.c.theme();
        for (int i = 0; i < 2; i++) {
            List<TextDisplay> x = a.keep(d().carpet(up(at, 0.12 + i * 0.05), LightFont.Pic.CORONA, i == 0 ? t.primary() : GOLD, 255, i, (float) (r * 0.7), 1, ticks + 5));
            int n = i;
            later(a.c, 2, () -> d().spread(x, 2.2f - 4.4f * n, (float) (r * (4.4 - n)), 24, ticks));
        }
    }

    /**
     * Totality: it turns dark, a giant sun and a giant moon rise and meet in the sky before you, and in their shadow spokes of fire sweep over
     * a burning wheel on the ground, until the diamond ring flashes and the sun's fire comes down.
     */
    private boolean totality(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location base = ground(p.getLocation(), 20);
        double r = Math.max(2, s.radius()), size = 17, moonly = size * 1.09, wide = moonly * 0.94;
        int dur = Math.max(20, s.duration()), meet = 26, many = 4;
        // (it stands where the caster looks, so high that it is over everything, and so far that they see it without looking up much)
        Vector f = flat(p.getLocation()), side = right(f);
        Location top = base.clone().add(f.clone().multiply(27)).add(0, 21, 0);
        Vector here = way(top, up(base, 1.6));
        Location shade = top.clone().add(here.clone().multiply(size * 0.16));
        Act a = act(c);
        Prop sun = a.thing(Thing.SUN, top.clone().add(side.clone().multiply(34)).subtract(0, 27, 0), size);
        Prop moon = a.thing(Thing.MOON, shade.clone().subtract(side.clone().multiply(34)).subtract(0, 27, 0), moonly);
        List<TextDisplay> sky = new ArrayList<>();
        List<Ray> spokes = new ArrayList<>(), hearts = new ArrayList<>(), beams = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            spokes.add(a.ray(up(base, 0.4), i % 2 == 0 ? t.primary() : GOLD, 235));
            hearts.add(a.ray(up(base, 0.4), Color.WHITE, 250));
            beams.add(a.ray(top, i % 2 == 0 ? t.primary() : GOLD, 130));
        }
        List<TextDisplay> flames = new ArrayList<>();
        if (d().real()) for (int i = 0; i < many * 3; i++) flames.add(a.flame(up(base, -2), LightFont.Pic.CROWN, i % 3 == 0 ? Displays.lit(GOLD, 0.65) : i % 3 == 1 ? Displays.lit(GOLD, 0.35) : Displays.lit(t.primary(), 0.4), 1.9f, 2.1f + 0.35f * (i % 3)));
        TextDisplay dark = a.keep(d().floor(up(base, 0.05), Displays.VOID_BLACK, 200, (float) (r * 1.9), 0));
        List<TextDisplay> wheel = a.keep(d().carpet(up(base, 0.08), LightFont.Pic.SUNWHEEL, t.primary(), 245, 0f, (float) (r * 2.1), meet, 0));
        List<TextDisplay> rim = a.keep(d().carpet(up(base, 0.11), LightFont.Pic.CORONA, GOLD, 90, 0f, (float) (r * 3.9), meet, 0));
        Prop[] arch = new Prop[4];
        for (int i = 0; i < arch.length; i++) (arch[i] = a.standing(Thing.SOLAR_ARCH, base, 4.4, yaw(0))).stretch(4.4, 0.02, 4.4, 0);
        Map<UUID, Integer> last = new HashMap<>();
        // the edge of the moon, as it is seen from below
        Vector out = right(here), top2 = out.clone().crossProduct(here).normalize(), high = top2.getY() < 0 ? top2.multiply(-1) : top2;
        BiFunction<Double, Double, Location> edge = (w, near) -> shade.clone().add(out.clone().multiply(Math.cos(w) * wide * 0.5)).add(high.clone().multiply(Math.sin(w) * wide * 0.5)).add(here.clone().multiply(near));
        c.sound(base, Sound.BLOCK_BEACON_ACTIVATE, 1.6f, 0.5f);
        c.sound(base, t.cast(), 1.6f, 0.4f);
        engine.night(base, 80, meet + dur + 10);
        a.go(meet + dur + 34, k -> {
            if (k <= meet && k % 2 == 0) {
                // up in an arc, one from each side, until one is in front of the other
                double u = k / (double) meet, w = Math.PI / 2 * u;
                sun.to(top.clone().add(side.clone().multiply(34 * Math.cos(w))).subtract(0, 27 * (1 - Math.sin(w)), 0), 2);
                moon.to(shade.clone().subtract(side.clone().multiply(34 * Math.cos(w))).subtract(0, 27 * (1 - Math.sin(w)), 0), 2);
            }
            if (k == meet) {
                sky.add(face(a, top, LightFont.Pic.STREAMERS, Color.fromRGB(0xFFF2D6), 235, wide * 3.9, 10));
                sky.add(face(a, top, LightFont.Pic.CORONA, t.primary(), 255, wide * 1.98, 6));
                sky.add(face(a, top, LightFont.Pic.CORONA, GOLD, 225, wide * 1.9, 6));
                a.keep(d().glare(top, t.primary(), 42f, 6, dur + 6));
                d().pulse(top, t.accent(), 6f, 260f, 240, 12, 1, 14);
                d().flash(top, Color.WHITE, 24f, 8);
                c.sound(base, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.4f, 0.4f);
            }
            int t2 = k - meet;
            if (t2 < 1) return;
            if (t2 <= dur) {
                double turn = t2 * TAU / 26 / many * 1.05, long_ = r * Math.min(1, t2 / 8.0);
                for (int i = 0; i < many; i++) {
                    double w = turn + i * TAU / many;
                    Vector spoke = new Vector(Math.cos(w), 0, Math.sin(w));
                    if (t2 % 2 == 0) {
                        spokes.get(i).aim(up(base, 0.45), spoke, long_, 1.25, 2);
                        hearts.get(i).aim(up(base, 0.45), spoke, long_, 0.3, 2);
                        beams.get(i).between(edge.apply(Math.atan2(spoke.dot(f) * -1, spoke.dot(out)), 0.0), up(round(base, long_, w), 0.4), 0.55, 2);
                        for (int j = 0; j < 3 && !flames.isEmpty(); j++) shift(flames.get(i * 3 + j), up(round(base, long_ * (0.36 + 0.3 * j), w), 1.05 + 0.17 * j), 2);
                    }
                    if (t2 % 4 == i) d().sprite(t, up(round(base, rnd().nextDouble(1, long_ + 1), w), 0.5), t.accent(), 230, 0.35f, 10);
                }
                if (t2 % 10 == 1) {
                    boolean beat = t2 % 20 == 1;
                    d().spread(wheel, (float) -(turn + 0.63), (float) (r * 2.1), 245, 10);
                    d().spread(rim, (float) (turn * 0.5), (float) (r * (beat ? 4.1 : 3.8)), 90, 10);
                    if (!sky.isEmpty()) {
                        face(sky.get(0), t2 * 0.004, wide * (beat ? 4.1 : 3.8), 235, 10);
                        face(sky.get(1), t2 * 0.02, wide * (beat ? 2.12 : 1.96), 255, 10);
                        face(sky.get(2), -t2 * 0.026, wide * (beat ? 1.88 : 1.98), 225, 10);
                    }
                }
                for (int i = 0; i < arch.length; i++) {
                    int beat = (t2 + i * 8) % 32;
                    if (beat == 1) {
                        double w = rnd().nextDouble(TAU);
                        arch[i].to(up(ground(up(round(base, r * rnd().nextDouble(0.55, 1.02), w), 1), 4), -0.2), 0).turn(yaw(-w), 0);
                    }
                    if (beat == 3) arch[i].stretch(5, 5.8, 4.4, 9);
                    if (beat == 16) arch[i].stretch(5.8, 0.02, 4.4, 10);
                }
                // whoever a spoke passes is burnt by it
                for (LivingEntity e : tower(c, base, long_, 2, 5)) {
                    Location l = e.getLocation();
                    double far = Math.max(0.8, flatDistance(l, base)), own = Math.atan2(l.getZ() - base.getZ(), l.getX() - base.getX());
                    double off = Math.abs(Math.IEEEremainder(own - turn, TAU / many)) * far;
                    Integer then = last.get(e.getUniqueId());
                    if (off > 0.75 + e.getWidth() / 2 || then != null && t2 - then < 6 || a.count(e, 22) == 0) continue;
                    last.put(e.getUniqueId(), t2);
                    if (c.hit(e, s.damage(), then == null || t2 % 4 == 0)) d().flash(middle(e), t.accent(), 1.2f, 5);
                }
                if (t2 % 10 == 0) {
                    d().shockwave(up(base, 0.3), t, 0.5, r, c.n(12), 10, 0.26f);
                    d().pulse(top, t.primary(), 30f, 105f, 220, 9, 1, 11);
                    c.sound(base, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.5f);
                    for (LivingEntity e : tower(c, base, r, 3, 8)) c.hit(e, s.damage(), false);
                }
                return;
            }
            int end = t2 - dur;
            if (end == 1) {
                for (List<Ray> all : List.of(spokes, hearts, beams)) for (Ray x : all) x.aim(up(base, 0.4), Fx.up(), 0.1, 0.005, 4);
                d().over(flames, 5);
                c.sound(base, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2f, 0.6f);
            }
            // the last light runs along the edge of the moon, and then the diamond ring
            if (end <= 5) d().flash(edge.apply(2.5 - end * 0.36, 1.5), Color.WHITE, 5f + end, 9);
            if (end == 6) {
                Location diamond = edge.apply(0.5, 2.0);
                d().flash(diamond, Color.WHITE, 30f, 12);
                d().glare(diamond, Color.WHITE, 52f, 2, 18);
                d().pulse(top, Color.WHITE, 20f, 190f, 245, 10, 1, 12);
            }
            if (end == 7) {
                // the sun's fire comes down
                Ray wide1 = a.ray(top, t.primary(), 235), wide2 = a.ray(top, Color.WHITE, 250);
                if (close(p, base, 5)) for (Ray x : new Ray[]{wide1, wide2}) x.notFor(p);
                wide1.between(top, base, 7, 1);
                wide2.between(top, base, 3, 1);
                later(c, 5, () -> {
                    wide1.between(top, base, 0.05, 9);
                    wide2.between(top, base, 0.02, 7);
                });
                sunburst(a, base, r);
                rolls(a, up(base, 0.1), r * 1.4, 16);
                for (int i = 0; i < 6; i++) d().strike(round(base, r * 0.55, i * TAU / 6), t.primary(), Color.WHITE, 1.2f, 16, 11);
                impact(c, up(base, 1), 3);
                d().shockwave(up(base, 0.4), t, 0.5, r, c.n(26), 10, 0.36f);
                c.sound(base, Sound.ENTITY_GENERIC_EXPLODE, 1.8f, 0.5f);
                d().over(wheel, 14);
                d().over(rim, 8);
                blow(c, tower(c, base, r, 3, 8), base, s.finaleDamage(), true, 1.0, 0.45);
            }
            if (end == 12) {
                // and they part again: the day comes back
                if (dark != null) d().over(List.of(dark), 12);
                sun.size(0.2, 14);
                moon.size(0.2, 12);
                for (TextDisplay x : sky) face(x, 2, 0.4, 60, 12);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        REAPER
    // =====================================================================================

    /** Harvest: a scythe comes down far in front of you, sweeps back to your feet and drags along whoever it catches. */
    private boolean harvest(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation()), side = right(f);
        double r = Math.max(1, s.radius()), far = Math.max(3, s.range()), size = r * 2.7;
        Location feet = p.getLocation();
        // (not through a wall)
        Location end = feet.clone().add(f.clone().multiply(far)), wall = wall(up(feet, 1.2), up(end, 1.2));
        double reach = wall == null ? far : Math.max(2.5, flatDistance(wall, feet) - 0.4);
        int down = 5, sweep = 12;
        // (its handle goes up over the caster)
        Vector handle = f.clone().multiply(0.62).setY(-0.78);
        Quaternionf low = axes(side.clone().multiply(-1), handle);
        Location first = step(feet.clone().add(f.clone().multiply(reach)));
        Act a = act(c).self();
        Prop scythe = a.thing(Thing.SCYTHE, up(first, 6), size, axes(side.clone().multiply(-1), f.clone().multiply(0.5).setY(0.9))).hold(-0.17f, 0.36f, 0);
        scythe.to(up(first, 0.6), down).turn(low, down);
        c.sound(first, t.cast(), 1.2f, 0.6f);
        List<LivingEntity> caught = new ArrayList<>();
        Location[] at = {first.clone()};
        a.go(down + sweep + 6, k -> {
            if (k == down) {
                c.sound(first, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.5f);
                d().cracks(up(first, 0.05), t, (float) (r * 1.6), 26);
            }
            int t2 = k - down;
            if (t2 < 0) return;
            if (t2 <= sweep) {
                double u = t2 / (double) sweep;
                Location next = step(p.getLocation().add(f.clone().multiply(reach + (2 - reach) * u * u * (3 - 2 * u))));
                scythe.to(up(next, 0.6), 1);
                for (int i = 0; i < 2; i++) d().sprite(t, up(next, 0.4).add(side.clone().multiply(some(r))), i == 0 ? t.accent() : t.primary(), 220, 0.32f, 9);
                if (t2 % 3 == 0) d().over(d().crescent(up(next, 0.7), f.clone().multiply(-1), t, (float) (r * 1.7), 0f), 5);
                double from = at[0].toVector().subtract(feet.toVector()).dot(f), to = next.toVector().subtract(feet.toVector()).dot(f);
                for (LivingEntity e : c.enemies(up(next, 1), r + 2.5)) {
                    Vector v = e.getLocation().toVector().subtract(feet.toVector());
                    double ahead = v.dot(f);
                    if (caught.contains(e) || Math.abs(v.dot(side)) > r + e.getWidth() / 2 || ahead > from + 1 || ahead < to - 0.9 || Math.abs(v.getY() - (next.getY() - feet.getY())) > 2.6) continue;
                    if (!c.hit(e, s.damage())) continue;
                    caught.add(e);
                    c.sound(middle(e), Sound.ITEM_TRIDENT_HIT, 1f, 0.8f);
                }
                for (LivingEntity e : caught) if (there(e)) carry(c, e, next.clone().add(side.clone().multiply(e.getLocation().toVector().subtract(next.toVector()).dot(side) * 0.8)), 1.3);
                at[0] = next;
                return;
            }
            if (t2 == sweep + 3) {
                // and once more, with the blade turned around
                scythe.turn(axes(side, handle), 2);
                Location m = up(at[0], 1);
                d().over(d().crescent(m, f, t, (float) (r * 1.9), 0.15f), 7);
                impact(c, m, 0.9);
                c.sound(m, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.7f);
                for (LivingEntity e : caught) {
                    if (there(e) && e.getWorld() == m.getWorld() && middle(e).distanceSquared(m) < 36 && c.hit(e, s.damage())) e.setVelocity(f.clone().multiply(0.35).setY(0.25));
                }
            }
        });
        return true;
    }

    /** Last Candle: it burns down over somebody's head, and then death brings them to you. */
    private boolean lastCandle(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int dur = Math.max(5, s.duration());
        Act a = act(c).self();
        Prop candle = a.thing(Thing.CANDLE, over(e), 1.3).hold(0, -0.5f, 0).grow(5);
        TextDisplay light = a.keep(d().roundOrb(up(over(e), 1.35), Color.fromRGB(0xBFEFF5), 1.4f, 255, 0));
        light.setTeleportDuration(Displays.WITH_THEM);
        c.sound(over(e), t.cast(), 1f, 1.2f);
        c.sound(over(e), Sound.ITEM_FIRECHARGE_USE, 0.6f, 1.5f);
        a.go(dur + 8, k -> {
            if (k <= dur) {
                if (!there(e) || e.getWorld() != p.getWorld()) {
                    a.end();
                    return;
                }
                double left = 1 - 0.86 * k / dur;
                candle.to(over(e), Displays.WITH_THEM);
                if (k % 4 == 0) candle.stretch(1.3, 1.3 * left, 1.3, 4);
                light.teleport(up(over(e), 1.3 * left + 0.12));
                if (k % 5 == 0) {
                    light.setInterpolationDelay(0);
                    light.setInterpolationDuration(4);
                    light.setTransformation(Displays.roundTf(1.15f + rnd().nextFloat() * 0.6f));
                    d().sprite(t, up(over(e), 1.3 * left + 0.2), t.primary(), 220, 0.2f, 9);
                }
                if (k % 20 == 0) c.sound(over(e), Sound.BLOCK_BELL_RESONATE, 0.9f, 0.6f);
                if (k == dur - 8) c.sound(over(e), Sound.ENTITY_WARDEN_HEARTBEAT, 1.2f, 0.7f);
            }
            if (k == dur) {
                Location was = e.getLocation(), m = middle(e);
                candle.burst();
                d().remove(light);
                d().smoke(up(over(e), 0.4), t.secondary(), 1.2f, 18);
                c.sound(m, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.8f);
                d().wraith(was, t, 4f, 20);
                if (!c.hit(e, s.damage())) return;
                if (!there(e)) return;
                // to a place right in front of the caster, face to face
                Vector f = flat(p.getLocation());
                Location goal = reach(e, p.getLocation(), f, 2.2 + e.getWidth() / 2);
                if (goal == null) return;
                goal.setDirection(f.clone().multiply(-1));
                dismount(e);
                if (!e.teleport(goal)) return;
                engine.soften(e);
                d().wraith(goal, t, 5f, 26);
                d().over(d().crescent(middle(e), f, t, 3f, 0.7f), 8);
                impact(c, middle(e), 1.1);
                c.sound(goal, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
                c.sound(goal, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.5f);
            }
        });
        return true;
    }

    /** Right above somebody's head. */
    private static Location over(LivingEntity e) { return e.getLocation().add(0, e.getHeight() + 0.35, 0); }

    /** Death Walks: he steps out where you look, goes from one to the next and swings his scythe. */
    private boolean deathWalks(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location[] at = {spot(c)};
        double r = Math.max(1.5, s.radius()), tall = 5.4;
        int dur = Math.max(10, s.duration());
        double[] face = {angle(flat(c.player().getLocation()).multiply(-1))};
        Act a = act(c);
        Prop death = a.standing(Thing.GHOST, up(at[0], -1), tall, yaw(face[0])).grow(9);
        death.to(at[0], 9);
        Prop scythe = a.thing(Thing.SCYTHE, hand(at[0], face[0], tall), tall * 1.1, blade(face[0], 1.2)).hold(0.09f, -0.26f, 0).grow(9);
        d().floor(up(at[0], 0.05), Displays.VOID_BLACK, 200, 4.5f, 26);
        for (int i = 0; i < 6; i++) d().smoke(up(at[0], 0.4 + i * 0.6).add(some(1), 0, some(1)), t.secondary(), 2.2f, 22);
        c.sound(at[0], Sound.BLOCK_BELL_RESONATE, 1.8f, 0.4f);
        c.sound(at[0], t.cast(), 1.4f, 0.4f);
        UUID[] before = {null};
        List<LivingEntity> held = new ArrayList<>();
        Map<UUID, Location> where = new HashMap<>();
        a.go(dur + 6, k -> {
            if (k > dur) return;
            int beat = k % 10;
            // whoever he has cut stands still for a moment: they know who that is
            for (LivingEntity e : held) if (there(e) && e.getWorld() == at[0].getWorld()) hold(c, e, where.get(e.getUniqueId()));
            if (beat == 1) {
                // on to the next one: the closest who wasn't the last
                LivingEntity next = nearest(c, at[0], 12, e -> !e.getUniqueId().equals(before[0]));
                if (next == null) next = nearest(c, at[0], 12, e -> true);
                if (next != null) {
                    before[0] = next.getUniqueId();
                    Vector to = next.getLocation().toVector().subtract(at[0].toVector()).setY(0);
                    double far = to.length();
                    if (far > 1e-3) face[0] = angle(to);
                    if (far > r * 0.6) at[0] = step(at[0].clone().add(to.multiply((far - r * 0.5) / far)));
                }
                death.to(at[0], 7).turn(yaw(face[0]), 5);
                scythe.to(hand(at[0], face[0], tall), 7).turn(blade(face[0], 1.5), 6);
                c.sound(at[0], Sound.ENTITY_PHANTOM_FLAP, 1f, 0.5f);
            }
            if (beat == 8) {
                scythe.turn(blade(face[0], 0), 2);
                c.sound(at[0], Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.7f, 0.45f);
            }
            if (k % 3 == 0) d().sprite(t, up(at[0], 0.3).add(some(1.2), 0, some(1.2)), t.secondary(), 190, 0.5f, 14);
            if (beat == 0) {
                scythe.turn(blade(face[0], -1.7), 2);
                Vector f = new Vector(Math.sin(face[0]), 0, Math.cos(face[0]));
                d().over(d().crescent(up(at[0], 1.1).add(f.clone().multiply(r * 0.5)), f, t, (float) (r * 1.9), 0f), 8);
                ring(up(at[0], 0.15), r, k * 0.3, t.accent(), 1.3f);
                held.clear();
                for (LivingEntity e : tower(c, at[0], r, 2, 5)) {
                    if (!c.hit(e, s.damage(), third(k / 10))) continue;
                    held.add(e);
                    where.put(e.getUniqueId(), e.getLocation());
                    d().burst(middle(e), t, c.n(5), 1.2, 9);
                }
            }
        });
        return true;
    }

    /** Where Death's hands are: right in front of him. */
    private static Location hand(Location at, double face, double tall) { return at.clone().add(Math.sin(face) * 1.7, tall * 0.42, Math.cos(face) * 1.7); }

    /** How Death holds his scythe: its head this far to his left (radians), and low. */
    private static Quaternionf blade(double face, double left) {
        double w = face + left;
        Vector out = new Vector(Math.sin(w), -0.22, Math.cos(w)), on = new Vector(Math.sin(w + Math.PI / 2), 0, Math.cos(w + Math.PI / 2));
        return axes(on, out);
    }

    // =====================================================================================
    //                                        VAMPIRE
    // =====================================================================================

    /** Swarm of Bats: you are many bats, fly where you look and bite everyone on the way. */
    private boolean swarm(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int dur = Math.max(4, s.duration()), many = 11;
        double r = Math.max(0.6, s.radius());
        dismount(p);
        Location from = up(p.getLocation(), 1);
        Act a = act(c).self().hide(true);
        List<Prop> bats = new ArrayList<>();
        for (int i = 0; i < many; i++) bats.add(a.thing(Thing.BAT, from, 0.75 + (i % 3) * 0.16, yaw(p.getLocation().getDirection())));
        d().burst(from, t, c.n(12), 1.8, 10);
        d().smoke(from, t.secondary(), 2.2f, 12);
        c.sound(from, Sound.ENTITY_PHANTOM_FLAP, 1.4f, 1.4f);
        c.sound(from, t.cast(), 1f, 1.5f);
        Set<UUID> bitten = new HashSet<>();
        a.go(dur, k -> {
            Vector look = p.getEyeLocation().getDirection();
            fly(p, look.clone().multiply(0.66).setY(look.getY() * 0.66 + 0.03));
            Location m = up(p.getLocation(), 0.9);
            for (int i = 0; i < many; i++) {
                double w = k * (0.32 + 0.02 * i) + i * 2.4, wide = 0.75 + 0.5 * ((i * 7) % 5) / 4.0;
                Location to = m.clone().add(Math.cos(w) * wide, Math.sin(k * 0.45 + i * 1.7) * 0.7, Math.sin(w) * wide);
                bats.get(i).to(to, 2).turn(yaw(look).rotateY((float) Math.sin(w) * 0.5f).rotateZ((float) Math.cos(w) * 0.35f), 2);
            }
            if (k % 3 == 0) c.sound(m, Sound.ENTITY_PHANTOM_FLAP, 0.8f, 1.5f);
            if (k % 2 == 0) d().sprite(t, m.clone().add(some(0.8), some(0.8), some(0.8)), t.primary(), 200, 0.22f, 10);
            for (LivingEntity e : c.enemies(m, r)) {
                if (!bitten.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                Location at = middle(e);
                c.sound(at, Sound.ENTITY_PHANTOM_BITE, 1.2f, 1.1f);
                d().burst(at, t, c.n(8), 1.3, 9);
                for (int i = 0; i < 5; i++) d().spark(t, at, m.clone().add(some(0.5), some(0.5), some(0.5)), t.primary(), 235, 0.26f, 6);
            }
        });
        a.last(() -> {
            if (!p.isOnline()) return;
            Location m = up(p.getLocation(), 1);
            d().burst(m, t, c.n(10), 1.4, 9);
            d().smoke(m, t.secondary(), 1.8f, 11);
            c.sound(m, Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.9f);
        });
        return true;
    }

    /** Buried Alive: a coffin rises around somebody and shuts; when it opens again you feel better, and they don't. */
    private boolean buriedAlive(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int dur = Math.max(14, s.duration());
        Location at = ground(e.getLocation(), 3);
        double size = Math.max(2.9, e.getHeight() * 1.55), w = angle(way(at, p.getLocation()).setY(0));
        if (Double.isNaN(w)) w = 0;
        Quaternionf turn = yaw(w);
        Vector front = new Vector(Math.sin(w), 0, Math.cos(w)), side = new Vector(Math.cos(w), 0, -Math.sin(w));
        Act a = act(c);
        Prop box = a.standing(Thing.COFFIN, up(at, -size), size, turn);
        // (its hinges are on its left)
        Location hinge = at.clone().add(side.clone().multiply(-0.27 * size)).add(front.clone().multiply(0.2 * size));
        Prop lid = a.thing(Thing.COFFIN_LID, up(hinge, -size), size, new Quaternionf(turn).rotateY(-2.1f)).hold(-0.27f, -0.5f, -0.03f);
        box.to(at, 6);
        lid.to(hinge, 6);
        d().cracks(up(at, 0.05), t, 3.4f, 40);
        c.sound(at, Sound.BLOCK_PISTON_EXTEND, 1.2f, 0.5f);
        c.sound(at, t.cast(), 1f, 0.7f);
        a.go(dur + 14, k -> {
            boolean here = there(e) && e.getWorld() == at.getWorld();
            if (k <= dur) {
                if (!here || flatDistance(e.getLocation(), at) > 6) {
                    a.end();
                    return;
                }
                hold(c, e, at);
            }
            if (k == 7) lid.turn(turn, 3);
            if (k == 10) {
                c.sound(at, Sound.BLOCK_CHEST_LOCKED, 1.4f, 0.5f);
                c.sound(at, Sound.BLOCK_IRON_DOOR_CLOSE, 1.2f, 0.5f);
                d().shockwave(up(at, 1), t, 0.6, 2, c.n(8), 6, 0.2f);
            }
            if (k > 10 && k < dur && k % 6 == 0) {
                // it shakes: somebody wants to get out
                box.turn(new Quaternionf(turn).rotateZ((float) some(0.09)), 2);
                lid.turn(new Quaternionf(turn).rotateZ((float) some(0.05)), 2);
                c.sound(at, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.6f, 0.7f);
                d().sprite(t, up(at, 0.3).add(some(0.8), 0, some(0.8)), t.primary(), 230, 0.3f, 10);
            }
            if (k == dur) {
                box.turn(turn, 1);
                lid.turn(new Quaternionf(turn).rotateY(-2.3f), 3);
                c.sound(at, Sound.BLOCK_CHEST_LOCKED, 1.2f, 0.9f);
                c.sound(at, Sound.ENTITY_PHANTOM_BITE, 1.2f, 0.7f);
                impact(c, up(at, size * 0.5), 1);
                if (here && c.hit(e, s.damage())) {
                    e.setVelocity(front.clone().multiply(0.45).setY(0.25));
                    // their blood comes to the caster
                    for (int i = 0; i < 4; i++) {
                        Prop bat = a.thing(Thing.BAT, up(at, 1 + i * 0.3).add(some(0.5), 0, some(0.5)), 0.7, yaw(front));
                        bat.to(up(p.getLocation(), 1.1), 9 + i);
                    }
                    for (int i = 0; i < 8; i++) d().spark(t, up(at, 1.2), up(p.getLocation(), 1.1).add(some(0.4), some(0.4), some(0.4)), t.primary(), 235, 0.3f, 8 + i);
                }
            }
            if (k == dur + 7) {
                box.to(up(at, -size), 7);
                lid.to(up(hinge, -size), 7);
            }
        });
        return true;
    }

    /** Blood Chalice: a giant cup drinks from everyone around it, and then it tips over. */
    private boolean bloodChalice(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1.5, s.radius()), size = 5;
        int dur = Math.max(10, s.duration());
        Act a = act(c);
        Prop cup = a.standing(Thing.CHALICE, up(at, -size), size, yaw(0));
        cup.to(at, 9);
        a.keep(d().floor(up(at, 0.05), t.secondary(), 200, (float) (r * 1.7), 0));
        d().cracks(up(at, 0.05), t, (float) (r * 1.2), 30);
        c.sound(at, t.cast(), 1.6f, 0.6f);
        c.sound(at, Sound.BLOCK_BELL_RESONATE, 1f, 0.5f);
        Location rim = up(at, size * 0.86);
        a.go(dur + 16, k -> {
            if (k <= dur) {
                if (k % 4 == 0) {
                    ring(up(at, 0.12), r, -k * 0.08, t.primary(), 1.3f);
                    cup.turn(yaw(k * 0.03), 4);
                }
                for (LivingEntity e : tower(c, at, r, 2, 5)) {
                    if (flatDistance(e.getLocation(), at) > 2.4) pull(c, e, up(at, 1), 0.07);
                    // a thread of blood from each of them into the cup
                    if (k % 3 == 0) d().spark(t, middle(e).add(some(0.2), some(0.4), some(0.2)), rim.clone().add(some(1), 0, some(1)), k % 2 == 0 ? t.primary() : t.accent(), 235, 0.34f, 7);
                }
                if (k % 10 == 0) {
                    for (LivingEntity e : tower(c, at, r, 2, 5)) {
                        if (!c.hit(e, s.damage(), true)) continue;
                        Vector v = way(middle(e), rim);
                        d().beam(middle(e), v, middle(e).distance(rim), t.primary(), 200, 0.12f, 7);
                    }
                    d().pulse(rim, t.accent(), 1f, 12f, 200, 7, 1, 9);
                    c.sound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.6f + 0.4f * k / dur);
                }
                return;
            }
            if (k == dur + 1) {
                LivingEntity e = nearest(c, at, r, x -> true);
                // (over whoever stands there, but not over the caster)
                Vector v = e == null || flatDistance(e.getLocation(), at) < 1.5 ? flat(p.getLocation()) : away(at, e);
                cup.turn(axes(right(v), Fx.up()).rotateX(1.75f), 6);
                c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 1.8f, 0.5f);
            }
            if (k == dur + 7) {
                for (int i = 0; i < 7; i++) d().cracks(round(at, r * 0.62 * (i == 0 ? 0 : 1), i * TAU / 6).add(0, 0.05, 0), t, (float) r, 34);
                impact(c, up(at, 0.8), 2.2);
                d().shockwave(up(at, 0.3), t, 0.5, r * 1.1, c.n(22), 10, 0.36f);
                c.sound(at, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 1.6f, 0.5f);
                for (LivingEntity e : blow(c, tower(c, at, r, 2, 5), at, s.finaleDamage(), true, 0.7, 0.35)) d().spark(t, middle(e), up(p.getLocation(), 1.1), t.primary(), 235, 0.36f, 9);
            }
        });
        return true;
    }
}
