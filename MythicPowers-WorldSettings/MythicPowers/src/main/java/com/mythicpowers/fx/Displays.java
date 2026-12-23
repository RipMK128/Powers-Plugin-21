package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * The custom effect engine. NOTHING here uses Minecraft blocks or items:
 *  - "light" is drawn with pictures out of the MythicPowers Resource Pack (2.8.0, LightFont): glows, shock waves, magic circles,
 *    explosions, lightning and every power's own sparks, in its exact colours. They are letters on text displays. Where a server
 *    doesn't send the pack, or with vfx.real-light off, it is coloured, see-through panels as before (text displays with a
 *    coloured background),
 *  - "orbs" are the power's own 3D orb out of the pack (Heads), and the things abilities are made of (2.10.0) come from there too.
 * Everything is animated smoothly by the client and is never saved to the world.
 */
public final class Displays {

    private static final float DIAMOND = 0.7854f; // 45 degrees

    /** How an orb that faces the viewer leans (like items in a menu): its top and one side show, so it looks round. */
    private static final Quaternionf TILT = new Quaternionf().rotationXYZ(0.314f, -0.454f, 0f); // 18 and -26 degrees

    /**
     * How far away the tiny, short-lived pieces (motes, sparks, sprites) are drawn: 1.0 = 64 blocks. Big shapes
     * (beams, pillars, rings) keep 2.0 = 128 blocks, so they can still be seen from far away.
     */
    private static final float SMALL_VIEW_RANGE = 1.0f;

    private final MythicPowers plugin;
    private final Set<Entity> live = new HashSet<>();
    /** What was made in this tick and stays until somebody takes it away. */
    private final List<Entity> fresh = new ArrayList<>();
    private int freshTick;

    /**
     * What a display is, for players whose game can't show displays (1.42.0, ParticleView): a panel of light (quad), a
     * round light or ring (roundOrb, roundRing), a power's orb or icon (item, orb), a rune (a text of one or two letters),
     * a label (any other text, only hidden from them), or a picture (2.8.0, LightFont) or a thing (2.10.0, Heads.Thing), which also
     * need the resource pack.
     */
    public enum Shape { PANEL, ORB, RING, ICON, RUNE, LABEL, PICTURE, THING }

    /**
     * A display's shape and colour (null = read it from the display itself).
     * @param rides the player it rides on (Aura), or null: for the server it is only somewhere near them
     * @param pic   what a picture shows (null for a spark: it is as good as a dot)
     */
    public record Look(Shape shape, Color color, Player rides, LightFont.Pic pic) {
        Look(Shape shape, Color color) {
            this(shape, color, null, null);
        }
    }

    /** Every display MythicPowers made that is still there, with its look (see ParticleView). */
    private final java.util.Map<Entity, Look> looks = new java.util.HashMap<>();

    /** When each temporary effect should disappear (server tick). One sweep per tick removes them. */
    private final java.util.Map<Entity, Integer> expiry = new java.util.HashMap<>();

    /**
     * Animation steps waiting for their tick (glides, growing, shrinking), by the server tick they run on. They all run
     * from the one task below: before, every spark started two Bukkit tasks of its own (thousands per tick in a fight).
     */
    private final java.util.TreeMap<Integer, List<Runnable>> queue = new java.util.TreeMap<>();

    public Displays(MythicPowers plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        while (!queue.isEmpty() && queue.firstKey() <= now) {
            for (Runnable step : queue.pollFirstEntry().getValue()) {
                try {
                    step.run();
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(java.util.logging.Level.WARNING, "An effect animation failed", ex);
                }
            }
        }
        sweep(now);
    }

    /** Runs one step of an effect `delay` ticks from now (at least 1). */
    private void later(int delay, Runnable step) {
        queue.computeIfAbsent(Bukkit.getCurrentTick() + Math.max(1, delay), k -> new ArrayList<>()).add(step);
    }

