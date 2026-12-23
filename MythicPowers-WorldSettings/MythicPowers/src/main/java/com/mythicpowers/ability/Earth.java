package com.mythicpowers.ability;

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
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The abilities of Tremor, Geode, Graviton, Bramble, Glacier and Torrent (2.10.0). */
final class Earth extends Moves {

    Earth(AbilityEngine engine) {
        super(engine);
    }

    @Override
    boolean cast(Cast c) {
        int slot = c.slot();
        return switch (c.power()) {
            case TREMOR -> slot == 1 ? boulderBelt(c) : slot == 2 ? catapult(c) : earthquake(c);
            case GEODE -> slot == 1 ? shatterstar(c) : slot == 2 ? prism(c) : crystalTide(c);
            case GRAVITON -> slot == 1 ? thousandTons(c) : slot == 2 ? satellite(c) : fallUp(c);
            case BRAMBLE -> slot == 1 ? flytrap(c) : slot == 2 ? vineSwing(c) : angryForest(c);
            case GLACIER -> slot == 1 ? snowball(c) : slot == 2 ? blackIce(c) : snowGlobe(c);
            case TORRENT -> slot == 1 ? bubble(c) : slot == 2 ? surfsUp(c) : kraken(c);
            default -> false;
        };
    }

    private static final Color DUST = Color.fromRGB(0xB8A07C);

    // =====================================================================================
    //                                        TREMOR
    // =====================================================================================

