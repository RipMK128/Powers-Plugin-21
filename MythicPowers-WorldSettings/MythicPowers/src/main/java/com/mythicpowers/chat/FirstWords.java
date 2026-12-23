package com.mythicpowers.chat;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.fx.Sounds;
import com.mythicpowers.power.Heads;
import com.mythicpowers.power.Power;
import com.mythicpowers.power.PowerManager;
import com.mythicpowers.power.Rarity;
import com.mythicpowers.util.Clients;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The first words of a power (2.3.0): a player who has just got it hears what it thinks of that. First comes what its rarity
 * says, then something about the power they had before, then something only this power would say. The rarer it is, the
 * prouder: a VoidBorn one says that it has put out suns that deserved it more.
 * <p>
 * It says them in the chat, and on the screen piece by piece like the subtitles of a film. Only that player sees them, and it
 * is all a power ever says (from 2.3.0 to 2.5.0 players could also talk to it). The words are in the text file
 * src/main/resources/chat/first-words.js, which explains itself at the top. Lines reads it.
 */
public final class FirstWords {

    private static final String FILE = "chat/first-words.js";
    /** The rarities, from Common to VoidBorn, the way their sections in the text file are called. */
    private static final List<String> RANKS = List.of("common", "rare", "epic", "legendary", "mythic", "voidborn");
    /** The voice of each of them: the prouder, the deeper. */
    private static final float[] VOICE = {1.0f, 0.94f, 0.87f, 0.79f, 0.71f, 0.6f};
    /** They wait this many ticks: until the big title with the power's name is gone (Reveal). */
    private static final int TITLE = 84;
    /** So many letters fit next to each other on the screen, even in a small window. */
    private static final int WIDTH = 38;
    private static final Pattern BLANK = Pattern.compile("\\{([a-z]+)}");

    private final MythicPowers plugin;
    private final Lines lines = new Lines();
    /** False if the text file is missing in the jar: then no power says anything. */
    private final boolean there;
    /** The power each player lost last: the new one has something to say about it. */
    private final Map<UUID, Power> had = new HashMap<>();
    /** The lines each player has heard since they joined: the others come first. */
    private final Map<UUID, Set<String>> heard = new HashMap<>();
    /** The first words that are being said right now. */
    private final Map<UUID, Speech> speeches = new HashMap<>();

    public FirstWords(MythicPowers plugin) {
        this.plugin = plugin;
        this.there = read();
        if (!there) {
            plugin.getLogger().warning("The powers say nothing to a player who gets them: this jar has no " + FILE
                    + ". The folder src/main/resources/chat has to be on GitHub too when the jar is built.");
        }
    }

    private boolean read() {
        try (InputStream in = plugin.getResource(FILE)) {
            return in != null && lines.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException ex) {
            return false;
        }
    }

    private boolean set(String name) {
        return plugin.getConfig().getBoolean("first-words." + name, true);
    }

    /** The name of a power's own section: its name in small letters. */
    private static String id(Power power) {
        return power.displayName().toLowerCase(Locale.ROOT);
    }

    private static int rank(Power power) {
        return Math.max(0, RANKS.indexOf(power.rarity().label().toLowerCase(Locale.ROOT)));
    }

    // ------------------------------------------------------------------ what happens in the game

    /** A player loses this power, to another one or to none: the next one will have something to say about that. */
    public void lost(Player p, Power power) {
        had.put(p.getUniqueId(), power);
    }

    /** A player has just got this power (Reveal): it speaks as soon as the big title with its name is gone. */
    public void meet(Player p, Power power) {
        hush(p);
        Power old = had.remove(p.getUniqueId());
        if (!there || !set("enabled")) return;
        List<String> parts = words(p, power, old == power ? null : old);
        if (parts.isEmpty()) return;
        Speech speech = new Speech(p, power, parts);
        speeches.put(p.getUniqueId(), speech);
        speech.runTaskTimer(plugin, 1L, 1L);
    }

