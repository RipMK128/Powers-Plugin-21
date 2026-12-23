package com.mythicpowers.ability;

import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads.Thing;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** The abilities of Cipher, Pandora, Aeon, Grimoire, Echo, Alchemist and Miasma (2.10.0). */
final class Arcane extends Moves {

    Arcane(AbilityEngine engine) {
        super(engine);
    }

    @Override
    boolean cast(Cast c) {
        int slot = c.slot();
        return switch (c.power()) {
            case CIPHER -> slot == 1 ? savePoint(c) : slot == 2 ? cutAndPaste(c) : format(c);
            case PANDORA -> slot == 1 ? loadedDice(c) : slot == 2 ? jackInTheBox(c) : allEvils(c);
            case AEON -> slot == 1 ? pendulum(c) : slot == 2 ? yesterday(c) : strokeOfMidnight(c);
            case GRIMOIRE -> slot == 1 ? paperCuts(c) : slot == 2 ? slammedShut(c) : theLastWord(c);
            case ECHO -> slot == 1 ? ricochet(c) : slot == 2 ? stolenVoice(c) : crescendo(c);
            case ALCHEMIST -> slot == 1 ? chainReaction(c) : slot == 2 ? shrinkingBrew(c) : midasTouch(c);
            case MIASMA -> slot == 1 ? wasps(c) : slot == 2 ? plagueToad(c) : creepingFog(c);
            default -> false;
        };
    }

    // =====================================================================================
    //                                        CIPHER
    // =====================================================================================

