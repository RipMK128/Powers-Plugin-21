package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Theme;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * The orb of your power (its own 3D orb since 2.1.0, see Heads) that is with you all the time.
 * <p>
 * 2.2.0: there is ONE orb. It floats at your left side (vfx.aura-orb-side), it never turns around itself, and it points the
 * way you look. It bobs up and down a little and reacts to what you do:
 *  - it flies out of you when it appears, and comes closer while you sneak
 *  - every cast throws it forward for a moment (an ultimate further, higher and bigger)
 *  - when an ability is ready again it pops, with a soft chime only you hear, and it pops bigger when you unlock one
 *    (vfx.aura-orb-cooldowns, vfx.aura-orb-chime)
 *  - it pops with a little burst of light, and leaves a stream of light behind it while you run or fly
 * <p>
 * A player who doesn't want an orb turns it off with /power orbs off, and one who doesn't want light around them with /power particles
 * off: then their orb leaves none either (2.9.2).
 * <p>
 * From 1.37.0 to 2.1.0 several orbs (vfx.aura-orbs) circled every player, every power in its own pattern (Orbit), each orb
 * one of the abilities. vfx.aura-orb-style: circle brings them back: the second half of this class.
 * <p>
 * 2.8.0: the orb at a player's side rides them, but only in games (Riding): so it moves with them every frame and never lags. 2.8.1:
 * only in the player's own game. In 2.8.0 it did so in everybody's, and Minecraft hides the name of a player whom something rides.
 * Everybody else is sent it like the player themself, so it moves exactly like them (follow). Every orb has its place as a part of its
 * shape.
 */
public final class Aura {

    /** What one of a player's abilities is doing right now. */
    private enum Charge { READY, COOLING, ASLEEP }

    private static final long LONG_AGO = -1_000_000L;

    /** Runs (2 ticks each) an orb takes to fly out of the player when it appears. */
    private static final int BIRTH = 5;

    /** How long a cast moves an orb, in runs: an ability, an ultimate. */
    private static final int FLARE = 6;
    private static final int ULT_FLARE = 12;

    /** How long an orb stays popped (bigger) when an ability is ready again, in runs. */
    private static final int POP = 2;

    /** What a player's orb (or orbs) is made of, and what it reacts to: their abilities and their last cast. */
    private static class State {
        final Power power;
        final List<ItemDisplay> displays;
        /** The run it appeared: it flies out of the player first (BIRTH). */
        final long born;
        /** How fast the player moves sideways, in blocks per tick. */
        double speed;
        /** Where they were in the last run (for the orb at their side). */
        Location lastSeen;
        /** Each slot's state; null until they are first read. */
        final Charge[] charge = new Charge[Power.SLOTS];
        /** The run each slot was ready again (its orb pops) and the run it was unlocked (it pops bigger). */
        final long[] readyAt = new long[Power.SLOTS];
        final long[] wokeAt = new long[Power.SLOTS];
        /** The player's kills at the last read, to tell an unlock from the end of a silence. */
        int kills;
        /** The last cast: the run it began, whether it was the ultimate, and how far earlier casts whirled circling orbs. */
        long flareAt = LONG_AGO;
        boolean ultFlare;
        double whirled;

