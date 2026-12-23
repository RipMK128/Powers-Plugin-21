package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.util.Clients;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * MythicPowers' effects for players whose game can't show display entities (1.42.0): Bedrock Edition (through Geyser)
 * doesn't show the powers' orbs at all and draws every panel of light as a square, and Java before 1.19.4 (through
 * ViaBackwards) gets full-size blocks and armor stands instead. Those players never get the plugin's displays (the
 * server doesn't send them: PlayerTrackEntityEvent is cancelled), and every 2 ticks each one near them is drawn for them
 * alone with dust in its own colours instead: panels of light as dots along their length (beams, pillars, bars) or a
 * dot or small cloud (sparks, flashes), round orbs as dots, rings as circles facing them, the powers' own orbs (like
 * the one at every player's side) as glowing dots, and runes as dots. Labels are only hidden.
 * <p>
 * 2.8.0: most light is made of pictures in the resource pack (LightFont). A player whose game doesn't have the pack (they said no
 * to it, or are still downloading it) would see little boxes instead, so they get those pictures as dust too, and everything
 * else as it is.
 * <p>
 * vfx.other-versions-particles turns this off for other versions; vfx.other-versions-particle-limit caps the dust one player gets per
 * drawing.
 */
public final class ParticleView implements Listener {

    /** Ticks between two drawings (dust lingers for about a second, so the shapes stay whole in between). */
    private static final long EVERY = 2L;
    /** How far away effects are drawn, in blocks (Java doesn't show particles farther away than this). */
    private static final double RANGE = 32;

    private final MythicPowers plugin;
    private final Displays displays;
    private volatile boolean enabled = true;
    private volatile int limit = 60;

    public ParticleView(MythicPowers plugin, Displays displays) {
        this.plugin = plugin;
        this.displays = displays;
        reload();
        Bukkit.getScheduler().runTaskTimer(plugin, this::draw, 10L, EVERY);
    }

    /** Reads vfx.other-versions-particles and vfx.other-versions-particle-limit again (config.yml was loaded). */
    public void reload() {
        enabled = plugin.getConfig().getBoolean("vfx.other-versions-particles", true);
        limit = Math.max(1, plugin.getConfig().getInt("vfx.other-versions-particle-limit", 60));
    }

    /** True if this player sees MythicPowers' effects as particles, because their game can't show display entities. */
    public boolean active(Player p) {
        return enabled && !Clients.seesDisplays(p);
    }

    /** True if this player's game can show the pictures effects are made of: it has loaded the resource pack. */
    private boolean pictures(Player p) {
        return plugin.sounds() != null && plugin.sounds().skillBar(p);
    }

    /** True for what only somebody with the pack can see: without it a picture is a box, and a thing a flat star as big as a house. */
    private static boolean packed(Displays.Look look) {
        return look.shape() == Displays.Shape.PICTURE || look.shape() == Displays.Shape.THING;
    }

    /** MythicPowers' displays never reach a player who sees particles instead. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent e) {
        if (!(e.getEntity() instanceof Display)) return;
        Displays.Look look = displays.look(e.getEntity());
        if (look == null) return;
        // (nor the orb of somebody they can't see: Aura.hide)
        boolean secret = look.rides() != null && look.rides() != e.getPlayer() && (!e.getPlayer().canSee(look.rides()) || plugin.combat().hidden(look.rides()));
        boolean boxes = packed(look) && !pictures(e.getPlayer());
        if (secret || boxes || enabled && !Clients.seesDisplays(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        // their game is found out again when they come back (maybe on another version)
        Clients.forget(e.getPlayer());
    }

    // ------------------------------------------------------------------ drawing

    private void draw() {
        Map<Entity, Displays.Look> looks = displays.looks();
        if (looks.isEmpty()) return;
        boolean cleaned = false;
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean displays = Clients.seesDisplays(p);
            // (whoever only lacks the pictures gets them as dust in any case: they would see nothing at all, 2.8.1)
            if (displays ? !this.displays.real() || pictures(p) : !enabled) continue;
            if (!cleaned) {
                // a display removed some other way doesn't stay on the list
                looks.keySet().removeIf(e -> !e.isValid());
                cleaned = true;
            }
            drawFor(p, looks, displays);
        }
    }

    /** A display close enough to draw, and how far away it is (squared). */
    private record Near(Display display, Displays.Look look, Location at, double distance) {}