    /** Boulder Belt: four boulders circle you and smash whoever comes close; arrows break on them. */
    private boolean boulderBelt(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.2, s.radius());
        int dur = Math.max(10, s.duration()), many = 4;
        Act a = act(c).self();
        List<Prop> rocks = new ArrayList<>();
        Location l0 = p.getLocation();
        for (int i = 0; i < many; i++) {
            Location in = up(round(l0, r, i * TAU / many), -0.8);
            rocks.add(a.thing(Thing.BOULDER, in, 1.35, yaw(i)));
            d().cracks(up(round(l0, r, i * TAU / many), 0.05), t, 1.8f, 24);
        }
        c.sound(l0, t.cast(), 1.3f, 0.6f);
        c.sound(l0, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.8f, 0.7f);
        Map<UUID, Integer> last = new HashMap<>();
        Set<UUID> met = new HashSet<>();
        a.go(dur, k -> {
            Location m = up(p.getLocation(), 0.95);
            double turn = k * 0.17;
            if (k % 2 == 0) for (int i = 0; i < many; i++) {
                double w = turn + i * TAU / many;
                Location at = round(m, r, w).add(0, Math.sin(k * 0.1 + i * 1.6) * 0.25 - Math.max(0, 6 - k) * 0.25, 0);
                rocks.get(i).to(at, Displays.WITH_THEM).turn(yaw(w * 2).rotateX((float) (k * 0.12)), 2);
                if (k % 6 == i) d().smoke(at, DUST, 0.8f, 10);
            }
            if (k % 16 == 1) c.sound(m, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 0.4f);
            for (LivingEntity e : c.enemies(m, r + 0.55)) {
                Integer then = last.get(e.getUniqueId());
                if (then == null || k - then >= 10) {
                    last.put(e.getUniqueId(), k);
                    if (c.hit(e, s.damage())) {
                        Location at = middle(e);
                        d().burst(at, t, c.n(5), 1.3, 8);
                        for (int i = 0; i < 3; i++) d().smoke(at.clone().add(some(0.4), some(0.4), some(0.4)), DUST, 1.1f, 11);
                        c.sound(at, t.impact(), 1.2f, 0.8f);
                    }
                }
                push(c, e, away(p.getLocation(), e).multiply(0.8).setY(0.32));
            }
            ward(c, m, r, met, Sound.ENTITY_ITEM_BREAK);
        });
        return true;
    }

    /** Catapult: a pillar of stone shoots out of the ground and throws everyone on it into the sky, you too if you stand there. */
    private boolean catapult(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(0.8, s.radius()), size = 3.4;
        boolean me = flatDistance(at, p.getLocation()) < 2.2 && Math.abs(at.getY() - p.getLocation().getY()) < 2;
        if (me) at = ground(p.getLocation(), 4);
        Location foot = at;
        Act a = act(c);
        Prop pillar = a.standing(Thing.PILLAR, up(foot, -size - 0.2), size, yaw(flat(p.getLocation()).multiply(-1)));
        d().cracks(up(foot, 0.05), t, (float) (r * 1.7), 34);
        ring(up(foot, 0.12), r, 0, t.primary(), 1.4f);
        c.sound(foot, Sound.ENTITY_WITHER_BREAK_BLOCK, 1f, 0.5f);
        a.go(30, k -> {
            if (k <= 4) for (int i = 0; i < 3; i++) d().smoke(up(round(foot, rnd().nextDouble(r), rnd().nextDouble(TAU)), 0.1), DUST, 1.2f, 12);
            if (k == 4) pillar.to(up(foot, -0.1), 3);
            if (k == 6) {
                c.sound(foot, Sound.BLOCK_PISTON_EXTEND, 1.8f, 0.5f);
                c.sound(foot, t.impact(), 1.5f, 0.6f);
                d().shockwave(up(foot, 0.25), t, 0.3, r * 1.3, c.n(14), 8, 0.28f);
                d().burst(up(foot, 1), t, c.n(9), 2, 11);
                for (int i = 0; i < 8; i++) d().smoke(up(round(foot, r * 0.8, i * TAU / 8), 0.4), DUST, 1.8f, 16);
                for (LivingEntity e : tower(c, foot, r, 1.5, 3.5)) {
                    if (!c.hit(e, s.damage())) continue;
                    dismount(e);
                    e.setVelocity(away(foot, e).multiply(0.12).setY(1.25));
                    engine.soften(e);
                }
                if (me && !p.isDead() && p.getWorld() == foot.getWorld() && flatDistance(p.getLocation(), foot) < 2.6) {
                    dismount(p);
                    Vector look = flat(p.getLocation());
                    fly(p, look.multiply(0.4).setY(1.45));
                }
            }
            if (k == 20) pillar.to(up(foot, -size - 0.2), 9);
        });
        return true;
    }

    /** Earthquake: the ground around you breaks open and hits everyone who stands on it. */
    private boolean earthquake(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = ground(c.player().getLocation(), 20);
        double r = Math.max(2, s.radius());
        int dur = Math.max(10, s.duration()), plates = 11;
        Act a = act(c);
        List<Prop> slabs = new ArrayList<>();
        List<Location> place = new ArrayList<>();
        for (int i = 0; i < plates; i++) {
            double far = r * (i % 3 == 0 ? 0.35 : i % 3 == 1 ? 0.62 : 0.86);
            Location l = ground(up(round(at, far, i * 2.4), 2), 7);
            place.add(l);
            slabs.add(a.thing(Thing.SLAB, up(l, -0.55), 1.9 + (i % 4) * 0.35, yaw(i * 1.3)));
        }
        c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, 0.4f);
        c.sound(at, t.cast(), 2f, 0.4f);
        a.go(dur, k -> {
            if (k % 40 == 1) d().cracks(up(at, 0.06), t, (float) (r * 2), 46);
            if (k % 24 == 12) d().cracks(up(round(at, r * 0.5, rnd().nextDouble(TAU)), 0.06), t, (float) r, 34);
            for (int i = 0; i < 2; i++) d().smoke(up(ground(up(round(at, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 1), 4), 0.2), DUST, 1.5f, 16);
            int beat = k % 10;
            if (beat == 8) for (int i = 0; i < plates; i++) {
                // the plates jump up and lean, each to its own side
                slabs.get(i).to(up(place.get(i), 0.05 + rnd().nextDouble(0.75)), 2).turn(yaw(i * 1.3).rotateX((float) some(0.55)).rotateZ((float) some(0.55)), 2);
            }
            if (beat == 3) for (int i = 0; i < plates; i++) slabs.get(i).to(up(place.get(i), -0.4), 5).turn(yaw(i * 1.3).rotateX((float) some(0.2)), 5);
            if (beat != 0) return;
            d().shockwave(up(at, 0.25), t, 0.5, r, c.n(10), 9, 0.26f);
            c.sound(at, Sound.ENTITY_WITHER_BREAK_BLOCK, 1.3f, 0.5f);
            c.sound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1.4f, 0.4f);
            for (LivingEntity e : tower(c, at, r, 4, 6)) {
                // (whoever is in the air doesn't feel it)
                Location l = e.getLocation();
                if (!e.isOnGround() && l.getY() - ground(l, 3).getY() > 0.35) continue;
                if (c.hit(e, s.damage(), third(k / 10))) e.setVelocity(new Vector(some(0.12), 0.2, some(0.12)));
            }
        });
        return true;
    }

    // =====================================================================================
    //                                         GEODE
    // =====================================================================================

    /** Shatterstar: a crystal that breaks into splinters on its way. */
    private boolean shatterstar(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int many = Math.max(1, Math.min(24, s.duration()));
        double r = Math.max(0.3, s.radius()), far = Math.max(3, s.range()), fast = 1.5, breaks = Math.min(9, far * 0.45);
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location from = p.getEyeLocation().add(dir.clone().multiply(0.8)).subtract(0, 0.3, 0);
        Act a = act(c);
        Prop big = a.thing(Thing.CRYSTAL, from, 1.7, along(dir));
        c.sound(from, t.cast(), 1.3f, 0.8f);
        Set<UUID> hurt = new HashSet<>();
        Location at = from.clone();
        List<Prop> shards = new ArrayList<>();
        List<Vector> ways = new ArrayList<>();
        List<Location> places = new ArrayList<>();
        boolean[] broken = {false};
        a.go((int) Math.ceil(far / fast) + 2, k -> {
            if (!broken[0]) {
                Location next = at.clone().add(dir.clone().multiply(fast)), wall = wall(at, next);
                big.to(wall != null ? wall : next, 1).turn(along(dir).rotateZ(k * 0.6f), 1);
                d().sprite(t, at.clone().add(some(0.3), some(0.3), some(0.3)), k % 2 == 0 ? t.primary() : t.accent(), 230, 0.35f, 10);
                boolean met = false;
                for (LivingEntity e : line(c, at, next, r)) met |= strike(c, e, dir, hurt);
                at.add(dir.clone().multiply(fast));
                if (wall == null && !met && at.distance(from) < breaks) return;
                broken[0] = true;
                Location b = wall != null ? wall.clone().subtract(dir.clone().multiply(0.3)) : at.clone();
                big.burst();
                d().burst(b, t, c.n(10), 1.8, 10);
                d().flash(b, t.accent(), 2.4f, 7);
                c.sound(b, t.impact(), 1.6f, 1.1f);
                c.sound(b, Sound.BLOCK_GLASS_BREAK, 1.2f, 1.3f);
                if (wall != null) {
                    a.end();
                    return;
                }
                for (int i = 0; i < many; i++) {
                    double w = many == 1 ? 0 : (i / (double) (many - 1) - 0.5) * Math.toRadians(66);
                    Vector v = dir.clone().rotateAroundY(w).add(new Vector(0, some(0.05), 0)).normalize();
                    ways.add(v);
                    places.add(b.clone());
                    shards.add(a.thing(Thing.SHARD, b, 1.05, along(v)));
                }
                return;
            }
            for (int i = 0; i < shards.size(); i++) {
                Location now = places.get(i);
                if (now == null) continue;
                Vector v = ways.get(i);
                Location next = now.clone().add(v.clone().multiply(fast)), wall = wall(now, next);
                shards.get(i).to(wall != null ? wall : next, 1);
                if ((k + i) % 2 == 0) d().sprite(t, now, i % 2 == 0 ? t.accent() : t.primary(), 220, 0.24f, 8);
                for (LivingEntity e : line(c, now, next, r)) strike(c, e, v, hurt);
                places.set(i, wall != null ? null : next);
                if (wall != null) c.sound(wall, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.6f, 1.5f);
            }
        });
        return true;
    }

    /** The crystal or one of its splinters meets somebody: each of them is hurt once. */
    private boolean strike(Cast c, LivingEntity e, Vector dir, Set<UUID> hurt) {
        if (!hurt.add(e.getUniqueId()) || !c.hit(e, c.spec().damage())) return false;
        d().burst(middle(e), c.theme(), c.n(6), 1.3, 9);
        c.sound(middle(e), c.theme().impact(), 1f, 1.3f);
        e.setVelocity(dir.clone().multiply(0.4).setY(0.25));
        return true;
    }

    /** Prism: it breaks the light into three beams, and they turn around it. */
    private boolean prism(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        // (lower on the water: only the heads of those who swim are above it)
        Location foot = ground(look(c, 12), 12);
        boolean lake = foot.getBlock().isLiquid();
        Location at = up(foot, lake ? 0.35 : 1.5);
        double far = Math.max(1.5, s.range());
        int dur = Math.max(10, s.duration());
        Color[] light = {t.primary(), Color.fromRGB(0x5CE1FF), Color.fromRGB(0xFFD84A)};
        Act a = act(c);
        Prop glass = a.thing(Thing.PRISM, at, 2).grow(6);
        List<Ray> beams = new ArrayList<>();
        for (Color x : light) {
            beams.add(a.ray(at, x, 235));
            beams.add(a.ray(at, Color.WHITE, 255));
        }
        a.keep(d().floor(up(foot, 0.05), t.primary(), 160, 3f, 0));
        c.sound(at, t.cast(), 1.4f, 1.2f);
        c.sound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.2f, 1.2f);
        Map<UUID, Integer> last = new HashMap<>();
        double step = TAU / 45;
        a.go(dur, k -> {
            double turn = k * step, grow = Math.min(1, k / 7.0);
            if (k % 2 == 0) glass.to(up(at, Math.sin(k * 0.1) * 0.15), 2).turn(yaw(-turn * 0.6), 2);
            for (int i = 0; i < 3; i++) {
                double w = turn + i * TAU / 3;
                Vector dir = new Vector(Math.cos(w), -0.05, Math.sin(w)).normalize();
                Location from = at.clone().add(dir.clone().multiply(0.5));
                RayTraceResult hit = wallHit(from, from.clone().add(dir.clone().multiply(far)));
                double long_ = (hit == null ? far : hit.getHitPosition().distance(from.toVector())) * grow;
                beams.get(2 * i).aim(from, dir, long_, 0.55, 1);
                beams.get(2 * i + 1).aim(from, dir, long_, 0.16, 1);
                Location tip = from.clone().add(dir.clone().multiply(long_));
                if (k % 2 == 0) d().sprite(t, tip, light[i], 235, 0.35f, 8);
                for (LivingEntity e : line(c, from, tip, lake ? 0.75 : 0.5)) {
                    Integer then = last.get(e.getUniqueId());
                    if (then != null && k - then < 8 || a.count(e, Math.max(1, dur / 10)) == 0) continue;
                    last.put(e.getUniqueId(), k);
                    if (!c.hit(e, s.damage())) continue;
                    d().flash(middle(e), light[i], 1.6f, 6);
                    c.sound(middle(e), t.impact(), 1f, 1.5f);
                    e.setVelocity(new Vector(-Math.sin(w), 0, Math.cos(w)).multiply(0.32).setY(0.2));
                }
            }
            if (k % 20 == 0) c.sound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.1f, 0.7f + k / 20 % 4 * 0.2f);
        });
        a.last(() -> {
            d().burst(at, t, c.n(9), 1.8, 10);
            c.sound(at, Sound.BLOCK_GLASS_BREAK, 1f, 1.4f);
        });
        return true;
    }

    /** Crystal Tide: you stamp, and crystals roll away from you in waves. */
    private boolean crystalTide(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = ground(c.player().getLocation(), 20);
        double r = Math.max(2, s.radius());
        int dur = Math.max(10, s.duration()), waves = Math.max(1, dur / 10), roll = 15, many = 9;
        Act a = act(c);
        c.sound(at, Sound.ENTITY_IRON_GOLEM_ATTACK, 1.6f, 0.5f);
        /** One wave: whom it has hurt, and its crystals. */
        final class Wave {
            final Set<UUID> hurt = new HashSet<>();
            final List<Prop> crystals = new ArrayList<>();
        }
        Wave[] all = new Wave[waves];
        a.go((waves - 1) * 10 + roll + 4, k -> {
            for (int i = 0; i < waves; i++) {
                int age = k - 1 - i * 10;
                if (age < 0 || age > roll) continue;
                if (age == 0) {
                    all[i] = new Wave();
                    for (int n = 0; n < many; n++) all[i].crystals.add(a.standing(Thing.CRYSTALS, up(at, -1.6), 1.4, yaw(n * 1.9)));
                    d().shockwave(up(at, 0.25), t, 0.4, r, c.n(8), roll, 0.24f);
                    d().cracks(up(at, 0.05), t, 3.4f, 20);
                    c.sound(at, t.cast(), 1.5f, 0.6f + i * 0.07f);
                }
                Wave w = all[i];
                double u = age / (double) roll, now = 0.9 + (r - 0.9) * u;
                if (age % 2 == 0) for (int n = 0; n < many; n++) {
                    // up out of the ground as they roll by, and down again at the edge
                    double high = Math.sin(Math.PI * Math.min(1, 0.12 + u * 0.95));
                    Location foot = ground(up(round(at, now, n * TAU / many + i * 0.35), 2), 7);
                    w.crystals.get(n).to(up(foot, -1.7 * (1 - high)), 2);
                    if (age == 4) w.crystals.get(n).size(1.5 + (n % 3) * 0.45, 6);
                }
                if (age == roll) for (Prop x : w.crystals) x.gone(3);
                for (LivingEntity e : tower(c, at, now + 0.6, 2.5, 3.5)) {
                    if (flatDistance(e.getLocation(), at) < now - 2.4 || !w.hurt.add(e.getUniqueId()) || !c.hit(e, s.damage(), third(i + 1))) continue;
                    d().burst(middle(e), t, c.n(4), 1.1, 8);
                    e.setVelocity(away(at, e).multiply(0.1).setY(0.16));
                    c.sound(middle(e), t.impact(), 0.8f, 1.2f);
                }
            }
        });
        return true;
    }

    // =====================================================================================
    //                                       GRAVITON
    // =====================================================================================

    /** One Thousand Tons: an iron weight falls out of the sky, and everyone close by is pulled into its crater. */
    private boolean thousandTons(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1, s.radius()), size = 4.2, high = 20;
        int fall = Math.max(5, s.duration());
        Act a = act(c);
        Quaternionf turn = yaw(way(at, c.player().getLocation()).setY(0));
        Prop weight = a.standing(Thing.WEIGHT, up(at, high), size, turn).grow(3);
        a.keep(d().floor(up(at, 0.05), Displays.VOID_BLACK, 225, (float) (r * 1.5), 0));
        a.keep(d().carpet(up(at, 0.08), LightFont.Pic.WHIRL, t.primary(), 220, 0f, (float) (r * 2.1), 5, 0));
        c.sound(at, t.cast(), 1.4f, 0.5f);
        a.go(fall + 26, k -> {
            if (k < fall) {
                double u = k / (double) fall;
                weight.to(up(at, high * (1 - u * u)), 1);
                if (k % 2 == 0) {
                    ring(up(at, 0.12), r * (1 - u * 0.7), -k * 0.2, t.primary(), 1.3f);
                    d().spark(t, up(round(at, r * 1.2, rnd().nextDouble(TAU)), 0.3), up(at, 0.5), t.accent(), 225, 0.26f, 8);
                }
                if (k == fall - 6) c.sound(at, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.4f, 0.4f);
                return;
            }
            if (k == fall) {
                weight.to(up(at, -0.45), 1);
                impact(c, up(at, 0.6), 2.4);
                d().shockwave(up(at, 0.25), t, 0.4, r * 1.2, c.n(20), 9, 0.34f);
                d().cracks(up(at, 0.05), t, (float) (r * 2), 44);
                for (int i = 0; i < 9; i++) d().smoke(up(round(at, r * 0.75, i * TAU / 9), 0.4), t.secondary(), 2f, 18);
                c.sound(at, Sound.BLOCK_ANVIL_LAND, 2f, 0.4f);
                c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.5f);
                for (LivingEntity e : tower(c, at, r, 2, 4)) {
                    if (!c.hit(e, s.damage())) continue;
                    Vector in = at.toVector().subtract(e.getLocation().toVector()).setY(0);
                    e.setVelocity(in.multiply(0.34).setY(0.12));
                }
                return;
            }
            // nobody stands in the iron (the further in, the harder it pushes them out: nobody is thrown out of the crater again)
            if (k < fall + 16) for (LivingEntity e : tower(c, at, 1.2, 1, 3)) push(c, e, away(at, e).multiply(0.06 + 0.32 * Math.max(0, 1.5 - flatDistance(e.getLocation(), at))).setY(Math.min(0.05, e.getVelocity().getY())));
            if (k == fall + 16) weight.to(up(at, -size - 0.3), 9);
        });
        return true;
    }

    /** Satellite: somebody circles you like a moon, and then flies where you look. */
    private boolean satellite(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity e = aimed(c, s.range());
        if (e == null) return c.miss("no target in sight");
        int dur = Math.max(6, s.duration());
        double r = 3.4;
        // (they are hurt first: only then it is sure that they may be moved at all)
        if (!c.hit(e, s.damage())) return c.fail("They're safe there!");
        impact(c, middle(e), 0.9);
        dismount(e);
        Vector off = e.getLocation().toVector().subtract(p.getLocation().toVector());
        double first = Math.atan2(off.getZ(), off.getX()), far = Math.max(r, Math.hypot(off.getX(), off.getZ()));
        Act a = act(c).self();
        List<TextDisplay> path = a.keep(d().screen(up(p.getLocation(), 1.2), Fx.up(), LightFont.Pic.ARCS, 0, t.primary(), 230, 0f, (float) (r * 2.2), 8, 0));
        for (TextDisplay x : path) x.setTeleportDuration(Displays.WITH_THEM);
        c.sound(p.getLocation(), t.cast(), 1.4f, 0.8f);
        a.go(dur, k -> {
            if (!there(e) || e.getWorld() != p.getWorld()) {
                a.end();
                return;
            }
            double u = k / (double) dur, w = first + u * u * 0.4 * TAU + u * 1.1 * TAU, now = r + (far - r) * Math.max(0, 1 - k / 8.0);
            Location mid = up(p.getLocation(), 0.9), to = round(mid, now, w).add(0, Math.sin(w) * 0.5, 0);
            carry(c, e, to, 1.7);
            if (k % 2 == 0) {
                d().hang(path, up(p.getLocation(), 1.2), new Vector(0.15, 1, 0.1), (float) -w, (float) (r * 2.2), 230, 2);
                d().sprite(t, middle(e), k % 4 == 0 ? t.primary() : t.accent(), 225, 0.4f, 11);
                Fx.line(up(p.getLocation(), 1.1), middle(e), 0.5, t.secondary(), 0.9f);
            }
            if (k % 8 == 0) c.sound(mid, Sound.ENTITY_PHANTOM_SWOOP, 0.8f, 0.6f + (float) u * 0.6f);
            if (k == dur) {
                Vector dir = p.getEyeLocation().getDirection();
                e.setVelocity(dir.multiply(1.9).setY(Math.max(0.3, dir.getY() + 0.3)));
                engine.soften(e);
                d().flash(middle(e), t.accent(), 2.2f, 7);
                d().shockwave(middle(e), t, 0.3, 2, c.n(8), 6, 0.24f);
                c.sound(middle(e), Sound.ENTITY_BREEZE_WIND_BURST, 1.3f, 0.7f);
            }
        });
        return true;
    }

    /** Fall Up: gravity turns around where you look, and then it comes back. */
    private boolean fallUp(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2, s.radius()), high = 5.5;
        int dur = Math.max(10, s.duration());
        Act a = act(c);
        List<TextDisplay> floor = a.keep(d().carpet(up(at, 0.08), LightFont.Pic.WHIRL, t.primary(), 220, 0f, (float) (r * 2.2), 8, 0));
        List<TextDisplay> roof = a.keep(d().carpet(up(at, high + 2.6), LightFont.Pic.ARCS, t.accent(), 200, 0f, (float) (r * 1.9), 10, 0));
        List<Prop> stones = new ArrayList<>();
        for (int i = 0; i < 7; i++) stones.add(a.thing(Thing.SLAB, up(ground(up(round(at, r * (0.35 + 0.5 * (i % 3) / 2.0), i * 2.4), 2), 6), -0.4), 1.1 + (i % 3) * 0.4, yaw(i)));
        c.sound(at, t.cast(), 1.8f, 0.4f);
        c.sound(at, Sound.BLOCK_BEACON_ACTIVATE, 1.2f, 0.5f);
        Set<LivingEntity> up = new LinkedHashSet<>();
        a.go(dur + 12, k -> {
            if (k <= dur) {
                if (k % 10 == 0) {
                    d().spread(floor, -k * 0.12f, (float) (r * 2.2), 220, 10);
                    d().spread(roof, k * 0.06f, (float) (r * 1.9), 200, 10);
                }
                if (k % 4 == 0) for (int i = 0; i < stones.size(); i++) {
                    double y = Math.min(high - 1 + (i % 3) * 0.7, k * 0.16) + Math.sin(k * 0.08 + i) * 0.3;
                    stones.get(i).to(up(round(at, r * (0.35 + 0.5 * (i % 3) / 2.0), i * 2.4 + k * 0.006), y), 4).turn(yaw(i + k * 0.02).rotateX(k * 0.03f + i), 4);
                }
                for (int i = 0; i < 2; i++) {
                    Location b = round(at, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU));
                    d().spark(t, up(b, 0.2), up(b, 3 + rnd().nextDouble(3)), i == 0 ? t.primary() : t.accent(), 225, 0.24f, 12);
                }
                for (LivingEntity e : tower(c, at, r, 2, high + 4)) {
                    double g = c.grip(e);
                    if (g <= 0) continue;
                    up.add(e);
                    Location l = e.getLocation();
                    double want = at.getY() + high + Math.sin(k * 0.1 + l.getX()) * 0.4;
                    Vector v = e.getVelocity().multiply(0.8);
                    Vector in = at.toVector().subtract(l.toVector()).setY(0);
                    if (in.length() > r - 1) v.add(in.normalize().multiply(0.12));
                    v.setY(afloat(Math.max(-0.2, Math.min(0.5, (want - l.getY()) * 0.14)), k));
                    e.setVelocity(g >= 1 ? v : e.getVelocity().multiply(1 - g).add(v.multiply(g)));
                    engine.soften(e);
                }
                if (k % 10 == 0) {
                    d().pulse(up(at, high), t.primary(), 1f, (float) (r * 7), 200, 9, 1, 11);
                    c.sound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.8f);
                    for (LivingEntity e : tower(c, at, r, 2, high + 4)) c.hit(e, s.damage(), third(k / 10));
                }
                return;
            }
            up.removeIf(e -> !there(e) || e.getWorld() != at.getWorld() || flatDistance(e.getLocation(), at) > r + 3);
            if (k <= dur + 7) {
                // and now everything weighs five times as much
                for (LivingEntity e : up) if (!e.isOnGround()) {
                    push(c, e, new Vector(0, -1.7, 0));
                    engine.soften(e);
                }
                if (k == dur + 1) {
                    c.sound(at, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1.8f, 0.4f);
                    for (int i = 0; i < stones.size(); i++) stones.get(i).to(ground(up(round(at, r * (0.35 + 0.5 * (i % 3) / 2.0), i * 2.4), 2), 6), 6);
                    for (TextDisplay x : roof) d().glide(x, up(at, 0.36), 6, 1);
                }
            }
            if (k == dur + 7) {
                impact(c, up(at, 0.8), 2.6);
                d().shockwave(up(at, 0.3), t, 0.5, r, c.n(24), 10, 0.36f);
                for (int i = 0; i < 5; i++) d().cracks(round(at, r * 0.55, i * TAU / 5).add(0, 0.05, 0), t, 4f, 36);
                c.sound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.7f, 0.5f);
                Set<LivingEntity> all = new LinkedHashSet<>(up);
                all.addAll(tower(c, at, r, 2, 4));
                blow(c, all, at, s.finaleDamage(), true, 0.25, 0.3);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        BRAMBLE
    // =====================================================================================

    /** Flytrap: it waits where you look, and snaps at the first enemy who comes close. */
    private boolean flytrap(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(0.8, s.radius()), size = 3.2;
        int wait = Math.max(10, s.duration()), holds = 30;
        double w = angle(way(at, c.player().getLocation()).setY(0));
        Act a = act(c);
        Prop left = a.thing(Thing.JAW, up(at, 0.28), size, half(w, 0, 0.12)).grow(8), right = a.thing(Thing.JAW, up(at, 0.28), size, half(w, 1, 0.12)).grow(8);
        d().cracks(up(at, 0.05), t, 2.6f, 30);
        c.sound(at, t.cast(), 1.2f, 0.9f);
        LivingEntity[] prey = {null};
        int[] shut = {0};
        a.go(wait + holds + 14, k -> {
            if (shut[0] == 0) {
                if (k % 20 == 0) {
                    // it breathes
                    double open = k % 40 == 0 ? 0.12 : 0.26;
                    left.turn(half(w, 0, open), 18);
                    right.turn(half(w, 1, open), 18);
                    d().sprite(t, up(at, 0.5).add(some(1), 0, some(1)), t.accent(), 210, 0.25f, 14);
                }
                if (k >= wait) {
                    a.end();
                    return;
                }
                if (k < 6) return;
                LivingEntity e = nearest(c, up(at, 0.6), r + 0.5, x -> flatDistance(x.getLocation(), at) <= r + x.getWidth() / 2 && Math.abs(x.getLocation().getY() - at.getY()) < 1.6);
                if (e == null) return;
                shut[0] = k;
                prey[0] = e;
                left.turn(half(w, 0, 1.22), 2);
                right.turn(half(w, 1, 1.22), 2);
                impact(c, middle(e), 1);
                c.sound(at, Sound.ENTITY_PHANTOM_BITE, 1.8f, 0.7f);
                c.sound(at, t.impact(), 1.2f, 0.8f);
                if (!c.hit(e, s.damage())) prey[0] = null;
                return;
            }
            int age = k - shut[0];
            if (age <= holds && there(prey[0]) && prey[0].getWorld() == at.getWorld() && flatDistance(prey[0].getLocation(), at) < 7) {
                hold(c, prey[0], at);
                if (age % 7 == 0) {
                    // it chews
                    double chew = age % 14 == 0 ? 1.22 : 1.08;
                    left.turn(half(w, 0, chew), 3);
                    right.turn(half(w, 1, chew), 3);
                    c.sound(at, Sound.ENTITY_SLIME_SQUISH, 0.7f, 0.7f);
                }
            }
            if (age == holds + 1) {
                left.turn(half(w, 0, 0.05), 5);
                right.turn(half(w, 1, 0.05), 5);
            }
            if (age == holds + 8) a.end();
        });
        return true;
    }

    /** One half of the trap: this far shut (0 = it lies open, 1.5 = it stands upright). */
    private static Quaternionf half(double angle, int side, double shut) { return yaw(angle + side * Math.PI).rotateZ((float) shut); }

    /** Vine Swing: a vine pulls you to the place you look at, and you kick whoever stands in the way. */
    private boolean vineSwing(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location eye = p.getEyeLocation(), end = look(c, s.range());
        LivingEntity on = nearest(c, end, 1.2, e -> true);
        RayTraceResult hit = wallHit(eye, eye.clone().add(eye.getDirection().multiply(s.range())));
        if (hit == null && on == null) return c.fail("Nothing to hold on to!");
        dismount(p);
        double r = Math.max(0.8, s.radius());
        int parts = 11;
        Act a = act(c).self();
        List<Prop> vine = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            Prop x = a.thing(Thing.VINE, hand(p), 0.95, along(way(hand(p), end)));
            vine.add(i == 0 ? x.notFor(p) : x);
        }
        c.sound(eye, Sound.ENTITY_FISHING_BOBBER_THROW, 1.6f, 0.6f);
        c.sound(end, t.cast(), 1.2f, 1.1f);
        Set<UUID> kicked = new HashSet<>();
        double far = eye.distance(end);
        int most = (int) Math.max(8, far / 1.1) + 8;
        double[] before = {Double.MAX_VALUE};
        int[] slow = {0};
        a.go(most + 6, k -> {
            Location goal = there(on) && on.getWorld() == end.getWorld() ? middle(on) : end, from = hand(p);
            Vector to = goal.toVector().subtract(up(p.getLocation(), 1).toVector());
            double left = to.length(), out = Math.min(1, k / 3.0);
            for (int i = 0; i < parts; i++) {
                double u = (i + 0.5) / parts * out, sag = Math.sin(Math.PI * u) * Math.max(0, 0.9 - k * 0.12);
                Location now = from.clone().add(goal.clone().subtract(from).toVector().multiply(u)).subtract(0, sag, 0);
                vine.get(i).to(now, 1).turn(along(way(from, goal)).rotateZ(i * 0.9f), 1);
                vine.get(i).stretch(0.95, 0.95, Math.max(0.5, left * out / parts * 1.25), 1);
            }
            if (k < 4) return;
            // whoever is in the way is kicked aside
            for (LivingEntity e : c.enemies(up(p.getLocation(), 1), left < 3 ? r : 1.4)) {
                if (!kicked.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                impact(c, middle(e), 1.1);
                c.sound(middle(e), Sound.ENTITY_IRON_GOLEM_ATTACK, 1.2f, 1.1f);
                Vector v = to.clone().setY(0);
                e.setVelocity((v.lengthSquared() < 1e-3 ? away(p.getLocation(), e) : v.normalize()).multiply(1.1).setY(0.4));
            }
            slow[0] = left > before[0] - 0.15 ? slow[0] + 1 : 0;
            before[0] = left;
            if (left < 1.7 || k >= most || slow[0] > 4 || p.isSneaking()) {
                fly(p, p.getVelocity().multiply(0.35).setY(hit != null && end.getY() > p.getLocation().getY() + 0.6 ? 0.55 : 0.25));
                c.sound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 0.8f);
                a.end();
                return;
            }
            fly(p, to.multiply(Math.min(1.35, 0.5 + k * 0.12) / left).add(new Vector(0, 0.07, 0)));
            if (k % 2 == 0) d().sprite(t, up(p.getLocation(), 1), t.primary(), 200, 0.3f, 10);
        });
        return true;
    }

    private static Location hand(Player p) { return up(p.getLocation(), 1.15).add(right(p.getLocation().getDirection()).multiply(0.35)); }

    /** Angry Forest: trees with faces grow in a circle and beat down on whoever is between them. */
    private boolean angryForest(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2.5, s.radius()), size = 6.6;
        int dur = Math.max(10, s.duration()), many = 5;
        Vector back = way(at, c.player().getLocation());
        // (none of them right between you and them)
        double first = Math.atan2(back.getZ(), back.getX()) + Math.PI / many;
        Act a = act(c);
        List<Prop> trees = new ArrayList<>();
        List<Location> foot = new ArrayList<>();
        double[] face = new double[many];
        for (int i = 0; i < many; i++) {
            Location l = ground(up(round(at, r * 0.92, first + i * TAU / many), 3), 9);
            foot.add(l);
            face[i] = angle(way(l, at).setY(0));
            Prop x = a.standing(Thing.TREE, up(l, -size), size, yaw(face[i]));
            x.to(l, 9);
            trees.add(x);
            d().cracks(up(l, 0.05), t, 3.6f, 30);
        }
        a.keep(d().floor(up(at, 0.05), t.secondary(), 200, (float) (r * 1.75), 0));
        c.sound(at, t.cast(), 1.8f, 0.4f);
        c.sound(at, Sound.ENTITY_RAVAGER_ROAR, 1f, 0.5f);
        Set<UUID> inside = new HashSet<>();
        a.go(dur + 12, k -> {
            if (k > dur) {
                if (k == dur + 2) for (int i = 0; i < many; i++) trees.get(i).to(up(foot.get(i), -size), 9);
                return;
            }
            for (LivingEntity e : tower(c, at, r + 1, 3, 6)) {
                if (flatDistance(e.getLocation(), at) < r - 0.4) inside.add(e.getUniqueId());
                if (!inside.contains(e.getUniqueId())) continue;
                fence(c, e, at, r - 0.8);
                if (k % 12 == 0) d().rise(ground(e.getLocation(), 3), LightFont.Pic.SPIKES, t.primary(), 1.1f, 0.9f, 1, 16);
            }
            int beat = k % 10, one = k / 10 % many;
            if (beat == 5) for (int i = 0; i < many; i++) {
                // two of them take a swing
                if (i == one || i == (one + 2) % many) trees.get(i).turn(yaw(face[i]).rotateX(-0.28f), 3);
            }
            if (beat == 8) for (int i = 0; i < many; i++) if (i == one || i == (one + 2) % many) {
                trees.get(i).turn(yaw(face[i]).rotateX(1.05f), 2);
                c.sound(foot.get(i), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.4f);
            }
            if (beat == 2) for (int i = 0; i < many; i++) trees.get(i).turn(yaw(face[i]), 4);
            if (beat != 0) return;
            for (int i = 0; i < 2; i++) {
                // (they had their turn a moment ago)
                int who = ((k / 10 - 1) % many + i * 2) % many;
                Location crown = foot.get(who).clone().add(way(foot.get(who), at).multiply(r * 0.62)).add(0, 0.5, 0);
                d().burst(crown, t, c.n(6), 1.9, 12);
                d().cracks(ground(crown, 3).add(0, 0.05, 0), t, 3.2f, 22);
            }
            d().shockwave(up(at, 0.25), t, 0.5, r * 0.9, c.n(10), 8, 0.28f);
            c.sound(at, Sound.ENTITY_WITHER_BREAK_BLOCK, 1.2f, 0.6f);
            for (LivingEntity e : tower(c, at, r, 3, 5)) if (c.hit(e, s.damage(), third(k / 10))) e.setVelocity(new Vector(some(0.1), 0.18, some(0.1)));
        });
        return true;
    }

    // =====================================================================================
    //                                        GLACIER
    // =====================================================================================

    /** Snowball: it rolls away from you, grows, and takes along whoever it hits. */
    private boolean snowball(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector dir = flat(p.getLocation());
        double r = Math.max(0.6, s.radius()), fast = 0.8;
        int ticks = (int) Math.ceil(Math.max(3, s.range()) / fast);
        Location foot = step(p.getLocation().add(dir.clone().multiply(1.2)));
        Act a = act(c);
        Prop ball = a.thing(Thing.SNOWBALL, up(foot, 0.4), 0.8);
        c.sound(foot, t.cast(), 1.2f, 0.7f);
        List<LivingEntity> in = new ArrayList<>();
        Set<UUID> tried = new HashSet<>();
        double[] turn = {0};
        Vector over = right(dir);
        a.go(ticks, k -> {
            double now = 0.4 + (r - 0.4) * Math.min(1, k / (ticks * 0.75));
            Location next = step(foot.clone().add(dir.clone().multiply(fast)));
            boolean wall = next.getY() - foot.getY() > 1.6 || wall(up(foot, now), up(next, now)) != null;
            if (!wall) {
                foot.setX(next.getX());
                foot.setY(next.getY());
                foot.setZ(next.getZ());
            }
            Location mid = up(foot, now);
            turn[0] -= fast / Math.max(0.5, now);
            ball.to(mid, 1).pose(new Quaternionf().rotationAxis((float) turn[0], (float) over.getX(), 0f, (float) over.getZ()).mul(yaw(dir)), now * 2.05, 1);
            if (k % 2 == 0) d().smoke(up(foot, 0.2).subtract(dir.clone().multiply(now)), Color.WHITE, (float) (0.8 + now), 12);
            d().sprite(t, mid.clone().add(some(now), some(now), some(now)), t.accent(), 225, 0.28f, 9);
            if (k % 5 == 0) c.sound(mid, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.6f, 0.5f);
            for (LivingEntity e : c.enemies(mid, now + 0.35)) {
                if (!tried.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                in.add(e);
                dismount(e);
                d().burst(middle(e), t, c.n(7), 1.4, 9);
                c.sound(middle(e), t.impact(), 1.1f, 0.9f);
            }
            for (int i = 0; i < in.size(); i++) {
                LivingEntity e = in.get(i);
                // stuck in the snow, around and around with it
                if (there(e) && e.getWorld() == mid.getWorld()) carry(c, e, mid.clone().add(dir.clone().multiply(0.4)).add(0, Math.sin(turn[0] + i) * now * 0.6 - e.getHeight() / 2, 0), 1.3);
            }
            if (!wall && k < ticks) return;
            ball.burst();
            impact(c, mid, 1.8);
            for (int i = 0; i < 10; i++) d().smoke(mid.clone().add(some(now), some(now), some(now)), Color.WHITE, 2f, 18);
            c.sound(mid, Sound.ENTITY_SPLASH_POTION_BREAK, 1.3f, 0.5f);
            for (LivingEntity e : in) if (there(e) && e.getWorld() == mid.getWorld()) {
                e.setVelocity(dir.clone().multiply(0.7).setY(0.45));
                engine.soften(e);
            }
            a.end();
        });
        return true;
    }

    /** Black Ice: nobody on it can stop sliding, and then icicles shoot up. */
    private boolean blackIce(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(1.5, s.radius());
        int shoot = Math.max(5, s.duration());
        Act a = act(c);
        a.keep(d().carpet(up(at, 0.07), LightFont.Pic.ICE, t.primary(), 255, (float) rnd().nextDouble(TAU), (float) (r * 2.15), 7, 0));
        c.sound(at, t.cast(), 1.4f, 0.6f);
        c.sound(at, Sound.BLOCK_GLASS_BREAK, 0.8f, 0.5f);
        Map<UUID, Vector> slide = new HashMap<>();
        a.go(shoot + 22, k -> {
            if (k <= shoot) {
                if (k % 3 == 0) d().sprite(t, up(round(at, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 0.25), t.accent(), 215, 0.24f, 14);
                if (!d().real() && k % 3 == 0) ring(up(at, 0.1), r, k * 0.05, t.primary(), 1.2f);
                for (LivingEntity e : tower(c, at, r, 1, 1.2)) {
                    Vector v = slide.computeIfAbsent(e.getUniqueId(), x -> {
                        Vector now = e.getVelocity().setY(0);
                        return (now.lengthSquared() > 0.01 ? now.normalize() : away(c.player().getLocation(), e)).multiply(0.34);
                    });
                    // off the edge and back again
                    Vector out = e.getLocation().toVector().subtract(at.toVector()).setY(0);
                    if (out.length() > r - 0.8 && v.dot(out) > 0) {
                        out.normalize();
                        v.subtract(out.multiply(2 * v.dot(out))).rotateAroundY(some(0.5));
                        c.sound(e.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 0.6f, 1.6f);
                    }
                    push(c, e, v.clone().setY(Math.min(0, e.getVelocity().getY())));
                    if (k % 4 == 0) d().smoke(up(e.getLocation(), 0.15), Color.WHITE, 0.6f, 9);
                }
                if (k == shoot - 8) c.sound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.4f, 0.5f);
                return;
            }
            if (k == shoot + 1) {
                for (int i = 0; i < 17; i++) {
                    Location l = ground(up(round(at, r * 0.92 * Math.sqrt((i + 0.4) / 17), i * 2.4), 1), 4);
                    // (not right before the caster's eyes, and low close to them: they want to see whom it throws up)
                    double off = l.getWorld() == c.player().getWorld() ? flatDistance(l, c.player().getLocation()) : 9;
                    if (off < 1.9) continue;
                    double size = Math.min(1 + off * 0.2, 2.3) + rnd().nextDouble(0.7);
                    Prop x = a.standing(Thing.ICICLES, up(l, -size), size, yaw(i * 1.7).rotateX((float) some(0.16)));
                    x.to(up(l, -0.1), 2);
                }
                impact(c, up(at, 0.6), 1.6);
                d().shockwave(up(at, 0.25), t, 0.4, r, c.n(18), 8, 0.3f);
                c.sound(at, t.impact(), 1.8f, 0.7f);
                c.sound(at, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.4f, 0.6f);
                for (LivingEntity e : tower(c, at, r, 1, 3)) {
                    if (!c.hit(e, s.damage())) continue;
                    e.setVelocity(new Vector(0, 0.52, 0));
                    d().burst(middle(e), t, c.n(6), 1.3, 10);
                }
            }
        });
        return true;
    }

    /** Snow Globe: a globe of glass over them, and somebody shakes it. */
    private boolean snowGlobe(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2.5, s.radius());
        int dur = Math.max(10, s.duration());
        Act a = act(c);
        Prop house = a.standing(Thing.COTTAGE, at, 3.4, yaw(way(at, c.player().getLocation()).setY(0))).grow(8);
        TextDisplay glass = a.keep(d().sign(up(at, r * 0.55), LightFont.Pic.SHELL, Displays.lit(t.primary(), 0.35), 235, Displays.pictureTf(new Quaternionf(), 1f, 1f, 1), Display.Billboard.CENTER, 0));
        if (glass != null) d().fade(glass, Displays.pictureTf(new Quaternionf(), (float) (r * 2.15), (float) (r * 2.15), 1), 235, 6, 1);
        a.keep(d().carpet(up(at, 0.07), LightFont.Pic.POOL, t.accent(), 235, 0f, (float) (r * 2.1), 7, 0));
        c.sound(at, t.cast(), 1.4f, 0.8f);
        c.sound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.6f, 0.7f);
        Set<UUID> inside = new HashSet<>();
        double first = rnd().nextDouble(TAU);
        a.go(dur + 2, k -> {
            // it snows in there
            for (int i = 0; i < 3; i++) {
                Location f = up(round(at, r * 0.85 * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), r * (0.55 + rnd().nextDouble(0.7)));
                d().spark(t, f, f.clone().add(some(1), -r * 0.6, some(1)), i == 0 ? t.accent() : Color.WHITE, 235, 0.22f, 16);
            }
            if (k % 4 == 0) ring(up(at, 0.12), r, k * 0.05, t.accent(), 1.2f);
            for (LivingEntity e : tower(c, at, r + 1.2, 2, r * 1.3)) {
                if (flatDistance(e.getLocation(), at) < r - 0.3) inside.add(e.getUniqueId());
                if (inside.contains(e.getUniqueId())) fence(c, e, at, r - 0.2);
            }
            int beat = k % 10;
            if (beat == 9 || beat == 2) {
                double lean = beat == 2 ? 0 : (k / 10 % 2 == 0 ? 0.24 : -0.24);
                house.turn(yaw(way(at, c.player().getLocation()).setY(0)).rotateZ((float) lean), 2);
                if (glass != null && glass.isValid()) {
                    glass.setTeleportDuration(2);
                    glass.teleport(up(at, r * 0.55).add(lean * 1.6 * Math.cos(first), 0, lean * 1.6 * Math.sin(first)));
                }
            }
            if (beat != 0 || k > dur) return;
            int side = k / 10 % 2 == 0 ? 1 : -1;
            c.sound(at, Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 1.4f, 0.6f);
            c.sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.1f, 0.5f);
            for (int i = 0; i < 6; i++) d().smoke(up(round(at, r * 0.5, i * TAU / 6), 0.8 + rnd().nextDouble(2)), Color.WHITE, 1.6f, 14);
            for (LivingEntity e : tower(c, at, r, 2, r * 1.3)) {
                if (!c.hit(e, s.damage(), third(k / 10))) continue;
                e.setVelocity(new Vector(Math.cos(first) * side * 0.62, 0.3, Math.sin(first) * side * 0.62));
                engine.soften(e);
            }
        });
        a.last(() -> {
            Location m = up(at, r * 0.4);
            d().burst(m, t, c.n(14), r * 0.8, 12);
            d().shockwave(up(at, 0.3), t, 0.5, r * 1.1, c.n(16), 8, 0.28f);
            c.sound(m, Sound.BLOCK_GLASS_BREAK, 1.8f, 0.8f);
        });
        return true;
    }

    // =====================================================================================
    //                                        TORRENT
    // =====================================================================================

    /** Bubble: it catches the first enemy it touches, floats up with them and pops. */
    private boolean bubble(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector dir = p.getEyeLocation().getDirection().normalize();
        double fast = 0.7;
        int fly = (int) Math.ceil(Math.max(2, s.range()) / fast), rise = Math.max(4, s.duration());
        Location at = p.getEyeLocation().add(dir.clone().multiply(1.6)).subtract(0, 0.3, 0);
        Act a = act(c);
        TextDisplay skin = a.keep(d().roundRing(at, t.accent(), 0.1f, 235, 0)), shine = a.keep(d().sign(at, LightFont.Pic.SHELL, t.primary(), 240, Displays.pictureTf(new Quaternionf(), 0.4f, 0.4f, 1), Display.Billboard.CENTER, 0));
        skin.setTeleportDuration(1);
        if (shine != null) {
            shine.setTeleportDuration(1);
            d().fade(shine, Displays.pictureTf(new Quaternionf(), 2.7f, 2.7f, 1), 240, 5, 1);
        }
        d().animate(skin, Displays.roundTf(d().real() ? 11.5f : 9f), 5, 1);
        c.sound(at, t.cast(), 1f, 1.4f);
        c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 0.7f, 1.6f);
        LivingEntity[] in = {null};
        int[] caught = {0};
        a.go(fly + rise + 2, k -> {
            if (caught[0] == 0) {
                Location next = at.clone().add(dir.clone().multiply(fast)).add(0, Math.sin(k * 0.35) * 0.04, 0);
                boolean wall = wall(at, next) != null;
                LivingEntity e = nearest(c, next, 1.35, x -> true);
                if (e != null && c.hit(e, s.damage())) {
                    in[0] = e;
                    caught[0] = k;
                    dismount(e);
                    c.sound(middle(e), Sound.ENTITY_SLIME_SQUISH, 1.2f, 1.3f);
                    c.sound(middle(e), t.impact(), 0.9f, 1.3f);
                    d().burst(middle(e), t, c.n(6), 1.4, 9);
                    return;
                }
                if (wall || k >= fly || e != null) {
                    pop(c, at);
                    a.end();
                    return;
                }
                at.setX(next.getX());
                at.setY(next.getY());
                at.setZ(next.getZ());
            } else {
                LivingEntity e = in[0];
                int age = k - caught[0];
                if (!there(e) || e.getWorld() != at.getWorld()) {
                    pop(c, at);
                    a.end();
                    return;
                }
                if (age >= rise) {
                    pop(c, at);
                    e.setVelocity(new Vector(0, 0.15, 0));
                    engine.soften(e);
                    a.end();
                    return;
                }
                // up they go, slowly around
                Location goal = e.getLocation().add(Math.sin(age * 0.2) * 0.12, 0.17, Math.cos(age * 0.2) * 0.12);
                if (wall(up(e.getLocation(), e.getHeight()), up(e.getLocation(), e.getHeight() + 0.4)) == null) push(c, e, goal.toVector().subtract(e.getLocation().toVector()));
                else push(c, e, new Vector(0, 0.02, 0));
                engine.soften(e);
                Location m = middle(e);
                at.setX(m.getX());
                at.setY(m.getY());
                at.setZ(m.getZ());
                if (age == 1) {
                    skin.setTeleportDuration(Displays.WITH_THEM);
                    if (shine != null) shine.setTeleportDuration(Displays.WITH_THEM);
                }
            }
            skin.teleport(at);
            if (shine != null) shine.teleport(at);
            if (k % 4 == 0) d().sprite(t, at.clone().add(some(1), some(1), some(1)), t.accent(), 220, 0.22f, 12);
        });
        return true;
    }

    private void pop(Cast c, Location at) {
        Theme t = c.theme();
        impact(c, at, 1);
        d().burst(at, t, c.n(12), 2, 11);
        c.sound(at, Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1f, 1.7f);
        c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 1.3f, 1.2f);
    }

    /** Surf's Up: you ride a wave and take everyone in front of you along. */
    private boolean surfsUp(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double half = Math.max(1, s.radius()), size = half * 2.1, fast = 0.78;
        int ride = Math.max(5, s.duration());
        dismount(p);
        Vector[] dir = {flat(p.getLocation())};
        Act a = act(c).self();
        Location foot0 = ground(p.getLocation(), 6);
        Prop wave = a.standing(Thing.BREAKER, up(foot0, -1), size, yaw(dir[0]));
        wave.stretch(size, size * 0.62, size, 4);
        c.sound(foot0, t.cast(), 1.6f, 0.7f);
        c.sound(foot0, Sound.ENTITY_PLAYER_SPLASH, 1.5f, 0.6f);
        List<LivingEntity> along = new ArrayList<>();
        Set<UUID> tried = new HashSet<>();
        int[] stuck = {0};
        Location[] last = {p.getLocation()};
        a.go(ride, k -> {
            // it turns with you, but slowly
            dir[0] = dir[0].multiply(0.8).add(flat(p.getLocation()).multiply(0.2));
            dir[0] = dir[0].lengthSquared() < 1e-3 ? flat(p.getLocation()) : dir[0].normalize();
            Vector f = dir[0], side = right(f);
            Location l = p.getLocation(), foot = ground(up(l, 0.4), 8);
            double want = foot.getY() + size * 0.4;
            fly(p, f.clone().multiply(fast).setY(Math.max(-0.4, Math.min(0.42, (want - l.getY()) * 0.35))));
            wave.to(up(foot, -0.12).subtract(f.clone().multiply(size * 0.1)), Displays.WITH_THEM);
            if (k % 3 == 0) wave.turn(yaw(f), 3);
            for (int i = 0; i < 3; i++) d().spark(t, up(foot, 0.4).add(side.clone().multiply(some(half))).add(f.clone().multiply(1.4)), up(foot, 1.6).add(side.clone().multiply(some(half * 1.3))).add(f.clone().multiply(2.2)), i == 0 ? Color.WHITE : t.accent(), 230, 0.3f, 8);
            if (k % 4 == 0) d().cracks(up(foot, 0.05), t, (float) (half * 1.5), 18);
            if (k % 6 == 0) c.sound(l, Sound.ENTITY_PLAYER_SPLASH, 1f, 0.7f + rnd().nextFloat() * 0.3f);
            for (LivingEntity e : c.enemies(up(foot, 1).add(f.clone().multiply(1.6)), half + 1.8)) {
                Vector v = e.getLocation().toVector().subtract(foot.toVector());
                if (v.dot(f) < -0.8 || v.dot(f) > 3.4 || Math.abs(v.dot(side)) > half + e.getWidth() / 2 || !tried.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                along.add(e);
                dismount(e);
                d().burst(middle(e), t, c.n(7), 1.5, 9);
                c.sound(middle(e), t.impact(), 1.2f, 0.9f);
            }
            for (LivingEntity e : along) {
                if (!there(e) || e.getWorld() != l.getWorld() || e.getLocation().distanceSquared(l) > 80) continue;
                Vector v = e.getLocation().toVector().subtract(foot.toVector());
                // pushed along in front of the wave
                e.setVelocity(f.clone().multiply(fast + Math.max(-0.25, Math.min(0.35, (2.3 - v.dot(f)) * 0.3))).setY(Math.max(-0.4, Math.min(0.3, (0.7 - v.getY()) * 0.3))));
                engine.soften(e);
            }
            stuck[0] = l.getWorld() == last[0].getWorld() && flatDistance(l, last[0]) < 0.12 && k > 6 ? stuck[0] + 1 : 0;
            last[0] = l;
            if (k < ride && stuck[0] < 5) return;
            // it breaks
            Location b = up(foot, 0.8).add(f.clone().multiply(2));
            impact(c, b, 1.6);
            d().shockwave(up(b, -0.5), t, 0.4, half * 1.4, c.n(16), 9, 0.3f);
            c.sound(b, Sound.ENTITY_PLAYER_SPLASH, 1.8f, 0.4f);
            for (LivingEntity e : along) if (there(e) && e.getWorld() == l.getWorld()) {
                e.setVelocity(f.clone().multiply(0.85).setY(0.55));
                engine.soften(e);
            }
            fly(p, f.clone().multiply(0.25).setY(0.28));
            a.end();
        });
        return true;
    }

    /** Kraken: dark water rises, and its arms come out of it. */
    private boolean kraken(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2.5, s.radius()), size = 6.4;
        int dur = Math.max(10, s.duration()), many = 6;
        Vector back = way(at, c.player().getLocation());
        double first = Math.atan2(back.getZ(), back.getX()) + Math.PI / many;
        Act a = act(c);
        a.keep(d().floor(up(at, 0.05), Displays.VOID_BLACK, 200, (float) (r * 1.7), 0));
        List<TextDisplay> water = a.keep(d().carpet(up(at, 0.09), LightFont.Pic.WHIRL, t.primary(), 230, 0f, (float) (r * 2.2), 8, 0));
        List<Prop> arms = new ArrayList<>();
        List<Location> foot = new ArrayList<>();
        double[] face = new double[many];
        for (int i = 0; i < many; i++) {
            Location l = ground(up(round(at, r * 0.8, first + i * TAU / many), 3), 8);
            foot.add(l);
            face[i] = angle(way(l, at).setY(0));
            Prop x = a.standing(Thing.TENTACLE, up(l, -size), size * (i % 2 == 0 ? 1 : 0.85), yaw(face[i]));
            x.to(up(l, -0.2), 10);
            arms.add(x);
        }
        c.sound(at, t.cast(), 2f, 0.4f);
        c.sound(at, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1.6f, 0.5f);
        a.go(dur + 18, k -> {
            if (k % 10 == 0 && k <= dur) d().spread(water, -k * 0.13f, (float) (r * 2.2), 230, 10);
            if (k <= dur) {
                if (k % 3 == 0) {
                    Location b = up(round(at, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 0.2);
                    d().spark(t, b, up(b, 1.6), t.accent(), 225, 0.26f, 12);
                }
                for (LivingEntity e : tower(c, at, r, 2, 5)) if (flatDistance(e.getLocation(), at) > 1.5) pull(c, e, up(at, 1), 0.075);
                int beat = k % 10, one = k / 10 % many;
                if (beat == 4) for (int i = 0; i < many; i++) if (i == one || i == (one + 3) % many) arms.get(i).turn(yaw(face[i]).rotateX(-0.45f), 4);
                if (beat == 8) for (int i = 0; i < many; i++) if (i == one || i == (one + 3) % many) {
                    arms.get(i).turn(yaw(face[i]).rotateX(1.15f), 2);
                    c.sound(foot.get(i), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.3f, 0.4f);
                }
                if (beat == 2) for (int i = 0; i < many; i++) arms.get(i).turn(yaw(face[i]).rotateZ((float) some(0.15)), 5);
                if (beat != 0) return;
                for (int i = 0; i < 2; i++) {
                    int who = ((k / 10 - 1) % many + i * 3) % many;
                    Location tip = ground(foot.get(who).clone().add(way(foot.get(who), at).multiply(r * 0.55)).add(0, 1, 0), 4);
                    d().burst(up(tip, 0.4), t, c.n(6), 1.8, 11);
                    d().cracks(up(tip, 0.05), t, 3.2f, 22);
                }
                d().shockwave(up(at, 0.25), t, 0.5, r * 0.9, c.n(10), 9, 0.28f);
                c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 1.4f, 0.5f);
                for (LivingEntity e : tower(c, at, r, 2, 5)) c.hit(e, s.damage(), third(k / 10));
                return;
            }
            if (k == dur + 1) {
                // all arms at once, around whoever is left in the middle
                for (int i = 0; i < many; i++) arms.get(i).to(up(foot.get(i).clone().add(way(foot.get(i), at).multiply(r * 0.38)), -0.2), 5).turn(yaw(face[i]).rotateX(0.75f).rotateZ(0.35f), 5);
                c.sound(at, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1.8f, 0.7f);
            }
            if (k > dur && k <= dur + 6) for (LivingEntity e : tower(c, at, r, 2, 5)) if (flatDistance(e.getLocation(), at) > 0.8) pull(c, e, up(at, 1), 0.3);
            if (k == dur + 7) {
                impact(c, up(at, 1), 2.4);
                d().shockwave(up(at, 0.3), t, 0.5, r, c.n(22), 10, 0.34f);
                c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 2f, 0.3f);
                blow(c, tower(c, at, r, 2, 5), at, s.finaleDamage(), true, 0.45, 0.45);
            }
            if (k == dur + 9) for (int i = 0; i < many; i++) arms.get(i).to(up(foot.get(i), -size), 9);
        });
        return true;
    }
}