    /** A player left. */
    public void forget(Player p) {
        hush(p);
        had.remove(p.getUniqueId());
        heard.remove(p.getUniqueId());
    }

    /** Nothing more of a power's first words: the player left, or has another power now. */
    private void hush(Player p) {
        Speech speech = speeches.remove(p.getUniqueId());
        if (speech != null) speech.cancel();
    }

    // ------------------------------------------------------------------ the words

    /** Everything a power says to this player, one part after another. */
    private List<String> words(Player p, Power power, Power old) {
        Set<String> said = heard.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        int rank = rank(power);
        List<String> all = new ArrayList<>();
        all.add(fresh(RANKS.get(rank), "meet", said));
        if (old != null) {
            int its = rank(old);
            all.add(fresh(RANKS.get(rank), its > rank ? "meetmore" : its < rank ? "meetless" : "meetequal", said));
        }
        all.add(fresh(id(power), "meet", said));

        List<String> out = new ArrayList<>();
        for (String line : all) {
            if (line == null) continue;
            for (String part : line.split(" // ")) out.add(fill(part, p, power, old));
        }
        return out;
    }

    /** One of these lines that the player hasn't heard yet. Once they have heard them all, it starts again. */
    private String fresh(String section, String topic, Set<String> said) {
        List<String> some = lines.get(section, topic);
        if (some.isEmpty()) return null;
        List<String> left = new ArrayList<>(some);
        left.removeAll(said);
        if (left.isEmpty()) {
            some.forEach(said::remove);
            left.addAll(some);
        }
        String line = left.get(ThreadLocalRandom.current().nextInt(left.size()));
        said.add(line);
        return line;
    }

    /** The words in { } filled in. */
    private String fill(String line, Player p, Power power, Power old) {
        StringBuilder out = new StringBuilder();
        Matcher blank = BLANK.matcher(line);
        while (blank.find()) {
            String word = switch (blank.group(1)) {
                case "player" -> p.getName();
                case "power" -> power.displayName();
                case "other" -> old == null ? "" : old.displayName();
                default -> own(power, blank.group(1));
            };
            blank.appendReplacement(out, Matcher.quoteReplacement(word));
        }
        return blank.appendTail(out).toString();
    }

    /** One of a power's own words: what it calls the player (you), or a sound it makes (sound). */
    private String own(Power power, String topic) {
        List<String> some = lines.get(id(power), topic);
        return some.isEmpty() ? "" : some.get(ThreadLocalRandom.current().nextInt(some.size()));
    }

    // ------------------------------------------------------------------ saying them

    /** A piece of a sentence for the screen: something the power says, or something it does. */
    private record Piece(String text, boolean does) {}

    /** A power's first words, one after another: in the chat, and piece by piece on the screen. */
    private final class Speech extends BukkitRunnable {
        private final Player p;
        private final Power power;
        private final Deque<String> parts;
        /** What is still to come of the sentence it is saying. */
        private final Deque<Piece> pieces = new ArrayDeque<>();
        /** Ticks until the next piece. */
        private int left = TITLE;

        Speech(Player p, Power power, List<String> parts) {
            this.p = p;
            this.power = power;
            this.parts = new ArrayDeque<>(parts);
        }

        @Override
        public void run() {
            if (--left > 0) return;
            // (they may have rolled again, lost it or gone to a world without powers in the meantime)
            if (!p.isOnline() || !listens(p, power) || pieces.isEmpty() && parts.isEmpty()) {
                cancel();
                speeches.remove(p.getUniqueId(), this);
                return;
            }
            if (pieces.isEmpty()) {
                String next = parts.poll();
                say(p, power, next);
                pieces.addAll(pieces(next));
            }
            Piece piece = pieces.poll();
            if (piece == null) return;
            // long enough to read it
            left = Math.max(26, 16 + piece.text().length());
            if (set("on-screen")) {
                Component text = piece.does()
                        ? Component.text(piece.text(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true)
                        : Component.text(piece.text(), light(power));
                p.showTitle(Title.title(Component.empty(), text,
                        Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(left * 50L - 100), Duration.ofMillis(250))));
            }
        }
    }

