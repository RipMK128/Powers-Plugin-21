package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Clients;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Reel of Fate: how a power is rolled (roll.style: reel, the default since 1.36.0; 1.43.0 made it a slot machine
 * the player plays). It plays in the world in front of the player, in five steps:
 *
 *  1. OPEN   - a dark window opens with a golden marker in the middle and marquee bulbs all around it, and a reel of
 *              power cards pops in: every card is a power's icon on a back in its rarity's colour (grey Common, blue
 *              Rare, purple Epic, gold Legendary, red Mythic, violet VoidBorn). The reel is made with the real chances,
 *              so most cards are Common and VoidBorn hardly ever flies past (every rarity shows up now and then).
 *  2. READY  - a golden lever stands beside the window: a click pulls it (or it pulls itself after a few seconds;
 *              roll.interactive: false skips this step).
 *  3. SPIN   - the reel shoots off and races past the marker, the bulbs chasing it, until the player clicks to stop it
 *              (or after a few seconds by itself). Then the brake: it slows down, ticking every time a card crosses the
 *              marker, higher and higher. In the last stretch a heartbeat and a drumroll join in, the bulbs take the
 *              colour of the card under the marker, its name shows, and every Epic-or-better card that crawls past
 *              rings out. It stops on a card, often with a rarer power right after it ("so close").
 *  4. SETTLE - with a rarer power right after it, the reel first creeps toward that one, almost ticks over... and falls
 *              back. Then it slides the card into the middle with a clunk, and the card powers up through the
 *              rarities, grey to blue to purple and on, until it reaches its own (the rarer, the longer the climb),
 *              with a fanfare and its real odds ("✔ LEGENDARY · 1 in 13").
 *  5. REVEAL - every other card drops out of the reel, the power grows in the middle under its rarity, its name flies
 *              together letter by letter under it and a shine runs across it, confetti of light rains down and
 *              fireworks of light go off (more for rarer ones, roll.fireworks), from Legendary up a golden shower, a
 *              pillar of light and the player's own sky turns dark (roll.dramatic-sky), VoidBorn shatters the window,
 *              its 3 abilities circle it and sink into it, then it flies into the player: Reveal (title, chat card,
 *              announcement).
 *
 * The power was decided (and saved) before any of this starts (RollManager.start). Where the reel stops is picked the
 * moment the brake comes down, as far ahead as the reel can still slow down in, so the click only decides when it
 * stops, never what it lands on, and nobody can tell early. Sneaking skips to the reveal (roll.skippable). The window
 * faces open space and gets narrower in tight spaces and lower under low ceilings. Every part is a display entity, so
 * nothing can hurt anyone.
 *
 * The Cards of Fate (roll.style: cards, the default since 1.44.0) play the same reveal after a different start:
 *
 *  DEAL - a deck of five gold-edged cards with a star on their backs appears in the middle, riffles twice and deals
 *         itself out face down into a fan, like a hand of cards.
 *  PICK - the card the player looks at comes up toward them and shines; a click picks it (roll.interactive: false, or
 *         after 10 seconds, the one they look at is picked; without interactive a light runs along the cards and
 *         stops on one by itself).
 *  FLIP - the picked card comes to the front and trembles with a heartbeat, its back lights up through the rarities
 *         to its own, and it turns over: the power, a fanfare and the odds. Then the other cards turn over one by one
 *         to show what else was there, often a rarer power right beside it ("so close"), and the reveal begins.
 *
 * The picked card always holds the rolled power: the other cards' powers are only drawn once a card is picked.
 */
final class ReelSession extends BukkitRunnable implements RollAnimation {

    private enum Phase { OPEN, READY, SPIN, SETTLE, REVEAL, DEAL, PICK, FLIP }

    /**
     * One card on the reel: the power's icon in front of a dark face tinted with its rarity's colour, framed by a bright
     * rim in that colour (1.43.0: a real card instead of a flat panel).
     */
    private static final class Card {
        final Power power;
        final ItemDisplay icon;
        final TextDisplay back;
        /** The bright edge round the card (a panel just behind the face, a little bigger). */
        final TextDisplay rim;
        /** Until this age the card is still popping in, so the reel leaves its size alone. */
        final int readyAt;
        double lastX = Double.NaN;

        Card(Power power, ItemDisplay icon, TextDisplay back, TextDisplay rim, int readyAt) {
            this.power = power;
            this.icon = icon;
            this.back = back;
            this.rim = rim;
            this.readyAt = readyAt;
        }
    }

    /**
     * One of the Cards of Fate (roll.style: cards): face down, a deep violet card with a gold edge, a thin gold line
     * inside it and a star in the middle. Turned over it shows a power: its icon on a dark face in its rarity's
     * colour, with its stars and name under it. Every part faces the player and leans with the card.
     */
    private static final class Tarot {
        final TextDisplay rim;
        final TextDisplay face;
        final TextDisplay line;
        final TextDisplay core;
        final TextDisplay mark;
        /** 1.45.1: a gold diamond around the star, like a medallion. */
        final TextDisplay frame;
        /** What it holds (decided when a card is picked: the picked one holds the rolled power). */
        Power power;
        /** Its icon and its stars and name, once it is face up, and how big the name is (long names are smaller). */
        ItemDisplay icon;
        TextDisplay label;
        float labelScale = 0.3f;
        /** Where its middle is now, its place in the fan and how far it leans there. */
        Location at;
        Location slot;
        float slotTilt;
        /** How far it leans now (around the line of sight) and how big it is (1 = normal). */
        float tilt;
        float size = 1f;
        /** How far the eye on its back is open (1 = wide open). */
        float open = 1f;
        /** Face up; stepped back and dimmed (the cards that weren't picked). */
        boolean up;
        boolean dim;

        Tarot(TextDisplay rim, TextDisplay face, TextDisplay line, TextDisplay core, TextDisplay mark, TextDisplay frame) {
            this.rim = rim;
            this.face = face;
            this.line = line;
            this.core = core;
            this.mark = mark;
            this.frame = frame;
        }
    }

    private static final double TAU = Math.PI * 2;
    /** How far in front of the player the reel stands, at most (closer when a wall is in the way). */
    private static final double MAX_DISTANCE = 4.6;
    /** Ticks for the window to open and the cards to pop in. */
    private static final int OPEN_TICKS = 26;
    /** Once the reel has stopped: a breath, then it slides the card into the middle. */
    private static final int HOLD_TICKS = 7;
    private static final int SLIDE_TICKS = 9;
    /** How big an icon is at the middle of the reel (they get smaller toward the ends). */
    private static final float ICON = 0.95f;
    private static final Color BRAND = Color.fromRGB(0xB98CFF);
    private static final Color GOLD = Color.fromRGB(0xFFD54A);
    private static final Color PANEL = Color.fromRGB(0x0B0714);
    /** How many fireworks of light go off when the power is revealed (Common to VoidBorn). */
    private static final int[] FIREWORKS = {1, 2, 3, 5, 7, 10};
    /** Pieces of confetti of light that rain down when the power is revealed (Common to VoidBorn). */
    private static final int[] CONFETTI = {14, 18, 22, 28, 34, 40};
    /** The lever waits this long for a click, then pulls itself (roll.interactive). */
    private static final int READY_TICKS = 60;
    /** Cards per tick at full speed, and the ticks it takes to get there after the lever is pulled. */
    private static final double TOP_SPEED = 1.05;
    private static final int SPEED_UP_TICKS = 8;
    /** A click stops the reel once it has raced this long, and it stops by itself after FREE_MAX (FREE_AUTO without clicks). */
    private static final int FREE_MIN = 12;
    private static final int FREE_MAX = 80;
    private static final int FREE_AUTO = 18;
    /** The near miss: ticks the reel creeps toward the rarer card after its own, then holds there. */
    private static final int CREEP_TICKS = 11;
    private static final int TEASE_HOLD = 7;
    /** Ticks between two steps of the rarity climb once the card is in the middle. */
    private static final int CLIMB_STEP = 4;
    private static final Color LEVER_KNOB = Color.fromRGB(0xFF3B3B);
    /** The Cards of Fate: how many cards are dealt, the tick the deck starts dealing, how long a pick may take. */
    private static final int TABLE_CARDS = 5;
    private static final int DEAL_AT = 34;
    private static final int PICK_TICKS = 200;
    /** Ticks the picked card trembles in front of the player before its back starts to climb the rarities. */
    private static final int SUSPENSE = 16;
    /** A card's back: deep violet with a lighter middle; the gold of a card the player looks at. */
    private static final Color CARD_BACK = Color.fromRGB(0x1E0F3A);
    private static final Color CARD_CORE = Color.fromRGB(0x2B1652);
    private static final Color CARD_WEAVE = Color.fromRGB(0x5A3A9A);
    private static final Color CARD_GLOW = Color.fromRGB(0xFFF3B0);
    /** How far each part of a card stands in front of its middle (toward the player), so they never flicker. */
    private static final double D_RIM = -0.03;
    private static final double D_FACE = -0.02;
    private static final double D_LINE = -0.01;
    private static final double D_CORE = 0.0;
    private static final double D_FRAME = 0.01;
    private static final double D_MARK = 0.02;
    /** The light behind the card the player looks at, then behind the picked one (see spotTo), behind every card part. */
    private static final double D_SPOT = -0.07;
    private static final double D_LABEL = 0.04;
    private static final double D_ICON = 0.1;
    /**
     * How deep an orb on a card is, compared with its full depth (2.1.0): pressed flat, so the card right behind it doesn't
     * cut its back half off, and the marker in front of the reel stays in front.
     */
    private static final float CARD_DEPTH = 0.2f;
    /**
     * The steps of the scale in semitones (see note), and the notes of a fanfare (root, third, fifth, up and up).
     * 1.46.0: harmonic minor instead of major, so the climbs and fanfares sound dark and ominous, not cheerful.
     */
    private static final int[] SCALE = {0, 2, 3, 5, 7, 8, 11};
    private static final int[] ARPEGGIO = {0, 2, 4, 7, 9, 11, 14};
    /** Light in each rarity's colour, for sparks, bursts and shockwaves (they take a Theme). */
    private static final Theme[] TIER_THEMES = new Theme[Rarity.values().length];

    static {
        for (Rarity r : Rarity.values()) {
            int rgb = r.color().value();
            TIER_THEMES[r.ordinal()] = Theme.of(rgb, mix(rgb, 0x000000, 0.45), mix(rgb, 0xFFFFFF, 0.55),
                    Material.GLASS, Material.GLASS, "✦✧", Sound.BLOCK_AMETHYST_BLOCK_CHIME, Sound.BLOCK_AMETHYST_BLOCK_CHIME);
        }
    }

    private final MythicPowers plugin;
    private final RollManager manager;
    private final Player player;
    private final Power result;
    /** True on a player's very first power (no power before): a welcome instead of "fate rewritten". */
    private final boolean firstRoll;
    private final Displays dsp;
    private final boolean skippable;
    private final boolean sky;
    private final boolean glow;
    /** roll.fireworks: fireworks of light (and confetti) when the power is revealed. */
    private final boolean fireworks;
    /** roll.interactive: the player pulls the lever and stops the reel with a click (1.43.0), or picks a card (1.44.0). */
    private final boolean interactive;
    /** The Cards of Fate (roll.style: cards, 1.44.0) instead of the reel. */
    private final boolean cards;

    /** Everything this roll put in the world, so it can always be cleaned up. */
    private final List<Display> scene = new ArrayList<>();
    /** 2.8.0: the cards are drawn (LightFont.Pic.CARD_...), not made of panels: then the metal edge is in front of the face. */
    private final boolean drawn;
    private final double rimDepth;
    /** Who deals the cards: a hooded figure behind the table (drawn cards only). */
    private TextDisplay dealer;
    /** The magic circle under the table. */
    private final List<TextDisplay> circle = new ArrayList<>();
    private static final Color DEALER = Color.fromRGB(0x8E6BC9);

    private Location base;
    private Vector ahead;
    private Vector toPlayer;
    private Vector side;
    /** The middle of the window, where the marker is. */
    private Location center;
    /** Free space in front of the player, found while picking the way they face. */
    private double open = 7.5;
    /** Free height above the scene, and free space behind it (fireworks stay inside both). */
    private double ceiling = 6.5;
    private double behind = 2.0;
    /** Blocks between two cards, how much smaller everything is in a tight space (1 = full size), half the window. */
    private double spacing = 0.92;
    private double zoom = 1.0;
    private double halfWidth = 3.3;
    /** How many cards fit on each side of the marker. */
    private double visibleSlots = 3.6;
    private float cardW = 0.74f;
    private float cardH = 0.96f;
    private BossBar bar;

    private Phase phase = Phase.OPEN;
    /** Ticks in the current phase, and since the start. */
    private int tick;
    private int age;
    /** Until this age the action bar shows something that matters (no "sneak to skip" over it). */
    private int quietUntil;
    private boolean done;
    private boolean skipped;
    private boolean skyChanged;

    // ---------------------------------------------------------------- the reel
    /**
     * Every card on the reel, in order. The one at index winner is the rolled power: it is put there when the brake
     * comes down (until then winner is -1), far enough ahead that it isn't in the window yet.
     */
    private final List<Power> strip = new ArrayList<>();
    /** The powers a card can show, and how likely each one is (its real chance, every rarity at least 4%). */
    private final List<Power> cardPool = new ArrayList<>();
    private final List<Double> cardWeight = new ArrayList<>();
    private double cardTotal;
    private int winner = -1;
    /** True if a rarer power sits right after the winning card (the reel then stops close to it and creeps toward it). */
    private boolean teaseAfter;
    /** Where the reel is: the card index under the marker (between two cards when it isn't an integer). */
    private double pos;
    private double startPos;
    private double endPos;
    private double slideFrom;
    private int lastUnder = Integer.MIN_VALUE;
    private int lastClick = -10;
    private boolean plateBlank = true;
    /** Cards per tick right now, while it races (before the brake). */
    private double speed;
    /** Motion blur: 0 = none, 1 = full speed (cards smear sideways and fade a little, see placeCard). */
    private double blur;
    /** The brake is down: from brakeFrom the reel slows to endPos in brakeTicks, starting at spin tick brakeStart. */
    private boolean braking;
    private double brakeFrom;
    private int brakeTicks = 1;
    private int brakeStart;
    /** The rarest card that has crawled past the marker while it slowed (it rings out when a rarer one does). */
    private int bestSeen = -1;
    /** How long the rarity climb takes once the card is in the middle, and the settle tick the reveal starts at. */
    private int climbTicks;
    private int revealAt = Integer.MAX_VALUE;

    // ---------------------------------------------------------------- the machine
    /** The lever beside the window (roll.interactive): its shaft, its knob and hub, where it turns, and how long it is. */
    private TextDisplay leverShaft;
    private TextDisplay leverKnob;
    private TextDisplay leverHub;
    private Location leverPivot;
    private float leverLength;
    /** The marquee bulbs around the window: the top row left to right, then the bottom row right to left. */
    private final List<TextDisplay> bulbs = new ArrayList<>();
    private int bulbStep = Integer.MIN_VALUE;
    private Color bulbColor = GOLD;
    /** The cards in the window right now, by their index on the reel. */
    private final Map<Integer, Card> shown = new HashMap<>();

    private TextDisplay panel;
    private TextDisplay frameTop;
    private TextDisplay frameBottom;
    private TextDisplay marker;
    private TextDisplay arrowTop;
    private TextDisplay arrowBottom;
    private TextDisplay plate;
    private TextDisplay banner;
    /**
     * The look of the machine (1.43.0): a soft violet glow behind the window like neon, the middle slot lit up (the
     * pay line), a gem on each corner, and the sign over it with a shine running across it.
     */
    private TextDisplay backGlow;
    private TextDisplay payline;
    private TextDisplay sign;
    private final List<TextDisplay> gems = new ArrayList<>();
    /** A ray of light behind the revealed power, and its angle when it shot out (see sunburst). */
    private record Ray(TextDisplay display, float angle) {}
    /** Rays of light turning behind the power once it is revealed, rayWidth wide and rayLength long. */
    private final List<Ray> rays = new ArrayList<>();
    private float rayWidth;
    private float rayLength;

