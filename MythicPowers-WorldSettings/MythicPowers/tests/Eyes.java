package com.mythicpowers.test;

import com.mythicpowers.test.MiniServer.Human;
import com.mythicpowers.test.MiniServer.Thing;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * What a player's game makes of the displays and players near them: it glides each one from its last shape and place to the next, puts
 * what rides somebody right onto them, and doesn't show their name then, like Minecraft does. tick() after every tick of the pretend
 * server.
 */
public final class Eyes {

    /** One display in this game. */
    public static final class Seen {
        public Transformation shape;
        private Transformation from, to;
        private int shapeStart, shapeLength;
        public double x, y, z;
        private double tx, ty, tz;
        public float yaw, pitch;
        private float tyaw, tpitch;
        private int placeLeft;
        /** How strong a text is right now (0 to 255), and the colour behind it. */
        public float opacity = 255;
        private float fromOpacity = 255, toOpacity = 255;
        public int back;
        private int fromBack, toBack;
        public int age;
    }

    public final Human who;
    public final Map<Thing, Seen> all = new HashMap<>();
    /** The other players, where this game shows them: it is told every second tick, and glides them there in 3 steps. */
    public final Map<Human, Seen> people = new HashMap<>();
    /** In which ticks it is told: 0 = the even ones, 1 = the others. */
    public int beat;
    /** What rides on whom, as this game was told. */
    private final Map<Integer, int[]> riding = new HashMap<>();
    private int heard;
    private int now;

    public Eyes(Human who) {
        this.who = who;
    }

    public void tick(MiniServer s) {
        now++;
        List<ClientboundSetPassengersPacket> got = who.handle.connection.got;
        for (; heard < got.size(); heard++) riding.put(got.get(heard).vehicle(), got.get(heard).passengers());
        for (Iterator<Thing> it = all.keySet().iterator(); it.hasNext(); ) if (!s.things.contains(it.next())) it.remove();
        for (Thing t : s.things) {
            if (t.living() || t.world != who.world || !who.p.canSee(t.entity)) {
                all.remove(t);
                continue;
            }
            Transformation shape = (Transformation) t.set.get("Transformation");
            int opacity = t.set.get("TextOpacity") instanceof Byte b ? b & 255 : 255;
            int back = t.set.get("BackgroundColor") instanceof Color c ? c.asARGB() : 0;
            Seen e = all.get(t);
            if (e == null) {
                e = new Seen();
                e.shape = e.from = e.to = shape;
                e.opacity = e.fromOpacity = e.toOpacity = opacity;
                e.back = e.fromBack = e.toBack = back;
                e.x = e.tx = t.x;
                e.y = e.ty = t.y;
                e.z = e.tz = t.z;
                e.yaw = e.tyaw = t.yaw;
                e.pitch = e.tpitch = t.pitch;
                all.put(t, e);
            } else {
                if (shape != e.to || opacity != e.toOpacity || back != e.toBack) {
                    e.from = e.shape;
                    e.to = shape;
                    e.fromOpacity = e.opacity;
                    e.toOpacity = opacity;
                    e.fromBack = e.back;
                    e.toBack = back;
                    e.shapeStart = now - 1;
                    e.shapeLength = t.set.get("InterpolationDuration") instanceof Integer n ? n : 0;
                }
                if (t.x != e.tx || t.y != e.ty || t.z != e.tz || t.yaw != e.tyaw || t.pitch != e.tpitch) {
                    e.tx = t.x;
                    e.ty = t.y;
                    e.tz = t.z;
                    e.tyaw = t.yaw;
                    e.tpitch = t.pitch;
                    e.placeLeft = Math.max(1, t.set.get("TeleportDuration") instanceof Integer n ? n : 0);
                }
            }
            e.age++;
            glide(e);
            float g = e.shapeLength <= 0 ? 1 : Math.min(1, (now - e.shapeStart) / (float) e.shapeLength);
            e.opacity = e.fromOpacity + (e.toOpacity - e.fromOpacity) * g;
            e.back = g >= 1 ? e.toBack : mix(e.fromBack, e.toBack, g);
            e.shape = g >= 1 || e.from == null || e.to == null ? e.to : new Transformation(new Vector3f(e.from.getTranslation()).lerp(e.to.getTranslation(), g),
                    new Quaternionf(e.from.getLeftRotation()).slerp(e.to.getLeftRotation(), g), new Vector3f(e.from.getScale()).lerp(e.to.getScale(), g),
                    new Quaternionf(e.from.getRightRotation()).slerp(e.to.getRightRotation(), g));
        }
        people.keySet().removeIf(h -> !s.things.contains(h) || h.world != who.world);
        for (Thing t : s.things) {
            if (!(t instanceof Human h) || h == who || h.world != who.world) continue;
            Seen e = people.get(h);
            if (e == null) {
                people.put(h, e = new Seen());
                e.x = e.tx = h.x;
                e.y = e.ty = h.y;
                e.z = e.tz = h.z;
                e.yaw = e.tyaw = h.yaw;
            } else if (s.tick % 2 == beat && (h.x != e.tx || h.y != e.ty || h.z != e.tz || h.yaw != e.tyaw)) {
                e.tx = h.x;
                e.ty = h.y;
                e.tz = h.z;
                e.tyaw = h.yaw;
                e.placeLeft = 3;
            }
            glide(e);
        }
        // what rides somebody is put on top of them last, whatever the server says about where it is
        for (Thing on : s.things) {
            int[] riders = riding.get(System.identityHashCode(on));
            if (riders == null || on.world != who.world) continue;
            for (int id : riders) {
                for (Map.Entry<Thing, Seen> en : all.entrySet()) {
                    if (System.identityHashCode(en.getKey()) != id) continue;
                    Seen where = on == who ? null : people.get(on);
                    en.getValue().x = where == null ? on.x : where.x;
                    en.getValue().y = (where == null ? on.y : where.y) + 1.8;
                    en.getValue().z = where == null ? on.z : where.z;
                }
            }
        }
    }