        State(Power power, List<ItemDisplay> displays, long born) {
            this.power = power;
            this.displays = displays;
            this.born = born;
            Arrays.fill(readyAt, LONG_AGO);
            Arrays.fill(wokeAt, LONG_AGO);
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, State> orbs = new HashMap<>();

    public Aura(MythicPowers plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ settings

    /** True for one orb at the player's side (vfx.aura-orb-style: side, the default), false for orbs that circle them. */
    public boolean beside() {
        return !"circle".equalsIgnoreCase(plugin.getConfig().getString("vfx.aura-orb-style", "side").trim());
    }

    /** False if this server has no orbs next to players at all (vfx.aura-shards). */
    public boolean allowed() {
        return plugin.getConfig().getBoolean("vfx.aura-shards", true);
    }

    /** True if players here have an orb at their side, which they can also see themselves (they don't circle them). */
    public boolean shown() {
        return beside() && allowed();
    }

    /** Which side the orb floats at (vfx.aura-orb-side): 1 = the player's left, -1 = their right. */
    private int hand() {
        return "right".equalsIgnoreCase(plugin.getConfig().getString("vfx.aura-orb-side", "left").trim()) ? -1 : 1;
    }

    /** How high the orb at the side floats above the feet of a player who stands, in blocks (vfx.aura-orb-height). */
    private double height() {
        return clamp(plugin.getConfig().getDouble("vfx.aura-orb-height", 1.45), 0, 4);
    }

    /** How big an orb is (vfx.aura-orb-size). */
    private float size() {
        return (float) clamp(plugin.getConfig().getDouble("vfx.aura-orb-size", 0.65), 0.05, 2.0);
    }

    /** How far from the player's middle an orb floats, in blocks (vfx.aura-orb-distance). */
    private double distance() {
        return clamp(plugin.getConfig().getDouble("vfx.aura-orb-distance", 0.85), 0.3, 5.0);
    }

    /** How many orbs circle each player (vfx.aura-orbs, 1 to 12), the same for every power (only with style circle). */
    private int count() {
        return Math.max(1, Math.min(12, plugin.getConfig().getInt("vfx.aura-orbs", 3)));
    }

    /** vfx.aura-orb-cooldowns: an orb pops when an ability is ready again. */
    private boolean react() {
        return plugin.getConfig().getBoolean("vfx.aura-orb-cooldowns", true);
    }

    /** vfx.aura-orb-glow (1.45.0, off by default): a glowing outline around orbs (only with vfx.glow-outlines). */
    private boolean orbGlow() {
        return plugin.getConfig().getBoolean("vfx.aura-orb-glow", false) && plugin.getConfig().getBoolean("vfx.glow-outlines", true);
    }

    // ------------------------------------------------------------------ every 2 ticks

    /**
     * Called every 2 ticks (one run) for each player that has a power, in a world where powers are on.
     * @param vanished true if the player is hidden by a vanish plugin (see vanished)
     */
    public void tick(Player p, Power power, long tick, boolean vanished) {
        // 2.8.0: the orb at their side stays with a player who is invisible or vanished, but only they see it (hide)
        boolean hidden = !allowed() || !plugin.powers().orbOn(p)
                || p.isDead()
                || p.getGameMode() == GameMode.SPECTATOR
                || !beside() && (vanished || p.hasPotionEffect(PotionEffectType.INVISIBILITY));
        if (hidden) {
            remove(p);
            return;
        }
        if (beside()) tickBeside(p, power, tick, vanished);
        else tickCircle(p, power, tick);
    }

    /**
     * Looks at the player's three abilities (ready, recharging or asleep) and reacts to what changed since the last look:
     * one that was just cast starts a flare, one that is ready again makes its orb pop (with a chime only the player
     * hears), one that was just unlocked makes it pop bigger.
     */
    private void readCharges(Player p, Power power, State o, long tick, boolean react) {
        PowerManager pm = plugin.powers();
        int kills = pm.kills(p);
        boolean silenced = pm.silenceRemaining(p) > 0;
        boolean first = o.charge[0] == null;
        int chime = 0;
        for (int slot = 1; slot <= Power.SLOTS; slot++) {
            int s = slot - 1;
            int need = pm.requiredKills(power, slot);
            Charge c;
            if (kills < need || !pm.abilityEnabled(power, slot) || silenced) {
                // locked, turned off, or the player is silenced
                c = Charge.ASLEEP;
            } else {
                c = pm.remaining(p, slot) > 0 ? Charge.COOLING : Charge.READY;
            }
            Charge was = o.charge[s];
            o.charge[s] = c;
            if (first || was == c) continue;
            if (was == Charge.READY && c == Charge.COOLING) {
                // just cast (the orb at a player's side knows it already: cast)
                if (tick - o.flareAt > 3) startFlare(o, tick, Power.isUltimateSlot(slot));
            } else if (c == Charge.READY) {
                o.readyAt[s] = tick;
                if (was == Charge.ASLEEP && o.kills < need) {
                    // just unlocked (the unlock has its own sound and title)
                    o.wokeAt[s] = tick;
                } else {
                    // recharged, or the silence is over
                    chime = Math.max(chime, slot);
                }
            }
        }
        o.kills = kills;
        if (chime > 0 && react && plugin.getConfig().getBoolean("vfx.aura-orb-chime", true)) chime(p, chime);
    }

    /** A soft chime only the player hears: one of their abilities is ready again (the ultimate rings deeper). */
    private static void chime(Player p, int slot) {
        Location at = p.getLocation();
        if (Power.isUltimateSlot(slot)) {
            Sounds.playTo(p, at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.8f, 1.1f);
            Sounds.playTo(p, at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.3f);
        } else {
            Sounds.playTo(p, at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.9f, slot == 1 ? 1.5f : 1.75f);
        }
    }

    /** A cast begins at that run. */
    private static void startFlare(State o, long tick, boolean ult) {
        o.whirled = whirl(o, tick);
        o.flareAt = tick;
        o.ultFlare = ult;
    }

    /** How far into a cast's flare the orb is at run t: 0 = not at all, 1 = all the way (it goes out and comes back). */
    private static double flare(State o, double t) {
        double u = (t - o.flareAt) / (o.ultFlare ? ULT_FLARE : FLARE);
        return u <= 0 || u >= 1 ? 0 : Math.sin(Math.PI * u);
    }

    /** How much bigger an orb is at run t because its ability is ready again (1 = not at all): a short pop. */
    private static double popped(double t, long ready, long woke) {
        if (t >= woke && t <= woke + POP + 1) return 1.35;
        return t >= ready && t <= ready + POP ? 1.2 : 1;
    }

    /**
     * The power says something to its player (2.3.0, chat.FirstWords): the orb at their side swells a little with every
     * syllable (1 to 12 of them). Orbs that circle a player (vfx.aura-orb-style) don't.
     */
    public void speak(Player p, int syllables) {
        if (!(orbs.get(p.getUniqueId()) instanceof Beside o)) return;
        // its shape is sent every other run while it is lively (tickBeside): the pulse starts in one of those runs
        long from = o.run + 1;
        if (Math.floorMod(from + o.phase, 2) != 0) from++;
        o.talkFrom = from;
        o.talkTo = from + 4L * Math.max(1, Math.min(12, syllables));
    }

    /** How much bigger an orb is at run t because it is talking (1 = not at all): one soft pulse every 8 ticks. */
    private static double talking(Beside o, double t) {
        return t <= o.talkFrom || t >= o.talkTo ? 1 : 1 + 0.06 * (1 - Math.cos((t - o.talkFrom) * Math.PI / 2));
    }

    /** A little burst of light where an orb pops (a big one when its ability was just unlocked). */
    private void burst(Location at, Theme t, boolean woke) {
        if (woke) {
            plugin.displays().flash(at, t.accent(), 0.7f, 6);
            plugin.displays().burst(at, t, 8, 0.9, 9);
        } else {
            plugin.displays().burst(at, t, 4, 0.45, 7);
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * True if the player is hidden by a vanish plugin (SuperVanish, PremiumVanish, EssentialsX... mark them "vanished")
     * or some other player can't see them. Their orbs and sparks would give them away, so those are not shown.
     */
    public boolean vanished(Player p) {
        for (MetadataValue v : p.getMetadata("vanished")) {
            if (v.asBoolean()) return true;
        }
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other != p && !other.canSee(p)) return true;
        }
        return plugin.combat().hidden(p);
    }

    /** True if something removed an orb, or it is in another world or far away (a teleport): then it is made again. */
    private static boolean broken(State o, Location feet) {
        for (ItemDisplay d : o.displays) {
            if (!d.isValid() || !d.getWorld().equals(feet.getWorld()) || d.getLocation().distanceSquared(feet) > 144) return true;
        }
        return false;
    }

    /** A new orb: a speck in the middle of the player, turned like the orb will be, that flies out to its place (BIRTH). */
    private ItemDisplay speck(Player p, Power power, Location feet, Quaternionf turned) {
        ItemDisplay d = plugin.displays().orb(feet, power, 0.001f, 0, turned);
        // Displays.orb outlines it in the power's colour; these don't glow unless vfx.aura-orb-glow is on
        if (!orbGlow()) d.setGlowing(false);
        // (for one that rides them, seen from the top of their head)
        d.setTransformation(new Transformation(new Vector3f(0f, (float) (p.getHeight() * (beside() ? -0.45 : 0.55)), 0f), turned,
                new Vector3f(0.001f, 0.001f, 0.001f), new Quaternionf()));
        return d;
    }

    public void remove(Player p) {
        State o = orbs.remove(p.getUniqueId());
        if (o == null) return;
        for (ItemDisplay d : o.displays) plugin.displays().remove(d);
    }

    public void removeAll() {
        for (State o : orbs.values()) {
            for (ItemDisplay d : o.displays) plugin.displays().remove(d);
        }
        orbs.clear();
    }

    // ------------------------------------------------------------------ one orb at the player's side (2.2.0, rides them since 2.8.0)

    /** How far in front of the player's middle everybody else sees the orb, in blocks: right beside the shoulder. */
    private static final double FRONT = -0.1;

    /**
     * Where a player sees their own orb (vfx.aura-orb-own-view), from their eyes: to the side, up and in front, in blocks, and how
     * big it is there compared to the others' view of it. That is the upper corner of their view, out of the way of the crosshair.
     */
    private static final double OWN_SIDE = 1.42;
    private static final double OWN_UP = 0.62;
    private static final double OWN_FRONT = 1.55;
    private static final double OWN_SIZE = 0.62;

    /** Room an orb needs between its middle and a wall, in blocks. */
    private static final double ROOM = 0.28;

    /** Runs between two shapes of the orb while nothing happens: every game glides it from one to the next. */
    private static final int CALM = 5;

    /** Ticks a game takes to turn the orb after its player, and to bring it after somebody else. */
    private static final int TURN = Displays.WITH_THEM;

    /** Where and how big the orb is in one run: which side, how far out, how high up from the feet, its size, and if it pops. */
    private record Pose(int hand, double out, double up, float size, boolean react) {}

    /**
     * The orb at a player's side: `shared` is what everybody else sees, right beside the shoulder. `own` is what the player sees
     * (null = the same as everybody else): in the corner of their view, also in first person.
     * <p>
     * 2.8.0: in the player's own game what they see of it rides them (Riding), so it moves with them every frame. What is left to do
     * is to turn it the way the player looks and to give it its place as a part of its shape. Until 2.7.0 the orbs were sent after the
     * player, ahead of where they were by a guess: they trailed behind or shook, and were made anew after a teleport.
     */
    private static final class Beside extends State {
        final ItemDisplay shared;
        final ItemDisplay own;
        /** A number of its own (0 to 9), so that not every orb on the server is sent its shape in the same tick. */
        final int phase;
        /** Where the player's own one is for the server, and which way it is turned. */
        Location base;
        float yaw = Float.NaN;
        /** Where the shared one was sent last. */
        Location at;
        /** Which way up or down the player looked when their own orb got its last shape. */
        float pitch;
        /** How far out the two could go before a wall, 0 to 1. */
        double free = 1;
        double ownFree = 1;
        /** For how many more runs the player's game is told again that it rides them. */
        int seat = 4;
        /** The last run, and how the orb was in it. */
        long run;
        Pose pose;
        /** What it was last sent. */
        double out = -1;
        double up = -1;
        double sentFree = 1;
        double sentOwnFree = 1;
        boolean glowing;
        int glowRgb;
        /** Whom the shared one is hidden from, because they can't see the player. */
        final java.util.Set<UUID> unseen = new java.util.HashSet<>();
        boolean invisible;
        /** The runs in which it talks (speak). */
        long talkFrom = LONG_AGO;
        long talkTo = LONG_AGO;

        Beside(Power power, ItemDisplay shared, ItemDisplay own, Location base, long born, int phase) {
            super(power, own == null ? List.of(shared) : List.of(shared, own), born);
            this.shared = shared;
            this.own = own;
            this.phase = phase;
            this.base = base;
            // Displays.orb gives it an outline in the power's colour only while vfx.glow-outlines is on (see speck)
            this.glowing = shared.isGlowing();
            this.glowRgb = glowing ? power.theme().rawPrimary().asRGB() : -1;
        }
    }

    /** Sends the message that lets an orb ride (null until the first orb, or for good if this server can't: see rides). */
    private Riding riding;
    private boolean asked;

    /** True if orbs ride their players on this server. */
    private boolean rides(Player anyone) {
        if (!asked) {
            asked = true;
            riding = Riding.create(anyone, plugin.getLogger());
        }
        return riding != null;
    }

    /** One run of the orb at a player's side. */
    private void tickBeside(Player p, Power power, long tick, boolean vanished) {
        Location feet = p.getLocation();
        float pitch = feet.getPitch();
        feet.setPitch(0f);
        // (where a game puts what rides a player: on top of their head)
        Location base = feet.clone().add(0, p.getHeight(), 0);
        boolean react = react();
        Pose f = pose(p, react);
        boolean ownView = plugin.powers().orbView(p);
        State was = orbs.get(p.getUniqueId());
        Beside o;
        if (was instanceof Beside b && b.power == power && (b.own != null) == ownView && there(b, feet)) {
            o = b;
        } else {
            // something took it away, or they are in another world: it is back at once, without flying out of them again
            boolean again = was instanceof Beside && was.power == power;
            remove(p);
            o = appear(p, power, base, again ? tick - BIRTH - 1 : tick, ownView, f);
            if (again) {
                System.arraycopy(was.charge, 0, o.charge, 0, was.charge.length);
                System.arraycopy(was.readyAt, 0, o.readyAt, 0, was.readyAt.length);
                System.arraycopy(was.wokeAt, 0, o.wokeAt, 0, was.wokeAt.length);
                o.kills = was.kills;
                o.flareAt = was.flareAt;
                o.ultFlare = was.ultFlare;
                shape(p, o, tick, 1, f, pitch);
            }
        }
        o.run = tick;
        o.pose = f;
        // every 4 ticks (every other run): a look at their abilities
        if (tick % 2 == 0 || o.charge[0] == null) readCharges(p, power, o, tick, react);

        ride(p, o, base, tick);
        if (tick % 5 == 0 || tick == o.born) hide(p, o);
        if (tick == o.born + 1) shape(p, o, tick + BIRTH, BIRTH * 2, f, pitch);
        if (tick <= o.born + BIRTH) return;

        // its shape (its place next to the player and its size): at once when something happens, else now and then
        o.free = free(feet.clone().add(0, f.up(), 0), feet.getYaw(), 0, f.hand() * f.out(), 0, FRONT);
        if (o.own != null) o.ownFree = free(p.getEyeLocation(), feet.getYaw(), pitch, f.hand() * OWN_SIDE, OWN_UP, OWN_FRONT);
        long ready = react ? latest(o.readyAt) : LONG_AGO;
        boolean lively = tick < o.flareAt + (o.ultFlare ? ULT_FLARE : FLARE) || tick <= ready + 5 || tick <= o.talkTo;
        int every = plugin.displays().load() >= 1 ? 2 : 1;
        int step = (lively ? 2 : CALM) * every;
        if (o.flareAt == tick || ready == tick) {
            shape(p, o, tick + 1.5, 3, f, pitch);
        } else if (Math.abs(f.out() - o.out) + Math.abs(f.up() - o.up) > 0.02 || Math.abs(o.free - o.sentFree) > 0.04) {
            // they sneak, swim, fly with an elytra, or stand up again, or a wall is in the way
            shape(p, o, tick + 2, 4, f, pitch);
        } else if (o.own != null && (Math.abs(pitch - o.pitch) > 1.5f || Math.abs(o.ownFree - o.sentOwnFree) > 0.03)) {
            // they look up or down: only their own orb follows that
            shapeOwn(p, o, tick + 1.5, TURN, f, pitch);
        } else if ((tick + o.phase) % step == 0) {
            shape(p, o, tick + step, step * 2, f, pitch);
        }

        Theme t = power.theme();
        // (light that everybody sees would give away a player who is invisible or vanished)
        if (vanished || o.invisible) return;
        if (ready == tick && plugin.powers().particles(p)) burst(around(feet, place(o, tick + 1.5, f)), t, latest(o.wokeAt) == tick);
        // while the player runs or flies it leaves a stream of light behind (none while the server is overloaded)
        if (o.speed > 0.15 && tick % (o.speed > 0.35 ? 1 : 2) == 0 && streams(p)) {
            plugin.displays().sprite(t, around(feet, place(o, tick, f)), tick % 4 < 2 ? t.primary() : t.accent(), 170, 0.12f, 8);
        }
    }

    /** True if this player's orb leaves light behind it: a part of the light around them, which they can turn off (/power particles). */
    private boolean streams(Player p) {
        return plugin.displays().load() < 2 && plugin.powers().particles(p);
    }

    /** True if both orbs are still there. (How far away they are doesn't matter: see follow and ride.) */
    private static boolean there(Beside o, Location feet) {
        for (ItemDisplay d : o.displays) if (!d.isValid() || !d.getWorld().equals(feet.getWorld())) return false;
        return true;
    }

    /**
     * What everybody else sees goes where the player goes. A game doesn't show another player where the server says, but glides them
     * there in 3 steps, and a display in as many as it is told to: with 3 (TURN) the two always move the same way, so the orb stays at
     * the shoulder however fast they are. (No guess where they will be next: that is what made it shake until 2.7.0.)
     */
    private static void follow(Beside o, Location base) {
        if (o.at != null && o.at.distanceSquared(base) < 1e-6 && turned(o.at.getYaw(), base.getYaw()) < 0.7f) return;
        o.shared.teleport(base);
        o.at = base;
    }

    /** How many degrees there are between two directions. */
    private static float turned(float a, float b) {
        return Math.abs(((b - a) % 360 + 540) % 360 - 180);
    }

    /**
     * The orb that the player themself sees rides them in their own game. For the server it only has to be somewhere close, and turned
     * the way they look. Their game is told now and then that it rides them, and at once after something changed.
     */
    private void ride(Player p, Beside o, Location base, long tick) {
        o.speed = o.lastSeen == null ? 0 : Math.min(3, Math.hypot(base.getX() - o.lastSeen.getX(), base.getZ() - o.lastSeen.getZ()) / 2);
        o.lastSeen = base;
        follow(o, base);
        boolean rides = rides(p);
        if (o.own != null) {
            double mx = base.getX() - o.base.getX();
            double mz = base.getZ() - o.base.getZ();
            if (!rides || mx * mx + mz * mz > 16 || Math.abs(base.getY() - o.base.getY()) > 4) {
                o.own.teleport(base);
                o.base = base;
                o.yaw = base.getYaw();
            } else if (Float.isNaN(o.yaw) || turned(o.yaw, base.getYaw()) > 0.7f) {
                o.own.setRotation(base.getYaw(), 0f);
                o.yaw = base.getYaw();
            }
        }
        if (!rides || o.seat <= 0 && (tick + o.phase) % 15 != 0) return;
        if (o.seat > 0) o.seat--;
        if (plugin.particleView().active(p)) return;
        try {
            // (nobody else hears of it: Minecraft doesn't show the name of a player whom something rides)
            riding.sit(p, List.of(o.own != null ? o.own : o.shared), List.of(p));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "The orb that players see of themselves can't ride them, so it is moved after them instead", ex);
            riding = null;
        }
    }

    /** Somebody begins to see an orb. If it is their own, their game has to hear that it rides them (PlayerListener). */
    public void seenBy(Player who, Entity e) {
        Displays.Look look = plugin.displays().look(e);
        if (look != null && look.rides() == who && orbs.get(who.getUniqueId()) instanceof Beside o) o.seat = Math.max(o.seat, 3);
    }

    /** The orb must not give away a player who is invisible or vanished: whoever can't see them doesn't see it either. */
    private void hide(Player p, Beside o) {
        boolean invisible = p.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (invisible != o.invisible) {
            o.invisible = invisible;
            o.shared.setVisibleByDefault(!invisible);
            // (without an orb of their own the player goes on seeing this one)
            if (o.own == null) p.showEntity(plugin, o.shared);
        }
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other == p) continue;
            boolean sees = other.canSee(p) && !plugin.combat().hidden(p);
            if (!sees && o.unseen.add(other.getUniqueId())) other.hideEntity(plugin, o.shared);
            else if (sees && o.unseen.remove(other.getUniqueId())) other.showEntity(plugin, o.shared);
        }
    }