    /** True while this player still has the power, and powers work where they are. */
    private boolean listens(Player p, Power power) {
        PowerManager pm = plugin.powers();
        return pm.get(p) == power && pm.worldEnabled(p.getWorld()) && pm.canUse(p) && !pm.isRolling(p) && set("enabled");
    }

    /** The power says this: in the chat, with its voice, and its orb moves along with the words. */
    private void say(Player p, Power power, String line) {
        // (built for this player: the icon only if they have the pack)
        try (Clients.View v = Clients.view(p)) {
            p.sendMessage(name(power).append(Component.text(" » ", NamedTextColor.DARK_GRAY)).append(text(power, line)));
        }
        if (set("sound")) {
            // every power has its own voice: deeper with every rarity, and a little different from its neighbours
            float voice = VOICE[rank(power)] + (power.ordinal() * 7 % 9 - 4) * 0.012f;
            Sounds.playTo(p, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, SoundCategory.PLAYERS, 0.8f, voice);
        }
        if (set("orb-speaks")) plugin.aura().speak(p, line.length() / 14);
    }

    /** The power's name in front of what it says. Pointing at it shows its character. */
    private Component name(Power power) {
        TextColor color = power.theme().text();
        int pride = Math.min(6, power.rarity().stars());
        TextComponent.Builder about = Component.text().append(power.rarity().display());
        List<String> nature = lines.get(id(power), "nature");
        if (!nature.isEmpty()) about.append(Component.newline()).append(Component.text(nature.get(0), NamedTextColor.GRAY));
        about.append(Component.newline())
                .append(Component.text("Pride: ", NamedTextColor.DARK_GRAY))
                .append(Component.text("■".repeat(pride) + "□".repeat(6 - pride), color));
        Component title = Clients.viewerSeesIcons()
                ? Component.empty().append(Heads.icon(power)).append(Component.text(" "))
                        .append(Component.text(power.displayName(), color).decoration(TextDecoration.BOLD, true))
                : power.title();
        return Component.empty().append(title.hoverEvent(HoverEvent.showText(about.build())));
    }

    /** What it says, in a light shade of its colour, and in between what it does (between two stars) in grey. */
    private static Component text(Power power, String line) {
        TextComponent.Builder out = Component.text();
        String[] parts = line.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (i % 2 == 0) out.append(Component.text(parts[i]));
            else out.append(Component.text("*" + parts[i] + "*", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
        }
        return out.color(light(power)).build();
    }

    /** What it says, cut into pieces that fit on the screen. */
    private static List<Piece> pieces(String line) {
        List<Piece> out = new ArrayList<>();
        String[] parts = line.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            String rest = parts[i].trim();
            while (rest.length() > WIDTH) {
                // after a sentence if there is one, else after a comma, else between two words in the middle
                int cut = after(rest, ".!?\"");
                if (cut < WIDTH / 3) cut = after(rest, ",:;");
                if (cut < WIDTH / 3) cut = rest.lastIndexOf(' ', Math.min(WIDTH, rest.length() / 2 + 4));
                if (cut <= 0) cut = WIDTH;
                out.add(new Piece(rest.substring(0, cut).trim(), i % 2 == 1));
                rest = rest.substring(cut).trim();
            }
            if (!rest.isEmpty()) out.add(new Piece(rest, i % 2 == 1));
        }
        return out;
    }

    /** The last space within the width of the screen that comes after one of these signs, or -1. */
    private static int after(String text, String signs) {
        for (int i = Math.min(WIDTH, text.length() - 1); i > 0; i--) {
            if (text.charAt(i) == ' ' && signs.indexOf(text.charAt(i - 1)) >= 0) return i;
        }
        return -1;
    }

    /** A light shade of a power's colour: everything it says is written in it. */
    private static TextColor light(Power power) {
        return TextColor.lerp(0.3f, NamedTextColor.WHITE, power.theme().text());
    }
}
