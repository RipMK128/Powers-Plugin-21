package com.mythicpowers.hud;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Combo;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What a player's three abilities are doing right now (2.7.0), for the bar above the hotbar however it is drawn (TileBar,
 * PowerBar), and what the bar remembers from one moment to the next: when an ability was ready again, when it was cast, and
 * when its key was pressed while it couldn't be cast.
 */
final class Skills {

    enum State {
        /** Not enough kills yet. */
        LOCKED,
        /** Turned off on this server. */
        OFF,
        /** Recharging. */
        COOLING,
        READY
    }

    /** Runs of the HUD task (2 ticks each) that a refused key shows on the bar, and its note next to it. */
    static final int DENIED = 7;
    static final int NOTE = 16;
    /** Runs that the name of an ability is next to the bar after it was cast. */
    static final int NAMED = 13;
    /** Runs that the damage of a cast stays next to its name after the last hit (2.8.0). */
    static final int COUNTED = 16;
    private static final long LONG_AGO = -1_000_000L;

    /**
     * One ability.
     * @param spec    what is in the slot
     * @param left    seconds until it is ready
     * @param share   how much of its cooldown is left, 1 to 0
     * @param kills   the player's kills, and
     * @param need    how many it takes to unlock it
     * @param ready   runs since it was ready again (a big number if it has been for long)
     * @param cast    runs since it was cast
     * @param denied  runs since its key was pressed in vain
     * @param dealt   the damage it did since it was cast, in half hearts, and
     * @param hit     runs since the last of it
     */
    record Skill(int slot, boolean ultimate, Combo key, AbilitySpec spec, State state, double left, double share, int kills, int need,
                 long ready, long cast, long denied, double dealt, long hit) {}

    /**
     * Everything the bar shows of one player.
     * @param silence      seconds of silence left (0 = not silenced)
     * @param silenceShare how much of it is left, 1 to 0
     * @param note         a few words next to the bar ("" = none)
     * @param alarm        low health: the bar glows red
     * @param rebirth      seconds until Ashborn's old passive works again (-1 = the power doesn't have it, 0 = it works)
     * @param streak       kills in a row
     */
    record Picture(Power power, Skill[] skills, double silence, double silenceShare, String note, boolean alarm, double rebirth,
                   int streak) {}

    private static final class Memory {
        Power power;
        final boolean[] ready = new boolean[Power.SLOTS];
        final long[] readyAt = new long[Power.SLOTS];
        final long[] castAt = new long[Power.SLOTS];
        final long[] deniedAt = new long[Power.SLOTS];
        final double[] dealt = new double[Power.SLOTS];
        final long[] hitAt = new long[Power.SLOTS];
        /** False until the first look: nothing flashes when the bar first shows. */
        boolean known;
        /** The longest the current silence was, so its meter drains from full. */
        double silence;
        String note = "";
        long noteAt = LONG_AGO;
        long alarmUntil = LONG_AGO;
        /** The last run it was looked at, to forget players who left. */
        long seen;

        Memory() {
            forget();
        }

        void forget() {
            Arrays.fill(readyAt, LONG_AGO);
            Arrays.fill(castAt, LONG_AGO);
            Arrays.fill(deniedAt, LONG_AGO);
            Arrays.fill(hitAt, LONG_AGO);
            Arrays.fill(dealt, 0);
            known = false;
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, Memory> memory = new HashMap<>();
    /** The HUD task's run. */
    private long run;

    Skills(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /** A new run of the HUD task begins. */
    void next(long run) {
        this.run = run;
        // once a minute: forget the players who left
        if (run % 600 == 0) memory.values().removeIf(m -> run - m.seen > 600);
    }

    private Memory of(Player p) {
        return memory.computeIfAbsent(p.getUniqueId(), k -> new Memory());
    }

    /** The player pressed an ability's key, and it can't be cast: its place on the bar shakes, with a few words next to it. */
    void deny(Player p, int slot, String note) {
        Memory m = of(p);
        if (slot >= 1 && slot <= Power.SLOTS) m.deniedAt[slot - 1] = run;
        m.note = note == null ? "" : note;
        m.noteAt = run;
    }

    /** An ability of this player hurt somebody: what one cast does in all is counted next to its name. */
    void dealt(Player p, int slot, double damage) {
        if (slot < 1 || slot > Power.SLOTS) return;
        Memory m = of(p);
        // (long after the last hit this is a new count, however it was cast)
        if (run - m.hitAt[slot - 1] > 60) m.dealt[slot - 1] = 0;
        m.dealt[slot - 1] += damage;
        m.hitAt[slot - 1] = run;
    }

    /** Low health: the bar glows red for this many ticks. */
    void alarm(Player p, int ticks) {
        of(p).alarmUntil = run + ticks / 2;
    }

    Picture look(Player p, Power power) {
        PowerManager pm = plugin.powers();
        Memory m = of(p);
        m.seen = run;
        if (m.power != power) {
            // another power: what the old one did means nothing for this one (2.7.0: every tile flashed after a reroll)
            m.power = power;
            m.forget();
        }
        int kills = pm.kills(p);
        Combo[] keys = pm.combos(p, power);
        Skill[] skills = new Skill[power.abilityCount()];
        for (int slot = 1; slot <= skills.length; slot++) {
            int s = slot - 1;
            int need = pm.requiredKills(power, slot);
            AbilitySpec spec = pm.spec(power, slot);
            double left = 0;
            double share = 0;
            State state;
            if (kills < need) {
                state = State.LOCKED;
            } else if (!pm.abilityEnabled(power, slot)) {
                state = State.OFF;
            } else {
                left = pm.remaining(p, slot);
                state = left > 0 ? State.COOLING : State.READY;
                double total = pm.cooldownSeconds(power, slot);
                share = total > 0 ? Math.max(0, Math.min(1, left / total)) : 0;
            }
            boolean ready = state == State.READY;
            if (m.known && ready && !m.ready[s]) m.readyAt[s] = run;
            if (m.known && m.ready[s] && state == State.COOLING) {
                m.castAt[s] = run;
                // (what the first hit of this cast did a moment ago belongs to it, anything older doesn't)
                if (run - m.hitAt[s] > 1) m.dealt[s] = 0;
            }
            m.ready[s] = ready;
            skills[s] = new Skill(slot, Power.isUltimateSlot(slot), keys[s], spec, state, left, share, kills, need, run - m.readyAt[s],
                    run - m.castAt[s], run - m.deniedAt[s], m.dealt[s], run - m.hitAt[s]);
        }
        m.known = true;
        double silence = pm.silenceRemaining(p);
        m.silence = silence > 0 ? Math.max(m.silence, silence) : 0;
        boolean rebirth = pm.passiveOn(power) && power.passive().special() == com.mythicpowers.power.Passive.Special.REBIRTH;
        return new Picture(power, skills, silence, silence > 0 ? silence / m.silence : 0, run - m.noteAt < NOTE ? m.note : "",
                run < m.alarmUntil, rebirth ? pm.rebirthRemaining(p) : -1, plugin.stats().streak(p));
    }
}
