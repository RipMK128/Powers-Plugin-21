package com.mythicpowers.gui;

import org.bukkit.entity.Player;

/**
 * One power roll being shown to a player (RollManager keeps one per player). The power itself is already decided
 * and saved before it starts; the animation only shows it. roll.style picks which one plays: ReelSession (the Cards of
 * Fate, the default since 1.44.0, or the Reel of Fate), AwakeningSession or RollSession (the classic wheel).
 */
interface RollAnimation {

    /** Faces the player toward open space, builds the scene and starts ticking. */
    void begin();

    /** Stops ticking (safe to call more than once). */
    void stop();

    /** Removes everything it put in the world and gives the player's screen back (boss bar, sky). */
    void cleanup();

    Player player();

    /** The player asked to skip (they sneaked, roll.skippable): jump to the end. */
    void skip();

    /**
     * The player clicked while rolling (1.43.0, roll.interactive): the Reel of Fate pulls its lever or stops the reel,
     * the Cards of Fate pick a card. The other rolls play by themselves and ignore it.
     */
    default void press() {
    }
}