    /** Save Point: enemies are saved where they stand, and a little later they are loaded again: back there, and hurt. */
    private boolean savePoint(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        List<LivingEntity> all = ahead(c, s.range(), 0.55, 5);
        if (all.isEmpty()) return c.miss("no target in sight");
        int load = Math.max(4, s.duration());
        Act a = act(c);
        record Saved(LivingEntity who, Location at, Prop disk, List<TextDisplay> ring) {}
        List<Saved> saved = new ArrayList<>();
        for (LivingEntity e : all) {
            Location at = e.getLocation();
            a.keep(d().person(at, t.accent(), 0));
            Prop disk = a.thing(Thing.DISK, at.clone().add(0, e.getHeight() + 0.75, 0), 0.95).grow(4);
            List<TextDisplay> ring = a.keep(d().screen(up(at, 0.12), Fx.up(), LightFont.Pic.GRID, 0, t.accent(), 235, 0f, 2.3f, 4, 0));
            saved.add(new Saved(e, at, disk, ring));
            d().flash(up(at, 1), t.accent(), 1.8f, 6);
            pixels(c, up(at, 1), 5);
            c.sound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 1.2f, 1.6f);
        }
        a.go(load + 2, k -> {
            if (k < load) {
                for (Saved x : saved) {
                    if (k % 2 == 0) x.disk.turn(yaw(k * 0.22), 2);
                    // the loading bar: a ring that gets smaller until it is time
                    if (k % 4 == 0) d().hang(x.ring, up(x.at, 0.12 + 1.7 * k / load), Fx.up(), 0f, 2.3f, 235, 4);
                }
                if (k % 10 == 0) for (Saved x : saved) c.sound(x.at, Sound.BLOCK_NOTE_BLOCK_BIT, 0.9f, 0.8f + 0.8f * k / load);
                return;
            }
            if (k > load) return;
            for (Saved x : saved) {
                LivingEntity e = x.who;
                x.disk.burst();
                if (!there(e) || e.getWorld() != x.at.getWorld() || e.getLocation().distanceSquared(x.at) > 128 * 128) continue;
                Location was = e.getLocation(), m = middle(e);
                if (!c.hit(e, s.damage())) continue;
                pixels(c, m, 8);
                d().ghost(was, t.primary(), 9);
                Vector v = up(x.at, 1).toVector().subtract(m.toVector());
                if (v.length() > 0.6) d().beam(m, v, v.length(), t.accent(), 220, 0.18f, 8);
                if (there(e)) {
                    dismount(e);
                    // (somebody may have built something there in the meantime)
                    Location back = fits(e, x.at, 1) ? x.at.clone() : room(e, x.at);
                    if (back != null) {
                        back.setYaw(was.getYaw());
                        back.setPitch(was.getPitch());
                        if (e.teleport(back)) engine.soften(e);
                    }
                }
                impact(c, up(x.at, 1), 1);
                pixels(c, up(x.at, 1), 10);
                c.sound(x.at, t.impact(), 1.3f, 1.1f);
                c.sound(x.at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.5f);
            }
        });
        return true;
    }

    /** Broken squares of light: something is copied, moved or erased. */
    private void pixels(Cast c, Location at, int many) {
        Theme t = c.theme();
        for (int i = 0; i < many; i++) {
            Location l = at.clone().add(some(0.7), some(1), some(0.7));
            d().spark(t, l, l.clone().add(some(0.8), some(0.8), some(0.8)), i % 3 == 0 ? t.primary() : t.accent(), 235, 0.3f, 8);
        }
    }

    /** Cut and Paste: a box is cut out of the world in front of you, and everyone in it is pasted behind your back. */
    private boolean cutAndPaste(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation()), side = right(f);
        double half = Math.max(0.8, s.radius()), long_ = Math.max(2, s.range()), high = 3.2, near = 1.1;
        Location base = p.getLocation().add(f.clone().multiply(near));
        int cut = 9;
        Act a = act(c);
        List<Ray> frame = frame(a, t.accent());
        box(frame, base, f, side, half, long_, high, 0.02, 1);
        Prop one = a.thing(Thing.SCISSOR, base, 2.2), two = a.thing(Thing.SCISSOR, base, 2.2);
        c.sound(base, Sound.BLOCK_NOTE_BLOCK_BIT, 1.2f, 1.2f);
        Vector left = side.clone().multiply(-1);
        a.go(cut + 12, k -> {
            if (k == 1) box(frame, base, f, side, half, long_, high, 0.1, 3);
            if (k <= cut) {
                // along the edge on the right, snip, snip, snip
                double u = k / (double) cut, open = k % 3 == 0 ? 0.05 : k % 3 == 1 ? 0.55 : 0.3;
                Location at = base.clone().add(side.clone().multiply(half)).add(f.clone().multiply(long_ * u)).add(0, 1.1, 0);
                one.to(at, 1).turn(axes(left, Fx.up()).rotateX((float) open), 1);
                two.to(at, 1).turn(axes(left, Fx.up()).rotateX((float) -open).rotateZ((float) Math.PI), 1);
                if (k % 3 == 0) c.sound(at, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.5f, 1.4f);
                d().sprite(t, at.clone().add(some(0.2), some(1.2), some(0.2)), t.accent(), 235, 0.26f, 9);
                return;
            }
            if (k == cut + 1) {
                one.gone(3);
                two.gone(3);
                Location over = p.getLocation(), paste = over.clone().subtract(f.clone().multiply(near + long_ * 0.55));
                boolean any = false;
                for (LivingEntity e : c.enemies(base.clone().add(f.clone().multiply(long_ / 2)).add(0, high / 2, 0), Math.hypot(long_ / 2, half) + 2)) {
                    Vector v = e.getLocation().toVector().subtract(base.toVector());
                    double ahead = v.dot(f), aside = v.dot(side);
                    if (ahead < -0.4 || ahead > long_ + 0.4 || Math.abs(aside) > half + e.getWidth() / 2 || v.getY() > high || v.getY() < -1.5) continue;
                    Location was = e.getLocation(), m = middle(e);
                    if (!c.hit(e, s.damage())) continue;
                    any = true;
                    pixels(c, m, 7);
                    if (!there(e)) continue;
                    // in the same order, but behind the caster
                    Location goal = null;
                    for (double w = 1; w > 0.05 && goal == null; w -= 0.3) {
                        Location test = over.clone().subtract(f.clone().multiply(near + ahead * 0.55 * w + 0.5)).add(side.clone().multiply(aside * w));
                        if (wall(up(over, 1), up(test, 1)) == null) goal = room(e, step(test));
                    }
                    if (goal == null) continue;
                    goal.setYaw(was.getYaw());
                    goal.setPitch(was.getPitch());
                    dismount(e);
                    if (!e.teleport(goal)) continue;
                    engine.soften(e);
                    impact(c, up(goal, 1), 0.8);
                    pixels(c, up(goal, 1), 7);
                }
                box(frame, paste.subtract(f.clone().multiply(long_ * 0.2)), f, side, half, long_ * 0.62, high, any ? 0.16 : 0.05, 2);
                c.sound(base, t.cast(), 1.2f, 1.3f);
                c.sound(over, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.2f, 1.2f);
                c.sound(over, t.impact(), 1f, 0.9f);
            }
        });
        return true;
    }

    /** The twelve edges of a box made of light. */
    private static List<Ray> frame(Act a, Color color) {
        List<Ray> out = new ArrayList<>();
        for (int i = 0; i < 12; i++) out.add(a.ray(a.c.player().getLocation(), color, 240));
        return out;
    }

    /** Puts them around a box that begins at the middle of its near bottom edge and goes `ahead`. */
    private static void box(List<Ray> edges, Location base, Vector ahead, Vector side, double half, double long_, double high, double wide, int ticks) {
        int n = 0;
        for (int i = -1; i <= 1; i += 2) for (int y = 0; y < 2; y++) edges.get(n++).aim(up(base, y * high).add(side.clone().multiply(i * half)), ahead, long_, wide, ticks);
        for (int z = 0; z < 2; z++) for (int y = 0; y < 2; y++) edges.get(n++).aim(up(base, y * high).add(ahead.clone().multiply(z * long_)).subtract(side.clone().multiply(half)), side, 2 * half, wide, ticks);
        for (int i = -1; i <= 1; i += 2) for (int z = 0; z < 2; z++) edges.get(n++).aim(base.clone().add(side.clone().multiply(i * half)).add(ahead.clone().multiply(z * long_)), Fx.up(), high, wide, ticks);
    }

    /** Format: a cube of light, and a scanner that erases a little of everyone in it each time it runs through. */
    private boolean format(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius()), high = r * 1.5;
        int dur = Math.max(10, s.duration());
        Vector x = new Vector(1, 0, 0), z = new Vector(0, 0, 1);
        Location corner = at.clone().subtract(z.clone().multiply(r));
        Act a = act(c);
        List<Ray> frame = frame(a, t.accent());
        box(frame, corner, z, x, r, 2 * r, 0.1, 0.05, 1);
        a.keep(d().screen(up(at, 0.12), Fx.up(), LightFont.Pic.GRID, 0, t.accent(), 215, 0f, (float) (2 * r / 0.94), 6, 0));
        List<TextDisplay> scan = a.keep(d().screen(up(at, 0.16), Fx.up(), LightFont.Pic.GRID, 0, t.primary(), 245, 0f, (float) (2 * r / 0.94), 4, 0));
        Ray[] line = {a.ray(at, t.primary(), 250), a.ray(at, t.primary(), 250)};
        c.sound(at, t.cast(), 1.6f, 0.6f);
        c.sound(at, Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 1.6f);
        Set<UUID> inside = new HashSet<>();
        a.go(dur, k -> {
            if (k == 1) box(frame, corner, z, x, r, 2 * r, high, 0.13, 6);
            int run = (k - 1) / 10, step = (k - 1) % 10 + 1, way = run % 3;
            boolean back = run % 2 == 1;
            double u = back ? 1 - step / 10.0 : step / 10.0;
            // from below to above, from the left to the right, from the front to the back
            Vector normal = way == 0 ? Fx.up() : way == 1 ? x : z;
            Location mid = way == 0 ? up(at, high * u) : up(at, high / 2).add(normal.clone().multiply(r * (2 * u - 1)));
            if (step == 1) for (TextDisplay q : scan) q.setTeleportDuration(0);
            d().hang(scan, mid, normal, 0f, (float) (2 * r / 0.94), 245, 1);
            if (way == 0) {
                line[0].aim(mid.clone().subtract(x.clone().multiply(r)).subtract(z.clone().multiply(r)), x, 2 * r, 0.3, 1);
                line[1].aim(mid.clone().subtract(x.clone().multiply(r)).add(z.clone().multiply(r)), x, 2 * r, 0.3, 1);
            } else {
                Vector other = way == 1 ? z : x;
                for (int i = 0; i < 2; i++) line[i].aim(mid.clone().add(0, i == 0 ? -high / 2 + 0.1 : high / 2, 0).subtract(other.clone().multiply(r)), other, 2 * r, 0.3, 1);
            }
            if (step == 5) c.sound(at, Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.2f + 0.1f * run);
            for (LivingEntity e : c.enemies(up(at, high / 2), r * 1.9)) {
                Vector v = e.getLocation().toVector().subtract(at.toVector());
                double far = Math.max(Math.abs(v.getX()), Math.abs(v.getZ()));
                if (v.getY() > high + 0.5 || v.getY() < -2 || far > r + 1.6) continue;
                if (far < r - 0.2) inside.add(e.getUniqueId());
                if (!inside.contains(e.getUniqueId())) continue;
                if (far > r - 0.8) {
                    Vector in = new Vector(Math.abs(v.getX()) > r - 0.8 ? -Math.signum(v.getX()) : 0, 0, Math.abs(v.getZ()) > r - 0.8 ? -Math.signum(v.getZ()) : 0);
                    push(c, e, in.multiply(0.3 + (far - r + 0.8) * 0.4).setY(Math.min(0.1, e.getVelocity().getY())));
                }
                if (step == 10 && c.hit(e, s.damage(), true)) pixels(c, middle(e), 6);
            }
            if (step == 10) c.sound(at, Sound.BLOCK_NOTE_BLOCK_BIT, 1.4f, 0.6f + 0.1f * run);
        });
        a.last(() -> {
            for (int i = 0; i < 14; i++) d().spark(t, up(at, rnd().nextDouble(high)).add(some(r), 0, some(r)), up(at, rnd().nextDouble(high)).add(some(r), 0, some(r)), i % 2 == 0 ? t.accent() : t.primary(), 235, 0.4f, 10);
            c.sound(at, t.impact(), 1.4f, 0.8f);
        });
        return true;
    }

    // =====================================================================================
    //                                       PANDORA
    // =====================================================================================

    /** Loaded Dice: a giant die bounces three times, each time with a shock wave. */
    private boolean loadedDice(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.8, s.radius()), size = 1.7;
        Location from = up(p.getEyeLocation(), -0.2), goal = spot(c);
        Vector way = goal.toVector().subtract(p.getLocation().toVector()).setY(0);
        double far = Math.max(1.5, way.length());
        way = way.lengthSquared() < 1e-3 ? flat(p.getLocation()) : way.normalize();
        Vector dir = way;
        // the third bounce is where you look, the two before it on the way there
        Location[] hop = {from, step(level(p, dir, far * 0.52)), step(level(p, dir, far * 0.8)), goal};
        int[] time = {0, 8, 14, 19};
        double[] arc = {0, 2.6, 1.5, 0.9};
        Act a = act(c);
        Prop die = a.thing(Thing.DIE, from, size, yaw(rnd().nextDouble(TAU)));
        Quaternionf spin = new Quaternionf();
        Vector axis = right(dir).multiply(-1);
        c.sound(from, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.1f, 0.8f);
        Set<UUID> hurt = new HashSet<>();
        a.go(time[3] + 14, k -> {
            if (k > time[3]) {
                if (k == time[3] + 9) die.gone(4);
                return;
            }
            int leg = k <= time[1] ? 1 : k <= time[2] ? 2 : 3;
            double u = (k - time[leg - 1]) / (double) (time[leg] - time[leg - 1]);
            Location a0 = leg == 1 ? hop[0] : up(hop[leg - 1], size / 2), b = up(hop[leg], size / 2);
            Location now = a0.clone().add(b.clone().subtract(a0).toVector().multiply(u)).add(0, Math.sin(Math.PI * u) * arc[leg], 0);
            // end over end, and flat on one side when it lies still
            if (k == time[3]) spin.set(yaw(dir));
            else spin.rotateLocalX(0).premul(new Quaternionf().rotationAxis(0.72f - leg * 0.12f, (float) axis.getX(), 0.18f, (float) axis.getZ()));
            die.to(now, 1).turn(spin, 1);
            if (k % 2 == 0) d().sprite(t, now, Color.fromRGB(java.awt.Color.HSBtoRGB(k * 0.09f, 0.6f, 1f) & 0xFFFFFF), 230, 0.4f, 10);
            if (k != time[leg]) return;
            Location at = hop[leg];
            d().shockwave(up(at, 0.2), t, 0.3, r, c.n(12), 8, 0.28f);
            d().burst(up(at, 0.6), t, c.n(8), 1.8, 10);
            d().cracks(up(at, 0.05), t, (float) (r * 1.1), 26);
            c.sound(at, Sound.BLOCK_ANVIL_LAND, 0.8f, 1.1f + leg * 0.15f);
            c.sound(at, t.impact(), 1f, 0.8f + leg * 0.2f);
            for (LivingEntity e : tower(c, at, r, 1.5, 3)) {
                if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                impact(c, middle(e), 0.9);
                e.setVelocity(e.getVelocity().add(away(at, e).multiply(0.4)).setY(Math.max(0.3, e.getVelocity().getY())));
            }
        });
        return true;
    }

    private static Location level(Player p, Vector dir, double far) { return p.getLocation().add(dir.clone().multiply(far)); }

    /** What a music box plays before something jumps out of it. */
    private static final float[] SONG = {0.94f, 1.05f, 1.19f, 1.41f, 1.19f, 0.94f, 0.94f, 1.05f, 1.19f, 0.94f, 1.41f, 1.59f};

    /** Jack-in-the-Box: a music box plays its song, and then the jester jumps out. */
    private boolean jackInTheBox(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1, s.radius()), size = 1.9;
        int jump = Math.max(6, s.duration());
        double w = angle(way(at, c.player().getLocation()).setY(0));
        Act a = act(c);
        Prop box = a.standing(Thing.JACKBOX, at, size, yaw(w)).grow(4);
        Prop[] in = new Prop[2];
        a.keep(d().floor(up(at, 0.05), t.primary(), 150, (float) (r * 1.6), 0));
        a.go(jump + 26, k -> {
            if (k < jump) {
                if (k % 2 == 1) c.sound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1.4f, SONG[k / 2 % SONG.length]);
                if (k > jump / 2 && k % 2 == 0) box.turn(yaw(w + some(0.12)).rotateZ((float) some(0.12)), 2);
                if (k % 4 == 0) d().sprite(t, up(at, size + 0.2).add(some(0.5), 0, some(0.5)), k % 8 == 0 ? t.primary() : t.accent(), 230, 0.3f, 12);
                return;
            }
            if (k == jump) {
                box.turn(yaw(w), 1);
                in[0] = a.standing(Thing.SPRING, up(at, size * 0.45), 1.1, yaw(0));
                in[1] = a.thing(Thing.JESTER, up(at, size * 0.6), 1.2, yaw(w));
                in[0].stretch(1.2, 3, 1.2, 3);
                in[1].to(up(at, size * 0.45 + 3.5), 3).size(2.9, 3);
                impact(c, up(at, 1.6), 1.8);
                d().shockwave(up(at, 0.3), t, 0.4, r, c.n(18), 8, 0.32f);
                for (int i = 0; i < c.n(10); i++) {
                    Location l = up(at, 2);
                    d().spark(t, l, l.clone().add(some(3), rnd().nextDouble(0.5, 3), some(3)), Color.fromRGB(java.awt.Color.HSBtoRGB(i * 0.17f, 0.65f, 1f) & 0xFFFFFF), 235, 0.36f, 14);
                }
                c.sound(at, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1.4f, 1.3f);
                c.sound(at, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.6f, 1.5f);
                for (LivingEntity e : blow(c, tower(c, at, r, 1.5, 4), at, s.damage(), true, 0.5, 0.75)) engine.soften(e);
                return;
            }
            // it swings on its spring
            int age = k - jump;
            double calm = Math.max(0, 1 - age / 20.0), high = 3 + Math.cos(age * 0.9) * 0.7 * calm, lean = Math.sin(age * 0.7) * 0.5 * calm;
            if (age % 2 == 0 && age < 18) {
                in[0].turn(yaw(w).rotateZ((float) lean), 2);
                in[0].stretch(1.2, high, 1.2, 2);
                Vector side = right(new Vector(Math.sin(w), 0, Math.cos(w)));
                in[1].to(up(at, size * 0.45 + high * Math.cos(lean) + 0.5).add(side.multiply(high * Math.sin(lean))), 2).turn(yaw(w).rotateZ((float) lean), 2);
            }
            if (age == 8) c.sound(at, Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 1.8f);
            if (age == 18) {
                in[1].to(up(at, size * 0.4), 4).size(0.3, 4);
                in[0].stretch(1, 0.2, 1, 4);
            }
        });
        return true;
    }

    /** All Evils: the box that should have stayed shut opens; everything flies out, and then the lid slams. */
    private boolean allEvils(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation());
        // (behind the caster: in front of them it would hide everybody)
        Location at = ground(p.getLocation().subtract(f.clone().multiply(2.4)), 6), me = ground(p.getLocation(), 6);
        double r = Math.max(2, s.radius()), size = 3.4;
        int dur = Math.max(10, s.duration());
        // (it is open toward whoever is in front of the caster)
        Quaternionf turn = yaw(f);
        Act a = act(c);
        a.standing(Thing.CASKET, at, size, turn).grow(5);
        Location hinge = up(at, size * (0.5 + 2.6 / 24)).subtract(f.clone().multiply(size * 7.6 / 24));
        Prop lid = a.thing(Thing.LID, hinge, size * 32 / 24.0, turn).grow(5);
        Location mouth = up(at, size * 0.62);
        a.keep(d().floor(up(me, 0.05), t.primary(), 170, (float) (r * 1.5), 0));
        c.sound(at, Sound.BLOCK_CHEST_LOCKED, 1.6f, 0.5f);
        c.sound(at, t.cast(), 1.6f, 0.5f);
        record Evil(TextDisplay what, LivingEntity at, int lands, int n) {}
        List<Evil> out = new ArrayList<>();
        LightFont.Pic[] faces = {LightFont.Pic.SKULL, LightFont.Pic.EYE, LightFont.Pic.SKULL};
        int[] n = {0};
        a.go(dur + 16, k -> {
            if (k == 4) lid.turn(new Quaternionf(turn).rotateX(-1.95f), 5);
            if (k <= dur) {
                if (k > 5 && k % 2 == 0) {
                    d().spark(t, mouth, mouth.clone().add(some(1.8), rnd().nextDouble(1.5, 4.5), some(1.8)), Color.fromRGB(java.awt.Color.HSBtoRGB(k * 0.043f, 0.6f, 1f) & 0xFFFFFF), 235, 0.4f, 13);
                    if (k % 6 == 0) d().smoke(mouth, t.secondary(), 1.8f, 20);
                }
                if (k == 6) d().pillar(mouth, t.primary(), 210, 1.6f, 12f, 4, dur - 4);
                if (k >= 5 && (k - 5) % 7 == 0) {
                    n[0]++;
                    int i = 0;
                    for (LivingEntity e : nearest(c, up(me, 1), r, 7)) {
                        TextDisplay face = d().glyph(mouth, faces[(n[0] + i) % 3], 0, Color.fromRGB(java.awt.Color.HSBtoRGB((n[0] * 0.21f + i * 0.13f) % 1f, 0.55f, 1f) & 0xFFFFFF), 1.6f, 2, 14);
                        if (face != null) d().glide(face, middle(e), 5, 1);
                        out.add(new Evil(face, e, k + 6, n[0]));
                        i++;
                    }
                    c.sound(mouth, Sound.ENTITY_VEX_CHARGE, 1.1f, 0.5f + rnd().nextFloat() * 0.8f);
                }
            }
            for (int i = 0; i < out.size(); i++) {
                Evil x = out.get(i);
                if (k < x.lands) {
                    if (x.what != null && x.what.isValid() && there(x.at) && x.at.getWorld() == at.getWorld()) x.what.teleport(middle(x.at));
                    continue;
                }
                out.remove(i--);
                if (x.what != null) d().over(List.of(x.what), 4);
                if (!there(x.at) || x.at.getWorld() != at.getWorld() || x.at.getLocation().distanceSquared(me) > (r + 5) * (r + 5)) continue;
                if (c.hit(x.at, s.damage(), third(x.n))) d().burst(middle(x.at), t, c.n(4), 1.1, 8);
            }
            if (k == dur + 1) {
                c.sound(at, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.6f, 0.5f);
                stream(c, mouth, r, 0.4, c.n(14), 8);
            }
            if (k > dur && k <= dur + 7) for (LivingEntity e : c.enemies(up(me, 1), r)) pull(c, e, up(at, 1), 0.32);
            if (k == dur + 6) lid.turn(turn, 2);
            if (k == dur + 8) {
                impact(c, up(at, size * 0.6), 2.6);
                d().shockwave(up(me, 0.3), t, 0.5, r, c.n(22), 10, 0.34f);
                c.sound(at, Sound.BLOCK_IRON_DOOR_CLOSE, 2f, 0.4f);
                c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.7f);
                blow(c, c.enemies(up(me, 1), r), at, s.finaleDamage(), true, 0.85, 0.42);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                         AEON
    // =====================================================================================

    /** Pendulum: a giant one hangs down out of nowhere and swings across in front of you. */
    private boolean pendulum(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation()), side = right(f);
        double wide = Math.max(0.8, s.radius()), far = Math.max(2, s.range()), long_ = 13, most = Math.asin(Math.min(0.95, far / long_)), size = 4.6;
        int swing = Math.max(6, s.duration());
        Location foot = ground(p.getLocation().add(f.clone().multiply(4)), 6), top = up(foot, long_ + 3.1);
        Act a = act(c);
        Quaternionf face = axes(side, Fx.up());
        Prop blade = a.thing(Thing.PENDULUM, top, size, face).hold(0, 0.5f - 0.34f, 0), rod = a.thing(Thing.ROD, top, 1, face).hold(0, 0.5f, 0);
        rod.stretch(0.9, long_ - 0.8, 0.9, 1);
        d().runeCircle(up(top, 0.3), t, 1.6, 6, swing + 10, 1.4f, 0);
        c.sound(foot, Sound.BLOCK_BELL_RESONATE, 1.6f, 0.6f);
        Set<UUID> hurt = new HashSet<>();
        Location[] was = {null};
        a.go(swing + 5, k -> {
            double u = Math.min(1, k / (double) swing), w = most * Math.cos(Math.PI * u) * (k > swing ? 0.96 : 1);
            Vector down = side.clone().multiply(-Math.sin(w)).add(new Vector(0, -Math.cos(w), 0));
            Location at = top.clone().add(down.clone().multiply(long_));
            Quaternionf turn = axes(side.clone().multiply(Math.cos(w)).add(new Vector(0, -Math.sin(w), 0)), down.clone().multiply(-1));
            blade.to(at, 1).turn(turn, 1);
            rod.turn(turn, 1);
            if (k > swing) return;
            if (k % 2 == 0) {
                d().sprite(t, at.clone().add(some(1), some(0.6), some(0.4)), t.primary(), 230, 0.4f, 10);
                d().ghost(at.clone().subtract(0, 1, 0), t.accent(), 4);
            }
            if (k == swing / 2 - 2) c.sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.8f, 0.4f);
            if (k == 1 || k == swing) c.sound(at, Sound.BLOCK_NOTE_BLOCK_HAT, 1.6f, k == 1 ? 0.6f : 0.8f);
            // (its edge is what cuts)
            Location edge = at.clone().add(down.clone().multiply(size * 0.42));
            if (was[0] != null) for (LivingEntity e : line(c, was[0], edge, wide)) {
                if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                Location m = middle(e);
                impact(c, m, 1.1);
                d().over(d().crescent(m, side, t, 3f, 1.2f), 7);
                c.sound(m, t.impact(), 1.4f, 0.8f);
                e.setVelocity(side.clone().multiply(0.7).setY(0.32));
            }
            was[0] = edge;
        });
        return true;
    }

    /** Yesterday: who you were for the last seconds comes running after you, the same way, through everyone who stands there now. */
    private boolean yesterday(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius());
        List<Location> path = new ArrayList<>();
        for (PowerManager.Snapshot x : plugin.powers().history(p, s.duration() * 50L)) if (x.loc().getWorld() == p.getWorld()) path.add(x.loc());
        if (path.isEmpty()) path.add(p.getLocation());
        path.add(p.getLocation());
        double long_ = 0;
        for (int i = 1; i < path.size(); i++) long_ += path.get(i).distance(path.get(i - 1));
        int run = 14;
        Act a = act(c);
        Set<UUID> hurt = new HashSet<>();
        c.sound(path.get(0), t.cast(), 1.4f, 1.2f);
        c.sound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1.2f, 0.6f);
        if (long_ < 2.5) {
            // you stood still: then yesterday stands right where you are, and steps out of you on every side
            Location at = p.getLocation();
            List<TextDisplay> all = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                TextDisplay x = a.keep(d().person(at, i % 2 == 0 ? t.primary() : t.accent(), 0));
                if (x != null) {
                    all.add(x);
                    d().glide(x, round(at, 3.2, i * TAU / 6), 8, 1);
                }
            }
            a.go(12, k -> {
                if (k <= 8) for (LivingEntity e : c.enemies(up(at, 1), 3.4 * k / 8)) catchUp(c, e, away(at, e), hurt);
                if (k % 2 == 0) ring(up(at, 0.15), 3.4 * Math.min(1, k / 8.0), k * 0.2, t.primary(), 1.4f);
            });
            return true;
        }
        TextDisplay me = a.keep(d().person(path.get(0), t.primary(), 0));
        d().flash(up(path.get(0), 1), t.accent(), 2f, 7);
        double total = long_;
        Location[] at = {path.get(0).clone()};
        a.go(run + 3, k -> {
            Location next = along(path, total * Math.min(1, k / (double) run));
            if (me != null && me.isValid()) {
                me.setTeleportDuration(1);
                me.teleport(next);
            }
            d().ghost(at[0], k % 2 == 0 ? t.primary() : t.secondary(), 11);
            d().spark(t, up(at[0], 1), up(next, 1), t.accent(), 230, 0.4f, 6);
            Vector dir = next.toVector().subtract(at[0].toVector());
            Vector on = dir.lengthSquared() < 1e-4 ? flat(p.getLocation()) : dir.normalize();
            for (LivingEntity e : line(c, up(at[0], 1), up(next, 1), r)) catchUp(c, e, on, hurt);
            if (k % 3 == 0) c.sound(next, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.8f + 0.03f * k);
            at[0] = next;
            if (k == run) {
                d().shockwave(up(next, 0.4), t, 1.8, 0.2, c.n(8), 6, 0.22f);
                c.sound(next, Sound.BLOCK_NOTE_BLOCK_BELL, 1.4f, 1.2f);
            }
        });
        return true;
    }

    private void catchUp(Cast c, LivingEntity e, Vector dir, Set<UUID> hurt) {
        if (!hurt.add(e.getUniqueId()) || !c.hit(e, c.spec().damage())) return;
        Location m = middle(e);
        impact(c, m, 1);
        c.sound(m, c.theme().impact(), 1.2f, 1.3f);
        e.setVelocity(dir.clone().setY(0).multiply(0.55).setY(0.3));
    }

    /** The place so many blocks further on a path. */
    private static Location along(List<Location> path, double far) {
        for (int i = 1; i < path.size(); i++) {
            Location a = path.get(i - 1), b = path.get(i);
            double step = a.distance(b);
            if (far <= step && step > 1e-6) return a.clone().add(b.clone().subtract(a).toVector().multiply(far / step));
            far -= step;
        }
        return path.get(path.size() - 1).clone();
    }

    /** Stroke of Midnight: the face of a giant clock; time is thick on it, and its hands sweep through everyone. */
    private boolean strokeOfMidnight(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius());
        int dur = Math.max(10, s.duration());
        double first = angle(way(at, c.player().getLocation()).setY(0)) + 0.4;
        Act a = act(c);
        a.keep(d().carpet(up(at, 0.08), LightFont.Pic.CLOCK, t.primary(), 255, (float) (first + Math.PI), (float) (r * 2.1), 7, 0));
        Prop[] hand = {a.thing(Thing.CLOCK_HAND, up(at, 0.75), r * 2, yaw(first)), a.thing(Thing.CLOCK_HAND, up(at, 1.05), r * 1.55, yaw(first + 2))};
        double[] fast = {TAU / 16, TAU / 27}, start = {first, first + 2};
        // (flat, or whoever stands in the middle couldn't be seen)
        hand[0].stretch(r * 2, r * 0.7, r * 2, 6);
        hand[1].stretch(r * 1.55, r * 0.6, r * 1.55, 6);
        c.sound(at, Sound.BLOCK_BELL_RESONATE, 2f, 0.4f);
        c.sound(at, t.cast(), 1.6f, 0.6f);
        List<Map<UUID, Integer>> last = List.of(new HashMap<>(), new HashMap<>());
        int[] n = {0};
        a.go(dur, k -> {
            for (int i = 0; i < 2; i++) hand[i].turn(yaw(start[i] - k * fast[i]), 1);
            if (k % 8 == 0) c.sound(at, Sound.BLOCK_NOTE_BLOCK_HAT, 1.5f, k % 16 == 0 ? 0.7f : 0.9f);
            if (k % 3 == 0) {
                double w = Math.PI / 2 - (start[0] - k * fast[0]);
                d().sprite(t, up(round(at, r * 0.9, w), 0.8), t.accent(), 230, 0.35f, 9);
            }
            if (k % 27 == 0) {
                d().pulse(up(at, 1), t.accent(), 1f, (float) (r * 8), 210, 10, 1, 12);
                c.sound(at, Sound.BLOCK_BELL_RESONATE, 1.4f, 0.5f);
            }
            for (LivingEntity e : tower(c, at, r, 2, 4)) {
                if (c.grip(e) > 0) engine.change(e, Attribute.MOVEMENT_SPEED, "midnight", -0.65, 6);
                Vector v = e.getLocation().toVector().subtract(at.toVector());
                double far = Math.max(0.7, Math.hypot(v.getX(), v.getZ())), own = Math.atan2(v.getX(), v.getZ());
                for (int i = 0; i < 2; i++) {
                    double now = start[i] - k * fast[i], off = Math.IEEEremainder(own - now, TAU), room = (0.45 + e.getWidth() / 2) / far;
                    // the hand has just gone over them, or is about to
                    if (off < -room || off > fast[i] + room || far > r * (i == 0 ? 1 : 0.8) + e.getWidth()) continue;
                    Integer then = last.get(i).get(e.getUniqueId());
                    if (then != null && k - then < TAU / fast[i] * 0.6) continue;
                    last.get(i).put(e.getUniqueId(), k);
                    int hit = a.count(e, Math.max(1, dur / 10));
                    if (hit == 0 || !c.hit(e, s.damage(), third(hit))) continue;
                    d().flash(middle(e), t.primary(), 1.7f, 6);
                    d().burst(middle(e), t, c.n(4), 1.1, 9);
                    c.sound(middle(e), t.impact(), 1.1f, i == 0 ? 1.2f : 0.8f);
                }
            }
        });
        a.last(() -> c.sound(at, Sound.BLOCK_BELL_RESONATE, 1.8f, 0.7f));
        return true;
    }

    // =====================================================================================
    //                                       GRIMOIRE
    // =====================================================================================

    /** Paper Cuts: pages fly out of your book, circle somebody and cut through them. */
    private boolean paperCuts(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int many = Math.max(1, Math.min(12, s.duration())), circle = 9, every = 5;
        Act a = act(c);
        List<Prop> pages = new ArrayList<>();
        Location hand = up(p.getLocation(), 1.2).add(flat(p.getLocation()).multiply(0.6));
        for (int i = 0; i < many; i++) pages.add(a.thing(Thing.PAGE, hand, 0.95, yaw(i)));
        c.sound(hand, Sound.ITEM_BOOK_PAGE_TURN, 1.6f, 1.1f);
        c.sound(hand, t.cast(), 0.9f, 1.4f);
        Vector[] dive = new Vector[many];
        a.go(circle + many * every + 7, k -> {
            if (!there(e) || e.getWorld() != hand.getWorld()) {
                a.end();
                return;
            }
            Location m = middle(e);
            for (int i = 0; i < many; i++) {
                int cut = circle + (i + 1) * every - 2;
                double w = k * 0.42 + i * TAU / many;
                Location orbit = m.clone().add(Math.cos(w) * 2.3, Math.sin(k * 0.2 + i * 2) * 0.7, Math.sin(w) * 2.3);
                Prop page = pages.get(i);
                if (k < cut) {
                    // first out of the book to them, then around and around
                    double u = Math.min(1, k / 6.0);
                    Location now = hand.clone().add(orbit.clone().subtract(hand).toVector().multiply(u));
                    page.to(now, 2).turn(yaw(-w).rotateX(0.5f).rotateZ((float) Math.sin(k * 0.6 + i) * 0.4f), 2);
                    if ((k + i) % 4 == 0) d().sprite(t, now, i % 2 == 0 ? t.primary() : t.secondary(), 220, 0.26f, 10);
                    continue;
                }
                if (k == cut) {
                    dive[i] = way(orbit, m);
                    // its edge goes first
                    page.to(m.clone().add(dive[i].clone().multiply(2.6)), 4).turn(axes(dive[i].getCrossProduct(Fx.up()).add(new Vector(0.001, 0, 0)), dive[i]), 1);
                    c.sound(m, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.1f, 1.5f + 0.15f * i);
                }
                if (k == cut + 2) {
                    d().over(d().crescent(m, dive[i], t, 2.3f, (float) some(1)), 6);
                    d().burst(m, t, c.n(4), 1.1, 9);
                    if (c.hit(e, s.damage(), third(i + 1))) c.sound(m, t.impact(), 0.9f, 1.2f);
                }
                if (k == cut + 5) page.gone(3);
            }
        });
        return true;
    }

    /** Slammed Shut: a giant book lies open where you look, and shuts on whoever stands on it. */
    private boolean slammedShut(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1, s.radius()), size = r * 2;
        int shut = Math.max(4, s.duration());
        double w = angle(way(at, c.player().getLocation()).setY(0));
        Act a = act(c);
        Location spine = up(at, size * 0.13);
        Prop left = a.thing(Thing.BOOK, spine, size, leaf(w, 0, 0.04)).grow(5), right = a.thing(Thing.BOOK, spine, size, leaf(w, 1, 0.04)).grow(5);
        c.sound(at, Sound.ITEM_BOOK_PAGE_TURN, 1.8f, 0.5f);
        c.sound(at, t.cast(), 1.2f, 0.7f);
        a.go(shut + 24, k -> {
            if (k < shut) {
                if (k % 2 == 0) d().sprite(t, up(at, 0.6).add(some(r), 0, some(r)), k % 4 == 0 ? t.primary() : t.secondary(), 225, 0.34f, 12);
                if (k == shut - 5) {
                    // it lifts its covers
                    left.turn(leaf(w, 0, 0.28), 4);
                    right.turn(leaf(w, 1, 0.28), 4);
                    c.sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.4f);
                }
                return;
            }
            if (k == shut) {
                left.turn(leaf(w, 0, 1.42), 2);
                right.turn(leaf(w, 1, 1.42), 2);
                return;
            }
            if (k == shut + 1) {
                Location m = up(at, 1.3);
                impact(c, m, 1.8);
                d().shockwave(up(at, 0.3), t, 0.4, r * 1.3, c.n(16), 8, 0.3f);
                for (int i = 0; i < 6; i++) d().smoke(m.clone().add(some(1), some(1.2), some(1)), Color.fromRGB(0xE9DFC4), 1.6f, 15);
                c.sound(at, Sound.BLOCK_IRON_DOOR_CLOSE, 1.6f, 0.5f);
                c.sound(at, t.impact(), 1.6f, 0.6f);
                Vector along = new Vector(Math.sin(w), 0, Math.cos(w));
                for (LivingEntity e : tower(c, at, r * 1.1, 1.2, 3)) {
                    Vector v = e.getLocation().toVector().subtract(at.toVector());
                    if (Math.abs(v.dot(along)) > r * 0.95 + e.getWidth() / 2 || !c.hit(e, s.damage())) continue;
                    // squeezed into the middle, and out again at the end
                    Vector in = along.clone().multiply(v.dot(along) >= 0 ? 0.35 : -0.35).subtract(right(along).multiply(v.dot(right(along)) * 0.3));
                    e.setVelocity(in.setY(0.28));
                }
            }
            if (k == shut + 10) {
                left.turn(leaf(w, 0, 0.6), 7);
                right.turn(leaf(w, 1, 0.6), 7);
            }
        });
        return true;
    }

    /** One half of the open book: this far shut (0 = it lies open, 1.57 = it stands upright). */
    private static Quaternionf leaf(double angle, int side, double shut) { return yaw(angle + side * Math.PI).rotateZ((float) shut); }

    /** The Last Word: a giant quill writes a rune around you; at the last stroke the word is spoken. */
    private boolean theLastWord(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = ground(c.player().getLocation(), 20);
        double r = Math.max(2, s.radius()), size = 6.5;
        int strokes = 12, each = Math.max(1, s.duration() / strokes);
        // a star with twelve points, written without lifting the quill; the twelfth stroke closes it
        Location[] point = new Location[strokes + 1];
        double first = angle(flat(c.player().getLocation())) + 0.13;
        for (int i = 0; i < point.length; i++) point[i] = round(at, r * 0.92, first + i * 5 * TAU / 12);
        Act a = act(c);
        Prop quill = a.standing(Thing.QUILL, up(point[0], 0.1), size, yaw(0).rotateZ(-0.25f)).grow(5);
        a.keep(d().floor(up(at, 0.05), t.secondary(), 150, (float) (r * 1.7), 0));
        List<Ray> ink = new ArrayList<>();
        c.sound(at, t.cast(), 1.4f, 0.6f);
        a.go(strokes * each + 11, k -> {
            int i = (k - 1) / each, step = (k - 1) % each + 1;
            if (i < strokes) {
                Location from = point[i], to = point[i + 1], now = from.clone().add(to.clone().subtract(from).toVector().multiply(step / (double) each));
                if (step == 1) {
                    ink.add(a.ray(up(from, 0.12), i % 2 == 0 ? t.primary() : t.accent(), 235));
                    c.sound(now, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.7f + 0.05f * i);
                }
                ink.get(i).between(up(from, 0.12), up(now, 0.12), 0.42, 1);
                quill.to(up(now, 0.1), 1);
                if (step % 2 == 0) quill.turn(yaw(k * 0.06).rotateZ(-0.25f + (float) Math.sin(k * 1.1) * 0.14f), 2);
                d().sprite(t, up(now, 0.3), t.accent(), 235, 0.34f, 10);
                if (step == each) {
                    // everyone inside feels the stroke
                    d().pulse(up(at, 0.8), t.primary(), 1f, (float) (r * 7), 190, 8, 1, 10);
                    c.sound(now, t.impact(), 1.1f, 0.8f + 0.06f * i);
                    for (LivingEntity e : tower(c, at, r, 3, 5)) if (c.hit(e, s.damage(), third(i + 1))) d().burst(middle(e), t, c.n(3), 1, 8);
                }
                return;
            }
            if (k == strokes * each + 1) {
                // (a breath before the word)
                quill.gone(6);
                c.sound(at, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.6f, 0.6f);
            }
            if (k == strokes * each + 5) {
                for (int j = 0; j < 12; j++) d().pillar(round(at, r * 0.92, first + j * TAU / 12), j % 2 == 0 ? t.primary() : t.accent(), 235, 0.5f, 7f, 3, 16);
                impact(c, up(at, 1), 2.6);
                d().shockwave(up(at, 0.3), t, 0.5, r, c.n(24), 10, 0.36f);
                c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, 0.8f);
                c.sound(at, Sound.ENTITY_EVOKER_CAST_SPELL, 1.8f, 0.5f);
                blow(c, tower(c, at, r, 3, 5), at, s.finaleDamage(), true, 0.75, 0.42);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                         ECHO
    // =====================================================================================

    /** Ricochet: a note that bounces off walls and the ground, always toward the closest enemy. */
    private boolean ricochet(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.4, s.radius()), fast = 1.3;
        int bounces = Math.max(0, s.duration());
        Vector[] dir = {p.getEyeLocation().getDirection().normalize()};
        Location at = p.getEyeLocation().add(dir[0].clone().multiply(0.6)).subtract(0, 0.25, 0);
        Act a = act(c);
        Prop note = a.thing(Thing.NOTE, at, 1.25, yaw(dir[0]));
        c.sound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 1.6f, 0.6f);
        c.sound(at, t.cast(), 0.6f, 1.6f);
        Set<UUID> hurt = new HashSet<>();
        int[] off = {0};
        a.go((int) Math.ceil(Math.max(2, s.range()) / fast), k -> {
            Location next = at.clone().add(dir[0].clone().multiply(fast));
            RayTraceResult hit = wallHit(at, next);
            if (hit != null) {
                Location b = hit.getHitPosition().toLocation(at.getWorld()).subtract(dir[0].clone().multiply(0.1));
                off[0]++;
                d().pulse(b, t.accent(), 0.4f, 13f, 230, 7, 1, 9);
                d().burst(b, t, c.n(5), 1.2, 9);
                c.sound(b, Sound.BLOCK_NOTE_BLOCK_PLING, 1.6f, (float) Math.min(2, 0.6 * Math.pow(1.26, off[0])));
                if (off[0] > bounces) {
                    note.burst();
                    a.end();
                    return;
                }
                Vector n = hit.getHitBlockFace() == null ? dir[0].clone().multiply(-1) : hit.getHitBlockFace().getDirection();
                Vector v = dir[0].clone().subtract(n.clone().multiply(2 * dir[0].dot(n)));
                LivingEntity e = nearest(c, b, 16, x -> !hurt.contains(x.getUniqueId()) && wall(b, middle(x)) == null);
                if (e != null) v = v.normalize().multiply(0.12).add(way(b, middle(e)).multiply(0.88));
                // (never back into the wall it came from)
                if (v.dot(n) < 0.05) v.add(n.clone().multiply(0.05 - v.dot(n)));
                dir[0] = v.normalize();
                next = b;
            }
            note.to(next, 1).turn(yaw(dir[0]).rotateZ((float) Math.sin(k * 0.9) * 0.3f), 1);
            d().sprite(t, at.clone().add(some(0.2), some(0.2), some(0.2)), k % 2 == 0 ? t.primary() : t.accent(), 230, 0.4f, 11);
            for (LivingEntity e : line(c, at, next, r)) {
                if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                Location m = middle(e);
                impact(c, m, 0.9);
                c.sound(m, t.impact(), 0.8f, 1.5f);
                e.setVelocity(dir[0].clone().multiply(0.4).setY(0.27));
            }
            at.setX(next.getX());
            at.setY(next.getY());
            at.setZ(next.getZ());
        });
        return true;
    }

    /** Stolen Voice: you take somebody's voice, and it screams right over their head. */
    private boolean stolenVoice(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        double r = Math.max(1, s.radius());
        int wait = Math.max(4, s.duration());
        Act a = act(c);
        Location over = e.getLocation().add(0, e.getHeight() + 1, 0);
        Prop mouth = a.thing(Thing.MOUTH, over, 0.6, yaw(way(over, p.getLocation()).setY(0)));
        mouth.size(1.7, wait);
        c.sound(over, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.6f, 1.8f);
        c.sound(p.getLocation(), Sound.BLOCK_CONDUIT_ACTIVATE, 1f, 1.4f);
        a.go(wait + 14, k -> {
            boolean here = there(e) && e.getWorld() == over.getWorld();
            if (k <= wait && (!here || p.getWorld() != over.getWorld())) {
                a.end();
                return;
            }
            if (here) {
                // (it stays over them, also while it screams)
                over.setX(e.getLocation().getX());
                over.setY(e.getLocation().getY() + e.getHeight() + 1);
                over.setZ(e.getLocation().getZ());
                mouth.to(over, Displays.WITH_THEM);
            }
            if (k <= wait) {
                mouth.turn(yaw(way(over, p.getLocation()).setY(0)), 3);
                // their voice leaves them
                if (k % 2 == 0) d().spark(t, middle(e).add(0, 0.6, 0), k % 4 == 0 ? over : up(p.getLocation(), 1.3), t.accent(), 230, 0.34f, 7);
            }
            if (k == wait) {
                for (int i = 0; i < 4; i++) d().pulse(over, i % 2 == 0 ? t.accent() : t.primary(), 0.5f, (float) (r * (6 + 2.5 * i)), 225, 8, 1 + 2 * i, 11 + 2 * i);
                impact(c, middle(e), 1.3);
                d().shockwave(up(e.getLocation(), 0.4), t, 0.4, r, c.n(16), 8, 0.3f);
                c.sound(over, t.cast(), 1.8f, 0.9f);
                c.sound(over, t.impact(), 1f, 1.3f);
                Location from = e.getLocation();
                Set<LivingEntity> all = new HashSet<>(c.enemies(middle(e), r));
                all.add(e);
                for (LivingEntity x : all) if (c.hit(x, s.damage())) x.setVelocity(x == e ? new Vector(0, 0.25, 0) : away(from, x).multiply(0.75).setY(0.32));
            }
            if (k > wait && k < wait + 9 && k % 2 == 0) mouth.turn(yaw(way(over, p.getLocation()).setY(0)).rotateZ((float) some(0.25)), 2);
        });
        return true;
    }

    /** Crescendo: beat after beat goes out from you, each wider than the last, until the final chord. */
    private boolean crescendo(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(3, s.radius());
        int beats = 13, every = Math.max(2, s.duration() / beats), many = d().real() ? 14 : 8;
        Act a = act(c).self();
        List<TextDisplay> bars = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            TextDisplay b = a.keep(d().light(p.getLocation(), LightFont.Pic.BAR, i % 2 == 0 ? t.primary() : t.accent(), 225, Displays.barTf(0.32f, 0.2f), Display.Billboard.VERTICAL, 0));
            b.setTeleportDuration(Displays.WITH_THEM);
            bars.add(b);
        }
        c.sound(p.getLocation(), Sound.BLOCK_CONDUIT_ACTIVATE, 1.6f, 0.8f);
        a.go(beats * every + 8, k -> {
            Location l = p.getLocation();
            if (k % 2 == 0) for (int i = 0; i < many; i++) if (bars.get(i).isValid()) bars.get(i).teleport(round(l, 2.1, i * TAU / many + k * 0.02));
            if (k <= beats * every) {
                int n = (k + every - 1) / every;
                if (k % every == 0) {
                    double now = 3.4 + (r - 3.4) * (n - 1) / Math.max(1, beats - 1);
                    // the music: a drum, and a melody that climbs
                    c.sound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 2f, 0.7f + 0.02f * n);
                    c.sound(l, Sound.BLOCK_NOTE_BLOCK_PLING, 1.2f, (float) Math.min(2, 0.5 * Math.pow(2, n * 2 / 12.0)));
                    d().shockwave(up(l, 0.35), t, 0.5, now, c.n(9), 8, 0.28f);
                    d().pulse(up(l, 1), n % 2 == 0 ? t.accent() : t.primary(), 1f, (float) (now * 7), 215, 8, 1, 10);
                    for (int i = 0; i < many; i++) d().animate(bars.get(i), Displays.barTf(0.36f, (float) (0.7 + rnd().nextDouble(0.6, 1.2) * (0.6 + n * 0.32))), 2, 1);
                    for (LivingEntity e : c.enemies(up(l, 1), now)) if (c.hit(e, s.damage(), third(n))) d().sprite(t, up(e.getLocation(), e.getHeight() + 0.4), t.accent(), 235, 0.5f, 12);
                } else if (k % every == 3) for (TextDisplay b : bars) d().animate(b, Displays.barTf(0.3f, 0.35f), Math.max(2, every - 4), 1);
                return;
            }
            if (k == beats * every + 7) {
                for (float pitch : new float[]{0.5f, 0.63f, 0.75f, 1f}) c.sound(l, Sound.BLOCK_NOTE_BLOCK_PLING, 2f, pitch);
                c.sound(l, t.impact(), 1.8f, 0.7f);
                impact(c, up(l, 1), 2.6);
                for (int i = 0; i < 4; i++) d().pulse(up(l, 1), i % 2 == 0 ? t.primary() : t.accent(), 1f, (float) (r * (6 + 2 * i)), 230, 9, 1 + 2 * i, 12 + 2 * i);
                d().shockwave(up(l, 0.35), t, 0.5, r, c.n(24), 10, 0.36f);
                for (TextDisplay b : bars) d().animate(b, Displays.barTf(0.5f, 7f), 2, 1);
                blow(c, c.enemies(up(l, 1), r), l, s.finaleDamage(), true, 0.85, 0.42);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                       ALCHEMIST
    // =====================================================================================

    /** Something thrown in an arc: it breaks at the first wall, or the first enemy it meets, and then this happens there. */
    private void lob(Act a, Prop what, Location from, Vector v, double heavy, int most, int[] clock, Consumer<Location> breaks) {
        Cast c = a.c;
        Location at = from.clone();
        boolean[] done = {false};
        a.go(most + clock[0], k -> {
            if (done[0]) {
                breaks.accept(null);
                return;
            }
            Location next = at.clone().add(v), wall = wall(at, next);
            v.setY(v.getY() - heavy);
            LivingEntity e = nearest(c, at, v.length() + 1.5, x -> fromLine(middle(x).toVector(), at.toVector(), next.toVector()) < 0.4 + x.getWidth() / 2);
            Location to = e != null ? middle(e) : wall != null ? wall : next;
            what.to(to, 1).turn(yaw(k * 0.3).rotateX(k * 0.55f), 1);
            d().sprite(c.theme(), at, k % 2 == 0 ? c.theme().primary() : c.theme().accent(), 220, 0.24f, 9);
            at.setX(to.getX());
            at.setY(to.getY());
            at.setZ(to.getZ());
            if (e == null && wall == null && k < most) return;
            done[0] = true;
            what.burst();
            breaks.accept(at.clone());
        });
    }

    /** Chain Reaction: a flask that bursts into smaller ones, and they burst too. */
    private boolean chainReaction(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius());
        int many = Math.max(1, Math.min(16, s.duration())), hop = 9;
        Location from = p.getEyeLocation().subtract(0, 0.2, 0);
        Vector look = p.getEyeLocation().getDirection();
        Act a = act(c);
        Prop flask = a.thing(Thing.FLASK, from, 1);
        c.sound(from, Sound.ENTITY_FISHING_BOBBER_THROW, 1f, 0.8f);
        c.sound(from, t.cast(), 0.8f, 1.4f);
        Set<UUID> hurt = new HashSet<>();
        List<Prop> small = new ArrayList<>();
        Location[] mid = {null}, goal = new Location[many];
        int[] age = {0};
        lob(a, flask, from, look.multiply(1.15).add(new Vector(0, 0.14, 0)), 0.045, (int) (Math.max(3, s.range()) * 1.5), new int[]{hop + 6}, at -> {
            if (at != null) {
                mid[0] = at;
                splash(c, at, r, hurt, 1.3);
                for (int i = 0; i < many; i++) {
                    double w = i * TAU / many + 0.4;
                    Location out = round(at, 4, w), wall = wall(at, out);
                    goal[i] = ground(up(wall != null ? wall.subtract(way(at, out).multiply(0.4)) : out, 0.6), 8);
                    small.add(a.thing(Thing.FLASK, at, 0.62));
                }
                return;
            }
            age[0]++;
            double u = age[0] / (double) hop;
            for (int i = 0; i < small.size(); i++) {
                if (age[0] < hop) {
                    Location now = mid[0].clone().add(goal[i].clone().subtract(mid[0]).toVector().multiply(u)).add(0, Math.sin(Math.PI * u) * 1.9, 0);
                    small.get(i).to(now, 1).turn(yaw(i + age[0] * 0.4).rotateX(age[0] * 0.6f), 1);
                    if ((age[0] + i) % 3 == 0) d().sprite(t, now, t.accent(), 220, 0.2f, 8);
                } else if (age[0] == hop) {
                    small.get(i).burst();
                    splash(c, up(goal[i], 0.4), r, hurt, 0.9);
                }
            }
            if (age[0] > hop + 2) a.end();
        });
        return true;
    }

    /** A flask bursts here: everyone close by who wasn't hurt yet. */
    private void splash(Cast c, Location at, double r, Set<UUID> hurt, double big) {
        Theme t = c.theme();
        impact(c, at, big);
        d().shockwave(at, t, 0.3, r, c.n(8), 7, 0.24f);
        d().floor(ground(at, 4).add(0, 0.05, 0), t.accent(), 190, (float) (r * 1.6), 26);
        c.sound(at, t.impact(), 1.3f, 0.9f + rnd().nextFloat() * 0.3f);
        for (LivingEntity e : c.enemies(at, r)) if (hurt.add(e.getUniqueId()) && c.hit(e, c.spec().damage())) e.setVelocity(away(at, e).multiply(0.4).setY(0.3));
    }

    /** Shrinking Brew: everyone it splashes is half as big for a while. */
    private boolean shrinkingBrew(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius());
        int small = Math.max(1, s.duration());
        Location from = p.getEyeLocation().subtract(0, 0.2, 0);
        Act a = act(c);
        Prop brew = a.thing(Thing.BREW, from, 1.05);
        c.sound(from, Sound.ENTITY_FISHING_BOBBER_THROW, 1f, 0.7f);
        c.sound(from, t.cast(), 0.8f, 0.9f);
        int[] age = {0};
        Location[] mid = {null};
        lob(a, brew, from, p.getEyeLocation().getDirection().multiply(1.1).add(new Vector(0, 0.14, 0)), 0.045, (int) (Math.max(3, s.range()) * 1.5), new int[]{8}, at -> {
            if (at == null) {
                // the bubbles shrink too
                if (++age[0] < 7) d().sprite(t, mid[0].clone().add(some(r * 0.7), some(0.8), some(r * 0.7)), t.accent(), 225, 0.5f - age[0] * 0.05f, 9);
                return;
            }
            mid[0] = at;
            impact(c, at, 1.3);
            d().shockwave(at, t, r, 0.3, c.n(14), 8, 0.28f);
            for (int i = 0; i < 6; i++) d().smoke(at.clone().add(some(r * 0.6), some(0.8), some(r * 0.6)), i % 2 == 0 ? t.primary() : t.accent(), 1.8f, 20);
            c.sound(at, t.impact(), 1.4f, 1f);
            for (LivingEntity e : c.enemies(at, r)) {
                if (!c.hit(e, s.damage())) continue;
                if (there(e)) engine.change(e, Attribute.SCALE, "shrunk", -0.5, small);
                c.sound(middle(e), Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1f, 1.9f);
                d().burst(middle(e), t, c.n(6), 1.2, 9);
            }
        });
        return true;
    }

    /** Midas Touch: everyone around the place you look at turns into gold, from the feet up. */
    private boolean midasTouch(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius());
        int dur = Math.max(10, s.duration());
        Color gold = Color.fromRGB(0xFFC933);
        Act a = act(c);
        a.keep(d().floor(up(at, 0.05), gold, 220, (float) (r * 1.75), 0));
        c.sound(at, t.cast(), 1.6f, 0.5f);
        c.sound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.6f, 0.6f);
        Map<LivingEntity, Prop> shells = new LinkedHashMap<>();
        Map<LivingEntity, Integer> since = new HashMap<>();
        a.go(dur + 3, k -> {
            if (k % 4 == 0) {
                ring(up(at, 0.12), r, k * 0.04, gold, 1.3f);
                Location b = up(round(at, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 0.2);
                d().spark(t, b, up(b, 1.8), gold, 230, 0.26f, 14);
            }
            if (k <= dur) for (LivingEntity e : tower(c, at, r, 2, 4)) if (!shells.containsKey(e) && c.grip(e) > 0) {
                double size = e.getHeight() * 1.12;
                Prop shell = a.standing(Thing.GOLD_MAN, e.getLocation(), size, yaw(e.getLocation().getDirection()));
                shell.stretch(size * 1.06, size * 0.08, size * 1.06, 0);
                shells.put(e, e instanceof Player x ? shell.notFor(x) : shell);
                since.put(e, k);
            }
            for (Map.Entry<LivingEntity, Prop> x : shells.entrySet()) {
                LivingEntity e = x.getKey();
                Prop shell = x.getValue();
                if (!there(e) || e.getWorld() != at.getWorld() || flatDistance(e.getLocation(), at) > r + 2.5) {
                    // out of it: the gold falls off
                    if (shell.d.isValid()) shell.gone(5);
                    continue;
                }
                double up = Math.min(1, (k - since.get(e)) / (double) Math.max(1, dur - 14)), size = e.getHeight() * 1.12;
                shell.to(e.getLocation(), Displays.WITH_THEM);
                if (k % 4 == 0) shell.turn(yaw(flat(e.getLocation())), 4).stretch(size * 1.06, size * (0.08 + 0.92 * up), size * 1.06, 4);
                if (k <= dur && c.grip(e) > 0) {
                    engine.change(e, Attribute.MOVEMENT_SPEED, "gold", -Math.min(1, 0.15 + up * 0.85), 6);
                    if (up >= 1) hold(c, e, e.getLocation());
                }
            }
            if (k % 10 == 0 && k <= dur) {
                c.sound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1.4f, 0.5f + 0.09f * (k / 10));
                for (LivingEntity e : tower(c, at, r, 2, 4)) if (c.hit(e, s.damage(), third(k / 10))) for (int i = 0; i < 4; i++) d().spark(t, middle(e), middle(e).add(some(1.2), some(1), some(1.2)), gold, 235, 0.28f, 10);
            }
            if (k == dur + 1) for (Map.Entry<LivingEntity, Prop> x : shells.entrySet()) {
                // it bursts off them
                if (!x.getValue().d.isValid()) continue;
                Location m = there(x.getKey()) ? middle(x.getKey()) : x.getValue().at();
                x.getValue().burst();
                d().flash(m, gold, 2.4f, 7);
                for (int i = 0; i < 9; i++) d().spark(t, m, m.clone().add(some(2), some(1.6), some(2)), gold, 235, 0.4f, 13);
                c.sound(m, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.7f);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        MIASMA
    // =====================================================================================

    /** Wasps: they follow somebody wherever they run, and sting. */
    private boolean wasps(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity first = aimed(c, s.range());
        if (first == null) return c.miss("no target in sight");
        int dur = Math.max(10, s.duration()), many = 9;
        Location from = p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(0.8));
        Act a = act(c);
        List<Prop> swarm = new ArrayList<>();
        for (int i = 0; i < many; i++) swarm.add(a.thing(Thing.WASP, from, 0.62 + (i % 3) * 0.08, yaw(i)));
        c.sound(from, Sound.ENTITY_ITEM_BREAK, 1.2f, 0.7f);
        c.sound(from, t.cast(), 0.8f, 1.8f);
        LivingEntity[] on = {first};
        Location[] mid = {from.clone()};
        a.go(dur + 2, k -> {
            if (!there(on[0]) || on[0].getWorld() != mid[0].getWorld()) {
                // on to the next one
                on[0] = nearest(c, mid[0], 10, x -> true);
                if (on[0] == null) {
                    a.end();
                    return;
                }
            }
            Location m = middle(on[0]);
            Vector to = m.toVector().subtract(mid[0].toVector());
            double far = to.length(), fast = Math.max(1.1, far * 0.42);
            mid[0] = far <= fast ? m : mid[0].clone().add(to.multiply(fast / far));
            boolean sting = k % 10 >= 8 || k % 10 == 0;
            for (int i = 0; i < many; i++) {
                double w = k * (0.38 + 0.03 * (i % 4)) + i * 2.1, wide = sting && i % 3 == k / 10 % 3 ? 0.45 : 0.85 + 0.35 * (i % 3) / 2.0;
                Location at = mid[0].clone().add(Math.cos(w) * wide, Math.sin(k * 0.33 + i) * 0.7, Math.sin(w) * wide);
                swarm.get(i).to(at, 2).turn(along(way(at, mid[0].clone().add(-Math.sin(w), 0, Math.cos(w)))), 2);
            }
            if (k % 5 == 0) c.sound(mid[0], Sound.ENTITY_VEX_CHARGE, 0.5f, 1.9f);
            if (k % 10 != 0 || k > dur) return;
            if (mid[0].distanceSquared(m) > 4) return;
            if (c.hit(on[0], s.damage(), third(k / 10))) {
                d().burst(m, t, c.n(3), 0.9, 8);
                c.sound(m, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 0.8f, 1.6f);
            }
        });
        return true;
    }

    /** Plague Toad: it hops after the closest enemy and bursts. */
    private boolean plagueToad(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation());
        double r = Math.max(1, s.radius()), size = 1.8, jump = 3.4;
        int hop = 10, most = Math.max(1, (int) Math.ceil(Math.max(1, s.range()) / jump));
        Location at = step(p.getLocation().add(f.clone().multiply(1.3)));
        Act a = act(c);
        Prop toad = a.standing(Thing.TOAD, at, size, yaw(f)).grow(3);
        c.sound(at, t.impact(), 1.3f, 0.7f);
        Location[] from = {at.clone()}, to = {at.clone()};
        int[] n = {0}, swell = {0};
        a.go((most + 2) * hop + 14, k -> {
            if (swell[0] > 0) {
                int age = k - swell[0];
                if (age == 1) {
                    toad.stretch(size * 1.75, size * 1.45, size * 1.75, 6);
                    c.sound(to[0], t.cast(), 1.6f, 0.7f);
                }
                if (age < 6) return;
                toad.burst();
                Location m = up(to[0], 0.8);
                impact(c, m, 1.8);
                d().shockwave(up(to[0], 0.3), t, 0.4, r, c.n(18), 8, 0.32f);
                for (int i = 0; i < 9; i++) d().smoke(m.clone().add(some(r * 0.6), some(0.8), some(r * 0.6)), i % 3 == 0 ? t.accent() : t.primary(), 2.3f, 26);
                for (int i = 0; i < 4; i++) d().cracks(round(to[0], r * 0.5, i * TAU / 4).add(0, 0.05, 0), t, (float) (r * 0.9), 34);
                c.sound(m, Sound.ENTITY_SPLASH_POTION_BREAK, 1.6f, 0.5f);
                blow(c, c.enemies(m, r), to[0], s.damage(), true, 0.55, 0.32);
                a.end();
                return;
            }
            int step = (k - 1) % hop + 1;
            if (step == 1) {
                from[0] = to[0].clone();
                LivingEntity e = nearest(c, up(from[0], 0.6), 16, x -> true);
                Vector v = e == null ? f.clone().multiply(jump) : e.getLocation().toVector().subtract(from[0].toVector()).setY(0);
                double far = v.length();
                if (n[0]++ >= most || e != null && far < 1.7 + e.getWidth() / 2) {
                    swell[0] = k;
                    return;
                }
                if (far > jump) v.multiply(jump / far);
                Location goal = step(from[0].clone().add(v)), wall = wall(up(from[0], 1.2), up(goal, 1.2));
                to[0] = wall == null ? goal : step(from[0].clone().add(way(from[0], wall).setY(0).multiply(Math.max(0, flatDistance(from[0], wall) - 0.7))));
                if (v.lengthSquared() > 0.01) toad.turn(yaw(v), 2);
                c.sound(from[0], Sound.ENTITY_SLIME_SQUISH, 1.2f, 0.6f);
            }
            double u = Math.min(1, Math.max(0, (step - 2) / (double) (hop - 4)));
            Location now = from[0].clone().add(to[0].clone().subtract(from[0]).toVector().multiply(u)).add(0, Math.sin(Math.PI * u) * 1.5, 0);
            toad.to(now, 1);
            // flat when it lands, long when it jumps
            if (step == 2) toad.stretch(size * 0.9, size * 1.15, size * 0.9, 2);
            if (step == hop - 2) {
                toad.stretch(size * 1.2, size * 0.75, size * 1.2, 2);
                d().burst(up(now, 0.2), t, 4, 0.9, 8);
            }
            if (step == hop) toad.stretch(size, size, size, 2);
            if (k % 3 == 0) d().sprite(t, up(now, 0.4), t.accent(), 210, 0.26f, 14);
        });
        return true;
    }

    /** Creeping Fog: a green fog that grows and grows, and somebody stands in it. */
    private boolean creepingFog(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius()), size = 3.4;
        int dur = Math.max(20, s.duration());
        double w = angle(way(at, c.player().getLocation()).setY(0));
        Act a = act(c);
        Prop doctor = a.standing(Thing.BEAK, up(at, -size), size, yaw(w));
        doctor.to(at, 14);
        List<TextDisplay> pool = a.keep(d().carpet(up(at, 0.07), LightFont.Pic.POOL, t.primary(), 235, 0f, (float) (r * 0.75), 8, 0));
        c.sound(at, t.cast(), 1.5f, 0.4f);
        c.sound(at, Sound.BLOCK_BELL_RESONATE, 1.2f, 0.5f);
        a.go(dur, k -> {
            double now = r * (0.34 + 0.66 * k / dur);
            // the fog itself: big soft puffs close to the ground, everywhere in it
            for (int i = 0; i < 2 + k / 50; i++) {
                Location l = up(round(at, now * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 0.3 + rnd().nextDouble(1.3));
                d().smoke(l, i % 3 == 0 ? t.accent() : i % 3 == 1 ? t.primary() : t.secondary(), 2.4f + rnd().nextFloat() * 1.4f, 30);
            }
            if (k % 6 == 0) {
                d().spread(pool, k * 0.01f, (float) (now * 2.15), 235, 6);
                ring(up(at, 0.14), now, -k * 0.05, t.accent(), 1.1f);
                doctor.turn(yaw(w + Math.sin(k * 0.035) * 0.9).rotateX((float) Math.sin(k * 0.12) * 0.06f), 6);
            }
            if (k % 20 != 0) return;
            c.sound(at, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.8f, 1.6f);
            c.sound(at, t.impact(), 1.1f, 0.5f);
            for (LivingEntity e : tower(c, at, now, 2, 4)) {
                if (!c.hit(e, s.damage(), third(k / 20))) continue;
                d().burst(middle(e), t, c.n(4), 1.1, 11);
                d().smoke(up(e.getLocation(), e.getHeight()), t.accent(), 1.2f, 16);
            }
        });
        return true;
    }
}
