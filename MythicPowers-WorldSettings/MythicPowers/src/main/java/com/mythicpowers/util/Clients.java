package com.mythicpowers.util;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * What each player's game can show (1.42.0). The server runs Paper 1.21.11, but players can join with other Java
 * versions (through the ViaVersion and ViaBackwards plugins) or on Bedrock Edition: phones, consoles and Windows
 * (through Geyser and Floodgate). A few things MythicPowers uses don't exist in their game:
 *  - display entities, which every effect is made of (the light, the orbs, the reel): Java before 1.19.4 gets
 *    full-size blocks and armor stands instead, and Bedrock shows the floating orbs not at all and every panel of
 *    light as a square. Those players see particles instead (fx.ParticleView), and their roll plays on the screen
 *    (gui.TitleRoll).
 *  - the plugin's own icons inside text (the bar above the hotbar, chat): only a player who has the MythicPowers
 *    Resource Pack sees them (fx.SoundPack tells who that is). The others get the power's symbol instead (Heads.icon).
 *  - the swap-hands key (F): Bedrock and Java 1.8 don't have it. They start with other keys (controls.bedrock-keys).
 *  - key names inside text (Keys): Bedrock shows "key.sneak", so its players get words (Sneak, Jump).
 *
 * Players are told apart with Floodgate or Geyser (Bedrock) and ViaVersion (the Java version), asked by name, so
 * MythicPowers needs none of them to be built or run. Without ViaVersion every Java player has the server's version.
 * With Floodgate only on a proxy (BungeeCord, Velocity), its players are still found by their ids.
 */
public final class Clients {

    /** Protocol numbers (ViaVersion's): the first Java version with the swap-hands key, fonts in text, display entities. */
    private static final int V1_9 = 107;
    private static final int V1_16 = 735;
    private static final int V1_19_4 = 762;
    private static final int V1_20 = 763;

    /** What MythicPowers found out about one player's game. protocol -1 = the server's own version (or unknown). */
    private record Game(boolean bedrock, int protocol, String version) {}

    private static final Map<UUID, Game> GAMES = new ConcurrentHashMap<>();
    /** Who the text being built right now is for (see view). */
    private static final ThreadLocal<Player> VIEWER = new ThreadLocal<>();
    /** Who has the MythicPowers Resource Pack with the orbs and icons in it (2.1.0: SoundPack knows; nobody until it runs). */
    private static volatile Predicate<Player> pack = p -> false;

    private Clients() {}

    /** Tells this class who has the resource pack (see seesIcons). */
    public static void packIs(Predicate<Player> has) {
        pack = has;
    }

    // ------------------------------------------------------------------ what a player's game can do

    /** True for a player on Bedrock Edition (joined through Geyser). */
    public static boolean bedrock(Player p) {
        return game(p).bedrock();
    }

    /** True if the player's game shows display entities (Java 1.19.4 or newer). */
    public static boolean seesDisplays(Player p) {
        Game g = game(p);
        return !g.bedrock() && (g.protocol() < 0 || g.protocol() >= V1_19_4);
    }

    /**
     * True if the player sees MythicPowers' own icons inside text (2.1.0): they have the resource pack, and their game can
     * use its font (Bedrock, and Java 1.16 or newer).
     */
    public static boolean seesIcons(Player p) {
        if (!pack.test(p)) return false;
        Game g = game(p);
        return g.bedrock() || g.protocol() < 0 || g.protocol() >= V1_16;
    }

    /** True if the player's game can draw the skill bar above the hotbar out of the pack's font (2.7.0; Java 1.20 or newer). */
    public static boolean seesTiles(Player p) {
        Game g = game(p);
        return !g.bedrock() && (g.protocol() < 0 || g.protocol() >= V1_20);
    }

    /** Languages without capital letters, or with letters the skill bar has no pictures of (see shortKeys). */
    private static final java.util.Set<String> NO_CAPITALS = java.util.Set.of("ar", "fa", "he", "iw", "hi", "hy", "ja", "ka", "kn", "ko", "lzh", "ta", "th",
            "yi", "ji", "zh");

    /**
     * True if the names of keys have capital letters in the player's language, so that the skill bar can make them short: Button 4
     * is B4 there. Everybody else reads what the keys usually are.
     */
    public static boolean shortKeys(Player p) {
        java.util.Locale l = p.locale();
        return l == null || !NO_CAPITALS.contains(l.getLanguage());
    }

