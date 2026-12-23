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

/** The abilities of Starfall, Seraph, Odinson, Tengu, Zephyr and Volt (2.10.0). */
final class Sky extends Moves {

    Sky(AbilityEngine engine) {
        super(engine);
    }

    @Override
    boolean cast(Cast c) {
        int slot = c.slot();
        return switch (c.power()) {
            case STARFALL -> slot == 1 ? constellation(c) : slot == 2 ? morningstar(c) : zodiac(c);
            case SERAPH -> slot == 1 ? dawnsEdge(c) : slot == 2 ? halo(c) : sixWings(c);
            case ODINSON -> slot == 1 ? worthy(c) : slot == 2 ? bifrost(c) : worldSerpent(c);
            case TENGU -> slot == 1 ? oneCut(c) : slot == 2 ? homecoming(c) : greatTengu(c);
            case ZEPHYR -> slot == 1 ? skybound(c) : slot == 2 ? deepBreath(c) : jetStream(c);
            case VOLT -> slot == 1 ? ballLightning(c) : slot == 2 ? liveWire(c) : highVoltage(c);
            default -> false;
        };
    }

    // =====================================================================================
    //                                       STARFALL
    // =====================================================================================

    /** Constellation: a star over each of them, lines of light between the stars, and then it snaps tight. */
    private boolean constellation(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        List<LivingEntity> all = ahead(c, s.range(), 0.55, 5);
        if (all.isEmpty()) return c.miss("no target in sight");
        int snap = Math.max(5 * all.size(), s.duration()), n = all.size();
        Act a = act(c);
        List<Prop> stars = new ArrayList<>();
        List<Ray> lines = new ArrayList<>();
        c.sound(c.player().getLocation(), t.cast(), 0.8f, 1.6f);
        a.go(snap + 5, k -> {
            // one star after the other lights up, each a note higher
            if (stars.size() < n && (k - 1) % 4 == 0) {
                int i = stars.size();
                LivingEntity e = all.get(i);
                stars.add(a.thing(Thing.STAR, star(e), 1.1).grow(4));
                d().flash(star(e), t.primary(), 1.6f, 7);
                c.sound(middle(e), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.4f, 0.8f + i * 0.2f);
                if (i > 0) lines.add(a.ray(star(all.get(i - 1)), i % 2 == 0 ? t.primary() : t.accent(), 225));
                // (three or more make a picture that is closed)
                if (i == n - 1 && n > 2) lines.add(a.ray(star(e), t.accent(), 225));
            }
            if (k <= snap && k % 2 == 0) {
                for (int i = 0; i < stars.size(); i++) if (there(all.get(i))) stars.get(i).to(star(all.get(i)), Displays.WITH_THEM).turn(yaw(k * 0.09 + i), 2);
                for (int i = 0; i < lines.size(); i++) {
                    LivingEntity x = all.get(i), y = all.get((i + 1) % n);
                    if (there(x) && there(y) && x.getWorld() == y.getWorld()) lines.get(i).between(star(x), star(y), 0.22, 3);
                }
            }
            if (k != snap) return;
            Vector sum = new Vector();
            int left = 0;
            for (LivingEntity e : all) if (there(e)) {
                sum.add(e.getLocation().toVector());
                left++;
            }
            if (left == 0) return;
            Location mid = sum.multiply(1.0 / left).toLocation(c.player().getWorld());
            for (int i = 0; i < n; i++) {
                LivingEntity e = all.get(i);
                if (!there(e) || e.getWorld() != mid.getWorld()) continue;
                stars.get(i).to(up(mid, 2.6), 3);
                d().strike(ground(e.getLocation(), 6), t.primary(), t.accent(), 0.7f, 15, 9);
                impact(c, middle(e), 0.9);
                if (!c.hit(e, s.damage())) continue;
                Vector in = mid.toVector().subtract(e.getLocation().toVector()).setY(0);
                double far = in.length();
                // thrown together, or, with nobody to be thrown at, up toward their star
                e.setVelocity(left == 1 || far < 0.5 ? new Vector(0, 0.85, 0) : in.multiply(Math.min(2.1, 0.35 + far * 0.13) / far).setY(0.42));
                engine.soften(e);
            }
            for (Ray r : lines) r.aim(up(mid, 2.4), Fx.up(), 0.2, 0.05, 3);
            d().flash(up(mid, 2.6), t.accent(), 4f, 10);
            d().burst(up(mid, 2.6), t, c.n(9), 2.6, 11);
            c.sound(mid, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.8f, 1.2f);
            c.sound(mid, t.impact(), 1.2f, 1.2f);
        });
        return true;
    }

    private static Location star(LivingEntity e) { return e.getLocation().add(0, e.getHeight() + 0.95, 0); }

