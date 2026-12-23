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
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The abilities of Ember, Ashborn, Drakon, Djinn and Fenrir (2.10.0). */
final class Beasts extends Moves {

    Beasts(AbilityEngine engine) {
        super(engine);
    }

    @Override
    boolean cast(Cast c) {
        int slot = c.slot();
        return switch (c.power()) {
            case EMBER -> slot == 1 ? stickyEmber(c) : slot == 2 ? trailOfFire(c) : volcano(c);
            case ASHBORN -> slot == 1 ? firebird(c) : slot == 2 ? eggOfRebirth(c) : burningSky(c);
            case DRAKON -> slot == 1 ? snappingJaws(c) : slot == 2 ? roarOfDread(c) : dragonstrafe(c);
            case DJINN -> slot == 1 ? geniesFist(c) : slot == 2 ? shellGame(c) : wormOfTheDunes(c);
            case FENRIR -> slot == 1 ? thePack(c) : slot == 2 ? overTheShoulder(c) : trueForm(c);
            default -> false;
        };
    }

    // =====================================================================================
    //                                         EMBER
    // =====================================================================================

    /** Sticky Ember: a glowing coal that sticks to whatever or whoever it hits, and bursts. */
    private boolean stickyEmber(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1, s.radius()), fast = 1.15;
        int fuse = Math.max(4, s.duration()), air = (int) Math.max(10, s.range() / fast * 1.6);
        Location at = p.getEyeLocation().subtract(0, 0.25, 0);
        Vector v = p.getEyeLocation().getDirection().multiply(fast).add(new Vector(0, 0.12, 0));
        Act a = act(c);
        Prop coal = a.thing(Thing.COAL, at, 0.85);
        c.sound(at, t.cast(), 1f, 1.2f);
        LivingEntity[] on = {null};
        int[] stuck = {0};
        Vector off = new Vector();
        a.go(air + fuse + 2, k -> {
            if (stuck[0] == 0) {
                Location next = at.clone().add(v);
                v.setY(v.getY() - 0.045).multiply(0.995);
                Location wall = wall(at, next);
                LivingEntity e = nearest(c, at, fast + 1.5, x -> fromLine(middle(x).toVector(), at.toVector(), next.toVector()) < 0.35 + x.getWidth() / 2
                        || x.getBoundingBox().expand(0.3).contains(next.toVector()));
                Location to = e != null ? middle(e) : wall != null ? wall : next;
                coal.to(to, 1).turn(yaw(k * 0.5).rotateX(k * 0.4f), 1);
                d().sprite(t, at, k % 2 == 0 ? t.primary() : t.secondary(), 230, 0.32f, 8);
                at.setX(to.getX());
                at.setY(to.getY());
                at.setZ(to.getZ());
                if (e == null && wall == null && k < air) return;
                stuck[0] = k;
                on[0] = e;
                if (e != null) {
                    // on their chest, on the side it came from
                    off.copy(away(p.getLocation(), e).multiply(-0.35 - e.getWidth() / 3)).setY(0.15);
                    c.sound(to, Sound.ENTITY_SLIME_SQUISH, 1f, 0.8f);
                } else c.sound(to, Sound.ENTITY_ARROW_HIT, 1f, 0.6f);
                return;
            }
            int left = stuck[0] + fuse - k;
            if (on[0] != null && there(on[0]) && on[0].getWorld() == at.getWorld()) {
                Location m = middle(on[0]).add(off);
                at.setX(m.getX());
                at.setY(m.getY());
                at.setZ(m.getZ());
                coal.to(at, Displays.WITH_THEM);
            }
            if (left > 0) {
                // faster and faster
                int beat = left > fuse / 2 ? 6 : left > 6 ? 3 : 2;
                if (left % beat == 0) {
                    coal.size(1.3, 1);
                    d().flash(at, t.secondary(), 1.1f, 4);
                    c.sound(at, Sound.BLOCK_NOTE_BLOCK_HAT, 1.2f, 0.9f + (fuse - left) / (float) fuse);
                } else if (left % beat == beat - 1) coal.size(0.85, 2);
                if (k % 3 == 0) d().smoke(at, Color.fromRGB(0x3A2A24), 0.7f, 12);
                return;
            }
            coal.burst();
            impact(c, at, 1.8);
            d().shockwave(at, t, 0.3, r, c.n(14), 8, 0.28f);
            c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 1f);
            blow(c, c.enemies(at, r), at, s.damage(), true, 0.6, 0.35);
            a.end();
        });
        return true;
    }

    /** Trail of Fire: you run faster, and every step burns behind you. */
    private boolean trailOfFire(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius());
        int dur = Math.max(10, s.duration()), burns = 50;
        record Fire(Location at, int until, TextDisplay flame) {}
        Deque<Fire> trail = new ArrayDeque<>();
        Map<UUID, Integer> last = new HashMap<>();
        engine.change(p, Attribute.MOVEMENT_SPEED, "trail-of-fire", 0.45, dur);
        Act a = act(c).self().last(() -> engine.undo(p, "trail-of-fire"));
        c.sound(p.getLocation(), t.cast(), 1.2f, 0.8f);
        c.sound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
        d().burst(up(p.getLocation(), 0.3), t, c.n(8), 1.6, 9);
        a.go(dur + burns, k -> {
            Location l = p.getLocation();
            if (k <= dur) {
                Location before = trail.isEmpty() ? null : trail.peekLast().at;
                // a step further than the last fire (or the last one is about to go out)
                if (before == null || before.distanceSquared(l) > 0.95 || trail.peekLast().until - k < 16) {
                    Location g = ground(l, 3);
                    if (l.getY() - g.getY() < 2) {
                        TextDisplay f = a.flame(g, LightFont.Pic.CROWN, trail.size() % 2 == 0 ? t.primary() : t.secondary(), 1.7f, 1.9f);
                        trail.addLast(new Fire(g, k + burns, f));
                        d().floor(up(g, 0.04), t.accent(), 170, 1.7f, burns);
                        if (trail.size() > 40) out(trail.pollFirst().flame);
                    }
                }
                if (k % 2 == 0) d().sprite(t, up(l, 0.3).add(some(0.3), some(0.2), some(0.3)), t.secondary(), 230, 0.3f, 9);
                if (k % 14 == 1) c.sound(l, Sound.ITEM_FIRECHARGE_USE, 0.6f, 1.2f);
            }
            while (!trail.isEmpty() && trail.peekFirst().until <= k) out(trail.pollFirst().flame);
            if (trail.isEmpty() && k > dur) {
                a.end();
                return;
            }
            if (k % 6 == 0) for (Fire f : trail) {
                if (f.flame != null && f.flame.isValid()) d().animate(f.flame, Displays.pictureTf(new Quaternionf(), 1.6f + rnd().nextFloat() * 0.4f, 1.6f + rnd().nextFloat() * 0.7f, 2), 6, 1);
            }
            if (k % 2 != 0) return;
            Set<UUID> done = new HashSet<>();
            for (Fire f : trail) for (LivingEntity e : c.enemies(up(f.at, 0.8), r)) {
                Integer then = last.get(e.getUniqueId());
                if (!done.add(e.getUniqueId()) || then != null && k - then < 10) continue;
                last.put(e.getUniqueId(), k);
                int n = a.count(e, 10);
                if (n > 0 && c.hit(e, s.damage(), third(n))) d().burst(middle(e), t, c.n(3), 0.9, 8);
            }
        });
        return true;
    }

    /** Lets a flame go out. */
    private void out(TextDisplay flame) { if (flame != null) d().over(List.of(flame), 6); }

    /** Volcano: it breaks out of the ground where you look and throws lava bombs at everyone around it. */
    private boolean volcano(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c), top;
        double r = Math.max(2, s.radius()), size = 5.2;
        int dur = Math.max(10, s.duration()), come = 11, flight = 8;
        top = up(at, size * 0.84);
        Act a = act(c);
        Prop hill = a.standing(Thing.VOLCANO, up(at, -size), size, yaw(rnd().nextDouble(TAU)));
        hill.to(at, come);
        d().cracks(up(at, 0.05), t, (float) (r * 1.4), 50);
        a.keep(d().floor(up(at, 0.05), t.accent(), 190, (float) (r * 1.7), 0));
        c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.5f);
        c.sound(at, Sound.ENTITY_RAVAGER_ROAR, 1f, 0.5f);
        record Bomb(Prop what, Location from, Location to, int start, Set<UUID> hurt) {}
        List<Bomb> bombs = new ArrayList<>();
        int[] n = {0};
        a.go(come + dur + flight + 2, k -> {
            // nobody stands inside it
            if (k < come + dur) for (LivingEntity e : tower(c, at, 1.9, 1, 3)) push(c, e, away(at, e).multiply(0.45).setY(0.2));
            if (k > 4 && k % 5 == 0 && k < come + dur) d().smoke(up(top, 0.4).add(some(0.4), 0, some(0.4)), Color.fromRGB(0x4A3B36), 2.2f, 26);
            if (k > 4 && k % 2 == 0 && k < come + dur) d().spark(t, top, top.clone().add(some(1.6), 2.2, some(1.6)), k % 4 == 0 ? t.secondary() : t.primary(), 235, 0.42f, 11);
            if (k == come) {
                d().pillar(top, t.primary(), 220, 1.2f, 9f, 3, 16);
                d().blast(top, t, 4f, 12);
                c.sound(at, t.cast(), 2f, 0.5f);
            }
            int t2 = k - come;
            if (t2 >= 0 && t2 <= dur && t2 % 7 == 0) {
                // one at each of the closest, and some anywhere
                n[0]++;
                List<LivingEntity> aim = nearest(c, up(at, 1), r + 0.5, 5);
                // (nobody is hit by two bombs of the same volley)
                Set<UUID> hurt = new HashSet<>();
                for (int i = 0; i < Math.max(2, aim.size() + 1); i++) {
                    Location to = i < aim.size() ? ground(aim.get(i).getLocation(), 5) : ground(up(round(at, rnd().nextDouble(2, Math.max(2.1, r)), rnd().nextDouble(TAU)), 2), 8);
                    if (i >= aim.size() && c.player().getWorld() == to.getWorld() && flatDistance(to, c.player().getLocation()) < 3) continue;
                    Prop b = a.thing(Thing.COAL, top, 0.95);
                    bombs.add(new Bomb(b, top.clone(), to, k, hurt));
                }
                d().flash(top, t.secondary(), 2.4f, 6);
                c.sound(top, t.impact(), 1.2f, 0.6f);
            }
            for (int i = 0; i < bombs.size(); i++) {
                Bomb b = bombs.get(i);
                int age = k - b.start;
                double u = age / (double) flight;
                Location now = b.from.clone().add(b.to.clone().subtract(b.from).toVector().multiply(Math.min(1, u))).add(0, Math.sin(Math.PI * Math.min(1, u)) * 3, 0);
                b.what.to(now, 1).turn(yaw(k * 0.4).rotateX(k * 0.5f), 1);
                if (age % 2 == 0) d().sprite(t, now, t.secondary(), 220, 0.35f, 8);
                if (age < flight) continue;
                bombs.remove(i--);
                b.what.burst();
                d().blast(up(b.to, 0.4), t, 2.6f, 10);
                d().burst(up(b.to, 0.4), t, c.n(4), 1.5, 10);
                d().cracks(up(b.to, 0.05), t, 2.4f, 26);
                c.sound(b.to, Sound.ITEM_FIRECHARGE_USE, 0.9f, 0.6f);
                for (LivingEntity e : c.enemies(up(b.to, 0.6), 1.7)) if (b.hurt.add(e.getUniqueId())) c.hit(e, s.damage(), third(n[0]));
            }
            if (t2 == dur) hill.to(up(at, -size), flight + 4);
        });
        return true;
    }

    // =====================================================================================
    //                                        ASHBORN
    // =====================================================================================

    /** Firebird: a phoenix flies where you look, through everyone, and rises into the sky. */
    private boolean firebird(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius()), fast = 0.95;
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location at = p.getEyeLocation().add(dir.clone().multiply(1.4)).subtract(0, 0.3, 0);
        int ticks = (int) Math.ceil(Math.max(2, s.range()) / fast), rise = 14;
        Act a = act(c);
        Prop bird = a.thing(Thing.PHOENIX, at, 3.6, along(dir)).grow(4);
        c.sound(at, t.cast(), 1.4f, 1.2f);
        c.sound(at, Sound.ENTITY_PHANTOM_SWOOP, 1.2f, 0.8f);
        Set<UUID> hurt = new HashSet<>();
        int[] up = {0};
        a.go(ticks + rise, k -> {
            Location next = at.clone().add(dir.clone().multiply(fast));
            if (up[0] == 0 && (k >= ticks || wall(at, next) != null)) {
                up[0] = k;
                c.sound(at, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.2f, 1.2f);
            }
            if (up[0] > 0) {
                // up, up and away
                int age = k - up[0];
                dir.multiply(0.8).add(new Vector(0, 0.26, 0)).normalize();
                next = at.clone().add(dir.clone().multiply(fast * 1.1));
                if (age == rise - 6) bird.size(0.2, 6);
                if (age >= rise) {
                    a.end();
                    return;
                }
            }
            bird.to(next, 1).turn(along(dir).rotateZ((float) Math.sin(k * 0.3) * 0.12f), 2);
            for (int i = 0; i < 3; i++) d().sprite(t, at.clone().add(some(1.1), some(0.4), some(1.1)), i == 0 ? t.accent() : i == 1 ? t.primary() : t.secondary(), 230, 0.42f, 12);
            if (k % 3 == 0) d().spark(t, at, at.clone().add(some(1), -1.2, some(1)), t.secondary(), 230, 0.34f, 12);
            if (k % 9 == 0) c.sound(at, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 1.5f);
            for (LivingEntity e : line(c, at, next, r)) {
                if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                impact(c, middle(e), 1);
                e.setVelocity(dir.clone().multiply(0.45).setY(0.35));
            }
            at.setX(next.getX());
            at.setY(next.getY());
            at.setZ(next.getZ());
        });
        return true;
    }

    /** Egg of Rebirth: you leave a burning egg, and a little later you are born out of it, with the health you had. */
    private boolean eggOfRebirth(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        // (right in front of the caster: around them they would only see it from inside)
        Location before = reach(p, p.getLocation(), flat(p.getLocation()), 1.5), at = before != null ? before : p.getLocation();
        double r = Math.max(1, s.radius()), had = p.getHealth(), size = 1.4;
        int hatch = Math.max(4, s.duration());
        Act a = act(c).self();
        Prop egg = a.standing(Thing.EGG, ground(at, 4), size, yaw(flat(at))).grow(5);
        List<TextDisplay> nest = new ArrayList<>();
        for (int i = 0; i < 6; i++) nest.add(a.flame(round(ground(at, 4), 1.05, i * TAU / 6), LightFont.Pic.CROWN, i % 2 == 0 ? t.primary() : t.secondary(), 1.1f, 1.1f));
        a.keep(d().floor(up(ground(at, 4), 0.05), t.primary(), 190, 3f, 0));
        c.sound(at, t.cast(), 1f, 1.5f);
        c.sound(at, Sound.BLOCK_FIRE_EXTINGUISH, 0.7f, 0.7f);
        Location mid = up(ground(at, 4), size / 2);
        a.go(hatch + 4, k -> {
            if (k < hatch) {
                int left = hatch - k;
                if (left < 18 && k % 3 == 0) {
                    egg.turn(yaw(flat(at)).rotateZ((float) some(0.2)), 2);
                    c.sound(mid, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.7f + (18 - left) * 0.05f);
                }
                if (k % 4 == 0) d().spark(t, mid.clone().add(some(0.7), -0.5, some(0.7)), mid.clone().add(some(0.7), 1.6, some(0.7)), t.secondary(), 230, 0.26f, 14);
                // a thread of fire shows the way back
                if (k % 8 == 0) d().spark(t, up(p.getLocation(), 1), mid, t.primary(), 230, 0.35f, 9);
                if (k % 20 == 0) c.sound(mid, Sound.ENTITY_WARDEN_HEARTBEAT, 1.2f, 1.1f);
                return;
            }
            if (k > hatch) return;
            egg.burst();
            Location from = p.getLocation();
            d().ghost(from, t.primary(), 14);
            d().burst(up(from, 1), t, c.n(8), 1.6, 10);
            boolean back = room(p, at) != null && bring(p, at);
            if (back && !p.isDead()) p.setHealth(Math.max(p.getHealth(), Math.min(had, Combat.maxHealth(p))));
            impact(c, mid, 2.2);
            d().wings(p, t.secondary(), 3f, 24);
            d().shockwave(up(at, 0.3), t, 0.4, r, c.n(20), 9, 0.32f);
            for (int i = 0; i < 8; i++) d().rise(ground(up(round(at, r * 0.7, i * TAU / 8), 1), 4), LightFont.Pic.CROWN, i % 2 == 0 ? t.primary() : t.secondary(), 1.6f, 2.4f, 1, 18);
            c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.9f);
            c.sound(at, Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);
            blow(c, c.enemies(up(at, 1), r), at, s.damage(), true, 0.7, 0.4);
        });
        return true;
    }

    /** Burning Sky: you are the phoenix, fly where you look, and fire rains on everyone below. */
    private boolean burningSky(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.5, s.radius());
        int dur = Math.max(10, s.duration()), every = 6;
        dismount(p);
        Location from = p.getLocation();
        impact(c, up(from, 0.6), 1.2);
        Act a = act(c).self().hide(false);
        Prop bird = a.thing(Thing.PHOENIX, up(from, 0.4), 4.6, yaw(flat(from))).grow(5);
        c.sound(from, t.cast(), 1.8f, 0.7f);
        c.sound(from, Sound.ITEM_FIRECHARGE_USE, 1.4f, 0.6f);
        int[] n = {0};
        boolean[] down = {false};
        a.go(dur + 45, k -> {
            Location l = p.getLocation();
            Vector look = p.getEyeLocation().getDirection();
            if (k <= dur) {
                Vector v = look.clone().multiply(0.66);
                // up at first, and never right over the ground
                double high = l.getY() - ground(l, 12).getY();
                v.setY(afloat(k <= 9 ? 0.62 : high < 3.5 ? 0.28 : Math.max(-0.42, Math.min(0.42, look.getY() * 0.62)), k));
                fly(p, v);
            } else if (!down[0]) {
                fly(p, new Vector(look.getX() * 0.35, -1.45, look.getZ() * 0.35));
                if (p.isOnGround() && k > dur + 2 || k == dur + 44) {
                    down[0] = true;
                    impact(c, up(l, 0.6), 2.6);
                    d().shockwave(up(l, 0.3), t, 0.4, r, c.n(22), 10, 0.36f);
                    for (int i = 0; i < 10; i++) d().rise(ground(up(round(l, r * 0.72, i * TAU / 10), 1), 4), LightFont.Pic.CROWN, i % 2 == 0 ? t.primary() : t.accent(), 2f, 3.2f, 1, 22);
                    c.sound(l, Sound.ENTITY_GENERIC_EXPLODE, 1.7f, 0.7f);
                    blow(c, tower(c, l, r, 2.5, 5), l, s.finaleDamage(), true, 0.9, 0.45);
                    a.end();
                    return;
                }
            }
            bird.to(up(l, 0.35), Displays.WITH_THEM);
            if (k % 2 == 0) bird.turn(along(k <= dur ? look : new Vector(look.getX(), -1.4, look.getZ())), 3);
            if (k % 2 == 0) d().sprite(t, l.clone().add(some(1.6), some(0.5), some(1.6)), k % 4 == 0 ? t.secondary() : t.primary(), 230, 0.42f, 12);
            if (k % 10 == 0) c.sound(l, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.2f, 1.2f);
            if (k <= dur && k % every == 1 && k > every + 1) {
                n[0]++;
                Location g = ground(l, 24);
                for (int i = 0; i < 6; i++) {
                    Location to = ground(up(round(g, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 1), 5);
                    d().spark(t, up(l, 0.2), to, i % 2 == 0 ? t.primary() : t.secondary(), 235, 0.5f, 5);
                    if (i < 3) d().rise(to, LightFont.Pic.CROWN, i == 0 ? t.accent() : t.primary(), 1.3f, 1.7f, 4, 18);
                }
                ring(up(g, 0.12), r, k * 0.1, t.primary(), 1.1f);
                for (LivingEntity e : tower(c, g, r, 2, Math.max(5, l.getY() - g.getY() + 2))) if (c.hit(e, s.damage(), third(n[0]))) d().blast(middle(e), t, 1.6f, 9);
                c.sound(g, Sound.ENTITY_BLAZE_SHOOT, 0.8f, 0.8f);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        DRAKON
    // =====================================================================================

    /** Snapping Jaws: a dragon's head shoots out of you on its long neck, bites and pulls back with it whoever it caught. */
    private boolean snappingJaws(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.6, s.radius()), far = Math.max(2, s.range());
        int out = 7, back = 12, bones = 9;
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location root = shoulder(p, dir), wall = wall(p.getEyeLocation(), p.getEyeLocation().add(dir.clone().multiply(far)));
        double reach = wall == null ? far : Math.max(1.6, p.getEyeLocation().distance(wall) - 0.6);
        Act a = act(c).self();
        Prop head = a.thing(Thing.DRAGON_HEAD, root, 3.1, along(dir)), jaw = a.thing(Thing.DRAGON_JAW, root, 3.1, along(dir));
        List<Prop> neck = new ArrayList<>();
        for (int i = 0; i < bones; i++) {
            Prop bone = a.thing(Thing.DRAGON_NECK, root, 1.5 - i * 0.05, along(dir));
            // (what is right beside their head would hide everything from the caster)
            neck.add(i < 3 ? bone.notFor(p) : bone);
        }
        c.sound(root, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.2f, 1.3f);
        c.sound(root, t.cast(), 1f, 1.2f);
        List<LivingEntity> caught = new ArrayList<>();
        Set<UUID> tried = new HashSet<>();
        Location[] at = {root.clone()};
        a.go(out + back + 1, k -> {
            // out like a whip, and back more slowly, with whatever it has between its teeth
            double u = k / (double) out;
            u = k <= out ? 1 - (1 - u) * (1 - u) : Math.max(0, 1 - (k - out) / (double) back);
            Location from = shoulder(p, dir), mouth = p.getEyeLocation().add(0, -0.35, 0).add(dir.clone().multiply(0.6 + (reach - 0.6) * u));
            head.to(mouth, 1);
            jaw.to(mouth, 1);
            if (k <= 2) {
                head.turn(along(dir).rotateX(-0.4f), 2);
                jaw.turn(along(dir).rotateX(0.45f), 2);
            }
            if (k == out) {
                // snap
                head.turn(along(dir), 1);
                jaw.turn(along(dir), 1);
                c.sound(mouth, Sound.ENTITY_PHANTOM_BITE, 1.8f, 0.6f);
                d().flash(mouth, t.accent(), 1.8f, 5);
            }
            if (k == out + back - 3) {
                // (back at the caster's own face; the others still see it slip into them)
                head.notFor(p);
                jaw.notFor(p);
                for (Prop bone : neck) bone.notFor(p);
            }
            for (int i = 0; i < bones; i++) {
                double w = (i + 0.5) / bones;
                Location now = bend(from, mouth, dir, w), on = bend(from, mouth, dir, w + 0.05);
                neck.get(i).to(now, 1).turn(along(way(now, on)), 1);
            }
            if (k % 2 == 0) d().sprite(t, mouth.clone().add(some(0.6), some(0.5), some(0.6)), t.primary(), 230, 0.35f, 8);
            if (k <= out) for (LivingEntity e : line(c, at[0], mouth, r)) {
                if (!tried.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                caught.add(e);
                d().over(d().crescent(middle(e), dir, t, 2.4f, 0f), 6);
                d().burst(middle(e), t, c.n(7), 1.4, 9);
                c.sound(middle(e), t.impact(), 1f, 1f);
            } else if (k <= out + back) {
                // whoever it bit goes along as soon as it comes past them on its way back, until they are right in front of the caster
                double far2 = mouth.distance(p.getEyeLocation());
                Location hold = mouth.clone().add(dir.clone().multiply(0.6)).subtract(0, 0.9, 0);
                if (flatDistance(p.getLocation(), hold) > 1.7) for (LivingEntity e : caught) {
                    if (!there(e) || e.getWorld() != mouth.getWorld()) continue;
                    if (middle(e).toVector().subtract(p.getEyeLocation().toVector()).dot(dir) > far2 - 1.2) carry(c, e, hold, 1.6);
                }
            }
            at[0] = mouth;
        });
        return true;
    }

    private static Location shoulder(Player p, Vector dir) { return up(p.getLocation(), 0.9).subtract(dir.clone().setY(0).multiply(0.6)).add(right(dir).multiply(0.8)); }

    /** A point on the neck: it swings out to the right of the caster, and down to the jaws in front of them. */
    private static Location bend(Location from, Location to, Vector dir, double w) {
        double arch = Math.sin(Math.PI * Math.min(1, w * 1.1)) * (1 - w * 0.5);
        return from.clone().add(to.clone().subtract(from).toVector().multiply(w)).add(right(dir).multiply(arch * 1.7)).add(0, arch * 0.8, 0);
    }

    /** Roar of Dread: everyone around you turns around and runs. */
    private boolean roarOfDread(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.5, s.radius());
        int run = Math.max(1, s.duration());
        Vector f = flat(p.getLocation());
        Location at = up(p.getLocation(), 1), over = p.getLocation().subtract(f.clone().multiply(1.6)).add(0, 4.4, 0);
        Act a = act(c);
        Prop head = a.thing(Thing.DRAGON_HEAD, over, 5.6, yaw(f)).grow(4), jaw = a.thing(Thing.DRAGON_JAW, over, 5.6, yaw(f)).grow(4);
        head.turn(yaw(f).rotateX(-0.35f), 5);
        jaw.turn(yaw(f).rotateX(0.55f), 5);
        c.sound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 0.6f);
        c.sound(at, Sound.ENTITY_RAVAGER_ROAR, 1.6f, 0.5f);
        List<LivingEntity> afraid = new ArrayList<>();
        a.go(Math.max(run, 14) + 2, k -> {
            if (k == 2) {
                impact(c, at, 1.6);
                for (LivingEntity e : c.enemies(at, r)) {
                    if (!c.hit(e, s.damage())) continue;
                    afraid.add(e);
                    // (whoever rides somebody can't turn around)
                    if (e.isInsideVehicle() || !e.getPassengers().isEmpty()) continue;
                    Location l = e.getLocation();
                    l.setDirection(away(p.getLocation(), e));
                    e.teleport(l);
                }
            }
            if (k <= 12 && k % 3 == 1) {
                d().shockwave(up(p.getLocation(), 0.4 + k * 0.1), t, 0.6, r * 1.05, c.n(8), 9, 0.3f);
                d().pulse(over, k % 2 == 0 ? t.accent() : t.primary(), 1.5f, (float) (r * 10), 225, 9, 1, 11);
                head.turn(yaw(f).rotateX(-0.35f + (float) some(0.08)).rotateZ((float) some(0.06)), 2);
                jaw.turn(yaw(f).rotateX(0.55f + (float) some(0.12)), 2);
            }
            if (k > 2 && k <= run + 2) for (LivingEntity e : afraid) {
                if (!there(e) || e.getWorld() != at.getWorld()) continue;
                push(c, e, away(p.getLocation(), e).multiply(0.42).setY(Math.min(0.05, e.getVelocity().getY())));
                if (k % 4 == 0) d().sprite(t, up(e.getLocation(), 0.2), t.secondary(), 200, 0.4f, 9);
            }
        });
        return true;
    }

    /** Dragonstrafe: a dragon flies over you and burns a road into the ground. */
    private boolean dragonstrafe(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector f = flat(p.getLocation()), side = right(f);
        double half = Math.max(1, s.radius()), long_ = Math.max(4, s.range()), fast = 1.35, high = 9;
        int burn = Math.max(10, s.duration()), lead = (int) (16 / fast), pass = (int) Math.ceil(long_ / fast);
        Location start = p.getLocation().add(f.clone().multiply(1.5));
        Act a = act(c);
        Location in = start.clone().subtract(f.clone().multiply(16)).add(0, high + 9, 0);
        Prop dragon = a.thing(Thing.DRAGON, in, 11, along(f.clone().setY(-0.35)));
        Ray fire = a.ray(in, t.primary(), 235), heart = a.ray(in, t.accent(), 245);
        c.sound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 0.8f);
        record Fire(int until, TextDisplay flame) {}
        Deque<Fire> fires = new ArrayDeque<>();
        double[] road = {0};
        double[] y = {ground(start, 12).getY()};
        int[] n = {0};
        a.go(lead + pass + burn, k -> {
            double at = (k - lead) * fast;
            if (k <= lead + pass + 14) {
                // down behind the caster, low over the road, and up again at its end
                double over = at < 0 ? high + 9 * Math.pow(-at / 16, 1.6) : at > long_ ? high + (at - long_) * 0.55 : high;
                Location now = start.clone().add(f.clone().multiply(at)), next = start.clone().add(f.clone().multiply(at + 1));
                now.setY(p.getWorld() == start.getWorld() ? y[0] + over : start.getY() + over);
                next.setY(now.getY() + (at < 0 ? -0.5 : at > long_ ? 0.5 : 0));
                dragon.to(now, 1);
                if (k % 3 == 0) dragon.turn(along(way(now, next)), 4);
                if (k % 12 == 0) c.sound(now, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.8f, 0.6f);
                if (at >= -2 && at <= long_) {
                    Location mouth = now.clone().add(f.clone().multiply(4.6)).subtract(0, 0.6, 0), hit = step(level(start, f, at, y[0]));
                    if (Math.abs(hit.getY() - y[0]) < 4) y[0] = hit.getY();
                    fire.between(mouth, up(hit, 0.1), 2.6, 1);
                    heart.between(mouth, up(hit, 0.1), 0.9, 1);
                    d().blast(up(hit, 0.6), t, 3.4f, 9);
                    if (k % 5 == 0) c.sound(hit, t.cast(), 1.5f, 0.7f);
                }
                if (at > long_) {
                    fire.aim(now, f, 0.05, 0.02, 1);
                    heart.aim(now, f, 0.05, 0.02, 1);
                }
                if (k == lead + pass + 9) dragon.size(1, 6);
                if (k == lead + pass + 14) dragon.burst();
            }
            if (at > road[0] && road[0] < long_) {
                // the road burns as far as he has come
                while (road[0] < Math.min(at, long_)) {
                    double d = road[0];
                    Location mid = step(level(start, f, d, y[0]));
                    if ((int) (d / 2.7) != (int) ((d - 0.9) / 2.7) || d == 0) for (int i = -1; i <= 1; i += 2) {
                        Location flame = step(mid.clone().add(side.clone().multiply(i * half * 0.55 + some(0.4))));
                        fires.addLast(new Fire(k + burn, a.flame(flame, LightFont.Pic.CROWN, i < 0 ? t.primary() : Displays.lit(t.primary(), 0.3), 2.1f, 2.4f)));
                    }
                    if ((int) (d / 4) != (int) ((d - 0.9) / 4)) d().cracks(up(mid, 0.05), t, (float) (half * 2.2), burn);
                    road[0] += 0.9;
                }
            }
            while (!fires.isEmpty() && fires.peekFirst().until <= k) out(fires.pollFirst().flame);
            if (k % 5 == 0 && at > 0) {
                n[0]++;
                double done = Math.min(road[0], long_);
                for (LivingEntity e : c.enemies(start.clone().add(f.clone().multiply(done / 2)), done / 2 + half + 3)) {
                    Vector v = e.getLocation().toVector().subtract(start.toVector());
                    double ahead = v.dot(f);
                    if (ahead < -1 || ahead > done + 0.5 || Math.abs(v.dot(side)) > half + e.getWidth() / 2) continue;
                    // (what burnt first goes out first)
                    if (k - lead - Math.max(0, Math.min(long_, ahead)) / fast > burn) continue;
                    // (whoever is high in the air over it doesn't burn)
                    if (e.getLocation().getY() - ground(e.getLocation(), 5).getY() > 3.5) continue;
                    c.hit(e, s.damage(), third(n[0]));
                }
            }
        });
        return true;
    }

    private static Location level(Location start, Vector f, double at, double y) {
        Location l = start.clone().add(f.clone().multiply(at));
        l.setY(y);
        return l;
    }

    // =====================================================================================
    //                                         DJINN
    // =====================================================================================

    /** Genie's Fist: a giant fist of smoke shoots out of your lamp. */
    private boolean geniesFist(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(0.8, s.radius()), far = Math.max(2, s.range());
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location lamp = up(p.getLocation(), 0.75).add(dir.clone().multiply(0.95)).add(right(dir).multiply(0.45)), wall = wall(p.getEyeLocation(), p.getEyeLocation().add(dir.clone().multiply(far)));
        double reach = wall == null ? far : Math.max(1.5, p.getEyeLocation().distance(wall) - 0.8);
        int out = 5;
        Act a = act(c).self();
        a.thing(Thing.LAMP, lamp, 0.95, yaw(right(dir))).grow(2);
        Prop fist = a.thing(Thing.FIST, lamp, 0.4, along(dir));
        fist.size(r * 1.75, out);
        Location first = p.getEyeLocation().subtract(0, 0.4, 0);
        c.sound(lamp, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1.2f, 0.7f);
        c.sound(lamp, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f);
        Set<UUID> hurt = new HashSet<>();
        Location[] at = {first.clone()};
        a.go(out + 9, k -> {
            if (k > out) {
                if (k == out + 3) fist.gone(5);
                if (k % 2 == 0) d().smoke(at[0].clone().add(some(0.8), some(0.6), some(0.8)), t.primary(), 1.8f, 16);
                return;
            }
            double u = k / (double) out;
            Location next = first.clone().add(dir.clone().multiply(reach * u * (2 - u)));
            fist.to(next, 1).turn(along(dir).rotateZ((float) (k * 0.25)), 1);
            for (double w = 0.15; w < 1; w += 0.28) d().smoke(at[0].clone().add(next.clone().subtract(at[0]).toVector().multiply(w)).add(some(0.4), some(0.4), some(0.4)), k % 2 == 0 ? t.primary() : t.secondary(), 1.5f, 18);
            d().spark(t, lamp, next, t.accent(), 225, 0.45f, 4);
            for (LivingEntity e : line(c, at[0], next.clone().add(dir.clone().multiply(0.8)), r)) {
                if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                Location m = middle(e);
                impact(c, m, 1.5);
                c.sound(m, Sound.ENTITY_IRON_GOLEM_ATTACK, 1.6f, 0.6f);
                Vector v = dir.clone().setY(0);
                e.setVelocity((v.lengthSquared() < 1e-3 ? away(p.getLocation(), e) : v.normalize()).multiply(2.2).setY(0.5));
                engine.soften(e);
            }
            at[0] = next;
        });
        return true;
    }

    /** Shell Game: four of you, one on every side of somebody, and only one of them is real. */
    private boolean shellGame(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int meet = Math.max(6, s.duration()), me = rnd().nextInt(4);
        double first = rnd().nextDouble(TAU), far = 5;
        // the place of the real one: a side with room for them (the others are only smoke)
        Location feet = e.getLocation(), mine = null;
        for (int i = 0; i < 4 && mine == null; i++) {
            int side = (me + i) % 4;
            Location test = room(p, step(round(feet, far, first + side * TAU / 4)));
            if (test != null && wall(up(feet, 1), up(test, 1)) == null) {
                mine = test;
                me = side;
            }
        }
        if (mine == null) mine = room(p, feet.clone().add(away(p.getLocation(), e).multiply(-1.6)));
        if (mine == null) return c.fail("No space there!");
        Location from = p.getLocation();
        mine.setDirection(feet.toVector().subtract(mine.toVector()).setY(0.0001));
        dismount(p);
        puff(c, from);
        if (!p.teleport(mine)) return c.fail("You can't get there!");
        engine.soften(p);
        int real = me;
        Act a = act(c).self();
        Prop[] doubles = new Prop[4];
        for (int i = 0; i < 4; i++) {
            Location l = i == me ? mine : step(round(feet, far, first + i * TAU / 4));
            puff(c, l);
            if (i != me) doubles[i] = a.standing(Thing.SMOKE_MAN, l, 2, yaw(way(l, feet)));
        }
        c.sound(from, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.2f, 0.8f);
        c.sound(feet, t.cast(), 1.2f, 1.1f);
        a.go(meet + 3, k -> {
            if (!there(e) || e.getWorld() != p.getWorld()) {
                a.end();
                return;
            }
            Location now = e.getLocation();
            if (k < meet) {
                double u = k / (double) meet, at = far + (1.1 - far) * u * u;
                for (int i = 0; i < 4; i++) {
                    if (i == real) continue;
                    Location l = step(round(now, at, first + i * TAU / 4)).add(0, Math.abs(Math.sin(k * 0.6 + i)) * 0.18, 0);
                    doubles[i].to(l, 2).turn(yaw(way(l, now)).rotateX(0.18f), 2);
                    if (k % 5 == i % 5) d().smoke(up(l, 0.4), t.primary(), 0.8f, 10);
                }
                // and the caster runs with them, whatever they look at
                Vector to = now.toVector().subtract(p.getLocation().toVector()).setY(0);
                double left = to.length() - 1.3;
                if (left > 0.1) p.setVelocity(to.normalize().multiply(Math.min(0.85, left / (meet - k + 1) * 1.7)).setY(Math.min(0.1, p.getVelocity().getY())));
                if (k % 4 == 0) c.sound(now, Sound.ENTITY_VEX_CHARGE, 0.6f, 0.9f + (float) u * 0.6f);
                return;
            }
            if (k == meet) {
                for (Prop x : doubles) if (x != null) {
                    puff(c, x.at());
                    x.burst();
                }
                Location m = middle(e);
                impact(c, m, 1.5);
                c.sound(m, Sound.ENTITY_IRON_GOLEM_ATTACK, 1.4f, 0.9f);
                Set<LivingEntity> all = new HashSet<>(c.enemies(m, Math.max(0.5, s.radius())));
                all.add(e);
                for (LivingEntity x : all) if (c.hit(x, s.damage())) x.setVelocity(x == e ? new Vector(0, 0.55, 0) : away(m, x).multiply(0.6).setY(0.35));
            }
        });
        return true;
    }

    private void puff(Cast c, Location feet) {
        for (int i = 0; i < 4; i++) d().smoke(up(feet, 0.3 + i * 0.45).add(some(0.3), 0, some(0.3)), i % 2 == 0 ? c.theme().primary() : c.theme().secondary(), 1.5f, 16);
        d().burst(up(feet, 1), c.theme(), 5, 1, 9);
    }

    /** Worm of the Dunes: the ground turns into sand, and something bursts out of it right under whoever stands there. */
    private boolean wormOfTheDunes(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius()), size = 5, bite = 2.3;
        int dur = Math.max(10, s.duration());
        Act a = act(c);
        List<TextDisplay> sand = a.keep(d().carpet(up(at, 0.06), LightFont.Pic.SAND, Color.fromRGB(0xE3BE7A), 255, 0f, (float) (r * 2.15), 9, 0));
        Prop worm = a.standing(Thing.WORM, up(at, -size), size, yaw(0));
        c.sound(at, t.cast(), 1.4f, 0.5f);
        c.sound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1.6f, 0.4f);
        Location[] now = {at.clone()};
        UUID[] before = {null};
        a.go(dur + 4, k -> {
            int beat = k % 10;
            if (k % 30 == 0) d().spread(sand, (float) (k * 0.0016), (float) (r * 2.15), 255, 30);
            if (k % 3 == 0) {
                // it moves under the sand
                Location l = up(now[0], 0.1).add(some(1.2), 0, some(1.2));
                d().smoke(l, Color.fromRGB(0xD9B36C), 1.4f, 14);
            }
            if (k > dur) return;
            if (beat == 4) {
                worm.to(up(now[0], -size), 4);
                LivingEntity e = nearest(c, up(at, 1), r + 0.5, x -> !x.getUniqueId().equals(before[0]) && flatDistance(x.getLocation(), at) <= r + 0.5);
                if (e == null) e = nearest(c, up(at, 1), r + 0.5, x -> flatDistance(x.getLocation(), at) <= r + 0.5);
                before[0] = e == null ? null : e.getUniqueId();
                Location to = e == null ? round(at, rnd().nextDouble(r * 0.7), rnd().nextDouble(TAU)) : e.getLocation();
                to = ground(up(to, 1), 6);
                for (double w = 0.2; w <= 1; w += 0.2) d().smoke(up(now[0].clone().add(to.clone().subtract(now[0]).toVector().multiply(w)), 0.15), Color.fromRGB(0xD9B36C), 1.3f, 12);
                now[0] = to;
            }
            // (it is under the ground while it moves on)
            if (beat == 8) worm.to(up(now[0], -size * 0.98), 0);
            if (beat == 9) worm.to(up(now[0], -0.5), 2);
            if (beat != 0) return;
            LivingEntity e = nearest(c, up(at, 1), r + 0.5, x -> x.getUniqueId().equals(before[0]));
            if (e != null && flatDistance(e.getLocation(), now[0]) < bite * 1.6) {
                // (a step to the side doesn't help)
                now[0] = ground(up(e.getLocation(), 1), 6);
                worm.to(up(now[0], -0.5), 1);
            }
            Location hole = now[0];
            d().burst(up(hole, 0.6), t, c.n(7), 2, 11);
            for (int i = 0; i < 7; i++) d().smoke(up(round(hole, 1.2, i * TAU / 7), 0.4), Color.fromRGB(0xE3BE7A), 1.8f, 17);
            d().shockwave(up(hole, 0.2), t, 0.4, bite * 1.2, c.n(8), 8, 0.26f);
            c.sound(hole, Sound.ENTITY_WITHER_BREAK_BLOCK, 1.1f, 0.6f);
            c.sound(hole, Sound.ENTITY_PHANTOM_BITE, 1.3f, 0.5f);
            for (LivingEntity x : tower(c, hole, bite, 1.5, 3)) {
                if (!c.hit(x, s.damage(), third(k / 10))) continue;
                x.setVelocity(x.getVelocity().multiply(0.3).setY(0.36));
                engine.soften(x);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        FENRIR
    // =====================================================================================

    /** The Pack: wolves run ahead of you, and each of them hunts down an enemy. */
    private boolean thePack(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int many = Math.max(1, Math.min(12, s.duration()));
        double far = Math.max(4, s.range()), fast = 0.72;
        Vector f = flat(p.getLocation()), side = right(f);
        Act a = act(c);
        final class Wolf {
            Location at;
            Prop body;
            Vector dir = f.clone();
            LivingEntity prey;
            boolean done;
        }
        List<Wolf> pack = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            Wolf w = new Wolf();
            w.at = step(p.getLocation().add(side.clone().multiply((i - (many - 1) / 2.0) * 1.5)).add(f.clone().multiply(i % 2 == 0 ? 0.8 : 1.8)));
            w.body = a.standing(Thing.WOLF, w.at, 1.9, yaw(f)).grow(4);
            d().smoke(up(w.at, 0.5), t.secondary(), 1.4f, 12);
            pack.add(w);
        }
        c.sound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.8f, 0.8f);
        c.sound(p.getLocation(), t.cast(), 1f, 1.2f);
        Set<UUID> bitten = new HashSet<>();
        Location den = p.getLocation();
        a.go((int) (far / fast) + 14, k -> {
            boolean left = false;
            for (int i = 0; i < pack.size(); i++) {
                Wolf w = pack.get(i);
                if (w.done) continue;
                left = true;
                if (w.prey == null || !there(w.prey) || bitten.contains(w.prey.getUniqueId()) || w.prey.getWorld() != w.at.getWorld()) {
                    // the closest one that no other wolf is after yet, if there is one
                    Set<UUID> taken = new HashSet<>(bitten);
                    for (Wolf o : pack) if (o != w && !o.done && o.prey != null) taken.add(o.prey.getUniqueId());
                    w.prey = nearest(c, up(w.at, 1), far, x -> !taken.contains(x.getUniqueId()) && flatDistance(x.getLocation(), den) < far + 4);
                    if (w.prey == null) w.prey = nearest(c, up(w.at, 1), far, x -> !bitten.contains(x.getUniqueId()));
                }
                if (w.prey != null) {
                    Vector to = w.prey.getLocation().toVector().subtract(w.at.toVector()).setY(0);
                    if (to.lengthSquared() > 1e-3) w.dir = w.dir.multiply(0.55).add(to.normalize().multiply(0.45));
                    if (w.dir.lengthSquared() < 1e-3) w.dir = f.clone();
                    w.dir.normalize();
                }
                Location next = step(w.at.clone().add(w.dir.clone().multiply(fast)));
                // (a wolf jumps up two blocks, but doesn't run through a house)
                if (next.getY() - w.at.getY() > 2.3) next = w.at.clone();
                boolean leap = w.prey != null && w.prey.getLocation().distanceSquared(w.at) < 6;
                w.at = next;
                w.body.to(up(next, leap ? 0.45 : Math.abs(Math.sin(k * 0.55 + i)) * 0.22), 1).turn(yaw(w.dir).rotateX(leap ? -0.35f : 0), 2);
                if (k % 4 == 0) d().sprite(t, up(next, 0.2), t.primary(), 200, 0.35f, 9);
                if (w.prey == null || flatDistance(w.prey.getLocation(), w.at) > 1.1 + w.prey.getWidth() / 2 || Math.abs(w.prey.getLocation().getY() - w.at.getY()) > 2.4) continue;
                LivingEntity e = w.prey;
                w.done = true;
                w.body.gone(5);
                Location m = middle(e);
                d().smoke(m, t.secondary(), 1.6f, 13);
                if (!bitten.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                d().claws(m, t, 2.4f);
                impact(c, m, 0.9);
                c.sound(m, Sound.ENTITY_PHANTOM_BITE, 1.4f, 0.8f);
                e.setVelocity(w.dir.clone().multiply(0.5).setY(0.3));
            }
            if (!left) a.end();
        });
        return true;
    }

    /** Over the Shoulder: you lunge at somebody, bite, and throw them far behind you. */
    private boolean overTheShoulder(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        dismount(p);
        Act a = act(c).self();
        c.sound(p.getLocation(), t.cast(), 1.3f, 1f);
        c.sound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.4f, 0.9f);
        Vector dir = way(up(p.getLocation(), 1), middle(e));
        a.go(16, k -> {
            if (!there(e) || e.getWorld() != p.getWorld()) {
                a.end();
                return;
            }
            Vector to = e.getLocation().toVector().subtract(p.getLocation().toVector());
            double far = to.length();
            if (far > 1.7 + e.getWidth() / 2 && k < 15) {
                fly(p, to.multiply(Math.min(1.5, far * 0.6) / far).add(new Vector(0, 0.06, 0)));
                if (k % 2 == 0) d().ghost(p.getLocation(), k % 4 == 0 ? t.primary() : t.secondary(), 8);
                return;
            }
            // (too far away after all: they ran, or something was in the way)
            if (far > 4 + e.getWidth()) {
                a.end();
                return;
            }
            p.setVelocity(new Vector(0, 0.1, 0));
            Location m = middle(e);
            d().claws(m, t, 3f);
            impact(c, m, 1.2);
            c.sound(m, Sound.ENTITY_PHANTOM_BITE, 1.7f, 0.6f);
            if (c.hit(e, s.damage())) {
                Vector back = dir.clone().setY(0);
                back = back.lengthSquared() < 1e-3 ? flat(p.getLocation()).multiply(-1) : back.normalize().multiply(-1);
                dismount(e);
                e.setVelocity(back.multiply(1.35).setY(0.95));
                engine.soften(e);
                d().over(d().crescent(m, back.clone().setY(0.8), t, 3f, 0f), 8);
                c.sound(m, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.5f);
            }
            a.end();
        });
        return true;
    }

    /** True Form: a howl, and then you are as big as the wolf of the legends for a while. */
    private boolean trueForm(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.5, s.radius());
        int dur = Math.max(1, s.duration());
        // (effects.frenzy-*-level) without potion effects the shield takes its share off every hit, and their own blows do what Strength would add
        int strength = plugin.getConfig().getInt("effects.frenzy-strength-level", 1), resist = plugin.getConfig().getInt("effects.frenzy-resistance-level", 1);
        if (plugin.powers().abilityPotionsOn()) {
            buff(p, PotionEffectType.SPEED, plugin.getConfig().getInt("effects.frenzy-speed-level", 3), dur);
            buff(p, PotionEffectType.STRENGTH, strength, dur);
            buff(p, PotionEffectType.RESISTANCE, resist, dur);
        } else plugin.combat().fury(p, strength, dur);
        plugin.combat().shield(p, resist, dur);
        Location base = p.getLocation(), mid = up(base, 1);
        Vector f = flat(base);
        Act a = act(c).self().last(() -> {
            engine.undo(p, "true-form");
            if (p.isOnline() && !p.isDead()) {
                d().burst(up(p.getLocation(), 1), t, c.n(10), 1.6, 9);
                c.sound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.9f, 0.8f);
            }
        });
        // (only where a giant has room)
        if (fits(p, base, 1.45)) engine.change(p, Attribute.SCALE, "true-form", 0.45, dur + 5);
        Prop spirit = a.standing(Thing.WOLF, base.clone().subtract(f.clone().multiply(2.4)), 7.5, yaw(f).rotateX(-0.35f)).grow(6);
        c.sound(mid, Sound.ENTITY_WOLF_GROWL, 2f, 0.4f);
        c.sound(mid, Sound.ENTITY_RAVAGER_ROAR, 1.6f, 0.6f);
        impact(c, mid, 2.4);
        d().shockwave(up(base, 0.3), t, 0.4, r, c.n(26), 9, 0.34f);
        d().pillar(base, t.accent(), 230, 0.8f, 24f, 3, 14);
        Fx.expandingRing(plugin, up(base, 0.1), r, 9, t.primary(), t.secondary());
        for (LivingEntity e : c.enemies(mid, r)) {
            if (!c.hit(e, s.damage())) continue;
            e.setVelocity(away(base, e).multiply(1.1).setY(Math.max(0.5, e.getVelocity().getY())));
            engine.soften(e);
        }
        Location[] last = {base};
        a.go(dur, k -> {
            Location l = p.getLocation();
            if (k <= 12 && k % 4 == 0) d().pulse(up(base, 3), t.primary(), 1f, (float) (r * 9), 220, 9, 1, 11);
            if (k == 20) spirit.gone(8);
            if (k % 3 == 0) {
                // eyes like coals, and the ground shakes under every step
                Vector look = l.getDirection(), side = right(look);
                Location eye = p.getEyeLocation().add(look.clone().multiply(0.35));
                for (int i = -1; i <= 1; i += 2) {
                    Location one = eye.clone().add(side.clone().multiply(i * 0.2));
                    TextDisplay glow = d().roundOrb(one, t.accent(), 0.7f, 255, 5);
                    p.hideEntity(plugin, glow);
                }
            }
            if (k % 2 == 0) d().sprite(t, up(l, rnd().nextDouble(0.2, 2.6)).add(some(0.7), 0, some(0.7)), k % 4 == 0 ? t.accent() : t.secondary(), 210, 0.28f, 9);
            if (p.isOnGround() && l.getWorld() == last[0].getWorld() && l.distanceSquared(last[0]) > 7) {
                last[0] = l;
                d().cracks(up(l, 0.05), t, 2.2f, 18);
                c.sound(l, Sound.ENTITY_IRON_GOLEM_ATTACK, 0.7f, 0.5f);
            }
        });
        return true;
    }

    /** A potion effect for the caster, level 1 = I (only while abilities give any: effects.potion-effects). */
    private static void buff(Player p, PotionEffectType type, int level, int ticks) {
        int lvl = Math.max(0, Math.min(5, level));
        if (lvl > 0 && ticks > 0) p.addPotionEffect(new PotionEffect(type, ticks, lvl - 1, false, false, true));
    }
}
