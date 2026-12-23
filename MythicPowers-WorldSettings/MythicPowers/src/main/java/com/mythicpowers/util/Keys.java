package com.mythicpowers.util;

import com.mythicpowers.power.Combo;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;

/**
 * Keybind text that each player's own game fills in with THEIR key.
 * If someone rebinds "Swap Item With Offhand" to G, they see G, not F.
 *
 * Bedrock Edition can't fill them in (through Geyser it shows "key.sneak"), and its controls differ from device to
 * device, so a Bedrock player gets the action's name instead: Sneak, Jump, Offhand (1.42.0). That happens while text is
 * built for them (Clients.view).
 */
public final class Keys {

    private Keys() {}

    /** The player's own key for this action, or for a Bedrock player its name. */
    private static Component key(String keybind, String bedrock) {
        return Clients.viewerBedrock() ? Component.text(bedrock) : Component.keybind(keybind);
    }

    public static Component offhand() {
        return key("key.swapOffhand", "Offhand");
    }

    public static Component sneak() {
        return key("key.sneak", "Sneak");
    }

    public static Component drop() {
        return key("key.drop", "Drop");
    }

    public static Component attack() {
        return key("key.attack", "Attack");
    }

    public static Component jump() {
        return key("key.jump", "Jump");
    }

    public static Component sprint() {
        return key("key.sprint", "Sprint");
    }

    /** The player's own key for hotbar slot 1-9. */
    public static Component hotbar(int number) {
        int n = Math.max(1, Math.min(9, number));
        return key("key.hotbar." + n, "Slot " + n);
    }

    /** Use Item / Place Block (right click). */
    public static Component use() {
        return key("key.use", "Use");
    }

    /** The movement keys (W, A, S, D). */
    public static Component forward() {
        return key("key.forward", "Forward");
    }

    public static Component left() {
        return key("key.left", "Left");
    }

    public static Component back() {
        return key("key.back", "Back");
    }

    public static Component right() {
        return key("key.right", "Right");
    }

