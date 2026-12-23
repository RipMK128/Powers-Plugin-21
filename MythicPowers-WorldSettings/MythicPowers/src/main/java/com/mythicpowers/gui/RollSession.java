package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.LightFont;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.power.Theme;
import com.mythicpowers.util.Clients;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The classic power roll (roll.style: wheel), in the world right in front of the player:
 * a tilted 3D carousel of floating power icons spins fast, the other powers whirl past in the
 * background, it slows down, lands on the winner, which grows, spins and flies into the player.
 * The default since 1.23.0 is the Awakening (AwakeningSession).
 */
final class RollSession extends BukkitRunnable implements RollAnimation {

    private static final double TAU = Math.PI * 2;
    private static final int SLOTS = 10;
    private static final double STEP = TAU / SLOTS;
    private static final int SPIN_TICKS = 130;
    /** Four full turns: slot 0 ends exactly in front of the player. */
    private static final double TOTAL = TAU * 4;
    private static final double RADIUS = 1.8;
    private static final double TILT = 0.55;
    private static final double DISTANCE = 4.0;
    private static final Color BRAND = Color.fromRGB(0xB98CFF);

    private final MythicPowers plugin;
    private final RollManager manager;
    private final Player player;
    private final Power result;

    private static final int HALO = 16;

    private final List<ItemDisplay> items = new ArrayList<>();
    private final List<TextDisplay> halo = new ArrayList<>();
    private final Power[] shown = new Power[SLOTS];
    private final int[] crossings = new int[SLOTS];
    private final int[] finalCrossings = new int[SLOTS];

    private Location center;
    private Vector fwd;
    private Vector right;
    private Quaternionf facing;
    private TextDisplay header;
    private TextDisplay nameText;
    private TextDisplay pointer;

    private int tick = 0;
    private int front = -1;
    private boolean landed = false;
    private int landTick = 0;

    /** Starfall's own landing: two meteors smash the wheel instead of the normal reveal. */
    private boolean strikeIntro = false;
    private final Location[] meteorFrom = new Location[2];
    private final TextDisplay[] meteorRock = new TextDisplay[2];
    private final TextDisplay[] meteorGlow = new TextDisplay[2];

    /** Erebus's own landing: a black hole opens behind the wheel, swallows every power on it and spits out EREBUS. */
    private boolean voidIntro = false;
    private Location voidCore;
    private final List<TextDisplay> voidParts = new ArrayList<>();
    /** Sizes of that black hole's disc, violet rim and outer glow. */
    private static final float[] VOID_SIZE = {24f, 18.5f, 22.5f};