    /** One step of the way to where something was sent (net.minecraft.world.entity.InterpolationHandler: the same for players and displays). */
    private static void glide(Seen e) {
        if (e.placeLeft <= 0) return;
        double f = 1.0 / e.placeLeft--;
        e.x += (e.tx - e.x) * f;
        e.y += (e.ty - e.y) * f;
        e.z += (e.tz - e.z) * f;
        e.yaw += (float) ((((e.tyaw - e.yaw) % 360 + 540) % 360 - 180) * f);
        e.pitch += (float) ((e.tpitch - e.pitch) * f);
    }

    /** True if this game shows the name over somebody's head: not over somebody whom something rides (LivingEntityRenderer.shouldShowName). */
    public boolean shows(Human other) {
        int[] riders = riding.get(System.identityHashCode(other));
        return riders == null || riders.length == 0;
    }

    /** Where the middle of a display is next to somebody else, as this game shows both: how far to their left, up from their feet, and in front of them. */
    public Vector3f beside(Human other, Thing t) {
        Seen e = people.get(other);
        return middle(t).sub((float) e.x, (float) e.y, (float) e.z).rotateY((float) Math.toRadians(e.yaw));
    }

    private static int mix(int a, int b, float g) {
        int c = 0;
        for (int s = 24; s >= 0; s -= 8) c |= Math.round((a >>> s & 255) + ((b >>> s & 255) - (a >>> s & 255)) * g) << s;
        return c;
    }

    /** True if this game puts this display onto somebody. */
    public boolean rides(Thing t) {
        for (int[] ids : riding.values()) for (int id : ids) if (id == System.identityHashCode(t)) return true;
        return false;
    }

    /** Where the middle of a display is drawn. */
    public Vector3f middle(Thing t) {
        Seen e = all.get(t);
        Vector3f v = new Vector3f(e.shape.getTranslation());
        if (t.set.get("Billboard") == null || t.set.get("Billboard") == Display.Billboard.FIXED) {
            v.rotateX((float) Math.toRadians(e.pitch)).rotateY((float) Math.toRadians(-e.yaw));
        }
        return v.add((float) e.x, (float) e.y, (float) e.z);
    }

    /** The same as the player sees it: how far to the left, up and in front of their eyes. */
    public Vector3f seen(Thing t) {
        return middle(t).sub((float) who.x, (float) (who.y + who.eye()), (float) who.z).rotateY((float) Math.toRadians(who.yaw)).rotateX((float) Math.toRadians(-who.pitch));
    }
}