    /**
     * Every display near this player, as their own particles, nearest first until the limit is used up: in a big fight
     * the farthest are left out, never their own orb.
     * @param onlyPictures true if their game shows everything but the pictures
     */
    private void drawFor(Player p, Map<Entity, Displays.Look> looks, boolean onlyPictures) {
        World world = p.getWorld();
        Location eye = p.getEyeLocation();
        double range = RANGE * RANGE;
        Location probe = new Location(world, 0, 0, 0);
        List<Near> near = new ArrayList<>();
        for (Map.Entry<Entity, Displays.Look> en : looks.entrySet()) {
            Entity e = en.getKey();
            if (!(e instanceof Display d) || e.getWorld() != world || onlyPictures && !packed(en.getValue())) continue;
            e.getLocation(probe);
            Player ridden = en.getValue().rides();
            if (ridden != null) {
                // an orb that rides its player is where they are
                ridden.getLocation(probe);
                probe.setPitch(0f);
                probe.add(0, ridden.getHeight(), 0);
            }
            double distance = probe.distanceSquared(eye);
            if (distance > range || !p.canSee(e)) continue;
            near.add(new Near(d, en.getValue(), probe.clone(), distance));
        }
        near.sort(Comparator.comparingDouble(Near::distance));
        int budget = limit;
        for (Near n : near) {
            if (budget <= 0) return;
            Display d = n.display();
            Location at = n.at();
            Color color = n.look().color();
            budget -= switch (n.look().shape()) {
                case PANEL -> d instanceof TextDisplay td ? panel(p, td, at, budget) : 0;
                case ORB -> orb(p, d, at, color);
                case RING -> ring(p, d, at, eye, color, budget);
                case ICON -> icon(p, d, at, color);
                case RUNE -> rune(p, d, at, color);
                case LABEL -> 0;
                case PICTURE -> d instanceof TextDisplay td ? picture(p, td, n.look(), at, eye, budget) : 0;
                case THING -> thing(p, d, at, color, budget);
            };
        }
    }

    /**
     * A panel of light (Displays.quad): facing the player (a spark, a mote, a flash) it is a dot, or a small cloud when
     * it is big; otherwise (a beam, a bar, a pillar, a floor) dots along its long side, as thick as it is.
     */
    private static int panel(Player p, TextDisplay td, Location at, int budget) {
        Color bg = td.getBackgroundColor();
        if (bg == null || bg.getAlpha() < 24) return 0;
        Transformation tf = td.getTransformation();
        Vector3f s = tf.getScale();
        float w = s.x() / 8f;
        float h = s.y() / 4f;
        // shrunk to nothing: it is fading out, or hasn't grown yet
        if (w < 0.005f || h < 0.005f) return 0;
        Quaternionf rot = tf.getLeftRotation();
        // its middle (quadTf and barTf put the panel's middle on the display, plus their offset)
        Vector3f mid = rot.transform(new Vector3f(0.1f * w, 0.5f * h, 0f)).add(tf.getTranslation());
        // (a display can also be turned as a whole, by its own yaw)
        Quaternionf turned = at.getYaw() == 0f || td.getBillboard() != Display.Billboard.FIXED ? null : turned(at);
        if (turned != null) turned.transform(mid);
        double x = at.getX() + mid.x();
        double y = at.getY() + mid.y();
        double z = at.getZ() + mid.z();
        Color c = Color.fromRGB(bg.getRed(), bg.getGreen(), bg.getBlue());
        // fainter panels make smaller dots
        float fade = 0.55f + 0.45f * bg.getAlpha() / 255f;
        Display.Billboard bb = td.getBillboard();
        if (bb == Display.Billboard.CENTER) {
            float size = Math.max(w, h);
            int count = Math.max(1, Math.min(5, Math.round(size * 2f)));
            dust(p, x, y, z, count, size * 0.22, c, clamp(size * 6f, 0.5f, 2.4f) * fade);
            return count;
        }
        Vector3f axis;
        float len;
        float thick;
        if (bb == Display.Billboard.VERTICAL) {
            // turns to face you around the up axis: its height stays upright
            axis = new Vector3f(0f, 1f, 0f);
            len = h;
            thick = w;
        } else if (h >= w) {
            axis = rot.transform(new Vector3f(0f, 1f, 0f));
            len = h;
            thick = w;
        } else {
            axis = rot.transform(new Vector3f(1f, 0f, 0f));
            len = w;
            thick = h;
        }
        if (turned != null) turned.transform(axis);
        int n =Math.max(1, Math.min(Math.min(12, budget), (int) Math.ceil(len / 0.45f)));
        float size = clamp(thick * 6f, 0.45f, 2.4f) * fade;
        for (int i = 0; i < n; i++) {
            double f = n == 1 ? 0 : (i / (double) (n - 1) - 0.5) * len;
            dust(p, x + axis.x() * f, y + axis.y() * f, z + axis.z() * f, 1, 0, c, size);
        }
        return n;
    }