    RollSession(MythicPowers plugin, RollManager manager, Player player, Power result) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.result = result;
    }

    @Override
    public Player player() { return player; }

    /** Sneaking (roll.skippable): the wheel stops spinning and lands right away. */
    @Override
    public void skip() {
        if (!landed && tick > 10) tick = Math.max(tick, SPIN_TICKS - 1);
    }

    // ------------------------------------------------------------------ setup

    @Override
    public void begin() {
        float yaw = bestYaw();
        Location stand = player.getLocation();
        stand.setYaw(yaw);
        stand.setPitch(10f);
        player.teleport(stand);

        double rad = Math.toRadians(yaw);
        Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        Location eye = stand.clone().add(0, player.getEyeHeight(), 0);
        center = eye.clone().add(dir.clone().multiply(DISTANCE)).add(0, -0.25, 0);
        center.setYaw(0f);
        center.setPitch(0f);
        fwd = dir.clone().multiply(-1);
        right = new Vector(-fwd.getZ(), 0, fwd.getX());
        facing = new Quaternionf().rotationY((float) Math.atan2(fwd.getX(), fwd.getZ()));

        for (int k = 0; k < SLOTS; k++) {
            shown[k] = randomOther(k);
            double a = k * STEP;
            crossings[k] = crossingsAt(a);
            finalCrossings[k] = crossingsAt(TOTAL + a);
            items.add(plugin.displays().item(center, Heads.of(shown[k]), slotTf(a, 0.01f), 0));
        }

        // a ring of glowing light diamonds circling under the wheel
        for (int i = 0; i < HALO; i++) {
            double a = i * TAU / HALO;
            TextDisplay b = plugin.displays().light(haloPoint(a), LightFont.Pic.LIGHT, i % 2 == 0 ? BRAND : Color.WHITE, i % 2 == 0 ? 220 : 170,
                    Displays.quadTf(new Quaternionf().rotationZ(0.785f), 0.24f, 0.24f, new Vector3f()),
                    Display.Billboard.CENTER, 0);
            b.setTeleportDuration(2);
            halo.add(b);
        }
        plugin.displays().floor(center.clone().add(0, -1.45, 0), BRAND, 60, (float) (RADIUS * 2.6), SPIN_TICKS + 60);

        header = plugin.displays().text(center.clone().add(0, 2.05, 0),
                Component.text("✦ ROLLING YOUR POWER ✦", TextColor.color(0xC9A2FF)).decoration(TextDecoration.BOLD, true),
                0.8f, Display.Billboard.CENTER, 0);
        nameText = plugin.displays().text(center.clone().add(0, 1.35, 0), Component.text("..."),
                1.0f, Display.Billboard.CENTER, 0);
        nameText.setBackgroundColor(Color.fromARGB(120, 12, 0, 28));
        nameText.setLineWidth(300);
        pointer = plugin.displays().text(ringPoint(0).add(0, 0.85, 0),
                Component.text("▼", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true),
                1.6f, Display.Billboard.CENTER, 0);

        Sounds.playTo(player, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.4f);
        Sounds.playTo(player, Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 0.8f);
        Fx.expandingRing(plugin, center.clone().add(0, -0.8, 0), RADIUS + 0.4, 10, BRAND, Color.WHITE);
        runTaskTimer(plugin, 1L, 1L);
    }

    /** Faces the player toward open space so the wheel isn't stuck inside a wall. */
    private float bestYaw() {
        float base = player.getLocation().getYaw();
        Location eye = player.getEyeLocation();
        float best = base;
        double bestDist = -1;
        for (int i = 0; i < 8; i++) {
            float offset = ((i + 1) / 2) * 45f * (i % 2 == 1 ? 1 : -1);
            float yaw = base + offset;
            double rad = Math.toRadians(yaw);
            Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
            double d = Math.min(clearance(eye, dir), clearance(eye.clone().add(0, -1.0, 0), dir));
            if (d >= 6.4) return yaw;
            if (d > bestDist) {
                bestDist = d;
                best = yaw;
            }
        }
        return best;
    }

    private static double clearance(Location from, Vector dir) {
        RayTraceResult r = from.getWorld().rayTraceBlocks(from, dir, 6.5, FluidCollisionMode.NEVER, true);
        return r == null ? 6.5 : r.getHitPosition().distance(from.toVector());
    }

    // ------------------------------------------------------------------ main loop

    @Override
    public void run() {
        if (!player.isOnline()) {
            stop();
            cleanup();
            manager.finished(player);
            return;
        }
        if (!player.getWorld().equals(center.getWorld()) || player.getLocation().distanceSquared(center) > 24 * 24) {
            // teleported away in the middle of it: give them their power right away, like the other rolls (2.7.0: they stood
            // frozen in the new place until the wheel nobody saw had stopped)
            finish();
            return;
        }
        tick++;
        if (!landed) spinTick();
        else landTick();
    }

    private void spinTick() {
        double x = Math.min(1.0, tick / (double) SPIN_TICKS);
        double phi = TOTAL * (1 - Math.pow(1 - x, 3));
        boolean update = tick % 2 == 0 || x >= 1.0;

        int newFront = 0;
        double best = -2;
        for (int k = 0; k < SLOTS; k++) {
            double a = phi + k * STEP;
            int c = crossingsAt(a);
            if (c != crossings[k]) {
                // the slot just passed behind the wheel: swap which power it shows
                crossings[k] = c;
                shown[k] = (k == 0 && c >= finalCrossings[0]) ? result : randomOther(k);
                ItemDisplay d = items.get(k);
                if (d.isValid()) d.setItemStack(Heads.of(shown[k]));
            }
            double cos = Math.cos(a);
            if (cos > best) {
                best = cos;
                newFront = k;
            }
            if (update) move(items.get(k), slotTf(a, scaleFor(cos)), 2);
        }
        if (update) {
            for (int i = 0; i < HALO; i++) {
                TextDisplay h = halo.get(i);
                if (h.isValid()) h.teleport(haloPoint(-phi * 0.35 + i * TAU / HALO));
            }
        }
        // starfield sparkles around the wheel
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 3; i++) {
            Location s = center.clone().add(rnd.nextDouble(-3.2, 3.2), rnd.nextDouble(-1.4, 2.4), rnd.nextDouble(-3.2, 3.2));
            Fx.dust(s, i == 0 ? Color.WHITE : (front >= 0 ? shown[front].theme().secondary() : BRAND), 0.6f);
        }

        if (newFront != front) {
            if (front >= 0 && items.get(front).isValid()) items.get(front).setGlowing(false);
            front = newFront;
            ItemDisplay fd = items.get(front);
            if (fd.isValid()) {
                fd.setGlowing(true);
                fd.setGlowColorOverride(Color.fromRGB(shown[front].rarity().color().value()));
            }
            if (nameText.isValid()) nameText.text(nameFor(shown[front]));
            float pitch = (float) (0.6 + x * 1.2);
            Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, pitch);
            if (x > 0.6) Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_PLING, 0.4f, pitch);
        }

        if (tick % 2 == 0) {
            Color main = shown[front].theme().primary();
            for (int i = 0; i < 28; i++) {
                double a = phi * 0.5 + i * TAU / 28;
                Fx.dust(ringPoint(a).add(0, -0.5, 0), i % 2 == 0 ? main : BRAND, 0.9f);
            }
            Fx.dust(ringPoint(0), shown[front].theme().accent(), 1.1f, 3, 0.35);
        }

        if (x >= 1.0) land();
    }

    // ------------------------------------------------------------------ landing

    private void land() {
        landed = true;
        landTick = 0;
        if (result == Power.STARFALL && plugin.getConfig().getBoolean("roll.starfall-intro", true)) {
            startStrikeIntro();
            return;
        }
        if (result == Power.EREBUS && plugin.getConfig().getBoolean("roll.void-intro", true)) {
            startVoidIntro();
            return;
        }
        Theme t = result.theme();
        Location frontPos = ringPoint(0);

        Sounds.playTo(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        Sounds.playTo(player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 0.8f);
        if (result.rarity().ordinal() >= Rarity.LEGENDARY.ordinal()) {
            Sounds.playTo(player, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.4f);
        }

        // every other icon flies outward and vanishes
        for (int k = 1; k < SLOTS; k++) {
            ItemDisplay d = items.get(k);
            Vector off = offset(TOTAL + k * STEP).multiply(2.2);
            move(d, orbTf(off, new Quaternionf(facing), 0.01f), 10);
            Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.displays().remove(d), 12L);
        }

        for (int i = 0; i < HALO; i++) {
            TextDisplay b = halo.get(i);
            plugin.displays().glide(b, center.clone().add(offset(i * TAU / HALO).multiply(2.5)), 12, 1);
            move(b, Displays.quadTf(new Quaternionf().rotationZ(0.785f), 0.01f, 0.01f, new Vector3f()), 12);
        }
        plugin.displays().pillar(frontPos.clone().add(0, -1.2, 0), t.primary(), 120, 1.6f, 12f, 4, 40);
        plugin.displays().pillar(frontPos.clone().add(0, -1.2, 0), t.accent(), 240, 0.45f, 13f, 3, 38);
        plugin.displays().flash(frontPos, Color.WHITE, 3f, 8);
        plugin.displays().burst(frontPos, t, 20, 2.4, 12);

        if (nameText.isValid()) nameText.text(nameFor(result));
        if (header.isValid()) {
            header.text(Component.text("✦ YOUR POWER ✦", TextColor.color(0xFFD86B)).decoration(TextDecoration.BOLD, true));
        }
        plugin.displays().remove(pointer);

        plugin.displays().shockwave(frontPos, t, 0.3, 3.2, 22, 9, 0.3f);
        Fx.sphere(frontPos, 1.1, 70, t.primary(), 1.4f);
        Fx.expandingRing(plugin, frontPos.clone().add(0, -0.6, 0), 2.5, 8, t.primary(), t.secondary());
        plugin.displays().runeCircle(frontPos.clone().add(0, -0.3, 0), t, 1.3, 6, 45, 1.2f, 0);
    }

    private void landTick() {
        landTick++;
        if (strikeIntro) {
            strikeIntroTick();
            return;
        }
        if (voidIntro) {
            voidIntroTick();
            return;
        }
        ItemDisplay win = items.get(0);
        Theme t = result.theme();

        if (landTick <= 30 && landTick % 2 == 0) {
            float grow = (float) Math.min(1.7, 1.05 + landTick * 0.05);
            double lift = Math.min(1.0, landTick / 12.0) * (TILT + 0.1);
            Vector off = fwd.clone().multiply(RADIUS * 0.8);
            off.setY(-TILT + lift);
            Quaternionf rot = new Quaternionf(facing).rotateY(landTick * 0.35f);
            move(win, orbTf(off, rot, grow), 2);
            Location p = center.clone().add(off);
            Fx.ring(p, Fx.up(), 0.9, 16, landTick * 0.3, t.primary(), 1.0f);
            Fx.fade(p, t.accent(), t.secondary(), 1.3f, 4, 0.4);
        }
        if (landTick % 6 == 0 && landTick <= 30) {
            Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.2f + landTick * 0.02f);
        }
        if (landTick == 32) {
            // the power flies into the player
            Vector toEye = player.getEyeLocation().toVector().subtract(center.toVector());
            move(win, orbTf(toEye, new Quaternionf(facing), 0.05f), 8);
            Location from = center.clone().add(fwd.clone().multiply(RADIUS * 0.8));
            Fx.line(from, player.getEyeLocation(), 0.3, t.primary(), 1.0f);
            Sounds.playTo(player, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 1.2f);
        }
        if (landTick >= 41) finish();
    }

    // ------------------------------------------------------------------ StrikeDown's intro

    /** StrikeDown's own landing: two meteors fall out of the sky onto the wheel, which explodes into its name. */
    private void startStrikeIntro() {
        strikeIntro = true;
        Theme t = result.theme();
        if (nameText.isValid()) nameText.text(nameFor(result));
        if (header.isValid()) {
            header.text(Component.text("⚠ LOOK UP ⚠", TextColor.color(0xFF8A1F)).decoration(TextDecoration.BOLD, true));
        }
        plugin.displays().remove(pointer);
        Sounds.playTo(player, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.5f);
        Sounds.playTo(player, Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.4f);
        for (int i = 0; i < 2; i++) {
            // one meteor on each side, high above and behind the wheel
            Vector side = right.clone().multiply(i == 0 ? -9 : 9);
            Location from = center.clone().add(side).add(fwd.clone().multiply(-6)).add(0, 26, 0);
            meteorFrom[i] = from;
            meteorRock[i] = plugin.displays().roundOrb(from, t.accent(), 12f, 255, 0);
            meteorGlow[i] = plugin.displays().roundRing(from, t.primary(), 12.5f, 210, 0);
            meteorRock[i].setTeleportDuration(1);
            meteorGlow[i].setTeleportDuration(1);
        }
    }

    private void strikeIntroTick() {
        Theme t = result.theme();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 2; i++) {
            // the first meteor falls right away, the second 6 ticks later; each takes 20 ticks
            int k = landTick - (i == 0 ? 0 : 6);
            if (k < 1 || k > 20) continue;
            Location from = meteorFrom[i];
            Location at = from.clone().add(center.toVector().subtract(from.toVector()).multiply(k / 20.0));
            if (meteorRock[i].isValid()) meteorRock[i].teleport(at);
            if (meteorGlow[i].isValid()) meteorGlow[i].teleport(at);
            plugin.displays().sprite(at, k % 2 == 0 ? t.primary() : t.secondary(), 210, 1.4f, 12);
            plugin.displays().sprite(at.clone().add(rnd.nextDouble(-1, 1), 1.5, rnd.nextDouble(-1, 1)), t.accent(), 220, 0.8f, 10);
            if (k % 5 == 0) Sounds.play(at, Sound.ENTITY_BLAZE_SHOOT, 1.5f, 0.5f);
            if (k == 20) meteorHits(i);
        }
        if (landTick > 27 && landTick < 64 && landTick % 4 == 0) {
            // lightning keeps striking around the name while it hangs in the air
            Location hit = center.clone().add(rnd.nextDouble(-3, 3), rnd.nextDouble(-1, 1.5), rnd.nextDouble(-3, 3));
            Fx.bolt(hit.clone().add(0, 12, 0), hit, t.accent(), 1.0f, 0.6);
            plugin.displays().flash(hit, t.primary(), 1.6f, 5);
        }
        if (landTick >= 70) finish();
    }

    /** A meteor hits the wheel: the first one cracks it, the second one blows it apart. */
    private void meteorHits(int which) {
        Theme t = result.theme();
        plugin.displays().remove(meteorRock[which]);
        plugin.displays().remove(meteorGlow[which]);
        plugin.displays().flash(center, Color.WHITE, which == 0 ? 4f : 8f, 8);
        plugin.displays().flash(center, t.accent(), which == 0 ? 6f : 12f, 10);
        plugin.displays().shockwave(center, t, 0.4, which == 0 ? 3.5 : 7, which == 0 ? 20 : 40, 10, 0.4f);
        plugin.displays().burst(center, t, which == 0 ? 16 : 36, which == 0 ? 3 : 6, 14);
        Sounds.play(center, Sound.ENTITY_GENERIC_EXPLODE, 2f, which == 0 ? 0.9f : 0.5f);
        Sounds.play(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 0.6f);
        if (which == 0) {
            // the wheel shudders from the first hit
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            for (int k = 0; k < SLOTS; k++) {
                Vector jolt = offset(TOTAL + k * STEP).add(new Vector(rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.4, 0.4)));
                move(items.get(k), orbTf(jolt, new Quaternionf(facing).rotateZ((float) rnd.nextDouble(-0.6, 0.6)), 0.9f), 3);
            }
            return;
        }
        explodeIntoName();
    }

    /** The wheel bursts apart and STRIKEDOWN appears in its place. */
    private void explodeIntoName() {
        Theme t = result.theme();
        for (int k = 0; k < SLOTS; k++) {
            Vector off = offset(TOTAL + k * STEP).multiply(3.5).add(new Vector(0, 1.5, 0));
            move(items.get(k), orbTf(off, new Quaternionf(facing).rotateY(3f), 0.01f), 12);
        }
        for (int i = 0; i < HALO; i++) {
            plugin.displays().glide(halo.get(i), center.clone().add(offset(i * TAU / HALO).multiply(4)), 10, 1);
        }
        plugin.displays().remove(header);
        plugin.displays().remove(nameText);

        Location base = center.clone().add(0, -1.5, 0);
        plugin.displays().pillar(base, t.primary(), 140, 3f, 40f, 3, 40);
        plugin.displays().pillar(base, Color.WHITE, 245, 0.9f, 42f, 2, 36);
        for (int wave = 0; wave < 3; wave++) {
            Fx.expandingRing(plugin, center.clone().add(0, -1.2 + wave * 0.8, 0), 5 + wave * 2, 12, t.accent(), t.primary());
        }
        Fx.sphere(center, 2.5, 120, t.accent(), 1.8f);
        for (int i = 0; i < 6; i++) {
            double a = i * TAU / 6;
            Location g = center.clone().add(Math.cos(a) * 4, -1.5, Math.sin(a) * 4);
            plugin.displays().strike(g, t.primary(), t.accent(), 0.6f, 22, 8);
        }
        plugin.displays().pulse(center, t.primary(), 1f, 60f, 230, 16, 1, 24);

        // the name, huge and glowing, where the wheel used to be
        TextDisplay name = plugin.displays().text(center.clone().add(0, 0.2, 0),
                Component.text(result.glyph() + " " + result.displayName().toUpperCase(java.util.Locale.ROOT) + " " + result.glyph(),
                        t.text()).decoration(TextDecoration.BOLD, true),
                0.2f, Display.Billboard.CENTER, 46);
        plugin.displays().animate(name, new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(3.2f, 3.2f, 3.2f), new Quaternionf()), 6, 1);
        Sounds.playTo(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
        Sounds.playTo(player, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 0.8f);
    }

    // ------------------------------------------------------------------ Void's intro

    /** A black hole tears open behind the wheel. */
    private void startVoidIntro() {
        voidIntro = true;
        Theme t = result.theme();
        if (nameText.isValid()) nameText.text(nameFor(result));
        if (header.isValid()) {
            header.text(Component.text("◈ " + Rarity.SECRET.label() + " AWAKENS ◈", TextColor.color(0xB77DFF)).decoration(TextDecoration.BOLD, true));
        }
        plugin.displays().remove(pointer);
        voidCore = center.clone().add(fwd.clone().multiply(-1.6)).add(0, 0.4, 0);
        voidParts.add(plugin.displays().roundOrb(voidCore, Displays.VOID_BLACK, 0.1f, 255, 0));
        voidParts.add(plugin.displays().roundRing(voidCore, t.primary(), 0.1f, 255, 0));
        voidParts.add(plugin.displays().roundRing(voidCore, t.accent(), 0.1f, 150, 0));
        for (int i = 0; i < voidParts.size(); i++) {
            plugin.displays().animate(voidParts.get(i), Displays.roundTf(VOID_SIZE[i]), 14, 1);
        }
        Sounds.playTo(player, Sound.BLOCK_END_PORTAL_SPAWN, 1f, 0.6f);
        Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.5f);
    }

    private void voidIntroTick() {
        Theme t = result.theme();
        Displays dsp = plugin.displays();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        if (landTick <= 40) {
            // light from all around falls into the black hole, and a ring of light turns around it
            for (int i = 0; i < 3; i++) {
                Location from = voidCore.clone().add(rnd.nextDouble(-5, 5), rnd.nextDouble(-3, 4), rnd.nextDouble(-5, 5));
                dsp.spark(from, voidCore, i == 0 ? t.accent() : t.primary(), 230, 0.22f, 10);
            }
            if (landTick % 3 == 0) Fx.ring(voidCore, fwd, 3.0, 24, landTick * 0.3, t.accent(), 1.0f);
            if (landTick % 10 == 0) Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.5f);
        }
        if (landTick >= 8 && landTick <= 40 && landTick % 5 == 0) {
            // void lightning lashes out of it
            Location to = center.clone().add(right.clone().multiply(rnd.nextDouble(-3.5, 3.5))).add(0, rnd.nextDouble(-1.6, 2.2), 0);
            Fx.bolt(voidCore, to, rnd.nextBoolean() ? t.accent() : t.primary(), 1.0f, 0.5);
            Sounds.playTo(player, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5f, 0.6f);
        }
        if (landTick >= 12 && landTick <= 30 && landTick % 2 == 0) {
            // one by one, every power on the wheel is pulled into it, Void itself last
            int k = SLOTS - 1 - (landTick - 12) / 2;
            Vector into = voidCore.toVector().subtract(center.toVector());
            move(items.get(k), orbTf(into, new Quaternionf(facing).rotateZ(3f), 0.01f), 8);
            Sounds.playTo(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.4f, 0.5f + k * 0.05f);
        }
        if (landTick == 14) {
            for (int i = 0; i < HALO; i++) dsp.glide(halo.get(i), voidCore, 14, 1 + i % 4);
        }
        if (landTick == 36) {
            // ...then it collapses
            for (TextDisplay part : voidParts) dsp.animate(part, Displays.roundTf(0.01f), 6, 1);
            dsp.shockwave(voidCore, t, 5, 0.2, 30, 6, 0.3f);
            dsp.remove(header);
            dsp.remove(nameText);
            Sounds.playTo(player, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.5f);
        }
        if (landTick == 43) explodeIntoVoid();
        if (landTick > 46 && landTick < 84 && landTick % 4 == 0) {
            // small black holes keep tearing open around the name, spitting void lightning
            Location at = center.clone().add(right.clone().multiply(rnd.nextDouble(-3.2, 3.2)))
                    .add(fwd.clone().multiply(rnd.nextDouble(-1.5, 0.5))).add(0, rnd.nextDouble(-1.2, 2.0), 0);
            dsp.voidHole(at, t, 0.9f, 12);
            Fx.bolt(at, at.clone().add(rnd.nextDouble(-2, 2), -2.5, rnd.nextDouble(-2, 2)), t.accent(), 0.9f, 0.4);
        }
        if (landTick >= 90) finish();
    }

    /** The black hole explodes and the power appears where the wheel used to be, inside a black hole of its own. */
    private void explodeIntoVoid() {
        Theme t = result.theme();
        Displays dsp = plugin.displays();
        for (TextDisplay part : voidParts) dsp.remove(part);
        voidParts.clear();
        for (int i = 0; i < HALO; i++) dsp.glide(halo.get(i), center.clone().add(offset(i * TAU / HALO).multiply(4)), 10, 1);
        dsp.flash(voidCore, Color.WHITE, 9f, 10);
        dsp.flash(voidCore, t.primary(), 14f, 12);
        dsp.shockwave(center, t, 0.4, 8, 48, 12, 0.4f);
        dsp.burst(center, t, 44, 6, 14);
        Location base = center.clone().add(0, -1.5, 0);
        dsp.pillar(base, Displays.VOID_BLACK, 240, 2.2f, 44f, 3, 44);
        dsp.pillar(base, t.primary(), 140, 3.6f, 44f, 3, 44);
        dsp.pillar(base, Color.WHITE, 245, 0.7f, 46f, 2, 38);
        for (int wave = 0; wave < 4; wave++) {
            Fx.expandingRing(plugin, center.clone().add(0, -1.2 + wave * 0.8, 0), 5 + wave * 2, 12, t.accent(), t.primary());
        }
        Fx.sphere(center, 2.8, 140, t.accent(), 1.8f);
        for (int i = 0; i < 8; i++) {
            double a = i * TAU / 8;
            Location g = center.clone().add(Math.cos(a) * 4.5, -1.5, Math.sin(a) * 4.5);
            dsp.strike(g, Displays.VOID_BLACK, t.primary(), 0.6f, 24, 9);
            Fx.bolt(voidCore, g, t.accent(), 1.0f, 0.6);
        }
        dsp.pulse(center, t.primary(), 1f, 80f, 240, 18, 1, 26);
        dsp.pulse(center, t.accent(), 1f, 60f, 200, 20, 3, 28);

        dsp.voidHole(center.clone().add(fwd.clone().multiply(-0.8)), t, 5f, 44);
        TextDisplay name = dsp.text(center.clone().add(0, 0.2, 0),
                Component.text(result.glyph() + " " + result.displayName().toUpperCase(java.util.Locale.ROOT) + " " + result.glyph(),
                        t.text()).decoration(TextDecoration.BOLD, true),
                0.2f, Display.Billboard.CENTER, 46);
        dsp.animate(name, new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(3.6f, 3.6f, 3.6f), new Quaternionf()), 6, 1);
        Sounds.playTo(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.6f);
        Sounds.playTo(player, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.9f, 0.6f);
        Sounds.playTo(player, Sound.ENTITY_WARDEN_SONIC_BOOM, 1f, 0.6f);
        Sounds.playTo(player, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.5f);
    }

    private void finish() {
        stop();
        cleanup();
        manager.finished(player);
        plugin.powers().setRolling(player, false);
        Reveal.play(plugin, player, result, true);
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
        for (ItemDisplay d : items) plugin.displays().remove(d);
        for (TextDisplay b : halo) plugin.displays().remove(b);
        plugin.displays().remove(header);
        plugin.displays().remove(nameText);
        plugin.displays().remove(pointer);
        for (TextDisplay m : meteorRock) plugin.displays().remove(m);
        for (TextDisplay m : meteorGlow) plugin.displays().remove(m);
        for (TextDisplay part : voidParts) plugin.displays().remove(part);
    }

    // ------------------------------------------------------------------ geometry helpers

    private static int crossingsAt(double a) {
        return (int) Math.floor((a - Math.PI) / TAU) + 1;
    }

    /** Offset from the wheel center for angle a (a = 0 is closest to the player). */
    private Vector offset(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        Vector off = fwd.clone().multiply(c * RADIUS).add(right.clone().multiply(s * RADIUS));
        off.setY(-c * TILT);
        return off;
    }

    private Location ringPoint(double a) {
        return center.clone().add(offset(a));
    }

    private Transformation slotTf(double a, float scale) {
        return orbTf(offset(a), new Quaternionf(facing), scale);
    }

    /** An orb that far from the middle of the wheel, turned by rot; it leans a little, so it looks round (2.1.0). */
    private static Transformation orbTf(Vector off, Quaternionf rot, float scale) {
        return new Transformation(vec(off), rot, new Vector3f(scale, scale, scale), Displays.tilt());
    }

    /** A point on the halo ring under the wheel. */
    private Location haloPoint(double a) {
        double r = RADIUS + 0.55;
        double c = Math.cos(a), sn = Math.sin(a);
        Vector off = fwd.clone().multiply(c * r).add(right.clone().multiply(sn * r));
        off.setY(-c * TILT * (r / RADIUS) - 0.8);
        return center.clone().add(off);
    }

    private static float scaleFor(double cos) {
        return (float) (0.55 + 0.5 * (cos + 1) / 2);
    }

    private static Vector3f vec(Vector v) {
        return new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ());
    }

    private static void move(Display d, Transformation tf, int duration) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(duration);
        d.setTransformation(tf);
    }

    private Power randomOther(int k) {
        Power[] all = Power.values();
        Power left = shown[(k + SLOTS - 1) % SLOTS];
        Power rightP = shown[(k + 1) % SLOTS];
        Power x;
        do {
            x = all[ThreadLocalRandom.current().nextInt(all.length)];
        } while (x == result || x == left || x == rightP);
        return x;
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
