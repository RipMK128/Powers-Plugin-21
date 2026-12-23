package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Fx;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Rarity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The roll for a player whose game can't show the rolls in the world (1.42.0): Bedrock Edition and Java before 1.19.4
 * see MythicPowers' effects as particles (fx.ParticleView), and a reel of cards made of particles can't be read. So
 * theirs plays on the screen, like a slot machine: power names flash past in the middle of the screen in their
 * rarity's colours, with a tick for each, fast at first and slower and slower, a heartbeat near the end, and it stops
 * on their power (decided before it starts, like every roll). Then the normal reveal plays (Reveal.play). Sneaking
 * skips to the end (roll.skippable).
 *
 * 1.43.0, like the Reel of Fate: often the last name before it stops is a rarer power ("so close", with a heartbeat),
 * and before their power shows, its rarity climbs on the screen, Common, Rare, Epic... up to its own (the rarer, the
 * longer the climb), a chime higher each step.
 *
 * 1.44.0, like the Cards of Fate (roll.style: cards): five cards are dealt on the screen instead. The player looks left
 * or right to light one up and clicks to pick it (roll.interactive; after 10 seconds the lit one is picked, and without
 * interactive the light runs along the cards and stops by itself). The card holds their power: its rarity climbs, the
 * power shows, then what the other cards held, often a rarer one right beside it ("so close").
 */
final class TitleRoll extends BukkitRunnable implements RollAnimation {

    /** How long the names flash past, and how long the result stays before the reveal, in ticks. */
    private static final int SPIN_TICKS = 100;
    private static final int HOLD_TICKS = 30;
    /** Ticks between two steps of the rarity climb. */
    private static final int CLIMB_STEP = 5;
    /** The Cards of Fate: how many cards, how long a pick may take, degrees of turning the head from card to card. */
    private static final int CARDS = 5;
    private static final int PICK_TICKS = 200;
    private static final float CARD_DEGREES = 12f;

    private final MythicPowers plugin;
    private final RollManager manager;
    private final Player player;
    private final Power result;
    /** The Cards of Fate (roll.style: cards) instead of the names, and roll.interactive. */
    private final boolean cards;
    private final boolean interactive;

    /** The powers a name can show: like the Reel of Fate's cards (real chances, every rarity at least 4%). */
    private final List<Power> pool = new ArrayList<>();
    private final List<Double> weights = new ArrayList<>();
    private double total;

    private int tick;
    private int nextName;
    private Power shown;
    private boolean landed;
    private int landTick;
    /** A rarer power shown as the very last name before it stops (null = none this time). */
    private Power tease;
    /** The rarity climb: on while it runs, the rarity it is on, ticks since it started. */
    private boolean climbing;
    private int climbStep;
    private int climbTick;

    // ------------------------------------------------------------------ the Cards of Fate (1.44.0)
    /** Dealing (the cards appear one by one), picking (look left or right and click), ticks of the pick so far. */
    private boolean dealing;
    private boolean picking;
    private int pickTick;
    /** Ticks since the card was picked (its breath before the climb), -1 when not waiting. */
    private int suspense = -1;
    /** Where the player looked when the cards were dealt (the middle card), and the lit card. */
    private float baseYaw;
    private int aim = CARDS / 2;
    /** The picked card, what every card held, and the rarer one beside the picked card (-1: none). */
    private int picked = -1;
    private final Power[] table = new Power[CARDS];
    private int teaseCard = -1;
    /** roll.interactive: false - the light running along the cards: its next step, steps so far and in all, the pick. */
    private int hopNext;
    private int hops;
    private int hopTotal;
    private int pickAt = Integer.MAX_VALUE;

