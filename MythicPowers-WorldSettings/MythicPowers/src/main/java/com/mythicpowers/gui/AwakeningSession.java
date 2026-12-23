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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Awakening: how a power is rolled with roll.style: awakening (the default until 1.36.0, when the Reel of Fate
 * took over, see ReelSession). It plays in the world in front of the
 * player, in four acts:
 *
 *  1. GATHER - a ladder of the rarities lights up rung by rung, each with its real odds, and the player's soul streams
 *              out of their chest and gathers into an orb of light on the bottom rung.
 *  2. CLIMB  - the soul charges and breaks through to the next rarity, again and again, up to the one that was rolled.
 *              Every charge looks the same, so nobody can tell when it will stop; sometimes it charges one more time
 *              and fizzles ("so close"). From Legendary up lightning crackles, dusk and night fall over the player
 *              (roll.dramatic-sky), and players nearby are told how high it got.
 *  3. CHOOSE - every power of that rarity bursts out of the soul and circles it like a roulette; one by one they are
 *              knocked out until only the rolled one is left (a rarity with one power in it gets other powers in the
 *              circle instead). Void swallows them in a black hole, Starfall smashes them with meteors and
 *              Eclipse burns them away under a black sun (roll.void-intro, starfall-intro, eclipse-intro). Since 1.33.0
 *              every other power knocks them out in its own way too (roll.signature-endings, see styleFor): lightning,
 *              fire, frost, wind, withering, being dragged in, being erased, roots, acid, a boulder, or for Pandora a
 *              random one each time.
 *  4. BOND   - its 3 abilities circle the power and sink into it one by one, then it flies into the player: Reveal
 *              (title, chat card, announcement).
 * Fireworks of light (roll.fireworks: display entities like every effect, so they hurt nobody) burst over the scene
 * when the rarity is found and when the power is the player's, more for rarer ones, with a short fanfare.
 *
 * The power was decided (and saved) before any of this starts (RollManager.start), so quitting or skipping can't
 * change it. Sneaking skips to the bond (roll.skippable). A boss bar follows the whole roll: the rarity reached, then
 * the powers left, then the power. The scene shrinks to fit under low ceilings.
 */
final class AwakeningSession extends BukkitRunnable implements RollAnimation {

    private enum Phase { GATHER, CLIMB, CHOOSE, BOND }

    /** Within the climb: charging toward the next rarity, a short breath between charges, or locked in. */
    private enum Step { CHARGE, PAUSE, LOCKED }

    /** How the other powers leave the circle. */
    private enum Finale { SHATTER, SWALLOW, METEORS, ECLIPSE, STRIKE, BURN, FREEZE, GUST, WITHER, DRAG, ERASE, ROOTS,
        DISSOLVE, CRUSH, CHAOS }

    /** Pandora (CHAOS) knocks every power out in one of these, picked at random each time. */
    private static final Finale[] CHAOS_STYLES = {Finale.SHATTER, Finale.STRIKE, Finale.BURN, Finale.FREEZE,
            Finale.GUST, Finale.WITHER, Finale.DRAG, Finale.ERASE, Finale.ROOTS, Finale.DISSOLVE, Finale.CRUSH};

    /** How many fireworks of light burst when each rarity is found (Common to ???) and when the power is yours. */
    private static final int[] LOCK_FIREWORKS = {0, 1, 2, 3, 5, 8};
    private static final int[] BOND_FIREWORKS = {2, 3, 4, 5, 7, 10};

    /**
     * The steps of the scale in semitones (see note), and the notes of a fanfare (root, third, fifth, up and up).
     * 1.46.0: harmonic minor instead of major, so the climbs and fanfares sound dark and ominous, not cheerful.
     */
    private static final int[] SCALE = {0, 2, 3, 5, 7, 8, 11};
    private static final int[] ARPEGGIO = {0, 2, 4, 7, 9, 11, 14};

    private static final double TAU = Math.PI * 2;
    /** How many other powers circle a power that is alone in its rarity (Erebus in ???), to be knocked out. */
    private static final int DECOYS = 7;
    /** How far in front of the player the scene stands, at most (closer when a wall is in the way). */
    private static final double MAX_DISTANCE = 5.0;
    /** Height of the lowest rung above the ground. */
    private static final double LEVEL_0 = 0.6;
    private static final Color SOUL = Color.fromRGB(0xF4EEFF);
    private static final Color BRAND = Color.fromRGB(0xB98CFF);
    private static final Color ASH = Color.fromRGB(0x7A7A7A);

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
    /** roll.fireworks: fireworks of light when the rarity is found and when the power is yours. */
    private final boolean fireworks;
    private final Finale finale;

    /** Everything this roll put in the world, so it can always be cleaned up. */
    private final List<Display> scene = new ArrayList<>();

    private Location base;
    private Vector ahead;
    private Vector toPlayer;
    private Vector side;
    /** The middle of the choosing circle (and where the power waits during the bond). */
    private Location heart;
    private double levelStep = 0.72;
    private double circleR = 1.6;
    /** Free space in front of the player, found while picking the way they face. */
    private double open = 7.5;
    /** Free height above the scene (fireworks stay under it, and are left out under a low ceiling). */
    private double ceiling = 6.5;
    /** Free space behind the scene, away from the player (fireworks burst in it, not inside a wall). */
    private double behind = 2.0;
    private BossBar bar;

    private Phase phase = Phase.GATHER;
    /** Ticks in the current phase, and since the start. */
    private int tick;
    private int age;
    /** Until this age the action bar shows something that matters (no "sneak to skip" over it). */
    private int quietUntil;
    private boolean done;
    private boolean skipped;
    private boolean skyChanged;

    // ---------------------------------------------------------------- the climb
    private final List<Rarity> tiers = new ArrayList<>();
    private final List<TextDisplay> labels = new ArrayList<>();
    private final List<TextDisplay> rungs = new ArrayList<>();
    private TextDisplay beam;
    private TextDisplay soul;
    private TextDisplay soulRing;
    private int level;
    private int target;
    private boolean tease;
    private Step step = Step.PAUSE;
    private int stepTick;
    private int stepLength;
    private boolean breaks;

    // ---------------------------------------------------------------- the choosing
    private final List<Power> candidates = new ArrayList<>();
    private final List<ItemDisplay> orbs = new ArrayList<>();
    private int startCount;
    private double spin;
    private Power highlighted;
    private int nextOut = 22;
    private int lastOut = -1;
    private int convergeAt = -1;
    private TextDisplay pointer;
    private TextDisplay plate;
    /** Erebus's black hole or Umbra's black sun, behind the circle. */
    private final List<TextDisplay> backdrop = new ArrayList<>();
    private Location backdropAt;

    // ---------------------------------------------------------------- the bond
    private ItemDisplay winner;
    private TextDisplay bigName;
    private final List<TextDisplay> names = new ArrayList<>();
    private boolean[] absorbed = new boolean[0];
    /** How many fireworks of light the bond sets off (roll.fireworks: 0 when they are off). */
    private int bondShots;

