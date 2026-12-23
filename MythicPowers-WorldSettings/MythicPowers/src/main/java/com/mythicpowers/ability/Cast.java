package com.mythicpowers.ability;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.fx.Displays;
import com.mythicpowers.power.AbilitySpec;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything an ability needs while it is running.
 * spec already contains the config overrides; fx is the visual-effect intensity (1 = normal, 2 = double).
 * dealt: the damage (HP) this cast has done to each player so far, for damage.max-per-cast (Combat.hit).
 */
public record Cast(MythicPowers plugin, Player player, Power power, AbilitySpec spec, int slot, double fx,
                   Map<UUID, Double> dealt) {

    public Cast(MythicPowers plugin, Player player, Power power, AbilitySpec spec, int slot, double fx) {
        this(plugin, player, power, spec, slot, fx, new HashMap<>());
    }

    public Theme theme() { return power.theme(); }

    public boolean ultimate() { return spec.ultimate(); }

    /** Scales an effect count by the intensity (always at least 1). Above 2.0 it grows more slowly: see Displays.amount. */
    public int n(int base) {
        return Math.max(1, (int) Math.round(base * Displays.amount(fx)));
    }

    public boolean hit(LivingEntity target, double damage) {
        return plugin.combat().hit(this, target, damage, true);
    }

    public boolean hit(LivingEntity target, double damage, boolean applyStatus) {
        return plugin.combat().hit(this, target, damage, applyStatus);
    }

    /**
     * How hard this cast may pull, push or hold somebody: 1, or 0 where nobody can hurt them (2.7.0): in a spawn or a claim that another
     * plugin protects, or a teammate. (2.10.1: also animals and villagers, so nobody drags them out of somebody's claim.)
     */
    public double grip(LivingEntity e) {
        if (plugin.combat().safe(player, e)) return 0;
        return spec.damage() <= 0 || dealt.containsKey(e.getUniqueId()) || plugin.combat().mayHurt(player, e) ? 1 : 0;
    }

    public List<LivingEntity> enemies(Location center, double radius) {
        return plugin.combat().enemies(player, center, radius);
    }

    public void sound(Location at, Sound sound, float volume, float pitch) {
        if (at.getWorld() == null) return;
        Sounds.play(at, sound, SoundCategory.PLAYERS, volume, pitch);
    }

    /** Tells the caster why it doesn't work (a few words: they are next to their bar), and returns false so no cooldown is used. */
    public boolean fail(String message) {
        if (!plugin.hud().deny(player, slot, message)) {
            plugin.powers().flash(player, Component.text("✖ " + message, NamedTextColor.RED), 30);
        }
        Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.5f);
        return false;
    }

    /**
     * An ability that has to be aimed at someone found nobody there (1.39.0). With abilities.cooldown-on-miss (the
     * default) the miss still counts as a cast: it fizzles in front of the player, says so, and returns true, so the
     * cooldown starts like after any other cast (PowerManager.cast leaves out the cast effects). With it off it is like
     * fail: no cooldown, try again.
     * @param reason what went wrong, starting small, like "no target in sight"
     */
    public boolean miss(String reason) {
        if (!plugin.getConfig().getBoolean("abilities.cooldown-on-miss", true)) {
            return fail(Character.toUpperCase(reason.charAt(0)) + reason.substring(1) + "!");
        }
        plugin.powers().castMissed();
        if (!plugin.hud().deny(player, slot, Character.toUpperCase(reason.charAt(0)) + reason.substring(1))) {
            plugin.powers().flash(player, Component.text("✖ Missed: " + reason + " (on cooldown)", NamedTextColor.RED), 30);
        }
        // a little puff of the power's light where the player aimed, and a fizzle only they hear
        Location eye = player.getEyeLocation();
        plugin.displays().burst(eye.clone().add(eye.getDirection().multiply(1.8)), theme(), 5, 0.55, 7);
        Sounds.playTo(player, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.5f, 1.6f);
        Sounds.playTo(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
        return true;
    }
}
