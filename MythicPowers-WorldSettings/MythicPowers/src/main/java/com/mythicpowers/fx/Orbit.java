package com.mythicpowers.fx;

import com.mythicpowers.power.Power;
import org.joml.Vector3f;

/**
 * How a power's orbs fly around its player (1.37.0). Since 2.2.0 only with vfx.aura-orb-style: circle: everyone has one orb
 * that floats at their side now, and that one doesn't circle or spin (see Aura).
 *
 * Every power has its own pattern, picked to fit it: Seraph's orbs are a halo over its head, Zephyr's a little tornado,
 * Aeon's a figure eight, Void's a wide tilted ring that breathes in and out. Aura asks at(...) where each orb is and adds
 * what the orb's ability is doing.
 *
 * An orb gets its next place every step() runs of the HUD task (2 ticks each) and the client glides it there in a
 * straight line, so nothing in here wiggles faster than a few steps: the calm patterns use 3 or 4 runs per step, the
 * fast ones 2.
 */
public enum Orbit {

    RING("Ring", "a steady circle around you, each orb bobbing gently", 3),
    HALO("Halo", "a slow halo that circles above your head", 4),
    TILT("Tilted Ring", "a tilted ring whose tilt slowly turns, like the ring of a planet", 3),
    ATOM("Atom", "each orb on its own tilted path, like electrons around an atom", 2),
    TORNADO("Tornado", "they rise and fall in turn as they circle you, wider at the top, like a whirlwind", 3),
    WAVE("Wave", "they roll up and down as they circle you, like water in a wave", 3),
    INFINITY("Infinity", "a figure eight: up on two sides of you and down on the other two", 3),
    COMET("Comet", "oval swoops: fast when they pass close to you, slow when they swing far out", 3),
    SWARM("Swarm", "a restless swarm that buzzes around you on wandering paths", 2),
    PETALS("Petals", "they swoop out and back in like the petals of a flower", 3),
    PULSE("Heartbeat", "the whole ring breathes in and out together, like a beating heart", 3),
    RIPPLE("Sound Wave", "each orb pulses outward in turn, like a sound wave going round you", 3),
    SHADE("Shade", "a slow, low circle around your knees, like creeping shadows", 4),
    SQUARE("Grid", "a square path with sharp corners, like a machine", 3),
    PRISM("Prism", "a six-sided crystal path whose corners go up and down in turn", 3),
    FLICKER("Flame", "they dance like flames: quick little hops as they circle you", 2),
    SNOW("Snowfall", "a wide, slow drift up and down, like falling snow", 4),
    GRAVITY("Gravity Well", "they spiral in close, speed up and get flung back out, each at its own distance", 3),
    STORM("Storm", "a fast ring that tilts and wobbles, like a spinning storm", 2),
    BLADES("Blades", "a wide, fast, flat spin, like whirling blades", 2),
    BUBBLE("Bubbles", "they bounce up and down like bubbles in a flask", 3),
    MOONS("Moons", "each orb at its own distance and speed, like moons: the inner ones are fastest", 3),
    VOID("Event Horizon", "a wide, tilted ring that breathes in and out, as if something pulls at it", 3);

    private static final double TAU = Math.PI * 2;

    private final String label;
    private final String description;
    private final int step;

    Orbit(String label, String description, int step) {
        this.label = label;
        this.description = description;
        this.step = step;
    }

    /** The pattern's name, like "Tornado". */
    public String label() { return label; }

    /** What the pattern looks like, in plain words (for /power info and the guide). */
    public String description() { return description; }

    /** The description as a sentence: "A slow halo that circles above your head." */
    public String sentence() {
        return Character.toUpperCase(description.charAt(0)) + description.substring(1) + ".";
    }

    /** Runs (2 ticks each) between two steps of one orb: 2 for the fast patterns, 3 or 4 for the calm ones. */
    public int step() { return step; }

