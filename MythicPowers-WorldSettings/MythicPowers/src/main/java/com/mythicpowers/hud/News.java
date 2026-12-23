package com.mythicpowers.hud;

import com.mythicpowers.MythicPowers;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.util.HSVLike;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * What a player should know that isn't about their own keys: somebody's ultimate, a kill, meteors, a lucky roll (2.7.0). It is in
 * a bar at the top of the screen for a few seconds. Until 2.6.0 it was above the hotbar, where it covered the player's cooldowns
 * right when they needed them. hud.news: hotbar puts it back there.
 */
final class News {

    /** One player's bar at the top. */
    private static final class Shown {
        final BossBar bar;
        /** The runs of the HUD task it came and goes in, and how full it is (below 0 = it drains until it goes). */
        long from;
        long until;
        double share;

        Shown(BossBar bar) {
            this.bar = bar;
        }
    }

    private final MythicPowers plugin;
    private final Map<UUID, Shown> all = new HashMap<>();
    private long run;

    News(MythicPowers plugin) {
        this.plugin = plugin;
    }

    /**
     * Shows a line at the top of a player's screen (instead of the one that is there now).
     * @param share how full the bar is, 0 to 1, or below 0 for one that drains until the line goes
     */
    void show(Player p, Component text, TextColor colour, int ticks, double share) {
        if ("hotbar".equalsIgnoreCase(plugin.getConfig().getString("hud.news", "top").trim())) {
            plugin.powers().flash(p, text, ticks);
            return;
        }
        Shown s = all.get(p.getUniqueId());
        if (s == null) {
            s = new Shown(BossBar.bossBar(text, 1f, near(colour), BossBar.Overlay.PROGRESS));
            all.put(p.getUniqueId(), s);
            p.showBossBar(s.bar);
        } else {
            s.bar.name(text);
            s.bar.color(near(colour));
        }
        s.from = run;
        s.until = run + Math.max(1, ticks / 2);
        s.share = share;
        s.bar.progress(share < 0 ? 1f : (float) Math.min(1, share));
    }

    /** Every run of the HUD task: the bars drain, and go when their time is over. */
    void next(long run) {
        this.run = run;
        Iterator<Map.Entry<UUID, Shown>> it = all.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Shown> en = it.next();
            Shown s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && run < s.until) {
                if (s.share < 0 && run % 2 == 0) s.bar.progress((float) Math.max(0, Math.min(1, (s.until - run) / (double) (s.until - s.from))));
                continue;
            }
            if (p != null) p.hideBossBar(s.bar);
            it.remove();
        }
    }

    /** The plugin stops: nothing stays on anybody's screen. */
    void clear() {
        for (Map.Entry<UUID, Shown> en : all.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) p.hideBossBar(en.getValue().bar);
        }
        all.clear();
    }

    /** The colour of a boss bar nearest to this one. */
    static BossBar.Color near(TextColor c) {
        HSVLike hsv = c.asHSV();
        if (hsv.s() < 0.22) return BossBar.Color.WHITE;
        float degrees = hsv.h() * 360;
        if (degrees < 20 || degrees >= 345) return BossBar.Color.RED;
        if (degrees < 70) return BossBar.Color.YELLOW;
        if (degrees < 165) return BossBar.Color.GREEN;
        if (degrees < 245) return BossBar.Color.BLUE;
        return degrees < 295 ? BossBar.Color.PURPLE : BossBar.Color.PINK;
    }
}