    // ---------------------------------------------------------------- the cards of fate (roll.style: cards)
    /** The five cards, left to right as the player sees them in the fan. */
    private final List<Tarot> table = new ArrayList<>();
    /** The card the player looks at (it comes up toward them), -1 for none, and the card they picked. */
    private int aim = -1;
    private Tarot picked;
    /** The card beside the picked one that holds a rarer power ("so close"), -1 for none. */
    private int teaseCard = -1;
    /**
     * 1.45.1: a soft light behind the card the player looks at (two layers, the inner one brighter), later behind the
     * picked card, taking each rarity's colour as its back climbs. spotGen counts its moves (a late one is dropped).
     */
    private TextDisplay spotIn;
    private TextDisplay spotOut;
    private int spotGen;
    /** The other cards in the order they turn over (the rarer one beside it last). */
    private final List<Tarot> flipOrder = new ArrayList<>();
    /** Ticks (of the flip) the picked card turns over at, and the reveal starts at. */
    private int flipAt = Integer.MAX_VALUE;
    private int tableDoneAt = Integer.MAX_VALUE;
    /** roll.interactive: false - the light running along the cards: the tick of its next step, steps so far, in all. */
    private int hopNext;
    private int hops;
    private int hopTotal = 10;

    // ---------------------------------------------------------------- the reveal
    /** The rolled power's icon once the reel has stopped. */
    private ItemDisplay hero;
    private final List<TextDisplay> names = new ArrayList<>();
    /** The power's name under it, one letter each (they fly together when it is revealed), and each one's text. */
    private final List<TextDisplay> letters = new ArrayList<>();
    private final List<Component> letterText = new ArrayList<>();
    private boolean[] absorbed = new boolean[0];
    private int shots;