    /**
     * Every key a player can choose for an ability (/power keybinds), one line each, with the player's own key names:
     * "• Hold Shift + tap F 1, 2 or 3 times". withNone adds "No key". The keybind menus, "Press a key" and /power help
     * all show this list, so it must match the keys in Combo.
     */
    public static List<Component> choices(boolean withNone) {
        List<Component> out = new ArrayList<>();
        // (Bedrock and Java 1.8 have no swap-hands key: the keys with it aren't listed for them)
        boolean swap = Clients.viewerSwapKey();
        if (swap) {
            out.add(choice(gray("Tap "), yellow(offhand()), gray(" 1, 2 or 3 times")));
            out.add(choice(gray("Hold "), yellow(sneak()), gray(" + tap "), yellow(offhand()), gray(" 1, 2 or 3 times")));
        }
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + a hotbar key, "), yellow(hotbar(1)), gray(" to "), yellow(hotbar(9))));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + scroll the mouse wheel "), word("up"), gray(" or "), word("down")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + "), yellow(drop()), gray(" (drop)")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + "), yellow(attack()), gray(" at the air")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + "), yellow(use()), gray(" at the air, holding an item")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + "), yellow(jump()), gray(" (jump)")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + "), yellow(sprint()), gray(" (sprint)")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + double-tap "), yellow(forward()), gray(", "), yellow(left()),
                gray(", "), yellow(back()), gray(" or "), yellow(right())));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" + double-click at the air:")));
        out.add(more(yellow(attack()), gray(" or "), yellow(use())));
        out.add(choice(gray("Tap "), yellow(sneak()), gray(" 2 or 3 times")));
        out.add(choice(gray("Hold "), yellow(sneak()), gray(" for 1 second, standing still")));
        // (2.7.0: in short lines. This was one so long that it didn't fit on a small screen)
        if (swap) {
            out.add(choice(gray("Hold "), yellow(sprint()), gray(" + "), yellow(offhand()), gray(", "), yellow(drop()), gray(", a hotbar key,")));
        } else {
            out.add(choice(gray("Hold "), yellow(sprint()), gray(" + "), yellow(drop()), gray(", a hotbar key,")));
        }
        out.add(more(gray("the mouse wheel, "), yellow(attack()), gray(" or "), yellow(use())));
        out.add(choice(gray("Double-tap "), yellow(left()), gray(", "), yellow(back()), gray(" or "), yellow(right()), gray(" (a dash)")));
        out.add(choice(gray("Double-tap "), yellow(jump()), gray(" or "), yellow(sprint())));
        if (withNone) out.add(choice(gray("No key: type "), Component.text("/power cast", NamedTextColor.YELLOW)));
        return out;
    }

    /** choices() as one block for a hover in chat, with a title and the way to use any other key. */
    public static Component choicesHover() {
        TextComponent.Builder b = Component.text()
                .append(Component.text("Keys you can choose:", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true));
        for (Component c : choices(true)) b.append(Component.newline()).append(c);
        b.append(Component.newline())
                .append(gray("Any other key (like R): put one of these"))
                .append(Component.newline())
                .append(gray("controls on it in Options → Controls → Key Binds."))
                .append(Component.newline()).append(Component.newline())
                .append(Component.text("Click to open your keybinds", NamedTextColor.YELLOW));
        return b.build();
    }

    /** One line of choices(): a bullet, then the parts. */
    private static Component choice(Component... parts) {
        TextComponent.Builder b = Component.text().append(Component.text("• ", NamedTextColor.DARK_GRAY));
        for (Component part : parts) b.append(part);
        return b.build();
    }

    /** The rest of the line before it. */
    private static Component more(Component... parts) {
        TextComponent.Builder b = Component.text().append(Component.text("   "));
        for (Component part : parts) b.append(part);
        return b.build();
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY);
    }

    private static Component yellow(Component key) {
        return key.color(NamedTextColor.YELLOW);
    }

    private static Component word(String text) {
        return Component.text(text, NamedTextColor.YELLOW);
    }

    private static final String[] SUPER = {"", "", "²", "³"};
    private static final String[] TIMES = {"", "", " ×2", " ×3"};

    private static int taps(Combo combo) {
        return Math.max(1, Math.min(3, combo.taps()));
    }

    /**
     * The key a combo presses: the player's own swap-offhand, drop, attack, use, sneak, jump, sprint, movement or
     * hotbar key, or the mouse wheel.
     */
    private static Component key(Combo combo) {
        return switch (combo.key()) {
            case DROP -> drop();
            case ATTACK -> attack();
            case USE -> use();
            case SNEAK -> sneak();
            case JUMP -> jump();
            case SPRINT -> sprint();
            case FORWARD -> forward();
            case LEFT -> left();
            case BACK -> back();
            case RIGHT -> right();
            case SCROLL_UP -> Component.text("Scroll ↑");
            case SCROLL_DOWN -> Component.text("Scroll ↓");
            case HOTBAR -> hotbar(combo.hotbar());
            case SNEAK_HOLD -> Component.text("Hold ").append(sneak()).append(Component.text(" 1s"));
            default -> offhand();
        };
    }

    /** The key held with a combo: Shift, the sprint key, or null for none. */
    private static Component modifier(Combo combo) {
        if (combo.sneak()) return sneak();
        if (combo.sprint()) return sprint();
        return null;
    }

    /** "⇧" for Shift, "⌃" for the sprint key, "" for none (the compact HUD). Bedrock players: "Sneak+", "Sprint+". */
    private static String modifierMark(Combo combo) {
        boolean words = Clients.viewerBedrock();
        if (combo.sneak()) return words ? "Sneak+" : "⇧";
        if (combo.sprint()) return words ? "Sprint+" : "⌃";
        return "";
    }

    /**
     * e.g. [F], [Shift + F], [Shift + F ×2], [Shift + Q], [Shift + Left Button], [Shift ×2], [Shift + Space],
     * [Shift + Left Control], [Shift + 4], [Shift + Right Button], [Shift + Scroll ↓], [Shift + W ×2], [A ×2],
     * [Space ×2], [no key].
     */
    public static Component combo(Combo combo, TextColor color) {
        Component inner;
        if (combo.key() == Combo.Key.NONE) {
            inner = Component.text("no key", color);
        } else {
            TextComponent.Builder b = Component.text();
            Component mod = modifier(combo);
            if (mod != null) b.append(mod).append(Component.text(" + "));
            b.append(key(combo));
            if (taps(combo) > 1) b.append(Component.text(TIMES[taps(combo)]));
            inner = b.build().color(color);
        }
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(inner)
                .append(Component.text("]", NamedTextColor.DARK_GRAY));
    }

    /**
     * Tiny version for the compact HUD: F, ⇧F, F², ⇧F², ⇧F³, ⇧Q, ⇧Click, ⇧Click², ⇧RClick, ⇧⇧, ⇧⇧⇧, ⇧Hold, ⇧Space,
     * ⇧Left Control, ⇧4, ⇧Scroll↓, ⇧W², A², Space², ⌃F, ⌃Q, ⌃Click, ⌃4, ⌃Scroll↑ (⌃ = the sprint key), and ⌨ for no key.
     */
    public static Component shortCombo(Combo combo, TextColor color) {
        TextComponent.Builder b = Component.text();
        String mod = modifierMark(combo);
        String times = taps(combo) > 1 ? SUPER[taps(combo)] : "";
        // Bedrock players get words (Sneak+Jump, Jump², Sneak²): their game has no keys to show
        boolean words = Clients.viewerBedrock();
        switch (combo.key()) {
            case NONE -> b.append(Component.text(words ? "/cast" : "⌨"));
            case ATTACK -> b.append(Component.text(mod + (words ? "Attack" : "Click") + times));
            case USE -> b.append(Component.text(mod + (words ? "Use" : "RClick") + times));
            case SCROLL_UP -> b.append(Component.text(mod + "Scroll↑"));
            case SCROLL_DOWN -> b.append(Component.text(mod + "Scroll↓"));
            case SNEAK -> b.append(Component.text(words ? "Sneak" + SUPER[Math.max(2, taps(combo))]
                    : "⇧".repeat(Math.max(2, taps(combo)))));
            case SNEAK_HOLD -> b.append(Component.text(words ? "Hold Sneak" : "⇧Hold"));
            default -> {
                b.append(Component.text(mod));
                b.append(key(combo));
                b.append(Component.text(times));
            }
        }
        return b.build().color(color);
    }

    /**
     * Full sentence for menus and chat, e.g. "Hold Shift and double-tap F", "Double-tap Shift", or "Type /power cast 3"
     * for no key.
     */
    public static Component howTo(Combo combo, int slot, TextColor color) {
        if (combo.key() == Combo.Key.NONE) {
            return Component.text("Type ", NamedTextColor.GRAY).append(Component.text("/power cast " + slot, color));
        }
        if (combo.key() == Combo.Key.SNEAK_HOLD) {
            return Component.text("Hold ", NamedTextColor.GRAY).append(sneak().color(color))
                    .append(Component.text(" for 1 second, standing still", NamedTextColor.GRAY));
        }
        Component mod = modifier(combo);
        Component hold = mod == null ? Component.empty()
                : Component.text("Hold ", NamedTextColor.GRAY).append(mod.color(color)).append(Component.text(" and ", NamedTextColor.GRAY));
        if (combo.key() == Combo.Key.SCROLL_UP || combo.key() == Combo.Key.SCROLL_DOWN) {
            return hold.append(Component.text(mod == null ? "Scroll the mouse wheel " : "scroll the mouse wheel ", NamedTextColor.GRAY))
                    .append(Component.text(combo.key() == Combo.Key.SCROLL_UP ? "up" : "down", color));
        }
        boolean click = combo.key() == Combo.Key.ATTACK || combo.key() == Combo.Key.USE;
        String tap = switch (taps(combo)) {
            case 2 -> click ? "double-click " : "double-tap ";
            case 3 -> "triple-tap ";
            default -> "press ";
        };
        Component key = key(combo).color(color);
        Component where = click ? Component.text(" at the air", NamedTextColor.GRAY) : Component.empty();
        if (mod == null) {
            String first = Character.toUpperCase(tap.charAt(0)) + tap.substring(1);
            return Component.text(first, NamedTextColor.GRAY).append(key).append(where);
        }
        return hold.append(Component.text(tap, NamedTextColor.GRAY)).append(key).append(where);
    }
}
