package com.mythicpowers.power;

import java.util.Locale;

/**
 * One way to cast an ability: a key, maybe while holding Shift, maybe tapped more than once. Every player picks one
 * for each of their abilities with /power keybinds (or /power -> Controls); controls.layout gives the ones everybody
 * starts with.
 *
 * These are all the keys a server can see: Minecraft only tells it when a player swaps hands, drops an item, clicks,
 * uses an item, picks a hotbar slot (with a number key or the mouse wheel) or presses a movement key (forward, back,
 * left, right, sneak, jump, sprint), never which other keys they press. A player can still move "Swap Item With
 * Offhand", "Drop Selected Item", a movement key, "Attack/Destroy", "Use Item" or a "Hotbar Slot" to any key or mouse
 * button in their own Minecraft controls, so any key works; the menus and the HUD show their own keys. "Press a key"
 * in /power keybinds saves whichever of these a player presses (KeyCapture).
 *
 * The names are saved in each player's data, so never rename one.
 */
public enum Combo {
    SHIFT_F(Key.SWAP, true, 1),
    SHIFT_F2(Key.SWAP, true, 2),
    SHIFT_F3(Key.SWAP, true, 3),
    F(Key.SWAP, false, 1),
    F2(Key.SWAP, false, 2),
    F3(Key.SWAP, false, 3),
    /** The drop key while sneaking. Only works while holding an item (with an empty hand the game sends nothing). */
    SHIFT_Q(Key.DROP, true, 1),
    /** A left click at the air while sneaking (hitting a mob or a player doesn't count). */
    SHIFT_CLICK(Key.ATTACK, true, 1),
    /** Tapping the sneak key twice quickly. */
    DOUBLE_SHIFT(Key.SNEAK, false, 2),
    /** The jump key while sneaking (the player jumps too). */
    SHIFT_JUMP(Key.JUMP, true, 1),
    /** The sprint key while sneaking (you can't sprint while sneaking, so it does nothing else). */
    SHIFT_SPRINT(Key.SPRINT, true, 1),
    /**
     * A hotbar key (1-9) while sneaking. That key then casts instead of picking the slot while the player sneaks.
     * Scrolling onto that slot while sneaking casts too (the server can't tell the two apart), and it does nothing
     * while that slot is already the selected one (the game sends nothing then).
     */
    SHIFT_1(Key.HOTBAR, true, 1, 1),
    SHIFT_2(Key.HOTBAR, true, 1, 2),
    SHIFT_3(Key.HOTBAR, true, 1, 3),
    SHIFT_4(Key.HOTBAR, true, 1, 4),
    SHIFT_5(Key.HOTBAR, true, 1, 5),
    SHIFT_6(Key.HOTBAR, true, 1, 6),
    SHIFT_7(Key.HOTBAR, true, 1, 7),
    SHIFT_8(Key.HOTBAR, true, 1, 8),
    SHIFT_9(Key.HOTBAR, true, 1, 9),

    // 1.24.0: more keys
    /**
     * A right click at the air while sneaking. Only while holding an item (with an empty hand the game sends nothing),
     * and the item isn't used (no eating or throwing). Right clicks on blocks still place and open things.
     */
    SHIFT_USE(Key.USE, true, 1),
    /**
     * The mouse wheel while sneaking: up moves the hotbar left, down moves it right. The selected slot stays where it
     * is. A hotbar key next to the selected slot looks the same to the server, so it counts as a scroll too while
     * sneaking (unless that hotbar key casts something itself).
     */
    SHIFT_SCROLL_UP(Key.SCROLL_UP, true, 1),
    SHIFT_SCROLL_DOWN(Key.SCROLL_DOWN, true, 1),
    /** Tapping the sneak key three times quickly. (Next to DOUBLE_SHIFT, a double-tap waits a moment for a third.) */
    TRIPLE_SHIFT(Key.SNEAK, false, 3),
    /** Double-tapping a movement key while sneaking (you only shuffle a little). */
    SHIFT_FORWARD2(Key.FORWARD, true, 2),
    SHIFT_LEFT2(Key.LEFT, true, 2),
    SHIFT_BACK2(Key.BACK, true, 2),
    SHIFT_RIGHT2(Key.RIGHT, true, 2),
    /**
     * Double-tapping a movement key: a dash, like in many games. Not forward: double-tapping forward is how you sprint.
     * It can go off while strafing quickly in a fight.
     */
    DOUBLE_LEFT(Key.LEFT, false, 2),
    DOUBLE_BACK(Key.BACK, false, 2),
    DOUBLE_RIGHT(Key.RIGHT, false, 2),
    /** Double-tapping jump (you jump; the second tap usually happens in the air). */
    DOUBLE_JUMP(Key.JUMP, false, 2),
    /** Double-tapping sprint (it does nothing else). */
    DOUBLE_SPRINT(Key.SPRINT, false, 2),