    ReelSession(MythicPowers plugin, RollManager manager, Player player, Power result, boolean firstRoll, boolean cards) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.result = result;
        this.firstRoll = firstRoll;
        this.cards = cards;
        this.dsp = plugin.displays();
        this.drawn = dsp.real();
        this.rimDepth = drawn ? 0.006 : D_RIM;
        this.skippable = plugin.getConfig().getBoolean("roll.skippable", true);
        this.sky = plugin.getConfig().getBoolean("roll.dramatic-sky", true);
        this.glow = plugin.getConfig().getBoolean("vfx.glow-outlines", true);
        this.fireworks = plugin.getConfig().getBoolean("roll.fireworks", true);
        this.interactive = plugin.getConfig().getBoolean("roll.interactive", true);
    }

    @Override
    public Player player() { return player; }

    // =====================================================================================
    //                                       SETUP
    // =====================================================================================

    @Override
    public void begin() {
        float yaw = bestYaw();
        Location stand = player.getLocation();
        stand.setYaw(yaw);
        stand.setPitch(2f);
        player.teleport(stand);

        double rad = Math.toRadians(yaw);
        ahead = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        toPlayer = ahead.clone().multiply(-1);
        side = new Vector(-ahead.getZ(), 0, ahead.getX());
        double distance = clamp(open - 1.2, 2.8, MAX_DISTANCE);
        behind = Math.max(0.3, open - distance - 0.3);
        base = stand.clone().add(ahead.clone().multiply(distance));
        base.setYaw(0f);
        base.setPitch(0f);
        ceiling = headroom(base);

        // closer = narrower, so the whole reel always fits in view; under a low ceiling it hangs lower
        spacing = clamp(distance * 0.2, 0.62, 0.92);
        zoom = spacing / 0.92;
        // (2.8.0: the Cards of Fate are bigger than they were)
        if (cards) zoom *= 1.25;
        halfWidth = spacing * 3.6;
        visibleSlots = halfWidth / spacing;
        // the Cards of Fate are tall cards, a little bigger than the reel's
        cardW = (float) ((cards ? 0.78 : 0.74) * zoom);
        cardH = (float) ((cards ? 1.22 : 0.96) * zoom);
        double centerY = clamp(ceiling - 0.9, 1.05, 1.7);
        center = base.clone().add(0, centerY, 0);

        buildPool();
        if (!cards) buildStrip();

        String name = cards ? "The Cards of Fate" : "The Reel of Fate";
        bar = BossBar.bossBar(Component.text("✦ " + name + " ✦", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true),
                0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        player.showBossBar(bar);
        String welcome = cards ? "Every soul carries one power. Pick the card that holds yours."
                : "Every soul carries one power. Let's spin for yours.";
        player.showTitle(Title.title(
                Component.text(firstRoll ? "✦ " + name.toUpperCase(Locale.ROOT) + " ✦" : "⟲ FATE REWRITTEN ⟳",
                        TextColor.color(firstRoll ? 0xE0C3FF : 0xFF7A7A)).decoration(TextDecoration.BOLD, true),
                Component.text(firstRoll ? welcome : cards ? "The cards are dealt again..." : "The reel spins again...",
                        NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1000), Duration.ofMillis(300))));

        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.0f);
        sound(Sound.BLOCK_END_PORTAL_FRAME_FILL, 0.8f, 0.8f);
        if (cards) {
            phase = Phase.DEAL;
            buildDeck();
        } else {
            buildFrame();
            buildBulbs();
        }
        runTaskTimer(plugin, 1L, 1L);
    }

    /** Faces the player toward open space, so the reel isn't stuck inside a wall. */
    private float bestYaw() {
        float baseYaw = player.getLocation().getYaw();
        Location eye = player.getEyeLocation();
        float best = baseYaw;
        double bestDist = -1;
        for (int i = 0; i < 8; i++) {
            float offset = ((i + 1) / 2) * 45f * (i % 2 == 1 ? 1 : -1);
            float yaw = baseYaw + offset;
            double rad = Math.toRadians(yaw);
            Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
            double d = Math.min(clearance(eye, dir), clearance(eye.clone().add(0, -1.0, 0), dir));
            if (d >= 7.0) {
                open = d;
                return yaw;
            }
            if (d > bestDist) {
                bestDist = d;
                best = yaw;
            }
        }
        open = Math.max(0, bestDist);
        return best;
    }

    private static double clearance(Location from, Vector dir) {
        RayTraceResult r = from.getWorld().rayTraceBlocks(from, dir, 7.5, FluidCollisionMode.NEVER, true);
        return r == null ? 7.5 : r.getHitPosition().distance(from.toVector());
    }

    /** Free height above the scene's ground, looking up from head height (at most 6.5 blocks). */
    private static double headroom(Location ground) {
        Location from = ground.clone().add(0, 1.0, 0);
        RayTraceResult r = from.getWorld().rayTraceBlocks(from, new Vector(0, 1, 0), 5.5, FluidCollisionMode.NEVER, true);
        return r == null ? 6.5 : 1.0 + r.getHitPosition().distance(from.toVector());
    }

    /**
     * The powers a card can show: every one that can be rolled (and the rolled one), each as likely as its real chance,
     * except that every rarity shows up at least 4% of the time, split between its powers.
     */
    private void buildPool() {
        int n = Rarity.values().length;
        double[] share = new double[n];
        int[] count = new int[n];
        for (Power p : Power.values()) {
            double c = plugin.powers().chance(p);
            if (c <= 0 && p != result) continue;
            share[p.rarity().ordinal()] += Math.max(0, c);
            count[p.rarity().ordinal()]++;
        }
        for (Power p : Power.values()) {
            if (plugin.powers().chance(p) <= 0 && p != result) continue;
            int o = p.rarity().ordinal();
            double w = Math.max(share[o], 0.04) / Math.max(1, count[o]);
            cardPool.add(p);
            cardWeight.add(w);
            cardTotal += w;
        }
    }

    /** A random card (never the power in not, if it can help it). */
    private Power randomCard(ThreadLocalRandom rnd, Power not) {
        for (int tries = 0; tries < 8 && cardTotal > 0; tries++) {
            double x = rnd.nextDouble() * cardTotal;
            Power pick = cardPool.get(cardPool.size() - 1);
            for (int i = 0; i < cardPool.size(); i++) {
                x -= cardWeight.get(i);
                if (x <= 0) {
                    pick = cardPool.get(i);
                    break;
                }
            }
            if (pick != not) return pick;
        }
        Power[] all = Power.values();
        for (int tries = 0; tries < 8; tries++) {
            Power p = all[rnd.nextInt(all.length)];
            if (p != not) return p;
        }
        return result;
    }

    /** A power rarer than r for the "so close" card (the next rarity up most often), or null if there is none. */
    private Power rarerThan(Rarity r, ThreadLocalRandom rnd) {
        List<Power> list = new ArrayList<>();
        List<Integer> weight = new ArrayList<>();
        int total = 0;
        for (Power p : cardPool) {
            int up = p.rarity().ordinal() - r.ordinal();
            if (up <= 0 || p == result) continue;
            int w = up == 1 ? 3 : up == 2 ? 2 : 1;
            list.add(p);
            weight.add(w);
            total += w;
        }
        if (total == 0) return null;
        int x = rnd.nextInt(total);
        for (int i = 0; i < list.size(); i++) {
            x -= weight.get(i);
            if (x < 0) return list.get(i);
        }
        return list.get(list.size() - 1);
    }

    /**
     * Fills the reel with random cards (more are added if it races on for long). Where it stops is only picked when the
     * brake comes down (placeWinner), and how long it spins doesn't depend on what it lands on.
     */
    private void buildStrip() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 160; i++) strip.add(randomCard(rnd, null));
        startPos = 3.0;
        pos = startPos;
    }

    /**
     * Puts the rolled power on the reel at index w (far enough ahead that it isn't in the window yet), often with a
     * rarer power right after it ("so close") and sometimes right before it, and picks where on that card it stops.
     */
    private void placeWinner(int w, ThreadLocalRandom rnd) {
        while (strip.size() < w + 10) strip.add(randomCard(rnd, null));
        winner = w;
        strip.set(w, result);
        Rarity r = result.rarity();
        teaseAfter = false;
        if (r != Rarity.SECRET && rnd.nextDouble() < 0.55) {
            Power tease = rarerThan(r, rnd);
            if (tease != null) {
                strip.set(w + 1, tease);
                teaseAfter = true;
            }
        }
        if (r != Rarity.SECRET && rnd.nextDouble() < 0.3) {
            Power tease = rarerThan(r, rnd);
            if (tease != null) strip.set(w - 1, tease);
        }
        // never the very same power right beside it
        if (strip.get(w - 1) == result) strip.set(w - 1, randomCard(rnd, result));
        if (strip.get(w + 1) == result) strip.set(w + 1, randomCard(rnd, result));
        // it stops somewhere on the card; with a rarer one right after it, close to that one
        double land = teaseAfter ? 0.24 + rnd.nextDouble(0.17) : rnd.nextDouble(-0.38, 0.38);
        endPos = w + land;
    }

    /** The dark window, its violet frame, the golden marker with its arrows, and the name plate under it. */
    private void buildFrame() {
        float w = (float) (2 * halfWidth + 0.5);
        float h = cardH + 0.45f;
        double edge = h / 2.0;
        Location front = center.clone().add(toPlayer.clone().multiply(0.14));
        panel = own(dsp.quad(center.clone().add(ahead.clone().multiply(0.12)), PANEL, 175,
                Displays.quadTf(new Quaternionf(), 0.01f, h, new Vector3f()), Display.Billboard.CENTER, 0));
        frameTop = own(dsp.quad(center.clone().add(0, edge, 0).add(ahead.clone().multiply(0.1)), BRAND, 230,
                Displays.quadTf(new Quaternionf(), 0.01f, 0.035f, new Vector3f()), Display.Billboard.CENTER, 0));
        frameBottom = own(dsp.quad(center.clone().add(0, -edge, 0).add(ahead.clone().multiply(0.1)), BRAND, 230,
                Displays.quadTf(new Quaternionf(), 0.01f, 0.035f, new Vector3f()), Display.Billboard.CENTER, 0));
        dsp.animate(panel, Displays.quadTf(new Quaternionf(), w, h, new Vector3f()), 7, 1);
        dsp.animate(frameTop, Displays.quadTf(new Quaternionf(), w, 0.035f, new Vector3f()), 7, 1);
        dsp.animate(frameBottom, Displays.quadTf(new Quaternionf(), w, 0.035f, new Vector3f()), 7, 1);
        // a soft violet glow behind the window, like neon
        backGlow = own(dsp.quad(center.clone().add(ahead.clone().multiply(0.14)), BRAND, 55,
                Displays.quadTf(new Quaternionf(), 0.01f, h + 0.5f, new Vector3f()), Display.Billboard.CENTER, 0));
        if (backGlow != null) dsp.animate(backGlow, Displays.quadTf(new Quaternionf(), w + 0.55f, h + 0.5f, new Vector3f()), 9, 1);
        // the middle slot lit up: the pay line
        float pw = (float) (cardW + 0.16 * zoom);
        payline = own(dsp.quad(center.clone().add(ahead.clone().multiply(0.08)), GOLD, 34,
                Displays.quadTf(new Quaternionf(), pw, 0.01f, new Vector3f()), Display.Billboard.CENTER, 0));
        if (payline != null) dsp.animate(payline, Displays.quadTf(new Quaternionf(), pw, h - 0.06f, new Vector3f()), 5, 6);
        // a gem on each corner
        for (int i = 0; i < 4; i++) {
            double gx = (i % 2 == 0 ? -1 : 1) * (w / 2.0);
            double gy = (i < 2 ? 1 : -1) * edge;
            Location at = center.clone().add(side.clone().multiply(gx)).add(0, gy, 0).add(toPlayer.clone().multiply(0.08));
            TextDisplay gem = own(dsp.roundOrb(at, GOLD, 0.01f, 255, 0));
            if (gem == null) continue;
            dsp.animate(gem, Displays.roundTf((float) (1.1 * zoom)), 4, 7 + i);
            gems.add(gem);
        }
        // the sign over the window, with a shine running across it (left out under a low ceiling)
        double signY = edge + 0.36 * zoom;
        if (ceiling - (center.getY() - base.getY()) > signY + 0.45) {
            sign = own(dsp.text(center.clone().add(0, signY, 0).add(toPlayer.clone().multiply(0.06)), signText(-10), 0.01f,
                    Display.Billboard.CENTER, 0));
            if (sign != null) {
                sign.setBackgroundColor(Color.fromARGB(160, 11, 7, 20));
                dsp.animate(sign, scaleTf((float) (0.95 * zoom)), 6, 4);
            }
        }

        float mw = (float) (0.045 * zoom);
        marker = own(dsp.quad(front, GOLD, 235, Displays.quadTf(new Quaternionf(), mw, 0.01f, new Vector3f()),
                Display.Billboard.CENTER, 0));
        dsp.animate(marker, Displays.quadTf(new Quaternionf(), mw, h - 0.08f, new Vector3f()), 5, 6);
        float arrow = (float) (1.1 * zoom);
        arrowTop = own(dsp.text(front.clone().add(0, edge + 0.06, 0),
                Component.text("▼", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true), 0.01f,
                Display.Billboard.CENTER, 0));
        arrowBottom = own(dsp.text(front.clone().add(0, -edge - 0.36 * zoom, 0),
                Component.text("▲", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true), 0.01f,
                Display.Billboard.CENTER, 0));
        dsp.animate(arrowTop, scaleTf(arrow), 4, 8);
        dsp.animate(arrowBottom, scaleTf(arrow), 4, 8);

        plate = own(dsp.text(platePoint(), Component.text("…", NamedTextColor.GRAY), 0.7f, Display.Billboard.CENTER, 0));
        plate.setBackgroundColor(Color.fromARGB(150, 12, 0, 28));
        plate.setLineWidth(300);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 2.6, 10, BRAND, Color.WHITE);
    }

    /** Where the name plate stands: under the window (never in the ground). */
    private Location platePoint() {
        double y = Math.max(base.getY() + 0.12, center.getY() - (cardH + 0.45) / 2.0 - 0.95 * zoom);
        Location l = center.clone().add(toPlayer.clone().multiply(0.12));
        l.setY(y);
        return l;
    }

    /**
     * Marquee bulbs along the top and bottom edges of the window, like a casino sign. They light up one after another
     * from the middle out while the window opens, then chase around it: slowly while it waits, racing with the reel
     * while it spins (see chase).
     */
    private void buildBulbs() {
        double edge = (cardH + 0.45) / 2.0;
        int n = Math.max(7, (int) Math.round(2 * halfWidth / (0.55 * zoom)) + 1);
        float size = (float) (0.55 * zoom);
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < n; i++) {
                // the top row left to right, the bottom row right to left: lights going round the window
                int k = row == 0 ? i : n - 1 - i;
                double x = -halfWidth + k * (2 * halfWidth / (n - 1));
                Location at = center.clone().add(side.clone().multiply(x)).add(0, row == 0 ? edge : -edge, 0)
                        .add(toPlayer.clone().multiply(0.09));
                TextDisplay b = own(dsp.roundOrb(at, GOLD, 0.01f, 255, 0));
                if (b == null) continue;
                int delay = 6 + (int) Math.round(Math.abs(x / halfWidth) * 6);
                dsp.animate(b, Displays.roundTf(size), 3, delay);
                bulbs.add(b);
            }
        }
    }

    /**
     * The bulbs chase around the window: every third one is lit, the pattern moved by step, all in one colour. Only
     * the bulbs that change are sent to players (a display only updates when a value really changes).
     */
    private void chase(int step, Color color) {
        if (bulbs.isEmpty() || (step == bulbStep && color.equals(bulbColor))) return;
        boolean recolor = !color.equals(bulbColor);
        bulbStep = step;
        bulbColor = color;
        for (int k = 0; k < bulbs.size(); k++) {
            TextDisplay b = bulbs.get(k);
            if (!b.isValid()) continue;
            if (recolor) dsp.tint(b, color);
            b.setTextOpacity((byte) (Math.floorMod(k - step, 3) == 0 ? 255 : 70));
        }
    }

    /** The words on the sign over the window. */
    private static final String SIGN = "✦ REEL OF FATE ✦";

    /** The sign's text in gold, with a white shine on letter at (no shine when at is outside the text). */
    private static Component signText(int at) {
        TextComponent.Builder b = Component.text();
        for (int i = 0; i < SIGN.length(); i++) {
            int d = Math.abs(i - at);
            int rgb = d == 0 ? 0xFFFFFF : d == 1 ? 0xFFF0B0 : GOLD.asRGB();
            b.append(Component.text(String.valueOf(SIGN.charAt(i)), TextColor.color(rgb)));
        }
        return b.build().decoration(TextDecoration.BOLD, true);
    }

    /** A shine runs across the sign, then a short rest (one update every 3 ticks). */
    private void signTick() {
        if (sign == null || !sign.isValid() || age % 3 != 0) return;
        int period = SIGN.length() + 10;
        sign.text(signText((age / 3) % period - 2));
    }

    /** The sign shows a rarity instead, in its colour (the rarity climb, the lock). */
    private void signRarity(Rarity r) {
        if (sign == null || !sign.isValid()) return;
        sign.text(Component.text("★ " + r.label().toUpperCase(Locale.ROOT) + " ★", r.color()).decoration(TextDecoration.BOLD, true));
    }

    /** Every bulb at once: lit (on) or dim, in one colour. */
    private void allBulbs(boolean on, Color color) {
        boolean recolor = !color.equals(bulbColor);
        bulbColor = color;
        bulbStep = Integer.MIN_VALUE;
        for (TextDisplay b : bulbs) {
            if (!b.isValid()) continue;
            if (recolor) dsp.tint(b, color);
            b.setTextOpacity((byte) (on ? 255 : 70));
        }
        // the corner gems take the colour too (and stay lit)
        for (TextDisplay g : gems) {
            dsp.tint(g, color);
        }
    }

    /**
     * The golden lever beside the window (roll.interactive): a shaft standing up from where it turns, with a red knob on
     * top. A click pulls it down (pullLever).
     */
    private void buildLever() {
        leverLength = (float) (0.78 * zoom);
        float w = (float) (0.075 * zoom);
        leverPivot = center.clone().add(side.clone().multiply(halfWidth + 0.62 * zoom)).add(0, -0.1 * zoom, 0)
                .add(toPlayer.clone().multiply(0.1));
        // the round block it turns on
        leverHub = own(dsp.roundOrb(leverPivot.clone().add(ahead.clone().multiply(0.03)), PANEL, 0.01f, 255, 0));
        if (leverHub != null) dsp.animate(leverHub, Displays.roundTf((float) (2.4 * zoom)), 4, 1);
        leverShaft = own(dsp.quad(leverPivot, GOLD, 240, Displays.quadTf(new Quaternionf(), w, 0.01f, new Vector3f()),
                Display.Billboard.CENTER, 0));
        if (leverShaft != null) {
            dsp.animate(leverShaft, Displays.quadTf(new Quaternionf(), w, leverLength, new Vector3f(0f, leverLength / 2f, 0f)), 5, 2);
        }
        leverKnob = own(dsp.roundOrb(leverPivot, LEVER_KNOB, 0.01f, 255, 0));
        if (leverKnob != null) {
            dsp.glide(leverKnob, leverPivot.clone().add(0, leverLength, 0), 5, 2);
            dsp.animate(leverKnob, Displays.roundTf((float) (1.5 * zoom)), 5, 2);
        }
        Fx.expandingRing(plugin, leverPivot.clone().add(0, leverLength * 0.5, 0), 0.7, 8, GOLD, Color.WHITE);
    }

    // =====================================================================================
    //                                     MAIN LOOP
    // =====================================================================================

    @Override
    public void run() {
        if (done) return;
        if (!player.isOnline()) {
            stop();
            cleanup();
            manager.finished(player);
            return;
        }
        if (!player.getWorld().equals(base.getWorld()) || player.getLocation().distanceSquared(base) > 24 * 24) {
            // teleported away in the middle of it: give them their power right away
            finish();
            return;
        }
        age++;
        tick++;
        if (skippable && phase != Phase.REVEAL && age >= 24 && age >= quietUntil && age % 40 == 24) {
            player.sendActionBar(Component.text("⇩ Sneak to skip", NamedTextColor.DARK_GRAY));
        }
        switch (phase) {
            case OPEN -> openTick();
            case READY -> readyTick();
            case SPIN -> spinTick();
            case SETTLE -> settleTick();
            case REVEAL -> revealTick();
            case DEAL -> dealTick();
            case PICK -> pickTick();
            case FLIP -> flipTick();
        }
    }

    /**
     * A click (roll.interactive, RollManager.press): while the lever waits it pulls it, while the reel races it brings
     * the brake down. It only decides when the reel stops, never what it lands on (see placeWinner). On the Cards of
     * Fate it picks the card the player looks at (or the one nearest to where they look).
     */
    @Override
    public void press() {
        if (done || !interactive) return;
        if (phase == Phase.READY && tick >= 4) {
            pullLever();
        } else if (phase == Phase.SPIN && !braking && tick >= FREE_MIN) {
            brake(true);
        } else if (phase == Phase.PICK && tick >= 4) {
            pick(aim >= 0 ? aim : nearest());
        }
    }

    // =====================================================================================
    //                              1. OPEN: the window and the reel
    // =====================================================================================

    private void openTick() {
        // the cards pop in from the middle out
        if (tick >= 5) layout(startPos);
        if (tick % 3 == 0) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Location from = center.clone().add(side.clone().multiply(rnd.nextDouble(-halfWidth, halfWidth)))
                    .add(0, rnd.nextDouble(-1.2, 1.2), 0).add(ahead.clone().multiply(rnd.nextDouble(0.5, 1.5)));
            dsp.spark(from, center, BRAND, 220, 0.12f, 8);
        }
        if (tick >= 12) chase(age / 4, GOLD);
        if (tick >= 10) signTick();
        if (tick >= OPEN_TICKS) {
            if (interactive) startReady();
            else startSpin();
        }
    }

    // =====================================================================================
    //                              2. READY: the lever (roll.interactive)
    // =====================================================================================

    private void startReady() {
        phase = Phase.READY;
        tick = 0;
        buildLever();
        player.showTitle(Title.title(Component.empty(),
                Component.text("✦ Click to pull the lever ✦", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2800), Duration.ofMillis(300))));
        actionBar(Component.text("⬇ Click to pull the lever!", NamedTextColor.YELLOW));
        sound(Sound.BLOCK_TRIPWIRE_ATTACH, 0.8f, 1.1f);
    }

    /** The lever waits for a click (its knob flashes), then pulls itself. The bulbs chase slowly. */
    private void readyTick() {
        layout(startPos);
        chase(age / 4, GOLD);
        signTick();
        if (tick % 12 == 6 && leverKnob != null && leverKnob.isValid()) {
            dsp.flash(leverKnob.getLocation(), GOLD, (float) (0.5 * zoom), 5);
        }
        if (tick % 20 == 0) actionBar(Component.text("⬇ Click to pull the lever!", NamedTextColor.YELLOW));
        if (tick >= READY_TICKS) pullLever();
    }

    /** The lever comes down with a clunk and springs back, and the reel shoots off. */
    private void pullLever() {
        if (phase != Phase.READY) return;
        float w = (float) (0.075 * zoom);
        if (leverShaft != null && leverShaft.isValid()) {
            // it swings down toward the player (the shaft looks shorter halfway, then points down)
            dsp.animate(leverShaft, Displays.quadTf(new Quaternionf(), w, leverLength * 0.8f,
                    new Vector3f(0f, -leverLength * 0.4f, 0f)), 3, 1);
            dsp.animate(leverShaft, Displays.quadTf(new Quaternionf(), w, leverLength,
                    new Vector3f(0f, leverLength / 2f, 0f)), 12, 12);
        }
        if (leverKnob != null && leverKnob.isValid() && leverPivot != null) {
            TextDisplay knob = leverKnob;
            Location top = leverPivot.clone().add(0, leverLength, 0);
            dsp.glide(knob, leverPivot.clone().add(0, -leverLength * 0.8, 0), 3, 1);
            // it springs back up later: its glide speed is set only then (a display glides at one speed at a time)
            afterTicks(11L, () -> {
                if (knob.isValid()) dsp.glide(knob, top, 12, 1);
            });
        }
        if (leverPivot != null) {
            Location low = leverPivot.clone().add(0, -leverLength * 0.8, 0);
            dsp.burst(low, TIER_THEMES[Rarity.LEGENDARY.ordinal()], 10, 0.8, 8);
            dsp.flash(low, Color.WHITE, (float) (0.9 * zoom), 4);
        }
        sound(Sound.BLOCK_PISTON_EXTEND, 0.9f, 0.8f);
        sound(Sound.BLOCK_TRIPWIRE_CLICK_ON, 1f, 0.7f);
        startSpin();
    }

    // =====================================================================================
    //                                 3. SPIN: the reel turns
    // =====================================================================================

    private void startSpin() {
        phase = Phase.SPIN;
        tick = 0;
        pos = startPos;
        speed = 0;
        braking = false;
        sound(Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.2f);
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.4f);
        if (interactive) {
            player.showTitle(Title.title(Component.empty(),
                    Component.text("✋ Click to STOP! ✋", NamedTextColor.RED).decoration(TextDecoration.BOLD, true),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2600), Duration.ofMillis(300))));
            actionBar(Component.text("✋ Click to stop the reel!", NamedTextColor.RED));
        }
    }

    /**
     * It races (getting up to speed after the lever) until the click or the time is up, then the brake: from there it
     * slows down over about five seconds, fast at first and slower and slower, and stops where placeWinner put the
     * power.
     */
    private void spinTick() {
        double before = pos;
        if (!braking) {
            speed = TOP_SPEED * Math.min(1.0, (tick + 1) / (double) SPEED_UP_TICKS);
            pos += speed;
            if (interactive && tick % 20 == 0 && tick > 0) actionBar(Component.text("✋ Click to stop the reel!", NamedTextColor.RED));
            if (tick >= (interactive ? FREE_MAX : FREE_AUTO)) brake(false);
        }
        double u = 0;
        if (braking) {
            int bt = tick - brakeStart;
            u = Math.min(1.0, bt / (double) brakeTicks);
            double eased = 1 - Math.pow(1 - u, 4);
            pos = brakeFrom + (endPos - brakeFrom) * eased;
            bar.progress((float) clamp(eased, 0, 1));
            // the last stretch: a heartbeat, then a soft drumroll under it
            if (u > 0.72 && tick % 10 == 0) sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f, 0.9f + (float) u * 0.4f);
            if (u > 0.86 && u < 0.99 && tick % 2 == 0) sound(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.22f + (float) (u - 0.86) * 2f, 1.6f);
        }
        double moved = pos - before;
        // motion blur from about a third of full speed up
        blur = clamp((moved - 0.3) / 0.7, 0, 1);
        layout(pos);
        underMarker(u, moved);
        if (moved > 0.3) trail(moved);
        // the bulbs race with the reel, gold while it is fast, the colour of the card under the marker once it is slow
        Power under = cardAt((int) Math.floor(pos + 0.5));
        chase((int) Math.floor(pos * 2), moved < 0.3 && under != null ? rarityColor(under.rarity()) : GOLD);
        signTick();
        if (braking && tick - brakeStart >= brakeTicks) {
            phase = Phase.SETTLE;
            tick = 0;
            blur = 0;
            slideFrom = pos;
            // the sign stops shining (the rarity climb takes it over)
            if (sign != null && sign.isValid()) sign.text(signText(-10));
            // the reel stops: a soft clunk, then a breath before it settles
            sound(Sound.BLOCK_ANVIL_LAND, 0.25f, 1.9f);
        }
    }

    /**
     * The brake comes down (clicked = the player did it): the power is put on the reel as far ahead as the reel needs
     * to slow down from this speed, and from here it slows to it. A clunk, and sparks fly off the marker.
     */
    private void brake(boolean clicked) {
        if (braking) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double v = Math.max(0.4, speed);
        int planned = 104 + rnd.nextInt(22);
        // a quartic ease-out that starts at speed v covers v * ticks / 4 cards
        int w = (int) Math.floor(pos + v * planned / 4.0);
        w = Math.max(w, (int) Math.ceil(pos + visibleSlots) + 3);
        placeWinner(w, rnd);
        brakeFrom = pos;
        brakeTicks = (int) Math.round(clamp(4.0 * (endPos - brakeFrom) / v, 70, 170));
        brakeStart = tick;
        braking = true;
        bestSeen = -1;
        sound(Sound.BLOCK_IRON_DOOR_CLOSE, clicked ? 0.9f : 0.6f, 0.7f);
        sound(Sound.BLOCK_TRIPWIRE_CLICK_OFF, 1f, 0.6f);
        Location front = center.clone().add(toPlayer.clone().multiply(0.16));
        double edge = (cardH + 0.45) / 2.0;
        for (int i = 0; i < 6; i++) {
            double y = (i % 2 == 0 ? 1 : -1) * edge;
            Location from = front.clone().add(0, y, 0);
            Location to = from.clone().add(side.clone().multiply(-0.6 - rnd.nextDouble(0.9))).add(0, rnd.nextDouble(-0.4, 0.4), 0);
            dsp.spark(from, to, i % 3 == 0 ? Color.WHITE : GOLD, 235, 0.1f, 6);
        }
        if (clicked) actionBar(Component.text("✦ The reel slows down...", NamedTextColor.GOLD));
    }

    /** The power on the reel at index i, or null outside it. */
    private Power cardAt(int i) {
        return i >= 0 && i < strip.size() ? strip.get(i) : null;
    }

    /**
     * A card crossed the marker: a tick (higher as the reel slows), the marker takes its colour, the plate its name.
     * While it slows down, every card rarer than any before it (from Epic up) rings out with a flash.
     */
    private void underMarker(double u, double speed) {
        int under = (int) Math.floor(pos + 0.5);
        if (under == lastUnder) return;
        lastUnder = under;
        Power p = cardAt(under);
        if (p == null) return;
        if (age - lastClick >= 2) {
            lastClick = age;
            sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.55f, (float) (0.8 + u * 1.0));
        }
        if (marker != null) marker.setBackgroundColor(argb(235, rarityColor(p.rarity())));
        int rank = p.rarity().ordinal();
        if (braking && speed < 0.35 && rank >= Rarity.EPIC.ordinal() && rank > bestSeen) {
            bestSeen = rank;
            dsp.flash(center.clone().add(toPlayer.clone().multiply(0.12)), rarityColor(p.rarity()), (float) (1.6 * zoom), 6);
            sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, note(7 + 2 * (rank - Rarity.EPIC.ordinal())));
        }
        // the name only once it is slow enough to read
        if (plate != null) {
            if (speed < 0.3) {
                plate.text(nameFor(p));
                plateBlank = false;
            } else if (!plateBlank) {
                plate.text(Component.text("…", NamedTextColor.GRAY));
                plateBlank = true;
            }
        }
    }

    /** At speed: streaks of light race along the frame. */
    private void trail(double speed) {
        double edge = (cardH + 0.45) / 2.0;
        for (int i = 0; i < 2; i++) {
            double y = i == 0 ? edge : -edge;
            Location from = center.clone().add(side.clone().multiply(halfWidth)).add(0, y, 0).add(toPlayer.clone().multiply(0.05));
            Location to = from.clone().add(side.clone().multiply(-Math.min(halfWidth * 2, speed * 6)));
            dsp.spark(from, to, i == 0 ? BRAND : Color.WHITE, 200, 0.08f, 6);
        }
    }

    // =====================================================================================
    //                            3. SETTLE: into the middle
    // =====================================================================================

    /**
     * The near miss first, when a rarer power sits right after the card (it creeps toward it and falls back), then a
     * breath, the slide into the middle, the rarity climb and on to the reveal.
     */
    private void settleTick() {
        int nudge = teaseAfter ? CREEP_TICKS + TEASE_HOLD : 0;
        if (tick <= nudge) {
            nudgeTick(tick);
            return;
        }
        // after a near miss the reel has held its breath already
        int t = tick - nudge - (teaseAfter ? 0 : HOLD_TICKS);
        if (t >= 1 && t <= SLIDE_TICKS) {
            double u = t / (double) SLIDE_TICKS;
            double e = u * u * (3 - 2 * u);
            pos = slideFrom + (winner - slideFrom) * e;
            layout(pos);
        }
        if (t == SLIDE_TICKS + 1) lockIn();
        if (t > SLIDE_TICKS + 1 && t < revealAt && t % 3 == 0) allBulbs(t % 6 == 0, bulbColor);
        if (t >= revealAt) startReveal();
    }

    /**
     * "So close": the reel creeps on toward the rarer card right after the power, to just before it would tick over,
     * holds there with a heartbeat and the rarer one's name showing... and falls back with a clunk.
     */
    private void nudgeTick(int k) {
        Power tease = cardAt(winner + 1);
        if (k <= CREEP_TICKS) {
            double u = k / (double) CREEP_TICKS;
            double e = u * u * (3 - 2 * u);
            pos = endPos + (winner + 0.47 - endPos) * e;
            layout(pos);
            if (k % 4 == 0) sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.35f, 1.9f);
        }
        if (k == CREEP_TICKS && tease != null) {
            sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.9f, 1.25f);
            sound(Sound.BLOCK_BELL_RESONATE, 0.5f, 1.4f);
            if (plate != null) plate.text(nameFor(tease));
            if (marker != null) marker.setBackgroundColor(argb(240, rarityColor(tease.rarity())));
            chase(bulbStep + 1, rarityColor(tease.rarity()));
            signRarity(tease.rarity());
            actionBar(Component.text("✦ So close... ", NamedTextColor.GRAY).append(tease.rarity().display()));
        }
        if (k == CREEP_TICKS + TEASE_HOLD) {
            // it falls back onto the power
            slideFrom = pos;
            sound(Sound.ITEM_SHIELD_BLOCK, 0.6f, 0.8f);
            sound(Sound.BLOCK_ANVIL_LAND, 0.3f, 1.6f);
            if (plate != null) plate.text(nameFor(result));
            if (marker != null) marker.setBackgroundColor(argb(235, rarityColor(result.rarity())));
            if (sign != null && sign.isValid()) sign.text(signText(-10));
        }
    }

    /**
     * The card is in the middle and powers up through the rarities, one step every CLIMB_STEP ticks (grey, blue,
     * purple, gold, red, violet) until it reaches its own: none for Common, five steps for VoidBorn. Each step lights
     * the card, the marker and the bulbs in that rarity's colour with a chime a little higher. Then the real lock:
     * a flash, a ring, a fanfare and its odds.
     */
    private void lockIn() {
        Rarity r = result.rarity();
        climbTicks = r.ordinal() * CLIMB_STEP;
        revealAt = SLIDE_TICKS + 8 + climbTicks;
        if (plate != null) plate.text(nameFor(result));
        for (int s = 0; s < r.ordinal(); s++) {
            Rarity step = Rarity.values()[s];
            int at = s * CLIMB_STEP;
            if (at == 0) climbStep(step, s);
            else afterTicks(at, () -> climbStep(step, step.ordinal()));
        }
        if (climbTicks == 0) locked();
        else afterTicks(climbTicks, this::locked);
    }

    /** One step of the climb: everything in this rarity's colour, a small flash and a chime. */
    private void climbStep(Rarity step, int s) {
        if (phase != Phase.SETTLE && phase != Phase.FLIP) return;
        Color c = rarityColor(step);
        paintCard(shown.get(winner), c);
        // the Cards of Fate: the picked card's back lights up in the colour, and the light behind it, brighter each step
        if (cards) {
            paintBack(picked, c);
            paintSpot(c, 1f + 0.12f * s);
        }
        if (marker != null) marker.setBackgroundColor(argb(240, c));
        allBulbs(true, c);
        signRarity(step);
        dsp.flash(center.clone().add(toPlayer.clone().multiply(0.1)), c, (1.3f + 0.3f * s) * (float) zoom, 4);
        bar.name(step.display());
        bar.color(barColor(step));
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, note(5 + 2 * s));
        sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, note(5 + 2 * s));
    }

    /** The real lock: it lights up in its own rarity's colour, a fanfare plays and the odds show. */
    private void locked() {
        if (phase != Phase.SETTLE && phase != Phase.FLIP) return;
        Rarity r = result.rarity();
        Color rc = rarityColor(r);
        Card c = shown.get(winner);
        dsp.flash(center, Color.WHITE, 2.0f * (float) zoom, 5);
        dsp.flash(center, rc, 3.2f * (float) zoom, 9);
        dsp.pulse(center.clone().add(toPlayer.clone().multiply(0.1)), rc, 0.5f, (float) (cardH * 2.6 / 0.2), 240, 8, 1, 12);
        paintCard(c, rc);
        if (marker != null) marker.setBackgroundColor(argb(240, rc));
        allBulbs(true, rc);
        signRarity(r);
        dsp.shockwave(center, TIER_THEMES[r.ordinal()], 0.3, 2.4, 18, 8, 0.2f);
        bar.name(r.display());
        bar.color(barColor(r));
        bar.progress(1f);
        // a little fanfare that ends on a high note: two notes for Common, all seven for VoidBorn
        fanfare(Sound.BLOCK_NOTE_BLOCK_BELL, 2 + r.ordinal(), 0.8f);
        String chance = oneIn(r);
        Component locked = Component.text("✔ ", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true).append(r.display());
        if (!chance.isEmpty()) locked = locked.append(Component.text("  ·  " + chance, NamedTextColor.GRAY));
        actionBar(locked);
    }

    // =====================================================================================
    //                            4. REVEAL: the power becomes yours
    // =====================================================================================

    private void startReveal() {
        phase = Phase.REVEAL;
        tick = 0;
        Theme t = result.theme();
        Rarity r = result.rarity();
        Color rc = rarityColor(r);

        // every other card drops out of the reel, the ones beside the power last
        Card win = shown.remove(winner);
        for (Map.Entry<Integer, Card> e : shown.entrySet()) {
            dropCard(e.getValue(), Math.max(0, 5 - Math.abs(e.getKey() - winner)));
        }
        shown.clear();

        // the Cards of Fate: the picked card's icon stays, the cards fall away
        ItemDisplay kept = cards ? clearTable() : null;
        // the power takes the stage, under its rarity
        if (kept != null) {
            hero = kept;
        } else if (win != null && win.icon.isValid()) {
            hero = win.icon;
            shrinkAway(win.back, 10);
            shrinkAway(win.rim, 10);
        } else {
            hero = own(dsp.item(center.clone().add(toPlayer.clone().multiply(0.06)), Heads.of(result),
                    Displays.frontTf(new Quaternionf(), 0.01f), 0));
            hero.setBillboard(Display.Billboard.CENTER);
        }
        // (on its card it was pressed flat, see CARD_DEPTH: now it swells to its full depth)
        dsp.glide(hero, heroPoint(), 6, 1);
        dsp.animate(hero, Displays.frontTf(new Quaternionf(), 1.7f * (float) zoom), 8, 1);
        if (glow) {
            hero.setGlowing(true);
            hero.setGlowColorOverride(t.rawPrimary());
        }
        // VoidBorn breaks the window before it goes
        if (r == Rarity.SECRET) shatter();
        for (TextDisplay d : new TextDisplay[]{panel, frameTop, frameBottom, marker, arrowTop, arrowBottom}) {
            if (d != null) shrinkAway(d, 8);
        }
        panel = null;
        frameTop = null;
        frameBottom = null;
        marker = null;
        arrowTop = null;
        arrowBottom = null;
        // the machine goes too: the bulbs one after another, and the lever
        for (int k = 0; k < bulbs.size(); k++) {
            TextDisplay b = bulbs.get(k);
            if (b.isValid()) shrinkAway(b, 3 + k % 6);
        }
        bulbs.clear();
        for (TextDisplay d : new TextDisplay[]{leverShaft, leverKnob, leverHub, backGlow, payline, sign}) {
            if (d != null && d.isValid()) shrinkAway(d, 6);
        }
        for (TextDisplay gem : gems) {
            if (gem.isValid()) shrinkAway(gem, 5);
        }
        gems.clear();
        leverShaft = null;
        leverKnob = null;
        leverHub = null;
        backGlow = null;
        payline = null;
        sign = null;
        // rays of light turn behind the power
        sunburst(t, r);
        // the name plate makes room: the power's name flies together there, letter by letter
        if (plate != null) shrinkAway(plate, 4);
        plate = null;
        forgeName();
        Component rarity = Component.text("★".repeat(r.stars()) + " " + r.label().toUpperCase(Locale.ROOT) + " " + "★".repeat(r.stars()),
                r.color()).decoration(TextDecoration.BOLD, true);
        banner = own(dsp.text(center.clone().add(0, 0.95 * zoom, 0).add(toPlayer.clone().multiply(0.25)), rarity, 0.01f,
                Display.Billboard.CENTER, 0));
        dsp.animate(banner, scaleTf((float) ((r.ordinal() >= Rarity.LEGENDARY.ordinal() ? 1.5 : 1.15) * zoom)), 6, 1);

        Location mid = heroPoint();
        dsp.flash(mid, Color.WHITE, 3f, 7);
        dsp.flash(mid, t.primary(), 4.2f, 10);
        dsp.shockwave(mid, t, 0.4, 3.2, 24, 10, 0.24f);
        dsp.burst(mid, t, 22, 2.4, 12);
        dsp.runeCircle(base.clone().add(0, 0.25, 0), t, 1.8, 8, 60, 1.1f, 0);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 3.0 + r.ordinal() * 0.5, 12, rc, Color.WHITE);
        confetti(t, r);
        // the rarer it is, the bigger it gets
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            dsp.pillar(base.clone(), t.primary(), 140, 1.4f + (r.ordinal() - 3) * 0.4f, 18f, 4, 40);
            dsp.pillar(base.clone(), t.accent(), 240, 0.4f, 20f, 3, 36);
            goldenRain();
            notifyNearby(r);
            if (sky) {
                // the player's own sky darkens: dusk for Legendary, night for Mythic, a storm for VoidBorn
                player.setPlayerTime(r == Rarity.LEGENDARY ? 12800L : 18000L, false);
                if (r == Rarity.SECRET) player.setPlayerWeather(WeatherType.DOWNFALL);
                skyChanged = true;
            }
        }
        if (r.ordinal() >= Rarity.MYTHIC.ordinal()) {
            for (int i = 0; i < 4; i++) {
                double a = i * TAU / 4 + 0.4;
                Location g = base.clone().add(side.clone().multiply(Math.cos(a) * 3)).add(ahead.clone().multiply(Math.sin(a) * 2));
                dsp.strike(g, rc, Color.WHITE, 0.4f, 16, 10);
            }
        }
        // (a black hole behind Void, and behind Eclipse)
        if (result.grand()) dsp.voidHole(mid.clone().add(ahead.clone().multiply(1.4)), t, 3.0f, 40);
        bar.name(result.title());
        bar.color(barColor(r));
        bar.overlay(BossBar.Overlay.PROGRESS);
        bar.progress(1f);
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        sound(t.cast(), 1f, 1f);
        sound(Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 0.9f);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
        if (r == Rarity.SECRET) sound(Sound.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 0.7f);
        absorbed = new boolean[Power.SLOTS];
        int count = FIREWORKS[r.ordinal()];
        shots = !fireworks ? 0 : skipped ? (count + 1) / 2 : count;
    }

    /**
     * The power's name flies together under it, letter by letter: each letter shoots in from somewhere around the window
     * and snaps into place with a crystal click, a little higher each time, in the power's colours from one end to the
     * other. Once every letter is there, a shine runs across the name.
     */
    private void forgeName() {
        String name = result.displayName().toUpperCase(Locale.ROOT);
        int n = name.length();
        if (n == 0) return;
        Theme t = result.theme();
        Location mid = platePoint();
        // a bold capital is 7 pixels wide, 0.025 blocks each at scale 1; long names get smaller to fit the window
        float scale = (float) Math.min(1.6 * zoom, 2 * halfWidth * 0.92 / (n * 0.175));
        double advance = 0.175 * scale;
        int step = skipped ? 1 : 2;
        TextColor from = readable(t.primary());
        TextColor to = readable(t.accent());
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < n; i++) {
            char ch = name.charAt(i);
            if (Character.isWhitespace(ch)) continue;
            Location slot = mid.clone().add(side.clone().multiply((i - (n - 1) / 2.0) * advance));
            Location start = center.clone().add(side.clone().multiply(rnd.nextDouble(-halfWidth, halfWidth)))
                    .add(0, rnd.nextDouble(-0.8, 1.4), 0).add(toPlayer.clone().multiply(rnd.nextDouble(0.2, 1.0)));
            Component text = Component.text(String.valueOf(ch), mixColor(from, to, n <= 1 ? 0 : i / (double) (n - 1)))
                    .decoration(TextDecoration.BOLD, true);
            TextDisplay d = own(dsp.text(start, text, 0.01f, Display.Billboard.CENTER, 0));
            if (d == null) continue;
            int delay = 2 + step * i;
            dsp.glide(d, slot, 6, delay);
            dsp.animate(d, scaleTf(scale), 6, delay);
            letters.add(d);
            letterText.add(text);
            int k = i;
            Color spark = i % 2 == 0 ? t.primary() : t.accent();
            afterTicks(delay + 6L, () -> {
                sound(Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 0.7f, note(4 + Math.min(10, k)));
                dsp.sprite(slot.clone().add(0, 0.2 * scale, 0), spark, 230, 0.22f, 5);
            });
        }
        // the shine: each letter goes white for a moment, one after another
        int sweep = 2 + step * n + 8;
        for (int j = 0; j < letters.size(); j++) {
            TextDisplay d = letters.get(j);
            Component normal = letterText.get(j);
            Component white = normal.color(NamedTextColor.WHITE);
            afterTicks(sweep + j, () -> {
                if (d.isValid()) d.text(white);
            });
            afterTicks(sweep + j + 3L, () -> {
                if (d.isValid()) d.text(normal);
            });
        }
        afterTicks(sweep, () -> sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.3f));
    }

    /**
     * Rays of light in the power's colours behind it, turning slowly while it is shown: 6 faint ones for Common up to
     * 16 long, bright ones for VoidBorn.
     */
    private void sunburst(Theme t, Rarity r) {
        int n = 6 + 2 * r.ordinal();
        rayLength = (float) ((1.5 + 0.22 * r.ordinal()) * zoom);
        rayWidth = (float) (0.1 * zoom);
        int alpha = 70 + 25 * r.ordinal();
        Location at = heroPoint().add(ahead.clone().multiply(0.3));
        for (int i = 0; i < n; i++) {
            float a = (float) (i * TAU / n);
            TextDisplay ray = own(dsp.light(at, LightFont.Pic.RAY, i % 2 == 0 ? t.primary() : t.accent(), alpha, rayTf(a, rayWidth, 0.01f),
                    Display.Billboard.CENTER, 0));
            if (ray == null) continue;
            rays.add(new Ray(ray, a));
            // they shoot out, then turnRays keeps them turning
            dsp.animate(ray, rayTf(a + 0.3f, rayWidth, rayLength), 8, 2);
        }
    }

    /** Turn k of the rays: one long, smooth turn every 22 ticks for as long as the power is shown (from revealTick). */
    private void turnRays(int k) {
        float turn = 0.3f + 0.55f * k;
        for (Ray ray : rays) {
            dsp.animate(ray.display(), rayTf(ray.angle() + turn, rayWidth, rayLength), 22, 1);
        }
    }

    /** A ray from the middle out at angle a (around the line of sight), w wide and len long. */
    private static Transformation rayTf(float a, float w, float len) {
        Quaternionf q = new Quaternionf().rotationZ(a);
        Vector3f mid = q.transform(new Vector3f(0f, len / 2f, 0f));
        return Displays.quadTf(q, w, len, mid);
    }

    /** VoidBorn breaks the window: shards of it fly out in every direction with a crash. */
    private void shatter() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double h = (cardH + 0.45) / 2.0;
        Color violet = rarityColor(Rarity.SECRET);
        for (int i = 0; i < 24; i++) {
            Location from = center.clone().add(side.clone().multiply(rnd.nextDouble(-halfWidth, halfWidth)))
                    .add(0, rnd.nextDouble(-h, h), 0);
            Vector out = from.toVector().subtract(center.toVector());
            if (out.lengthSquared() < 1e-4) out = side.clone();
            Location to = from.clone().add(out.normalize().multiply(1.5 + rnd.nextDouble(2.0)))
                    .add(toPlayer.clone().multiply(rnd.nextDouble(0.2, 1.4))).add(0, rnd.nextDouble(-1.5, 0.8), 0);
            Color c = i % 3 == 0 ? Color.WHITE : i % 3 == 1 ? violet : PANEL;
            dsp.spark(from, to, c, 240, 0.16f + rnd.nextFloat() * 0.12f, 10 + rnd.nextInt(6));
        }
        dsp.flash(center, violet, (float) (4.0 * zoom), 6);
        sound(Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
        sound(Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 0.5f);
    }

    /**
     * Confetti of light rains down over the whole scene for about a second, in the power's colours, its rarity's and
     * white: more pieces for rarer powers (roll.fireworks).
     */
    private void confetti(Theme t, Rarity r) {
        if (!fireworks) return;
        double top = Math.min(ceiling - 0.3, center.getY() - base.getY() + 2.6);
        if (top < 1.2) return;
        Color[] colors = {t.primary(), t.accent(), rarityColor(r), Color.WHITE};
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < CONFETTI[r.ordinal()]; i++) {
            afterTicks(1L + rnd.nextInt(18), () -> {
                ThreadLocalRandom q = ThreadLocalRandom.current();
                Location from = base.clone().add(side.clone().multiply(q.nextDouble(-halfWidth - 0.6, halfWidth + 0.6)))
                        .add(toPlayer.clone().multiply(q.nextDouble(-0.3, 1.2))).add(0, top, 0);
                Location to = from.clone().add(side.clone().multiply(q.nextDouble(-0.8, 0.8)))
                        .add(toPlayer.clone().multiply(q.nextDouble(-0.3, 0.5)));
                to.setY(base.getY() + 0.1);
                dsp.spark(from, to, colors[q.nextInt(colors.length)], 235, 0.09f + q.nextFloat() * 0.07f, 22 + q.nextInt(10));
            });
        }
        sound(Sound.ENTITY_ALLAY_ITEM_THROWN, 0.8f, 1.4f);
    }

    /** Legendary and up: a shower of gold and white falls all around the player for two seconds (roll.fireworks). */
    private void goldenRain() {
        if (!fireworks) return;
        Location feet = player.getLocation();
        double top = Math.min(headroom(feet) - 0.3, 3.8);
        if (top < 1.6) return;
        for (int wave = 0; wave < 8; wave++) {
            afterTicks(1L + wave * 5L, () -> {
                ThreadLocalRandom q = ThreadLocalRandom.current();
                for (int i = 0; i < 4; i++) {
                    double a = q.nextDouble(TAU);
                    double d = q.nextDouble(0.6, 2.4);
                    Location from = feet.clone().add(Math.cos(a) * d, top, Math.sin(a) * d);
                    Location to = from.clone().add(q.nextDouble(-0.3, 0.3), 0, q.nextDouble(-0.3, 0.3));
                    to.setY(feet.getY() + 0.1);
                    dsp.spark(from, to, q.nextInt(3) == 0 ? Color.WHITE : GOLD, 235, 0.1f, 18 + q.nextInt(8));
                }
            });
        }
        sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.1f);
    }

    /** A card leaves the reel: it falls and shrinks away (later the closer it was to the power). */
    private void dropCard(Card c, int delay) {
        if (c.rim.isValid()) {
            Location down = c.rim.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
            dsp.glide(c.rim, down, 8, 1 + delay);
            dsp.animate(c.rim, Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), 8, 1 + delay);
            removeLater(c.rim, 10 + delay);
        }
        if (c.icon.isValid()) {
            Location down = c.icon.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
            dsp.glide(c.icon, down, 8, 1 + delay);
            dsp.animate(c.icon, Displays.frontTf(new Quaternionf().rotateZ(1.5f), 0.01f), 8, 1 + delay);
            removeLater(c.icon, 10 + delay);
        }
        if (c.back.isValid()) {
            Location down = c.back.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
            dsp.glide(c.back, down, 8, 1 + delay);
            dsp.animate(c.back, Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), 8, 1 + delay);
            removeLater(c.back, 10 + delay);
        }
    }

    /** Where the power floats once it is revealed: the middle of the window, a little toward the player. */
    private Location heroPoint() {
        return center.clone().add(toPlayer.clone().multiply(0.3));
    }

    private void revealTick() {
        Theme t = result.theme();
        int n = Power.SLOTS;
        int gap = skipped ? 2 : 3;
        int first = 10;
        int absorbStart = first + gap * n + (skipped ? 6 : 14);
        // its abilities appear around it, circle it, then sink into it one by one
        for (int j = 0; j < n; j++) {
            if (tick == first + gap * j) spawnName(j, n);
            if (tick == absorbStart + 4 * j) absorbName(j, n);
        }
        if (tick % 2 == 0) placeNames(n, gap, first);
        // fireworks of light (roll.fireworks), in the power's colours and the rarity's
        int every = skipped ? 3 : 4;
        if (tick >= 3 && (tick - 3) % every == 0) {
            int j = (tick - 3) / every;
            if (j < shots) firework(j, j % 2 == 0 ? t : TIER_THEMES[result.rarity().ordinal()]);
        }
        int flyAt = absorbStart + 4 * n + 4;
        if (!rays.isEmpty() && tick >= 10 && (tick - 10) % 22 == 0) turnRays(1 + (tick - 10) / 22);
        if (tick < flyAt && tick % 3 == 0) {
            Fx.ring(heroPoint(), toPlayer, (0.9 + (tick % 12) * 0.05) * zoom, 14, tick * 0.2, t.primary(), 0.9f);
        }
        if (tick == flyAt) flyToPlayer();
        if (tick >= flyAt + 9) finish();
    }

    /** "• Maw of Nothing" (the ultimate: "✦ The Black Moon") appears around the power. */
    private void spawnName(int j, int n) {
        Theme t = result.theme();
        AbilitySpec a = plugin.powers().spec(result, j + 1);
        boolean ult = a.ultimate();
        Component c = Component.text((ult ? "✦ " : "• ") + a.name(), t.text()).decoration(TextDecoration.BOLD, ult);
        TextDisplay d = own(dsp.text(heroPoint(), c, 0.01f, Display.Billboard.CENTER, 0));
        Location at = namePoint(j, n);
        dsp.glide(d, at, 4, 1);
        dsp.animate(d, scaleTf((float) ((ult ? 0.7 : 0.58) * zoom)), 4, 1);
        names.add(d);
        dsp.sprite(at, t.accent(), 230, 0.3f, 8);
        sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, note(6 + j));
    }

    /** The ability names circle the power slowly (each once it has arrived). */
    private void placeNames(int n, int gap, int first) {
        for (int j = 0; j < names.size(); j++) {
            if (j < absorbed.length && absorbed[j]) continue;
            if (tick < first + gap * j + 5) continue;
            TextDisplay d = names.get(j);
            if (!d.isValid()) continue;
            d.setTeleportDuration(2);
            d.teleport(namePoint(j, n));
        }
    }

    private Location namePoint(int j, int n) {
        double a = tick * 0.07 + j * TAU / Math.max(1, n) + Math.PI / 2;
        return heroPoint().add(side.clone().multiply(Math.cos(a) * 1.5 * zoom)).add(0, Math.sin(a) * 0.95 * zoom, 0)
                .add(toPlayer.clone().multiply(0.1));
    }

    /** One ability sinks into the power, which swells a little more each time, one note higher each time. */
    private void absorbName(int j, int n) {
        if (j >= names.size()) return;
        Theme t = result.theme();
        if (j < absorbed.length) absorbed[j] = true;
        TextDisplay d = names.get(j);
        dsp.glide(d, heroPoint(), 4, 1);
        dsp.animate(d, scaleTf(0.01f), 4, 1);
        removeLater(d, 6);
        float share = (j + 1) / (float) Math.max(1, n);
        dsp.flash(heroPoint(), t.accent(), (1.2f + 0.6f * share) * (float) zoom, 5);
        if (hero != null) {
            dsp.animate(hero, Displays.frontTf(new Quaternionf().rotateZ(0.6f * share), (1.7f + 0.36f * share) * (float) zoom), 3, 1);
        }
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, note(7 + j));
        sound(Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.2f + 0.6f * share);
    }

    /** The power flies into the player's chest. */
    private void flyToPlayer() {
        Theme t = result.theme();
        Location chest = player.getEyeLocation().add(0, -0.45, 0);
        if (hero != null) {
            dsp.glide(hero, chest, 8, 1);
            dsp.animate(hero, Displays.frontTf(new Quaternionf().rotateZ(3f), 0.08f), 8, 1);
        }
        Fx.line(heroPoint(), chest, 0.3, t.primary(), 1.0f);
        if (plate != null) shrinkAway(plate, 5);
        if (banner != null) shrinkAway(banner, 6);
        // the rays fade
        for (Ray ray : rays) {
            if (ray.display().isValid()) shrinkAway(ray.display(), 6);
        }
        rays.clear();
        // the name goes with it, letter by letter
        for (int j = 0; j < letters.size(); j++) {
            TextDisplay d = letters.get(j);
            if (!d.isValid()) continue;
            dsp.glide(d, chest, 7, 1 + j / 2);
            dsp.animate(d, scaleTf(0.01f), 7, 1 + j / 2);
            removeLater(d, 9 + j / 2);
        }
        letters.clear();
        letterText.clear();
        sound(Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 1.2f);
        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.6f);
        // it's theirs: a major chord
        chord(Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f);
    }

    // =====================================================================================
    //                                  THE CARDS ON THE REEL
    // =====================================================================================

    /** Shows the cards around position at on the reel: new ones pop in, ones that left the window go away. */
    private void layout(double at) {
        int lo = (int) Math.ceil(at - visibleSlots);
        int hi = (int) Math.floor(at + visibleSlots);
        Iterator<Map.Entry<Integer, Card>> it = shown.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Card> e = it.next();
            int i = e.getKey();
            if (i < lo || i > hi) {
                removeCard(e.getValue());
                it.remove();
            }
        }
        for (int i = Math.max(0, lo); i <= Math.min(strip.size() - 1, hi); i++) {
            double x = (i - at) * spacing;
            Card c = shown.get(i);
            if (c == null) shown.put(i, spawnCard(i, x));
            else placeCard(c, x);
        }
    }

    private Card spawnCard(int i, double x) {
        Power p = strip.get(i);
        Location at = slotPoint(x);
        float f = lens(x);
        // while the window opens they pop in from the middle out, later at once
        int delay = phase == Phase.OPEN ? 1 + (int) Math.round(Math.abs(x / spacing) * 2) : 1;
        TextDisplay rim = own(dsp.light(at.clone().add(ahead.clone().multiply(drawn ? 0.034 : 0.05)), LightFont.Pic.CARD_FRAME, rimColor(p), rimAlpha(x, p),
                Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), Display.Billboard.CENTER, 0));
        TextDisplay back = own(dsp.light(at.clone().add(ahead.clone().multiply(0.04)), LightFont.Pic.CARD_BODY, cardColor(p), cardAlpha(x),
                Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f()), Display.Billboard.CENTER, 0));
        ItemDisplay icon = own(dsp.item(at.clone().add(toPlayer.clone().multiply(0.06)), Heads.of(p),
                Displays.frontTf(new Quaternionf(), 0.01f), 0));
        icon.setBillboard(Display.Billboard.CENTER);
        rim.setTeleportDuration(2);
        back.setTeleportDuration(2);
        icon.setTeleportDuration(2);
        float stretch = stretch();
        dsp.animate(rim, rimTf(f, stretch), 3, delay);
        dsp.animate(back, faceTf(f, stretch), 3, delay);
        dsp.animate(icon, iconTf(f, stretch), 3, delay);
        Card c = new Card(p, icon, back, rim, age + delay + 3);
        c.lastX = x;
        return c;
    }

    /**
     * Moves a card to x along the reel: bigger and brighter the closer it is to the marker. At speed it smears sideways
     * and fades a little (motion blur), and the rims of Legendary and rarer cards shimmer.
     */
    private void placeCard(Card c, double x) {
        boolean moved = Double.isNaN(c.lastX) || Math.abs(x - c.lastX) > 0.0005;
        c.lastX = x;
        if (!moved && age < c.readyAt) return;
        Location at = slotPoint(x);
        float f = lens(x);
        boolean sized = age >= c.readyAt;
        float stretch = stretch();
        double fade = 1.0 - 0.35 * blur;
        if (c.rim.isValid()) {
            if (moved) c.rim.teleport(at.clone().add(ahead.clone().multiply(0.05)));
            if (sized && moved) {
                c.rim.setInterpolationDelay(0);
                c.rim.setInterpolationDuration(2);
                c.rim.setTransformation(rimTf(f, stretch));
                dsp.paint(c.rim, (int) Math.round(rimAlpha(x, c.power) * fade), rimColor(c.power));
            }
        }
        if (c.back.isValid()) {
            if (moved) c.back.teleport(at.clone().add(ahead.clone().multiply(0.04)));
            if (sized && moved) {
                c.back.setInterpolationDelay(0);
                c.back.setInterpolationDuration(2);
                c.back.setTransformation(faceTf(f, stretch));
                dsp.paint(c.back, (int) Math.round(cardAlpha(x) * fade), cardColor(c.power));
            }
        }
        if (c.icon.isValid()) {
            if (moved) c.icon.teleport(at.clone().add(toPlayer.clone().multiply(0.06)));
            if (sized && moved) {
                c.icon.setInterpolationDelay(0);
                c.icon.setInterpolationDuration(2);
                c.icon.setTransformation(iconTf(f, stretch));
            }
        }
    }

    private void removeCard(Card c) {
        dsp.remove(c.icon);
        dsp.remove(c.back);
        dsp.remove(c.rim);
    }

    /** How wide cards smear at the reel's speed right now: 1 = not at all, 1.5 at full speed. */
    private float stretch() {
        return 1f + 0.5f * (float) blur;
    }

    /** A card's face at lens size f, stretched sideways by stretch. */
    private Transformation faceTf(float f, float stretch) {
        return Displays.quadTf(new Quaternionf(), cardW * f * stretch, cardH * f, new Vector3f());
    }

    /** A card's rim: the face plus a thin border all round (thinner toward the ends of the window). */
    private Transformation rimTf(float f, float stretch) {
        float border = (float) (0.09 * zoom) * f;
        return Displays.quadTf(new Quaternionf(), (cardW * f + border) * stretch, cardH * f + border, new Vector3f());
    }

    /** A card's orb at lens size f, stretched sideways by stretch (and pressed flat, see CARD_DEPTH). */
    private Transformation iconTf(float f, float stretch) {
        float s = ICON * (float) zoom * f;
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s * stretch, s, s * CARD_DEPTH), Displays.tilt());
    }

    /** Lights a card in one colour: the rim bright, the face a dark tint of it (the rarity climb, the lock). */
    private void paintCard(Card card, Color c) {
        if (card == null) return;
        dsp.paint(card.rim, 250, c);
        dsp.paint(card.back, 230, Color.fromRGB(mix(c.asRGB(), 0x0B0714, 0.45)));
    }

    /** A point on the reel, x blocks to the right of the marker (as the player sees it). */
    private Location slotPoint(double x) {
        return center.clone().add(side.clone().multiply(x));
    }

    /** 1 at the marker, smaller toward the ends of the window. */
    private float lens(double x) {
        float e = (float) Math.min(1.0, Math.abs(x) / halfWidth);
        return 1f - 0.45f * e * e;
    }

    /** Card faces fade toward the ends of the window. */
    private int cardAlpha(double x) {
        double e = Math.min(1.0, Math.abs(x) / halfWidth);
        return (int) Math.round(clamp(215 - 125 * e, 80, 255));
    }

    /** Card rims fade toward the ends too; those of Legendary and rarer cards shimmer. */
    private int rimAlpha(double x, Power p) {
        double e = Math.min(1.0, Math.abs(x) / halfWidth);
        double a = clamp(240 - 140 * e, 90, 255);
        if (p.rarity().ordinal() >= Rarity.LEGENDARY.ordinal()) a *= 0.8 + 0.2 * Math.sin(age * 0.8);
        return (int) Math.round(a);
    }

    /** A card's face: dark, tinted with its rarity's colour, so the bright rim and the icon stand out. */
    private static Color cardColor(Power p) {
        return Color.fromRGB(mix(p.rarity().color().value(), 0x0B0714, 0.6));
    }

    /** A card's rim: its rarity's colour, a touch lighter. */
    private static Color rimColor(Power p) {
        return Color.fromRGB(mix(p.rarity().color().value(), 0xFFFFFF, 0.1));
    }

    // =====================================================================================
    //            THE CARDS OF FATE (roll.style: cards, the default since 1.44.0)
    // =====================================================================================

    /** Where the deck stands while it is shuffled: the middle, a little toward the player. */
    private Location deckPoint() {
        return center.clone().add(toPlayer.clone().multiply(0.2)).add(0, -0.04 * zoom, 0);
    }

    /** Card j's place in the deck: the first one in front, every next one a little higher and further back. */
    private Location stackPoint(int j) {
        return deckPoint().add(0, 0.022 * zoom * j, 0).add(ahead.clone().multiply(0.06 * j));
    }

    /** Card i's place in the fan, left to right as the player sees it: the outer ones a little lower. */
    private Location slotOf(int i) {
        double k = i - (TABLE_CARDS - 1) / 2.0;
        return center.clone().add(side.clone().multiply(k * (cardW + 0.27 * zoom))).add(0, -0.06 * zoom * k * k, 0);
    }

    /** How far card i leans in the fan: the outer ones lean out, like a hand of cards. */
    private static float tiltOf(int i) {
        return (float) (-(i - (TABLE_CARDS - 1) / 2.0) * 0.12);
    }

    /** A point depth blocks in front of mid (toward the player). */
    private Location partAt(Location mid, double depth) {
        return mid.clone().add(toPlayer.clone().multiply(depth));
    }

    /** The star on a card's back, in colour c. */
    private static Component markText(Color c) {
        return Component.text("✦", TextColor.color(c.asRGB())).decoration(TextDecoration.BOLD, true);
    }

    /** The diamond around the star, in colour c. */
    private static Component frameText(Color c) {
        return Component.text("◇", TextColor.color(c.asRGB())).decoration(TextDecoration.BOLD, true);
    }

    /** A face-up card's stars and name. */
    private static Component labelOf(Power p) {
        Rarity r = p.rarity();
        return Component.text("★".repeat(r.stars()), r.color())
                .append(Component.newline())
                .append(Component.text(p.displayName(), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true));
    }

    private static Transformation tinyQuad() {
        return Displays.quadTf(new Quaternionf(), 0.01f, 0.01f, new Vector3f());
    }

    /** A new card, face down and too small to see yet, with its middle at `at`. */
    private Tarot newTarot(Location at) {
        // 2.8.0: a drawn card (a metal edge, a worn face, a pattern, a seal and an eye), or five panels and two letters
        TextDisplay rim = own(dsp.light(partAt(at, rimDepth), LightFont.Pic.CARD_FRAME, GOLD, 250, tinyQuad(), Display.Billboard.CENTER, 0));
        TextDisplay face = own(dsp.light(partAt(at, D_FACE), LightFont.Pic.CARD_BODY, CARD_BACK, 250, tinyQuad(), Display.Billboard.CENTER, 0));
        TextDisplay core = own(dsp.light(partAt(at, drawn ? D_LINE : D_CORE), LightFont.Pic.CARD_WEAVE, drawn ? CARD_WEAVE : CARD_CORE, 250, tinyQuad(), Display.Billboard.CENTER, 0));
        TextDisplay line = own(dsp.light(partAt(at, drawn ? D_CORE : D_LINE), LightFont.Pic.CARD_SEAL, GOLD, drawn ? 240 : 190, tinyQuad(), Display.Billboard.CENTER, 0));
        TextDisplay eye = dsp.sign(partAt(at, D_MARK), LightFont.Pic.EYE, GOLD, 255, tinyQuad(), Display.Billboard.CENTER, 0);
        TextDisplay mark = own(eye != null ? eye : dsp.text(partAt(at, D_MARK), markText(GOLD), 0.01f, Display.Billboard.CENTER, 0));
        TextDisplay frame = eye != null ? null : own(dsp.text(partAt(at, D_FRAME), frameText(GOLD), 0.01f, Display.Billboard.CENTER, 0));
        Tarot t = new Tarot(rim, face, line, core, mark, frame);
        t.at = at.clone();
        return t;
    }

    /** Every part of a card glides to its place around `to`. */
    private void glideCard(Tarot t, Location to, int ticks) {
        t.at = to.clone();
        glidePart(t.rim, to, rimDepth, ticks);
        glidePart(t.face, to, D_FACE, ticks);
        glidePart(t.line, to, drawn ? D_CORE : D_LINE, ticks);
        glidePart(t.core, to, drawn ? D_LINE : D_CORE, ticks);
        glidePart(t.mark, to, D_MARK, ticks);
        glidePart(t.frame, to, D_FRAME, ticks);
        glidePart(t.label, to, D_LABEL, ticks);
        glidePart(t.icon, to, D_ICON, ticks);
    }

    private void glidePart(Display d, Location mid, double depth, int ticks) {
        if (d != null && d.isValid()) dsp.glide(d, partAt(mid, depth), ticks, 1);
    }

    /** A card glides to `to`, leaning to tilt and growing to size on the way. */
    private void moveCard(Tarot t, Location to, float tilt, float size, int ticks) {
        t.tilt = tilt;
        t.size = size;
        glideCard(t, to, ticks);
        // with the glide, which starts a tick later (see Displays.glide); not once the reveal has taken the card
        afterTicks(1L, () -> {
            if (table.contains(t)) pose(t, 1f, ticks);
        });
    }

    /**
     * Sizes every part of a card for how far it leans and how big it is, squashed sideways by k (1 = facing the
     * player, near 0 = on its edge, halfway through turning over), smoothly over `ticks`.
     */
    private void pose(Tarot t, float k, int ticks) {
        Quaternionf q = new Quaternionf().rotationZ(t.tilt);
        float w = cardW * t.size;
        float h = cardH * t.size;
        float b = (float) (0.07 * zoom) * t.size;
        float in = (float) (0.06 * zoom) * t.size;
        float ln = (float) (0.022 * zoom) * t.size;
        float g = (float) (2.1 * zoom) * t.size;
        if (drawn) {
            // the pictures are all as big as the card; the eye is a little open when the card is on its edge
            morph(t.rim, Displays.quadTf(q, w * 1.03f * k, h * 1.02f, new Vector3f()), ticks);
            for (TextDisplay part : new TextDisplay[]{t.face, t.line, t.core}) morph(part, Displays.quadTf(q, w * k, h, new Vector3f()), ticks);
            morph(t.mark, Displays.pictureTf(q, Math.max(0.001f, w * 0.42f * k), w * 0.42f * t.open, 1), ticks);
            morph(t.icon, orbOnCard(q, (float) (0.8 * zoom) * t.size, k, 0.085f * h), ticks);
            morph(t.label, partTf(q, t.labelScale * t.size, k, -0.41f * h), ticks);
            return;
        }
        morph(t.rim, Displays.quadTf(q, (w + b) * k, h + b, new Vector3f()), ticks);
        morph(t.face, Displays.quadTf(q, w * k, h, new Vector3f()), ticks);
        morph(t.line, Displays.quadTf(q, (w - 2 * in) * k, h - 2 * in, new Vector3f()), ticks);
        morph(t.core, Displays.quadTf(q, (w - 2 * in - 2 * ln) * k, h - 2 * in - 2 * ln, new Vector3f()), ticks);
        morph(t.mark, partTf(q, g, k, -0.11f * g), ticks);
        float g2 = (float) (2.9 * zoom) * t.size;
        morph(t.frame, partTf(q, g2, k, -0.11f * g2), ticks);
        morph(t.icon, orbOnCard(q, (float) (0.88 * zoom) * t.size, k, 0.1f * h), ticks);
        morph(t.label, partTf(q, t.labelScale * t.size, k, -0.42f * h), ticks);
    }

    /** A part of a card (its star or label): s big, turned by q, squashed sideways by k, anchored y above the middle. */
    private static Transformation partTf(Quaternionf q, float s, float k, float y) {
        Vector3f t = new Quaternionf(q).transform(new Vector3f(0f, y, 0f));
        return new Transformation(t, new Quaternionf(q), new Vector3f(Math.max(0.001f, s * k), s, s), new Quaternionf());
    }

    /** The orb on a card, like partTf: it leans a little, so it looks round, and is pressed flat (see CARD_DEPTH). */
    private static Transformation orbOnCard(Quaternionf q, float s, float k, float y) {
        Vector3f t = new Quaternionf(q).transform(new Vector3f(0f, y, 0f));
        return new Transformation(t, new Quaternionf(q), new Vector3f(Math.max(0.001f, s * k), s, s * CARD_DEPTH), Displays.tilt());
    }

    /** Changes a display's size, turn and place from where it is now, smoothly over `ticks`. */
    private static void morph(Display d, Transformation tf, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(Math.max(1, ticks));
        d.setTransformation(tf);
    }

    /** The back of a face-down card in one colour: its edge, the line inside it, its star and the diamond around it. */
    private void paintBack(Tarot t, Color c) {
        if (t == null || t.up) return;
        dsp.paint(t.rim, 250, c);
        dsp.paint(t.line, 200, c);
        mark(t, c);
        if (t.frame != null && t.frame.isValid()) t.frame.text(frameText(c));
    }

    /** The star on a card's back, or the eye, in this colour. */
    private void mark(Tarot t, Color c) {
        if (!t.mark.isValid()) return;
        if (drawn) dsp.paint(t.mark, 255, c);
        else t.mark.text(markText(c));
    }

    /** The soft light glides behind a card w by h (leaning by tilt) with its middle at mid, in colour c. */
    private void spotTo(Location mid, float w, float h, float tilt, Color c, int ticks) {
        if (spotIn == null || spotOut == null) {
            spotIn = own(dsp.light(partAt(mid, D_SPOT), LightFont.Pic.CARD_AURA, c, 0, tinyQuad(), Display.Billboard.CENTER, 0));
            spotOut = own(dsp.light(partAt(mid, D_SPOT - 0.01), LightFont.Pic.CARD_AURA, c, 0, tinyQuad(), Display.Billboard.CENTER, 0));
        }
        float z = (float) zoom;
        Quaternionf q = new Quaternionf().rotationZ(tilt);
        glidePart(spotIn, mid, D_SPOT, ticks);
        glidePart(spotOut, mid, D_SPOT - 0.01, ticks);
        paintSpot(c, 1f);
        int gen = ++spotGen;
        afterTicks(1L, () -> {
            if (gen != spotGen) return;
            // (the drawn light is soft at its edge, so it is bigger, and one of them is enough)
            float more = drawn ? 0.46f : 0.18f;
            morph(spotIn, Displays.quadTf(q, w + more * z, h + more * z, new Vector3f()), ticks);
            morph(spotOut, drawn ? tinyQuad() : Displays.quadTf(q, w + 0.42f * z, h + 0.42f * z, new Vector3f()), ticks);
        });
    }

    /** The light in colour c; strength 1 is normal, above 1 it flares. */
    private void paintSpot(Color c, float strength) {
        dsp.paint(spotIn, Math.round((drawn ? 205 : 95) * strength), c);
        if (!drawn) dsp.paint(spotOut, Math.round(42 * strength), c);
    }

    /** The light goes out where it is. */
    private void spotOff(int ticks) {
        spotGen++;
        morph(spotIn, tinyQuad(), ticks);
        morph(spotOut, tinyQuad(), ticks);
    }

    /** A card steps back into the dark (it wasn't picked). */
    private void dimCard(Tarot t) {
        t.dim = true;
        if (drawn) {
            // it stays a solid card, but no light falls on it any more, and its eye closes
            dsp.paint(t.rim, 250, dark(GOLD));
            dsp.paint(t.face, 250, dark(CARD_BACK));
            dsp.paint(t.line, 240, dark(GOLD));
            dsp.paint(t.core, 240, dark(CARD_WEAVE));
            t.open = 0.12f;
            mark(t, dark(GOLD));
            return;
        }
        dsp.paint(t.rim, 140, GOLD);
        dsp.paint(t.face, 170, CARD_BACK);
        dsp.paint(t.line, 100, GOLD);
        dsp.paint(t.core, 170, CARD_CORE);
        mark(t, Color.fromRGB(0x8A7A3A));
        if (t.frame.isValid()) t.frame.text(frameText(Color.fromRGB(0x6E6230)));
    }

    /** A colour in the dark. */
    private static Color dark(Color c) {
        return Color.fromRGB(mix(c.asRGB(), 0x05030A, 0.55));
    }

    // ---------------------------------------------------------------- DEAL: the deck shuffles and deals itself out

    /** The deck: five face-down cards stacked in the middle, popping in from the back card to the front one. */
    private void buildDeck() {
        for (int j = 0; j < TABLE_CARDS; j++) {
            Tarot t = newTarot(stackPoint(j));
            t.slot = slotOf(j);
            t.slotTilt = tiltOf(j);
            table.add(t);
            afterTicks(2L + (TABLE_CARDS - 1 - j), () -> {
                if (table.contains(t)) pose(t, 1f, 5);
            });
        }
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 2.6, 10, BRAND, Color.WHITE);
        sound(Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 1.2f);
        if (!drawn) return;
        // 2.8.0: a magic circle under the table, and somebody in a hood who deals the cards (if there is room for them)
        for (TextDisplay d : dsp.sigil(base.clone().add(0, 0.06, 0), TIER_THEMES[Rarity.EPIC.ordinal()], 5.4f, 420)) circle.add(own(d));
        float tall = (float) dealerHeight();
        if (tall < 2.8 || behind < 0.6) return;
        dealer = own(dsp.sign(dealerAt(0), LightFont.Pic.WRAITH, DEALER, 16, Displays.pictureTf(new Quaternionf(), tall * 0.42f, tall * 0.84f, 2), Display.Billboard.CENTER, 0));
        dsp.fade(dealer, Displays.pictureTf(new Quaternionf(), tall * 0.5f, tall, 2), 235, 22, 4);
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.9f, 0.6f);
    }

    /** Where the dealer floats: behind the table, a little up and down. */
    private Location dealerAt(double up) {
        return base.clone().add(ahead.clone().multiply(Math.min(1.1, behind))).add(0, dealerHeight() * 0.5 + 0.3 + up, 0);
    }

    private double dealerHeight() {
        return Math.min(4.5, ceiling - 0.5);
    }

    /** The dealer and the circle go when the card has been turned over. */
    private void dismissDealer() {
        dsp.over(circle, 14);
        circle.clear();
        if (dealer != null) {
            sound(Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.6f, 0.6f);
            dsp.glide(dealer, dealerAt(0.7), 14, 1);
            dsp.over(List.of(dealer), 14);
        }
        dealer = null;
    }

    private void dealTick() {
        // light gathers on the deck while it appears
        if (tick < 12 && tick % 3 == 0) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Location from = center.clone().add(side.clone().multiply(rnd.nextDouble(-halfWidth, halfWidth)))
                    .add(0, rnd.nextDouble(-1.2, 1.2), 0).add(ahead.clone().multiply(rnd.nextDouble(0.5, 1.5)));
            dsp.spark(from, deckPoint(), BRAND, 220, 0.12f, 8);
        }
        // it riffles twice
        if (tick == 12 || tick == 22) riffle(true);
        if (tick == 17 || tick == 27) riffle(false);
        // and deals itself out into a fan, one card after another
        for (int j = 0; j < table.size(); j++) {
            if (tick == DEAL_AT + 4 * j) deal(table.get(j), j);
        }
        if (tick >= DEAL_AT + 4 * TABLE_CARDS + 8) startPick();
    }

    /** The deck splits in two, leaning apart (split), or the halves riffle back together, the cards fluttering. */
    private void riffle(boolean split) {
        for (int j = 0; j < table.size(); j++) {
            Tarot t = table.get(j);
            if (split) {
                double dir = j % 2 == 0 ? -1 : 1;
                Location to = stackPoint(j).add(side.clone().multiply(dir * (0.36 + 0.05 * j) * zoom)).add(0, 0.03 * zoom, 0);
                moveCard(t, to, (float) (-dir * 0.2), 1f, 4);
            } else {
                moveCard(t, stackPoint(j), 0f, 1f, 4);
            }
        }
        for (int k = 0; k < 5; k++) {
            float pitch = 1.1f + 0.12f * k;
            afterTicks(1L + k, () -> sound(Sound.ITEM_BOOK_PAGE_TURN, 0.5f, pitch));
        }
    }

    /** A card flies from the deck to its place in the fan in an arc, turning as it goes. */
    private void deal(Tarot t, int j) {
        Location from = t.at.clone();
        Location to = t.slot.clone();
        Location mid = new Location(from.getWorld(), (from.getX() + to.getX()) / 2, (from.getY() + to.getY()) / 2 + 0.3 * zoom,
                (from.getZ() + to.getZ()) / 2).add(toPlayer.clone().multiply(0.2));
        moveCard(t, mid, t.slotTilt + (j % 2 == 0 ? 0.5f : -0.5f), 1.05f, 3);
        afterTicks(3L, () -> {
            if (table.contains(t)) moveCard(t, t.slot, t.slotTilt, 1f, 3);
        });
        afterTicks(6L, () -> {
            if (!table.contains(t)) return;
            sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.35f, 1.9f);
            dsp.sprite(t.slot.clone().add(toPlayer.clone().multiply(0.1)), GOLD, 200, 0.2f, 4);
        });
        sound(Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.4f + 0.05f * j);
        sound(Sound.ENTITY_ALLAY_ITEM_THROWN, 0.35f, 1.3f);
    }

    // ---------------------------------------------------------------- PICK: the player picks a card

    private void startPick() {
        phase = Phase.PICK;
        tick = 0;
        aim = -1;
        hops = 0;
        hopNext = 6;
        hopTotal = 9 + ThreadLocalRandom.current().nextInt(5);
        bar.name(Component.text("✦ Pick a card ✦", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true));
        bar.progress(interactive ? 1f : 0f);
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.5f);
        if (interactive) {
            player.showTitle(Title.title(Component.empty(),
                    Component.text("✦ Pick a card ✦", TextColor.color(GOLD.asRGB())).decoration(TextDecoration.BOLD, true),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(2400), Duration.ofMillis(300))));
            actionBar(Component.text("✦ Look at a card and click to pick it!", NamedTextColor.YELLOW));
        }
    }

    /**
     * The card the player looks at comes up toward them; a click picks it (press). After PICK_TICKS the one they look
     * at is picked. Without roll.interactive a light runs along the cards instead and stops on one. The cards sway a
     * little and the stars on their backs twinkle.
     */
    private void pickTick() {
        if (interactive) {
            setAim(aimed());
            if (tick % 20 == 0) actionBar(Component.text("✦ Look at a card and click to pick it!", NamedTextColor.YELLOW));
            bar.progress((float) clamp(1.0 - tick / (double) PICK_TICKS, 0, 1));
            if (tick >= PICK_TICKS) {
                pick(aim >= 0 ? aim : nearest());
                return;
            }
        } else if (tick >= hopNext) {
            hop();
        }
        if (tick % 16 == 0) sway();
        if (tick % (drawn ? 14 : 5) == 0) twinkle();
        if (dealer != null && tick % 24 == 0) dsp.glide(dealer, dealerAt(tick % 48 == 0 ? 0.09 : -0.05), 24, 1);
    }

    /** The card the player looks at (their eyes within about a card's width of it), -1 for none. */
    private int aimed() {
        Location eye = player.getEyeLocation();
        Vector from = eye.toVector();
        Vector dir = eye.getDirection();
        // the card that is up stays up a little longer, so it doesn't flicker between two cards
        if (aim >= 0 && aim < table.size()) {
            Vector to = table.get(aim).slot.toVector().subtract(from);
            double d = to.length();
            if (d > 0.1 && dir.angle(to) < Math.atan2(cardW * 0.75, d)) return aim;
        }
        int best = -1;
        double bestAngle = Double.MAX_VALUE;
        for (int i = 0; i < table.size(); i++) {
            Vector to = table.get(i).slot.toVector().subtract(from);
            double d = to.length();
            if (d < 0.1) continue;
            double angle = dir.angle(to);
            if (angle < Math.atan2(cardW * 0.6, d) && angle < bestAngle) {
                best = i;
                bestAngle = angle;
            }
        }
        return best;
    }

    /** The card nearest to where the player looks, wherever that is. */
    private int nearest() {
        Location eye = player.getEyeLocation();
        Vector from = eye.toVector();
        Vector dir = eye.getDirection();
        int best = (table.size() - 1) / 2;
        double bestAngle = Double.MAX_VALUE;
        for (int i = 0; i < table.size(); i++) {
            Vector to = table.get(i).slot.toVector().subtract(from);
            if (to.lengthSquared() < 0.01) continue;
            double angle = dir.angle(to);
            if (angle < bestAngle) {
                best = i;
                bestAngle = angle;
            }
        }
        return best;
    }

    /** The player looks at another card (or none): that one comes up toward them, the one before goes back. */
    private void setAim(int i) {
        if (i == aim) return;
        if (aim >= 0 && aim < table.size()) lift(table.get(aim), false);
        aim = i;
        if (aim < 0 || aim >= table.size()) {
            spotOff(3);
            return;
        }
        Tarot t = table.get(aim);
        lift(t, true);
        // the light follows the card they look at
        spotTo(liftedPoint(t), cardW * 1.1f, cardH * 1.1f, t.slotTilt * 0.4f, GOLD, 3);
        sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.5f + 0.1f * aim);
        dsp.flash(t.slot.clone().add(toPlayer.clone().multiply(0.3)), GOLD, (float) (0.5 * zoom), 3);
    }

    /** Where a card the player looks at comes up to: a little higher and toward them. */
    private Location liftedPoint(Tarot t) {
        return t.slot.clone().add(0, 0.2 * zoom, 0).add(toPlayer.clone().multiply(0.35));
    }

    /** A card comes up toward the player and shines (up), or goes back to its place in the fan. */
    private void lift(Tarot t, boolean up) {
        if (t.up) return;
        Location to = up ? liftedPoint(t) : t.slot;
        moveCard(t, to, up ? t.slotTilt * 0.4f : t.slotTilt, up ? 1.1f : 1f, 3);
        paintBack(t, up ? CARD_GLOW : GOLD);
    }

    /** roll.interactive: false - the light runs on to the next card, slower and slower; the card it stops on is picked. */
    private void hop() {
        setAim(aim < 0 ? ThreadLocalRandom.current().nextInt(table.size()) : (aim + 1) % table.size());
        hops++;
        if (hops >= hopTotal) {
            hopNext = Integer.MAX_VALUE;
            afterTicks(14L, () -> pick(aim >= 0 ? aim : nearest()));
        } else {
            hopNext = tick + 2 + hops * hops / 12;
        }
    }

    /** The cards in the fan rise and fall a little, by turns (not the one the player looks at). */
    private void sway() {
        boolean even = (tick / 16) % 2 == 0;
        for (int j = 0; j < table.size(); j++) {
            Tarot t = table.get(j);
            if (j == aim || t.up) continue;
            glideCard(t, t.slot.clone().add(0, ((j % 2 == 0) == even ? 0.035 : -0.035) * zoom, 0), 16);
        }
    }

    /** The star on one of the cards flashes white for a moment. */
    private void twinkle() {
        if (table.isEmpty()) return;
        int j = ThreadLocalRandom.current().nextInt(table.size());
        Tarot t = table.get(j);
        if (j == aim || t.up || !t.mark.isValid()) return;
        mark(t, Color.WHITE);
        // (an eye blinks)
        if (drawn) {
            t.open = 0.1f;
            pose(t, 1f, 2);
        }
        afterTicks(3L, () -> {
            if (phase == Phase.PICK && table.indexOf(t) != aim && !t.up) mark(t, GOLD);
            if (drawn && !t.dim && !t.up && table.contains(t)) {
                t.open = 1f;
                pose(t, 1f, 2);
            }
        });
    }

    // ---------------------------------------------------------------- FLIP: the picked card turns over

    /**
     * The player picked card i: it holds the rolled power. It comes to the front, the others step back into the dark,
     * and what the others hold is drawn now (dealOthers). Then its back climbs the rarities and it turns over.
     */
    private void pick(int i) {
        if (phase != Phase.PICK || i < 0 || i >= table.size()) return;
        phase = Phase.FLIP;
        tick = 0;
        aim = -1;
        picked = table.get(i);
        picked.power = result;
        dealOthers(i);
        Location stage = center.clone().add(toPlayer.clone().multiply(0.65)).add(0, 0.05 * zoom, 0);
        moveCard(picked, stage, 0f, 1.2f, 6);
        paintBack(picked, CARD_GLOW);
        // the light comes along behind it
        spotTo(stage, cardW * 1.2f, cardH * 1.2f, 0f, CARD_GLOW, 6);
        for (Tarot t : table) {
            if (t == picked) continue;
            moveCard(t, t.slot.clone().add(ahead.clone().multiply(0.4)), t.slotTilt, 0.88f, 6);
            dimCard(t);
        }
        // the order the others turn over in: the nearest first, the rarer one beside it last
        flipOrder.clear();
        for (int d = 1; d < table.size(); d++) {
            for (int s = -1; s <= 1; s += 2) {
                int j = i + s * d;
                if (j >= 0 && j < table.size() && j != teaseCard) flipOrder.add(table.get(j));
            }
        }
        if (teaseCard >= 0) flipOrder.add(table.get(teaseCard));
        climbTicks = result.rarity().ordinal() * CLIMB_STEP;
        flipAt = SUSPENSE + climbTicks;
        tableDoneAt = flipAt + 16 + 5 * flipOrder.size() + (teaseCard >= 0 ? 8 : 0) + 22;
        player.clearTitle();
        bar.name(Component.text("✦ Your card... ✦", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true));
        bar.progress(0f);
        actionBar(Component.text("✦ Your card...", TextColor.color(GOLD.asRGB())));
        sound(Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7f, 1.5f);
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
        dsp.flash(stage, GOLD, (float) (1.1 * zoom), 5);
        dsp.burst(stage, TIER_THEMES[Rarity.LEGENDARY.ordinal()], 12, 0.9, 8);
    }

    /** What the cards that weren't picked hold: random powers, and often a rarer one right beside the picked card. */
    private void dealOthers(int mine) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        teaseCard = -1;
        for (int j = 0; j < table.size(); j++) {
            if (j != mine) table.get(j).power = randomCard(rnd, result);
        }
        Rarity r = result.rarity();
        if (r != Rarity.SECRET && table.size() > 1 && rnd.nextDouble() < 0.55) {
            Power tease = rarerThan(r, rnd);
            if (tease != null) {
                int j = mine == 0 ? 1 : mine == table.size() - 1 ? mine - 1 : mine + (rnd.nextBoolean() ? 1 : -1);
                table.get(j).power = tease;
                teaseCard = j;
            }
        }
    }

    /**
     * The picked card trembles in front of the player with a heartbeat, its back lights up through the rarities to its
     * own (climbStep), and it turns over with the fanfare and the odds (locked). Then the others turn over one by one,
     * the rarer one beside it last ("so close"), and the reveal begins.
     */
    private void flipTick() {
        Rarity r = result.rarity();
        boolean waiting = picked != null && !picked.up && tick < flipAt;
        if (waiting && tick >= 7 && tick % 2 == 0) {
            float shake = 0.02f + 0.04f * tick / (float) Math.max(1, flipAt);
            picked.tilt = tick % 4 == 0 ? shake : -shake;
            pose(picked, 1f, 2);
        }
        if (waiting && tick >= 6 && (tick - 6) % 12 == 0) {
            sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.8f, 0.9f + 0.4f * tick / (float) Math.max(1, flipAt));
        }
        if (tick >= SUSPENSE && tick < flipAt && (tick - SUSPENSE) % CLIMB_STEP == 0) {
            int s = (tick - SUSPENSE) / CLIMB_STEP;
            if (s < r.ordinal()) climbStep(Rarity.values()[s], s);
        }
        if (tick == flipAt && picked != null) {
            picked.tilt = 0f;
            flipOver(picked, true);
            afterTicks(3L, this::locked);
        }
        for (int j = 0; j < flipOrder.size(); j++) {
            boolean tease = teaseCard >= 0 && j == flipOrder.size() - 1;
            if (tick == flipAt + 16 + 5 * j + (tease ? 8 : 0)) {
                Tarot t = flipOrder.get(j);
                flipOver(t, false);
                if (tease) afterTicks(3L, () -> soClose(t));
            }
        }
        // (whoever dealt them has seen enough once the card is turned over)
        if (tick == flipAt + 6) dismissDealer();
        if (tick >= tableDoneAt) startReveal();
    }

    /** A card turns over: it narrows to its edge, shows what it holds, and widens again (6 ticks in all). */
    private void flipOver(Tarot t, boolean mine) {
        if (!table.contains(t) || t.up) return;
        pose(t, 0.04f, 3);
        sound(Sound.ITEM_BOOK_PAGE_TURN, mine ? 1f : 0.7f, mine ? 0.8f : 1.3f);
        afterTicks(3L, () -> {
            if (!table.contains(t) || t.up) return;
            showFace(t);
            pose(t, 1f, 3);
            Location at = t.at.clone().add(toPlayer.clone().multiply(0.1));
            Rarity tr = t.power.rarity();
            if (mine) {
                // the light behind it flares in its rarity's colour and grows a little
                spotTo(t.at, cardW * t.size * 1.12f, cardH * t.size * 1.12f, 0f, rarityColor(tr), 4);
                paintSpot(rarityColor(tr), 1.7f);
                dsp.flash(at, Color.WHITE, (float) (1.4 * zoom), 4);
                dsp.flash(at, rarityColor(tr), (float) (2.0 * zoom), 8);
                dsp.burst(at, TIER_THEMES[tr.ordinal()], 18, 1.3, 10);
                sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.9f, 1.2f);
            } else {
                dsp.sprite(at, rarityColor(tr), 220, 0.25f, 5);
            }
        });
    }

    /** Halfway through turning over, a card shows what it holds: its rarity's colours, its icon, its stars and name. */
    private void showFace(Tarot t) {
        if (!table.contains(t) || t.up || !t.face.isValid()) return;
        t.up = true;
        if (t.power == null) t.power = t == picked ? result : randomCard(ThreadLocalRandom.current(), result);
        Power p = t.power;
        int rc = p.rarity().color().value();
        int a = t.dim && !drawn ? 190 : 245;
        if (drawn) {
            // its rarity's metal, a dark face, and a window for its orb (darker for the cards that weren't picked)
            Color metal = Color.fromRGB(mix(rc, 0xFFFFFF, 0.2));
            dsp.paint(t.rim, 250, t.dim ? dark(metal) : metal);
            dsp.paint(t.face, 250, Color.fromRGB(mix(rc, 0x0B0714, t.dim ? 0.82 : 0.68)));
            dsp.redraw(t.line, LightFont.Pic.CARD_WINDOW, t.dim ? dark(metal) : metal);
            dsp.remove(t.core);
        } else {
            dsp.paint(t.rim, a, Color.fromRGB(mix(rc, 0xFFFFFF, 0.12)));
            dsp.paint(t.face, a, Color.fromRGB(mix(rc, 0x0B0714, 0.6)));
            dsp.paint(t.line, t.dim ? 110 : 170, Color.fromRGB(rc));
            dsp.paint(t.core, a, Color.fromRGB(mix(rc, 0x0B0714, 0.8)));
        }
        dsp.remove(t.mark);
        dsp.remove(t.frame);
        Quaternionf q = new Quaternionf().rotationZ(t.tilt);
        float h = cardH * t.size;
        t.icon = own(dsp.item(partAt(t.at, D_ICON), Heads.of(p), orbOnCard(q, (float) (0.88 * zoom) * t.size, 0.04f, 0.1f * h), 0));
        if (t.icon != null) {
            t.icon.setBillboard(Display.Billboard.CENTER);
            if (t.dim) t.icon.setBrightness(new Display.Brightness(10, 10));
        }
        String name = p.displayName();
        t.labelScale = (float) Math.min(0.3 * zoom, 0.82 * cardW / (0.175 * Math.max(4, name.length())));
        t.label = own(dsp.text(partAt(t.at, D_LABEL), labelOf(p), 0.01f, Display.Billboard.CENTER, 0));
        if (t.label != null) t.label.setLineWidth(400);
    }

    /** The rarer card beside the picked one has turned over: so close. */
    private void soClose(Tarot t) {
        if (phase != Phase.FLIP || t.power == null) return;
        Rarity tr = t.power.rarity();
        dsp.flash(t.at.clone().add(toPlayer.clone().multiply(0.1)), rarityColor(tr), (float) (1.3 * zoom), 6);
        sound(Sound.BLOCK_BELL_RESONATE, 0.6f, 1.3f);
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.8f, 1.1f);
        actionBar(Component.text("✦ So close... ", NamedTextColor.GRAY).append(tr.display())
                .append(Component.text(" was right beside it!", NamedTextColor.GRAY)));
    }

    /**
     * The reveal takes over the table: the picked card's icon stays as the power while the card around it fades, and
     * the other cards fall away, the ones beside it last. Returns that icon, or null if the card never turned over.
     */
    private ItemDisplay clearTable() {
        dismissDealer();
        ItemDisplay keep = null;
        int mine = picked == null ? -1 : table.indexOf(picked);
        for (int j = 0; j < table.size(); j++) {
            Tarot t = table.get(j);
            if (t == picked && t.icon != null && t.icon.isValid()) {
                keep = t.icon;
                for (Display d : new Display[]{t.rim, t.face, t.line, t.core, t.mark, t.frame, t.label}) {
                    if (d != null && d.isValid()) shrinkAway(d, 8);
                }
            } else {
                int delay = mine < 0 ? j : Math.max(0, 5 - Math.abs(j - mine));
                for (Display d : new Display[]{t.rim, t.face, t.line, t.core, t.mark, t.frame, t.icon, t.label}) dropPart(d, delay);
            }
        }
        table.clear();
        flipOrder.clear();
        picked = null;
        aim = -1;
        // the light fades with them
        spotGen++;
        if (spotIn != null && spotIn.isValid()) shrinkAway(spotIn, 8);
        if (spotOut != null && spotOut.isValid()) shrinkAway(spotOut, 8);
        spotIn = null;
        spotOut = null;
        return keep;
    }

    /** A part of a card that wasn't picked falls and shrinks away. */
    private void dropPart(Display d, int delay) {
        if (d == null || !d.isValid()) return;
        Location down = d.getLocation().add(0, -1.6, 0).add(ahead.clone().multiply(0.4));
        dsp.glide(d, down, 8, 1 + delay);
        dsp.animate(d, scaleTf(0.01f), 8, 1 + delay);
        removeLater(d, 10 + delay);
    }

    // =====================================================================================
    //                                SKIP, FINISH, CLEANUP
    // =====================================================================================

    /** Sneaking skips to the reveal: the reel jumps to the power at once. */
    @Override
    public void skip() {
        if (done || phase == Phase.REVEAL || age < 20) return;
        skipped = true;
        Iterator<Map.Entry<Integer, Card>> it = shown.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Card> e = it.next();
            // (before the brake no card is the power yet: winner is -1 and every card goes)
            if (e.getKey() == winner) continue;
            removeCard(e.getValue());
            it.remove();
        }
        if (winner >= 0) pos = winner;
        bar.name(result.rarity().display());
        startReveal();
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.2f);
    }

    private void finish() {
        if (done) return;
        done = true;
        stop();
        cleanup();
        manager.finished(player);
        plugin.powers().setRolling(player, false);
        if (player.isOnline()) Reveal.play(plugin, player, result, true);
    }

    @Override
    public void stop() {
        try {
            cancel();
        } catch (IllegalStateException ignored) {
            // not scheduled
        }
    }

    @Override
    public void cleanup() {
        for (Display d : scene) dsp.remove(d);
        scene.clear();
        shown.clear();
        names.clear();
        letters.clear();
        letterText.clear();
        bulbs.clear();
        gems.clear();
        rays.clear();
        table.clear();
        flipOrder.clear();
        picked = null;
        spotIn = null;
        spotOut = null;
        dealer = null;
        circle.clear();
        leverShaft = null;
        leverKnob = null;
        leverHub = null;
        backGlow = null;
        payline = null;
        sign = null;
        hero = null;
        panel = null;
        frameTop = null;
        frameBottom = null;
        marker = null;
        arrowTop = null;
        arrowBottom = null;
        plate = null;
        banner = null;
        if (bar != null) player.hideBossBar(bar);
        if (skyChanged && player.isOnline()) {
            player.resetPlayerTime();
            player.resetPlayerWeather();
        }
        skyChanged = false;
    }

    // =====================================================================================
    //                              FIREWORKS OF LIGHT (roll.fireworks)
    // =====================================================================================

    /**
     * A firework of light: a spark shoots up from the ground beside the scene and bursts into a ball, a ring or a willow
     * in the colours of t. Display entities like every other effect, not a real rocket, so it can't hurt anyone. Left
     * out under a low ceiling. k picks the side (they take turns left and right) and the burst.
     */
    private void firework(int k, Theme t) {
        if (!fireworks || base == null) return;
        double top = Math.min(ceiling - 0.4, 6.2);
        if (top < 3.4) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double across = (k % 2 == 0 ? 1 : -1) * rnd.nextDouble(1.8, 4.2);
        Location at = base.clone().add(side.clone().multiply(across)).add(ahead.clone().multiply(rnd.nextDouble(0.1, behind)))
                .add(0, rnd.nextDouble(Math.max(3.0, top - 2.2), top), 0);
        Location from = new Location(at.getWorld(), at.getX(), base.getY() + 0.2, at.getZ());
        int rise = 7 + rnd.nextInt(4);
        TextDisplay rocket = own(dsp.roundOrb(from, Color.WHITE, 0.9f, 255, rise + 1));
        dsp.glide(rocket, at, rise, 1);
        dsp.spark(from, at, t.accent(), 230, 0.12f, rise);
        soundAt(from, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.9f, 0.9f + rnd.nextFloat() * 0.3f);
        int kind = k % 3;
        afterTicks(rise + 1L, () -> burstFirework(at, t, kind));
    }

    /** The burst: a ball of light, a ring that faces the player, or a willow of light that spreads out and falls. */
    private void burstFirework(Location at, Theme t, int kind) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        dsp.flash(at, Color.WHITE, 1.4f, 4);
        dsp.flash(at, t.primary(), 2.6f, 8);
        double size = 1.5 + rnd.nextDouble(0.7);
        int n = 16;
        switch (kind) {
            case 0 -> dsp.burst(at, t, n + 2, size, 12);
            case 1 -> {
                double turn = rnd.nextDouble(TAU);
                for (int i = 0; i < n; i++) {
                    double a = turn + i * TAU / n;
                    Location to = at.clone().add(side.clone().multiply(Math.cos(a) * size)).add(0, Math.sin(a) * size, 0);
                    dsp.spark(at, to, i % 2 == 0 ? t.primary() : t.accent(), 240, 0.17f, 11);
                }
                dsp.pulse(at, t.accent(), 0.5f, (float) (size * 2 / 0.2), 230, 6, 1, 10);
            }
            default -> {
                for (int i = 0; i < n; i++) {
                    double a = i * TAU / n;
                    double spread = size * (0.6 + rnd.nextDouble(0.3));
                    Location to = at.clone().add(side.clone().multiply(Math.cos(a) * spread))
                            .add(ahead.clone().multiply(Math.sin(a) * spread * 0.6)).add(0, -1.0 - rnd.nextDouble(1.0), 0);
                    Color c = i % 3 == 0 ? Color.WHITE : (i % 3 == 1 ? t.primary() : t.accent());
                    dsp.spark(at, to, c, 230, 0.14f, 16 + rnd.nextInt(5));
                }
            }
        }
        soundAt(at, kind == 0 ? Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST : Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f,
                0.9f + rnd.nextFloat() * 0.2f);
        // and it crackles
        afterTicks(9L, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 4; i++) {
                Location glint = at.clone().add(r.nextDouble(-1.4, 1.4), r.nextDouble(-1.2, 0.8), r.nextDouble(-1.4, 1.4));
                dsp.sprite(glint, Color.WHITE, 240, 0.12f, 4);
            }
            soundAt(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.0f + r.nextFloat() * 0.3f);
        });
    }

    // =====================================================================================
    //                                       HELPERS
    // =====================================================================================

    /** Remembers a display so cleanup always removes it (null when the server was too crowded to make it). */
    private <T extends Display> T own(T d) {
        if (d != null) scene.add(d);
        return d;
    }

    private void shrinkAway(Display d, int ticks) {
        dsp.animate(d, scaleTf(0.01f), ticks, 1);
        removeLater(d, ticks + 2);
    }

    private void removeLater(Display d, int ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> dsp.remove(d), Math.max(1, ticks));
    }

    private void sound(Sound s, float volume, float pitch) {
        Sounds.playTo(player, s, volume, pitch);
    }

    /** A sound that comes from a place in the scene (a firework going up or bursting). Only this player hears it. */
    private void soundAt(Location at, Sound s, float volume, float pitch) {
        Sounds.playTo(player, at, s, volume, pitch);
    }

    /** Runs a later step of the roll in this many ticks, unless the roll is over by then. */
    private void afterTicks(long ticks, Runnable step) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!done && player.isOnline()) step.run();
        }, Math.max(1L, ticks));
    }

    /** The minor scale from F#3 (note-block pitch 0.5) up: degree 7 is pitch 1.0 and 14 is 2.0, as high as a sound goes. */
    private static float note(int degree) {
        int d = Math.max(0, Math.min(14, degree));
        int semitones = 12 * (d / 7) + SCALE[d % 7];
        return (float) (0.5 * Math.pow(2, semitones / 12.0));
    }

    /** A little fanfare going up (root, third, fifth...), two ticks a note, that always ends on the high root. */
    private void fanfare(Sound instrument, int count, float volume) {
        int notes = Math.max(1, Math.min(count, ARPEGGIO.length));
        int first = ARPEGGIO.length - notes;
        for (int i = 0; i < notes; i++) {
            float pitch = note(ARPEGGIO[first + i]);
            if (i == 0) sound(instrument, volume, pitch);
            else afterTicks(2L * i, () -> sound(instrument, volume, pitch));
        }
    }

    /** Root, third and fifth at once: a minor chord (1.46.0; it was major). */
    private void chord(Sound instrument, float volume) {
        sound(instrument, volume, note(7));
        sound(instrument, volume, note(9));
        sound(instrument, volume, note(11));
    }

    private void actionBar(Component c) {
        player.sendActionBar(c);
        quietUntil = age + 40;
    }

    /** Players close by see how rare the power is. */
    private void notifyNearby(Rarity r) {
        Component msg = Component.text("✦ " + player.getName() + (cards ? "'s card turned up " : "'s reel landed on "),
                NamedTextColor.GRAY).append(r.display());
        for (Player o : player.getWorld().getPlayers()) {
            if (o.equals(player) || o.getLocation().distanceSquared(player.getLocation()) > 48 * 48) continue;
            plugin.hud().news(o, msg, r.color(), 60, -1);
        }
    }

    /** "1 in 13": the chance of rolling this rarity right now ("" if it can't be rolled). */
    private String oneIn(Rarity r) {
        double c = 0;
        for (Power p : Power.values()) {
            if (p.rarity() == r) c += plugin.powers().chance(p);
        }
        if (c <= 0) return "";
        return "1 in " + String.format(Locale.US, "%,d", Math.max(1L, Math.round(1 / c)));
    }

    private static Color rarityColor(Rarity r) {
        return Color.fromRGB(r.color().value());
    }

    private static Color argb(int alpha, Color c) {
        return Color.fromARGB(Math.max(0, Math.min(255, alpha)), c.getRed(), c.getGreen(), c.getBlue());
    }

    private static BossBar.Color barColor(Rarity r) {
        return switch (r) {
            case COMMON -> BossBar.Color.WHITE;
            case RARE -> BossBar.Color.BLUE;
            case EPIC -> BossBar.Color.PURPLE;
            case LEGENDARY -> BossBar.Color.YELLOW;
            case MYTHIC -> BossBar.Color.RED;
            case SECRET -> BossBar.Color.PINK;
        };
    }

    private static Transformation scaleTf(float s) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf());
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** A colour light enough to read on the dark scene (a dark one is mixed with white). */
    private static TextColor readable(Color c) {
        int rgb = c.asRGB();
        double lum = (0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF)) / 255.0;
        return TextColor.color(lum >= 0.45 ? rgb : mix(rgb, 0xFFFFFF, 0.5));
    }

    /** a mixed toward b by f (0 = a, 1 = b). */
    private static TextColor mixColor(TextColor a, TextColor b, double f) {
        return TextColor.color(mix(a.value(), b.value(), f));
    }

    /** a mixed toward b by t (0 = a, 1 = b), as RGB. */
    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** The name plate's text: the power's orb and name, and its rarity. */
    private Component nameFor(Power p) {
        // (the orb is a tiny icon for a player who has the pack, else the power's symbol)
        try (Clients.View v = Clients.view(player)) {
            return Component.text()
                    .append(Heads.icon(p))
                    .append(Component.text(" "))
                    .append(p.title())
                    .append(Component.newline())
                    .append(p.rarity().display())
                    .build();
        }
    }
}
