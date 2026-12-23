package com.mythicpowers.fx;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.hud.HudFont;
import com.mythicpowers.util.Clients;
import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The MythicPowers Resource Pack: every power's own orb and every icon (2.1.0, see Heads), and every sound the plugin plays
 * (1.41.0, see Sounds). All of it is made for MythicPowers while the jar is built (sounds/orbs.html and
 * sounds/generate-sounds.js) and kept inside the jar. Players get the pack when they join, and their game asks them once
 * (sounds.prompt).
 * <p>
 * The ways it can reach a player (see Way): the owner's own link, the GitHub Releases page this jar came from, the game's
 * own port (2.1.0, see GamePort: nothing else has to be open) and a port of its own (sounds.port). sounds.pack-host says
 * which of them comes first:
 * <ul>
 *     <li>auto: GitHub, if the very same pack is there (checked at every start), otherwise this server</li>
 *     <li>github: that Releases page</li>
 *     <li>self: this server, through the game's own port, or sounds.port where that doesn't work</li>
 *     <li>url: the owner's own link (sounds.url)</li>
 *     <li>none: no pack at all. Every orb is a small star then, and every sound Minecraft's</li>
 * </ul>
 * When a player's game can't download it one way, it gets the next one at once, and a way that worked for somebody is the
 * first one tried from then on.
 * <p>
 * Sounds asks this class who has the pack (they hear MythicPowers' sounds, everyone else Minecraft's or nothing:
 * sounds.fallback), and Clients who can see its icons in text.
 * <p>
 * sounds.required (on by default): every player must take the pack, and saying no sends them back to the server list. A
 * broken download would lock everyone out, so the pack is only required once the way it is sent is known to work (the plugin
 * found it on GitHub itself, or a player got it that way). Until then it is offered like an optional one.
 * <p>
 * (This class is called SoundPack because the pack held only sounds until 2.0.0, and files on GitHub are only added or
 * replaced.)
 */