    /** True if the player's game has the swap-hands key, F (Java 1.9 or newer). */
    public static boolean hasSwapKey(Player p) {
        Game g = game(p);
        return !g.bedrock() && (g.protocol() < 0 || g.protocol() >= V1_9);
    }

    /** "Bedrock Edition (through Geyser)", "Java 1.20-1.20.1" or "Java, the server's version". */
    public static String describe(Player p) {
        Game g = game(p);
        if (g.bedrock()) return "Bedrock Edition (through Geyser)";
        if (g.protocol() < 0) return "Java, the server's version";
        return "Java " + (g.version() != null && !g.version().isBlank() ? g.version() : "(protocol " + g.protocol() + ")");
    }

    /**
     * True if MythicPowers changes something for this player's game: Bedrock, or Java before 1.19.4 (of the things above,
     * display entities are the newest).
     */
    public static boolean adapted(Player p) {
        return !seesDisplays(p);
    }

    /** Forgets a player who left (they may come back with another game). */
    public static void forget(Player p) {
        GAMES.remove(p.getUniqueId());
    }

    private static Game game(Player p) {
        return GAMES.computeIfAbsent(p.getUniqueId(), Clients::ask);
    }

    private static Game ask(UUID id) {
        boolean bedrock = askBedrock(id);
        int protocol = -1;
        String version = null;
        try {
            Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
            Object api = via.getMethod("getAPI").invoke(null);
            Class<?> apiType = Class.forName("com.viaversion.viaversion.api.ViaAPI");
            Object pv = apiType.getMethod("getPlayerProtocolVersion", UUID.class).invoke(api, id);
            if (pv != null) {
                Class<?> pvType = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
                Object number = pvType.getMethod("getVersion").invoke(pv);
                if (number instanceof Integer n && n > 0) {
                    protocol = n;
                    version = String.valueOf(pvType.getMethod("getName").invoke(pv));
                }
            }
        } catch (Throwable ignored) {
            // no ViaVersion (or one without this API): every Java player has the server's version
        }
        return new Game(bedrock, protocol, version);
    }

    /** Floodgate first, then Geyser; without either, Floodgate's own player ids (all zeros in front) give them away. */
    private static boolean askBedrock(UUID id) {
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object floodgate = api.getMethod("getInstance").invoke(null);
            if (floodgate != null && Boolean.TRUE.equals(api.getMethod("isFloodgatePlayer", UUID.class).invoke(floodgate, id))) {
                return true;
            }
        } catch (Throwable ignored) {
            // no Floodgate on this server
        }
        try {
            Class<?> api = Class.forName("org.geysermc.geyser.api.GeyserApi");
            Object geyser = api.getMethod("api").invoke(null);
            if (geyser != null && Boolean.TRUE.equals(api.getMethod("isBedrockPlayer", UUID.class).invoke(geyser, id))) {
                return true;
            }
        } catch (Throwable ignored) {
            // no Geyser on this server
        }
        // Floodgate on a proxy: its players' ids are 0 then their Xbox id, which no Java account can have
        return id.getMostSignificantBits() == 0L;
    }

    // ------------------------------------------------------------------ text built for one player

    /**
     * Builds text for this player: while the view is open, key names (Keys) and the powers' icons (Heads.icon) come out
     * the way their game can show them. Use it as try (Clients.View v = Clients.view(p)) { ... }. null (the console)
     * keeps the normal text, with symbols for the icons.
     */
    public static View view(Player p) {
        Player before = VIEWER.get();
        VIEWER.set(p);
        return new View(before);
    }

    /** An open view (see view): closing it goes back to whoever the text was for before. */
    public static final class View implements AutoCloseable {
        private final Player before;

        private View(Player before) {
            this.before = before;
        }

        @Override
        public void close() {
            if (before == null) VIEWER.remove();
            else VIEWER.set(before);
        }
    }

    /** True while text is built for a Bedrock player (see view): key names are written out as words. */
    public static boolean viewerBedrock() {
        Player p = VIEWER.get();
        return p != null && bedrock(p);
    }

    /**
     * True while text is built for a player who sees MythicPowers' own icons in it (see view and seesIcons). False for text
     * that is for nobody in particular: somebody without the pack would see an empty box in it.
     */
    public static boolean viewerSeesIcons() {
        Player p = VIEWER.get();
        return p != null && seesIcons(p);
    }

    /** False while text is built for a player who has no swap-hands key (see view). */
    public static boolean viewerSwapKey() {
        Player p = VIEWER.get();
        return p == null || hasSwapKey(p);
    }
}