    /** Morningstar: a burning star on a golden chain, once around you and wider and wider. */
    private boolean morningstar(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.5, s.radius());
        int swing = Math.max(6, s.duration()), links = 9;
        Vector f = flat(p.getLocation());
        double first = Math.atan2(-f.getZ(), -f.getX());
        Act a = act(c).self();
        Location mid = up(p.getLocation(), 1.1);
        Prop star = a.thing(Thing.MORNINGSTAR, mid, 1.9).grow(2);
        List<Prop> chain = new ArrayList<>();
        for (int i = 0; i < links; i++) chain.add(a.thing(Thing.LINK, mid, 0.85));
        c.sound(mid, Sound.BLOCK_TRIPWIRE_ATTACH, 1.4f, 0.6f);
        c.sound(mid, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.5f);
        Set<UUID> hurt = new HashSet<>();
        double[] was = {first};
        a.go(swing + 3, k -> {
            double u = Math.min(1, k / (double) swing), w = first + TAU * u * 1.04, now = r * Math.min(1, 0.34 + 0.95 * u);
            Location m = up(p.getLocation(), 1.1), at = round(m, now, w).add(0, Math.sin(u * TAU) * 0.25, 0);
            star.to(at, 1).turn(yaw(-w * 2).rotateX((float) w), 1);
            Vector out = way(m, at);
            for (int i = 0; i < links; i++) {
                double far = 0.6 + (now - 1.4) * (i + 0.5) / links;
                chain.get(i).to(m.clone().add(out.clone().multiply(far)).add(0, -0.12 * Math.sin(Math.PI * (i + 0.5) / links), 0), 1).turn(along(out).rotateZ(i % 2 * 1.57f), 1);
            }
            d().sprite(t, at.clone().add(some(0.4), some(0.4), some(0.4)), k % 2 == 0 ? t.primary() : t.accent(), 235, 0.55f, 10);
            d().spark(t, at, at.clone().add(out.clone().multiply(0.8)).add(0, some(0.6), 0), t.accent(), 230, 0.3f, 7);
            if (k % 5 == 0) c.sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.5f + (float) u * 0.4f);
            for (LivingEntity e : c.enemies(m, now + 1.6)) {
                Location l = middle(e);
                double own = Math.atan2(l.getZ() - m.getZ(), l.getX() - m.getX()), far = Math.max(0.6, flatDistance(l, m)), wide = (e.getWidth() / 2 + 0.75) / far;
                // everyone the chain or the star has swept over since the last tick
                double ahead = ((own - was[0] + wide) % TAU + TAU) % TAU;
                if (ahead > w - was[0] + 2 * wide || far > now + 1.1 || Math.abs(l.getY() - m.getY()) > 2.4 || !p.hasLineOfSight(e) || !hurt.add(e.getUniqueId())) continue;
                if (!c.hit(e, s.damage())) continue;
                impact(c, l, 1.1);
                Vector fly = away(m, e).multiply(0.9).add(new Vector(-Math.sin(w), 0, Math.cos(w)).multiply(0.7));
                e.setVelocity(fly.setY(0.45));
                engine.soften(e);
            }
            was[0] = w;
        });
        return true;
    }

    /** Zodiac: a wheel of the twelve signs turns over you, lances of light fall out of it, and in the end the wheel itself. */
    private boolean zodiac(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location base = ground(c.player().getLocation(), 20);
        double r = Math.max(3, s.radius()), wheel = r * 0.86, high = 9.5;
        int dur = Math.max(20, s.duration()), come = 16, lances = 32;
        Act a = act(c);
        List<TextDisplay> signs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            TextDisplay x = d().glyph(up(round(base, wheel, i * TAU / 12), high), LightFont.Pic.ZODIAC, i, i % 2 == 0 ? t.primary() : t.accent(), 3.4f, 5, 0);
            if (x == null) break;
            signs.add(a.keep(x));
        }
        List<TextDisplay> rim = a.keep(d().carpet(up(base, high), LightFont.Pic.RING, t.primary(), 235, 0f, (float) (wheel * 2.55), come, 0));
        List<TextDisplay> spokes = a.keep(d().carpet(up(base, high - 0.05), LightFont.Pic.STAR7, t.secondary(), 200, 0f, (float) (wheel * 1.72), come, 0));
        a.keep(d().floor(up(base, 0.05), t.secondary(), 150, (float) (r * 1.6), 0));
        c.sound(base, Sound.BLOCK_BEACON_ACTIVATE, 1.8f, 0.7f);
        c.sound(base, t.cast(), 1.4f, 0.6f);
        int[] shot = {0};
        a.go(come + dur + 14, k -> {
            int t2 = k - come;
            double turn = k * 0.022;
            if (k % 5 == 0 && t2 <= dur) {
                for (int i = 0; i < signs.size(); i++) d().glide(signs.get(i), up(round(base, wheel, i * TAU / 12 + turn), high), 5, 1);
                d().spread(rim, (float) -turn, (float) (wheel * 2.55), 235, 5);
                d().spread(spokes, (float) turn, (float) (wheel * 1.72), 200, 5);
            }
            if (k <= come && k % 2 == 0) c.sound(base, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 0.6f + k * 0.07f);
            if (t2 < 1) return;
            if (t2 <= dur) {
                if (t2 * lances / dur <= shot[0]) return;
                int n = ++shot[0];
                Location from = up(round(base, wheel, (n * 5 % 12) * TAU / 12 + turn), high);
                List<LivingEntity> there = tower(c, base, r, 4, 8);
                LivingEntity e = there.isEmpty() ? null : there.get(n % there.size());
                Location to = e != null ? ground(e.getLocation(), 5) : ground(up(round(base, r * Math.sqrt(rnd().nextDouble()), rnd().nextDouble(TAU)), 2), 8);
                Vector v = to.toVector().subtract(from.toVector());
                d().beam(from, v, v.length(), t.primary(), 235, 0.42f, 9);
                d().flash(from, t.accent(), 2.2f, 6);
                d().flash(up(to, 0.3), t.primary(), 1.8f, 7);
                d().shockwave(up(to, 0.2), t, 0.2, 1.9, c.n(4), 7, 0.22f);
                c.sound(to, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.7f, 1.5f);
                c.sound(from, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.7f + (n % 6) * 0.13f);
                for (LivingEntity x : tower(c, to, 1.9, 2, 4)) if (c.hit(x, s.damage(), third(n))) x.setVelocity(x.getVelocity().add(new Vector(0, 0.06, 0)));
                return;
            }
            if (t2 == dur + 1) {
                for (int i = 0; i < signs.size(); i++) d().glide(signs.get(i), up(round(base, wheel * 0.8, i * TAU / 12 + turn), 0.9), 7, 1);
                for (TextDisplay x : rim) d().glide(x, up(base, 0.46), 7, 1);
                for (TextDisplay x : spokes) d().glide(x, up(base, 0.35), 7, 1);
                c.sound(base, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2f, 0.4f);
            }
            if (t2 == dur + 8) {
                for (int i = 0; i < 12; i++) d().strike(ground(up(round(base, wheel * 0.8, i * TAU / 12), 1), 6), t.primary(), t.accent(), 0.8f, 14, 9);
                impact(c, up(base, 1), 2.8);
                d().shockwave(up(base, 0.4), t, 0.5, r, c.n(18), 11, 0.36f);
                c.sound(base, Sound.ENTITY_GENERIC_EXPLODE, 1.8f, 0.6f);
                c.sound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.6f, 0.8f);
                blow(c, tower(c, base, r, 4, 8), base, s.finaleDamage(), true, 0.8, 0.45);
            }
        });
        return true;
    }

    // =====================================================================================
    //                                        SERAPH
    // =====================================================================================

    /** Dawn's Edge: a blade of morning light swings from your left to your right. */
    private boolean dawnsEdge(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double far = Math.max(2, s.range()), half = Math.toRadians(72);
        int swing = Math.max(4, s.duration());
        Act a = act(c).self();
        Ray wide = a.ray(p.getEyeLocation(), t.secondary(), 215), core = a.ray(p.getEyeLocation(), Color.WHITE, 255);
        Set<UUID> hurt = new HashSet<>();
        Vector[] was = {null};
        c.sound(p.getLocation(), t.cast(), 1f, 1.5f);
        c.sound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.6f, 0.6f);
        a.go(swing + 2, k -> {
            // (a little slower where it begins and where it ends)
            double u = Math.min(1, k / (double) swing), e2 = u * u * (3 - 2 * u), w = half - 2 * half * e2;
            Location eye = p.getEyeLocation();
            Vector look = eye.getDirection(), dir = flat(eye).rotateAroundY(w).multiply(Math.max(0.35, Math.hypot(look.getX(), look.getZ()))).setY(look.getY() * 0.8 - 0.06).normalize();
            Location from = up(p.getLocation(), 1.15).add(dir.clone().multiply(0.7));
            RayTraceResult hit = wallHit(from, from.clone().add(dir.clone().multiply(far)));
            double long_ = hit == null ? far : Math.max(1, hit.getHitPosition().distance(from.toVector()));
            wide.aim(from, dir, long_, 1.25, 1);
            core.aim(from, dir, long_ + 0.4, 0.42, 1);
            if (d().real()) d().beam(from, dir, long_, k % 2 == 0 ? t.secondary() : t.primary(), 120, 0.5f, 8);
            Location tip = from.clone().add(dir.clone().multiply(long_));
            d().spark(t, tip, tip.clone().add(some(0.6), 0.6, some(0.6)), t.accent(), 235, 0.35f, 9);
            for (int i = 0; i < 2; i++) d().sprite(t, from.clone().add(dir.clone().multiply(rnd().nextDouble(1, long_ + 0.1))), t.secondary(), 230, 0.35f, 9);
            for (LivingEntity e : c.enemies(from, far + 1)) {
                Vector to = middle(e).toVector().subtract(from.toVector());
                double off = to.length();
                if (off > long_ + 0.8 + e.getWidth() / 2 || hurt.contains(e.getUniqueId())) continue;
                // between where the blade was and where it is, and as high as it
                double now = side(dir, to), then = was[0] == null ? now : side(was[0], to), room = 0.55 + e.getWidth() / 2;
                boolean ahead = to.dot(dir) > 0 && (now * then <= 0 || Math.abs(now) < room || Math.abs(then) < room);
                if (!ahead || Math.abs(to.getY() - dir.getY() * off) > 1.1 + e.getHeight() / 2) continue;
                hurt.add(e.getUniqueId());
                if (!c.hit(e, s.damage())) continue;
                Location m = middle(e);
                d().over(d().crescent(m, dir, t, 2.6f, 0f), 7);
                d().blast(m, t, 1.7f, 9);
                c.sound(m, t.impact(), 1.2f, 1.2f);
                e.setVelocity(right(dir).multiply(0.35).add(dir.clone().multiply(0.3)).setY(0.28));
            }
            was[0] = dir;
        });
        return true;
    }

    /** How far to the left (above 0) or right of a direction something is. */
    private static double side(Vector dir, Vector to) { return dir.getZ() * to.getX() - dir.getX() * to.getZ(); }

    /** Halo: a ring of light burns around you; it throws back whoever touches it, and arrows burn up in it. */
    private boolean halo(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double r = Math.max(1.2, s.radius());
        int dur = Math.max(10, s.duration());
        Act a = act(c).self();
        Location m0 = up(p.getLocation(), 0.95);
        List<TextDisplay> ring = a.keep(d().screen(m0, Fx.up(), LightFont.Pic.RING, 0, t.secondary(), 255, 0f, (float) (r * 2.25), 6, 0));
        List<TextDisplay> inner = a.keep(d().screen(m0, Fx.up(), LightFont.Pic.ARCS, 0, Displays.lit(t.secondary(), 0.5), 235, 0f, (float) (r * 2.05), 6, 0));
        for (TextDisplay x : ring) x.setTeleportDuration(Displays.WITH_THEM);
        for (TextDisplay x : inner) x.setTeleportDuration(Displays.WITH_THEM);
        c.sound(m0, t.cast(), 1.2f, 1.2f);
        c.sound(m0, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1f);
        d().shockwave(up(m0, -0.06), t, 0.3, r, c.n(14), 7, 0.24f);
        List<Prop> feathers = new ArrayList<>();
        for (int i = 0; i < 6; i++) feathers.add(a.thing(Thing.LANCE, m0, 1.05).grow(6));
        Map<UUID, Integer> last = new HashMap<>();
        Set<UUID> met = new HashSet<>();
        a.go(dur, k -> {
            Location m = up(p.getLocation(), 0.95);
            double turn = k * 0.13;
            if (k % 2 == 0) {
                Vector lean = new Vector(Math.sin(turn * 0.7) * 0.16, 1, Math.cos(turn * 0.7) * 0.16);
                if (k % 4 == 0) d().hang(ring, m, lean, (float) turn, (float) (r * 2.25), 255, 4);
                if (k % 4 == 2) d().hang(inner, m, new Vector(-lean.getX(), 1, -lean.getZ()), (float) -turn * 1.6f, (float) (r * 2.05), 235, 4);
                for (int i = 0; i < feathers.size(); i++) {
                    double w = turn + i * TAU / feathers.size();
                    feathers.get(i).to(round(m, r, w).add(0, Math.sin(w * 2) * 0.2, 0), Displays.WITH_THEM).turn(along(new Vector(-Math.sin(w), 0, Math.cos(w))), 3);
                }
                if (!d().real()) ring(m, r, turn, t.secondary(), 1.2f);
                d().sprite(t, round(m, r, rnd().nextDouble(TAU)), t.secondary(), 225, 0.28f, 9);
            }
            if (k % 40 == 1) c.sound(m, Sound.BLOCK_BEACON_AMBIENT, 1f, 1.5f);
            for (LivingEntity e : c.enemies(m, r)) {
                Integer then = last.get(e.getUniqueId());
                if (then == null || k - then >= 10) {
                    last.put(e.getUniqueId(), k);
                    if (c.hit(e, s.damage())) {
                        Location at = middle(e);
                        d().flash(at, t.accent(), 1.9f, 6);
                        d().burst(at, t, c.n(6), 1.3, 8);
                        c.sound(at, t.impact(), 1.2f, 1.4f);
                    }
                }
                push(c, e, away(p.getLocation(), e).multiply(0.85).setY(0.35));
            }
            ward(c, m, r, met, Sound.BLOCK_FIRE_EXTINGUISH);
        });
        return true;
    }

    /** Six Wings: up into the air on six wings of light, and golden lances fly at the place you look at. */
    private boolean sixWings(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int dur = Math.max(10, s.duration()), flight = 5;
        double r = Math.max(1, s.radius()), y = p.getLocation().getY() + 5;
        dismount(p);
        Act a = act(c).self();
        d().wings(p, t.secondary(), 3.8f, dur + 6, 0.5f);
        d().wings(p, Displays.lit(t.secondary(), 0.45), 4.4f, dur + 6, 0f);
        d().wings(p, t.primary(), 3.2f, dur + 6, -0.55f);
        c.sound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1.6f, 1.2f);
        c.sound(p.getLocation(), t.cast(), 1.4f, 0.8f);
        record Volley(Location to, int lands, List<Prop> lances) {}
        List<Volley> flying = new ArrayList<>();
        int[] n = {0};
        a.go(dur + flight + 1, k -> {
            if (k <= dur) hover(p, y, k);
            if (k % 14 == 0) c.sound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.9f, 1.4f);
            if (k >= 8 && k <= dur && (k - 8) % 6 == 0) {
                Location to = look(c, s.range()), at = up(p.getLocation(), 1.3);
                Vector f = flat(p.getLocation()), side = right(f);
                List<Prop> lances = new ArrayList<>();
                for (int i = -1; i <= 1; i++) {
                    Location from = at.clone().add(side.clone().multiply(i * 2.1)).add(0, i == 0 ? 1.6 : 0.8, 0).subtract(f.clone().multiply(0.4));
                    Location goal = to.clone().add(side.clone().multiply(i * r * 0.35)).add(some(r * 0.2), 0, some(r * 0.2));
                    Prop x = a.thing(Thing.LANCE, from, 1.9, along(way(from, goal)));
                    x.to(goal, flight);
                    lances.add(x);
                    d().flash(from, t.accent(), 1.1f, 5);
                }
                flying.add(new Volley(to, k + flight, lances));
                c.sound(at, Sound.ITEM_TRIDENT_RETURN, 0.8f, 1.5f);
            }
            for (int i = 0; i < flying.size(); i++) {
                Volley v = flying.get(i);
                if (v.lands != k) continue;
                flying.remove(i--);
                for (Prop x : v.lances) {
                    d().flash(x.at(), t.secondary(), 1.9f, 7);
                    x.burst();
                }
                d().blast(v.to, t, (float) (r * 0.75), 10);
                d().shockwave(up(v.to, 0.15), t, 0.3, r, c.n(8), 8, 0.24f);
                d().strike(ground(v.to, 4), t.secondary(), t.accent(), 0.45f, 9, 7);
                c.sound(v.to, t.impact(), 1.1f, 0.9f + rnd().nextFloat() * 0.3f);
                int now = ++n[0];
                for (LivingEntity e : c.enemies(v.to, r)) c.hit(e, s.damage(), third(now));
            }
        });
        return true;
    }

    // =====================================================================================
    //                                       ODINSON
    // =====================================================================================

    /** Worthy: Mjölnir comes down where you look, waits, and flies back to your hand through everyone in its way. */
    private boolean worthy(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = up(p.getEyeLocation(), -0.2), to = spot(c);
        double r = Math.max(0.8, s.radius()), far = from.distance(to), fast = 2.1;
        int out = (int) Math.max(5, Math.min(14, far / 2)), wait = Math.max(2, s.duration());
        Act a = act(c).self();
        Vector dir = way(from, to);
        Prop hammer = a.thing(Thing.HAMMER, from, 1.7, along(dir));
        c.sound(from, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f, 0.5f);
        c.sound(from, Sound.ENTITY_EVOKER_CAST_SPELL, 0.8f, 0.6f);
        Set<UUID> hurt = new HashSet<>();
        Location at = up(to, 0.75);
        a.go(out + wait + 60, k -> {
            if (k <= out) {
                // high through the air, end over end
                double u = k / (double) out;
                Location now = from.clone().add(at.clone().subtract(from).toVector().multiply(u)).add(0, Math.sin(Math.PI * u) * (1.5 + far * 0.16), 0);
                hammer.to(now, 1).turn(yaw(dir).rotateX((float) (k * 1.1)), 1);
                d().sprite(t, now, k % 2 == 0 ? t.primary() : t.accent(), 230, 0.4f, 8);
                if (k % 2 == 0) Fx.bolt(now, now.clone().add(some(1.2), some(1.2), some(1.2)), t.primary(), 0.7f, 0.3);
            }
            if (k == out) {
                hammer.turn(yaw(dir).rotateX(3.1f), 1);
                d().strike(to, t.primary(), t.accent(), 1.1f, 22, 11);
                impact(c, up(to, 0.8), 1.6);
                d().shockwave(up(to, 0.25), t, 0.3, r, c.n(14), 8, 0.28f);
                c.sound(to, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.5f, 1f);
                c.sound(to, Sound.BLOCK_ANVIL_LAND, 1.2f, 0.7f);
                // (straight up: whoever it struck is still in its way when it flies home)
                blow(c, tower(c, to, r, 1.5, 3.5), to, s.damage(), true, 0, 0.3);
            }
            if (k > out && k <= out + wait) {
                if (k % 3 == 0) Fx.bolt(up(to, 0.7), up(round(to, rnd().nextDouble(0.8, r), rnd().nextDouble(TAU)), 0.1), t.primary(), 0.8f, 0.35);
                if (k == out + wait) c.sound(to, Sound.ITEM_TRIDENT_RETURN, 1.4f, 0.8f);
            }
            if (k > out + wait) {
                Location hand = up(p.getLocation(), 1.15), next = at.clone();
                Vector home = hand.toVector().subtract(at.toVector());
                boolean there = home.length() <= fast;
                next = there ? hand : next.add(home.normalize().multiply(fast));
                hammer.to(next, 1).turn(yaw(way(at, hand)).rotateX((float) (-k * 1.2)), 1);
                d().spark(t, at, next, t.primary(), 235, 0.4f, 6);
                if (k % 2 == 0) Fx.bolt(at, next, t.accent(), 0.8f, 0.3);
                for (LivingEntity e : line(c, at, next, 1.25)) {
                    if (!hurt.add(e.getUniqueId()) || !c.hit(e, s.damage())) continue;
                    d().strike(ground(e.getLocation(), 5), t.primary(), t.accent(), 0.6f, 14, 8);
                    c.sound(middle(e), t.impact(), 1f, 1.1f);
                    Vector v = way(at, hand).multiply(0.45);
                    e.setVelocity(v.setY(0.3));
                }
                at.setX(next.getX());
                at.setY(next.getY());
                at.setZ(next.getZ());
                if (there) {
                    hammer.burst();
                    d().flash(hand, t.accent(), 1.6f, 6);
                    c.sound(hand, Sound.ITEM_SHIELD_BLOCK, 1.1f, 0.7f);
                    a.end();
                }
            }
        });
        return true;
    }

    private static final int[] RAINBOW = {0xFF3B3B, 0xFF9A2E, 0xFFE94A, 0x4BE06A, 0x3FB8FF, 0x9A5CFF};

    /** Bifrost: the rainbow bridge takes you up and sets you down where you look. */
    private boolean bifrost(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = p.getLocation(), goal = room(p, spot(c));
        if (goal == null) goal = reach(p, from, p.getEyeLocation().getDirection(), s.range());
        if (goal == null) return c.fail("No space there!");
        dismount(p);
        int ride = Math.max(6, s.duration());
        double r = Math.max(1.5, s.radius());
        Location to = goal;
        Act a = act(c).self();
        List<Ray> first = bridge(a, from), second = bridge(a, to);
        c.sound(from, Sound.BLOCK_BEACON_ACTIVATE, 1.8f, 1.4f);
        c.sound(from, t.cast(), 1.2f, 1.2f);
        shine(first, from, 0.2, 34, 2);
        a.hide(true);
        a.go(ride + 12, k -> {
            if (k < ride) {
                fly(p, new Vector(0, k < 6 ? 1.1 : 0.15, 0));
                if (k == 3) shine(first, from, 1, 34, 3);
                if (k == ride - 6) {
                    shine(second, to, 0.25, 34, 2);
                    c.sound(to, Sound.BLOCK_BEACON_POWER_SELECT, 1.6f, 1.2f);
                    d().runeCircle(up(to, 0.1), t, r * 0.8, 6, 16, 1.2f, 0.1);
                }
                if (k == ride - 3) shine(second, to, 1.3, 34, 3);
                if (k % 2 == 0) d().sprite(t, up(from, rnd().nextDouble(8)).add(some(0.8), 0, some(0.8)), Color.fromRGB(RAINBOW[k / 2 % 6]), 235, 0.35f, 10);
                return;
            }
            if (k == ride) {
                p.setVelocity(new Vector());
                if (!bring(p, to)) return;
                impact(c, up(to, 1), 2);
                d().shockwave(up(to, 0.3), t, 0.4, r, c.n(20), 9, 0.32f);
                for (int i = 0; i < 6; i++) d().strike(round(to, r * 0.6, i * TAU / 6), Color.fromRGB(RAINBOW[i]), t.accent(), 0.5f, 14, 8);
                c.sound(to, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.6f, 1.1f);
                blow(c, c.enemies(up(to, 1), r), to, s.damage(), true, 0.85, 0.4);
            }
            if (k == ride + 3) {
                shine(first, from, 0.02, 34, 5);
                shine(second, to, 0.02, 34, 7);
            }
        });
        return true;
    }

    private List<Ray> bridge(Act a, Location at) {
        List<Ray> out = new ArrayList<>();
        for (int rgb : RAINBOW) out.add(a.ray(at, Color.fromRGB(rgb), 230));
        return out;
    }

    /** The six colours stand next to each other around a place, this wide in all. */
    private static void shine(List<Ray> bridge, Location at, double wide, double high, int ticks) {
        for (int i = 0; i < bridge.size(); i++) {
            double w = i * TAU / bridge.size();
            bridge.get(i).aim(round(at, wide * 0.55, w), Fx.up(), high, Math.max(0.03, wide * 0.8), ticks);
        }
    }

    /** World Serpent: it comes up where you look and winds itself around everyone there. */
    private boolean worldSerpent(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r0 = Math.max(2.5, s.radius());
        int dur = Math.max(12, s.duration()), parts = 17;
        Act a = act(c);
        List<Prop> body = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            Location in = up(coil(at, r0, 0, i), -4);
            body.add(i == 0 ? a.thing(Thing.SERPENT_HEAD, in, 3.1) : a.thing(Thing.SERPENT_BODY, in, i > parts - 4 ? 2.2 - 0.45 * (i - parts + 4) : 2.3));
        }
        d().cracks(up(at, 0.05), t, (float) (r0 * 1.7), 40);
        a.keep(d().floor(up(at, 0.05), t.secondary(), 190, (float) (r0 * 1.7), 0));
        c.sound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.8f, 0.7f);
        c.sound(at, Sound.ENTITY_PLAYER_SPLASH, 1.4f, 0.5f);
        Set<UUID> inside = new HashSet<>();
        int[] n = {0};
        a.go(dur, k -> {
            // it winds itself tighter and tighter
            double r = r0 * (0.95 - 0.35 * k / dur), phase = k * 0.17, sink = Math.max(0, 1 - k / 10.0) * -4;
            if (k % 2 == 0) for (int i = 0; i < parts; i++) {
                Location now = dive(c, up(coil(at, r, phase, i), sink)), on = dive(c, up(coil(at, r, phase + 0.12, i), sink));
                body.get(i).to(now, 2).turn(along(way(now, on)), 2);
            }
            for (LivingEntity e : tower(c, at, r0 + 1.5, 2, 4.5)) {
                if (flatDistance(e.getLocation(), at) <= r - 0.3) inside.add(e.getUniqueId());
                if (inside.contains(e.getUniqueId())) fence(c, e, at, Math.max(1.6, r - 0.5));
            }
            if (k % 3 == 0) {
                int i = 1 + rnd().nextInt(parts - 4);
                Fx.bolt(up(coil(at, r, phase, i), 0.8), up(coil(at, r, phase, i + 3), 0.8), t.primary(), 0.9f, 0.4);
            }
            if (k % 26 == 13) c.sound(at, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.2f, 0.6f);
            if (k >= 10 && k % 5 == 0 && k <= Math.max(10, dur - 5)) {
                n[0]++;
                if (n[0] % 3 == 1) {
                    d().strike(round(at, rnd().nextDouble(r), rnd().nextDouble(TAU)), t.primary(), t.accent(), 0.6f, 16, 8);
                    c.sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.1f, 0.8f);
                }
                for (LivingEntity e : tower(c, at, r + 0.6, 2, 4.5)) {
                    if (!c.hit(e, s.damage(), third(n[0]))) continue;
                    Fx.bolt(up(coil(at, r, phase, 2 + n[0] % 6), 0.7), middle(e), t.accent(), 0.9f, 0.35);
                }
            }
            if (k == dur - 8) for (int i = 0; i < parts; i++) body.get(i).to(up(coil(at, r, phase, i), -4.5), 9);
        });
        return true;
    }

    /** The serpent doesn't go through the head of whoever called it: it dives under their feet. */
    private static Location dive(Cast c, Location l) {
        Location me = c.player().getLocation();
        double near = 3 - flatDistance(l, me);
        return near <= 0 || Math.abs(l.getY() - me.getY()) > 5 ? l : up(l, -Math.min(4.5, near * 2.4));
    }

    /** Where the i-th piece of the serpent is: on a circle, and up and down through the ground. */
    private static Location coil(Location mid, double r, double phase, int i) {
        double w = phase - i * 1.72 / r;
        return round(mid, r, w).add(0, 0.75 + Math.sin(w * 3 + phase * 0.5) * 1.15, 0);
    }

    // =====================================================================================
    //                                        TENGU
    // =====================================================================================

    /** One Cut: you are already behind them; a moment later the cut opens. */
    private boolean oneCut(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = p.getLocation();
        Vector look = p.getEyeLocation().getDirection();
        look.setY(Math.max(-0.35, Math.min(0.5, look.getY())));
        Location to = reach(p, from, look, Math.max(2, s.range()));
        if (to == null) return c.fail("No space there!");
        if (!bring(p, to)) return c.fail("You can't get there!");
        Location a0 = up(from, 1), b0 = up(to, 1);
        Vector way = b0.toVector().subtract(a0.toVector());
        List<LivingEntity> passed = line(c, a0, b0, Math.max(0.6, s.radius()));
        int open = Math.max(2, s.duration());
        for (int i = 0; i < 4; i++) d().ghost(from.clone().add(way.clone().multiply(i / 4.0)), i % 2 == 0 ? t.primary() : t.secondary(), 7 + i * 3);
        Act a = act(c);
        Ray line = a.ray(a0, t.accent(), 245);
        line.aim(a0, way, way.length(), 0.09, 1);
        c.sound(from, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 1.8f);
        c.sound(to, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7f, 1.6f);
        a.go(open + 4, k -> {
            if (k == open - 3) c.sound(up(p.getLocation(), 1), Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.6f, 1.6f);
            if (k != open) return;
            // the blade is back in its sheath: now the air opens along the line
            line.aim(a0, way, way.length(), 1.5, 2);
            d().beam(a0, way, way.length(), t.primary(), 235, 0.9f, 10);
            for (double at = 1; at < way.length(); at += 2.2) {
                Location m = a0.clone().add(way.clone().multiply(at / way.length()));
                d().over(d().crescent(m, way, t, 3f, (float) some(1.1)), 8);
                d().sprite(t, m.clone().add(some(0.6), some(0.6), some(0.6)), t.accent(), 235, 0.4f, 12);
            }
            c.sound(a0, t.cast(), 1.6f, 0.7f);
            c.sound(b0, t.impact(), 1.4f, 1.1f);
            for (LivingEntity e : passed) {
                if (!there(e) || e.getWorld() != a0.getWorld() || !c.hit(e, s.damage())) continue;
                impact(c, middle(e), 0.9);
                e.setVelocity(new Vector(0, 0.34, 0));
            }
        });
        return true;
    }

    /** Homecoming: eight feathers fly out in a fan, hang there, and all come home through whoever is in between. */
    private boolean homecoming(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        int many = Math.max(1, Math.min(24, s.duration())), out = 8, hang = 10;
        double far = Math.max(3, s.range()), fast = 1.7;
        Location from = up(p.getLocation(), 1.2);
        Vector look = p.getEyeLocation().getDirection();
        Location[] end = new Location[many], at = new Location[many];
        Prop[] feather = new Prop[many];
        boolean[] home = new boolean[many];
        List<Set<UUID>> hurt = new ArrayList<>();
        Act a = act(c).self();
        for (int i = 0; i < many; i++) {
            double w = many == 1 ? 0 : (i / (double) (many - 1) - 0.5) * Math.toRadians(62);
            Vector dir = look.clone().rotateAroundY(w).normalize();
            Location goal = from.clone().add(dir.clone().multiply(far)), wall = wall(from, goal);
            end[i] = wall == null ? goal : wall.subtract(dir.clone().multiply(0.4));
            at[i] = from.clone();
            feather[i] = a.thing(Thing.FEATHER, from, 1.5, along(dir));
            feather[i].to(end[i], out);
            hurt.add(new HashSet<>());
        }
        c.sound(from, Sound.ENTITY_PHANTOM_SWOOP, 1.3f, 1.2f);
        c.sound(from, t.cast(), 1.1f, 1.4f);
        a.go(out + hang + many + (int) (far / fast) + 45, k -> {
            boolean all = true;
            for (int i = 0; i < many; i++) {
                if (home[i]) continue;
                all = false;
                int start = out + hang + i;
                if (k <= out) {
                    if (k % 2 == 0) d().sprite(t, from.clone().add(end[i].clone().subtract(from).toVector().multiply(k / (double) out)), t.primary(), 210, 0.3f, 10);
                    continue;
                }
                if (k == out + 1) at[i] = end[i].clone();
                Location hand = up(p.getLocation(), 1.1);
                if (k < start) {
                    // they turn around and look at you
                    if (k == out + 2) feather[i].turn(along(way(end[i], hand)), 7);
                    if ((k + i) % 5 == 0) d().sprite(t, end[i].clone().add(some(0.3), some(0.3), some(0.3)), t.accent(), 230, 0.22f, 8);
                    continue;
                }
                if (k == start) c.sound(end[i], Sound.ITEM_TRIDENT_RETURN, 0.7f, 1.2f + i * 0.06f);
                Vector to = hand.toVector().subtract(at[i].toVector());
                boolean there = to.length() <= fast;
                Location next = there ? hand : at[i].clone().add(to.normalize().multiply(fast));
                feather[i].to(next, 1).turn(along(way(at[i], hand)).rotateZ(k * 0.8f), 1);
                d().spark(t, at[i], next, i % 2 == 0 ? t.primary() : t.accent(), 225, 0.26f, 6);
                for (LivingEntity e : line(c, at[i], next, 0.85)) {
                    // (right before you all of them would hit the same one at once)
                    if (!hurt.get(i).add(e.getUniqueId()) || a.count(e, 4) == 0 || !c.hit(e, s.damage(), third(i + 1))) continue;
                    c.sound(middle(e), Sound.ENTITY_ARROW_HIT, 0.9f, 1.3f);
                    d().burst(middle(e), t, 3, 0.8, 7);
                }
                at[i] = next;
                if (there) {
                    home[i] = true;
                    feather[i].burst();
                    d().flash(hand, t.accent(), 0.8f, 4);
                }
            }
            if (all) a.end();
        });
        return true;
    }

    /** The Great Tengu: a giant mask behind you beats its two fans where you look. */
    private boolean greatTengu(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double far = Math.max(3, s.range());
        int dur = Math.max(10, s.duration());
        Act a = act(c).self();
        Vector f0 = flat(p.getLocation());
        Prop mask = a.thing(Thing.MASK, seat(p, f0, 0), 3.6, yaw(f0)).grow(10);
        Prop[] fan = new Prop[2];
        for (int i = 0; i < 2; i++) fan[i] = a.thing(Thing.FAN, seat(p, f0, i == 0 ? 1 : -1), 3.4, held(f0, i == 0 ? 1 : -1, -0.7)).hold(0, -0.42f, 0).grow(10);
        c.sound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.7f);
        c.sound(p.getLocation(), t.cast(), 1.4f, 0.5f);
        for (int i = 0; i < 5; i++) d().smoke(up(seat(p, f0, 0), some(1)).add(some(1.6), 0, some(1.6)), t.secondary(), 2.4f, 18);
        a.go(dur, k -> {
            Vector f = flat(p.getLocation());
            int beat = k % 10;
            if (k % 2 == 0) {
                mask.to(up(seat(p, f, 0), Math.sin(k * 0.12) * 0.15), 4).turn(yaw(f).rotateX((float) Math.asin(-p.getEyeLocation().getDirection().getY() * 0.6)), 4);
                for (int i = 0; i < 2; i++) fan[i].to(seat(p, f, i == 0 ? 1 : -1), 4);
            }
            if (beat == 3) for (int i = 0; i < 2; i++) fan[i].turn(held(f, i == 0 ? 1 : -1, -1.0), 5);
            if (beat == 8) for (int i = 0; i < 2; i++) fan[i].turn(held(f, i == 0 ? 1 : -1, 1.1), 3);
            if (beat != 0) return;
            Location from = up(p.getLocation(), 1.4);
            Vector dir = p.getEyeLocation().getDirection();
            d().breath(from.clone().add(dir.clone().multiply(0.6)), dir, t, (float) far, (float) (far * 0.42), 11);
            for (int i = 0; i < c.n(5); i++) {
                Location b = from.clone().add(some(1.4), some(0.8), some(1.4)).add(dir.clone().multiply(1.5));
                d().spark(t, b, b.clone().add(dir.clone().multiply(far * 0.8)).add(some(2.4), some(1), some(2.4)), i % 2 == 0 ? t.accent() : t.primary(), 225, 0.32f, 10);
            }
            c.sound(from, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.5f, 0.6f);
            c.sound(from, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.7f);
            for (LivingEntity e : ahead(c, far, 0.52, 40)) {
                if (c.hit(e, s.damage(), third(k / 10))) e.setVelocity(e.getVelocity().multiply(0.4).add(dir.clone().setY(0).normalize().multiply(0.42)).setY(0.16));
            }
        });
        return true;
    }

    /** Where the mask (0) and its fans (1 right, -1 left) are: behind the caster and over them. */
    private static Location seat(Player p, Vector f, int side) {
        return p.getLocation().add(f.clone().multiply(side == 0 ? -2.6 : -1.7)).add(right(f).multiply(side * 3)).add(0, side == 0 ? 4.6 : 2.6, 0);
    }

    /** How a fan is held: leaning to its side, and swung forward (above 0) or back. */
    private static Quaternionf held(Vector f, int side, double swing) { return yaw(f).rotateX((float) swing).rotateZ(side * 0.35f); }

    // =====================================================================================
    //                                        ZEPHYR
    // =====================================================================================

    /** Skybound: up into the sky, everyone around is thrown aside, and then you glide where you look. */
    private boolean skybound(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location from = p.getLocation();
        double r = Math.max(1, s.radius());
        int glide = Math.max(1, s.duration()), rise = 13;
        dismount(p);
        Act a = act(c).self();
        impact(c, up(from, 0.6), 1.4);
        d().shockwave(up(from, 0.25), t, 0.3, r, c.n(18), 8, 0.3f);
        a.keep(d().funnel(from, t, 3.4f, 6f, 26));
        for (int i = 0; i < 6; i++) {
            Prop puff = a.thing(Thing.CLOUD, up(from, 0.4), 1.3, yaw(i));
            puff.to(up(round(from, r * 0.9, i * TAU / 6), 0.3), 8);
            puff.size(0.2, 14);
        }
        c.sound(from, Sound.ENTITY_BREEZE_WIND_BURST, 1.6f, 0.8f);
        c.sound(from, t.cast(), 1.4f, 0.7f);
        blow(c, c.enemies(up(from, 1), r), from, s.damage(), true, 1.05, 0.42);
        Prop cloud = a.thing(Thing.CLOUD, from, 2.2, yaw(flat(from))).grow(6);
        a.go(rise + glide, k -> {
            Vector look = p.getEyeLocation().getDirection();
            if (k <= 5) fly(p, new Vector(look.getX() * 0.15, 1.35 - k * 0.12, look.getZ() * 0.15));
            else if (k > rise) {
                if (p.isOnGround() && k > rise + 4 || p.isInWater()) {
                    a.end();
                    return;
                }
                fly(p, look.clone().multiply(0.62).setY(Math.max(-0.34, Math.min(-0.045, look.getY() * 0.5 - 0.08))));
            } else engine.soften(p);
            cloud.to(up(p.getLocation(), -0.45), Displays.WITH_THEM);
            if (k % 4 == 0) cloud.turn(yaw(look), 4);
            if (k % 2 == 0) d().sprite(t, up(p.getLocation(), -0.4).add(some(0.7), some(0.2), some(0.7)), k % 4 == 0 ? t.primary() : t.secondary(), 200, 0.4f, 12);
            if (k > rise && k % 12 == 0) c.sound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 0.7f, 0.8f);
        });
        return true;
    }

    /** Deep Breath: in, and everyone in front of you comes close; out, and they fly. */
    private boolean deepBreath(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        double far = Math.max(2, s.range()), wide = 0.5;
        int in = Math.max(4, s.duration());
        Act a = act(c).self();
        Vector f0 = p.getEyeLocation().getDirection();
        Prop wind = a.thing(Thing.WIND, face(p, f0), 1.8, along(f0)).grow(3);
        c.sound(p.getLocation(), Sound.ENTITY_PHANTOM_SWOOP, 1.4f, 0.5f);
        Set<LivingEntity> caught = new LinkedHashSet<>();
        a.go(in + 8, k -> {
            Vector dir = p.getEyeLocation().getDirection();
            Location mouth = face(p, dir);
            if (k % 2 == 0) wind.to(mouth, 3).turn(along(dir), 3);
            if (k <= in) {
                wind.size(1.8 + 1.5 * k / in, 1);
                // all the air there is goes into it
                for (int i = 0; i < c.n(2); i++) {
                    Location from = mouth.clone().add(dir.clone().multiply(rnd().nextDouble(3, far))).add(some(far * 0.3), some(1.2), some(far * 0.3));
                    d().spark(t, from, mouth, i % 2 == 0 ? t.primary() : t.secondary(), 225, 0.32f, 7);
                }
                for (LivingEntity e : ahead(c, far, wide, 40)) {
                    if (k == 2) {
                        c.hit(e, s.damage());
                        d().flash(middle(e), t.accent(), 1.3f, 5);
                    }
                    caught.add(e);
                }
                Location close = p.getLocation().add(dir.clone().setY(0).normalize().multiply(2));
                for (LivingEntity e : caught) if (there(e) && e.getWorld() == close.getWorld() && flatDistance(e.getLocation(), close) > 1.1) {
                    Vector v = close.toVector().subtract(e.getLocation().toVector()).setY(0);
                    push(c, e, v.multiply(Math.min(0.6, v.length() * 0.16) / v.length()).setY(0.05));
                }
                return;
            }
            if (k == in + 1) {
                wind.size(2.4, 2);
                d().breath(mouth, dir, t, (float) (far * 1.25), (float) (far * 0.45), 12);
                for (int i = 0; i < c.n(9); i++) d().spark(t, mouth, mouth.clone().add(dir.clone().multiply(far * 1.2)).add(some(3), some(1.6), some(3)), i % 2 == 0 ? t.accent() : t.primary(), 230, 0.4f, 9);
                c.sound(mouth, Sound.ENTITY_BREEZE_WIND_BURST, 1.8f, 0.5f);
                c.sound(mouth, t.cast(), 1.5f, 0.8f);
                Set<LivingEntity> gone = new LinkedHashSet<>(ahead(c, far, wide, 40));
                for (LivingEntity e : caught) if (there(e) && e.getWorld() == p.getWorld() && e.getLocation().distanceSquared(p.getLocation()) < 16) gone.add(e);
                for (LivingEntity e : gone) {
                    if (!c.hit(e, s.damage())) continue;
                    Vector v = dir.clone().setY(0);
                    if (v.lengthSquared() < 1e-3) v = flat(p.getLocation());
                    e.setVelocity(v.normalize().multiply(1.65).setY(0.55));
                    engine.soften(e);
                }
            }
        });
        return true;
    }

    /** The wind blows over the caster's head: in front of them it would hide everybody. */
    private static Location face(Player p, Vector dir) { return p.getEyeLocation().add(dir.clone().setY(0).multiply(0.7)).add(0, 2.3, 0); }

    /** Jet Stream: a river of wind from you to the place you look at carries along whoever is in it. */
    private boolean jetStream(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector dir = p.getEyeLocation().getDirection().normalize();
        double r = Math.max(1, s.radius()), long_ = river(p, dir, s.range());
        // (whoever looks at somebody's feet doesn't want it to run into the ground right behind them: then it flows over the ground)
        if (dir.getY() < 0 && dir.getY() > -0.45 && long_ < s.range() * 0.7) {
            Vector flat = flat(p.getLocation());
            double further = river(p, flat, s.range());
            if (further > long_) {
                dir = flat;
                long_ = further;
            }
        }
        flow(c, dir, r, long_);
        return true;
    }

    /** How long a river of wind can get this way before there is a wall. */
    private static double river(Player p, Vector dir, double most) {
        Location from = up(p.getLocation(), 1.1), end = from.clone().add(dir.clone().multiply(2.2 + Math.max(4, most))), wall = wall(from, end);
        return Math.max(2, (wall == null ? end : wall).distance(from) - 2.2);
    }

    private void flow(Cast c, Vector dir, double r, double long_) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        // (it begins a few steps in front of you: whoever wants to ride it steps in)
        Location from = up(p.getLocation(), 1.1).add(dir.clone().multiply(2.2));
        int dur = Math.max(10, s.duration()), rings = d().real() ? (int) Math.max(3, Math.min(12, long_ / 2.4)) : 0;
        Act a = act(c);
        List<List<TextDisplay>> hoops = new ArrayList<>();
        for (int i = 0; i < rings; i++) {
            hoops.add(a.keep(d().screen(from, dir, i % 2 == 0 ? LightFont.Pic.ARCS : LightFont.Pic.WAVE, 0, i % 3 == 0 ? t.secondary() : t.primary(), 215, i, (float) (r * 2.2), 6, 0)));
        }
        List<Prop> clouds = new ArrayList<>();
        for (int i = 0; i < 4; i++) clouds.add(a.thing(Thing.CLOUD, from, 1.1, along(dir)));
        c.sound(from, Sound.ENTITY_BREEZE_WIND_BURST, 1.8f, 0.6f);
        c.sound(from, t.cast(), 1.6f, 0.6f);
        Location to = from.clone().add(dir.clone().multiply(long_));
        Vector[] base = Fx.basis(dir);
        a.go(dur, k -> {
            double flow = k * 0.8;
            if (k % 3 == 0) {
                for (int i = 0; i < rings; i++) {
                    double at = (flow + i * long_ / rings) % long_;
                    boolean again = at < 2.4;
                    for (TextDisplay x : hoops.get(i)) if (again) x.setTeleportDuration(0);
                    d().hang(hoops.get(i), from.clone().add(dir.clone().multiply(at)), dir, i + k * 0.09f, (float) (r * (at < 2 ? 1 + at * 0.6 : 2.2)), at > long_ - 3 ? 60 : 215, again ? 1 : 3);
                }
                for (int i = 0; i < clouds.size(); i++) {
                    double at = (flow * 1.25 + i * long_ / clouds.size()) % long_;
                    clouds.get(i).to(Fx.around(from.clone().add(dir.clone().multiply(at)), base, i * 1.7 + k * 0.08, r * 0.75), at < 3 ? 0 : 3);
                }
            }
            for (int i = 0; i < 2; i++) {
                Location b = Fx.around(from.clone().add(dir.clone().multiply(rnd().nextDouble(long_ * 0.8))), base, rnd().nextDouble(TAU), rnd().nextDouble(r));
                d().spark(t, b, b.clone().add(dir.clone().multiply(3.5)), i == 0 ? t.secondary() : t.accent(), 215, 0.24f, 7);
            }
            if (k % 20 == 0) c.sound(from.clone().add(dir.clone().multiply(long_ / 2)), Sound.ENTITY_PHANTOM_SWOOP, 1.2f, 0.6f);
            for (LivingEntity e : line(c, from, to, r)) {
                if (k % 10 == 0) c.hit(e, s.damage(), third(k / 10));
                // along with the wind, and gently to the middle of it
                double g = c.grip(e);
                if (g <= 0) continue;
                Vector off = middle(e).toVector().subtract(from.toVector());
                Vector in = dir.clone().multiply(off.dot(dir)).subtract(off).multiply(0.06);
                e.setVelocity(e.getVelocity().multiply(0.55).add(dir.clone().multiply(0.36 * g)).add(in.multiply(g)));
                engine.soften(e);
            }
            if (!p.isSneaking() && p.getWorld() == from.getWorld() && !p.isInsideVehicle() && fromLine(up(p.getLocation(), 1).toVector(), from.toVector(), to.toVector()) < r * 0.8) {
                fly(p, p.getVelocity().multiply(0.5).add(dir.clone().multiply(0.5)).add(new Vector(0, 0.05, 0)));
            }
        });
    }

    // =====================================================================================
    //                                         VOLT
    // =====================================================================================

    /** Ball Lightning: a slow ball that strikes whoever gets close, once each. */
    private boolean ballLightning(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location at = p.getEyeLocation().add(dir.clone().multiply(1.6)).subtract(0, 0.3, 0), blocked = wall(p.getEyeLocation(), at);
        if (blocked != null) at = blocked;
        Location ball = at;
        double r = Math.max(1, s.radius()), fast = 0.4;
        int most = Math.max(1, s.duration()), ticks = (int) Math.ceil(Math.max(2, s.range()) / fast);
        Act a = act(c);
        TextDisplay core = a.keep(d().roundOrb(ball, t.accent(), 5.5f, 255, 0)), shell = a.keep(d().roundRing(ball, t.primary(), 8f, 235, 0));
        core.setTeleportDuration(1);
        shell.setTeleportDuration(1);
        c.sound(ball, t.cast(), 1.2f, 0.8f);
        c.sound(ball, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 1.5f);
        Set<UUID> struck = new HashSet<>();
        a.go(ticks, k -> {
            Location next = ball.clone().add(dir.clone().multiply(fast));
            if (wall(ball, next) == null) {
                ball.add(dir.clone().multiply(fast));
                core.teleport(ball);
                shell.teleport(ball);
            }
            if (k % 3 == 0) {
                d().animate(core, Displays.roundTf(4.8f + rnd().nextFloat() * 1.6f), 3, 1);
                d().animate(shell, Displays.roundTf(7f + rnd().nextFloat() * 2.6f), 3, 1);
                Vector v = new Vector(some(1), some(1), some(1)).normalize();
                Fx.bolt(ball, ball.clone().add(v.multiply(rnd().nextDouble(0.9, 1.7))), k % 2 == 0 ? t.primary() : t.accent(), 0.8f, 0.3);
            }
            if (k % 10 == 0) c.sound(ball, Sound.BLOCK_BEACON_AMBIENT, 1.2f, 2f);
            if (k % 6 == 0) {
                Location g = ground(ball, 6);
                if (ball.getY() - g.getY() < 4) Fx.bolt(ball, g.add(some(0.8), 0, some(0.8)), t.primary(), 0.7f, 0.35);
            }
            for (LivingEntity e : nearest(c, ball, r, 12)) {
                if (struck.size() >= most || struck.contains(e.getUniqueId()) || wall(ball, middle(e)) != null) continue;
                struck.add(e.getUniqueId());
                Location m = middle(e);
                Fx.bolt(ball, m, t.accent(), 1.3f, 0.5);
                Fx.bolt(ball, m, t.primary(), 1.1f, 0.6);
                if (!c.hit(e, s.damage())) continue;
                impact(c, m, 0.9);
                c.sound(m, t.impact(), 1.3f, 1.2f);
                e.setVelocity(away(ball, e).multiply(0.4).setY(0.32));
            }
            if (struck.size() < most && k < ticks) return;
            d().blast(ball, t, 2.4f, 10);
            d().burst(ball, t, c.n(9), 2, 10);
            c.sound(ball, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.1f, 1.3f);
            a.end();
        });
        return true;
    }

    /** Live Wire: you are lightning and jump from enemy to enemy. */
    private boolean liveWire(Cast c) {
        Player p = c.player();
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        LivingEntity first = aimed(c, s.range());
        int most = Math.max(1, Math.min(12, s.duration()));
        if (first == null) {
            Location to = reach(p, p.getLocation(), p.getEyeLocation().getDirection(), Math.min(10, s.range()));
            if (to == null) return c.fail("No space there!");
            Location from = p.getLocation();
            if (!bring(p, to)) return c.fail("You can't get there!");
            c.sound(from, t.cast(), 1.2f, 1.5f);
            zap(c, from, to);
            return true;
        }
        dismount(p);
        c.sound(p.getLocation(), t.cast(), 1.2f, 1.5f);
        Act a = act(c).self().hide(true);
        Set<UUID> met = new HashSet<>();
        LivingEntity[] next = {first};
        a.go(1 + 3 * most, k -> {
            if (k % 3 != 1) return;
            LivingEntity e = next[0];
            if (e == null || !there(e) || e.getWorld() != p.getWorld()) {
                a.end();
                return;
            }
            met.add(e.getUniqueId());
            Location from = p.getLocation(), feet = e.getLocation();
            // out on their other side
            Vector on = feet.toVector().subtract(from.toVector()).setY(0);
            on = on.lengthSquared() < 1e-3 ? flat(from) : on.normalize();
            Location to = reach(p, feet, on, 1.5 + e.getWidth() / 2);
            if (to == null) to = room(p, feet);
            if (to != null) {
                to.setDirection(on.clone().multiply(-1));
                if (p.teleport(to)) engine.soften(p);
            }
            zap(c, from, p.getLocation());
            if (c.hit(e, s.damage())) {
                impact(c, middle(e), 1);
                e.setVelocity(on.clone().multiply(-0.25).setY(0.36));
            }
            next[0] = nearest(c, p.getLocation(), Math.max(6, s.range() * 0.6), x -> !met.contains(x.getUniqueId()) && p.hasLineOfSight(x));
        });
        return true;
    }

    private void zap(Cast c, Location from, Location to) {
        Theme t = c.theme();
        for (int i = 0; i < 3; i++) Fx.bolt(up(from, 1).add(some(0.2), some(0.5), some(0.2)), up(to, 1).add(some(0.2), some(0.5), some(0.2)), i == 0 ? t.accent() : t.primary(), 1.3f, 0.5);
        d().ghost(from, t.primary(), 9);
        d().flash(up(to, 1), t.accent(), 2.2f, 6);
        d().burst(up(to, 1), t, c.n(6), 1.6, 9);
        c.sound(to, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.1f, 1.4f);
    }

    /** High Voltage: three coils with lightning between them; nobody gets out of the triangle. */
    private boolean highVoltage(Cast c) {
        AbilitySpec s = c.spec();
        Theme t = c.theme();
        Location at = spot(c);
        double r = Math.max(2.5, s.radius()), size = 3.6;
        int dur = Math.max(10, s.duration());
        Vector back = way(at, c.player().getLocation());
        double first = Math.atan2(back.getZ(), back.getX()) + Math.PI / 3;
        Act a = act(c);
        Location[] foot = new Location[3];
        Prop[] coil = new Prop[3];
        for (int i = 0; i < 3; i++) {
            foot[i] = ground(up(round(at, r, first + i * TAU / 3), 3), 9);
            coil[i] = a.standing(Thing.COIL, up(foot[i], -size), size, yaw(-(first + i * TAU / 3)));
            coil[i].to(foot[i], 7);
            d().cracks(up(foot[i], 0.05), t, 3f, 30);
        }
        List<Ray> wires = new ArrayList<>();
        for (int i = 0; i < 6; i++) wires.add(a.ray(at, i % 2 == 0 ? t.primary() : t.accent(), 215));
        c.sound(at, t.cast(), 1.8f, 0.5f);
        c.sound(at, Sound.BLOCK_PISTON_EXTEND, 1.6f, 0.6f);
        Set<UUID> inside = new HashSet<>();
        a.go(dur, k -> {
            if (k < 8) return;
            if (k % 3 == 0) for (int i = 0; i < 6; i++) {
                int from = i % 3, to = (from + 1) % 3;
                double y = i < 3 ? 1.05 : 2.35;
                wires.get(i).between(up(foot[from], y + some(0.18)), up(foot[to], y + some(0.18)), 0.16 + rnd().nextDouble(0.3), 2);
            }
            if (k % 4 == 0) {
                int i = k / 4 % 3;
                Fx.bolt(up(foot[i], size * 0.86), up(foot[(i + 1) % 3], size * 0.86), k % 8 == 0 ? t.accent() : t.primary(), 1.2f, 0.7);
            }
            if (k % 24 == 0) c.sound(at, Sound.BLOCK_BEACON_AMBIENT, 1.6f, 1.6f);
            boolean shock = k % 10 == 0;
            int coilNow = k / 10 % 3;
            if (shock) c.sound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.9f, 1.3f);
            for (LivingEntity e : tower(c, at, r + 1, 3, 6)) {
                double least = Double.MAX_VALUE;
                Vector in = null;
                for (int i = 0; i < 3; i++) {
                    Vector side = foot[(i + 1) % 3].toVector().subtract(foot[i].toVector()).setY(0).normalize(), n = right(side);
                    // (which way is in depends on which way around they stand)
                    if (n.dot(at.toVector().subtract(foot[i].toVector())) < 0) n.multiply(-1);
                    double far = e.getLocation().toVector().subtract(foot[i].toVector()).dot(n);
                    if (far < least) {
                        least = far;
                        in = n;
                    }
                }
                if (least > 0.2) inside.add(e.getUniqueId());
                if (!inside.contains(e.getUniqueId())) continue;
                if (least < 0.9) push(c, e, in.clone().multiply(0.3 + Math.min(0.6, (0.9 - least) * 0.5)).setY(Math.min(0.1, e.getVelocity().getY())));
                if (shock && c.hit(e, s.damage(), third(k / 10))) Fx.bolt(up(foot[coilNow], size * 0.86), middle(e), t.accent(), 1.1f, 0.6);
            }
            if (k == dur - 6) for (int i = 0; i < 3; i++) coil[i].to(up(foot[i], -size), 7);
        });
        return true;
    }
}