    // 1.25.0: the sprint key (Ctrl) as a second modifier, like Shift, plus double clicks and holding Shift.
    // The sprint key counts while it is held down and Shift isn't. With "toggle sprint" on in the game's controls the
    // game reports it as held the whole time sprinting is toggled on.
    /** F while holding the sprint key. F on its own still does what it did. */
    SPRINT_F(Key.SWAP, false, true, 1, 0),
    /** Q while holding the sprint key and an item. (Normally that drops the whole stack; this casts instead.) */
    SPRINT_Q(Key.DROP, false, true, 1, 0),
    /** A left click at the air while holding the sprint key. */
    SPRINT_CLICK(Key.ATTACK, false, true, 1, 0),
    /** A right click at the air while holding the sprint key and an item (the item isn't used). */
    SPRINT_USE(Key.USE, false, true, 1, 0),
    /** The mouse wheel while holding the sprint key (the selected slot stays where it is). */
    SPRINT_SCROLL_UP(Key.SCROLL_UP, false, true, 1, 0),
    SPRINT_SCROLL_DOWN(Key.SCROLL_DOWN, false, true, 1, 0),
    /** A hotbar key (1-9) while holding the sprint key: it casts instead of picking the slot. */
    SPRINT_1(Key.HOTBAR, false, true, 1, 1),
    SPRINT_2(Key.HOTBAR, false, true, 1, 2),
    SPRINT_3(Key.HOTBAR, false, true, 1, 3),
    SPRINT_4(Key.HOTBAR, false, true, 1, 4),
    SPRINT_5(Key.HOTBAR, false, true, 1, 5),
    SPRINT_6(Key.HOTBAR, false, true, 1, 6),
    SPRINT_7(Key.HOTBAR, false, true, 1, 7),
    SPRINT_8(Key.HOTBAR, false, true, 1, 8),
    SPRINT_9(Key.HOTBAR, false, true, 1, 9),
    /** Two quick left clicks at the air while sneaking. (Next to SHIFT_CLICK, one click waits a moment for a second.) */
    SHIFT_CLICK2(Key.ATTACK, true, 2),
    /** Two quick right clicks at the air while sneaking and holding an item. Holding the button down counts too. */
    SHIFT_USE2(Key.USE, true, 2),
    /** Holding the sneak key for a second without walking. */
    HOLD_SHIFT(Key.SNEAK_HOLD, false, 1),

    /** No key: the ability is only cast with /power cast. */
    NONE(Key.NONE, false, 0);

    /**
     * The key a combo uses: Swap Item With Offhand (F), Drop Selected Item (Q), Attack (left click), Use Item (right
     * click), Sneak (Shift), Jump (Space), Sprint (Ctrl), Walk Forwards / Left / Backwards / Right (W, A, S, D), the mouse
     * wheel, a hotbar key (1-9), holding Sneak, or none.
     */
    public enum Key { SWAP, DROP, ATTACK, SNEAK, JUMP, SPRINT, HOTBAR, USE, FORWARD, BACK, LEFT, RIGHT, SCROLL_UP, SCROLL_DOWN,
        SNEAK_HOLD, NONE }

    private final Key key;
    private final boolean sneak;
    /** True = the sprint key (Ctrl) is held with it, instead of Shift. */
    private final boolean sprint;
    private final int taps;
    /** HOTBAR: which hotbar key (1-9). 0 for every other key. */
    private final int hotbar;

    Combo(Key key, boolean sneak, int taps) {
        this(key, sneak, false, taps, 0);
    }