    /** A picture (LightFont): a dot or a small cloud, a circle the way it lies, or dots along it. */
    private static int picture(Player p, TextDisplay td, Displays.Look look, Location at, Location eye, int budget) {
        int opacity = td.getTextOpacity() & 255;
        // it is going out
        if (opacity < 45) return 0;
        LightFont.Pic pic = look.pic();
        Transformation tf = td.getTransformation();
        Vector3f s = tf.getScale();
        float w = (pic == null ? LightFont.BLOCK : pic.w) * s.x();
        float h = (pic == null ? LightFont.BLOCK : pic.h) * s.y();
        if (w < 0.03f || h < 0.03f) return 0;
        Quaternionf rot = tf.getLeftRotation();
        Vector3f mid = rot.transform(new Vector3f((pic == null ? 0f : pic.right) * s.x(), (pic == null ? 0f : pic.up) * s.y(), 0f)).add(tf.getTranslation());
        double x = at.getX() + mid.x();
        double y = at.getY() + mid.y();
        double z = at.getZ() + mid.z();
        Color c = orWhite(look.color());
        float fade = 0.55f + 0.45f * opacity / 255f;
        boolean fixed = td.getBillboard() == Display.Billboard.FIXED;
        LightFont.Like like = pic == null ? LightFont.Like.DOT : pic.like;
        if (like == LightFont.Like.DOT) {
            int count = Math.max(1, Math.min(5, Math.round(w * 1.2f)));
            dust(p, x, y, z, count, w * 0.16, c, clamp(w * 3f, 0.5f, 2.4f) * fade);
            return count;
        }
        Vector3f side = rot.transform(new Vector3f(1f, 0f, 0f));
        Vector3f up = rot.transform(new Vector3f(0f, 1f, 0f));
        Vector3f front = rot.transform(new Vector3f(0f, 0f, 1f));
        if (like == LightFont.Like.RING) {
            if (!fixed) return ring(p, x, y, z, eye, 0.45 * w, c, budget);
            // (its other side is a picture of its own)
            if (front.y() < -0.5f) return 0;
            int n = Math.min(budget, (int) clamp(Math.round(2 * Math.PI * 0.45 * w / 0.4), 6, 18));
            float size = clamp(w * 0.8f, 0.45f, 1.4f) * fade;
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n;
                double u = Math.cos(a) * 0.45 * w;
                double v = Math.sin(a) * 0.45 * w;
                dust(p, x + side.x() * u + up.x() * v, y + side.y() * u + up.y() * v, z + side.z() * u + up.z() * v, 1, 0, c, size);
            }
            return Math.max(0, n);
        }
        // a beam is four pictures around the same line: one of them is enough
        Vector3f any = new Vector3f(0.8f, 0.5f, 0.33f);
        if (fixed && front.dot(any) < Math.abs(side.dot(any))) return 0;
        if (!fixed) up.set(0f, 1f, 0f);
        int n = Math.max(1, Math.min(Math.min(12, budget), (int) Math.ceil(h / 0.45f)));
        float size = clamp(w * 2.4f, 0.45f, 2.4f) * fade;
        for (int i = 0; i < n; i++) {
            double f = n == 1 ? 0 : (i / (double) (n - 1) - 0.5) * h * 0.95;
            dust(p, x + up.x() * f, y + up.y() * f, z + up.z() * f, 1, 0, c, size);
        }
        return n;
    }

    /** A round orb (Displays.roundOrb): a dot, a few for a big one. */
    private static int orb(Player p, Display d, Location at, Color color) {
        float scale = d.getTransformation().getScale().x();
        if (scale < 0.02f) return 0;
        int count = Math.max(1, Math.min(4, Math.round(scale * 0.8f)));
        dust(p, at.getX(), at.getY(), at.getZ(), count, scale * 0.035, orWhite(color), clamp(scale * 0.9f, 0.5f, 2.4f));
        return count;
    }

    /** A ring (Displays.roundRing): a circle of dots, turned to face this player like the ring itself. */
    private static int ring(Player p, Display d, Location at, Location eye, Color color, int budget) {
        float scale = d.getTransformation().getScale().x();
        if (scale < 0.02f) return 0;
        return ring(p, at.getX(), at.getY(), at.getZ(), eye, 0.11 * scale, color, budget);
    }

    /** A circle of dots around a place, turned to face this player. */
    private static int ring(Player p, double x, double y, double z, Location eye, double r, Color color, int budget) {
        int n = (int) Math.max(6, Math.min(18, Math.round(2 * Math.PI * r / 0.35)));
        n = Math.min(n, budget);
        if (n <= 0) return 0;
        // f: from the ring to the player; u: sideways (f x up); v: up on their screen (u x f)
        double fx = eye.getX() - x;
        double fy = eye.getY() - y;
        double fz = eye.getZ() - z;
        double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl < 1e-6) return 0;
        fx /= fl;
        fy /= fl;
        fz /= fl;
        double ux = -fz;
        double uz = fx;
        double ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            // looking straight down at it
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double vx = -uz * fy;
        double vy = uz * fx - ux * fz;
        double vz = ux * fy;
        Color c = orWhite(color);
        float size = clamp((float) r * 2.2f, 0.45f, 1.4f);
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            double cos = Math.cos(a) * r;
            double sin = Math.sin(a) * r;
            dust(p, x + ux * cos + vx * sin, y + vy * sin, z + uz * cos + vz * sin, 1, 0, c, size);
        }
        return n;
    }

    /** A power's own orb (Displays.item and orb, like the one at a player's side): a glowing dot, darker if it is dimmed. */
    private static int icon(Player p, Display d, Location at, Color color) {
        Transformation tf = d.getTransformation();
        float scale = tf.getScale().x();
        if (scale < 0.02f) return 0;
        Color c = d.getGlowColorOverride() != null ? d.getGlowColorOverride() : color != null ? color : Color.fromRGB(0xE8D9FF);
        Display.Brightness b = d.getBrightness();
        if (b != null && b.getBlockLight() < 15) c = darker(c, Math.max(0.35f, b.getBlockLight() / 15f));
        Vector3f t = new Vector3f(tf.getTranslation());
        // 2.2.0: the orb at a player's side turns with them (the display's own yaw turns the whole shape, see Aura)
        if (at.getYaw() != 0f && d.getBillboard() == Display.Billboard.FIXED) turned(at).transform(t);
        dust(p, at.getX() + t.x(), at.getY() + t.y(), at.getZ() + t.z(), 1, 0, c, clamp(scale * 4.5f, 0.6f, 2.8f));
        return 1;
    }

    /** A thing an ability is made of (2.10.0): a cloud of dust, as big as it is. */
    private static int thing(Player p, Display d, Location at, Color color, int budget) {
        Transformation tf = d.getTransformation();
        float size = tf.getScale().y();
        if (size < 0.08f) return 0;
        Vector3f t = tf.getTranslation();
        int count = Math.min(budget, Math.max(1, Math.min(9, Math.round(size * 3))));
        dust(p, at.getX() + t.x(), at.getY() + t.y(), at.getZ() + t.z(), count, size * 0.2, orWhite(color), clamp(size * 1.6f, 0.6f, 2.8f));
        return count;
    }

    /** A rune (a text of one or two letters, Displays.text): a dot of its colour. */
    private static int rune(Player p, Display d, Location at, Color color) {
        Transformation tf = d.getTransformation();
        float scale = tf.getScale().x();
        if (scale < 0.02f) return 0;
        // (it can be turned as a whole, by its own yaw)
        Vector3f off = new Vector3f(tf.getTranslation());
        if (at.getYaw() != 0f && d.getBillboard() == Display.Billboard.FIXED) turned(at).transform(off);
        // a text grows up from where it stands: its middle is a little higher
        dust(p, at.getX() + off.x(), at.getY() + off.y() + 0.12 * scale, at.getZ() + off.z(), 1, 0, orWhite(color),
                clamp(scale * 0.8f, 0.4f, 1.6f));
        return 1;
    }

    /** How a display standing at this place is turned by its own yaw (0 = south). */
    private static Quaternionf turned(Location at) {
        return new Quaternionf().rotateY((float) Math.toRadians(-at.getYaw()));
    }

    /** Dust for this player only: count dots spread around the point (one dot sits exactly on it). */
    private static void dust(Player p, double x, double y, double z, int count, double spread, Color c, float size) {
        double o = count > 1 ? spread : 0;
        p.spawnParticle(Particle.DUST, x, y, z, count, o, o, o, 0, new Particle.DustOptions(c, size));
    }

    private static Color orWhite(Color c) {
        return c != null ? c : Color.WHITE;
    }

    private static Color darker(Color c, float f) {
        return Color.fromRGB(Math.round(c.getRed() * f), Math.round(c.getGreen() * f), Math.round(c.getBlue() * f));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