    /**
     * How much of the way to its place an orb can go before it is in a wall, 0.12 to 1.
     * @param from where it comes from
     * @param side to the left, up, front: its place from there, as the player sees it
     */
    private static double free(Location from, float yaw, float pitch, double side, double up, double front) {
        Vector3f v = new Vector3f((float) side, (float) up, (float) front).rotateX((float) Math.toRadians(pitch))
                .rotateY((float) Math.toRadians(-yaw));
        double length = v.length();
        if (length < 1e-3 || from.getWorld() == null) return 1;
        org.bukkit.util.RayTraceResult hit = from.getWorld().rayTraceBlocks(from, new org.bukkit.util.Vector(v.x, v.y, v.z), length + ROOM,
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (hit == null) return 1;
        return clamp((hit.getHitPosition().distance(from.toVector()) - ROOM) / length, 0.12, 1);
    }

    /** Where the orb belongs right now: lower while the player sneaks, swims or flies with an elytra, further out for a giant. */
    private Pose pose(Player p, boolean react) {
        double out = distance() * clamp(p.getWidth() / 0.6, 0.5, 4) * (p.isSneaking() ? 0.85 : 1);
        return new Pose(hand(), out, height() * p.getHeight() / 1.8, size(), react);
    }

    /** Makes the orb for a player's side. */
    private Beside appear(Player p, Power power, Location base, long born, boolean ownView, Pose f) {
        ItemDisplay shared = speck(p, power, base, facing(power, f.hand()));
        ItemDisplay own = null;
        shared.setTeleportDuration(TURN);
        plugin.displays().rides(shared, p);
        if (ownView) {
            own = speck(p, power, base, facing(power, f.hand()));
            own.setTeleportDuration(TURN);
            plugin.displays().rides(own, p);
            // the player doesn't see the first one, and nobody but the player sees the second one
            p.hideEntity(plugin, shared);
            own.setVisibleByDefault(false);
            p.showEntity(plugin, own);
        }
        Beside o = new Beside(power, shared, own, base, born, Math.floorMod(p.getUniqueId().hashCode(), 10));
        orbs.put(p.getUniqueId(), o);
        return o;
    }

    /**
     * Where the orb is at run t for everybody else, from the player's feet: x = to their left, y = up, z = in front of them. It
     * bobs up and down a little, and a cast throws it forward.
     */
    private static Vector3f place(Beside o, double t, Pose f) {
        double flare = flare(o, t);
        double up = f.up() + 0.05 * Math.sin(t * 0.21) + (o.ultFlare ? 0.25 : 0.05) * flare;
        double front = FRONT * o.free + (o.ultFlare ? 0.55 : 0.3) * flare;
        return new Vector3f((float) (f.hand() * f.out() * o.free), (float) up, (float) front);
    }

    /** Such a place next to a player (see place) in the world, turned the way they look. */
    private static Location around(Location feet, Vector3f v) {
        double a = Math.toRadians(feet.getYaw());
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        return new Location(feet.getWorld(), feet.getX() + v.x * cos - v.z * sin, feet.getY() + v.y,
                feet.getZ() + v.x * sin + v.z * cos);
    }

    /**
     * How an orb is turned next to its player. The front of every design (sounds/orbs.html) points forward by itself. These
     * three are drawn from the side, so they get a quarter turn: the lamp's spout, the wave and the
     * hammer's head point forward. (The preview on that page has the same turns: Worn.facing.) The orbs of abilities get
     * them too (Displays.facing).
     */
    static Quaternionf facing(Power power, int hand) {
        float quarter = (float) (Math.PI / 2);
        return switch (power) {
            case DJINN, TORRENT -> new Quaternionf().rotateY(-quarter);
            // the side with the rune points away from the player
            case ODINSON -> new Quaternionf().rotateY(quarter * hand);
            default -> new Quaternionf();
        };
    }

    /** How big an orb is at run t compared to its usual size. */
    private static double grow(Beside o, double t, Pose f) {
        double grow = (1 + (o.ultFlare ? 0.5 : 0.25) * flare(o, t)) * talking(o, t);
        return f.react() ? grow * popped(t, latest(o.readyAt), latest(o.wokeAt)) : grow;
    }

    /** Gives both orbs their shape at run t and lets every game glide them there over `ticks` ticks. */
    private void shape(Player p, Beside o, double t, int ticks, Pose f, float pitch) {
        float scale = (float) (f.size() * grow(o, t, f));
        o.out = f.out();
        o.up = f.up();
        o.sentFree = o.free;
        Vector3f at = place(o, t, f);
        at.y -= (float) p.getHeight();
        send(o.shared, at, facing(o.power, f.hand()), scale, ticks);
        if (o.own != null) shapeOwn(p, o, t, ticks, f, pitch);
        boolean glow = orbGlow();
        Color outline = o.power.theme().rawPrimary();
        for (ItemDisplay d : o.displays) {
            if (glow != o.glowing) d.setGlowing(glow);
            if (glow && outline.asRGB() != o.glowRgb) d.setGlowColorOverride(outline);
        }
        o.glowing = glow;
        if (glow) o.glowRgb = outline.asRGB();
    }

    /**
     * The same for the player's own view of it: always at the same spot in the corner of their view, whichever way they look. If a
     * wall is in the way it comes closer and gets smaller by as much, so to them it looks as if nothing had changed. A cast throws
     * it towards what they aim at.
     */
    private static void shapeOwn(Player p, Beside o, double t, int ticks, Pose f, float pitch) {
        double flare = flare(o, t) * (o.ultFlare ? 1 : 0.6);
        double k = o.ownFree;
        o.pitch = pitch;
        o.sentOwnFree = k;
        float turn = (float) Math.toRadians(pitch);
        double far = 1 + 0.9 * flare;
        Vector3f at = new Vector3f((float) (f.hand() * (OWN_SIDE - 0.95 * flare)), (float) (OWN_UP + 0.035 * Math.sin(t * 0.21) - 0.3 * flare),
                (float) (OWN_FRONT * far)).mul((float) k).rotateX(turn);
        at.y += (float) (p.getEyeHeight() - p.getHeight());
        send(o.own, at, new Quaternionf().rotationX(turn).mul(facing(o.power, f.hand())), (float) (f.size() * OWN_SIZE * grow(o, t, f) * k), ticks);
    }

    private static void send(ItemDisplay d, Vector3f at, Quaternionf turned, float scale, int ticks) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(at, turned, new Vector3f(scale, scale, scale), new Quaternionf()));
    }

    /** The last of these runs. */
    private static long latest(long[] runs) {
        long last = LONG_AGO;
        for (long run : runs) last = Math.max(last, run);
        return last;
    }

    /**
     * A player casts an ability: the orb at their side flies forward for a moment.
     * @return false if they have no orb at their side (it is hidden or turned off, or orbs circle them instead)
     */
    public boolean cast(Player p, boolean ultimate) {
        if (!(orbs.get(p.getUniqueId()) instanceof Beside o)) return false;
        startFlare(o, o.run + 1, ultimate);
        return true;
    }

    /** Where the orb at a player's side is right now for everybody else, or null if they have none (see cast). */
    public Location orbAt(Player p) {
        if (!(orbs.get(p.getUniqueId()) instanceof Beside o) || o.pose == null || o.invisible) return null;
        return around(p.getLocation(), place(o, o.run, o.pose));
    }

    // ------------------------------------------------------------------ orbs that circle the player (vfx.aura-orb-style: circle)

    /** Ticks between two follows of the player (every other run). The client glides circling orbs over them. */
    private static final int FOLLOW_TICKS = 4;

    /** Circling orbs are sent to where the player will be this many ticks later if they keep going, so they keep up. */
    private static final double CIRCLE_LEAD = 3.0;

    /** The orbs that circle one player. */
    private static final class Circle extends State {
        final Orbit orbit;
        /** Where the orbs were last sent (where the player was heading): they are only sent again when that changes. */
        Location anchor;
        /** The player's feet at the last follow, to tell how fast they move. */
        Location last;
        /** Per orb: how far it has turned around itself, the run that was for, and what glow it was last sent. */
        final float[] turn;
        final double[] turnedAt;
        final boolean[] glowing;
        final int[] glowRgb;

        Circle(Power power, List<ItemDisplay> displays, Location feet, long born) {
            super(power, displays, born);
            this.orbit = Orbit.of(power);
            this.anchor = feet;
            this.last = feet;
            int n = displays.size();
            turn = new float[n];
            turnedAt = new double[n];
            glowing = new boolean[n];
            glowRgb = new int[n];
            for (int i = 0; i < n; i++) {
                turn[i] = i;
                turnedAt[i] = born;
                glowing[i] = displays.get(i).isGlowing();
                glowRgb[i] = glowing[i] ? power.theme().rawPrimary().asRGB() : -1;
            }
        }
    }

    /** What is the same for every circling orb of one player in one run. */
    private record Frame(double dist, double height, double center, float size, boolean sneaking, boolean react,
                         boolean glow) {}

    /** One run of the orbs that circle a player. */
    private void tickCircle(Player p, Power power, long tick) {
        Location feet = p.getLocation();
        feet.setYaw(0f);
        feet.setPitch(0f);
        int count = count();
        Circle o;
        if (orbs.get(p.getUniqueId()) instanceof Circle c && c.power == power && c.displays.size() == count && !broken(c, feet)) {
            o = c;
        } else {
            remove(p);
            o = appear(p, power, count, feet, tick);
        }
        boolean react = react();
        // the orbs circle the middle of the body: lower while sneaking, swimming or flying with an elytra
        double height = p.getHeight();
        Frame f = new Frame(distance(), height, height * 0.55, size(), p.isSneaking(), react, orbGlow());
        // every 4 ticks (every other run): after the player, and a look at their abilities. Every move is sent to every
        // player nearby, so following every 2 ticks was a big part of the lag where many players stand together.
        if (tick % 2 == 0) follow(o, feet);
        if (tick % 2 == 0 || o.charge[0] == null) readCharges(p, power, o, tick, react);

        int load = plugin.displays().load();
        Theme t = power.theme();
        List<ItemDisplay> list = o.displays;
        int n = list.size();
        // runs between two steps of one orb (twice as long while the server is busy, see Displays.load)
        int step = o.orbit.step() * (load >= 1 ? 2 : 1);
        boolean birth = tick == o.born + 1;
        boolean flyingOut = tick <= o.born + BIRTH;
        // while the player runs or flies, every orb alike leaves a stream of light behind (none while the server is
        // overloaded)
        boolean trails = !flyingOut && o.speed > 0.15 && streams(p);
        int trailEvery = o.speed > 0.35 ? 3 : 6;
        if (o.orbit == Orbit.VOID) trailEvery = Math.max(2, trailEvery / 2);
        for (int i = 0; i < n; i++) {
            ItemDisplay d = list.get(i);
            int s = slotOf(i) - 1;
            double target;
            int ticks;
            if (birth) {
                // out of the middle of the player to their places
                target = tick + BIRTH;
                ticks = BIRTH * 2;
            } else if (flyingOut) {
                target = -1;
                ticks = 0;
            } else if (o.flareAt == tick || (react && (o.readyAt[s] == tick || o.wokeAt[s] == tick))) {
                // a cast, or its ability is ready again: at once
                target = tick + 1.5;
                ticks = 3;
            } else if ((tick + i) % step == 0) {
                // the next step of its flight: the client glides it there until the step after
                target = tick + step;
                ticks = step * 2;
            } else {
                target = -1;
                ticks = 0;
            }
            if (target >= 0) fly(o, d, i, n, target, ticks, f, t);
            if (react && o.readyAt[s] == tick && !flyingOut) {
                Vector3f at = flight(o, i, n, tick + 1.5, f);
                if (plugin.powers().particles(p)) burst(feet.clone().add(at.x, at.y, at.z), t, o.wokeAt[s] == tick);
            }
            if (trails && (tick + i) % trailEvery == 0) {
                Vector3f at = flight(o, i, n, tick, f);
                plugin.displays().sprite(t, feet.clone().add(at.x, at.y, at.z), i % 2 == 0 ? t.primary() : t.accent(), 170,
                        0.12f, 8);
            }
        }
    }

    /**
     * Sends circling orbs after the player: to where they will be CIRCLE_LEAD ticks from now if they keep going (their speed
     * over the last 4 ticks), so the orbs arrive together with them instead of trailing behind.
     */
    private static void follow(Circle o, Location feet) {
        double vx = (feet.getX() - o.last.getX()) / FOLLOW_TICKS;
        double vy = (feet.getY() - o.last.getY()) / FOLLOW_TICKS;
        double vz = (feet.getZ() - o.last.getZ()) / FOLLOW_TICKS;
        o.last = feet.clone();
        double flat = Math.sqrt(vx * vx + vz * vz);
        // more than 3 blocks a tick is a teleport, not a run: no guessing then
        if (flat > 3 || Math.abs(vy) > 3) {
            vx = 0;
            vy = 0;
            vz = 0;
            flat = 0;
        }
        o.speed = flat;
        // up and down only a little (a jump turns around fast)
        Location to = feet.clone().add(clamp(vx * CIRCLE_LEAD, -4, 4), clamp(vy * 1.5, -0.6, 0.6),
                clamp(vz * CIRCLE_LEAD, -4, 4));
        if (o.anchor.distanceSquared(to) < 1.0E-4) return;
        o.anchor = to;
        for (ItemDisplay d : o.displays) d.teleport(to);
    }

    /** How far casts have whirled circling orbs further around by run t: each cast adds a turn that eases in. */
    private static double whirl(State o, double t) {
        double u = clamp((t - o.flareAt) / (o.ultFlare ? ULT_FLARE : FLARE), 0, 1);
        return o.whirled + (o.ultFlare ? 2.4 : 0.9) * (1 - (1 - u) * (1 - u));
    }

    /**
     * Gives circling orb i its shape at run `target` and lets the client glide it there over `ticks` ticks. 1.45.4: every
     * orb looks the same whatever its ability does: the same size, path, pace and full light (and with vfx.aura-orb-glow
     * the same glow).
     */
    private static void fly(Circle o, ItemDisplay d, int i, int n, double target, int ticks, Frame f, Theme t) {
        // it turns around itself, every orb at the same pace
        double rate = 0.2;
        o.turn[i] += (float) (rate * Math.max(0, target - o.turnedAt[i]));
        o.turnedAt[i] = target;
        Quaternionf rot = new Quaternionf().rotateY(o.turn[i]).rotateX((float) (0.3 * Math.sin(target * 0.1 + i)));
        // gently breathing, with a short pop when its ability is ready again
        int s = slotOf(i) - 1;
        double grow = 1 + 0.04 * Math.sin(target * 0.2 + i);
        if (f.react()) grow *= popped(target, o.readyAt[s], o.wokeAt[s]);
        float scale = (float) (f.size() * grow);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(new Transformation(flight(o, i, n, target, f), rot, new Vector3f(scale, scale, scale),
                new Quaternionf()));
        boolean glow = f.glow();
        if (glow != o.glowing[i]) {
            d.setGlowing(glow);
            o.glowing[i] = glow;
        }
        if (glow) {
            Color color = t.rawPrimary();
            int rgb = color.asRGB();
            if (rgb != o.glowRgb[i]) {
                d.setGlowColorOverride(color);
                o.glowRgb[i] = rgb;
            }
        }
    }

    /**
     * Where circling orb i is at run t, from the player's feet: its power's pattern, a cast's flare and sneaking (tucked
     * in). 1.45.4: every orb stays on the pattern whatever its ability does.
     */
    private static Vector3f flight(Circle o, int i, int n, double t, Frame f) {
        Vector3f at = o.orbit.at(i, n, t, f.dist(), f.height(), whirl(o, t));
        double flare = flare(o, t);
        double out = (f.sneaking() ? 0.78 : 1.0) * (1 + (o.ultFlare ? 0.85 : 0.5) * flare);
        double y = at.y + (o.ultFlare ? 0.75 : 0.12) * flare;
        return new Vector3f((float) (at.x * out), (float) (f.center() + y), (float) (at.z * out));
    }

    /** The ability circling orb i stands for: 1, 2, 3 (the ultimate), then again. */
    private static int slotOf(int i) {
        return i % Power.SLOTS + 1;
    }

    /** Makes the orbs that circle a player. */
    private Circle appear(Player p, Power power, int count, Location feet, long tick) {
        List<ItemDisplay> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemDisplay d = speck(p, power, feet, new Quaternionf());
            d.setTeleportDuration(FOLLOW_TICKS);
            list.add(d);
        }
        Circle o = new Circle(power, list, feet.clone(), tick);
        orbs.put(p.getUniqueId(), o);
        return o;
    }
}
