package com.mythicpowers.fx;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Every sound MythicPowers plays goes through here (1.41.0). MythicPowers has its own sound for each one, made from
 * scratch for it (sounds/generate-sounds.js makes them while the jar is built) and sent to players in a resource pack
 * (SoundPack). The code still names a sound by the Minecraft sound whose job it does (Sound.BLOCK_BEACON_ACTIVATE is
 * "a power coming on"), and this class plays MythicPowers' own one in its place: mythicpowers:block.beacon.activate.
 * <p>
 * A player who doesn't have the pack (they said no, it couldn't be downloaded, or it is still loading) hears the
 * Minecraft sound instead, or nothing (sounds.fallback). With sounds.enabled off, or a jar built without its sounds,
 * everyone hears Minecraft's sounds like before 1.41.0. Bedrock players (through Geyser) get the Bedrock version of
 * the pack from Geyser and hear the same sounds (sounds.bedrock).
 */
public final class Sounds {

    private static volatile SoundPack pack;

    private Sounds() {
    }

    static void use(SoundPack soundPack) {
        pack = soundPack;
    }

    /** Everyone near the place hears it (like World.playSound): up to 16 blocks away, or 16 times the volume above 1. */
    public static void play(Location at, Sound sound, SoundCategory category, float volume, float pitch) {
        World world = at.getWorld();
        if (world == null) return;
        SoundPack p = pack;
        if (p == null || !p.active()) {
            world.playSound(at, sound, category, volume, pitch);
            return;
        }
        String key = p.custom(sound);
        double range = 16.0 * Math.max(1.0, volume);
        double reach = range * range;
        for (Player player : world.getPlayers()) {
            if (player.getLocation().distanceSquared(at) > reach) continue;
            send(p, player, at, sound, key, category, volume, pitch);
        }
    }

    /** Everyone near the place hears it (see above), as a "master" sound. */
    public static void play(Location at, Sound sound, float volume, float pitch) {
        play(at, sound, SoundCategory.MASTER, volume, pitch);
    }

    /** Only this player hears it, coming from that place (like Player.playSound). */
    public static void playTo(Player player, Location at, Sound sound, SoundCategory category, float volume, float pitch) {
        SoundPack p = pack;
        if (p == null || !p.active()) {
            player.playSound(at, sound, category, volume, pitch);
            return;
        }
        send(p, player, at, sound, p.custom(sound), category, volume, pitch);
    }

    /** Only this player hears it, coming from that place, as a "master" sound. */
    public static void playTo(Player player, Location at, Sound sound, float volume, float pitch) {
        playTo(player, at, sound, SoundCategory.MASTER, volume, pitch);
    }

    /** Only this player hears it, where they stand. */
    public static void playTo(Player player, Sound sound, SoundCategory category, float volume, float pitch) {
        playTo(player, player.getLocation(), sound, category, volume, pitch);
    }

    /** Only this player hears it, where they stand, as a "master" sound. */
    public static void playTo(Player player, Sound sound, float volume, float pitch) {
        playTo(player, player.getLocation(), sound, SoundCategory.MASTER, volume, pitch);
    }

    /**
     * MythicPowers' own sound for a player with the pack. Without it: Minecraft's sound, or nothing (sounds.fallback).
     * A sound the pack has nothing for (key null) is always Minecraft's. A Bedrock player (through Geyser) hears it by
     * its Bedrock name, which the Bedrock pack defines (see SoundPack.bedrockName).
     */
    private static void send(SoundPack p, Player player, Location at, Sound sound, String key, SoundCategory category,
                             float volume, float pitch) {
        if (key == null) {
            player.playSound(at, sound, category, volume, pitch);
        } else if (p.bedrock(player)) {
            if (p.bedrockSounds()) player.playSound(at, SoundPack.bedrockName(key), category, volume, pitch);
            else if (p.fallbackVanilla()) player.playSound(at, sound, category, volume, pitch);
        } else if (p.has(player)) {
            player.playSound(at, key, category, volume, pitch);
        } else if (p.fallbackVanilla()) {
            player.playSound(at, sound, category, volume, pitch);
        }
    }
}