    private void sweep(int now) {
        if (expiry.isEmpty()) return;
        java.util.Iterator<java.util.Map.Entry<Entity, Integer>> it = expiry.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<Entity, Integer> en = it.next();
            if (en.getValue() > now) continue;
            it.remove();
            Entity e = en.getKey();
            live.remove(e);
            looks.remove(e);
            if (e.isValid()) e.remove();
        }
    }

    /** A single tiny mote of custom light (used for every point of rings, spirals, trails...). */
    public void mote(Location at, Color color, float size) {
        if (crowded()) return;
        float s = Math.max(0.05f, Math.min(0.6f, size * 0.11f));
        if (real) {
            picture(at, LightFont.of(LightFont.Spark.DOT, color), color, null, 255, free(new Quaternionf(), s * 2.4f, null), Display.Billboard.CENTER, 4, SMALL_VIEW_RANGE);
            return;
        }
        quad(at, color, 225, quadTf(roll(DIAMOND), s, s, new Vector3f()), Display.Billboard.CENTER, 4, SMALL_VIEW_RANGE);
    }

    private boolean glowEnabled() {
        return plugin.getConfig().getBoolean("vfx.glow-outlines", true);
    }

    private static ThreadLocalRandom rnd() { return ThreadLocalRandom.current(); }

    // =====================================================================================
    //                                   SPAWNING
    // =====================================================================================

    /** A flat coloured light panel. Use quadTf / barTf for the shape. */
    public TextDisplay quad(Location at, Color color, int alpha, Transformation tf, Display.Billboard billboard, int life) {
        return quad(at, color, alpha, tf, billboard, life, 2.0f);
    }

    private TextDisplay quad(Location at, Color color, int alpha, Transformation tf, Display.Billboard billboard, int life,
                             float viewRange) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        Color bg = Color.fromARGB(Math.max(0, Math.min(255, alpha)), color.getRed(), color.getGreen(), color.getBlue());
        Consumer<TextDisplay> init = d -> {
            d.text(Component.text(" "));
            d.setBillboard(billboard);
            d.setDefaultBackground(false);
            d.setBackgroundColor(bg);
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setLineWidth(200);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(viewRange);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            d.setTransformation(tf);
            // known before it is in the world: the server sends it to players as it is added (ParticleView);
            // its colour is read from the display itself (some change it while they last)
            looks.put(d, new Look(Shape.PANEL, null));
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    // ------------------------------------------------------------------ pictures (2.8.0)

    /**
     * True if effects are made of the pictures in the resource pack (LightFont): vfx.real-light is on, and the server sends a pack
     * that has them. A player whose game doesn't have the pack sees coloured dust instead (ParticleView).
     */
    public boolean real() {
        newTick();
        return real;
    }

    /** A picture of light. pic: what it shows, null for a spark. */
    private TextDisplay picture(Location at, Component text, Color color, LightFont.Pic pic, int opacity, Transformation tf,
                                Display.Billboard billboard, int life, float viewRange) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        // (never in exactly the same place as another one: see LAYER)
        if (billboard == Display.Billboard.CENTER) l.add((rnd().nextDouble() - 0.5) * 0.006, (rnd().nextDouble() - 0.5) * 0.006, (rnd().nextDouble() - 0.5) * 0.006);
        Look look = new Look(Shape.PICTURE, color, null, pic);
        Consumer<TextDisplay> init = d -> {
            // known before it is in the world (see quad)
            looks.put(d, look);
            d.text(text);
            d.setBillboard(billboard);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setTextOpacity((byte) Math.max(FADED, Math.min(255, opacity)));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(viewRange);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            d.setTransformation(tf);
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    private TextDisplay picture(Location at, LightFont.Pic pic, Color color, int opacity, Transformation tf, Display.Billboard billboard, int life) {
        return picture(at, LightFont.of(pic, color), color, pic, opacity, tf, billboard, life, 2.0f);
    }

    /**
     * A light in the place of a flat panel, with the shapes of quadTf and barTf: LIGHT, BALL, BAR, BLADE or VEIL. With flat effects it
     * is that panel. Give it more life than its animations need; it doesn't fade by itself (fade).
     */
    public TextDisplay light(Location at, LightFont.Pic pic, Color color, int alpha, Transformation tf, Display.Billboard billboard, int life) {
        if (!real()) return quad(at, color, alpha, tf, billboard, life);
        if (pic.name().startsWith("CARD_")) return picture(at, pic, color, alpha, tf, billboard, life);
        // (soft light is only as strong as a flat panel in its middle)
        int strong = Math.min(255, alpha + (255 - alpha) / 3);
        Component text = alpha >= 200 && pic == LightFont.Pic.BAR ? LightFont.of(pic, color, LightFont.Pic.BAR_CORE, lit(color, 0.6))
                : alpha >= 200 && pic == LightFont.Pic.RAY && !black(color) ? LightFont.of(pic, color, LightFont.Pic.RAY_CORE, lit(color, 0.75)) : LightFont.of(pic, color);
        return picture(at, text, color, pic, strong, tf, billboard, life, 2.0f);
    }

    /** A picture that somebody keeps (with a transformation from pictureTf), or null with flat effects. */
    public TextDisplay sign(Location at, LightFont.Pic pic, Color color, int opacity, Transformation tf, Display.Billboard billboard, int life) {
        return !real() ? null : picture(at, pic, color, opacity, tf, billboard, life);
    }

    /** The shape of a picture: w x h blocks around its place. times = how many times as tall as wide it is (WRAITH and the other figures: 2). */
    public static Transformation pictureTf(Quaternionf rot, float w, float h, int times) {
        return free(rot, w, h, times, null);
    }

    /** Another colour and strength for a panel of light, or for the picture in its place (light). */
    public void paint(TextDisplay d, int alpha, Color c) {
        if (d == null || !d.isValid()) return;
        Look look = looks.get(d);
        if (look == null || look.pic() == null) {
            d.setBackgroundColor(Color.fromARGB(Math.max(0, Math.min(255, alpha)), c.getRed(), c.getGreen(), c.getBlue()));
            return;
        }
        d.text(LightFont.of(look.pic(), c));
        d.setTextOpacity((byte) Math.max(FADED, Math.min(255, alpha)));
        looks.put(d, new Look(look.shape(), c, look.rides(), look.pic()));
    }

    /** Another picture in the place of a card's part. */
    public void redraw(TextDisplay d, LightFont.Pic pic, Color c) {
        if (d == null || !d.isValid() || !(looks.get(d) instanceof Look look) || look.pic() == null) return;
        d.text(LightFont.of(pic, c));
        looks.put(d, new Look(look.shape(), c, look.rides(), pic));
    }

    /** What is almost gone: the game doesn't draw anything fainter than a tenth, and shows 0 to 3 as if it were 255. */
    private static final int FADED = 14;

    /** Like animate, and a picture gets fainter (or stronger) on its way: from what it is to this opacity. */
    public void fade(Display d, Transformation to, int opacity, int duration, int delay) {
        later(delay, () -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(Math.max(1, duration));
            d.setTransformation(to);
            if (d instanceof TextDisplay t && looks.get(d) instanceof Look look && look.shape() == Shape.PICTURE) {
                t.setTextOpacity((byte) Math.max(FADED, Math.min(255, opacity)));
            }
        });
    }

    /** Another picture on the same display, `delay` ticks from now (a bolt that flickers, a blast that burns out). */
    private void change(TextDisplay d, Component text, int delay) {
        later(delay, () -> {
            if (d.isValid()) d.text(text);
        });
    }

    /** A colour with this much white in it: what glows is lighter in its middle. */
    public static Color lit(Color c, double white) {
        return Color.fromRGB((int) Math.round(c.getRed() + (255 - c.getRed()) * white), (int) Math.round(c.getGreen() + (255 - c.getGreen()) * white),
                (int) Math.round(c.getBlue() + (255 - c.getBlue()) * white));
    }

    /** True for a colour that is no light but the lack of it (VOID_BLACK). */
    private static boolean black(Color c) {
        return c.getRed() + c.getGreen() + c.getBlue() < 60;
    }

    /** True if the ground is right under this place: then nobody sees what lies there from below. */
    private static boolean low(Location at) {
        Location l = at.clone();
        for (int i = 0; i < 2; i++) {
            l.subtract(0, 0.6, 0);
            if (!l.getBlock().isPassable()) return true;
        }
        return false;
    }

    /** The same place right on the ground, if that is not more than two blocks further down (a circle in the sky stays there). */
    private static Location onGround(Location at) {
        Location l = at.clone();
        for (int i = 0; i < 4; i++) {
            Block b = l.getBlock();
            if (!b.isPassable()) {
                double top = b.getBoundingBox().getMaxY();
                if (top > at.getY() + 0.1) return at;
                l.setY(top + 0.06);
                // (it lies on one layer of snow, not under it)
                if (l.getBlock().getType() == Material.SNOW) l.add(0, 0.125, 0);
                return l;
            }
            l.subtract(0, i == 0 ? 0.55 : 0.5, 0);
        }
        return at;
    }

    /** Where something that comes out of the ground here stands, if that is a step higher or lower than the place itself. */
    private static Location foot(Location at) {
        Location up = at.clone().add(0, 1, 0), g = onGround(up);
        return g == up ? at : g;
    }

    /** A picture that lies flat (its middle at the place) and is seen from above, and from below too unless the ground is there. */
    private List<TextDisplay> flat(Location at, Component text, Color color, LightFont.Pic pic, int opacity, float turn, float size, float most, int life) {
        Spot spot = lay(at, most, life);
        List<TextDisplay> out = new ArrayList<>(2);
        out.add(picture(side(at, spot, false), text, color, pic, opacity, free(lying(turn), size, null), Display.Billboard.FIXED, life, 2.0f));
        if (!low(at)) out.add(picture(side(at, spot, true), text, color, pic, opacity, free(under(turn), size, null), Display.Billboard.FIXED, life, 2.0f));
        return out;
    }

    /** Moves both sides of a flat picture. */
    private void flat(List<TextDisplay> sides, float turn, float size, int opacity, int duration, int delay) {
        for (int i = 0; i < sides.size(); i++) fade(sides.get(i), free(i == 0 ? lying(turn) : under(turn), size, null), opacity, duration, delay);
    }

    private static Quaternionf lying(float turn) {
        return new Quaternionf().rotationX(-1.5708f).rotateZ(turn);
    }

    private static Quaternionf under(float turn) {
        return new Quaternionf().rotationX(1.5708f).rotateZ(-turn);
    }

    /**
     * A floating item: a power's orb or an ability's icon (Heads). Its front looks the same way as a text's (towards the
     * viewer on a billboard); frontTf leans an orb so that it looks round from the front.
     */
    public ItemDisplay item(Location at, ItemStack stack, Transformation tf, int life) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        ItemStack copy = stack.clone();
        Consumer<ItemDisplay> init = d -> {
            d.setItemStack(copy);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(tf);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1.5f);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            // known before it is in the world (see quad)
            looks.put(d, new Look(Shape.ICON, null));
        };
        ItemDisplay d = l.getWorld().spawn(l, ItemDisplay.class, init);
        track(d, life);
        return d;
    }

    /** The power's own orb, glowing in the power's colour. turned = which way it points (facing): no orb spins (2.2.1). */
    public ItemDisplay orb(Location at, Power power, float scale, int life, Quaternionf turned) {
        ItemDisplay d = item(at, Heads.of(power), orbTf(turned, scale), life);
        looks.put(d, new Look(Shape.ICON, power.theme().primary()));
        if (glowEnabled()) {
            d.setGlowing(true);
            d.setGlowColorOverride(power.theme().rawPrimary());
        }
        return d;
    }

    /**
     * One of the things abilities are made of (2.10.0). It stays until it is removed (remove, or let go: until).
     * @param color what somebody sees of it whose game can't show it: a cloud of dust in this colour
     */
    public ItemDisplay thing(Location at, Heads.Thing what, Color color, Transformation tf) {
        ItemDisplay d = item(at, Heads.of(what, color.asRGB()), tf, 0);
        looks.put(d, new Look(Shape.THING, color));
        d.setViewRange(2.0f);
        return d;
    }

    /** This display is gone in so many ticks. */
    public void until(Entity e, int ticks) {
        if (live.contains(e)) expiry.put(e, Bukkit.getCurrentTick() + Math.max(1, ticks));
    }

    public TextDisplay text(Location at, Component text, float scale, Display.Billboard billboard, int life) {
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        // one or two letters are a rune of an effect (drawn as a dot of its colour), anything longer is a label
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(text).trim();
        Look look = new Look(plain.codePointCount(0, plain.length()) <= 2 ? Shape.RUNE : Shape.LABEL, colourOf(text));
        Consumer<TextDisplay> init = d -> {
            // known before it is in the world (see quad)
            looks.put(d, look);
            d.text(text);
            d.setBillboard(billboard);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1.5f);
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(scale, scale, scale), new Quaternionf()));
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    /** The first colour in a text (its own, else its first coloured part), or white. */
    private static Color colourOf(Component text) {
        TextColor c = text.color();
        if (c != null) return Color.fromRGB(c.value());
        for (Component child : text.children()) {
            Color inner = colourOf(child);
            if (!Color.WHITE.equals(inner)) return inner;
        }
        return Color.WHITE;
    }

    /** A round glowing orb: a filled circle that always faces the viewer, centred on `at`. */
    public TextDisplay roundOrb(Location at, Color color, float scale, int opacity, int life) {
        return roundGlyph(at, "●", color, scale, opacity, life);
    }

    /** A round ring of light (an outlined circle) that always faces the viewer, centred on `at`. */
    public TextDisplay roundRing(Location at, Color color, float scale, int opacity, int life) {
        return roundGlyph(at, "◯", color, scale, opacity, life);
    }

    /** Another colour for a round orb or a round ring. */
    public void tint(TextDisplay d, Color c) {
        if (d == null || !d.isValid() || !(looks.get(d) instanceof Look look)) return;
        d.text(look.pic() != null ? round(look.pic(), c) : Component.text(look.shape() == Shape.ORB ? "●" : "◯", TextColor.color(c.asRGB())));
        looks.put(d, new Look(look.shape(), c, look.rides(), look.pic()));
    }

    /** The picture of an orb (with a light in its middle) or of a ring. */
    private static Component round(LightFont.Pic pic, Color color) {
        return pic == LightFont.Pic.ORB ? LightFont.of(pic, color, LightFont.Pic.SHINE, lit(color, 0.75)) : LightFont.of(pic, color);
    }

    private TextDisplay roundGlyph(Location at, String glyph, Color color, float scale, int opacity, int life) {
        if (real()) {
            LightFont.Pic pic = !"●".equals(glyph) ? LightFont.Pic.RING : black(color) ? LightFont.Pic.DISC : LightFont.Pic.ORB;
            return picture(at, round(pic, color), color, pic, Math.max(64, opacity), roundTf(scale), Display.Billboard.CENTER, life, 2.0f);
        }
        Location l = at.clone();
        l.setYaw(0f);
        l.setPitch(0f);
        Component c = Component.text(glyph, TextColor.color(color.asRGB()));
        byte alpha = (byte) Math.max(64, Math.min(255, opacity));
        Look look = new Look("●".equals(glyph) ? Shape.ORB : Shape.RING, color);
        Consumer<TextDisplay> init = d -> {
            // known before it is in the world (see quad)
            looks.put(d, look);
            d.text(c);
            d.setBillboard(Display.Billboard.CENTER);
            d.setDefaultBackground(false);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setSeeThrough(false);
            d.setTextOpacity(alpha);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(2.0f);
            d.setShadowRadius(0f);
            d.setPersistent(false);
            d.setTransformation(roundTf(scale));
        };
        TextDisplay d = l.getWorld().spawn(l, TextDisplay.class, init);
        track(d, life);
        return d;
    }

    private void track(Entity e, int life) {
        live.add(e);
        int now = Bukkit.getCurrentTick();
        if (life > 0) {
            expiry.put(e, now + life);
        } else {
            if (freshTick != now) fresh.clear();
            freshTick = now;
            fresh.add(e);
        }
    }

    /** This display rides on a player (Aura). */
    void rides(Display d, Player p) {
        looks.computeIfPresent(d, (k, look) -> new Look(look.shape(), look.color(), p, look.pic()));
    }

    /** The look of a display MythicPowers made, or null for any other entity. */
    public Look look(Entity e) {
        return looks.get(e);
    }

    /** Every display MythicPowers made that is still there, with its look (ParticleView reads it; don't keep it). */
    public java.util.Map<Entity, Look> looks() {
        return looks;
    }

    public void remove(Entity e) {
        if (e == null) return;
        live.remove(e);
        expiry.remove(e);
        looks.remove(e);
        if (e.isValid()) e.remove();
    }

    /** Something went wrong while an ability was making them: whatever nobody would take away anymore goes at once (2.10.1). */
    public void undo() {
        for (Entity e : new ArrayList<>(fresh)) if (!expiry.containsKey(e)) remove(e);
        fresh.clear();
    }

    public void cleanup() {
        queue.clear();
        fresh.clear();
        for (Entity e : new ArrayList<>(live)) {
            if (e.isValid()) e.remove();
        }
        live.clear();
        expiry.clear();
        looks.clear();
    }

    // =====================================================================================
    //                                  ANIMATION
    // =====================================================================================

    /** Smoothly morph a display into a new shape over `duration` ticks, starting after `delay` ticks. */
    public void animate(Display d, Transformation to, int duration, int delay) {
        later(delay, () -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(Math.max(1, duration));
            d.setTransformation(to);
        });
    }

    /**
     * The teleport duration of whatever stays with a player or a mob (2.8.1). A game shows them 2 ticks later than the server knows, because
     * it glides them to every new place in 3 steps. Something that glides just as long is always where they are; anything faster
     * runs ahead of them.
     */
    public static final int WITH_THEM = 3;

    /** Smoothly glide a display to a new position over `duration` ticks, starting after `delay` ticks. */
    public void glide(Display d, Location to, int duration, int delay) {
        d.setTeleportDuration(Math.max(1, Math.min(59, duration)));
        Location dest = to.clone();
        dest.setYaw(0f);
        dest.setPitch(0f);
        later(delay, () -> {
            if (d.isValid()) d.teleport(dest);
        });
    }

    /** Turns an orb to point the way dir goes, over `duration` ticks, starting now (see facing). */
    public void point(Display d, Power power, Vector dir, float scale, int duration) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(duration);
        d.setTransformation(orbTf(facing(power, dir), scale));
    }

    /** An orb shrinks away over `duration` ticks, starting after `delay` ticks, and doesn't turn while it does. */
    public void shrink(Display d, int duration, int delay) {
        animate(d, orbTf(d.getTransformation().getLeftRotation(), 0.01f), duration, delay);
    }

    // =====================================================================================
    //                               SHAPE TRANSFORMS
    // =====================================================================================

    /**
     * Effects often have several pictures at the very same place, one on top of the other. A graphics card can't tell which of
     * two is in front when both are exactly as far away, and flickers. So a picture is a hair further back the bigger it is: this
     * much for every block of its size, and MOST_BACK at most if it doesn't turn with the viewer. (What lies on the ground gets a
     * height of its own instead: lay.)
     */
    private static final float LAYER = 0.003f, MOST_BACK = 0.03f;

    /** How far that is for a picture w x h blocks big, away from its front. */
    private static Vector3f back(Quaternionf rot, float w, float h) {
        Vector3f front = rot.transform(new Vector3f(0f, 0f, 1f));
        float size = Math.min(w, h), far = LAYER * size;
        // (what faces the viewer isn't turned, or only like a wheel)
        if (front.z < 0.99f) far = Math.abs(front.y) > 0.98f && Math.max(w, h) < 1.5f * size ? 0f : Math.min(MOST_BACK, 2f * far);
        return front.mul(-far);
    }

    /** Something that lies on the ground, or flat in the air: how far it reaches, and until when. */
    private record Spot(org.bukkit.World world, double x, double y, double z, double reach, int until) {
        boolean meets(Location at, double other) {
            return world == at.getWorld() && Math.abs(y - at.getY()) < 0.3 && Math.hypot(x - at.getX(), z - at.getZ()) < reach + other;
        }
    }

    private final List<Spot> spots = new ArrayList<>();
    /** How far one lies above the other (far enough for a game that sees them from 60 blocks away), and the highest pile. */
    private static final double STEP = 0.002, PILE = 0.2;

    /**
     * A place for a picture that lies flat and gets so many blocks wide: as high as its effect says, but on top of everything that is
     * there already. What is new is drawn last, so nothing under it may be higher; and two magic circles in a fight would be at the
     * very same height otherwise.
     */
    private Spot lay(Location at, double size, int life) {
        int now = Bukkit.getCurrentTick();
        double reach = size * 0.45, y = at.getY();
        spots.removeIf(s -> s.until() <= now);
        List<Spot> there = new ArrayList<>();
        for (Spot s : spots) if (s.meets(at, reach)) there.add(s);
        for (Spot s : there) y = Math.max(y, s.y() + STEP);
        if (y > at.getY() + PILE) {
            // a whole fight in one place: wherever there is still room between them
            boolean room = false;
            for (y = at.getY(); !room && y < at.getY() + PILE; y += room ? 0 : STEP) {
                room = true;
                for (Spot s : there) room &= Math.abs(s.y() - y) > STEP * 0.75;
            }
        }
        Spot s = new Spot(at.getWorld(), at.getX(), y, at.getZ(), reach, now + (life > 0 ? life : 400));
        spots.add(s);
        return s;
    }

    /** Where one side of it goes: seen from below the pile is the other way around. */
    private static Location side(Location at, Spot spot, boolean below) {
        return at.clone().add(0, below ? at.getY() - spot.y() : spot.y() - at.getY(), 0);
    }

    /**
     * A w x h light panel centred on the entity (+ offset), lying in the rotated XY plane.
     * (A text display holding a single space draws a 1/8 x 1/4 block background; scale 8,4 makes it 1x1.)
     */
    public static Transformation quadTf(Quaternionf rot, float w, float h, Vector3f offset) {
        Vector3f t = new Vector3f(-0.1f * w, -0.5f * h, 0f);
        new Quaternionf(rot).transform(t);
        t.add(offset).add(back(rot, w, h));
        return new Transformation(t, new Quaternionf(rot), new Vector3f(8f * w, 4f * h, 1f), new Quaternionf());
    }

    /** A vertical bar w wide and h tall standing on the entity position (for VERTICAL billboards). */
    public static Transformation barTf(float w, float h) {
        return new Transformation(new Vector3f(-0.1f * w, 0f, 0f), new Quaternionf(),
                new Vector3f(8f * w, 4f * h, 1f), new Quaternionf());
    }

    public static Transformation orbTf(Quaternionf rot, float scale) {
        return new Transformation(new Vector3f(), new Quaternionf(rot), new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /**
     * How an ability's orb is turned to point the way dir goes, up and down too (for orb and orbTf). 2.2.1: these orbs don't
     * spin either, a flying one points where it flies. The front of every design points south by itself, like a display
     * that isn't turned; Aura.facing turns the few that are drawn from the side.
     */
    public static Quaternionf facing(Power power, Vector dir) {
        double flat = Math.hypot(dir.getX(), dir.getZ());
        return new Quaternionf()
                .rotationYXZ((float) Math.atan2(dir.getX(), dir.getZ()), (float) Math.atan2(-dir.getY(), flat), 0f)
                .mul(Aura.facing(power, 1));
    }

    /** Like orbTf for an orb that faces the viewer (a billboard, or one on a card or wheel): it leans a little (TILT). */
    public static Transformation frontTf(Quaternionf rot, float scale) {
        return new Transformation(new Vector3f(), new Quaternionf(rot), new Vector3f(scale, scale, scale), tilt());
    }

    /** The lean of an orb that faces the viewer, for a transformation of your own: its right rotation. */
    public static Quaternionf tilt() {
        return new Quaternionf(TILT);
    }

    /** Size for roundOrb / roundRing. A text display grows up from its base, so it is shifted down to stay centred. */
    public static Transformation roundTf(float scale) {
        return new Transformation(new Vector3f(0f, -rise * scale, -LAYER * scale * LightFont.BLOCK), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf());
    }

    /** How far above its place the middle of a round letter is at scale 1: Minecraft's own circles, or the pictures (newTick). */
    private static float rise = 0.11f;

    /** A free picture (LightFont), size blocks wide, turned like rot, with its middle at the offset (null: right at its place). */
    static Transformation free(Quaternionf rot, float size, Vector3f offset) {
        return free(rot, size, size, 1, offset);
    }

    /** The same w blocks wide and h blocks tall, for a picture that is `times` times as tall as it is wide. */
    static Transformation free(Quaternionf rot, float w, float h, int times, Vector3f offset) {
        Vector3f t = offset == null ? new Vector3f() : new Vector3f(offset);
        return new Transformation(t.add(back(rot, w, h)), new Quaternionf(rot),
                new Vector3f(w / LightFont.BLOCK, h / (LightFont.BLOCK * times), 1f), new Quaternionf());
    }

    /** A picture that stands on its place, w blocks wide and h blocks tall (for VERTICAL billboards). */
    private static Transformation standing(float w, float h, int times) {
        return free(new Quaternionf(), w, h, times, new Vector3f(0f, h / 2f, 0f));
    }

    private static Quaternionf roll(float angle) {
        return new Quaternionf().rotationZ(angle);
    }

    private static Vector3f randomUnit() {
        ThreadLocalRandom r = rnd();
        Vector3f v = new Vector3f((float) r.nextGaussian(), (float) r.nextGaussian(), (float) r.nextGaussian());
        if (v.lengthSquared() < 1e-4f) v.set(0, 1, 0);
        return v.normalize();
    }

    // =====================================================================================
    //                               LIGHT PRIMITIVES
    // =====================================================================================

    private int sparkTick = -1;
    private int sparksUsed = 0;
    private int voidSparksUsed = 0;
    // the limits, read from config.yml once per tick (not once per spark)
    private int sparkMax = 50;
    private int voidExtra = 25;
    private int liveMax = 800;
    private boolean real;

    /** Starts a new tick's spark count and reads the limits again (so /power reload and the menu apply at once). */
    private void newTick() {
        int now = Bukkit.getCurrentTick();
        if (now == sparkTick) return;
        sparkTick = now;
        sparksUsed = 0;
        voidSparksUsed = 0;
        // while the server is behind (vfx.auto-reduce), half or a quarter of every limit
        int shift = load();
        // 0 means "no limit" for these two, so a limit never shrinks to 0
        int sparks = plugin.getConfig().getInt("vfx.max-sparks-per-tick", 50);
        sparkMax = sparks > 0 ? Math.max(1, sparks >> shift) : 0;
        int live = plugin.getConfig().getInt("vfx.max-live-effects", 800);
        liveMax = live > 0 ? Math.max(1, live >> shift) : 0;
        // 0 here means "no extra"
        voidExtra = Math.max(0, plugin.getConfig().getInt("vfx.void-extra-sparks-per-tick", 25) >> shift);
        real = plugin.sounds() != null && plugin.sounds().pictures() && plugin.getConfig().getBoolean("vfx.real-light", true);
        rise = real ? 0f : 0.11f;
    }

    private int loadTick = Integer.MIN_VALUE / 2;
    private int lastRaise = Integer.MIN_VALUE / 2;
    private int load = 0;

    /**
     * How far behind the server is, for vfx.auto-reduce: 0 = fine, 1 = busy (a tick takes 40 ms or more on average),
     * 2 = overloaded (50 ms or more: it can't keep 20 ticks a second). While busy every effect limit is halved, while
     * overloaded quartered, and the always-on effects around players (orbs' trails, motes, sparks) pause. It eases back
     * one step at a time, at most every 5 seconds, so it doesn't flicker. Checked once a second.
     */
    public int load() {
        int now = Bukkit.getCurrentTick();
        if (now - loadTick < 20) return load;
        loadTick = now;
        int target = 0;
        if (plugin.getConfig().getBoolean("vfx.auto-reduce", true)) {
            double mspt = Bukkit.getAverageTickTime();
            target = mspt >= 50 ? 2 : mspt >= 40 ? 1 : 0;
        }
        if (target > load) {
            load = target;
            lastRaise = now;
        } else if (target < load && now - lastRaise >= 100) {
            load--;
            lastRaise = now;
        }
        Fx.load(load);
        return load;
    }

    /**
     * True while the server already shows vfx.max-live-effects short-lived effects: new motes, sparks and sprites are
     * skipped until some fade. Every one of them is an entity the server tracks and sends to every player close by,
     * so this keeps a huge fight from burying the server and the players' games.
     */
    private boolean crowded() {
        newTick();
        return liveMax > 0 && expiry.size() >= liveMax;
    }

    /**
     * How many times more of an effect a power makes at visual intensity fx. Up to 2.0 (the default for most powers)
     * that is fx itself; above it, it grows with the square root: Starfall (6) makes 3.5x, Void and Eclipse (10) 4.5x
     * instead of 10x. They still make by far the most, but one cast no longer asks for thousands.
     */
    public static double amount(double fx) {
        return fx <= 2.0 ? fx : 2.0 * Math.sqrt(fx / 2.0);
    }

    /**
     * Sparks and sprites are the effects that get multiplied by the effect intensity (Void's finale makes
     * thousands). vfx.max-sparks-per-tick caps how many the whole server makes per tick, so big fights stay smooth.
     * The bursts and shockwaves of Void and Eclipse may also use vfx.void-extra-sparks-per-tick once that is used up.
     */
    private boolean sparkBudget(boolean voidPool) {
        if (crowded()) return false;
        if (sparkMax <= 0 || sparksUsed < sparkMax) {
            sparksUsed++;
            return true;
        }
        if (!voidPool) return false;
        if (voidSparksUsed >= voidExtra) return false;
        voidSparksUsed++;
        return true;
    }

    /** True for the colours of Void and Eclipse: the two grandest powers have an extra share of sparks. */
    private static boolean grand(Theme t) {
        return t == Power.EREBUS.theme() || t == Power.UMBRA.theme();
    }

    /** A glowing spark that always faces the viewer and fades away. */
    public void sprite(Location at, Color color, int alpha, float size, int life) {
        sprite(null, at, color, alpha, size, life);
    }

    /** The same, in the shape of this power's own sparks (null: a star). */
    public void sprite(Theme t, Location at, Color color, int alpha, float size, int life) {
        if (!sparkBudget(false)) return;
        if (real) {
            LightFont.Spark kind = kind(t);
            float turn = turn(kind), s = room(at, size * 2.4f, 0.3f, 0.35f);
            TextDisplay d = picture(at, spark(kind, color, size), color, null, alpha + 25, free(roll(turn), s, null), Display.Billboard.CENTER, life + 1, SMALL_VIEW_RANGE);
            fade(d, free(roll(turn + spin(kind) * 0.8f), s * 0.55f, null), FADED, Math.max(2, life - 2), 2);
            return;
        }
        TextDisplay d = quad(at, color, alpha, quadTf(roll(DIAMOND), size, size, new Vector3f()), Display.Billboard.CENTER, life + 1,
                SMALL_VIEW_RANGE);
        animate(d, quadTf(roll(DIAMOND + 1.2f), 0.01f, 0.01f, new Vector3f()), Math.max(2, life - 2), 2);
    }

    /** A spark that flies from one point to another while shrinking. */
    public void spark(Location from, Location to, Color color, int alpha, float size, int ticks) {
        spark(null, from, to, color, alpha, size, ticks);
    }

    /** The same, in the shape of this power's own sparks (null: a star). */
    public void spark(Theme t, Location from, Location to, Color color, int alpha, float size, int ticks) {
        spark(false, t, from, to, color, alpha, size, ticks, 0f);
    }

    /** @param fall how far it sinks on its way, in blocks (only a picture does) */
    private void spark(boolean voidPool, Theme t, Location from, Location to, Color color, int alpha, float size, int ticks, float fall) {
        if (!sparkBudget(voidPool)) return;
        if (real) {
            LightFont.Spark kind = kind(t);
            float turn = turn(kind), s = room(from, size * 2.2f, 0.3f, 0.35f);
            TextDisplay d = picture(from, spark(kind, color, size), color, null, alpha + 25, free(roll(turn), s, null), Display.Billboard.CENTER, ticks + 3, SMALL_VIEW_RANGE);
            glide(d, to, ticks, 1);
            // the first part of the way it is as bright as it gets; then it sinks, turns and burns out
            int first = Math.max(2, Math.round(ticks * 0.35f));
            fade(d, free(roll(turn + spin(kind)), s * 0.4f, new Vector3f(0f, -fall, 0f)), FADED, Math.max(2, ticks - first + 1), first);
            return;
        }
        TextDisplay d = quad(from, color, alpha, quadTf(roll(DIAMOND), size, size, new Vector3f()), Display.Billboard.CENTER, ticks + 3,
                SMALL_VIEW_RANGE);
        glide(d, to, ticks, 1);
        animate(d, quadTf(roll(DIAMOND + 1.5f), 0.01f, 0.01f, new Vector3f()), ticks, 2);
    }

    /** Nothing that starts right before somebody's eyes is so big that they can't see anything else: how big it may be there. */
    private static float room(Location at, float size, float least, float more) {
        if (size <= least) return size;
        double nearest = 9;
        for (Player p : at.getWorld().getPlayers()) nearest = Math.min(nearest, p.getEyeLocation().distanceSquared(at));
        return Math.min(size, least + more * (float) Math.sqrt(nearest));
    }

    /** Which picture the next spark of a power gets: mostly its own, and a glowing dot in between. */
    private static LightFont.Spark kind(Theme t) {
        return rnd().nextInt(3) == 0 ? LightFont.Spark.DOT : LightFont.spark(t);
    }

    /** How a spark leans at first. Some have a top and a bottom. */
    private static float turn(LightFont.Spark kind) {
        return upright(kind) ? rnd().nextFloat() * 0.7f - 0.35f : rnd().nextFloat() * 6.28f;
    }

    /** How far it turns while it is there. */
    private static float spin(LightFont.Spark kind) {
        return (rnd().nextFloat() - 0.5f) * (upright(kind) ? 0.6f : 4.5f);
    }

    private static boolean upright(LightFont.Spark kind) {
        return switch (kind) {
            case FLAME, DROP, SKULL, BUBBLE, NOTE, MOON, RUNE, PIXEL -> true;
            default -> false;
        };
    }

    /** A spark's picture: light around it, and a big one is lighter in its middle. */
    private static Component spark(LightFont.Spark kind, Color color, float size) {
        if (kind == LightFont.Spark.DOT || black(color)) return LightFont.of(kind, color);
        return size < 0.15f ? LightFont.of(kind, lit(color, 0.25)) : LightFont.of(LightFont.Pic.GLOW, color, kind, lit(color, 0.45));
    }

    /** Sparks exploding outward in every direction. */
    public void burst(Location center, Theme t, int count, double distance, int life) {
        boolean v = grand(t);
        if (real() && count >= 10 && !crowded()) {
            // what was hit bursts first
            float s = room(center, (float) Math.min(6, distance * 1.3), 0.5f, 0.6f);
            float turn = rnd().nextFloat() * 6.28f;
            TextDisplay d = picture(center, LightFont.of(LightFont.Pic.GLOW, t.primary(), LightFont.Pic.SPLASH, lit(t.accent(), 0.5)), t.accent(), LightFont.Pic.SPLASH, 255,
                    free(roll(turn), s * 0.35f, null), Display.Billboard.CENTER, 9, 2.0f);
            fade(d, free(roll(turn + 0.3f), s, null), 200, 3, 1);
            fade(d, free(roll(turn + 0.4f), s * 1.15f, null), FADED, 4, 4);
        }
        for (int i = 0; i < count; i++) {
            Vector3f dir = randomUnit().mul((float) (distance * (0.6 + rnd().nextDouble() * 0.6)));
            Location to = center.clone().add(dir.x, dir.y, dir.z);
            Color c = i % 3 == 0 ? t.accent() : (i % 3 == 1 ? t.primary() : t.secondary());
            spark(v, t, center, to, c, 230, 0.16f + rnd().nextFloat() * 0.16f, life, (float) Math.min(1.2, distance * 0.25));
        }
    }

    /** A shock wave racing outward (or inward if r1 < r0), with sparks in front of it. */
    public void shockwave(Location center, Theme t, double r0, double r1, int count, int ticks, float size) {
        boolean v = grand(t);
        if (real()) {
            wave(center, t, r0, r1, ticks);
            count = Math.max(4, count * 3 / 5);
        }
        double phase = rnd().nextDouble(Math.PI * 2);
        for (int i = 0; i < count; i++) {
            double a = phase + i * Math.PI * 2 / count;
            double cx = Math.cos(a), cz = Math.sin(a);
            Location from = center.clone().add(cx * r0, 0, cz * r0);
            Location to = center.clone().add(cx * r1, 0.15, cz * r1);
            spark(v, t, from, to, i % 2 == 0 ? t.primary() : t.accent(), 235, size, ticks, 0f);
        }
    }

    // ------------------------------------------------------------------ whole shapes, one picture each (Fx, pictures only)

    /** Turns a picture so that its front looks this way, and by an angle around that. */
    private static Quaternionf towards(Vector normal, float turn) {
        Vector3f n = new Vector3f((float) normal.getX(), (float) normal.getY(), (float) normal.getZ());
        if (n.lengthSquared() < 1e-6f) n.set(0, 1, 0);
        return new Quaternionf().rotationTo(new Vector3f(0f, 0f, 1f), n.normalize()).rotateZ(turn);
    }

    /**
     * A ring or a star that goes on. Fx draws most of them again every few ticks, turned a little further. A new picture every time
     * would lie in the same place as the one before it, so the one that is there turns on instead: smoother, and one thing less.
     */
    private static final class Going {
        final LightFont.Pic pic;
        final Color color;
        final Vector normal;
        final List<TextDisplay> sides = new ArrayList<>(2);
        Location at;
        float size;
        int last;
        /** Its place, if it lies flat (lay). */
        Spot spot;

        Going(LightFont.Pic pic, Color color, Vector normal) {
            this.pic = pic;
            this.color = color;
            this.normal = normal;
        }

        /** How it stands, seen from one side or the other. */
        Transformation shape(int side, float turn) {
            return free(side == 0 ? towards(normal, turn) : towards(normal.clone().multiply(-1), -turn), size, null);
        }
    }

    private final List<Going> going = new ArrayList<>();
    /** So many ticks later at the latest the same ring is drawn again. */
    private static final int AGAIN = 6;

    /** The same ring as it was drawn a moment ago: the closest one like it. (One that was drawn in this tick is another one.) */
    private Going going(LightFont.Pic pic, Color c, Vector normal, Location at, float size, int now) {
        Going best = null;
        double least = 1;
        for (java.util.Iterator<Going> it = going.iterator(); it.hasNext(); ) {
            Going g = it.next();
            if (now - g.last > AGAIN || !g.sides.get(0).isValid()) {
                it.remove();
                continue;
            }
            if (g.last == now || g.pic != pic || !g.color.equals(c) || g.at.getWorld() != at.getWorld() || g.normal.dot(normal) < 0.8) continue;
            double other = g.at.distanceSquared(at) + 2 * Math.abs(g.size - size) / Math.max(g.size, size);
            if (other < least) {
                least = other;
                best = g;
            }
        }
        return best;
    }

    /** A picture that stands or lies across this direction, seen from both sides; it fades unless it is drawn again (going). */
    private void across(Location at, Vector normal, LightFont.Pic pic, Color c, int opacity, float turn, float size, int life) {
        Vector n = normal.lengthSquared() < 1e-6 ? new Vector(0, 1, 0) : normal.clone().normalize();
        int now = Bukkit.getCurrentTick(), stays = 2;
        Going g = going(pic, c, n, at, size, now);
        if (g == null) {
            if (crowded()) return;
            g = new Going(pic, c, n);
            g.size = size;
            boolean lies = Math.abs(n.getY()) > 0.98;
            // (many of them grow)
            if (lies) g.spot = lay(at, Math.max(size, 8), life + AGAIN);
            for (int side = 0; side < 2 && (side == 0 || !lies || !low(at)); side++) {
                g.sides.add(picture(lies ? side(at, g.spot, side == 1) : at, pic, c, opacity, g.shape(side, turn), Display.Billboard.FIXED, life + AGAIN));
            }
            going.add(g);
        } else {
            // it gets there just when it is drawn the next time
            int gap = Math.max(1, now - g.last);
            stays = gap + 1;
            Vector way = at.toVector().subtract(g.at.toVector());
            g.size = size;
            if (g.spot != null) {
                // it keeps its height in the pile
                spots.remove(g.spot);
                spots.add(g.spot = new Spot(at.getWorld(), at.getX(), g.spot.y() + way.getY(), at.getZ(), Math.max(size, 8) * 0.45, now + stays + life + AGAIN));
            }
            for (int side = 0; side < g.sides.size(); side++) {
                TextDisplay d = g.sides.get(side);
                if (!d.isValid()) continue;
                if (way.lengthSquared() > 1e-6) glide(d, d.getLocation().add(way), gap, 1);
                fade(d, g.shape(side, turn), opacity, gap, 1);
                expiry.put(d, now + stays + life + AGAIN);
            }
        }
        g.at = at.clone();
        g.last = now;
        Going it = g;
        later(stays, () -> {
            if (it.last != now) return;
            for (int side = 0; side < it.sides.size(); side++) if (it.sides.get(side).isValid()) fade(it.sides.get(side), it.shape(side, turn), FADED, Math.max(1, life - 2), 1);
        });
    }

    void ring(Location center, Vector normal, double r, boolean arcs, double phase, Color c, float size) {
        across(center, normal, arcs ? LightFont.Pic.ARCS : LightFont.Pic.RING, c, size >= 1f ? 245 : 200, (float) phase, (float) r * 2.2f, 5);
    }

    void star(Location center, Vector normal, double r, int points, double rotation, Color c) {
        // (a magic circle has a sign of its own: a star on top of it would only blur that)
        int now = Bukkit.getCurrentTick();
        if (Math.abs(normal.getY()) > 0.9 * normal.length()) {
            for (Circle s : circles) if (s.until() > now && s.at().getWorld() == center.getWorld() && s.at().distanceSquared(center) < 1.5) return;
        }
        across(center, normal, points <= 5 ? LightFont.Pic.STAR5 : LightFont.Pic.STAR7, c, 235, (float) rotation, (float) r * 2.15f, 6);
    }

    void shell(Location center, double r, Color c, float size) {
        if (crowded()) return;
        TextDisplay d = picture(center, LightFont.Pic.SHELL, c, size >= 1.2f ? 235 : 190, free(new Quaternionf(), (float) r * 1.9f, null), Display.Billboard.CENTER, 7);
        fade(d, free(new Quaternionf(), (float) r * 2.2f, null), FADED, 5, 1);
    }

    /** A thin line of light. */
    void ray(Location from, Vector dir, double length, Color c, float size) {
        beam(from, dir, length, c, 205, Math.max(0.06f, Math.min(0.3f, size * 0.1f)), 6);
    }

    /** Lightning from one point to another. */
    void lightning(Location from, Location to, Color c, float size, double jag) {
        if (crowded()) return;
        Vector way = to.toVector().subtract(from.toVector());
        float len = (float) way.length();
        if (len < 0.05f) return;
        Vector3f d = new Vector3f((float) way.getX(), (float) way.getY(), (float) way.getZ()).div(len);
        Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0f, 1f, 0f), d);
        Vector3f mid = new Vector3f(d).mul(len / 2f);
        float w = Math.max(0.35f, Math.min((float) jag * 3.6f, len * 0.4f)) * Math.max(0.8f, Math.min(1.3f, size));
        int k = rnd().nextInt(4), next = (k + 1 + rnd().nextInt(3)) % 4;
        Color heart = lit(c, 0.75);
        for (int i = 0; i < 4; i++) {
            Quaternionf q = new Quaternionf(base).rotateY(i * 1.5708f);
            TextDisplay p = picture(from, LightFont.of(LightFont.Pic.BOLT, k, c, LightFont.Pic.BOLT_CORE, k, heart), c, LightFont.Pic.BOLT, 255, free(q, w, len, 4, mid), Display.Billboard.FIXED, 8, 2.0f);
            change(p, LightFont.of(LightFont.Pic.BOLT, next, c, LightFont.Pic.BOLT_CORE, next, heart), 3);
            fade(p, free(q, w * 0.9f, len, 4, mid), FADED, 4, 4);
        }
    }

    /** Two rings that run outward over the ground, one behind the other. */
    void rings(Location center, double r, int ticks, Color a, Color b) {
        if (crowded()) return;
        wave(center, a, 0.3, r, ticks);
        float turn = rnd().nextFloat() * 6.28f, s = (float) r * 2.2f;
        List<TextDisplay> d = flat(center.clone().add(0, 0.08, 0), LightFont.of(LightFont.Pic.ARCS, b), b, LightFont.Pic.ARCS, 220, turn, 0.4f, s, ticks + 4);
        flat(d, turn + 1.6f, s * 0.86f, FADED, ticks + 1, 2);
    }

    private void wave(Location center, Theme t, double r0, double r1, int ticks) {
        wave(center, t.primary(), r0, r1, ticks);
    }

    /** A flat ring of light that grows from r0 to r1 and fades on the way, or falls in from r0 to r1 and gets brighter (pictures only). */
    private void wave(Location center, Color c, double r0, double r1, int ticks) {
        if (crowded()) return;
        boolean out = r1 >= r0;
        // (the ring in the picture is nine tenths as wide as the picture)
        float a = (float) Math.max(0.05, r0) * 2.2f, b = (float) Math.max(0.05, r1) * 2.2f, turn = rnd().nextFloat() * 6.28f;
        LightFont.Pic pic = out ? LightFont.Pic.WAVE : LightFont.Pic.WHIRL;
        List<TextDisplay> d = flat(center, LightFont.of(pic, out ? lit(c, 0.2) : c), c, pic, out ? 235 : 60, turn, a, Math.max(a, b), ticks + 3);
        if (out) {
            // fast at first, then it slows down
            int first = Math.max(1, ticks * 2 / 5);
            flat(d, turn + 0.2f, a + (b - a) * 0.62f, 190, first, 1);
            flat(d, turn + 0.4f, b, FADED, Math.max(2, ticks - first), 1 + first);
        } else {
            flat(d, turn - 1.4f, a + (b - a) * 0.45f, 255, Math.max(1, ticks / 2), 1);
            flat(d, turn - 3f, b, 140, Math.max(1, ticks - ticks / 2), 1 + Math.max(1, ticks / 2));
        }
    }

    /** The colour of nothing: the black at the heart of Void's black holes. */
    public static final Color VOID_BLACK = Color.fromRGB(0x050008);

    /**
     * Void's signature: a small black hole tears open at a point, ringed in violet light, swallows a ring of sparks
     * and snaps shut again. size = roughly how wide it opens, in blocks; life = ticks it stays open.
     */
    public void voidHole(Location at, Theme t, float size, int life) {
        if (crowded()) return;
        int open = Math.max(2, Math.min(6, life / 3));
        int close = Math.max(2, life - 4);
        if (real) {
            // light turns around it and falls in; in its middle there is nothing at all
            float w = Math.max(0.2f, size) * 2.3f;
            TextDisplay whirl = picture(at, LightFont.Pic.WHIRL, t.primary(), 255, free(roll(0f), w * 0.1f, null), Display.Billboard.CENTER, life + 2);
            TextDisplay edge = picture(at, LightFont.of(LightFont.Pic.HALO, t.accent(), LightFont.Pic.ARCS, lit(t.accent(), 0.5)), t.accent(), LightFont.Pic.HALO, 255,
                    free(roll(0f), w * 0.1f, null), Display.Billboard.CENTER, life + 2, 2.0f);
            TextDisplay hole = picture(at, LightFont.Pic.DISC, VOID_BLACK, 255, free(roll(0f), w * 0.05f, null), Display.Billboard.CENTER, life + 2);
            int stay = Math.max(1, close - open - 1);
            fade(whirl, free(roll(1.2f), w * 1.25f, null), 255, open, 1);
            fade(edge, free(roll(-1f), w * 0.72f, null), 230, open, 1);
            fade(hole, free(roll(0f), w * 0.42f, null), 255, open, 1);
            fade(whirl, free(roll(1.2f + Math.min(2.6f, stay * 0.16f)), w * 1.1f, null), 255, stay, 1 + open);
            fade(edge, free(roll(-1f - Math.min(2.6f, stay * 0.2f)), w * 0.76f, null), 230, stay, 1 + open);
            fade(whirl, free(roll(4.6f), w * 0.02f, null), 255, 4, close);
            fade(edge, free(roll(-3.8f), w * 0.02f, null), 255, 4, close);
            fade(hole, free(roll(0f), w * 0.02f, null), 255, 3, close);
            shockwave(at, t, Math.max(1.2, size * 2.2), 0.05, Math.max(8, (int) (size * 10)), Math.max(3, life - 3), 0.16f);
            return;
        }
        // a round glyph at scale 1 is about 0.2 blocks wide
        float s = Math.max(0.2f, size) * 5f;
        TextDisplay disc = roundOrb(at, VOID_BLACK, 0.1f, 255, life + 2);
        TextDisplay rim = roundRing(at, t.primary(), 0.1f, 255, life + 2);
        TextDisplay glow = roundRing(at, t.accent(), 0.1f, 150, life + 2);
        animate(disc, roundTf(s), open, 1);
        animate(rim, roundTf(s * 0.78f), open, 1);
        animate(glow, roundTf(s * 0.95f), open + 2, 1);
        animate(disc, roundTf(0.01f), 4, close);
        animate(rim, roundTf(0.01f), 4, close);
        animate(glow, roundTf(0.01f), 4, close);
        // light from all around falls into it
        shockwave(at, t, Math.max(1.2, size * 2.2), 0.05, Math.max(8, (int) (size * 10)), Math.max(3, life - 3), 0.16f);
    }

    /**
     * A laser: four light panels around the beam's axis (so it is visible from every side)
     * that collapse to nothing.
     */
    public void beam(Location from, Vector dir, double length, Color color, int alpha, float width, int life) {
        if (crowded()) return;
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-6f) return;
        d.normalize();
        float len = (float) Math.max(0.1, length);
        Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d);
        Vector3f mid = new Vector3f(d).mul(len / 2f);
        if (real) {
            // soft at its edges and white hot in the middle; it stays a moment, then it gets thin and goes out
            Component text = black(color) ? LightFont.of(LightFont.Pic.BEAM, color) : LightFont.of(LightFont.Pic.BEAM, color, LightFont.Pic.BEAM_CORE, lit(color, alpha >= 200 ? 0.85 : 0.35));
            float w = width * 1.9f;
            for (int i = 0; i < 4; i++) {
                Quaternionf q = new Quaternionf(base).rotateY(i * 1.5708f);
                TextDisplay p = picture(from, text, color, LightFont.Pic.BEAM, alpha + 20, free(q, w, len, 4, mid), Display.Billboard.FIXED, life + 1, 2.0f);
                fade(p, free(q, w * 0.25f, len, 4, mid), FADED, Math.max(2, life - 3), 3);
            }
            return;
        }
        for (int i = 0; i < 4; i++) {
            Quaternionf q = new Quaternionf(base).rotateY(i * 1.5708f);
            TextDisplay p = quad(from, color, alpha, quadTf(q, width, len, mid), Display.Billboard.FIXED, life + 1);
            animate(p, quadTf(q, 0.005f, len, mid), Math.max(2, life - 2), 2);
        }
    }

    /** A pillar of light that rises out of the ground, holds, then thins away (null if the server is crowded). */
    public TextDisplay pillar(Location base, Color color, int alpha, float width, float height, int grow, int life) {
        if (crowded()) return null;
        if (real) {
            Component text = black(color) ? LightFont.of(LightFont.Pic.PILLAR, color) : LightFont.of(LightFont.Pic.PILLAR, color, LightFont.Pic.PILLAR_CORE, lit(color, alpha >= 200 ? 0.85 : 0.4));
            float w = width * 2.2f, h = height * 1.1f;
            int up = Math.max(1, grow), last = Math.max(3, life / 2);
            TextDisplay p = picture(base, text, color, LightFont.Pic.PILLAR, alpha + 40, standing(w * 1.4f, 0.05f, 4), Display.Billboard.VERTICAL, life + 1, 2.0f);
            fade(p, standing(w, h, 4), alpha + 40, up, 1);
            fade(p, standing(w * 0.3f, h * 1.12f, 4), FADED, last, Math.max(1 + up, life - last));
            return p;
        }
        TextDisplay p = quad(base, color, alpha, barTf(width, 0.02f), Display.Billboard.VERTICAL, life + 1);
        animate(p, barTf(width, height), Math.max(1, grow), 1);
        animate(p, barTf(0.005f, height), Math.max(2, life / 3), Math.max(2, life - life / 3));
        return p;
    }

    /** A bolt of light slamming down from the sky onto a point. */
    public void strike(Location ground, Color outer, Color inner, float width, double height, int life) {
        if (crowded()) return;
        float h = (float) height;
        if (real) {
            // lightning: it flickers once, and where it hits it is blinding for a moment
            Color heart = black(inner) ? inner : lit(inner, 0.7);
            int k = rnd().nextInt(4), next = (k + 1 + rnd().nextInt(3)) % 4;
            float w = Math.max(width * 3f, Math.min(5f, h * 0.25f));
            TextDisplay bolt = picture(ground, LightFont.of(LightFont.Pic.BOLT, k, outer, LightFont.Pic.BOLT_CORE, k, heart), outer, LightFont.Pic.BOLT, 255, standing(w, h, 4), Display.Billboard.VERTICAL, life + 1, 2.0f);
            if (life >= 6) change(bolt, LightFont.of(LightFont.Pic.BOLT, next, outer, LightFont.Pic.BOLT_CORE, next, heart), 3);
            fade(bolt, standing(w, h, 4), FADED, Math.max(2, life - 3), 4);
            Location hit = ground.clone().add(0, 0.25, 0);
            float turn = rnd().nextFloat() * 6.28f, s = Math.max(1.2f, width * 4f);
            TextDisplay flash = picture(hit, LightFont.of(LightFont.Pic.GLOW, black(outer) ? inner : outer, LightFont.Pic.FLARE, heart), inner, LightFont.Pic.FLARE, 255,
                    free(roll(turn), s, null), Display.Billboard.CENTER, life + 1, 2.0f);
            fade(flash, free(roll(turn + 0.3f), s * 0.5f, null), FADED, Math.max(2, life - 2), 2);
            return;
        }
        TextDisplay a = quad(ground, outer, 120, barTf(width * 2.2f, h), Display.Billboard.VERTICAL, life + 1);
        TextDisplay b = quad(ground, inner, 245, barTf(width, h), Display.Billboard.VERTICAL, life + 1);
        animate(a, barTf(0.005f, h), Math.max(2, life - 1), 1);
        animate(b, barTf(0.005f, h), Math.max(2, life - 1), 2);
    }

    /** A see-through glowing silhouette of a person (afterimages, rewinds). */
    public void ghost(Location feet, Color color, int life) {
        if (crowded()) return;
        if (real) {
            TextDisplay d = picture(feet, LightFont.Pic.PERSON_SHAPE, color, 215, person(1f, 0f), Display.Billboard.VERTICAL, life + 1);
            fade(d, person(1.12f, 0.25f), FADED, Math.max(2, life - 2), 2);
            return;
        }
        Location body = feet.clone();
        Location head = feet.clone().add(0, 1.45, 0);
        TextDisplay b = quad(body, color, 110, barTf(0.62f, 1.4f), Display.Billboard.VERTICAL, life + 1);
        TextDisplay h = quad(head, color, 140, barTf(0.46f, 0.46f), Display.Billboard.VERTICAL, life + 1);
        animate(b, barTf(0.01f, 1.4f), Math.max(2, life - 2), 2);
        animate(h, barTf(0.01f, 0.46f), Math.max(2, life - 2), 2);
    }

    /** A PERSON's picture standing on its place, this many times as wide and this far up. */
    private static Transformation person(float wide, float up) {
        return free(new Quaternionf(), LightFont.PERSON / 2f * wide, LightFont.PERSON, 2, new Vector3f(0f, LightFont.PERSON / 2f - LightFont.PERSON_FEET + up, 0f));
    }

    /** A double of somebody, made of light: it stands there until it is taken away (pictures only, else null). */
    public TextDisplay person(Location feet, Color color, int life) {
        return !real() ? null : picture(feet, LightFont.Pic.PERSON_SHAPE, color, 245, person(1f, 0f), Display.Billboard.VERTICAL, life);
    }

    /**
     * Something that shoots up out of the ground, stands there and is gone again: SPIKES, HAND or CROWN (pictures only, else null).
     * @param come after how many ticks it starts
     */
    public TextDisplay rise(Location ground, LightFont.Pic pic, Color color, float wide, float tall, int come, int life) {
        if (!real() || crowded()) return null;
        TextDisplay d = picture(ground, LightFont.of(pic, color), color, pic, 255, standing(wide * 0.5f, 0.02f, 2), Display.Billboard.VERTICAL, life + 1, 2.0f);
        if (pic == LightFont.Pic.CROWN) {
            Component[] fire = {LightFont.of(pic, 0, color), LightFont.of(pic, 1, color)};
            for (int k = 3; k < life - 3; k += 3) change(d, fire[k / 3 % 2], k);
        }
        fade(d, standing(wide * 1.05f, tall * 1.12f, 2), 255, 3, Math.max(1, come));
        fade(d, standing(wide, tall, 2), 255, 3, come + 4);
        int go = Math.min(7, Math.max(2, life / 4));
        fade(d, standing(wide * 0.8f, tall * 0.25f, 2), FADED, go, life - go);
        return d;
    }

    /** Space tears open for a moment, like a wound in the air, and closes again (pictures only). */
    public void rift(Location middle, Theme t, float tall, int life) {
        if (!real() || crowded()) return;
        TextDisplay d = picture(middle, LightFont.of(LightFont.Pic.GLOW, t.primary(), LightFont.Pic.RIFT, lit(t.accent(), 0.35)), t.accent(), LightFont.Pic.RIFT, 255,
                free(new Quaternionf(), tall * 0.06f, tall * 0.7f, 1, null), Display.Billboard.VERTICAL, life + 1, 2.0f);
        fade(d, free(new Quaternionf(), tall * 1.15f, tall, 1, null), 255, 3, 1);
        fade(d, free(new Quaternionf(), tall * 0.9f, tall * 1.03f, 1, null), 255, Math.max(1, life - 9), 4);
        fade(d, free(new Quaternionf(), tall * 0.03f, tall * 0.9f, 1, null), 200, 4, Math.max(5, life - 4));
    }

    /** Claws tear through the air in front of whoever looks (pictures only). */
    public void claws(Location at, Theme t, float tall) {
        if (!real() || crowded()) return;
        float lean = (rnd().nextBoolean() ? 1 : -1) * (0.45f + rnd().nextFloat() * 0.3f);
        Vector3f front = new Vector3f(0f, 0f, 0.5f);
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.CLAWS, 0, t.primary(), LightFont.Pic.CLAWS, 0, lit(t.accent(), 0.4)), t.accent(), LightFont.Pic.CLAWS, 255,
                free(roll(lean), tall * 0.5f, tall * 0.15f, 2, new Vector3f(front).add(0f, tall * 0.35f, 0f)), Display.Billboard.CENTER, 13, 2.0f);
        fade(d, free(roll(lean), tall * 0.55f, tall, 2, front), 255, 3, 1);
        fade(d, free(roll(lean), tall * 0.62f, tall * 1.08f, 2, front), FADED, 7, 5);
    }

    /** The ground breaks open and glows for a moment (pictures only). In the air there is nothing that could. */
    public void cracks(Location ground, Theme t, float size, int life) {
        if (!real() || crowded() || !low(ground)) return;
        Location at = onGround(ground);
        float turn = rnd().nextFloat() * 6.28f;
        Quaternionf q = lying(turn);
        // (what is wet splashes over it instead: blood, water, slime)
        boolean wet = LightFont.spark(t) == LightFont.Spark.DROP;
        TextDisplay d = picture(side(at, lay(at, size, life), false), wet ? LightFont.Pic.SPLAT : LightFont.Pic.CRACKS, wet ? t.primary() : lit(t.accent(), 0.2), 255, free(q, size * 0.5f, null), Display.Billboard.FIXED, life + 1);
        fade(d, free(q, size, null), 255, 2, 1);
        fade(d, free(q, size, null), FADED, Math.max(2, life - 8), 8);
    }

    /**
     * A ring that bursts out of a place, facing whoever looks, from one size to another (as in roundTf), in `ticks` ticks.
     * @param opacity how strong it starts; a picture fades on its way, a round letter stays until its life is over
     */
    public void pulse(Location at, Color color, float from, float to, int opacity, int ticks, int delay, int life) {
        if (real()) {
            if (crowded()) return;
            float turn = rnd().nextFloat() * 6.28f, a = from * LightFont.BLOCK, b = to * LightFont.BLOCK;
            TextDisplay d = picture(at, LightFont.Pic.WAVE, color, opacity, free(roll(turn), a, null), Display.Billboard.CENTER, delay + ticks + 2);
            // fast at first, then it slows down and is gone
            int first = Math.max(1, ticks * 2 / 5);
            fade(d, free(roll(turn), a + (b - a) * 0.6f, null), opacity * 3 / 4, first, delay);
            fade(d, free(roll(turn), b, null), FADED, Math.max(2, ticks - first), delay + first);
            return;
        }
        TextDisplay ring = roundRing(at, color, from, opacity, life);
        animate(ring, roundTf(to), ticks, delay);
    }

    // ------------------------------------------------------------------ bigger shapes that move (pictures only)

    /** Pictures that somebody keeps and lets go themselves are gone after this many ticks at the latest. */
    private static final int KEPT = 600;

    /** A picture whose top points along `ahead`, seen from the side `front` looks to. */
    private static Quaternionf along(Vector3f ahead, Vector3f front) {
        Vector3f y = new Vector3f(ahead).normalize(), x = new Vector3f(y).cross(front);
        if (x.lengthSquared() < 1e-6f) x.set(1, 0, 0);
        x.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }

    private static Vector3f joml(Vector v) {
        return new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ());
    }

    /**
     * The edge of a blade that flies along `dir`: whoever makes it moves it (with a teleport duration of 1) and lets it go (over).
     * Its middle is higher than its ends, so it is an arch from in front and from behind.
     * @param lean how far it leans to its side
     */
    public List<TextDisplay> crescent(Location at, Vector dir, Theme t, float wide, float lean) {
        List<TextDisplay> out = new ArrayList<>();
        if (!real() || crowded()) return out;
        Vector3f way = joml(dir).normalize(), right = new Vector3f(way).cross(0, 1, 0).normalize();
        Vector3f d = new Vector3f(way).rotateAxis(0.62f, right.x, right.y, right.z).rotateAxis(lean, way.x, way.y, way.z);
        Vector3f up = new Vector3f(0, 1, 0).rotateAxis(0.62f, right.x, right.y, right.z).rotateAxis(lean, way.x, way.y, way.z);
        for (int i = 0; i < 4; i++) {
            // a wide one in the power's colour, and a smaller, lighter one a little ahead of it; each is seen from both sides
            boolean inner = i >= 2;
            Quaternionf q = along(d, i % 2 == 0 ? up : new Vector3f(up).negate());
            float w = wide * (inner ? 0.72f : 1f);
            Color c = inner ? lit(t.accent(), 0.6) : t.primary();
            Vector3f on = new Vector3f(d).mul(inner ? wide * 0.06f : 0f);
            TextDisplay p = picture(at, LightFont.Pic.CUT, c, 255, free(q, w * 0.35f, on), Display.Billboard.FIXED, KEPT);
            p.setTeleportDuration(1);
            fade(p, free(q, w, on), 255, 3, 1);
            out.add(p);
        }
        return out;
    }

    /** Lets pictures go that somebody kept: they fade where they are, and are gone. */
    public void over(List<? extends Display> pictures, int ticks) {
        for (Display d : pictures) {
            if (d == null || !d.isValid()) continue;
            fade(d, d.getTransformation(), FADED, ticks, 1);
            expiry.put(d, Bukkit.getCurrentTick() + ticks + 2);
        }
    }

    /** Pictures that somebody keeps fall into their middle, and are gone. */
    public void collapse(List<? extends Display> pictures, int ticks) {
        for (Display d : pictures) {
            if (d == null || !d.isValid()) continue;
            Transformation tf = d.getTransformation();
            fade(d, new Transformation(new Vector3f(), tf.getLeftRotation(), new Vector3f(0.01f, 0.01f, 1f), tf.getRightRotation()), 255, ticks, 1);
            expiry.put(d, Bukkit.getCurrentTick() + ticks + 2);
        }
    }

    /** A blade that whirls around itself, lying flat. Whoever makes it moves it, turns it (turn) and lets it go (over). */
    public List<TextDisplay> saw(Location at, Theme t, float size) {
        List<TextDisplay> out = new ArrayList<>();
        if (!real() || crowded()) return out;
        for (int side = 0; side < 2; side++) {
            TextDisplay d = picture(at, LightFont.Pic.SAW, side == 0 ? lit(t.primary(), 0.3) : lit(t.accent(), 0.2), 255, free(leaning(side == 0, 0f), size * 0.4f, null), Display.Billboard.FIXED, KEPT);
            d.setTeleportDuration(1);
            out.add(d);
        }
        return out;
    }

    /** A saw lies almost flat, but leans a little so that it can be seen from its side too. */
    private static Quaternionf leaning(boolean above, float turn) {
        return new Quaternionf().rotationXYZ(0.3f, 0f, 0.22f).mul(above ? lying(turn) : under(turn));
    }

    /** Turns a saw to this angle, over this many ticks (at most 2.5 radians more than before). */
    public void turn(List<TextDisplay> saw, float turn, float size, int ticks) {
        for (int i = 0; i < saw.size(); i++) fade(saw.get(i), free(leaning(i == 0, turn), size, null), 255, ticks, 1);
    }

    /**
     * Light that turns around a place and falls into it: an accretion disc lying flat, another one that faces whoever looks, and a
     * ring. It turns for `life` ticks; whoever makes it lets it go (collapse).
     */
    public List<TextDisplay> vortex(Location at, Theme t, float size, int life) {
        List<TextDisplay> out = new ArrayList<>();
        if (!real() || crowded()) return out;
        List<TextDisplay> disc = flat(at, LightFont.of(LightFont.Pic.WHIRL, lit(t.primary(), 0.15)), t.primary(), LightFont.Pic.WHIRL, 175, 0f, size * 0.2f, size * 1.8f, life + 20);
        TextDisplay ball = picture(at, LightFont.Pic.WHIRL, lit(t.primary(), 0.3), 255, free(roll(0f), size * 0.1f, null), Display.Billboard.CENTER, life + 20);
        TextDisplay edge = picture(at, LightFont.of(LightFont.Pic.HALO, t.accent(), LightFont.Pic.ARCS, lit(t.accent(), 0.5)), t.accent(), LightFont.Pic.HALO, 240,
                free(roll(0f), size * 0.1f, null), Display.Billboard.CENTER, life + 20, 2.0f);
        int step = 12;
        float turn = 0f;
        for (int from = 1; from < life; from += step) {
            turn += 2.4f;
            // (it breathes a little)
            float big = from == 1 ? 1f : 1f + 0.06f * (float) Math.sin(from);
            flat(disc, turn, size * 1.6f * big, 175, step, from);
            fade(ball, free(roll(turn), size * big, null), 255, step, from);
            fade(edge, free(roll(-turn * 0.8f), size * 0.6f * big, null), 240, step, from);
        }
        out.addAll(disc);
        out.add(ball);
        out.add(edge);
        return out;
    }

    /** A whirlwind that stands on its place. Whoever makes it moves it and lets it go (over). */
    public List<TextDisplay> funnel(Location at, Theme t, float wide, float tall, int life) {
        List<TextDisplay> out = new ArrayList<>();
        if (!real() || crowded()) return out;
        Component[] wind = {LightFont.of(LightFont.Pic.FUNNEL, 0, t.primary(), LightFont.Pic.FUNNEL, 1, lit(t.secondary(), 0.25)),
                LightFont.of(LightFont.Pic.FUNNEL, 1, t.primary(), LightFont.Pic.FUNNEL, 0, lit(t.accent(), 0.2))};
        TextDisplay body = picture(at, wind[0], t.primary(), LightFont.Pic.FUNNEL, 60, standing(wide * 0.5f, tall * 0.2f, 2), Display.Billboard.VERTICAL, life + 20, 2.0f);
        fade(body, standing(wide * 1.1f, tall, 2), 225, 6, 1);
        for (int k = 2; k < life; k += 2) change(body, wind[k / 2 % 2], k);
        for (int k = 8; k < life; k += 8) fade(body, standing(wide * (k % 16 == 0 ? 1.15f : 0.98f), tall * (k % 16 == 0 ? 0.97f : 1.04f), 2), 225, 8, k);
        out.add(body);
        // seen from above and below: discs that turn, wider the higher they are
        double[] heights = {0.03, 0.45, 0.86};
        for (int i = 0; i < heights.length; i++) {
            float up = (float) (heights[i] * tall), size = wide * (0.75f + 0.45f * i);
            for (int side = i == 0 ? 0 : 1; side >= 0; side--) {
                boolean above = side == 0;
                Vector3f to = new Vector3f(0f, up, 0f);
                TextDisplay d = picture(at, LightFont.Pic.WHIRL, i == 1 ? lit(t.accent(), 0.1) : lit(t.primary(), 0.15), 40, free(above ? lying(0f) : under(0f), size * 0.4f, to), Display.Billboard.FIXED, life + 20);
                float turn = i;
                for (int k = 1; k < life; k += 5) {
                    turn += 2.2f;
                    fade(d, free(above ? lying(turn) : under(turn), size, to), 200, 5, k);
                }
                out.add(d);
            }
        }
        for (TextDisplay d : out) d.setTeleportDuration(2);
        return out;
    }

    /** What a power breathes out: flames, frost, wind or light that shoot along `dir`, wide at their end, and fade. */
    public void breath(Location from, Vector dir, Theme t, float range, float wide, int life) {
        if (!real() || crowded()) return;
        Vector3f d = joml(dir).normalize(), side = joml(Fx.basis(dir)[0]);
        Color[] colours = {t.primary(), lit(t.accent(), 0.15), t.secondary()};
        for (int i = 0; i < 6; i++) {
            Vector3f front = new Vector3f(side).rotateAxis(i * 1.0472f, d.x, d.y, d.z);
            Quaternionf q = along(d, front);
            Vector3f near = new Vector3f(d).mul(range * 0.15f), far = new Vector3f(d).mul(range * 0.5f), end = new Vector3f(d).mul(range * 0.56f);
            TextDisplay p = picture(from, LightFont.Pic.FAN, colours[i % 3], 250, free(q, wide * 0.6f, range * 0.3f, 1, near), Display.Billboard.FIXED, life + 1);
            fade(p, free(q, wide * 2f, range, 1, far), 250, 4, 1);
            fade(p, free(q, wide * 2.3f, range * 1.06f, 1, end), FADED, Math.max(3, life - 6), 6);
        }
    }

    /**
     * A sign that hangs on somebody: an EYE that opens over them, a SKULL or a TARGET. It is in front of whatever is at its place.
     * Whoever makes it moves it (it glides like they do: WITH_THEM) and takes it away.
     */
    public TextDisplay brand(Location at, LightFont.Pic pic, Theme t, float size, int life) {
        if (!real() || crowded()) return null;
        boolean eye = pic == LightFont.Pic.EYE;
        Vector3f front = new Vector3f(0f, 0f, pic == LightFont.Pic.TARGET ? 0.5f : 0f);
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.GLOW, t.primary(), pic, lit(t.accent(), 0.3)), t.primary(), pic, 200,
                free(roll(0f), eye ? size : size * 1.8f, eye ? size * 0.05f : size * 1.8f, 1, front), Display.Billboard.CENTER, life, 2.0f);
        d.setTeleportDuration(WITH_THEM);
        fade(d, free(roll(0f), size, size, 1, front), 255, 5, 1);
        if (eye) {
            // it blinks now and then
            for (int k = 17; k < life - 4; k += 20) {
                fade(d, free(roll(0f), size * 1.05f, size * 0.08f, 1, front), 255, 2, k);
                fade(d, free(roll(0f), size, size, 1, front), 255, 3, k + 2);
            }
        } else if (pic == LightFont.Pic.TARGET) {
            // it turns and closes in
            float turn = 0f;
            for (int k = 6; k < life; k += 10) fade(d, free(roll(turn += 1.2f), size * (1f - 0.45f * k / life), size * (1f - 0.45f * k / life), 1, front), 255, 10, k);
        }
        return d;
    }

    /**
     * A bubble of light around somebody that turns slowly. Whoever makes it moves it and lets it go (over).
     * @param inside whoever is in it: they don't see it (it would be right before their eyes)
     */
    public List<TextDisplay> bubble(Location at, Theme t, float wide, int life, Player inside) {
        List<TextDisplay> out = new ArrayList<>();
        if (!real() || crowded()) return out;
        LightFont.Pic[] pics = {LightFont.Pic.SHELL, LightFont.Pic.ARCS};
        for (int i = 0; i < 2; i++) {
            Color c = i == 0 ? t.primary() : lit(t.accent(), 0.3);
            float size = wide * (i == 0 ? 1f : 0.94f), turn = 0f;
            TextDisplay d = picture(at, pics[i], c, 60, free(roll(0f), size * 0.3f, null), Display.Billboard.CENTER, life + 20);
            fade(d, free(roll(0f), size * 1.08f, null), 255, 4, 1);
            for (int k = 5; k < life; k += 10) fade(d, free(roll(turn += i == 0 ? 0.35f : -0.9f), size * (k % 20 == 5 ? 1f : 1.05f), null), 235, 10, k);
            d.setTeleportDuration(WITH_THEM);
            inside.hideEntity(plugin, d);
            out.add(d);
        }
        return out;
    }

    // ------------------------------------------------------------------ pictures as big as an ability (2.10.0, pictures only)

    /**
     * A picture that lies on the ground, or flat in the air, and opens in `come` ticks. Whoever makes it turns it (spread) and lets it go
     * (over); it is gone after `life` ticks at the latest. Empty with flat effects.
     */
    public List<TextDisplay> carpet(Location at, LightFont.Pic pic, Color color, int opacity, float turn, float size, int come, int life) {
        if (!real()) return List.of();
        List<TextDisplay> d = flat(at, LightFont.of(pic, color), color, pic, 60, turn, size * 0.1f, size, life);
        flat(d, turn, size, opacity, Math.max(1, come), 1);
        return d;
    }

    /** Turns a carpet to this angle and gives it this size, in so many ticks. */
    public void spread(List<TextDisplay> carpet, float turn, float size, int opacity, int ticks) {
        flat(carpet, turn, size, opacity, ticks, 1);
    }

    /**
     * A picture that stands (or lies) in the air across a direction and is seen from both sides: the n-th one of its kind. Whoever makes it
     * moves it (hang) and lets it go (over). Empty with flat effects.
     */
    public List<TextDisplay> screen(Location at, Vector normal, LightFont.Pic pic, int n, Color color, int opacity, float turn, float size, int come, int life) {
        if (!real()) return List.of();
        List<TextDisplay> out = new ArrayList<>(2);
        for (int side = 0; side < 2; side++) {
            Quaternionf q = side == 0 ? towards(normal, turn) : towards(normal.clone().multiply(-1), -turn);
            TextDisplay d = picture(at, LightFont.of(pic, n, color), color, pic, 40, free(q, size * 0.1f, null), Display.Billboard.FIXED, life, 2.0f);
            fade(d, free(q, size, null), opacity, Math.max(1, come), 1);
            out.add(d);
        }
        return out;
    }

    /** Brings a screen somewhere else, turns it and gives it another size, in so many ticks. */
    public void hang(List<TextDisplay> screen, Location at, Vector normal, float turn, float size, int opacity, int ticks) {
        for (int side = 0; side < screen.size(); side++) {
            TextDisplay d = screen.get(side);
            if (!d.isValid()) continue;
            glide(d, at, ticks, 1);
            fade(d, free(side == 0 ? towards(normal, turn) : towards(normal.clone().multiply(-1), -turn), size, null), opacity, ticks, 1);
        }
    }

    /** Turns a screen and gives it another size, in so many ticks. (Whoever moves it with something else does that themselves.) */
    public void lean(List<TextDisplay> screen, Vector normal, float turn, float size, int opacity, int ticks) {
        for (int side = 0; side < screen.size(); side++) {
            fade(screen.get(side), free(side == 0 ? towards(normal, turn) : towards(normal.clone().multiply(-1), -turn), size, null), opacity, ticks, 1);
        }
    }

    /** A sign of light that faces whoever looks (the n-th of its kind, with a glow around it), or null with flat effects. */
    public TextDisplay glyph(Location at, LightFont.Pic pic, int n, Color color, float size, int come, int life) {
        if (!real()) return null;
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.GLOW, 0, color, pic, n, lit(color, 0.55)), color, pic, 60, free(new Quaternionf(), size * 0.2f, null), Display.Billboard.CENTER, life, 2.0f);
        fade(d, free(new Quaternionf(), size, null), 255, Math.max(1, come), 1);
        return d;
    }

    /** The size of a picture that faces whoever looks (glyph), turned like a wheel by an angle. */
    public static Transformation faceTf(float turn, float size) {
        return free(roll(turn), size, null);
    }

    /** One of a power's sparks, big and bright, that somebody carries along: a dart. They move it (teleport duration 1) and take it away. */
    public TextDisplay dart(Location at, Theme t, Color color, float size) {
        if (!real() || crowded()) return null;
        LightFont.Spark own = LightFont.spark(t);
        float turn = turn(own);
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.GLOW, color, own, lit(color, 0.5)), color, null, 255, free(roll(turn), size, null), Display.Billboard.CENTER, 80, 2.0f);
        d.setTeleportDuration(1);
        if (!upright(own)) for (int k = 1; k < 60; k += 5) fade(d, free(roll(turn += 2.3f), size, null), 255, 5, k);
        return d;
    }

    /** Rays of blinding light around something in the sky; they turn slowly and flicker for `life` ticks. */
    public TextDisplay glare(Location at, Color color, float size, int come, int life) {
        if (!real() || crowded()) return null;
        TextDisplay d = picture(at, LightFont.Pic.FLARE, lit(color, 0.2), 40, free(roll(0f), 0.2f, null), Display.Billboard.CENTER, life + 1);
        fade(d, free(roll(0.8f), size, null), 150, come, 1);
        float turn = 0.8f;
        for (int k = 1 + come; k < life - 14; k += 14) fade(d, free(roll(turn += 0.5f), size * (0.92f + 0.16f * rnd().nextFloat()), null), 115 + rnd().nextInt(60), 14, k);
        fade(d, free(roll(turn + 0.6f), size * 1.3f, null), FADED, 9, life - 10);
        return d;
    }

    /** Smoke that drifts up, spreads and fades. */
    public void smoke(Location at, Color color, float size, int life) {
        if (!real() || !sparkBudget(false)) return;
        float turn = rnd().nextFloat() * 6.28f, spin = rnd().nextFloat() - 0.5f;
        size = room(at, size, 0.3f, 0.3f);
        TextDisplay d = picture(at, LightFont.Pic.PUFF, color, 200, free(roll(turn), size * 0.6f, null), Display.Billboard.CENTER, life + 1);
        // (it gets small in the end instead of see-through: something you can hardly see would still hide what is behind it)
        int spread = Math.max(2, life * 2 / 3);
        fade(d, free(roll(turn + spin), size * 1.35f, new Vector3f(0f, size * 0.45f, 0f)), 130, spread, 1);
        fade(d, free(roll(turn + spin * 1.4f), size * 0.3f, new Vector3f(0f, size * 0.75f, 0f)), 60, Math.max(2, life - spread), 1 + spread);
    }

    /** Two wings of light open behind somebody, beat and fade. They stay on their back. wide: how wide each one is, in blocks. */
    public void wings(Player p, Color color, float wide, int life) {
        wings(p, color, wide, life, 0f);
    }

    /** @param lift how far up they point, in radians (somebody can have more than one pair) */
    public void wings(Player p, Color color, float wide, int life, float lift) {
        if (!real() || crowded()) return;
        List<TextDisplay> all = new ArrayList<>(4);
        Location at = p.getLocation();
        for (int i = 0; i < 4; i++) {
            // (each wing is seen from the front and from behind, and from behind the right one looks like a left one)
            boolean right = i < 2, front = i % 2 == 0;
            LightFont.Pic pic = LightFont.Pic.WING;
            TextDisplay d = picture(at, LightFont.of(pic, right == front ? 0 : 1, color), color, pic, 60, wing(right, front, 1.35f, wide * 0.55f, lift), Display.Billboard.FIXED, life + 1, 2.0f);
            d.setTeleportDuration(WITH_THEM);
            d.setRotation(at.getYaw(), 0f);
            fade(d, wing(right, front, 0.15f, wide, lift), 250, 6, 1);
            boolean down = true;
            for (int k = 7; k < life - 7; k += 7, down = !down) fade(d, wing(right, front, down ? 0.85f : 0.2f, wide, lift), 245, 7, k);
            fade(d, wing(right, front, 0.5f, wide * 1.15f, lift), FADED, 6, Math.max(7, life - 7));
            all.add(d);
        }
        for (int k = 1; k < life; k++) {
            later(k, () -> {
                if (!p.isOnline()) return;
                Location now = p.getLocation();
                now.setPitch(0f);
                for (TextDisplay d : all) if (d.isValid() && d.getWorld() == now.getWorld()) d.teleport(now);
            });
        }
    }

    /** One side of a wing on the back of somebody who looks south, folded back by an angle. */
    private static Transformation wing(boolean right, boolean front, float fold, float wide, float lift) {
        // it turns around the back: its own middle is half its width away from there
        float side = right ? 1f : -1f;
        Quaternionf open = new Quaternionf().rotationZ(side * lift).rotateY(side * fold);
        Vector3f mid = open.transform(new Vector3f(side * wide * 0.5f, 0f, 0f)).add(side * 0.08f, 1.2f + wide * 0.14f, -0.24f);
        return free(front ? open : open.rotateY((float) Math.PI), wide, wide, 1, mid);
    }

    /**
     * What an ultimate shows of its power (2.8.0): wings, a wraith or a skull that looms over the caster, an eye that opens in the sky,
     * fire or spikes around them, lightning, or a magic circle that stands behind them.
     */
    private void omen(Player p, Power power) {
        Theme t = power.theme();
        Location feet = p.getLocation();
        Vector back = feet.getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) back = new Vector(0, 0, 1);
        back.normalize().multiply(-1.6);
        Location behind = feet.clone().add(back);
        if (LightFont.winged(power)) {
            wings(p, lit(t.accent(), 0.25), 3.1f, 64);
            return;
        }
        switch (LightFont.circle(t)) {
            case 7 -> {
                if (power == Power.REAPER || power == Power.WRAITH) wraith(behind, t, 5.5f, 46);
                else loom(feet.clone().add(0, 4.4, 0), LightFont.Pic.SKULL, lit(t.primary(), 0.2), 3.4f, 44);
            }
            case 3 -> loom(feet.clone().add(0, 5.4, 0), LightFont.Pic.EYE, lit(t.primary(), 0.2), 5.5f, 48);
            case 1, 2, 5 -> {
                LightFont.Pic pic = LightFont.grows(t);
                // (all around but in front, so that the caster still sees whom they are fighting)
                double behindAt = Math.atan2(back.getZ(), back.getX());
                for (int i = 0; i < 7; i++) {
                    double a = behindAt + (i - 3) * Math.toRadians(38);
                    rise(foot(feet.clone().add(Math.cos(a) * 3.1, 0, Math.sin(a) * 3.1)), pic, i % 2 == 0 ? t.primary() : lit(t.accent(), 0.15), 1.9f, i % 2 == 0 ? 3.1f : 2.4f, 1 + i % 3, 40);
                }
            }
            case 6 -> {
                for (int i = 0; i < 5; i++) {
                    double a = i * Math.PI * 2 / 5 + 0.3;
                    Location g = foot(feet.clone().add(Math.cos(a) * 3.2, 0, Math.sin(a) * 3.2));
                    later(1 + i * 2, () -> strike(g, t.primary(), t.accent(), 0.5f, 17, 9));
                }
            }
            default -> {
                // it stands behind them like a gate
                int kind = LightFont.circle(t);
                Location at = feet.clone().add(back).add(0, 1.9, 0);
                for (int side = 0; side < 2; side++) {
                    Vector way = back.clone().multiply(side == 0 ? 1 : -1);
                    TextDisplay d = picture(at, LightFont.of(LightFont.Pic.FRAME, kind, t.primary(), LightFont.Pic.SIGN, kind, lit(t.accent(), 0.2)), t.primary(), LightFont.Pic.FRAME, 60,
                            free(towards(way, 0f), 1f, null), Display.Billboard.FIXED, 47, 2.0f);
                    float s = side == 0 ? 1f : -1f;
                    fade(d, free(towards(way, s * 1.4f), 5.4f, null), 255, 6, 1);
                    fade(d, free(towards(way, s * 3f), 5.4f, null), 255, 28, 7);
                    fade(d, free(towards(way, s * 3.6f), 6.6f, null), FADED, 11, 35);
                }
            }
        }
    }

    /** Something big appears in the air, looks at everybody and fades. */
    private void loom(Location at, LightFont.Pic pic, Color color, float size, int life) {
        if (crowded()) return;
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.GLOW, color, pic, lit(color, 0.25)), color, pic, 20, free(new Quaternionf(), size * (pic == LightFont.Pic.EYE ? 1f : 0.6f), size * (pic == LightFont.Pic.EYE ? 0.06f : 0.6f), 1, null), Display.Billboard.CENTER, life + 1, 2.0f);
        fade(d, free(new Quaternionf(), size, size, 1, null), 250, 7, 1);
        fade(d, free(new Quaternionf(), size * 1.08f, size * 1.08f, 1, null), 240, life - 20, 8);
        fade(d, free(new Quaternionf(), size * 1.35f, size * (pic == LightFont.Pic.EYE ? 0.1f : 1.35f), 1, null), FADED, 10, life - 11);
    }

    /** The wraith that comes for the dead: it rises out of them, looks around and is gone (pictures only). */
    public void wraith(Location feet, Theme t, float tall, int life) {
        if (!real() || crowded()) return;
        TextDisplay d = picture(feet, LightFont.Pic.WRAITH, lit(t.primary(), 0.25), 30, standing(tall * 0.4f, tall * 0.8f, 2), Display.Billboard.VERTICAL, life + 1);
        int come = Math.max(2, life / 4), go = Math.max(3, life / 3);
        fade(d, free(new Quaternionf(), tall / 2f, tall, 2, new Vector3f(0f, tall * 0.52f, 0f)), 245, come, 1);
        fade(d, free(new Quaternionf(), tall / 2f, tall, 2, new Vector3f(0f, tall * 0.6f, 0f)), 225, Math.max(1, life - come - go - 1), 1 + come);
        fade(d, free(new Quaternionf(), tall * 0.75f, tall * 1.25f, 2, new Vector3f(0f, tall * 0.95f, 0f)), FADED, go, life - go);
    }

    /** An explosion: a ball of fire in a power's colours that swells, tears open and turns to smoke (pictures only). */
    public void blast(Location at, Theme t, float size, int life) {
        if (!real() || crowded()) return;
        float turn = rnd().nextFloat() * 6.28f;
        int step = Math.max(1, life / 5);
        Color hot = lit(t.primary(), 0.35), cool = t.primary();
        TextDisplay d = picture(at, LightFont.of(LightFont.Pic.BLAST, 0, hot, LightFont.Pic.GLOW, 0, lit(t.accent(), 0.8)), cool, LightFont.Pic.BLAST, 255,
                free(roll(turn), size * 0.45f, null), Display.Billboard.CENTER, life + 1, 2.0f);
        // (whoever is in the middle of it sees what flies away from them, not a wall of fire right before their eyes)
        for (Player p : at.getWorld().getPlayers()) if (p.getEyeLocation().distanceSquared(at) < 1.2) p.hideEntity(plugin, d);
        fade(d, free(roll(turn + 0.15f), size * 1.05f, null), 255, step * 2, 1);
        change(d, LightFont.of(LightFont.Pic.BLAST, 1, hot), 1 + step);
        change(d, LightFont.of(LightFont.Pic.BLAST, 2, cool), 1 + step * 2);
        fade(d, free(roll(turn + 0.35f), size * 1.3f, new Vector3f(0f, size * 0.12f, 0f)), FADED, Math.max(2, life - step * 2 - 1), 1 + step * 2);
        change(d, LightFont.of(LightFont.Pic.BLAST, 3, cool), 1 + step * 3);
    }

    /** Where a magic circle lies, and until when. */
    private record Circle(Location at, int until) {}

    private final List<Circle> circles = new ArrayList<>();

    /**
     * A power's magic circle on the ground: signs between two rings, and what it stands for inside, turning against each other
     * (pictures only).
     */
    public List<TextDisplay> sigil(Location at, Theme t, float size, int life) {
        if (!real() || crowded()) return List.of();
        int now = Bukkit.getCurrentTick();
        circles.removeIf(s -> s.until() <= now);
        circles.add(new Circle(at.clone(), now + life));
        int kind = LightFont.circle(t), come = Math.max(2, Math.min(5, life / 4)), go = Math.max(3, Math.min(8, life / 3)), stay = Math.max(1, life - come - go - 1);
        float turn = rnd().nextFloat() * 6.28f, by = Math.min(2.8f, stay * 0.045f);
        List<TextDisplay> frame = flat(at, LightFont.of(LightFont.Pic.FRAME, kind, t.primary()), t.primary(), LightFont.Pic.FRAME, 60, turn, size * 0.45f, size * 1.12f, life + 1);
        List<TextDisplay> sign = flat(at.clone().add(0, 0.02, 0), LightFont.of(LightFont.Pic.SIGN, kind, lit(t.accent(), 0.2)), t.accent(), LightFont.Pic.SIGN, 60, -turn, size * 0.2f, size, life + 1);
        flat(frame, turn + 0.9f, size, 255, come, 1);
        flat(sign, -turn - 0.9f, size, 255, come, 1);
        flat(frame, turn + 0.9f + by, size, 255, stay, 1 + come);
        flat(sign, -turn - 0.9f - by, size, 255, stay, 1 + come);
        flat(frame, turn + 1.3f + by, size * 1.12f, FADED, go, life - go);
        flat(sign, -turn - 1.3f - by, size * 0.8f, FADED, go, life - go);
        List<TextDisplay> all = new ArrayList<>(frame);
        all.addAll(sign);
        return all;
    }

    /** An X of light that flashes out of every hit. */
    public void hitStar(Location at, Theme theme) {
        if (crowded()) return;
        float spin = rnd().nextFloat() * 1.2f;
        if (real) {
            // a flash, the power's own spark in it, and a quick ring of light (vfx.hit-rings)
            LightFont.Spark own = LightFont.spark(theme);
            Color c = theme.accent();
            float lean = upright(own) || own == LightFont.Spark.CLAW ? spin * 0.4f - 0.25f : spin * 5f;
            // (it faces whoever looks, so "in front" is towards them: the body doesn't hide it)
            Vector3f front = new Vector3f(0f, 0f, 0.45f);
            TextDisplay star = picture(at, LightFont.of(LightFont.Pic.GLOW, theme.primary(), LightFont.Pic.FLARE, lit(c, 0.8)), c, LightFont.Pic.FLARE, 255,
                    free(roll(spin), 0.9f, front), Display.Billboard.CENTER, 8, 2.0f);
            fade(star, free(roll(spin + 0.2f), 2.3f, front), 200, 2, 1);
            fade(star, free(roll(spin + 0.3f), 1.7f, front), FADED, 4, 3);
            TextDisplay mark = picture(at, LightFont.of(own, lit(theme.primary(), 0.15), own, lit(c, 0.35)), c, null, 255, free(roll(lean), 0.4f, front), Display.Billboard.CENTER, 13, 2.0f);
            fade(mark, free(roll(lean), 1.25f, front), 255, 3, 1);
            fade(mark, free(roll(lean + 0.15f), 1.5f, new Vector3f(0f, 0.15f, 0.45f)), FADED, 7, 5);
            if (plugin.getConfig().getBoolean("vfx.hit-rings", true)) {
                TextDisplay ring = picture(at, LightFont.Pic.WAVE, c, 230, free(roll(spin), 0.4f, front), Display.Billboard.CENTER, 8);
                fade(ring, free(roll(spin + 0.3f), 2.1f, front), FADED, 6, 1);
            }
            return;
        }
        for (int i = 0; i < 2; i++) {
            Quaternionf q = roll((i == 0 ? DIAMOND : -DIAMOND) + spin);
            TextDisplay d = quad(at, i == 0 ? theme.accent() : theme.primary(), 235,
                    quadTf(q, 0.1f, 0.3f, new Vector3f()), Display.Billboard.CENTER, 8);
            animate(d, quadTf(q, 0.02f, 1.7f, new Vector3f()), 5, 1);
        }
        TextDisplay flash = quad(at, Color.WHITE, 160, quadTf(roll(DIAMOND), 0.5f, 0.5f, new Vector3f()), Display.Billboard.CENTER, 5);
        animate(flash, quadTf(roll(DIAMOND), 0.01f, 0.01f, new Vector3f()), 3, 1);
        // and a quick ring of light bursts out of the hit (vfx.hit-rings)
        if (plugin.getConfig().getBoolean("vfx.hit-rings", true)) {
            pulse(at, theme.accent(), 0.4f, 7f, 220, 5, 1, 7);
        }
    }

    /** A glowing diamond of light lying flat on the ground (seen from above), e.g. under magic circles (null if crowded). */
    public TextDisplay floor(Location at, Color color, int alpha, float size, int life) {
        if (crowded()) return null;
        if (real) {
            float turn = rnd().nextFloat() * 6.28f, s = size * 1.3f;
            LightFont.Pic pic = black(color) ? LightFont.Pic.DISC : LightFont.Pic.POOL;
            TextDisplay d = picture(side(at, lay(at, s * 1.08f, life), false), pic, color, Math.min(255, alpha + 70), free(lying(turn), 0.1f, null), Display.Billboard.FIXED, life + 1);
            int come = Math.min(6, Math.max(2, life / 3));
            fade(d, free(lying(turn + 0.2f), s, null), alpha + 70, come, 1);
            if (life > 30) fade(d, free(lying(turn + 0.2f + Math.min(2.6f, life * 0.012f)), s, null), alpha + 70, life - 9 - come, 1 + come);
            fade(d, free(lying(turn + 0.3f + Math.min(2.6f, life * 0.012f)), s * 1.08f, null), FADED, Math.min(8, Math.max(2, life - come)), Math.max(1 + come, life - 8));
            return d;
        }
        Quaternionf q = new Quaternionf().rotationX(-1.5708f).rotateZ(DIAMOND);
        TextDisplay d = quad(at, color, alpha, quadTf(q, 0.1f, 0.1f, new Vector3f()), Display.Billboard.FIXED, life + 1);
        animate(d, quadTf(q, size, size, new Vector3f()), 6, 1);
        animate(d, quadTf(q, 0.01f, 0.01f, new Vector3f()), 6, Math.max(2, life - 6));
        return d;
    }

    /** A big soft flash of light. */
    public void flash(Location at, Color color, float size, int life) {
        if (crowded()) return;
        if (real) {
            float turn = rnd().nextFloat() * 6.28f, s = room(at, size * 1.7f, 0.4f, 0.55f);
            Component text = black(color) ? LightFont.of(LightFont.Pic.GLOW, color) : LightFont.of(LightFont.Pic.GLOW, color, LightFont.Pic.FLARE, lit(color, 0.75));
            TextDisplay d = picture(at, text, color, LightFont.Pic.GLOW, 210, free(roll(turn), s * 0.4f, null), Display.Billboard.CENTER, life + 1, 2.0f);
            fade(d, free(roll(turn + 0.15f), s, null), 235, 2, 1);
            fade(d, free(roll(turn + 0.35f), s * 1.1f, null), FADED, Math.max(2, life - 3), 3);
            return;
        }
        TextDisplay d = quad(at, color, 150, quadTf(roll(DIAMOND), size * 0.3f, size * 0.3f, new Vector3f()), Display.Billboard.CENTER, life + 1);
        animate(d, quadTf(roll(DIAMOND), size, size, new Vector3f()), 2, 1);
        animate(d, quadTf(roll(DIAMOND), 0.01f, 0.01f, new Vector3f()), Math.max(2, life - 3), 3);
    }

    // =====================================================================================
    //                                 BIGGER EFFECTS
    // =====================================================================================

    /** Runes orbiting a point, over the power's magic circle. */
    public void runeCircle(Location center, Theme theme, double radius, int count, int life, float scale, double height) {
        sigil(onGround(center), theme, (float) radius * 2.1f, life);
        List<TextDisplay> glyphs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Location l = center.clone().add(Math.cos(a) * radius, height, Math.sin(a) * radius);
            Component c = Component.text(theme.rune(i), theme.text()).decoration(TextDecoration.BOLD, true);
            TextDisplay td = text(l, c, scale, Display.Billboard.CENTER, life);
            td.setTeleportDuration(3);
            glyphs.add(td);
        }
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick += 2;
                if (tick >= life) {
                    cancel();
                    return;
                }
                for (int i = 0; i < glyphs.size(); i++) {
                    TextDisplay td = glyphs.get(i);
                    if (!td.isValid()) continue;
                    double a = tick * 0.05 + i * Math.PI * 2 / glyphs.size();
                    Location l = center.clone().add(Math.cos(a) * radius,
                            height + Math.sin(tick * 0.1 + i) * 0.15, Math.sin(a) * radius);
                    td.teleport(l);
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    /** Floating text that rises from a point and shrinks away. */
    public void risingText(Location at, Component text, float scale, double rise, int life) {
        TextDisplay td = text(at, text, scale, Display.Billboard.CENTER, life);
        glide(td, at.clone().add(0, rise, 0), Math.max(1, life - 4), 2);
        animate(td, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.05f, 0.05f, 0.05f),
                new Quaternionf()), 5, Math.max(2, life - 6));
    }

    /** Every cast: a sigil under the caster, the power's orb flying forward and the ability name rising. */
    public void castFx(Player p, Power power, AbilitySpec spec, boolean ultimate, double fx) {
        Theme t = power.theme();
        double amount = amount(fx);
        int extra = Math.max(1, (int) Math.round(amount));
        Location feet = p.getLocation().add(0, 0.06, 0);
        double rot = rnd().nextDouble(Math.PI * 2);
        if (real()) {
            // the power's magic circle opens under the caster
            sigil(feet, t, ultimate ? 6.2f : 3.4f, ultimate ? 40 : 20);
        } else {
            Fx.ring(feet, Fx.up(), 1.15, 24, rot, t.primary(), 1.0f);
            Fx.star(feet, Fx.up(), 1.15, 5, rot, t.secondary(), 0.8f);
            Fx.ring(feet, Fx.up(), 0.55, 14, -rot, t.accent(), 0.8f);
        }
        shockwave(feet.clone().add(0, 0.2, 0), t, 0.3, 1.4, (int) Math.round(10 * amount), 6, 0.16f);
        floor(feet, t.secondary(), 110, 2.2f, 12);
        pillar(p.getLocation(), t.primary(), 140, 0.5f, 2.8f, 2, 8);

        if (!ultimate && real && LightFont.winged(power)) wings(p, lit(t.accent(), 0.25), 1.9f, 22);

        // energy pulled in from all around into your chest
        Location chest = p.getLocation().add(0, 1.2, 0);
        int pulls = (int) Math.round(6 * amount);
        for (int i = 0; i < pulls; i++) {
            double a = i * Math.PI * 2 / pulls + rot;
            Location from = chest.clone().add(Math.cos(a) * 2.2, rnd().nextDouble(-0.8, 1.2), Math.sin(a) * 2.2);
            spark(from, chest, i % 2 == 0 ? t.accent() : t.primary(), 230, 0.2f, 5);
        }

        // 2.2.0: the orb at their side flies forward (Aura). Only a caster without one gets an orb flaring up above them (but not
        // somebody who doesn't want an orb: /power orbs off)
        if (!plugin.aura().cast(p, ultimate) && plugin.powers().orbOn(p)) {
            Quaternionf ahead = facing(power, p.getLocation().getDirection().setY(0));
            ItemDisplay o = orb(p.getEyeLocation().add(0, 0.55, 0), power, 0.05f, 16, ahead);
            animate(o, orbTf(ahead, ultimate ? 0.75f : 0.45f), 4, 1);
            animate(o, orbTf(ahead, 0.01f), 8, 8);
        }

        Component name = Component.text((ultimate ? "✦ " : "") + spec.name() + (ultimate ? " ✦" : ""), t.text())
                .decoration(TextDecoration.BOLD, true);
        risingText(p.getEyeLocation().add(0, 1.1, 0), name, ultimate ? 1.4f : 0.9f, ultimate ? 1.4 : 0.8, ultimate ? 34 : 22);

        if (fx >= 1.8) {
            // at the default intensity (2.0) and up, every power: a second sigil and a halo ring above the caster
            shockwave(p.getLocation().add(0, 2.4, 0), t, 1.6, 0.2, (int) Math.round(8 * amount), 6, 0.14f);
            runeCircle(p.getLocation().add(0, 0.4, 0), t, 1.4, 4 + extra, 22, 1.1f, 0);
        }

        // every cast: a crown of round orbs bursts out above the caster and a ring of light pulses out (vfx.cast-crown);
        // bigger for the two grandest powers
        boolean grand = power.grand();
        if (plugin.getConfig().getBoolean("vfx.cast-crown", true)) {
            Location crown = p.getLocation().add(0, 2.6, 0);
            int beads = grand ? 8 : 5;
            double spread = grand ? 2.4 : 1.8;
            for (int i = 0; i < beads; i++) {
                double a = rot + i * Math.PI * 2 / beads;
                if (real) {
                    spark(t, crown, crown.clone().add(Math.cos(a) * spread, rnd().nextDouble(-0.4, 0.6), Math.sin(a) * spread), i % 2 == 0 ? t.primary() : t.accent(), 230, 0.24f, 12);
                    continue;
                }
                TextDisplay bead = roundOrb(crown, i % 2 == 0 ? t.primary() : t.accent(), grand ? 1.8f : 1.2f, 255, 12);
                glide(bead, crown.clone().add(Math.cos(a) * spread, rnd().nextDouble(-0.4, 0.6), Math.sin(a) * spread), 10, 1);
            }
            pulse(p.getLocation().add(0, 1, 0), t.accent(), 1f, grand ? 24f : 16f, 220, 8, 1, 10);
        }

        if (grand) {
            // their casts also fire a beam of light into the sky
            pillar(p.getLocation(), t.secondary(), 120, 1.2f, 24f, 3, 14);
            if (power == Power.EREBUS) voidCastFx(p, t, rot, ultimate);
            else sunCastFx(p, t, rot, ultimate);
        }
        if (power == Power.STARFALL) {
            // Starfall: a shock ring bursts out and a ring of lightning strikes down around you on every cast
            pulse(p.getLocation().add(0, 1, 0), t.primary(), 1f, 36f, 230, 9, 1, 12);
            for (int i = 0; i < 5; i++) {
                double a = rot + i * Math.PI * 2 / 5;
                Location g = p.getLocation().add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
                strike(g, t.primary(), t.accent(), 0.5f, 18, real ? 8 : 6);
                if (!real) Fx.bolt(g.clone().add(0, 18, 0), g, t.accent(), 1.0f, 0.6);
            }
        }

        if (!ultimate) return;

        // ULTIMATE: pillars of light into the sky, a shockwave and a rune circle
        Location base = p.getLocation();
        if (real()) omen(p, power);
        pillar(base, t.primary(), 110, 2.4f, 40f, 4, 18);
        pillar(base, t.accent(), 235, 0.7f, 40f, 3, 16);
        shockwave(base.clone().add(0, 0.4, 0), t, 0.5, 6.0, 28, 11, 0.32f);
        runeCircle(base.clone().add(0, 0.3, 0), t, 2.6, 8, 36, 1.7f, 0);
        flash(base.clone().add(0, 1, 0), Color.WHITE, 3.5f, 8);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 6, 12, t.primary(), t.secondary());

        p.showTitle(Title.title(Component.empty(), name,
                Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(900), Duration.ofMillis(300))));
        if (plugin.getConfig().getBoolean("vfx.ultimate-announce", true)) {
            Component msg = Component.text(p.getName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)
                    .append(Component.text(" unleashes ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                    .append(name);
            for (Player other : p.getWorld().getPlayers()) {
                double radius = plugin.getConfig().getDouble("vfx.ultimate-announce-radius", 45);
                if (other.equals(p) || other.getLocation().distanceSquared(base) > radius * radius) continue;
                plugin.hud().news(other, msg, t.text(), 60, -1);
                Sounds.playTo(other, t.cast(), 0.6f, 0.6f);
            }
        }
    }

    /**
     * Void, on every cast: dark lightning lashes down in a ring around you, light is sucked in from
     * all around, a rift opens under your feet and a pillar of nothing shoots into the sky. Ultimates get all of it twice
     * as big. (Until 1.34.0 black holes also tore open over your head on every cast; they were taken out.)
     */
    private void voidCastFx(Player p, Theme t, double rot, boolean ultimate) {
        Location feet = p.getLocation();
        Location chest = feet.clone().add(0, 1.2, 0);
        Location crown = feet.clone().add(0, ultimate ? 4.2 : 3.4, 0);
        float big = ultimate ? 2.0f : 1.0f;

        // void lightning from high above you, down onto a ring around you
        int bolts = ultimate ? 16 : 8;
        double ringR = ultimate ? 6.5 : 3.5;
        for (int i = 0; i < bolts; i++) {
            double a = rot + Math.PI / bolts + i * Math.PI * 2 / bolts;
            Location g = feet.clone().add(Math.cos(a) * ringR, 0, Math.sin(a) * ringR);
            strike(g, VOID_BLACK, t.primary(), 0.45f, 16, 7);
            Fx.bolt(crown, g.clone().add(0, 0.2, 0), i % 2 == 0 ? t.accent() : t.primary(), 1.0f, 0.5);
        }
        // light from all around is sucked into you, then a shock ring and a burst blow back out
        shockwave(chest, t, 4.5 * big, 0.2, 24, 7, 0.24f);
        shockwave(feet.clone().add(0, 0.3, 0), t, 0.4, 5.5 * big, 28, 9, 0.26f);
        burst(crown, t, 24, 3.0 * big, 12);
        pulse(chest, t.primary(), 1f, ultimate ? 90f : 48f, 240, 10, 1, 13);
        pulse(chest, t.accent(), 1f, ultimate ? 70f : 34f, 200, 12, 3, 15);
        // a rift of nothing under your feet and a pillar of nothing into the sky
        floor(feet.clone().add(0, 0.05, 0), t.secondary(), 230, 4.5f * big, 18);
        floor(feet.clone().add(0, 0.07, 0), t.primary(), 120, 2.8f * big, 16);
        pillar(feet, VOID_BLACK, 230, 0.9f * big, 40f, 3, 16);
        pillar(feet, t.primary(), 130, 2.2f * big, 42f, 3, 18);
        runeCircle(chest, t, 2.4 * big, 8, 24, 1.4f, 0);
        Fx.ring(chest, new Vector(0.35, 1, 0.2), 1.9 * big, 26, rot, t.accent(), 1.1f);
        Fx.ring(chest, new Vector(-0.3, 1, -0.25), 2.3 * big, 26, -rot, t.primary(), 1.0f);
    }

    /** Eclipse, on every cast: a ring of fire leaps up around you, a corona opens behind you, and light bursts out of the ground. */
    private void sunCastFx(Player p, Theme t, double rot, boolean ultimate) {
        Location feet = p.getLocation(), chest = feet.clone().add(0, 1.2, 0);
        float big = ultimate ? 1.8f : 1f;
        int flames = ultimate ? 14 : 9;
        for (int i = 0; i < flames; i++) {
            double a = rot + i * Math.PI * 2 / flames;
            rise(feet.clone().add(Math.cos(a) * 2.5 * big, 0, Math.sin(a) * 2.5 * big), LightFont.Pic.CROWN, i % 2 == 0 ? t.primary() : lit(t.primary(), 0.35), 1.4f * big, (1.5f + 0.4f * (i % 3)) * big, 1 + i % 3, 20);
        }
        shockwave(feet.clone().add(0, 0.3, 0), t, 0.4, 5 * big, 26, 9, 0.26f);
        burst(chest, t, 18, 2.6 * big, 12);
        pulse(chest, t.primary(), 1f, 46f * big, 240, 10, 1, 13);
        pulse(chest, t.accent(), 1f, 34f * big, 200, 12, 3, 15);
        floor(feet.clone().add(0, 0.05, 0), t.primary(), 200, 4.6f * big, 18);
        Fx.ring(chest, new Vector(0.35, 1, 0.2), 1.9 * big, 26, rot, t.accent(), 1.1f);
        if (!real) return;
        Location behind = chest.clone().subtract(feet.getDirection().setY(0).multiply(0.8));
        TextDisplay crown = picture(behind, LightFont.Pic.CORONA, t.primary(), 60, free(roll(0f), 0.8f, null), Display.Billboard.CENTER, 17);
        fade(crown, free(roll(0.8f), 5.4f * big, null), 235, 5, 1);
        fade(crown, free(roll(1.5f), 7f * big, null), FADED, 8, 7);
        p.hideEntity(plugin, crown);
    }

    /** "Soul shatter" where a player dies to a power user: light explodes and the killer's power orb rises. */
    public void killFx(Location deathLoc, Power killerPower) {
        Theme t = killerPower.theme();
        Location mid = deathLoc.clone().add(0, 1, 0);
        if (killerPower == Power.EREBUS) {
            // Void: the victim is swallowed by a black hole, which then explodes with dark lightning
            voidHole(mid, t, 2.4f, 34);
            ghost(deathLoc, t.accent(), 18);
            shockwave(mid, t, 6.0, 0.2, 36, 14, 0.3f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                flash(mid, Color.WHITE, 7f, 10);
                flash(mid, t.primary(), 10f, 12);
                burst(mid, t, 40, 5, 14);
                shockwave(mid, t, 0.3, 8, 40, 12, 0.36f);
                pillar(deathLoc, VOID_BLACK, 240, 1.4f, 50f, 3, 24);
                pillar(deathLoc, t.primary(), 140, 3.2f, 52f, 3, 26);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI * 2 / 6;
                    Location g = deathLoc.clone().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
                    strike(g, VOID_BLACK, t.primary(), 0.5f, 18, 8);
                    Fx.bolt(mid, g, t.accent(), 1.0f, 0.5);
                }
                pulse(mid, t.accent(), 1f, 70f, 230, 12, 1, 16);
                Sounds.play(deathLoc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 1.6f, 0.5f);
            }, 30L);
            Sounds.play(deathLoc, Sound.BLOCK_END_PORTAL_SPAWN, SoundCategory.PLAYERS, 0.9f, 0.6f);
        }
        if (real()) {
            // 2.8.0: what is left of them rises and looks back: a wraith for the dark powers, a skull for the others
            blast(mid, t, 3.4f, 14);
            cracks(deathLoc.clone().add(0, 0.05, 0), t, 4.2f, 60);
            ghost(deathLoc, lit(t.primary(), 0.35), 26);
            int kind = LightFont.circle(t);
            if (kind == 7 || kind == 3) wraith(deathLoc, t, 3.6f, 52);
            else loom(deathLoc.clone().add(0, 2.7, 0), LightFont.Pic.SKULL, lit(t.primary(), 0.2), 2.3f, 50);
        }
        shockwave(mid, t, 0.3, 4.0, 24, 10, 0.3f);
        burst(mid, t, 18, 2.6, 12);
        flash(mid, t.accent(), 2.6f, 8);
        pillar(deathLoc, t.primary(), 150, 1.2f, 7f, 3, 22);
        Fx.sphere(mid, 1.4, 70, t.secondary(), 1.4f);
        // the orb points the way the dead player looked
        Quaternionf ahead = facing(killerPower, deathLoc.getDirection().setY(0));
        ItemDisplay o = orb(mid, killerPower, 0.1f, 36, ahead);
        animate(o, orbTf(ahead, 1.1f), 6, 1);
        glide(o, mid.clone().add(0, 3, 0), 28, 2);
        animate(o, orbTf(ahead, 0.01f), 6, 29);
        Sounds.play(deathLoc, t.impact(), SoundCategory.PLAYERS, 1.4f, 0.6f);
        Sounds.play(deathLoc, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 0.6f, 1.6f);
    }

    /** Floating "-2.5❤" number that rises and fades. */
    public void damageNumber(Location at, double amount, TextColor color) {
        ThreadLocalRandom r = rnd();
        Location l = at.clone().add(r.nextDouble(-0.4, 0.4), 0, r.nextDouble(-0.4, 0.4));
        String num = String.format(Locale.US, "%.1f", amount / 2.0);
        Component c = Component.text("-" + num + "❤", color).decoration(TextDecoration.BOLD, true);
        // 2.8.0: it jumps out, the harder the hit the bigger, and only then rises
        float size = 1f + (float) Math.min(0.9, amount / 14.0);
        TextDisplay td = text(l, c, size * 0.3f, Display.Billboard.CENTER, 24);
        animate(td, scaled(size * 1.45f), 2, 1);
        animate(td, scaled(size), 3, 3);
        glide(td, l.clone().add(0, 0.9, 0), 17, 4);
        animate(td, scaled(0.05f), 5, 18);
    }

    private static Transformation scaled(float size) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf());
    }
}