    AwakeningSession(MythicPowers plugin, RollManager manager, Player player, Power result, boolean firstRoll) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.result = result;
        this.firstRoll = firstRoll;
        this.dsp = plugin.displays();
        this.skippable = plugin.getConfig().getBoolean("roll.skippable", true);
        this.sky = plugin.getConfig().getBoolean("roll.dramatic-sky", true);
        this.glow = plugin.getConfig().getBoolean("vfx.glow-outlines", true);
        this.fireworks = plugin.getConfig().getBoolean("roll.fireworks", true);
        if (result == Power.EREBUS && plugin.getConfig().getBoolean("roll.void-intro", true)) finale = Finale.SWALLOW;
        else if (result == Power.STARFALL && plugin.getConfig().getBoolean("roll.starfall-intro", true)) finale = Finale.METEORS;
        else if (result == Power.UMBRA && plugin.getConfig().getBoolean("roll.eclipse-intro", true)) finale = Finale.ECLIPSE;
        else if (plugin.getConfig().getBoolean("roll.signature-endings", true)) finale = styleFor(result);
        else finale = Finale.SHATTER;
    }

    /** How a power knocks the others out of the circle (roll.signature-endings): in the spirit of what it is. */
    private static Finale styleFor(Power p) {
        return switch (p) {
            case ODINSON, VOLT, TENGU, SERAPH -> Finale.STRIKE;
            case EMBER, ASHBORN, DRAKON -> Finale.BURN;
            case GLACIER, GEODE, AEON -> Finale.FREEZE;
            case ZEPHYR, DJINN, TORRENT -> Finale.GUST;
            case MIASMA, REAPER, NIGHTFALL, WRAITH -> Finale.WITHER;
            case GRAVITON, FENRIR, VAMPIRE -> Finale.DRAG;
            case CIPHER, ECHO, GRIMOIRE -> Finale.ERASE;
            case BRAMBLE -> Finale.ROOTS;
            case ALCHEMIST -> Finale.DISSOLVE;
            case TREMOR -> Finale.CRUSH;
            case PANDORA -> Finale.CHAOS;
            // Void, Starfall and Eclipse with their own intro turned off
            default -> Finale.SHATTER;
        };
    }

    @Override
    public Player player() { return player; }

    // =====================================================================================
    //                                       SETUP
    // =====================================================================================

    @Override
    public void begin() {
        // the rarities on the ladder: every one that can be rolled, plus the one that was (an admin can force any)
        for (Rarity r : Rarity.values()) {
            if (r == result.rarity() || rollable(r)) tiers.add(r);
        }
        target = Math.max(0, tiers.indexOf(result.rarity()));
        tease = target < tiers.size() - 1 && ThreadLocalRandom.current().nextDouble() < 0.6;

        float yaw = bestYaw();
        Location stand = player.getLocation();
        stand.setYaw(yaw);
        stand.setPitch(-6f);
        player.teleport(stand);

        double rad = Math.toRadians(yaw);
        ahead = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        toPlayer = ahead.clone().multiply(-1);
        side = new Vector(-ahead.getZ(), 0, ahead.getX());
        double distance = clamp(open - 1.2, 2.6, MAX_DISTANCE);
        behind = Math.max(0.3, open - distance - 0.3);
        base = stand.clone().add(ahead.clone().multiply(distance));
        base.setYaw(0f);
        base.setPitch(0f);

        // under a low ceiling the ladder gets shorter and the circle smaller, so nothing disappears into the blocks
        double top = headroom(base);
        ceiling = top;
        if (tiers.size() > 1) levelStep = clamp((top - 0.55 - LEVEL_0) / (tiers.size() - 1), 0.38, 0.72);
        circleR = clamp((top - 0.8) / 2.0, 0.9, 1.6);
        double heartY = Math.max(circleR + 0.35, Math.min(1.95, top - circleR - 0.45));
        heart = base.clone().add(0, heartY, 0);

        bar = BossBar.bossBar(Component.text("✦ The Awakening ✦", TextColor.color(0xE0C3FF)).decoration(TextDecoration.BOLD, true),
                0f, BossBar.Color.WHITE, tiers.size() == 6 ? BossBar.Overlay.NOTCHED_6 : BossBar.Overlay.PROGRESS);
        player.showBossBar(bar);

        player.showTitle(Title.title(
                Component.text(firstRoll ? "✦ THE AWAKENING ✦" : "⟲ FATE REWRITTEN ⟳",
                        TextColor.color(firstRoll ? 0xE0C3FF : 0xFF7A7A)).decoration(TextDecoration.BOLD, true),
                Component.text(firstRoll ? "Every soul carries one power. Let's find yours." : "A new power is awakening in you...",
                        NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(1800), Duration.ofMillis(500))));

        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 0.8f);
        sound(Sound.BLOCK_END_PORTAL_FRAME_FILL, 0.8f, 0.6f);
        sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 0.7f);
        own(dsp.floor(base.clone().add(0, 0.05, 0), BRAND, 70, 3.4f, 600));
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 3.0, 12, BRAND, Color.WHITE);
        runTaskTimer(plugin, 1L, 1L);
    }

    /** True if at least one power of this rarity can be rolled. */
    private boolean rollable(Rarity r) {
        for (Power p : Power.values()) {
            if (p.rarity() == r && plugin.powers().weight(p) > 0) return true;
        }
        return false;
    }

    /** Faces the player toward open space, so the scene isn't stuck inside a wall. */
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
        if (skippable && phase != Phase.BOND && age >= 24 && age >= quietUntil && age % 40 == 24) {
            player.sendActionBar(Component.text("⇩ Sneak to skip", NamedTextColor.DARK_GRAY));
        }
        switch (phase) {
            case GATHER -> gatherTick();
            case CLIMB -> climbTick();
            case CHOOSE -> chooseTick();
            case BOND -> bondTick();
        }
    }

    // =====================================================================================
    //                               1. GATHER: the ladder
    // =====================================================================================

    private void gatherTick() {
        int n = tiers.size();
        for (int i = 0; i < n; i++) {
            if (tick == 2 + 2 * i) spawnRung(i);
        }
        int built = 2 + 2 * n;
        // the player's soul streams out of their chest to the bottom rung
        if (tick >= 4 && tick <= built + 4 && tick % 2 == 0) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            Location chest = player.getLocation().add(0, 1.1, 0);
            dsp.spark(chest, soulPoint(0), SOUL, 235, 0.14f, 10);
            dsp.spark(chest.clone().add(rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.3)),
                    soulPoint(0), BRAND, 220, 0.11f, 12);
        }
        if (tick == built) spawnSoul();
        if (tick == built + 7) reach(0, false);
        if (tick >= built + 14) {
            phase = Phase.CLIMB;
            tick = 0;
            nextStep();
        }
    }

    /** One rung of the ladder: a dim ring on the beam and the rarity's name and odds beside it. */
    private void spawnRung(int i) {
        Rarity r = tiers.get(i);
        Location at = levelPoint(i);
        TextDisplay rung = own(dsp.roundRing(at, color(r), 0.1f, 110, 0));
        dsp.animate(rung, Displays.roundTf(2.2f), 5, 1);
        rungs.add(rung);
        Component text = labelText(r, false);
        double width = plainLength(r) * 0.16 * 0.62;
        TextDisplay label = own(dsp.text(at.clone().add(side.clone().multiply(0.45 + width / 2)).add(0, -0.08, 0),
                text, 0.62f, Display.Billboard.CENTER, 0));
        label.setLineWidth(400);
        labels.add(label);
        sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, 0.7f + i * 0.12f);
    }

    /** The soul: an orb of white light in a ring, on the bottom rung, and the beam it will climb. */
    private void spawnSoul() {
        Location at = soulPoint(0);
        soul = own(dsp.roundOrb(at, SOUL, 0.1f, 255, 0));
        soulRing = own(dsp.roundRing(at, BRAND, 0.1f, 220, 0));
        dsp.animate(soul, Displays.roundTf(1.7f), 6, 1);
        dsp.animate(soulRing, Displays.roundTf(2.9f), 8, 1);
        beam = own(dsp.light(base.clone().add(0, 0.25, 0), LightFont.Pic.BAR, BRAND, 170, Displays.barTf(0.14f, 0.02f), Display.Billboard.VERTICAL, 0));
        dsp.flash(at, SOUL, 1.6f, 6);
        sound(Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.7f, 1.4f);
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
    }

    // =====================================================================================
    //                                 2. CLIMB: the rarity
    // =====================================================================================

    private void climbTick() {
        stepTick++;
        switch (step) {
            case CHARGE -> {
                double f = stepTick / (double) stepLength;
                chargeFx(f);
                if (stepTick >= stepLength) {
                    if (breaks) {
                        level++;
                        reach(level, true);
                        stepLength = 10;
                    } else {
                        fizzle();
                        stepLength = 16;
                    }
                    step = Step.PAUSE;
                    stepTick = 0;
                }
            }
            case PAUSE -> {
                idleFx();
                if (stepTick >= stepLength) nextStep();
            }
            case LOCKED -> {
                idleFx();
                if (stepTick >= stepLength) startChoose();
            }
        }
    }

    /** Breaks through again, teases one rung too far, or locks in. */
    private void nextStep() {
        if (level < target) {
            startCharge(true);
        } else if (tease && level < tiers.size() - 1) {
            tease = false;
            startCharge(false);
        } else {
            lock();
        }
    }

    private void startCharge(boolean willBreak) {
        step = Step.CHARGE;
        stepTick = 0;
        breaks = willBreak;
        Rarity next = tiers.get(level + 1);
        // the higher it tries to go, the longer the tension lasts
        stepLength = 14 + next.ordinal() * 4 + ThreadLocalRandom.current().nextInt(10);
        sound(Sound.BLOCK_BEACON_AMBIENT, 1f, 1.2f + next.ordinal() * 0.1f);
    }

    /** The soul strains toward the next rarity: shaking, pulling in light, a rising tone, the next name flickering. */
    private void chargeFx(double f) {
        Rarity next = tiers.get(level + 1);
        Color c = color(next);
        Location at = soulPoint(level);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        if (stepTick % 2 == 0 && soul != null) {
            double shake = 0.02 + f * 0.09;
            Location jitter = at.clone().add(rnd.nextDouble(-shake, shake),
                    rnd.nextDouble(-shake, shake) + f * levelStep * 0.35, rnd.nextDouble(-shake, shake));
            dsp.glide(soul, jitter, 2, 1);
            if (soulRing != null) dsp.glide(soulRing, jitter, 2, 1);
        }
        int pulls = 1 + (int) (f * 2);
        for (int k = 0; k < pulls; k++) {
            double a = rnd.nextDouble(TAU);
            double r = 1.6 + rnd.nextDouble(1.2);
            Location from = at.clone().add(side.clone().multiply(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
            dsp.spark(from, at, k == 0 ? c : SOUL, 225, 0.12f, 8);
        }
        if (stepTick % 2 == 0) sound(Sound.BLOCK_NOTE_BLOCK_BIT, 0.35f, (float) (0.55 + f * 1.35));
        if (next.ordinal() >= Rarity.EPIC.ordinal() && stepTick % 8 == 0) {
            sound(Sound.ENTITY_WARDEN_HEARTBEAT, 0.9f, 0.8f + (float) f * 0.6f);
        }
        if (next.ordinal() >= Rarity.LEGENDARY.ordinal() && stepTick % 7 == 3) {
            // lightning crackles down onto it
            Location high = at.clone().add(rnd.nextDouble(-2.5, 2.5), 6 + rnd.nextDouble(2), rnd.nextDouble(-2.5, 2.5));
            Fx.bolt(high, at, c, 0.9f, 0.45);
            sound(Sound.ITEM_TRIDENT_THUNDER, 0.25f, 1.6f);
        }
        // is it going to make it? the next name flickers
        if (f > 0.45 && stepTick % 4 == 0) labels.get(level + 1).text(labelText(next, (stepTick / 4) % 2 == 0));
        if (soulRing != null && stepTick % 4 == 0) {
            dsp.animate(soulRing, Displays.roundTf((float) (2.9 + f * 1.4)), 2, 1);
            dsp.animate(soulRing, Displays.roundTf(2.9f), 2, 3);
        }
        bar.progress(progress(level + 1 + f * 0.93));
    }

    /** A rarity lights up: the beam climbs to it, its ring flares and its name shines. */
    private void reach(int i, boolean dramatic) {
        Rarity r = tiers.get(i);
        Color c = color(r);
        Theme t = TIER_THEMES[r.ordinal()];
        Location at = soulPoint(i);
        if (soul != null) dsp.glide(soul, at, 5, 1);
        if (soulRing != null) {
            dsp.tint(soulRing, c);
            dsp.glide(soulRing, at, 5, 1);
            dsp.animate(soulRing, Displays.roundTf(4.2f), 3, 1);
            dsp.animate(soulRing, Displays.roundTf(2.9f), 6, 5);
        }
        if (beam != null) {
            dsp.paint(beam, 190, c);
            dsp.animate(beam, Displays.barTf(0.14f + i * 0.025f, (float) (LEVEL_0 + i * levelStep - 0.2)), 5, 1);
        }
        TextDisplay rung = rungs.get(i);
        rung.setTextOpacity((byte) 255);
        dsp.animate(rung, Displays.roundTf(4.5f), 3, 1);
        dsp.animate(rung, Displays.roundTf(2.6f), 6, 5);
        TextDisplay label = labels.get(i);
        label.text(labelText(r, true));
        dsp.animate(label, scaleTf(0.85f), 3, 1);
        dsp.animate(label, scaleTf(0.7f), 6, 5);
        dsp.flash(at, c, dramatic ? 2.6f : 1.6f, 7);
        bar.name(r.display());
        bar.color(barColor(r));
        bar.progress(progress(i + 1));
        sound(Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.7f + i * 0.18f);
        if (!dramatic) return;

        dsp.burst(at, t, 12 + i * 3, 1.6 + i * 0.3, 10);
        dsp.shockwave(at, t, 0.3, 2.2 + i * 0.4, 14 + i * 3, 8, 0.2f);
        actionBar(Component.text("▲ ", r.color()).append(r.display()).append(Component.text(" ▲", r.color())));
        switch (r) {
            case RARE -> sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.2f);
            case EPIC -> sound(Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.2f);
            case LEGENDARY -> {
                sound(Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.0f);
                sound(Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.0f);
            }
            case MYTHIC -> {
                sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
                sound(Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 0.8f);
            }
            case SECRET -> {
                sound(Sound.BLOCK_END_PORTAL_SPAWN, 0.9f, 0.7f);
                sound(Sound.ENTITY_WARDEN_SONIC_BOOM, 0.7f, 0.8f);
            }
            default -> sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.0f);
        }
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            notifyNearby(r);
            if (sky) {
                // the player's own sky darkens: dusk for Legendary, night for Mythic, a storm for ???
                player.setPlayerTime(r == Rarity.LEGENDARY ? 12800L : 18000L, false);
                if (r == Rarity.SECRET) player.setPlayerWeather(WeatherType.DOWNFALL);
                skyChanged = true;
            }
        }
    }

    /** One charge too many: it almost reaches the next rarity, then collapses back. */
    private void fizzle() {
        Rarity next = tiers.get(level + 1);
        labels.get(level + 1).text(labelText(next, false));
        Location at = soulPoint(level);
        if (soul != null) dsp.glide(soul, at, 4, 1);
        if (soulRing != null) {
            dsp.glide(soulRing, at, 4, 1);
            dsp.animate(soulRing, Displays.roundTf(1.6f), 3, 1);
            dsp.animate(soulRing, Displays.roundTf(2.9f), 8, 5);
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int k = 0; k < 8; k++) {
            Location to = at.clone().add(rnd.nextDouble(-1.2, 1.2), -1.2 - rnd.nextDouble(1.0), rnd.nextDouble(-1.2, 1.2));
            dsp.spark(at, to, ASH, 200, 0.1f, 12);
        }
        sound(Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.2f);
        sound(Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.3f);
        bar.progress(progress(level + 1));
        actionBar(Component.text("…so close", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
    }

    /** The rarity is final: its name gets a tick, light bursts out, and the choosing begins. */
    private void lock() {
        step = Step.LOCKED;
        stepTick = 0;
        stepLength = 26;
        Rarity r = tiers.get(level);
        Color c = color(r);
        Theme t = TIER_THEMES[r.ordinal()];
        Location at = soulPoint(level);
        labels.get(level).text(labelText(r, true).append(Component.text("  ✔", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)));
        dsp.animate(labels.get(level), scaleTf(0.95f), 4, 1);
        dsp.flash(at, c, 3.2f, 9);
        dsp.shockwave(at, t, 0.3, 3.4, 22, 10, 0.24f);
        Fx.expandingRing(plugin, base.clone().add(0, 0.1, 0), 3.2 + r.ordinal() * 0.5, 12, c, Color.WHITE);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            dsp.pillar(base.clone(), c, 150, 1.0f + r.ordinal() * 0.2f, 14f + r.ordinal() * 4, 4, 30);
        }
        if (r.ordinal() >= Rarity.MYTHIC.ordinal()) {
            for (int k = 0; k < 4; k++) {
                double a = k * TAU / 4 + 0.4;
                Location g = base.clone().add(side.clone().multiply(Math.cos(a) * 3)).add(ahead.clone().multiply(Math.sin(a) * 2));
                dsp.strike(g, c, Color.WHITE, 0.4f, 16, 10);
            }
        }
        sound(Sound.BLOCK_ANVIL_LAND, 0.35f, 1.6f);
        // a little fanfare that ends on a high note: two notes for Common, all seven for ???
        fanfare(Sound.BLOCK_NOTE_BLOCK_BELL, 2 + r.ordinal(), 0.8f);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.1f);
        // fireworks of light over the ladder (roll.fireworks), more for rarer ones
        int shots = LOCK_FIREWORKS[r.ordinal()];
        for (int k = 0; k < shots; k++) {
            int n = k;
            afterTicks(3L + 4L * k, () -> firework(n, t));
        }
        bar.name(r.display());
        bar.color(barColor(r));
        bar.progress(progress(level + 1));
        // "✔ ★★★★ LEGENDARY  ·  1 in 13"
        String chance = oneIn(r);
        Component locked = Component.text("✔ ", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true).append(r.display());
        if (!chance.isEmpty()) locked = locked.append(Component.text("  ·  " + chance, NamedTextColor.GRAY));
        actionBar(locked);
    }

    /** Between charges: the soul glows softly in its rarity's colour. */
    private void idleFx() {
        if (stepTick % 4 != 0) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Location at = soulPoint(level).add(rnd.nextDouble(-0.6, 0.6), rnd.nextDouble(-0.5, 0.5), rnd.nextDouble(-0.6, 0.6));
        dsp.sprite(at, color(tiers.get(level)), 220, 0.16f, 8);
    }

    // =====================================================================================
    //                              3. CHOOSE: which power
    // =====================================================================================

    private void startChoose() {
        phase = Phase.CHOOSE;
        tick = 0;
        Rarity r = result.rarity();
        // the ladder dissolves and the soul rises to the middle of the circle
        for (TextDisplay l : labels) shrinkAway(l, 6);
        for (TextDisplay g : rungs) shrinkAway(g, 6);
        if (beam != null) shrinkAway(beam, 6);
        beam = null;
        if (soul != null) dsp.glide(soul, heart, 10, 1);
        if (soulRing != null) dsp.glide(soulRing, heart, 10, 1);

        for (Power p : Power.values()) {
            if (p.rarity() == r && (p == result || plugin.powers().weight(p) > 0)) candidates.add(p);
        }
        if (!candidates.contains(result)) candidates.add(result);
        // alone in its rarity (when a server turns the other powers of it off): other powers circle it instead and are
        // knocked out one by one
        boolean alone = candidates.size() == 1;
        if (alone) {
            List<Power> others = new ArrayList<>();
            for (Power p : Power.values()) {
                if (p != result) others.add(p);
            }
            Collections.shuffle(others);
            candidates.addAll(others.subList(0, Math.min(DECOYS, others.size())));
        }
        Collections.shuffle(candidates);
        startCount = candidates.size();

        // the name of the power under the ▼, inside the circle under its middle (below the circle it was under the
        // ground: a text grows up from where it stands)
        plate = own(dsp.text(choosePlatePoint(), Component.text("…", NamedTextColor.GRAY), 0.75f, Display.Billboard.CENTER, 0));
        plate.setBackgroundColor(Color.fromARGB(110, 12, 0, 28));
        plate.setLineWidth(300);
        bar.name(Component.text(alone ? "✦ " + r.label() + " ✦" : "✦ Which " + r.label() + " power? ✦", r.color())
                .decoration(TextDecoration.BOLD, true));
        bar.overlay(BossBar.Overlay.PROGRESS);
        bar.progress(1f);
        sound(Sound.BLOCK_CONDUIT_ACTIVATE, 0.8f, 1.2f);
        if (finale == Finale.SWALLOW || finale == Finale.ECLIPSE) openBackdrop();
        if (finale == Finale.METEORS && sky) {
            player.setPlayerWeather(WeatherType.DOWNFALL);
            skyChanged = true;
        }
    }

    private void chooseTick() {
        if (tick == 11) spawnCandidates();
        backdropFx();
        if (tick < 11) return;
        int t = tick - 11;
        if (convergeAt < 0) {
            spin += Math.max(0.06, 0.32 * (1 - t / 140.0));
            if (t >= 6 && tick % 2 == 0) placeCandidates();
            if (t >= 6) highlight();
            if (orbs.size() > 1 && t >= nextOut) {
                eliminate();
                lastOut = t;
                // (quicker when the rarity has many powers, since 1.40.0 up to 11, so the circle doesn't drag on)
                nextOut = t + (startCount > 7 ? 9 : 13);
            }
            if (orbs.size() <= 1 && t >= (lastOut >= 0 ? lastOut + 12 : 20)) converge(t);
        } else if (t >= convergeAt + 16) {
            startBond();
        }
    }

    /** Every power of the rarity bursts out of the soul and takes its place around it. */
    private void spawnCandidates() {
        Color c = color(result.rarity());
        int n = candidates.size();
        for (int i = 0; i < n; i++) {
            ItemDisplay d = own(dsp.item(heart, Heads.of(candidates.get(i)), Displays.frontTf(new Quaternionf(), 0.01f), 0));
            d.setBillboard(Display.Billboard.CENTER);
            dsp.animate(d, Displays.frontTf(new Quaternionf(), 0.85f), 6, 1);
            dsp.glide(d, circlePoint(spin + i * TAU / n + Math.PI / 2, circleR), 6, 1);
            orbs.add(d);
        }
        pointer = own(dsp.text(heart.clone().add(0, circleR + 0.42, 0),
                Component.text("▼", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true), 1.3f, Display.Billboard.CENTER, 0));
        if (soul != null) dsp.animate(soul, Displays.roundTf(0.9f), 6, 1);
        if (soulRing != null) {
            // the soul's ring opens up into a frame around the circle
            soulRing.setTextOpacity((byte) 140);
            dsp.animate(soulRing, Displays.roundTf((float) ((2 * circleR + 0.8) / 0.2)), 8, 1);
        }
        dsp.flash(heart, c, 2.4f, 7);
        dsp.burst(heart, TIER_THEMES[result.rarity().ordinal()], 16, 2.0, 10);
        sound(Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 1.3f);
    }

    /** The circle turns: every power gets its place on it, spread out evenly. */
    private void placeCandidates() {
        int n = orbs.size();
        for (int i = 0; i < n; i++) {
            ItemDisplay d = orbs.get(i);
            if (!d.isValid()) continue;
            d.setTeleportDuration(2);
            d.teleport(circlePoint(spin + i * TAU / n + Math.PI / 2, circleR));
        }
    }

    /** The power at the top (under the ▼) glows and its name shows inside the circle. */
    private void highlight() {
        int n = orbs.size();
        if (n == 0) return;
        int best = 0;
        double top = -2;
        for (int i = 0; i < n; i++) {
            double s = Math.sin(spin + i * TAU / n + Math.PI / 2);
            if (s > top) {
                top = s;
                best = i;
            }
        }
        Power p = candidates.get(best);
        if (p == highlighted) return;
        highlighted = p;
        for (int i = 0; i < n; i++) {
            ItemDisplay d = orbs.get(i);
            if (!d.isValid()) continue;
            boolean on = i == best;
            dsp.animate(d, Displays.frontTf(new Quaternionf(), on ? 1.1f : 0.8f), 3, 1);
            if (glow) {
                d.setGlowing(on);
                if (on) d.setGlowColorOverride(p.theme().rawPrimary());
            }
        }
        if (plate != null) plate.text(nameFor(p));
        // the tick of the roulette gets higher as fewer powers are left
        float tension = startCount > 1 ? 1f - (candidates.size() - 1f) / (startCount - 1f) : 1f;
        sound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.2f + 0.6f * tension);
    }

    /** One power leaves the circle (never the rolled one), in the style of the rolled power's finale. */
    private void eliminate() {
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i) != result) pool.add(i);
        }
        if (pool.isEmpty()) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int i = pool.get(rnd.nextInt(pool.size()));
        Power p = candidates.remove(i);
        ItemDisplay d = orbs.remove(i);
        Location at = d.getLocation();
        highlighted = null;
        // Pandora: a different way every time
        Finale style = finale == Finale.CHAOS ? CHAOS_STYLES[rnd.nextInt(CHAOS_STYLES.length)] : finale;
        switch (style) {
            case SWALLOW -> swallow(d, at);
            case METEORS -> meteor(d, at);
            case ECLIPSE -> burnAway(d, at);
            case STRIKE -> strikeDown(d, at);
            case BURN -> incinerate(d, at);
            case FREEZE -> freeze(d, at);
            case GUST -> blowAway(d, at);
            case WITHER -> witherAway(d, at);
            case DRAG -> dragIn(d, at);
            case ERASE -> erase(d, at);
            case ROOTS -> entangle(d, at);
            case DISSOLVE -> dissolve(d, at);
            case CRUSH -> impale(d, at);
            default -> shatter(d, p, at);
        }
        dsp.risingText(at.clone().add(0, -0.45, 0), Component.text("✖ " + p.displayName(), NamedTextColor.GRAY)
                .decoration(TextDecoration.STRIKETHROUGH, true), 0.6f, 0.7, 24);
        bar.progress((float) clamp(candidates.size() / (double) Math.max(1, startCount), 0, 1));
    }

    /** It cracks and bursts into its own colours. */
    private void shatter(ItemDisplay d, Power p, Location at) {
        Theme t = p.theme();
        dsp.flash(at, t.primary(), 1.8f, 6);
        dsp.burst(at, t, 14, 1.5, 10);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(1.2f), 1.25f), 2, 1);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(2.4f), 0.01f), 5, 3);
        removeLater(d, 9);
        sound(Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.9f, 0.8f);
        sound(Sound.BLOCK_GLASS_BREAK, 0.6f, 1.2f);
    }

    /** Erebus: it is pulled into the black hole behind the circle. */
    private void swallow(ItemDisplay d, Location at) {
        Theme t = Power.EREBUS.theme();
        Location into = backdropAt != null ? backdropAt : heart;
        dsp.glide(d, into, 8, 1);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(3f), 0.01f), 8, 1);
        removeLater(d, 10);
        Fx.bolt(into, at, t.accent(), 0.9f, 0.4);
        sound(Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.5f);
        sound(Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.6f);
    }

    /** Starfall: a meteor falls out of the sky onto it. */
    private void meteor(ItemDisplay d, Location at) {
        Theme t = Power.STARFALL.theme();
        Location from = at.clone().add(ahead.clone().multiply(4)).add(0, 16, 0);
        TextDisplay rock = own(dsp.roundOrb(from, t.accent(), 9f, 255, 14));
        TextDisplay flame = own(dsp.roundRing(from, t.primary(), 11f, 210, 14));
        dsp.glide(rock, at, 8, 1);
        dsp.glide(flame, at, 8, 1);
        sound(Sound.ITEM_FIRECHARGE_USE, 0.9f, 0.5f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            dsp.remove(rock);
            dsp.remove(flame);
            dsp.remove(d);
            if (done) return;
            dsp.flash(at, Color.WHITE, 3f, 6);
            dsp.flash(at, t.accent(), 4.5f, 8);
            dsp.burst(at, t, 18, 2.4, 12);
            Fx.bolt(at.clone().add(0, 9, 0), at, t.primary(), 1.0f, 0.5);
            sound(Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 0.7f);
            sound(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.8f, 0.8f);
        }, 9L);
    }

    /** Umbra: a black moon slides over it and it burns away in the corona. */
    private void burnAway(ItemDisplay d, Location at) {
        Theme t = Power.UMBRA.theme();
        Location front = at.clone().add(toPlayer.clone().multiply(0.2));
        TextDisplay moon = own(dsp.roundOrb(front.clone().add(side.clone().multiply(0.9)), Displays.VOID_BLACK, 4.5f, 255, 14));
        TextDisplay corona = own(dsp.roundRing(front, t.primary(), 0.5f, 230, 14));
        dsp.glide(moon, front, 7, 1);
        dsp.animate(corona, Displays.roundTf(6.5f), 7, 1);
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 0.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            dsp.remove(moon);
            dsp.remove(corona);
            dsp.remove(d);
            if (done) return;
            dsp.flash(at, t.primary(), 2.4f, 7);
            dsp.burst(at, t, 16, 1.8, 12);
            sound(Sound.ITEM_FIRECHARGE_USE, 0.8f, 0.8f);
            sound(Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.6f);
        }, 8L);
    }

    // ---------------------------------------------- 1.33.0: every power's own ending (roll.signature-endings)

    /** Odinson, Volt, Tengu, Seraph: lightning out of the sky strikes it and it bursts. */
    private void strikeDown(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Location sky = at.clone().add(rnd.nextDouble(-1.2, 1.2), 7 + rnd.nextDouble(2), rnd.nextDouble(-1.2, 1.2));
        Fx.bolt(sky, at, t.accent(), 1.1f, 0.55);
        Fx.bolt(sky, at, Color.WHITE, 0.7f, 0.3);
        dsp.strike(at, t.primary(), Color.WHITE, 0.2f, 7.0, 7);
        dsp.flash(at, Color.WHITE, 2.6f, 5);
        dsp.flash(at, t.primary(), 3.4f, 8);
        dsp.burst(at, t, 14, 1.7, 9);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.8f), 1.3f), 1, 1);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(2.2f), 0.01f), 4, 3);
        removeLater(d, 8);
        sound(Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 1.2f);
        sound(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.35f, 1.5f);
    }

    /** Ember, Ashborn, Drakon: it catches fire, burns down and crumbles to ash. */
    private void incinerate(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        TextDisplay ring = own(dsp.roundRing(at.clone().add(toPlayer.clone().multiply(0.1)), t.primary(), 0.5f, 230, 13));
        dsp.animate(ring, Displays.roundTf(5f), 5, 1);
        dsp.animate(ring, Displays.roundTf(0.01f), 4, 8);
        // flames lick up out of it
        for (int k = 0; k < 10; k++) {
            Location from = at.clone().add(rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.1), rnd.nextDouble(-0.3, 0.3));
            Location to = from.clone().add(rnd.nextDouble(-0.25, 0.25), 1.0 + rnd.nextDouble(0.9), rnd.nextDouble(-0.25, 0.25));
            dsp.spark(from, to, k % 2 == 0 ? t.primary() : t.accent(), 235, 0.14f + rnd.nextFloat() * 0.1f, 8 + rnd.nextInt(5));
        }
        dsp.flash(at, t.primary(), 2.2f, 7);
        // it shakes as it burns, then it is gone
        if (glow) d.setGlowing(false);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.25f), 0.95f), 2, 1);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(-0.25f), 0.7f), 2, 3);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.2f), 0.01f), 4, 5);
        sound(Sound.ITEM_FIRECHARGE_USE, 0.9f, 0.9f);
        sound(Sound.ENTITY_BLAZE_SHOOT, 0.5f, 1.2f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            dsp.remove(d);
            if (done) return;
            // its ashes fall
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int k = 0; k < 7; k++) {
                Location to = at.clone().add(r.nextDouble(-0.7, 0.7), -1.0 - r.nextDouble(0.8), r.nextDouble(-0.7, 0.7));
                dsp.spark(at, to, ASH, 200, 0.1f, 12);
            }
            sound(Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 1.3f);
        }, 10L);
    }

    /** Glacier, Geode, Aeon: it freezes solid in a shell of ice (for Aeon: stopped in time), then shatters. */
    private void freeze(ItemDisplay d, Location at) {
        Theme t = result.theme();
        Location front = at.clone().add(toPlayer.clone().multiply(0.15));
        TextDisplay shell = own(dsp.roundOrb(front, t.accent(), 0.1f, 140, 14));
        TextDisplay rim = own(dsp.roundRing(front, Color.WHITE, 0.1f, 230, 14));
        dsp.animate(shell, Displays.roundTf(4f), 3, 1);
        dsp.animate(rim, Displays.roundTf(4.4f), 3, 1);
        if (glow) {
            d.setGlowing(true);
            d.setGlowColorOverride(Color.WHITE);
        }
        // frost races in from all around
        for (int k = 0; k < 10; k++) {
            double a = k * TAU / 10;
            Location from = at.clone().add(side.clone().multiply(Math.cos(a) * 1.4)).add(0, Math.sin(a) * 1.4, 0);
            dsp.spark(from, at, k % 2 == 0 ? Color.WHITE : t.accent(), 225, 0.12f, 4);
        }
        sound(Sound.ENTITY_PLAYER_HURT_FREEZE, 0.8f, 1.0f);
        sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.6f, 1.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            dsp.remove(shell);
            dsp.remove(rim);
            dsp.remove(d);
            if (done) return;
            dsp.flash(at, Color.WHITE, 2.4f, 5);
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int k = 0; k < 14; k++) {
                Vector dir = randomDir(r).multiply(1.0 + r.nextDouble(0.8));
                Color c = k % 3 == 0 ? Color.WHITE : (k % 3 == 1 ? t.accent() : t.primary());
                dsp.spark(at, at.clone().add(dir).add(0, -0.4, 0), c, 235, 0.13f + r.nextFloat() * 0.1f, 9);
            }
            sound(Sound.BLOCK_GLASS_BREAK, 0.9f, 1.1f);
            sound(Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.7f, 1.3f);
        }, 8L);
    }

    /** Zephyr, Djinn, Torrent: a gust (or a wave) catches it and sweeps it out of the circle, spinning. */
    private void blowAway(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        // away from the middle of the circle, and up
        Vector out = at.toVector().subtract(heart.toVector());
        if (out.lengthSquared() < 1e-4) out = side.clone();
        out.normalize();
        Location away = at.clone().add(out.clone().multiply(3.5)).add(0, 2.0, 0);
        dsp.glide(d, away, 10, 2);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(2f), 0.75f), 3, 2);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(4f), 0.45f), 3, 5);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(6f), 0.01f), 4, 8);
        removeLater(d, 13);
        // streaks of wind along its way, and a little whirl where it was
        for (int k = 0; k < 9; k++) {
            double a = k * TAU / 9;
            Location from = at.clone().add(side.clone().multiply(Math.cos(a) * 0.7)).add(0, Math.sin(a) * 0.7, 0);
            Location to = away.clone().add(rnd.nextDouble(-0.6, 0.6), rnd.nextDouble(-0.6, 0.6), rnd.nextDouble(-0.6, 0.6));
            Color c = k % 3 == 0 ? Color.WHITE : (k % 3 == 1 ? t.primary() : t.accent());
            dsp.spark(from, to, c, 220, 0.12f, 10 + rnd.nextInt(4));
        }
        Fx.ring(at, toPlayer, 0.6, 12, rnd.nextDouble(TAU), t.accent(), 0.9f);
        sound(Sound.ENTITY_PHANTOM_SWOOP, 0.7f, 1.4f);
        sound(t.cast(), 0.6f, 1.2f);
    }

    /** Miasma, Reaper, Nightfall, Wraith: it darkens, withers and sinks away, crumbling into dark dust. */
    private void witherAway(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        d.setGlowing(false);
        d.setBrightness(new Display.Brightness(2, 2));
        dsp.glide(d, at.clone().add(0, -0.7, 0), 12, 2);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.4f), 0.6f), 6, 2);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(-0.3f), 0.01f), 6, 8);
        removeLater(d, 15);
        // a dark ring closes in on it
        TextDisplay ring = own(dsp.roundRing(at.clone().add(toPlayer.clone().multiply(0.1)), t.primary(), 6f, 220, 10));
        dsp.animate(ring, Displays.roundTf(0.3f), 8, 1);
        for (int k = 0; k < 10; k++) {
            Location from = at.clone().add(rnd.nextDouble(-0.35, 0.35), rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.35, 0.35));
            Location to = from.clone().add(rnd.nextDouble(-0.4, 0.4), -0.8 - rnd.nextDouble(0.8), rnd.nextDouble(-0.4, 0.4));
            dsp.spark(from, to, k % 2 == 0 ? t.secondary() : ASH, 210, 0.11f, 12 + rnd.nextInt(6));
        }
        sound(Sound.ENTITY_WITHER_SHOOT, 0.35f, 0.7f);
        sound(Sound.BLOCK_FIRE_EXTINGUISH, 0.4f, 0.6f);
    }

    /** Graviton, Fenrir, Vampire: a tether of light hooks it and drags it into the soul in the middle, which swallows it. */
    private void dragIn(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Fx.line(heart, at, 0.25, t.primary(), 0.9f);
        dsp.glide(d, heart, 7, 3);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(-1.2f), 0.4f), 7, 3);
        removeLater(d, 12);
        // its light is pulled out of it first
        for (int k = 0; k < 6; k++) {
            Location from = at.clone().add(rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.4, 0.4));
            dsp.spark(from, heart, k % 2 == 0 ? t.primary() : t.accent(), 225, 0.13f, 7);
        }
        sound(Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.6f);
        afterTicks(10L, () -> {
            dsp.flash(heart, t.primary(), 2.0f, 6);
            dsp.burst(heart, t, 10, 1.0, 8);
            sound(Sound.ENTITY_IRON_GOLEM_ATTACK, 0.7f, 0.8f);
            sound(t.impact(), 0.6f, 1.0f);
        });
    }

    /** Cipher, Echo, Grimoire: it glitches, flickers out of existence and leaves only a few runes behind. */
    private void erase(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        d.setGlowing(false);
        // on, off, on, off: a little smaller each time
        float[] sizes = {0.01f, 0.8f, 0.01f, 0.6f, 0.01f};
        for (int k = 0; k < sizes.length; k++) {
            dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(k % 2 == 0 ? 0.15f : -0.15f), sizes[k]), 1, 1 + 2 * k);
        }
        removeLater(d, 13);
        Location front = at.clone().add(toPlayer.clone().multiply(0.2));
        for (int k = 0; k < 3; k++) {
            Location g = front.clone().add(side.clone().multiply(rnd.nextDouble(-0.5, 0.5))).add(0, rnd.nextDouble(-0.3, 0.3), 0);
            dsp.risingText(g, Component.text(t.rune(rnd.nextInt(16)), t.text()).decoration(TextDecoration.BOLD, true), 0.7f, 0.5, 14);
        }
        // a line of light wipes down over it
        TextDisplay wipe = own(dsp.light(front.clone().add(0, 0.45, 0), LightFont.Pic.VEIL, t.accent(), 210, Displays.barTf(0.9f, 0.04f),
                Display.Billboard.VERTICAL, 12));
        dsp.glide(wipe, front.clone().add(0, -0.5, 0), 9, 1);
        sound(Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f, 1.4f);
        sound(Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.6f);
    }

    /** Bramble: thorny vines shoot out of the ground, wrap around it and pull it down into the earth. */
    private void entangle(ItemDisplay d, Location at) {
        Theme t = result.theme();
        Location ground = new Location(at.getWorld(), at.getX(), base.getY() + 0.05, at.getZ()).add(toPlayer.clone().multiply(0.1));
        float h = (float) Math.max(0.4, at.getY() - ground.getY() + 0.2);
        for (int k = 0; k < 3; k++) {
            Location root = ground.clone().add(side.clone().multiply((k - 1) * 0.26));
            TextDisplay vine = own(dsp.light(root, LightFont.Pic.BAR, k == 1 ? t.accent() : t.primary(), 235, Displays.barTf(0.07f, 0.02f),
                    Display.Billboard.VERTICAL, 18));
            dsp.animate(vine, Displays.barTf(0.07f, h - (k % 2) * 0.15f), 3, 1 + k);
            dsp.animate(vine, Displays.barTf(0.05f, 0.02f), 8, 7);
        }
        // thorns along the vines
        afterTicks(3L, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int k = 0; k < 6; k++) {
                Location thorn = ground.clone().add(side.clone().multiply(r.nextDouble(-0.35, 0.35))).add(0, r.nextDouble(0.2, h), 0);
                dsp.sprite(thorn, t.accent(), 230, 0.12f, 8);
            }
        });
        dsp.glide(d, ground.clone().add(0, -0.3, 0), 9, 6);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.5f), 0.01f), 9, 6);
        removeLater(d, 16);
        sound(t.cast(), 0.8f, 1.0f);
        afterTicks(14L, () -> {
            // leaves fly up where it went under
            dsp.burst(ground.clone().add(0, 0.3, 0), t, 10, 0.9, 9);
            sound(Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 0.8f, 0.8f);
        });
    }

    /** Alchemist: a flask of acid breaks over it: it bubbles, melts and drips away. */
    private void dissolve(ItemDisplay d, Location at) {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        dsp.flash(at, t.accent(), 2.0f, 6);
        dsp.burst(at, t, 10, 1.1, 8);
        Location front = at.clone().add(toPlayer.clone().multiply(0.2));
        // bubbles rise out of it and pop
        for (int k = 0; k < 5; k++) {
            Location from = front.clone().add(rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.2, 0.2), rnd.nextDouble(-0.3, 0.3));
            TextDisplay bubble = own(dsp.roundRing(from, k % 2 == 0 ? t.primary() : t.accent(), 0.6f + rnd.nextFloat() * 0.6f, 220, 24));
            dsp.glide(bubble, from.clone().add(0, 0.8 + rnd.nextDouble(0.6), 0), 10, 1 + 2 * k);
            dsp.animate(bubble, Displays.roundTf(0.01f), 2, 11 + 2 * k);
        }
        // it melts: it flattens, sinks and shrinks away
        if (glow) d.setGlowing(false);
        dsp.animate(d, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.95f, 0.35f, 0.95f), Displays.tilt()), 5, 1);
        dsp.glide(d, at.clone().add(0, -0.3, 0), 8, 2);
        dsp.animate(d, Displays.frontTf(new Quaternionf(), 0.01f), 4, 7);
        removeLater(d, 13);
        afterTicks(6L, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int k = 0; k < 6; k++) {
                Location drip = at.clone().add(r.nextDouble(-0.3, 0.3), -0.3, r.nextDouble(-0.3, 0.3));
                dsp.spark(drip, drip.clone().add(0, -0.9 - r.nextDouble(0.6), 0), k % 2 == 0 ? t.primary() : t.accent(), 220, 0.1f, 10);
            }
        });
        sound(t.impact(), 0.8f, 1.0f);
        sound(Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 1.6f);
    }

    /** Tremor: a spike of stone shoots out of the ground under it and smashes it to rubble. */
    private void impale(ItemDisplay d, Location at) {
        Theme t = result.theme();
        Location ground = new Location(at.getWorld(), at.getX(), base.getY() + 0.02, at.getZ()).add(toPlayer.clone().multiply(0.05));
        float h = (float) Math.max(0.6, at.getY() - ground.getY() + 0.5);
        TextDisplay rock = own(dsp.quad(ground, t.secondary(), 255, Displays.barTf(0.5f, 0.02f), Display.Billboard.VERTICAL, 20));
        TextDisplay tip = own(dsp.quad(ground.clone().add(toPlayer.clone().multiply(0.03)), t.primary(), 255,
                Displays.barTf(0.22f, 0.02f), Display.Billboard.VERTICAL, 20));
        dsp.animate(rock, Displays.barTf(0.5f, h - 0.3f), 2, 1);
        dsp.animate(tip, Displays.barTf(0.22f, h), 2, 1);
        // ...and sinks back into the ground
        dsp.animate(rock, Displays.barTf(0.5f, 0.02f), 6, 11);
        dsp.animate(tip, Displays.barTf(0.22f, 0.02f), 6, 11);
        dsp.animate(d, Displays.frontTf(new Quaternionf().rotateZ(0.6f), 1.15f), 1, 2);
        sound(Sound.ENTITY_IRON_GOLEM_ATTACK, 0.9f, 0.7f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            dsp.remove(d);
            if (done) return;
            dsp.flash(at, t.primary(), 2.2f, 6);
            dsp.burst(at, t, 14, 1.5, 10);
            dsp.shockwave(ground.clone().add(0, 0.1, 0), t, 0.2, 1.6, 12, 8, 0.18f);
            sound(Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.2f);
            sound(Sound.BLOCK_ANVIL_LAND, 0.3f, 0.6f);
        }, 3L);
    }

    /** Erebus's black hole or Umbra's black sun opens behind the circle. */
    private void openBackdrop() {
        Theme t = finale == Finale.SWALLOW ? Power.EREBUS.theme() : Power.UMBRA.theme();
        backdropAt = heart.clone().add(ahead.clone().multiply(1.4));
        TextDisplay disc = own(dsp.roundOrb(backdropAt, Displays.VOID_BLACK, 0.1f, 255, 0));
        TextDisplay rim = own(dsp.roundRing(backdropAt, t.primary(), 0.1f, 255, 0));
        TextDisplay outer = own(dsp.roundRing(backdropAt, t.accent(), 0.1f, 150, 0));
        backdrop.add(disc);
        backdrop.add(rim);
        backdrop.add(outer);
        float s = (float) ((2 * circleR + 1.4) / 0.2);
        dsp.animate(disc, Displays.roundTf(s), 14, 1);
        dsp.animate(rim, Displays.roundTf(s * 0.8f), 14, 1);
        dsp.animate(outer, Displays.roundTf(s * 0.95f), 16, 1);
        if (finale == Finale.SWALLOW) {
            sound(Sound.BLOCK_END_PORTAL_SPAWN, 0.9f, 0.6f);
            sound(Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.5f);
            // (a potion effect: only while abilities give them, effects.potion-effects)
            if (plugin.powers().abilityPotionsOn()) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, false, false));
            }
        } else {
            sound(Sound.BLOCK_BEACON_POWER_SELECT, 1f, 0.5f);
            sound(Sound.ENTITY_BLAZE_SHOOT, 0.7f, 0.5f);
        }
    }

    /** While the circle turns: light falls into the black hole, flares leap off the black sun, the storm rumbles. */
    private void backdropFx() {
        if (convergeAt >= 0) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        if (finale == Finale.SWALLOW && backdropAt != null && tick % 2 == 0) {
            Theme t = Power.EREBUS.theme();
            Location from = backdropAt.clone().add(side.clone().multiply(rnd.nextDouble(-4, 4))).add(0, rnd.nextDouble(-2.5, 3), 0);
            dsp.spark(from, backdropAt, rnd.nextBoolean() ? t.primary() : t.accent(), 230, 0.16f, 10);
        } else if (finale == Finale.ECLIPSE && backdropAt != null && tick % 3 == 0) {
            Theme t = Power.UMBRA.theme();
            double a = rnd.nextDouble(TAU);
            double r = circleR + 0.7;
            Location edge = backdropAt.clone().add(side.clone().multiply(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
            Location out = backdropAt.clone().add(side.clone().multiply(Math.cos(a) * (r + 1.6))).add(0, Math.sin(a) * (r + 1.6), 0);
            dsp.spark(edge, out, t.primary(), 230, 0.18f, 9);
        } else if (finale == Finale.METEORS && tick % 9 == 0) {
            Theme t = Power.STARFALL.theme();
            Location g = base.clone().add(side.clone().multiply(rnd.nextDouble(-5, 5))).add(ahead.clone().multiply(rnd.nextDouble(1, 4)));
            Fx.bolt(g.clone().add(0, 12, 0), g, t.accent(), 1.0f, 0.6);
            sound(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.3f, 1.2f);
        }
    }

    /** Only the rolled power is left: it moves to the middle and grows, and the soul sinks into it. */
    private void converge(int t) {
        convergeAt = t;
        if (orbs.isEmpty()) return;
        winner = orbs.get(0);
        orbs.clear();
        candidates.clear();
        dsp.glide(winner, heart, 8, 1);
        dsp.animate(winner, Displays.frontTf(new Quaternionf(), 1.5f), 10, 1);
        if (glow) {
            winner.setGlowing(true);
            winner.setGlowColorOverride(result.theme().rawPrimary());
        }
        if (soul != null) shrinkAway(soul, 6);
        if (soulRing != null) shrinkAway(soulRing, 8);
        soul = null;
        soulRing = null;
        if (pointer != null) shrinkAway(pointer, 4);
        pointer = null;
        for (TextDisplay b : backdrop) {
            dsp.glide(b, heart, 6, 1);
            shrinkAway(b, 7);
        }
        backdrop.clear();
        if (plate != null) plate.text(nameFor(result));
        sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.9f, 1.0f);
        sound(Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.0f);
    }

    // =====================================================================================
    //                            4. BOND: the power becomes yours
    // =====================================================================================

    private void startBond() {
        phase = Phase.BOND;
        tick = 0;
        Theme t = result.theme();
        Rarity r = result.rarity();
        if (winner == null) {
            // skipped before the circle: the power simply appears
            winner = own(dsp.item(heart, Heads.of(result), Displays.frontTf(new Quaternionf(), 0.01f), 0));
            winner.setBillboard(Display.Billboard.CENTER);
            dsp.animate(winner, Displays.frontTf(new Quaternionf(), 1.5f), 6, 1);
            if (glow) {
                winner.setGlowing(true);
                winner.setGlowColorOverride(t.rawPrimary());
            }
        }
        // the name goes over the circle (out of the way of the abilities that circle the power), if there is room
        boolean onTop = roomOnTop(r.ordinal() >= Rarity.LEGENDARY.ordinal() ? 1.8 : 1.15);
        if (plate == null) {
            plate = own(dsp.text(bondPlatePoint(onTop), nameFor(result), 0.85f, Display.Billboard.CENTER, 0));
            plate.setBackgroundColor(Color.fromARGB(110, 12, 0, 28));
            plate.setLineWidth(300);
        } else {
            plate.text(nameFor(result));
            if (onTop) {
                dsp.animate(plate, scaleTf(0.01f), 3, 1);
                dsp.glide(plate, bondPlatePoint(true), 1, 4);
            }
            dsp.animate(plate, scaleTf(0.85f), 5, onTop ? 5 : 1);
        }
        dsp.flash(heart, Color.WHITE, 3f, 7);
        dsp.flash(heart, t.primary(), 4.2f, 10);
        dsp.shockwave(heart, t, 0.4, 3.4, 26, 10, 0.26f);
        dsp.burst(heart, t, 22, 2.6, 12);
        dsp.runeCircle(base.clone().add(0, 0.25, 0), t, 1.8, 8, 60, 1.1f, 0);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) {
            dsp.pillar(base.clone(), t.primary(), 140, 1.4f + (r.ordinal() - 3) * 0.4f, 18f, 4, 40);
            dsp.pillar(base.clone(), t.accent(), 240, 0.4f, 20f, 3, 36);
            bigName = own(dsp.text(heart.clone().add(0, circleR + (onTop ? 0.95 : 0.55), 0),
                    Component.text(result.glyph() + " " + result.displayName().toUpperCase(Locale.ROOT) + " " + result.glyph(), t.text())
                            .decoration(TextDecoration.BOLD, true), 0.2f, Display.Billboard.CENTER, 0));
            dsp.animate(bigName, scaleTf(r == Rarity.SECRET ? 2.6f : 1.9f), 6, 1);
        }
        if (finale == Finale.METEORS) {
            // a bolt of light out of the sky (1.41.0: not Minecraft lightning, whose thunder would be Minecraft's sound)
            Location strike = base.clone().add(ahead.clone().multiply(2));
            Location sky = strike.clone().add(0, 9, 0);
            Fx.bolt(sky, strike, Color.WHITE, 1.2f, 0.6);
            Fx.bolt(sky, strike, t.accent(), 0.8f, 0.45);
            dsp.flash(strike, Color.WHITE, 3f, 5);
            soundAt(strike, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.9f);
            soundAt(strike, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 0.8f);
        }
        bar.name(result.title());
        bar.color(barColor(r));
        bar.overlay(BossBar.Overlay.PROGRESS);
        bar.progress(1f);
        actionBar(r.display());
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        sound(t.cast(), 1f, 1f);
        sound(Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 0.9f);
        if (r.ordinal() >= Rarity.LEGENDARY.ordinal()) sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
        if (r == Rarity.SECRET) sound(Sound.ENTITY_WARDEN_SONIC_BOOM, 0.8f, 0.7f);
        absorbed = new boolean[result.abilityCount()];
        int shots = BOND_FIREWORKS[r.ordinal()];
        bondShots = !fireworks ? 0 : skipped ? (shots + 1) / 2 : shots;
    }

    private void bondTick() {
        Theme t = result.theme();
        int n = result.abilityCount();
        int gap = skipped ? 2 : 3;
        int sink = 4;
        int absorbStart = 4 + gap * n + (skipped ? 6 : 16);
        // the abilities appear around it, circle it, then sink into it one by one
        for (int k = 0; k < n; k++) {
            if (tick == 4 + gap * k) spawnName(k, n);
            if (tick == absorbStart + sink * k) absorbName(k, n);
        }
        if (tick % 2 == 0) placeNames(n, gap);
        // fireworks of light over the scene (roll.fireworks), in the power's colours and the rarity's
        int spacing = skipped ? 3 : 4;
        if (tick >= 3 && (tick - 3) % spacing == 0) {
            int k = (tick - 3) / spacing;
            if (k < bondShots) firework(k, k % 2 == 0 ? t : TIER_THEMES[result.rarity().ordinal()]);
        }
        int flyAt = absorbStart + sink * n + 4;
        if (tick < flyAt && tick % 3 == 0) {
            Fx.ring(heart, toPlayer, 1.0 + (tick % 12) * 0.05, 14, tick * 0.2, t.primary(), 0.9f);
        }
        if (tick == flyAt) flyToPlayer();
        if (tick >= flyAt + 9) finish();
    }

    /** One ability appears around the power: "• Maw of Nothing", the ultimate "✦ The Black Moon". */
    private void spawnName(int k, int n) {
        Theme t = result.theme();
        AbilitySpec a = plugin.powers().spec(result, k + 1);
        boolean ult = a.ultimate();
        Component c = Component.text((ult ? "✦ " : "• ") + a.name(), t.text()).decoration(TextDecoration.BOLD, ult);
        TextDisplay d = own(dsp.text(heart, c, 0.01f, Display.Billboard.CENTER, 0));
        Location at = namePoint(k, n);
        dsp.glide(d, at, 4, 1);
        dsp.animate(d, scaleTf(ult ? 0.75f : 0.6f), 4, 1);
        names.add(d);
        dsp.sprite(at, t.accent(), 230, 0.3f, 8);
        sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, note(6 + k));
    }

    /** The abilities circle the power slowly (each once it has arrived). */
    private void placeNames(int n, int gap) {
        for (int k = 0; k < names.size(); k++) {
            if (k < absorbed.length && absorbed[k]) continue;
            if (tick < 4 + gap * k + 5) continue;
            TextDisplay d = names.get(k);
            if (d.isValid()) {
                d.setTeleportDuration(2);
                d.teleport(namePoint(k, n));
            }
        }
    }

    private Location namePoint(int k, int n) {
        double a = tick * 0.07 + k * TAU / Math.max(1, n) + Math.PI / 2;
        return heart.clone().add(side.clone().multiply(Math.cos(a) * 1.6)).add(0, Math.sin(a) * 1.05, 0)
                .add(toPlayer.clone().multiply(0.35));
    }

    /** One ability sinks into the power, which swells a little more each time, one note higher each time. */
    private void absorbName(int k, int n) {
        if (k >= names.size()) return;
        Theme t = result.theme();
        if (k < absorbed.length) absorbed[k] = true;
        TextDisplay d = names.get(k);
        dsp.glide(d, heart, 4, 1);
        dsp.animate(d, scaleTf(0.01f), 4, 1);
        removeLater(d, 6);
        float share = (k + 1) / (float) Math.max(1, n);
        dsp.flash(heart, t.accent(), 1.2f + 0.6f * share, 5);
        if (winner != null) {
            dsp.animate(winner, Displays.frontTf(new Quaternionf().rotateZ(0.6f * share), 1.5f + 0.36f * share), 3, 1);
        }
        sound(Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, note(7 + k));
        sound(Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.2f + 0.6f * share);
    }

    /** The power flies into the player's chest. */
    private void flyToPlayer() {
        Theme t = result.theme();
        Location chest = player.getEyeLocation().add(0, -0.45, 0);
        if (winner != null) {
            dsp.glide(winner, chest, 8, 1);
            dsp.animate(winner, Displays.frontTf(new Quaternionf().rotateZ(4f), 0.08f), 8, 1);
        }
        Fx.line(heart, chest, 0.3, t.primary(), 1.0f);
        if (plate != null) shrinkAway(plate, 5);
        if (bigName != null) shrinkAway(bigName, 6);
        sound(Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 1.2f);
        sound(Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.6f);
        // it's theirs: a major chord
        chord(Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f);
    }

    // =====================================================================================
    //                                SKIP, FINISH, CLEANUP
    // =====================================================================================

    /** Sneaking skips to the bond: the power appears at once and binds quickly. */
    @Override
    public void skip() {
        if (done || phase == Phase.BOND || age < 20) return;
        skipped = true;
        clearScene();
        startBond();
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
        clearScene();
        if (bar != null) player.hideBossBar(bar);
        if (skyChanged && player.isOnline()) {
            player.resetPlayerTime();
            player.resetPlayerWeather();
        }
        skyChanged = false;
    }

    /** Removes everything on screen (the skip starts the bond on a clean stage). */
    private void clearScene() {
        for (Display d : scene) dsp.remove(d);
        scene.clear();
        labels.clear();
        rungs.clear();
        orbs.clear();
        candidates.clear();
        backdrop.clear();
        names.clear();
        beam = null;
        soul = null;
        soulRing = null;
        pointer = null;
        plate = null;
        winner = null;
        bigName = null;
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
        for (int k = 0; k < notes; k++) {
            float pitch = note(ARPEGGIO[first + k]);
            if (k == 0) sound(instrument, volume, pitch);
            else afterTicks(2L * k, () -> sound(instrument, volume, pitch));
        }
    }

    /** Root, third and fifth at once: a minor chord (1.46.0; it was major). */
    private void chord(Sound instrument, float volume) {
        sound(instrument, volume, note(7));
        sound(instrument, volume, note(9));
        sound(instrument, volume, note(11));
    }

    /**
     * A firework of light (roll.fireworks): a spark shoots up from the ground beside the scene and bursts into a ball, a
     * ring or a willow in the colours of t. Like every effect it is made of display entities, not a real rocket, so it
     * can't hurt anyone. Left out under a low ceiling. k picks the side (they take turns left and right) and the burst.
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
                TextDisplay ring = own(dsp.roundRing(at, t.accent(), 0.5f, 230, 10));
                dsp.animate(ring, Displays.roundTf((float) (size * 2 / 0.2)), 6, 1);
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

    /** A random direction (every one equally likely). */
    private static Vector randomDir(ThreadLocalRandom rnd) {
        Vector v = new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian());
        return v.lengthSquared() < 1e-4 ? new Vector(0, 1, 0) : v.normalize();
    }

    /** Where the name of the power under the ▼ stands while the powers circle: inside the circle, under its middle. */
    private Location choosePlatePoint() {
        return heart.clone().add(0, -circleR * 0.62, 0).add(toPlayer.clone().multiply(0.4));
    }

    /** Where the power's name stands in the bond: over the circle, or where it was if the ceiling is too low for that. */
    private Location bondPlatePoint(boolean onTop) {
        return onTop ? heart.clone().add(0, circleR + 0.3, 0).add(toPlayer.clone().multiply(0.2)) : choosePlatePoint();
    }

    /** True if there are at least this many blocks of free space over the circle, under the ceiling. */
    private boolean roomOnTop(double need) {
        return ceiling - (heart.getY() - base.getY()) - circleR >= need;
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

    private void actionBar(Component c) {
        player.sendActionBar(c);
        quietUntil = age + 40;
    }

    /** Players close by see how high the awakening got. */
    private void notifyNearby(Rarity r) {
        Component msg = Component.text("✦ " + player.getName() + "'s power is awakening: ", NamedTextColor.GRAY).append(r.display());
        for (Player o : player.getWorld().getPlayers()) {
            if (o.equals(player) || o.getLocation().distanceSquared(player.getLocation()) > 48 * 48) continue;
            plugin.hud().news(o, msg, r.color(), 60, -1);
        }
    }

    private Location levelPoint(int i) {
        return base.clone().add(0, LEVEL_0 + i * levelStep, 0);
    }

    /** Where the soul sits on a rung: on the beam, a little toward the player. */
    private Location soulPoint(int i) {
        return levelPoint(i).add(toPlayer.clone().multiply(0.25));
    }

    /** A point on the choosing circle, which stands upright facing the player. */
    private Location circlePoint(double a, double r) {
        return heart.clone().add(side.clone().multiply(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
    }

    /** "★★★ EPIC  20.3%", dark grey until the soul gets there. */
    private Component labelText(Rarity r, boolean lit) {
        TextColor c = lit ? r.color() : NamedTextColor.DARK_GRAY;
        return Component.text("★".repeat(r.stars()) + " " + r.label().toUpperCase(Locale.ROOT), c).decoration(TextDecoration.BOLD, true)
                .append(Component.text("  " + odds(r), lit ? NamedTextColor.GRAY : NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false));
    }

    /** About how many characters labelText has (to put the label beside the beam, not on it). */
    private int plainLength(Rarity r) {
        return r.stars() + 1 + r.label().length() + 2 + odds(r).length();
    }

    /** The chance of rolling this rarity right now (PowerManager.chance: ??? has its own straight chance). */
    private String odds(Rarity r) {
        double pct = 0;
        for (Power p : Power.values()) {
            if (p.rarity() == r) pct += plugin.powers().chance(p) * 100.0;
        }
        if (pct <= 0) return "";
        return String.format(Locale.US, pct < 0.1 ? "%.2f%%" : "%.1f%%", pct);
    }

    private float progress(double steps) {
        return (float) clamp(steps / Math.max(1, tiers.size()), 0, 1);
    }

    private static Color color(Rarity r) {
        return Color.fromRGB(r.color().value());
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