    Combo(Key key, boolean sneak, int taps, int hotbar) {
        this(key, sneak, false, taps, hotbar);
    }

    Combo(Key key, boolean sneak, boolean sprint, int taps, int hotbar) {
        this.key = key;
        this.sneak = sneak;
        this.sprint = sprint;
        this.taps = taps;
        this.hotbar = hotbar;
    }

    public Key key() { return key; }
    public boolean sneak() { return sneak; }
    public boolean sprint() { return sprint; }
    public int taps() { return taps; }
    public int hotbar() { return hotbar; }

    /**
     * The combo for this key, with or without Shift (never the sprint key), tapped this many times. Null if there is no
     * such combo.
     */
    public static Combo of(Key key, boolean sneak, int taps) {
        for (Combo c : values()) {
            if (c.key == key && c.sneak == sneak && !c.sprint && c.taps == taps && c.hotbar == 0) return c;
        }
        return null;
    }

    /** This key (F, Q, a click or the mouse wheel) once while holding the sprint key. Null if there is no such combo. */
    public static Combo sprintOf(Key key) {
        for (Combo c : values()) {
            if (c.key == key && c.sprint && c.taps == 1 && c.hotbar == 0) return c;
        }
        return null;
    }

    /** Shift + this hotbar key (1-9). Null for any other number. */
    public static Combo hotbar(int number) {
        for (Combo c : values()) {
            if (c.key == Key.HOTBAR && c.hotbar == number && !c.sprint) return c;
        }
        return null;
    }

    /** The sprint key + this hotbar key (1-9). Null for any other number. */
    public static Combo sprintHotbar(int number) {
        for (Combo c : values()) {
            if (c.key == Key.HOTBAR && c.hotbar == number && c.sprint) return c;
        }
        return null;
    }

    /** The swap key (F) tapped this many times (1-3), with or without Shift. */
    public static Combo swap(boolean sneak, int taps) {
        int t = Math.max(1, Math.min(3, taps));
        for (Combo c : values()) {
            if (c.key == Key.SWAP && c.sneak == sneak && !c.sprint && c.taps == t) return c;
        }
        return sneak ? SHIFT_F : F;
    }

    /**
     * The most taps of the swap key these combos use with (or without) Shift. 0 = the key isn't used like that.
     * (Sprint + F is a key of its own and doesn't count.)
     */
    public static int maxTaps(Combo[] combos, boolean sneak) {
        int max = 0;
        for (Combo c : combos) {
            if (c.key == Key.SWAP && c.sneak == sneak && !c.sprint) max = Math.max(max, c.taps);
        }
        return max;
    }

    /** Which ability (1-based) this many taps of the swap key cast: the exact count, else the closest lower one. 0 = none. */
    public static int slotFor(Combo[] combos, boolean sneak, int taps) {
        int best = 0, bestTaps = 0;
        for (int i = 0; i < combos.length; i++) {
            Combo c = combos[i];
            if (c.key != Key.SWAP || c.sneak != sneak || c.sprint || c.taps > taps) continue;
            if (c.taps > bestTaps) {
                bestTaps = c.taps;
                best = i + 1;
            }
        }
        return best;
    }

    /** Which ability (1-based) is cast with this combo. 0 = none. */
    public static int slotOf(Combo[] combos, Combo combo) {
        if (combo == NONE) return 0;
        for (int i = 0; i < combos.length; i++) {
            if (combos[i] == combo) return i + 1;
        }
        return 0;
    }

    /** Reads combos saved with format(), for a power with this many abilities. Null if they don't fit. */
    public static Combo[] parse(String raw, int count) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(",");
        if (parts.length != count) return null;
        Combo[] out = new Combo[count];
        for (int i = 0; i < count; i++) {
            try {
                out[i] = valueOf(parts[i].trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
            // one key never casts two abilities
            for (int j = 0; j < i; j++) {
                if (out[i] != NONE && out[j] == out[i]) return null;
            }
        }
        return out;
    }

    /** How a player's own keys are saved: "SHIFT_F,SHIFT_F2,F2". */
    public static String format(Combo[] combos) {
        StringBuilder b = new StringBuilder();
        for (Combo c : combos) {
            if (b.length() > 0) b.append(',');
            b.append(c.name());
        }
        return b.toString();
    }
}