    /** The pattern each power's orbs fly in. */
    public static Orbit of(Power power) {
        return switch (power) {
            case EREBUS -> VOID;
            case STARFALL, FENRIR -> COMET;
            case UMBRA -> TILT;
            case PANDORA, MIASMA -> SWARM;
            case AEON -> INFINITY;
            case ODINSON, VOLT -> STORM;
            case DJINN, ZEPHYR -> TORNADO;
            case CIPHER -> SQUARE;
            case ASHBORN, EMBER -> FLICKER;
            case TENGU -> BLADES;
            case DRAKON, TORRENT -> WAVE;
            case REAPER, WRAITH -> SHADE;
            case SERAPH -> HALO;
            case NIGHTFALL -> MOONS;
            case GRAVITON -> GRAVITY;
            case GRIMOIRE -> ATOM;
            case ECHO -> RIPPLE;
            case ALCHEMIST -> BUBBLE;
            case VAMPIRE -> PULSE;
            case GEODE -> PRISM;
            case GLACIER -> SNOW;
            case BRAMBLE -> PETALS;
            case TREMOR -> RING;
        };
    }

    /**
     * Where orb i of n is at run t of the HUD task, seen from the middle of the player's body (y = 0 is about their
     * waist), before anything its ability does is added.
     * @param d    how far out the orbs fly (vfx.aura-orb-distance)
     * @param h    how tall the player is right now (lower while sneaking, swimming or flying with an elytra)
     * @param spin how far casts have whirled the orbs further around, in radians
     */
    public Vector3f at(int i, int n, double t, double d, double h, double spin) {
        n = Math.max(1, n);
        // the orb's own place in the ring
        double ph = i * TAU / n;
        double a;
        double r = d;
        double y;
        switch (this) {
            case HALO -> {
                // just over the head, whatever the player is doing
                a = 0.07 * t + ph + spin;
                r = d * 0.62;
                y = 0.45 * h + 0.12 + 0.04 * Math.sin(0.1 * t + i);
            }
            case TILT -> {
                a = 0.11 * t + ph + spin;
                // the high side of the ring slowly travels around
                y = d * 0.5 * Math.sin(a - 0.03 * t);
            }
            case ATOM -> {
                // each orb circles on its own plane, tilted 60 degrees and facing its own way (slowly turning)
                double tilt = 1.05;
                double face = ph + 0.02 * t;
                double b = 0.17 * t + i * 2.2 + spin;
                double cb = Math.cos(b), sb = Math.sin(b);
                double x = cb * Math.cos(face) - sb * Math.sin(face) * Math.cos(tilt);
                double z = cb * Math.sin(face) + sb * Math.cos(face) * Math.cos(tilt);
                return vec(d * x, d * 0.85 * sb * Math.sin(tilt), d * z);
            }
            case TORNADO -> {
                a = 0.13 * t + ph + spin;
                // -1 = low, 1 = high: one orb after the other, and wider at the top
                double up = Math.sin(0.08 * t + ph);
                y = 0.55 * up;
                r = d * (1 + 0.25 * up);
            }
            case WAVE -> {
                a = 0.09 * t + ph + spin;
                // like water in a wave, each orb rolls around a small upright circle as it goes
                double roll = 0.22 * t + i * 2.1;
                y = 0.22 * Math.sin(roll);
                r = d + 0.18 * Math.cos(roll);
            }
            case INFINITY -> {
                a = 0.1 * t + ph + spin;
                y = 0.42 * Math.sin(2 * a);
            }
            case COMET -> {
                // an oval around the player: fastest where it passes closest (like a comet round the sun)
                double th = 0.11 * t + ph;
                a = th + 0.55 * Math.sin(th) + 0.015 * t + spin;
                r = d * (1 - 0.38 * Math.cos(th));
                y = 0.18 * Math.sin(th);
            }
            case SWARM -> {
                // every orb has its own speed and wanders in and out, up and down
                double own = 1 + 0.35 * Math.sin(i * 2.399);
                a = 0.1 * own * t + ph + 0.7 * Math.sin(0.09 * t + i * 1.3) + spin;
                r = d * (0.85 + 0.3 * Math.sin(0.17 * t + i * 2.1));
                y = 0.38 * Math.sin(0.13 * t + i * 2.7) + 0.12 * Math.sin(0.31 * t + i);
            }
            case PETALS -> {
                a = 0.065 * t + ph + spin;
                // 4 petals (3 when there are 4, 8 or 12 orbs, so they don't all swoop at once)
                int lobes = n % 4 == 0 ? 3 : 4;
                double petal = Math.cos(lobes * a);
                r = d * (0.78 + 0.32 * petal);
                y = 0.12 * petal;
            }
            case PULSE -> {
                // all together: in, out, in...
                double beat = Math.sin(0.2 * t);
                a = 0.09 * t + ph + spin;
                r = d * (0.92 + 0.22 * beat);
                y = 0.1 * beat;
            }
            case RIPPLE -> {
                // one orb after the other pushes out and falls back
                double wave = Math.sin(0.22 * t - ph);
                a = 0.08 * t + ph + spin;
                r = d * (0.9 + 0.28 * Math.max(0, wave));
                y = 0.06 * wave;
            }
            case SHADE -> {
                a = 0.085 * t + ph + spin;
                r = d * 1.12;
                // around the knees
                y = -0.35 * h + 0.1 * Math.sin(0.07 * t + i * 1.7);
            }
            case SQUARE -> {
                return polygon(4, 0.022 * t + (double) i / n + spin / TAU, d * 1.1, 0, 0.06 * Math.sin(0.1 * t + i));
            }
            case PRISM -> {
                return polygon(6, 0.018 * t + (double) i / n + spin / TAU, d * 0.95, 0.16, 0);
            }
            case FLICKER -> {
                a = 0.12 * t + ph + spin;
                y = 0.16 * Math.sin(0.37 * t + i * 2.1) + 0.08 * Math.sin(0.23 * t + i * 4.3);
                r = d * (1 + 0.07 * Math.sin(0.29 * t + i));
            }
            case SNOW -> {
                a = 0.045 * t + ph + spin;
                r = d * 1.1;
                y = 0.32 * Math.sin(0.05 * t + i * 2.1);
            }
            case GRAVITY -> {
                // -1 = pulled in close (and fast), 1 = flung far out (and slow)
                double pull = 0.06 * t + ph;
                r = d * (0.95 + 0.42 * Math.sin(pull));
                a = 0.12 * t + ph + 0.9 * Math.cos(pull) + spin;
                y = -0.05 + 0.18 * Math.sin(pull + 1.2);
            }
            case STORM -> {
                a = 0.19 * t + ph + spin;
                y = d * 0.42 * Math.sin(a - 0.1 * t) + 0.06 * Math.sin(0.35 * t + i);
            }
            case BLADES -> {
                a = 0.21 * t + ph + spin;
                r = d * 1.18;
                y = 0.05 * Math.sin(0.1 * t + i);
            }
            case BUBBLE -> {
                a = 0.06 * t + ph + spin;
                r = d * 0.9;
                // up, and bounce off the bottom
                y = -0.25 + 0.6 * Math.abs(Math.sin(0.12 * t + i * 1.9));
            }
            case MOONS -> {
                // 0 = the inner moon, 1 = the outer one
                double f = n <= 1 ? 0.5 : (double) i / (n - 1);
                r = d * (0.7 + 0.55 * f);
                a = (0.16 - 0.07 * f) * t + ph + spin;
                y = (f - 0.5) * 0.2 + 0.12 * Math.sin(0.05 * t + i * 2);
            }
            case VOID -> {
                // 1.45.0: one wide, tilted ring whose tilt slowly turns, breathing in and out as if something pulls at it
                a = 0.1 * t + ph + spin;
                r = d * (1.2 + 0.15 * Math.sin(0.05 * t));
                y = 0.05 + r * 0.35 * Math.sin(a - 0.03 * t);
            }
            default -> {
                // RING
                a = 0.12 * t + ph + spin;
                y = 0.3 * Math.sin(0.07 * t + i * 1.7);
            }
        }
        return vec(r * Math.cos(a), y, r * Math.sin(a));
    }

    /**
     * A point on a k-sided path around the player.
     * @param s    how far around it is (0 to 1, wraps)
     * @param r    how far the corners are from the player
     * @param zig  how far the corners go up and down in turn (0 = flat)
     * @param lift added to the height
     */
    private static Vector3f polygon(int k, double s, double r, double zig, double lift) {
        double along = (s % 1 + 1) % 1 * k;
        int j = Math.min(k - 1, (int) along);
        double f = along - j;
        // turned half a side, so a square has a flat side in front of the player
        double a0 = j * TAU / k + Math.PI / k;
        double a1 = (j + 1) * TAU / k + Math.PI / k;
        double x = r * ((1 - f) * Math.cos(a0) + f * Math.cos(a1));
        double z = r * ((1 - f) * Math.sin(a0) + f * Math.sin(a1));
        double y0 = j % 2 == 0 ? zig : -zig;
        double y1 = (j + 1) % 2 == 0 ? zig : -zig;
        return vec(x, (1 - f) * y0 + f * y1 + lift, z);
    }

    private static Vector3f vec(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }
}