    TitleRoll(MythicPowers plugin, RollManager manager, Player player, Power result, boolean cards) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.result = result;
        this.cards = cards;
        this.interactive = plugin.getConfig().getBoolean("roll.interactive", true);
    }

    @Override
    public Player player() {
        return player;
    }

    /** Sneaking (roll.skippable): it stops on their power right away. */
    @Override
    public void skip() {
        if (!landed && !climbing && tick > 5) land();
    }

    @Override
    public void begin() {
        buildPool();
        tease = rarer();
        if (cards) {
            dealing = true;
            Sounds.playTo(player, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.8f, 1.2f);
        } else {
            Sounds.playTo(player, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.2f);
            Sounds.playTo(player, Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.4f);
        }
        runTaskTimer(plugin, 1L, 1L);
    }

    /** A click (roll.interactive): on the Cards of Fate it picks the lit card. */
    @Override
    public void press() {
        if (cards && picking && interactive && pickTick >= 4) pickCard(aim);
    }

    @Override
    public void run() {
        if (!player.isOnline()) {
            stop();
            manager.finished(player);
            return;
        }
        tick++;
        if (climbing) {
            climbTick();
            return;
        }
        if (landed) {
            landTick++;
            // the Cards of Fate: then what the other cards held
            boolean others = cards && picked >= 0;
            if (others) afterPick(landTick);
            if (landTick >= (others ? HOLD_TICKS + 30 : HOLD_TICKS)) finish();
            return;
        }
        if (cards) {
            cardsTick();
            return;
        }
        if (tick >= SPIN_TICKS) {
            startClimb();
            return;
        }
        double u = tick / (double) SPIN_TICKS;
        if (tick >= nextName) {
            // the names come slower and slower: every 2 ticks at first, every 10 at the end
            nextName = tick + 2 + (int) Math.round(8 * u * u);
            // so close: the very last name before it stops can be a rarer power
            boolean last = nextName >= SPIN_TICKS;
            shown = last && tease != null ? tease : randomPower(shown);
            show(shown);
            Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.55f, (float) (0.8 + u));
            if (last && tease != null) {
                Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 0.9f, 1.25f);
                Sounds.playTo(player, Sound.BLOCK_BELL_RESONATE, 0.5f, 1.4f);
            }
        }
        if (u > 0.72 && tick % 10 == 0) Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 0.7f, 0.9f + (float) u * 0.4f);
        if (tick % 2 == 0) {
            boolean skippable = plugin.getConfig().getBoolean("roll.skippable", true);
            player.sendActionBar(Component.text("✦ Rolling your power ✦", NamedTextColor.LIGHT_PURPLE)
                    .append(Component.text(skippable ? "   (sneak to skip)" : "", NamedTextColor.DARK_GRAY)));
        }
        // a ring of the shown power's colour turns at their feet
        if (tick % 4 == 0 && shown != null) {
            Fx.ring(player.getLocation().add(0, 0.1, 0), Fx.up(), 1.2, 14, tick * 0.2, shown.theme().primary(), 1.0f);
        }
    }

    /** One name in the middle of the screen, its rarity under it. */
    private void show(Power p) {
        player.showTitle(Title.title(
                Component.text("» " + p.displayName() + " «", p.rarity().color()).decoration(TextDecoration.BOLD, true),
                p.rarity().display(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ZERO)));
    }

    /**
     * It stops: the rarity climbs first, Common, Rare, Epic... one step every CLIMB_STEP ticks with a chime a little
     * higher each time, up to the power's own rarity (none for Common), then the power itself (land).
     */
    private void startClimb() {
        if (result.rarity().ordinal() == 0) {
            land();
            return;
        }
        climbing = true;
        climbStep = 0;
        climbTick = 0;
        Sounds.playTo(player, Sound.BLOCK_ANVIL_LAND, 0.25f, 1.9f);
    }

    private void climbTick() {
        if (climbTick++ % CLIMB_STEP != 0) return;
        Rarity step = Rarity.values()[Math.min(climbStep, Rarity.values().length - 1)];
        if (step.ordinal() >= result.rarity().ordinal()) {
            climbing = false;
            land();
            return;
        }
        player.showTitle(Title.title(
                Component.text("★ " + step.label().toUpperCase(Locale.ROOT) + " ★", step.color()).decoration(TextDecoration.BOLD, true),
                Component.text("…", NamedTextColor.GRAY),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ZERO)));
        float pitch = 0.6f + 0.18f * climbStep;
        Sounds.playTo(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, pitch);
        Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, pitch);
        Fx.ring(player.getLocation().add(0, 0.1, 0), Fx.up(), 1.0 + 0.2 * climbStep, 16, climbStep * 0.5,
                org.bukkit.Color.fromRGB(step.color().value()), 1.1f);
        climbStep++;
    }

    /** A rarer power than theirs to show as the last name before it stops (55% of the time; never for VoidBorn). */
    private Power rarer() {
        if (result.rarity() == Rarity.SECRET || ThreadLocalRandom.current().nextDouble() >= 0.55) return null;
        List<Power> rarer = new ArrayList<>();
        for (Power p : pool) {
            if (p.rarity().ordinal() > result.rarity().ordinal()) rarer.add(p);
        }
        return rarer.isEmpty() ? null : rarer.get(ThreadLocalRandom.current().nextInt(rarer.size()));
    }

    /** It stops on their power: a clunk and a bell, and the name in the power's own colours. */
    private void land() {
        landed = true;
        landTick = 0;
        shown = result;
        player.showTitle(Title.title(
                Component.text("✦ " + result.displayName() + " ✦", result.theme().text()).decoration(TextDecoration.BOLD, true),
                result.rarity().display(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(2500), Duration.ofMillis(300))));
        Sounds.playTo(player, Sound.BLOCK_ANVIL_LAND, 0.25f, 1.9f);
        Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.2f);
        if (result.rarity().ordinal() >= Rarity.LEGENDARY.ordinal()) Sounds.playTo(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        Fx.ring(player.getLocation().add(0, 0.1, 0), Fx.up(), 1.8, 24, 0, result.theme().accent(), 1.4f);
    }

    // ------------------------------------------------------------------ the Cards of Fate (1.44.0)

    /** The cards are dealt one by one, then the player picks one, then the picked card's breath before the climb. */
    private void cardsTick() {
        if (dealing) {
            if (tick % 5 == 0 && tick / 5 <= CARDS) {
                int n = tick / 5;
                showCards(n, -1, Component.text("The cards are dealt...", NamedTextColor.GRAY));
                Sounds.playTo(player, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f + 0.08f * n);
            }
            if (tick >= 5 * CARDS + 8) startPicking();
            return;
        }
        if (picking) {
            pickTick++;
            int now = interactive ? lookedAt() : aim;
            if (!interactive && pickTick >= hopNext) {
                // the light runs on to the next card, slower and slower
                now = (aim + 1) % CARDS;
                hops++;
                if (hops >= hopTotal) {
                    hopNext = Integer.MAX_VALUE;
                    pickAt = pickTick + 14;
                } else {
                    hopNext = pickTick + 2 + hops * hops / 12;
                }
            }
            boolean moved = now != aim;
            aim = now;
            // the title is shown again every second so it stays on the screen
            if (moved || pickTick % 20 == 1) {
                showCards(CARDS, aim, Component.text(interactive ? "Look left or right · click to pick" : "The cards choose...",
                        NamedTextColor.GRAY));
            }
            if (moved) Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.5f + 0.1f * aim);
            if (interactive && pickTick % 20 == 0) {
                player.sendActionBar(Component.text("✦ Look at a card and click to pick it!", NamedTextColor.YELLOW));
            }
            if (pickTick % 8 == 0) {
                Fx.ring(player.getLocation().add(0, 0.1, 0), Fx.up(), 1.2, 14, tick * 0.2, org.bukkit.Color.fromRGB(0xFFD54A), 1.0f);
            }
            if ((interactive && pickTick >= PICK_TICKS) || pickTick >= pickAt) pickCard(aim);
            return;
        }
        if (suspense >= 0) {
            // the picked card waits a breath, a heartbeat under it, then its rarity climbs
            suspense++;
            if (suspense % 10 == 1) Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 0.8f, 1f);
            if (suspense >= 18) {
                suspense = -1;
                startClimb();
            }
        }
    }

    /** The cards on the screen: n of them face down, the one at lit shining gold. */
    private void showCards(int n, int lit, Component subtitle) {
        Component row = Component.empty();
        for (int i = 0; i < n; i++) {
            if (i > 0) row = row.append(Component.text("  "));
            boolean on = i == lit;
            row = row.append(Component.text(on ? "[✦]" : "[✧]", on ? NamedTextColor.GOLD : NamedTextColor.DARK_PURPLE)
                    .decoration(TextDecoration.BOLD, on));
        }
        player.showTitle(Title.title(row, subtitle, Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ZERO)));
    }

    /** The card the player looks toward: turning the head CARD_DEGREES left or right lights the next card. */
    private int lookedAt() {
        float delta = player.getLocation().getYaw() - baseYaw;
        delta = ((delta % 360f) + 540f) % 360f - 180f;
        int i = Math.round(delta / CARD_DEGREES) + CARDS / 2;
        return Math.max(0, Math.min(CARDS - 1, i));
    }

    private void startPicking() {
        dealing = false;
        picking = true;
        pickTick = 0;
        baseYaw = player.getLocation().getYaw();
        aim = CARDS / 2;
        hops = 0;
        hopNext = 6;
        hopTotal = 9 + ThreadLocalRandom.current().nextInt(5);
        pickAt = Integer.MAX_VALUE;
        showCards(CARDS, aim, Component.text(interactive ? "Look left or right · click to pick" : "The cards choose...",
                NamedTextColor.GRAY));
        Sounds.playTo(player, Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.5f);
    }

    /**
     * Card i is picked: it holds their power. What the others hold is drawn now: random powers, and with the "so close"
     * rarer power (tease) right beside it. A breath, then the rarity climbs and the power shows.
     */
    private void pickCard(int i) {
        if (!picking) return;
        picking = false;
        picked = Math.max(0, Math.min(CARDS - 1, i));
        for (int j = 0; j < CARDS; j++) table[j] = j == picked ? result : randomPower(result);
        teaseCard = -1;
        if (tease != null) {
            int j = picked == 0 ? 1 : picked == CARDS - 1 ? picked - 1 : picked + (ThreadLocalRandom.current().nextBoolean() ? 1 : -1);
            table[j] = tease;
            teaseCard = j;
        }
        player.showTitle(Title.title(
                Component.text("[✦]", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true),
                Component.text("Your card...", NamedTextColor.GRAY),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ZERO)));
        Sounds.playTo(player, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.7f, 1.5f);
        Sounds.playTo(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
        suspense = 0;
    }

    /** After their own card: what the other cards held, then the rarer one beside it ("so close"). */
    private void afterPick(int k) {
        if (k == 14) {
            Component row = Component.text("The other cards: ", NamedTextColor.GRAY);
            boolean first = true;
            for (int j = 0; j < CARDS; j++) {
                if (j == picked || j == teaseCard || table[j] == null) continue;
                if (!first) row = row.append(Component.text(", ", NamedTextColor.DARK_GRAY));
                row = row.append(Component.text(table[j].displayName(), table[j].rarity().color()));
                first = false;
            }
            player.sendActionBar(row);
            Sounds.playTo(player, Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.3f);
        }
        if (k == 34 && teaseCard >= 0 && table[teaseCard] != null) {
            Power t = table[teaseCard];
            player.sendActionBar(Component.text("✦ So close... ", NamedTextColor.GRAY)
                    .append(Component.text(t.displayName() + " ", t.rarity().color()))
                    .append(t.rarity().display())
                    .append(Component.text(" was right beside it!", NamedTextColor.GRAY)));
            Sounds.playTo(player, Sound.BLOCK_BELL_RESONATE, 0.6f, 1.3f);
            Sounds.playTo(player, Sound.ENTITY_WARDEN_HEARTBEAT, 0.8f, 1.1f);
        }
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

    /** Nothing was put in the world; the action bar is given back. */
    @Override
    public void cleanup() {
        if (player.isOnline()) player.sendActionBar(Component.empty());
    }

    // ------------------------------------------------------------------ the names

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
            pool.add(p);
            weights.add(w);
            total += w;
        }
    }

    /** A random power to show (never the one shown just before, if it can help it). */
    private Power randomPower(Power not) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int tries = 0; tries < 8 && total > 0; tries++) {
            double x = rnd.nextDouble() * total;
            Power pick = pool.get(pool.size() - 1);
            for (int i = 0; i < pool.size(); i++) {
                x -= weights.get(i);
                if (x <= 0) {
                    pick = pool.get(i);
                    break;
                }
            }
            if (pick != not) return pick;
        }
        Power[] all = Power.values();
        return all[rnd.nextInt(all.length)];
    }
}