public final class SoundPack implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("mythicpowers:sounds".getBytes(StandardCharsets.UTF_8));
    /** The pack's file: in the jar (sounds/), on the GitHub Releases page and in plugins/MythicPowers. */
    private static final String ZIP = "MythicPowers-Resource-Pack.zip";
    /** The same pack for Bedrock players, who join through Geyser and can't use Java packs (Geyser sends them this). */
    private static final String MCPACK = "MythicPowers-Resource-Pack.mcpack";
    /**
     * Geyser's mapping that shows the pictures in the Bedrock pack to Bedrock players: the Reverse Card's (1.45.3) and every
     * orb and icon (2.1.0). It goes into Geyser's custom_mappings folder as MAPPINGS_NAME.
     */
    private static final String GEYSER_MAPPINGS = "MythicPowers-Geyser-Mappings.json";
    private static final String MAPPINGS_NAME = "mythicpowers.json";
    /** The pack's name in what players and admins read. */
    private static final String NAME = "the MythicPowers Resource Pack";
    /** A file only packs with the orbs have (2.1.0 and later). */
    private static final String ORBS_ENTRY = "assets/mythicpowers/font/icons.json";
    /** How long a game may take to download the pack after its player said yes, in ticks, before the console hears about it. */
    private static final long SLOW = 1200L;

    /** The resource pack's settings in config.yml (sounds:). */
    private record Settings(boolean sounds, String host, boolean gamePort, int port, String address, String url, String prompt,
                            boolean required, boolean vanilla, String bedrock) {

        static Settings read(FileConfiguration c) {
            String host = c.getString("sounds.pack-host", "auto").trim().toLowerCase(Locale.ROOT);
            if (!List.of("auto", "github", "self", "url", "none").contains(host)) host = "auto";
            int port = c.getInt("sounds.port", 8164);
            if (port < 1 || port > 65535) port = 8164;
            String bedrock = c.getString("sounds.bedrock", "auto").trim().toLowerCase(Locale.ROOT);
            if (!List.of("auto", "on", "off").contains(bedrock)) bedrock = "auto";
            return new Settings(c.getBoolean("sounds.enabled", true), host, c.getBoolean("sounds.game-port", true), port,
                    c.getString("sounds.address", "").trim(), c.getString("sounds.url", "").trim(),
                    c.getString("sounds.prompt", MythicPowers.PACK_PROMPT), c.getBoolean("sounds.required", true),
                    !"none".equalsIgnoreCase(c.getString("sounds.fallback", "vanilla").trim()), bedrock);
        }

        /** False = no pack at all (sounds.pack-host: none). */
        boolean sent() {
            return !host.equals("none");
        }

        /** True if the pack goes out exactly like with these other settings. */
        boolean sameWay(Settings o) {
            return host.equals(o.host) && gamePort == o.gamePort && port == o.port && address.equals(o.address)
                    && url.equals(o.url) && bedrock.equals(o.bedrock);
        }
    }

    /** The ways the pack can reach a player: the owner's link, GitHub, the game's own port, and sounds.port. */
    private enum Way { LINK, GITHUB, GAME, PORT }

    /** What is going on between the pack and one player since they joined. */
    private static final class Offer {
        /** The way it was sent last (null = not sent yet). */
        Way way;
        /** The ways that didn't work for them. */
        final Set<Way> failed = EnumSet.noneOf(Way.class);
        /** It was sent as required: saying no sends them back to the server list. */
        boolean required;
        /** They asked for it themselves (/power pack). */
        boolean asked;
        /** Their game has the file (it may still be loading it). */
        boolean downloaded;
        /** They said no. */
        boolean declined;
        /** How often their game threw the pack away because another plugin's pack couldn't be downloaded (see onStatus). */
        int discarded;
        /** It is settled: they have the pack, said no, or no way worked. */
        boolean over;
    }

    /**
     * What the plugin found at a link: this jar's very own pack, or that one without the skill bar's pictures (plain: the way
     * GitHub made it), or another one (with orbs in it or not, with those pictures or not), or a problem.
     */
    private record Found(boolean same, boolean plain, boolean orbs, boolean pictures, String problem) {}

    private final MythicPowers plugin;
    /** Players who have the pack loaded right now. */
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    /** Those of them whose pack has the pictures of the skill bar in it (2.7.0, hud.HudFont). */
    private final Set<UUID> skillBar = ConcurrentHashMap.newKeySet();
    /** Players told this time that they said no to the pack (told once until they rejoin). */
    private final Set<UUID> toldNo = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Offer> offers = new HashMap<>();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    /** A Minecraft sound -> MythicPowers' own one ("" = the pack has none for it). */
    private final Map<Sound, String> keys = new ConcurrentHashMap<>();

    // what the jar holds: read once
    private boolean read;
    private byte[] zip;
    private byte[] sha1;
    /** The checksum of the pack as it is in the jar (and on GitHub), before the skill bar's pictures were added. */
    private byte[] plainSha1;
    /** True if the pack this server sends has the skill bar's pictures. */
    private boolean pictures;
    private String checksum = "";
    private Set<String> names = Set.of();
    private String github = "";
    /** The Bedrock pack (null in a jar built without it), and Geyser's mapping for its pictures (null without it). */
    private byte[] mcpack;
    private byte[] mappings;

    private Settings settings;
    /** The ways open right now, the first one first (empty while a link is still being checked). */
    private final List<Way> ways = new ArrayList<>();
    /** The ways known to work: the plugin got the pack there itself, or a player did. Only through them it is required. */
    private final Set<Way> proven = EnumSet.noneOf(Way.class);
    /** True while the plugin looks at what is behind the link (GitHub's or the owner's). */
    private boolean checking;
    /** The checksum players' games get for the link (null = another pack than this jar's is there, or nobody knows). */
    private byte[] linkHash;
    /** True if the pack at the link has the skill bar's pictures. */
    private boolean linkPictures;
    private GamePort gamePort;
    private PackHost host;
    /** Counts starts and stops, so a check still running from before a reload changes nothing. */
    private int run;

    /** Bedrock players hear MythicPowers' sounds, and see its orbs and icons: Geyser has the pack with them in use. */
    private volatile boolean bedrockReady;
    private volatile boolean bedrockIcons;
    /** For /power pack: how Bedrock players get the pack, or why they don't. */
    private volatile String bedrockSource = "";
    /**
     * Geyser only reads its packs folder when it starts, so what was put there since is only used after the next restart.
     * bedrockWritten: there was no MythicPowers pack in it before (so no sounds yet). bedrockChanged: there was none, or
     * another version's (its sounds work, but nobody knows if it has this version's orbs and icons).
     */
    private boolean bedrockWritten;
    private boolean bedrockChanged;

    public SoundPack(MythicPowers plugin) {
        this.plugin = plugin;
        Sounds.use(this);
        Clients.packIs(this::showsIcons);
    }

    // ------------------------------------------------------------------ what the rest of the plugin asks

    /** True while the pack goes out to players: the jar has it, and sounds.pack-host isn't none. */
    public boolean on() {
        Settings s = settings;
        return s != null && s.sent() && zip != null;
    }

    /** True while MythicPowers' own sounds are on (sounds.enabled) and go out with the pack. */
    public boolean active() {
        Settings s = settings;
        return on() && s.sounds();
    }

    /** True if the player has the pack in use right now: loaded, or on Bedrock sent by Geyser. */
    public boolean has(Player p) {
        return bedrock(p) ? on() && bedrockReady : loaded.contains(p.getUniqueId());
    }

    /** True if the player's game can show the pack's icons in text (see Clients.seesIcons). */
    private boolean showsIcons(Player p) {
        return bedrock(p) ? on() && bedrockIcons : loaded.contains(p.getUniqueId());
    }

    /** True if the player's game can show the skill bar above the hotbar (hud.TileBar): the pack with its pictures, Java 1.20. */
    public boolean skillBar(Player p) {
        return on() && skillBar.contains(p.getUniqueId()) && !bedrock(p) && Clients.seesTiles(p);
    }

    /**
     * True if effects can be made of the pack's pictures (fx.LightFont): this server sends a pack that has them. Whether a player's
     * game has loaded it is skillBar.
     * <p>
     * 2.8.1: not where players get another pack through a link that doesn't have them (an old one, or GitHub's own): everybody would
     * only see dust. Effects are made of panels there, which every game can show.
     */
    public boolean pictures() {
        return on() && pictures && (ways.isEmpty() || linkPictures || ways.get(0) != Way.LINK && ways.get(0) != Way.GITHUB);
    }

    /** True for a player on Bedrock Edition (joined through Geyser): see Clients. */
    public boolean bedrock(Player p) {
        return Clients.bedrock(p);
    }

    /** True while Bedrock players hear MythicPowers' sounds (Geyser sends them the Bedrock pack). */
    public boolean bedrockSounds() {
        return active() && bedrockReady;
    }

    /**
     * True while the player's game may still be getting the pack: it is about to be sent, the player is reading the question,
     * or it is downloading or loading. A first roll waits for that (see RollManager), because the powers' orbs are in it.
     */
    public boolean pending(Player p) {
        if (!on() || bedrock(p) || loaded.contains(p.getUniqueId())) return false;
        Offer o = offers.get(p.getUniqueId());
        return o == null || !o.over;
    }

    /**
     * The name a Bedrock player's sound is played by. Geyser hands a sound it doesn't know to Bedrock by its name, minus
     * a "minecraft:" in front, so mythicpowers:block.beacon.activate is played as mythicpowers.block.beacon.activate:
     * no colon, the way Bedrock names its own sounds, and the name the Bedrock pack defines.
     */
    static String bedrockName(String key) {
        return key.replace(':', '.');
    }

    /** True if players without the pack hear Minecraft's sounds (sounds.fallback: vanilla), false for nothing. */
    public boolean fallbackVanilla() {
        Settings s = settings;
        return s == null || s.vanilla();
    }

    /** MythicPowers' own sound for a Minecraft one, like mythicpowers:block.beacon.activate, or null if it has none. */
    String custom(Sound sound) {
        String key = keys.computeIfAbsent(sound, s -> {
            String name = keyOf(s);
            return name != null && names.contains(name) ? "mythicpowers:" + name : "";
        });
        if (!key.isEmpty()) return key;
        String name = keyOf(sound);
        warnOnce("none:" + name, "MythicPowers has no sound of its own for " + name + " yet, so it plays Minecraft's.");
        return null;
    }

    private static String keyOf(Sound sound) {
        try {
            return sound.getKey().getKey();
        } catch (RuntimeException ex) {
            return String.valueOf(sound);
        }
    }

    // ------------------------------------------------------------------ starting and stopping

    /** Reads the pack out of the jar (once), then starts sending it the way sounds.pack-host says. */
    public void start() {
        readJar();
        settings = Settings.read(plugin.getConfig());
        int myRun = ++run;
        ways.clear();
        proven.clear();
        offers.clear();
        checking = false;
        linkHash = null;
        bedrockReady = false;
        bedrockIcons = false;
        if (!settings.sent()) {
            bedrockSource = "no pack either (sounds.pack-host: none).";
            return;
        }
        if (zip == null) {
            bedrockSource = "no pack: this jar has none.";
            warnOnce("missing", "This MythicPowers jar was built without its resource pack, so every orb is a small star and every "
                    + "sound is Minecraft's. The GitHub build file is an old one: replace .github/workflows/main.yml with the one "
                    + "in HOW-TO-BUILD.txt and build again.");
            return;
        }
        saveCopies();
        setUpBedrock();
        switch (settings.host()) {
            case "url" -> {
                if (!settings.url().isEmpty()) {
                    check(Way.LINK, settings.url(), true, myRun);
                    return;
                }
                warnOnce("url", "sounds.pack-host is url, but sounds.url is empty: upload plugins/MythicPowers/" + ZIP
                        + " somewhere and paste its download link there. Until then this server sends the pack itself.");
            }
            case "github" -> {
                if (!github.isEmpty()) {
                    check(Way.GITHUB, github, true, myRun);
                    return;
                }
                warnOnce("github", "sounds.pack-host is github, but this jar wasn't built on GitHub, so it doesn't know where its "
                        + "resource pack is there. This server sends it itself instead.");
            }
            case "self" -> {
                // straight from this server, below
            }
            default -> {
                if (!github.isEmpty()) {
                    check(Way.GITHUB, github, false, myRun);
                    return;
                }
            }
        }
        here();
        sendAll();
    }

    /** Stops sending the pack. Players keep what they already have. */
    public void stop() {
        run++;
        checking = false;
        ways.clear();
        proven.clear();
        if (gamePort != null) gamePort.close();
        gamePort = null;
        if (host != null) host.close();
        host = null;
    }

    /**
     * After config.yml changed (/power reload, /power config): if the way the pack goes out changed, it starts over the new
     * way. sounds.pack-host: none takes the pack away from everyone online.
     */
    public void reload() {
        Settings now = Settings.read(plugin.getConfig());
        Settings before = settings;
        if (now.equals(before)) return;
        if (before != null && now.sameWay(before)) {
            // only what is heard or asked changed, so nobody needs the pack again
            settings = now;
            if (now.required() && !before.required()) {
                // it became required: players who said no are asked again
                offers.clear();
                sendAll();
            }
            return;
        }
        boolean wasOn = on();
        stop();
        if (wasOn && !now.sent()) {
            for (Player p : Bukkit.getOnlinePlayers()) p.removeResourcePack(PACK_ID);
            loaded.clear();
            skillBar.clear();
        }
        start();
    }

    private void readJar() {
        if (read) return;
        read = true;
        byte[] pack = resource("sounds/" + ZIP);
        byte[] list = resource("sounds/sounds.txt");
        mcpack = resource("sounds/" + MCPACK);
        mappings = resource("sounds/" + GEYSER_MAPPINGS);
        if (pack == null || list == null) return;
        byte[] whole = pack;
        try {
            whole = HudFont.addTo(pack);
            pictures = true;
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Couldn't put the skill bar's pictures into " + NAME + ", so the bar above the hotbar is "
                    + "plain text (hud.style: compact)", ex);
        }
        try {
            plainSha1 = sha1(pack);
            sha1 = sha1(whole);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Couldn't check " + NAME + ", so nobody gets it", ex);
            return;
        }
        zip = whole;
        checksum = HexFormat.of().formatHex(sha1);
        Set<String> found = new HashSet<>();
        for (String line : new String(list, StandardCharsets.UTF_8).split("\\R")) {
            if (!line.isBlank()) found.add(line.trim());
        }
        names = Set.copyOf(found);
        byte[] about = resource("sounds/pack.properties");
        if (about != null) {
            Properties p = new Properties();
            try {
                p.load(new StringReader(new String(about, StandardCharsets.UTF_8)));
                github = p.getProperty("github-url", "").trim();
            } catch (IOException ignored) {
                // no GitHub link then
            }
        }
    }

    private static byte[] sha1(byte[] bytes) throws Exception {
        return MessageDigest.getInstance("SHA-1").digest(bytes);
    }

    private byte[] resource(String name) {
        try (InputStream in = plugin.getResource(name)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException ex) {
            return null;
        }
    }

    /**
     * Copies of the packs in plugins/MythicPowers: the Java one to upload yourself (sounds.pack-host: url), the Bedrock
     * one to copy into Geyser's packs folder when Geyser runs somewhere else, and Geyser's mapping for its pictures (into
     * its custom_mappings folder, renamed mythicpowers.json).
     */
    private void saveCopies() {
        File folder = plugin.getDataFolder();
        if (!folder.exists()) folder.mkdirs();
        save(new File(folder, ZIP), zip);
        if (mcpack != null) save(new File(folder, MCPACK), mcpack);
        if (mappings != null) save(new File(folder, GEYSER_MAPPINGS), mappings);
    }

    /** Writes the bytes to the file unless it holds them already. @return true if the file was (re)written */
    private boolean save(File file, byte[] bytes) {
        try {
            if (file.isFile() && file.length() == bytes.length && Arrays.equals(Files.readAllBytes(file.toPath()), bytes)) {
                return false;
            }
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Files.write(file.toPath(), bytes);
            return true;
        } catch (IOException ex) {
            plugin.getLogger().log(Level.FINE, "Couldn't save " + file, ex);
            return false;
        }
    }

    // ------------------------------------------------------------------ Bedrock players

    /**
     * Bedrock players (sounds.bedrock). auto: when Geyser runs on this server, the Bedrock pack goes into Geyser's packs
     * folder, and Geyser sends it to every Bedrock player who joins. Geyser reads that folder when it starts, so a pack
     * it hasn't read yet is only used after the next restart (or /geyser reload): until then Bedrock players get small stars
     * instead of the orbs, the powers' symbols in text and Minecraft's sounds. on: Geyser runs elsewhere and has the pack
     * (copied there by hand).
     */
    private void setUpBedrock() {
        String mode = settings.bedrock();
        if (mcpack == null) {
            bedrockSource = "no pack: this jar has none for them.";
            return;
        }
        if (mode.equals("off")) {
            bedrockSource = "no pack (sounds.bedrock: off).";
            return;
        }
        if (mode.equals("on")) {
            bedrockReady = true;
            bedrockIcons = true;
            bedrockSource = "they get the Bedrock pack in Geyser's packs folder (sounds.bedrock: on). Copy it and the mapping there "
                    + "again after every update.";
            return;
        }
        Plugin geyser = Bukkit.getPluginManager().getPlugin("Geyser-Spigot");
        if (geyser == null) {
            bedrockSource = "no pack, because Geyser isn't on this server. If it runs on your proxy: copy plugins/MythicPowers/"
                    + MCPACK + " into its packs folder and " + GEYSER_MAPPINGS + " into its custom_mappings folder (as "
                    + MAPPINGS_NAME + "), then set sounds.bedrock: on.";
            return;
        }
        File file = new File(new File(geyser.getDataFolder(), "packs"), MCPACK);
        // After an update the folder holds the pack of the version before: that is the one Geyser read when it started, and
        // its sounds still work, so they are used until the next restart brings the new pack. Only a very first copy has to
        // wait for Geyser's next start.
        boolean had = file.isFile();
        if (save(file, mcpack)) {
            bedrockChanged = true;
            if (!had) bedrockWritten = true;
        }
        if (!file.isFile()) {
            bedrockSource = "no pack: it couldn't be put in Geyser's packs folder.";
            return;
        }
        if (installMapping(geyser)) bedrockChanged = true;
        boolean running = geyser.isEnabled();
        bedrockReady = !bedrockWritten || !running;
        bedrockIcons = !bedrockChanged || !running;
        if (bedrockIcons) {
            bedrockSource = "Geyser sends them the Bedrock pack (" + MCPACK + " in its packs folder).";
        } else {
            bedrockSource = (bedrockReady ? "they have the sounds, and get the orbs and icons" : "they get the Bedrock pack")
                    + " after the next restart: the pack was just put in Geyser's packs folder, which Geyser only reads when it starts.";
            plugin.getLogger().info("Put " + NAME + " for Bedrock players in Geyser's packs folder (" + file.getPath()
                    + "). They get it after the next restart, or after /geyser reload.");
        }
    }

    /**
     * Puts Geyser's mapping in its custom_mappings folder, so Bedrock players see the pictures in the Bedrock pack: the orbs
     * and icons in menus (2.1.0) and the Reverse Card's (1.45.3). Geyser reads that folder when it starts, so a new or changed
     * mapping works after the next restart; Geyser's custom content setting (enable-custom-content) must be on.
     * @return true if it is new or changed
     */
    private boolean installMapping(Plugin geyser) {
        if (mappings == null) return false;
        File file = new File(new File(geyser.getDataFolder(), "custom_mappings"), MAPPINGS_NAME);
        if (!save(file, mappings)) return false;
        plugin.getLogger().info("Put the orbs', icons' and Reverse Card's pictures for Bedrock players in Geyser's custom_mappings "
                + "folder (" + file.getPath() + "). They see them after the next restart (Geyser's enable-custom-content must be on).");
        return true;
    }

    // ------------------------------------------------------------------ the ways to a player

    /** This server sends the pack itself: through the game's own port, and through sounds.port where that doesn't work. */
    private void here() {
        boolean first = ways.isEmpty();
        boolean game = openGamePort();
        if (game) ways.add(Way.GAME);
        ways.add(Way.PORT);
        if (!first) return;
        if (game) {
            plugin.getLogger().info("Players get " + NAME + " (the orbs, icons and sounds) through the game's own port, so nothing "
                    + "else has to be open.");
        } else {
            openPort();
        }
    }

    /** @return false if the pack can't go through the game's own port (sounds.game-port is off, or this isn't Paper) */
    private boolean openGamePort() {
        if (!settings.gamePort()) return false;
        try {
            if (gamePort == null) gamePort = new GamePort();
            gamePort.hand(zip);
            return true;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "The game's own port can't hand out " + NAME, t);
            gamePort = null;
            return false;
        }
    }

    /** Opens the tiny web server on sounds.port, if it isn't open yet. @return false if that port can't be used */
    private boolean openPort() {
        if (host != null) return true;
        int port = settings.port();
        try {
            byte[] bytes = zip;
            host = new PackHost(port, () -> bytes);
        } catch (Throwable t) {
            host = null;
            warnOnce("port:" + port, "Couldn't send " + NAME + " through port " + port + " (" + t.getMessage() + "). Pick a free "
                    + "port in sounds.port, or see sounds.pack-host in config.yml.");
            return false;
        }
        plugin.getLogger().info("Players can get " + NAME + " from TCP port " + port + " of this server now. That port must be open to "
                + "them, like the game port.");
        return true;
    }

    /**
     * Looks at what is behind a link, away from the main thread: the very same pack as in this jar? The GitHub build puts it on
     * the Releases page next to the jar, but players can only download it there if the repository is public.
     * @param always true if the owner picked this way: then it is used even if it couldn't be checked
     */
    private void check(Way way, String link, boolean always, int myRun) {
        checking = true;
        byte[] expected = sha1;
        byte[] plain = plainSha1;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Found found = look(link, expected, plain);
            if (!plugin.isEnabled()) return;
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (myRun == run) checked(way, link, always, found);
                });
            } catch (RuntimeException ignored) {
                // the plugin was turned off meanwhile
            }
        });
    }

    private static Found look(String link, byte[] expected, byte[] plain) {
        try {
            HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(link)).timeout(Duration.ofSeconds(30))
                    .header("User-Agent", "MythicPowers").GET().build();
            HttpResponse<byte[]> answer = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (answer.statusCode() != 200) {
                return new Found(false, false, false, false, "the answer was " + answer.statusCode()
                        + (answer.statusCode() == 404 ? ": it isn't there, or not for everyone (a private repository)" : ""));
            }
            byte[] sum = sha1(answer.body());
            if (Arrays.equals(sum, expected)) return new Found(true, false, true, HudFont.isIn(answer.body()), null);
            return new Found(false, Arrays.equals(sum, plain), hasOrbs(answer.body()), HudFont.isIn(answer.body()), null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new Found(false, false, false, false, "the check was stopped");
        } catch (Exception ex) {
            return new Found(false, false, false, false, ex.getClass().getSimpleName() + (ex.getMessage() == null ? "" : ": " + ex.getMessage()));
        }
    }

    /** True if a pack has the orbs in it (packs from before 2.1.0 don't). */
    private static boolean hasOrbs(byte[] pack) {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(pack))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (entry.getName().equals(ORBS_ENTRY)) return true;
            }
        } catch (IOException | IllegalArgumentException ex) {
            // not a zip file
        }
        return false;
    }

    private void checked(Way way, String link, boolean always, Found found) {
        checking = false;
        linkPictures = found.pictures();
        if (found.plain() && !always) {
            // GitHub has the pack of this very jar, but without the skill bar's pictures (this server adds them): it is only used
            // if a player can't get the whole one from here
            linkHash = plainSha1;
            here();
            ways.add(way);
            plugin.getLogger().info("If a player can't get " + NAME + " from this server, they download it from " + link);
            sendAll();
            return;
        }
        if (found.plain()) {
            linkHash = plainSha1;
            ways.add(way);
            proven.add(way);
            plugin.getLogger().info("Players download " + NAME + " from " + link + ". It has no pictures for the skill bar above the hotbar "
                    + "(this server adds them) and for effects of real light, so they get a bar in plain text and flat light. sounds.pack-host: self gives "
                    + "them everything.");
        } else if (found.same()) {
            linkHash = sha1;
            ways.add(way);
            proven.add(way);
            plugin.getLogger().info("Players download " + NAME + " from " + link);
        } else if (always && (found.problem() != null || found.orbs())) {
            ways.add(way);
            plugin.getLogger().warning(found.problem() != null
                    ? "Couldn't check the resource pack at " + link + " (" + found.problem() + "). Players' games still try it there, "
                    + "and get it from this server if that fails."
                    : "The resource pack at " + link + " isn't the one of this jar" + (found.pictures() ? "" : ", so effects are made of flat light "
                    + "and the bar above the hotbar is plain text") + ". Upload plugins/MythicPowers/" + ZIP + " there again after every update.");
        } else if (always) {
            plugin.getLogger().warning("The file at " + link + " is no MythicPowers Resource Pack with the powers' orbs in it (they came "
                    + "with 2.1.0), so this server sends the pack itself. Upload plugins/MythicPowers/" + ZIP + " there again.");
        } else {
            plugin.getLogger().info("Players can't get " + NAME + " from GitHub ("
                    + (found.problem() != null ? found.problem() : "the pack there is from another build")
                    + "), so this server sends it itself.");
        }
        here();
        sendAll();
    }

    /** The address this player's game downloads the pack from that way, or null if that way can't be used right now. */
    private String link(Way way, Player p) {
        return switch (way) {
            case LINK -> settings.url();
            case GITHUB -> github;
            case GAME -> own(p, true);
            case PORT -> openPort() ? own(p, false) : null;
        };
    }

    /** This server's own address, as this player reaches it, for the pack. */
    private String own(Player p, boolean game) {
        String address = settings.address();
        int port = game ? Bukkit.getPort() : settings.port();
        if (address.isEmpty()) {
            // the way they joined: that works for them, whatever is between them and this server
            InetSocketAddress joined = p.getVirtualHost();
            address = joined != null ? joined.getHostString() : Bukkit.getIp();
            if (game && joined != null && joined.getPort() > 0) port = joined.getPort();
        } else {
            int given = portOf(address);
            if (given > 0) {
                address = address.substring(0, address.lastIndexOf(':'));
                if (game) port = given;
            }
        }
        address = cleanAddress(address);
        if (address.isEmpty()) {
            warnOnce("address", "Couldn't tell which address players use to join, so " + NAME + " wasn't sent. Set sounds.address in "
                    + "config.yml (your server's domain or IP).");
            return null;
        }
        return "http://" + address + ":" + port + "/MythicPowers-Resource-Pack-" + checksum.substring(0, 8) + ".zip";
    }

    /** The port behind an address, like in 1.2.3.4:25570 or [::1]:25570, or -1 if there is none. */
    private static int portOf(String address) {
        int colon = address.lastIndexOf(':');
        if (colon < 1) return -1;
        boolean brackets = address.startsWith("[");
        // more than one colon without brackets, or none after them, is an IPv6 address on its own
        if (brackets ? address.charAt(colon - 1) != ']' : address.indexOf(':') != colon) return -1;
        try {
            int port = Integer.parseInt(address.substring(colon + 1).trim());
            return port > 0 && port < 65536 ? port : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /** "play.example.com." -> "play.example.com"; IPv6 gets brackets; what mods and protection services add is cut off. */
    private static String cleanAddress(String address) {
        if (address == null) return "";
        String a = address;
        for (char end : new char[]{'\0', '/'}) {
            int at = a.indexOf(end);
            if (at >= 0) a = a.substring(0, at);
        }
        a = a.trim();
        while (a.endsWith(".")) a = a.substring(0, a.length() - 1);
        if (a.contains(":") && !a.startsWith("[")) a = "[" + a + "]";
        return a;
    }

    /** For the console and /power pack. */
    private String name(Way way) {
        return switch (way) {
            case LINK -> "your link (sounds.url)";
            case GITHUB -> "your GitHub Releases page";
            case GAME -> "this server's game port";
            case PORT -> "this server's TCP port " + settings.port();
        };
    }

    private void warnOnce(String key, String message) {
        if (warned.add(key)) plugin.getLogger().warning(message);
    }

    // ------------------------------------------------------------------ sending it

    private void sendAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!has(p)) send(p);
        }
    }

    /**
     * /power pack: sends the pack to a player who asked for it, every way from the first one again.
     * @return false if it can't be sent right now
     */
    public boolean ask(Player p) {
        Offer o = new Offer();
        o.asked = true;
        offers.put(p.getUniqueId(), o);
        return send(p);
    }

    /**
     * Sends the pack to a player, the first way that didn't fail for them yet (their game asks them, unless they already
     * said yes to this server's packs).
     * @return false if it can't be sent (now): no pack, a Bedrock player, a link still being checked, or no way left
     */
    private boolean send(Player p) {
        // Bedrock can't use a Java pack (Geyser would only pretend to load it): they get the Bedrock pack from Geyser
        if (!on() || bedrock(p)) return false;
        Offer o = offers.computeIfAbsent(p.getUniqueId(), k -> new Offer());
        for (Way way : List.copyOf(ways)) {
            if (o.failed.contains(way)) continue;
            String link = link(way, p);
            if (link == null) {
                o.failed.add(way);
                continue;
            }
            o.way = way;
            o.downloaded = false;
            o.declined = false;
            o.over = false;
            // required only once this way is known to work, so a broken download can't lock everyone out
            o.required = settings.required() && proven.contains(way);
            boolean outside = way == Way.LINK || way == Way.GITHUB;
            p.addResourcePack(PACK_ID, link, outside ? linkHash : sha1, settings.prompt(), o.required);
            return true;
        }
        // (still being checked: it is sent as soon as that is done)
        if (!checking) o.over = true;
        return false;
    }

    /** A player's game got the pack this way: it goes in front of every way nobody knows to work. */
    private void works(Player p, Way way) {
        if (way == null || !proven.add(way)) return;
        if (ways.remove(way)) {
            int at = 0;
            while (at < ways.size() && proven.contains(ways.get(at))) at++;
            ways.add(at, way);
        }
        plugin.getLogger().info(p.getName() + " got " + NAME + " from " + name(way) + ", so that works"
                + (settings.required() ? ": from now on every player must take it (sounds.required)." : "."));
    }

    /** A player's game couldn't get the pack this way: it gets the next one, a moment later. */
    private void failed(Player p, Offer o) {
        Way way = o.way;
        if (way != null) {
            o.failed.add(way);
            // it isn't required for now (it is again once somebody gets it this way), so nobody is locked out
            proven.remove(way);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || offers.get(p.getUniqueId()) != o || o.way != way || o.over || send(p)) return;
            if (checking) return;
            // no way left
            List<String> tried = new ArrayList<>();
            for (Way w : o.failed) tried.add(name(w));
            warnOnce("download", p.getName() + " couldn't download " + NAME + " (tried " + String.join(", ", tried) + "), so they see small "
                    + "stars instead of the powers' orbs. This happens when players join through a proxy (Velocity, BungeeCord) or the "
                    + "host lets nothing but the game through. What always works: upload plugins/MythicPowers/" + ZIP + " somewhere "
                    + "that gives a direct download link, put that link in sounds.url and set sounds.pack-host: url.");
            p.sendMessage(Text.msg("Your game couldn't download the MythicPowers Resource Pack, so you see small stars instead of the "
                    + "powers' own orbs. /power pack tries again.", NamedTextColor.GRAY));
        }, 5L);
    }

    /** A player said yes a while ago and their game still has nothing: then this way is tried last from now on. */
    private void slow(Player p, Offer o, Way way) {
        if (!p.isOnline() || offers.get(p.getUniqueId()) != o || o.way != way || o.over || o.downloaded) return;
        proven.remove(way);
        if (ways.remove(way)) ways.add(way);
        warnOnce("slow:" + way, p.getName() + "'s game has been trying to download " + NAME + " from " + name(way) + " for a minute now. If "
                + "this happens to every player, your host only lets the game through: upload plugins/MythicPowers/" + ZIP + " somewhere "
                + "that gives a direct download link, put that link in sounds.url and set sounds.pack-host: url.");
    }

    private void declined(Player p, Offer o) {
        o.declined = true;
        if (o.required) {
            // the game sends them back to the server list by itself; this is for games that don't
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                p.kick(Component.text("This server needs the MythicPowers Resource Pack: every power's own orbs, icons and sounds. Join "
                        + "again and say yes to it. If your game doesn't ask: in your server list, click this server, Edit, and set "
                        + "Server Resource Packs to Prompt.", NamedTextColor.RED));
            });
        } else if (o.asked) {
            p.sendMessage(Text.msg("Your game said no to the pack. If it didn't ask you: in your server list, click this server, Edit, "
                    + "set Server Resource Packs to Enabled, and join again.", NamedTextColor.YELLOW));
        } else if (toldNo.add(p.getUniqueId())) {
            p.sendMessage(Text.msg("You said no to the MythicPowers Resource Pack, so you see small stars instead of the powers' own orbs"
                    + (active() ? " and hear " + (fallbackVanilla() ? "Minecraft's sounds" : "no sounds") + " from them" : "")
                    + ". Type /power pack to get it after all.", NamedTextColor.GRAY));
        }
    }

    // ------------------------------------------------------------------ /power pack

    /** For admins: how the pack is sent, and who has it. */
    public List<String> status() {
        List<String> out = new ArrayList<>();
        Settings s = settings;
        if (s == null || !s.sent()) {
            out.add("No resource pack is sent (sounds.pack-host: none), so every orb is a small star and every sound is Minecraft's.");
            return out;
        }
        if (zip == null) {
            out.add("This jar was built without its resource pack, so every orb is a small star and every sound is Minecraft's. Replace "
                    + ".github/workflows/main.yml with the one in HOW-TO-BUILD.txt and build again.");
            return out;
        }
        out.add("The MythicPowers Resource Pack: every orb and icon, and " + names.size() + " sounds ("
                + String.format(Locale.US, "%.1f", zip.length / 1048576.0) + " MB).");
        if (ways.isEmpty()) {
            out.add("Players get it in a moment: the plugin still checks where they can download it.");
        } else {
            List<String> from = new ArrayList<>();
            for (Way way : ways) from.add(name(way));
            out.add("Players get it from " + from.get(0) + (from.size() == 1 ? "." : " (if that fails: from "
                    + String.join(", then from ", from.subList(1, from.size())) + ")."));
        }
        int have = 0, online = 0;
        List<String> without = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online++;
            if (has(p)) have++;
            else without.add(p.getName() + " (" + state(p) + ")");
        }
        out.add(have + " of " + online + " players online have it." + (without.isEmpty() ? ""
                : " Without it: " + String.join(", ", without) + "."));
        if (s.required()) {
            out.add(!ways.isEmpty() && proven.contains(ways.get(0))
                    ? "Every player must take it (sounds.required): saying no sends them back to the server list."
                    : "It becomes required (sounds.required) once a player has downloaded it, so a broken download can't lock everyone "
                    + "out. Until then players may say no.");
        }
        if (!s.sounds()) out.add("MythicPowers' own sounds are off (sounds.enabled: false): everyone hears Minecraft's.");
        else out.add("Players without it hear " + (s.vanilla() ? "Minecraft's sounds" : "nothing") + " (sounds.fallback).");
        out.add("Bedrock players (Geyser): " + bedrockSource);
        return out;
    }

    /** Why a player doesn't have the pack. */
    private String state(Player p) {
        if (bedrock(p)) return "on Bedrock, see below";
        Offer o = offers.get(p.getUniqueId());
        if (o == null || !o.over) return "getting it";
        return o.declined ? "said no" : "couldn't get it";
    }

    // ------------------------------------------------------------------ players

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        forget(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // (unless it went to everybody meanwhile, like right after the server started)
            Offer o = offers.get(p.getUniqueId());
            if (p.isOnline() && (o == null || o.way == null)) send(p);
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        forget(e.getPlayer());
    }

    private void forget(Player p) {
        loaded.remove(p.getUniqueId());
        skillBar.remove(p.getUniqueId());
        toldNo.remove(p.getUniqueId());
        offers.remove(p.getUniqueId());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        if (!PACK_ID.equals(e.getID())) return;
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Offer o = offers.computeIfAbsent(id, k -> new Offer());
        switch (e.getStatus()) {
            case ACCEPTED -> {
                Way way = o.way;
                Bukkit.getScheduler().runTaskLater(plugin, () -> slow(p, o, way), SLOW);
            }
            case DOWNLOADED -> {
                o.downloaded = true;
                works(p, o.way);
            }
            case SUCCESSFULLY_LOADED -> {
                loaded.add(id);
                boolean outside = o.way == Way.LINK || o.way == Way.GITHUB;
                if (outside ? linkPictures : pictures) skillBar.add(id);
                else skillBar.remove(id);
                o.downloaded = true;
                o.over = true;
                works(p, o.way);
            }
            case FAILED_DOWNLOAD, INVALID_URL -> {
                loaded.remove(id);
                skillBar.remove(id);
                failed(p, o);
            }
            case DECLINED -> {
                loaded.remove(id);
                skillBar.remove(id);
                o.over = true;
                declined(p, o);
            }
            case FAILED_RELOAD -> {
                loaded.remove(id);
                skillBar.remove(id);
                o.over = true;
                warnOnce("reload", p.getName() + "'s game downloaded " + NAME + " but couldn't load it, so they see small stars instead of the "
                        + "powers' orbs. Another resource pack or a mod in their game may be the reason.");
            }
            case DISCARDED -> {
                // a game that gets two packs at once throws both away when one of them (another plugin's) can't be downloaded:
                // this one is sent again on its own then
                loaded.remove(id);
                skillBar.remove(id);
                o.over = ++o.discarded > 3;
                if (!o.over) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (p.isOnline() && offers.get(id) == o && !o.over && !loaded.contains(id)) send(p);
                    }, 40L);
                }
            }
            default -> {
                // nothing to do
            }
        }
    }
}
