package com.mythicpowers.power;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.mythicpowers.power.AbilitySpec.ab;
import static com.mythicpowers.power.Rarity.*;
import static com.mythicpowers.power.Status.*;

/**
 * All 30 powers. Two times twenty were taken out: in 1.21.0 Astral, Tempest, Verdant, Tidal, Fate, Gorgon, Soul, Venom, Nebula,
 * Abyss, Quantum, Nightmare, Prism, Anansi, Hydra, Quetzalcoatl, Anubis, Ouroboros, Banshee and Kitsune, and in 2.9.0 the ones
 * that 1.40.0 had added: Spore, Hive, Forge, Reef, Crow, Lodestone, Puppeteer, Sandman, Wisp, Ooze, Valkyrie, Siren, Minotaur,
 * Wendigo, Clockwork, Leviathan, Cerberus, Gryphon, Behemoth and Manticore. Never reuse those names, or the old names below:
 * saved players and old config folders still use them. 1.32.0 added ten (Bramble, Torrent, Miasma, Volt, Echo, Alchemist,
 * Drakon, Reaper, Fenrir and Djinn).
 *
 * Void and Eclipse are the two powers of the VoidBorn rarity, and of all powers they have the grandest effects. Their constants are called
 * EREBUS and UMBRA, which players' saved powers use. (In 2.10.0 and 2.10.1 they were Mythic, under the names Oblivion and Solaris: nameIn210.)
 *
 * 2.10.0: 90 new abilities, three for every power (ability 1, ability 2 and the ultimate), and no two alike: until then 34 kinds of
 * abilities were shared by all powers, seven of them had the same prison. How hard they hit and how fast they recharge stayed. What each
 * of them does is in the package ability (Dark, Sky, Beasts, Earth, Arcane). The 152 others that players could choose from from 1.29.0 to
 * 2.9.4 (choices.enabled, off since 1.34.0) went out with the choosing.
 *
 * 1.26.0 gave every power a new name (the second name below is the old one, so saved players, old commands and old
 * config.yml folders still find it).
 *
 * 2.4.0: only the VoidBorn powers, Void and Eclipse, have a passive: Fire Resistance II, Strength II, Speed II and
 * Dolphin's Grace II (Passive.mighty). The passive written with every other power below is switched off (passiveByDefault), so no
 * lore or ability text may promise what it did.
 * ab(name, hearts a hit takes, when it hits, what it does to whoever it hits, description), and then what its other numbers are and mean,
 * for the menus and config.yml: see AbilitySpec.Draft.
 */
public enum Power {

    // ======================== THE ORIGINAL EIGHT ========================

    // 1.34.0: called Void again (it was Erebus from 1.26.0 to 1.33.0, and Oblivion in 2.10.0 and 2.10.1). The constant keeps the name EREBUS,
    // which players' saved powers use; id() makes its config.yml folder powers.void.
    EREBUS("Void", "Void", SECRET, Material.ECHO_SHARD, "◈", "erased from existence",
            "The hungry nothing that was here before the first star, and will be here after the last. Void opens mouths in the ground, steps out of the world and pulls a black moon down from the sky.",
            Theme.of(0x7A2CFF, 0x14002B, 0xD6A8FF, Material.BLACK_CONCRETE, Material.PURPLE_STAINED_GLASS, "◈⟡✧◇⊘◬",
                    Sound.BLOCK_END_PORTAL_FRAME_FILL, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE),
            // 2.4.0: Fire Resistance II, Strength II, Speed II and Dolphin's Grace II, nothing else (only the VoidBorn powers have a passive)
            Passive.mighty("Primordial", "The void walks with you"),
            ab("Maw of Nothing", 5, "when it snaps shut", SLOW, "The ground opens its mouth where you look, with two rows of teeth and eyes around it. Hands reach out for everyone inside, and a moment later it snaps shut and drags them to the middle.")
                    .size(3.5, "wide the mouth is, from its middle to its teeth").reach(28, "far away it can open").after(16, "it snaps shut"),
            ab("Between Worlds", 5, "when you come back", BLIND, "You break like glass and step out of the world: nobody can see you or hurt you, and you fly among the stars where you look. Space stays torn open behind you, and where you come back it folds in on everyone around.")
                    .size(5.5, "far the blow reaches when you come back").lasts(30, "you are gone"),
            ab("The Black Moon", 1, "per pull", SLOW, "Night falls, and a black moon sinks out of the sky above you. It tears pieces out of the ground, lifts everyone under it into the air, strikes at them with lightning made of nothing, and collapses twice.")
                    .finale(3.0, "in each of its two collapses").size(15, "far its pull reaches").lasts(140, "it takes to come down")),

    // Mythic since 1.26.0 (it was in the top rarity until then, as StrikeDown).
    STARFALL("Starfall", "StrikeDown", MYTHIC, Material.MACE, "⚡", "struck down from the heavens",
            "When the heavens fall, they fall on your enemies. Starfall draws lines between the stars and pulls them tight, and the whole zodiac turns over the battlefield.",
            Theme.of(0xFFD21F, 0x7A2CFF, 0xFF8A1F, Material.GOLD_BLOCK, Material.YELLOW_STAINED_GLASS, "⚡◈◉ϟ✦",
                    Sound.ITEM_TRIDENT_THUNDER, Sound.ENTITY_LIGHTNING_BOLT_THUNDER),
            // 1.20: Strength I (was II)
            Passive.effects("Skyborn", "Permanent Speed II, Fire Resistance and Strength I, and you never take fall damage.",
                    Passive.Special.NO_FALL,
                    new Passive.Buff(PotionEffectType.SPEED, 1),
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0)),
            ab("Constellation", 4.8, "when it snaps tight", SLOW, "Stars light up over up to five enemies in front of you, and lines of light join them. When the picture is finished it snaps tight and throws them all together.")
                    .reach(30, "far away the stars find somebody").after(26, "it snaps tight"),
            ab("Morningstar", 4.8, "when the star hits", SILENCE, "Swing a burning star on a golden chain once around you, wider and wider. Whoever it hits goes flying and can't use their powers for a moment.")
                    .size(6.5, "far out the star swings").lasts(14, "one swing takes"),
            ab("Zodiac", 1, "per lance of light", SLOW, "The twelve signs of the zodiac light up in a wheel over your head. Lances of light fall out of them on everyone below, and at the end the whole wheel comes down.")
                    .finale(2.9, "when the wheel falls").size(13, "far the wheel reaches").lasts(120, "the wheel turns")),

    CIPHER("Cipher", "Null", LEGENDARY, Material.STRUCTURE_VOID, "∅", "nullified",
            "Not darkness, not light: the zero at the end of everything. Cipher deletes power and leaves only silence behind.",
            Theme.of(0xF2F2F2, 0x2A2A2A, 0x3DFFD8, Material.WHITE_CONCRETE, Material.LIGHT_GRAY_STAINED_GLASS, "∅⌀Ø⊘",
                    Sound.BLOCK_BEACON_DEACTIVATE, Sound.BLOCK_CONDUIT_DEACTIVATE),
            Passive.effect("Encrypted", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Save Point", 4.6, "when they are loaded back", SILENCE, "Save up to five enemies in front of you exactly where they stand. Two seconds later they are loaded again: back there, hurt, and without their powers for a moment.")
                    .reach(20, "far away it can save somebody").after(40, "they are loaded back"),
            ab("Cut and Paste", 4.6, "when they are pasted", WEAKNESS, "Cut a box out of the world right in front of you, and paste everyone in it behind your back.")
                    .size(2.5, "far the box reaches to each side").reach(9, "long the box is"),
            ab("Format", 1.4, "per scan", SILENCE, "A cube of light closes around the place you look at. A scanner runs through it eight times and erases a little of everyone inside. Nobody gets out, and no power works in there.")
                    .size(6, "far the cube reaches from its middle").reach(22, "far away the cube can be").lasts(80, "the scanner runs")),

    SERAPH("Seraph", "Light", EPIC, Material.GLOWSTONE_DUST, "✦", "purified",
            "Blinding radiance with six burning wings. Seraph strikes from afar and passes judgement on all beneath it.",
            Theme.of(0xFFF3B0, 0xFFC93C, 0xFFFFFF, Material.PEARLESCENT_FROGLIGHT, Material.YELLOW_STAINED_GLASS, "✦✧☀✶",
                    Sound.BLOCK_BEACON_ACTIVATE, Sound.BLOCK_AMETHYST_BLOCK_CHIME),
            Passive.effect("Halo", "Permanent night vision.", PotionEffectType.NIGHT_VISION, 0),
            ab("Dawn's Edge", 4.4, "once", GLOW, "A blade of morning light, twelve blocks long, swings from your left to your right and cuts everyone in front of you.")
                    .reach(12, "long the blade is").lasts(10, "it takes to swing across"),
            ab("Halo", 2.6, "per touch", BLIND, "A ring of light burns around you for 5 seconds. Whoever touches it is hurt and thrown back, and arrows burn up in it.")
                    .size(3, "wide the ring is, from you to its edge").lasts(100, "the ring burns"),
            ab("Six Wings", 1.1, "per volley", GLOW, "Rise into the air on six burning wings. While you hang there, volley after volley of golden lances flies at the spot you look at.")
                    .size(3.5, "far each volley reaches around that spot").reach(30, "far the lances fly").lasts(70, "you stay up there")),

    NIGHTFALL("Nightfall", "Dark", EPIC, Material.WITHER_ROSE, "☽", "consumed",
            "The crimson dark that hunts. Nightfall withers its prey and smothers the light around them.",
            Theme.of(0xC41E3A, 0x1A0008, 0x5C0A1E, Material.POLISHED_BLACKSTONE, Material.RED_STAINED_GLASS, "☽✠✟☾",
                    Sound.ENTITY_WITHER_SHOOT, Sound.ENTITY_WITHER_BREAK_BLOCK),
            Passive.effect("Dusk Stalker", "Permanent Haste I.", PotionEffectType.HASTE, 0),
            ab("Closing Moons", 2.6, "per moon", DARKNESS, "Two crescent moons fly out to your left and to your right, curve around and close on the place you look at like a pair of jaws.")
                    .size(1.8, "wide each moon cuts").reach(18, "far away they can meet"),
            ab("Shadow Nail", 1.1, "per bite", WITHER, "Nail the shadow of the enemy you look at to the ground. For 3 seconds they can't get away from it, and it bites them. Then the nail bursts.")
                    .finale(2.2, "when the nail bursts").size(2.5, "far they can get away from the nail").reach(20, "far away they can be").lasts(60, "the nail holds"),
            ab("Crimson Hunt", 1, "per slash", WITHER, "The moon turns red and you become a part of the night: nobody can see you. Every half second your claws find the three enemies closest to you.")
                    .size(10, "far away you can strike").lasts(120, "the hunt goes on")),

    WRAITH("Wraith", "Shadow", RARE, Material.PHANTOM_MEMBRANE, "◐", "swallowed by shadow",
            "Swift and unseen. Wraith strikes from angles no one is watching.",
            Theme.of(0x6E6E8C, 0x0E0E14, 0xB9B9D6, Material.GRAY_CONCRETE, Material.TINTED_GLASS, "◐◑◒◓",
                    Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, Sound.ENTITY_PLAYER_ATTACK_SWEEP),
            Passive.effect("Unseen", "Permanent Speed I.", PotionEffectType.SPEED, 0),
            ab("Restless Soul", 4.2, "when it screams", BLIND, "Send out a ghost and lead it with your eyes: it flies where you look. When it finds somebody it screams, and everyone around is hit.")
                    .size(3.5, "far the scream reaches").reach(30, "far the ghost can fly"),
            ab("Behind You", 4.2, "per stab", WEAKNESS, "Step into the shadows, step out of them right behind the enemy you look at, and stab.")
                    .size(3, "far the stab reaches").reach(18, "far away they can be"),
            ab("Funeral March", 1, "per row", BLIND, "Twelve rows of ghosts with lanterns march past you and straight on, through walls and through everyone in their way.")
                    .size(3.5, "wide the march is, from its middle to its side").reach(26, "far they march").count(12, "Rows")),

    // 1.40.0: called Eclipse again (it was Umbra from 1.26.0 to 1.39.0, and Solaris in 2.10.0 and 2.10.1). The constant keeps the name UMBRA,
    // which players' saved powers use; id() makes its config.yml folder powers.eclipse.
    UMBRA("Eclipse", "Eclipse", SECRET, Material.SUNFLOWER, "◉", "eclipsed",
            "The sun that went dark once and never forgave the moon. Eclipse carries six burning suns on its shoulders, draws rings of fire around its enemies and lets day and night meet over the battlefield.",
            Theme.of(0xFF8A1F, 0x0B0B0B, 0xFFE3A3, Material.BLACK_CONCRETE, Material.ORANGE_STAINED_GLASS, "◉☉◯●",
                    Sound.BLOCK_BEACON_POWER_SELECT, Sound.ENTITY_GENERIC_EXPLODE),
            // 2.4.0: the same four effects as Void
            Passive.mighty("Solar Fury", "The black sun burns in your blood"),
            ab("Six Suns", 1.3, "per sun", BURN, "A wheel of light turns behind your shoulders with six burning suns on it. One after the other they fly where you look.")
                    .size(1.6, "far each sun burns around the place it hits").reach(36, "far they fly").count(6, "Suns"),
            ab("Ring of Fire", 1.3, "per wave of heat", BURN, "A small eclipse hangs over the place you look at, and a wall of fire falls around it. It closes in, nobody gets out of it, and then the eclipse comes down.")
                    .finale(2.5, "when the ring closes").size(6, "wide the ring is at first, from its middle").reach(24, "far away it can fall").lasts(60, "it takes to close"),
            ab("Totality", 1, "per beam", BURN, "It turns dark. A giant sun and a giant moon rise and meet in the sky, and in their shadow spokes of fire sweep over the ground around you, until the diamond ring flashes and the fire of the sun comes down.")
                    .finale(3.0, "when the diamond ring flashes").size(12, "far the spokes reach").lasts(140, "the eclipse goes on")),

    PANDORA("Pandora", "Chaos", MYTHIC, Material.END_CRYSTAL, "✺", "torn apart by chaos",
            "The box that should never have been opened. Pandora never looks the same twice and curses everything it touches.",
            new Theme(0xFF1F5A, 0x00F0FF, 0xFFD000, Material.MAGENTA_GLAZED_TERRACOTTA, Material.MAGENTA_STAINED_GLASS, "✺✹☄✷",
                    Sound.ENTITY_EVOKER_CAST_SPELL, Sound.ENTITY_FIREWORK_ROCKET_BLAST, Theme.Mode.CHAOTIC),
            Passive.effect("Mischief", "Permanent Haste II.", PotionEffectType.HASTE, 1),
            ab("Loaded Dice", 4.8, "when it lands next to them", RANDOM, "Throw a giant die. It bounces three times, each time with a shock wave, and everyone it hits gets a curse that not even you can guess.")
                    .size(3, "far each shock wave reaches").reach(20, "far you can throw it"),
            ab("Jack-in-the-Box", 4.8, "when the jester jumps out", LEVITATE, "Put a music box where you look. It plays its little song, and then the jester jumps out and throws everyone around into the air.")
                    .size(3.5, "far the jester reaches").reach(14, "far away you can put it").after(24, "the jester jumps out"),
            ab("All Evils", 1, "per evil", RANDOM, "Open the box that should have stayed shut. Everything bad in the world flies out at everyone around, and then the lid slams and drags them in.")
                    .finale(2.9, "when the lid slams").size(10, "far the evils fly").lasts(90, "the box stays open")),

    // ======================== THE REST ========================

    EMBER("Ember", "Inferno", COMMON, Material.BLAZE_POWDER, "♨", "incinerated",
            "Living wildfire. Ember sets the world ablaze and leaves nothing but ash.",
            Theme.of(0xFF5A00, 0xFFB000, 0x8B0000, Material.MAGMA_BLOCK, Material.ORANGE_STAINED_GLASS, "♨✹✦",
                    Sound.ITEM_FIRECHARGE_USE, Sound.ENTITY_BLAZE_SHOOT),
            Passive.effect("Kindled", "Permanent fire resistance.", PotionEffectType.FIRE_RESISTANCE, 0),
            ab("Sticky Ember", 4, "when it bursts", BURN, "Throw a glowing coal. It sticks to whatever or whoever it hits, glows faster and faster, and bursts.")
                    .size(3, "far the blast reaches").reach(26, "far you can throw it").after(26, "it bursts"),
            ab("Trail of Fire", 1, "per burn", BURN, "For 5 seconds you run faster, and every step you take leaves fire behind. Whoever follows you burns.")
                    .size(1.6, "far each fire burns around your steps").lasts(100, "your steps burn"),
            ab("Volcano", 1, "per lava bomb", BURN, "A volcano breaks out of the ground where you look and throws lava bombs at everyone around it.")
                    .size(7, "far the lava bombs fly").reach(26, "far away it can break out").lasts(70, "it erupts")),

    GLACIER("Glacier", "Frost", COMMON, Material.BLUE_ICE, "❄", "shattered",
            "The bite of eternal winter. Glacier slows, freezes and shatters.",
            Theme.of(0xA8E6FF, 0xFFFFFF, 0x3FA9F5, Material.BLUE_ICE, Material.LIGHT_BLUE_STAINED_GLASS, "❄❅❆✻",
                    Sound.ENTITY_PLAYER_HURT_FREEZE, Sound.BLOCK_GLASS_BREAK),
            Passive.effect("Frozen Hide", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Snowball", 4, "when it rolls over them", FREEZE, "Roll a snowball away from you. It grows and grows, takes everyone it hits along, and bursts at the end of its way.")
                    .size(1.8, "big it gets, from its middle to its edge").reach(24, "far it rolls"),
            ab("Black Ice", 4, "when the icicles shoot up", FREEZE, "The ground where you look turns into black ice. Nobody on it can stop sliding, and then icicles shoot up out of it.")
                    .size(5, "wide the ice is, from its middle to its edge").reach(16, "far away it can freeze").after(28, "the icicles shoot up"),
            ab("Snow Globe", 1.3, "per shake", FREEZE, "Put a snow globe over everyone where you look, and shake it eight times. Nobody gets out before the glass breaks.")
                    .size(6, "wide the globe is, from its middle to the glass").reach(20, "far away it can be").lasts(80, "you shake it")),

    VAMPIRE("Vampire", "Blood", RARE, Material.REDSTONE, "✚", "drained dry",
            "Every heartbeat is a weapon. Vampire steals life from its enemies to fuel its own.",
            Theme.of(0xD0002A, 0x4A000E, 0xFF5C7A, Material.REDSTONE_BLOCK, Material.RED_STAINED_GLASS, "✚♱☩✟",
                    Sound.ENTITY_WARDEN_HEARTBEAT, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH),
            Passive.special("Lifedrinker", "Killing an enemy heals you for 2❤.", Passive.Special.HEAL_ON_KILL),
            ab("Swarm of Bats", 4.2, "per bite", LIFESTEAL, "Burst into a swarm of bats and fly where you look. Everyone you fly through is bitten once, and their blood heals you.")
                    .size(2, "far the bats bite").lasts(24, "you fly"),
            ab("Buried Alive", 4.2, "when it opens", LIFESTEAL, "A coffin rises around the enemy you look at and shuts. When it opens again they are pale, and you feel better.")
                    .reach(18, "far away they can be").lasts(30, "it stays shut"),
            ab("Blood Chalice", 1.2, "per sip", LIFESTEAL, "A giant cup rises where you look and drinks from everyone around it. When it is full it tips over, and you drink too.")
                    .finale(2.6, "when it tips over").size(6.5, "far away it drinks from").reach(22, "far away it can stand").lasts(90, "it drinks")),

    TREMOR("Tremor", "Terra", COMMON, Material.DRIPSTONE_BLOCK, "▲", "crushed",
            "The strength of the mountains. Tremor shakes the earth and buries its foes in stone.",
            Theme.of(0xC2A27A, 0x5C4033, 0xE8D5B0, Material.DRIPSTONE_BLOCK, Material.COBBLED_DEEPSLATE, "▲◆■",
                    Sound.ENTITY_IRON_GOLEM_ATTACK, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR),
            Passive.effect("Stoneskin", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Boulder Belt", 2.4, "per boulder", SLOW, "Four boulders circle you for 5 seconds. They smash whoever comes close, and arrows break on them.")
                    .size(2.6, "far out they circle").lasts(100, "they circle you"),
            ab("Catapult", 4, "when it shoots up", NONE, "A stone pillar shoots out of the ground where you look and throws everyone on it into the sky. Look at your own feet, and it throws you.")
                    .size(2.5, "far around the pillar it hits").reach(14, "far away it can come up"),
            ab("Earthquake", 1, "per tremor", SLOW, "The ground around you breaks open and shakes for 6 seconds. It hits everyone who stands on it. Whoever is in the air is safe.")
                    .size(9, "far the ground shakes").lasts(120, "it shakes")),

    ZEPHYR("Zephyr", "Gale", COMMON, Material.FEATHER, "༄", "blown away",
            "The untamed sky. Zephyr rides the wind, strikes from every side and scatters enemies like leaves.",
            Theme.of(0xE8FFF7, 0x8FE3C8, 0xFFFFFF, Material.WHITE_STAINED_GLASS, Material.GLASS, "༄≈∿",
                    Sound.ENTITY_PHANTOM_FLAP, Sound.ENTITY_ENDER_DRAGON_FLAP),
            Passive.effect("Windrunner", "Permanent Speed II.", PotionEffectType.SPEED, 1),
            ab("Skybound", 4, "when you take off", NONE, "Blast yourself high into the sky and throw everyone around you aside. Then glide where you look.")
                    .size(4.5, "far the blast reaches").lasts(60, "you can glide"),
            ab("Deep Breath", 2.4, "per breath", NONE, "Breathe in, and everyone in front of you is pulled close. Breathe out, and they fly.")
                    .reach(9, "far your breath reaches").after(14, "you breathe out"),
            ab("Jet Stream", 1, "per gust", NONE, "A river of wind flows from you to the place you look at. It carries everyone in it along and batters them. You can ride it too.")
                    .size(2.5, "wide the river is, from its middle to its side").reach(26, "long it is").lasts(120, "it flows")),

    AEON("Aeon", "Chrono", MYTHIC, Material.CLOCK, "⌛", "erased from the timeline",
            "Master of the second hand. Aeon thickens time, sends yesterday after its enemies and lets the clock strike for them.",
            Theme.of(0xFFC857, 0x2EC4B6, 0xFFF4D6, Material.GOLD_BLOCK, Material.YELLOW_STAINED_GLASS, "⌛ⅫⅢⅥⅨ",
                    Sound.BLOCK_BELL_RESONATE, Sound.BLOCK_NOTE_BLOCK_BELL),
            Passive.effect("Borrowed Time", "Permanent Haste II.", PotionEffectType.HASTE, 1),
            ab("Pendulum", 4.8, "when it swings through them", SLOW, "A giant pendulum hangs down out of nowhere and swings across in front of you.")
                    .size(2.2, "wide its blade cuts").reach(8, "far it swings to each side").lasts(16, "one swing takes"),
            ab("Yesterday", 4.8, "when it runs through them", SLOW, "Who you were three seconds ago comes running after you, the same way you came, through everyone who stands there now.")
                    .size(1.8, "close somebody has to be").lasts(60, "ago your other self begins"),
            ab("Stroke of Midnight", 1.5, "per hand", ROOT, "The face of a giant clock lights up on the ground where you look. Time is as thick as honey on it, and its hands sweep through everyone, again and again.")
                    .size(8, "wide the clock is, from its middle to its edge").reach(20, "far away it can be").lasts(80, "it runs")),

    GRAVITON("Graviton", "Gravity", EPIC, Material.ANVIL, "⊗", "crushed under their own weight",
            "The one force nothing escapes. Graviton pulls, crushes and devours.",
            Theme.of(0xA45CFF, 0x1C1C3C, 0xE0C3FF, Material.CRYING_OBSIDIAN, Material.PURPLE_STAINED_GLASS, "⊗⊕⊙",
                    Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, Sound.BLOCK_ANVIL_LAND),
            Passive.special("Weightless", "You never take fall damage.", Passive.Special.NO_FALL),
            ab("One Thousand Tons", 4.4, "when it lands", PULL, "An iron weight falls out of the sky where you look. How heavy it is stands on it. Everyone close by is pulled into the crater.")
                    .size(4, "far the crater reaches").reach(18, "far away it can fall").after(16, "it lands"),
            ab("Satellite", 4.4, "when you catch them", SLOW, "Catch the enemy you look at and pull them into an orbit around you. After one and a half turns you let go, and they fly where you look.")
                    .reach(22, "far away they can be").lasts(30, "they circle you"),
            ab("Fall Up", 1.1, "per half second", SLOW, "Turn gravity around where you look. Everyone falls up and hangs there, helpless. Then it comes back, five times as strong.")
                    .finale(2.7, "when they hit the ground").size(7.5, "far around that place it works").reach(22, "far away that place can be").lasts(100, "up is down")),

    GEODE("Geode", "Crystal", RARE, Material.AMETHYST_CLUSTER, "❖", "crystallized",
            "Beauty sharp enough to kill. Geode grows spikes, cages and razor shards.",
            Theme.of(0xE58CFF, 0x7B3FD1, 0xFFE6FF, Material.AMETHYST_BLOCK, Material.PINK_STAINED_GLASS, "❖◆◇",
                    Sound.BLOCK_AMETHYST_CLUSTER_PLACE, Sound.BLOCK_AMETHYST_CLUSTER_BREAK),
            Passive.effect("Crystalline", "Permanent Resistance I.", PotionEffectType.RESISTANCE, 0),
            ab("Shatterstar", 4.2, "once", SLOW, "Throw a crystal as big as your head. On its way it breaks into seven splinters that fly on like a fan.")
                    .size(1.2, "close it has to pass somebody").reach(22, "far it flies").count(7, "Splinters"),
            ab("Prism", 2.5, "per beam", WEAKNESS, "A prism floats where you look and breaks the light into three beams. They turn around it for 6 seconds and burn whoever they touch.")
                    .reach(8, "long the beams are").lasts(120, "the prism shines"),
            ab("Crystal Tide", 1.3, "per wave", ROOT, "Stamp on the ground, and crystals roll away from you in eight waves, like rings on a pond.")
                    .size(8, "far the waves roll").lasts(80, "the waves keep coming")),

    GRIMOIRE("Grimoire", "Arcane", EPIC, Material.ENCHANTED_BOOK, "ᚨ", "unwritten",
            "The raw language of magic, bound in one book. Grimoire writes runes into reality and detonates them.",
            Theme.of(0x8F5CFF, 0x00BFFF, 0xFF8CFF, Material.LAPIS_BLOCK, Material.BLUE_STAINED_GLASS, "ᚠᚢᚦᚨᚱᚲᚷᚹ",
                    Sound.ENTITY_ILLUSIONER_CAST_SPELL, Sound.BLOCK_ENCHANTMENT_TABLE_USE),
            Passive.special("Quickcast", "All your cooldowns are 15% shorter.", Passive.Special.COOLDOWN_REDUCTION),
            ab("Paper Cuts", 1.9, "per page", GLOW, "Three pages fly out of your book, circle the enemy you look at and cut through them from three sides.")
                    .reach(24, "far away they can be").count(3, "Pages"),
            ab("Slammed Shut", 4.4, "when it shuts", SILENCE, "A giant book lies open under the place you look at. It slams shut on everyone who stands on it, and they lose their words and their powers for a moment.")
                    .size(3.5, "far the pages reach from the spine").reach(16, "far away it can lie").after(14, "it slams shut"),
            ab("The Last Word", 1, "per stroke", WEAKNESS, "A giant quill writes a rune around you. Everyone inside feels every stroke, and when the last one is done the word is spoken.")
                    .finale(2.7, "when the word is spoken").size(9, "big the rune is, from its middle to its edge").lasts(80, "the quill writes")),

    ASHBORN("Ashborn", "Phoenix", LEGENDARY, Material.FIRE_CHARGE, "❂", "reduced to ashes",
            "The firebird that burns and never burns out. Ashborn streaks past on wings of flame, is born again out of its own ashes and sets the sky on fire.",
            Theme.of(0xFF7B00, 0xFFD000, 0xFF2E00, Material.SHROOMLIGHT, Material.ORANGE_STAINED_GLASS, "❂✹✦",
                    Sound.ENTITY_ENDER_DRAGON_FLAP, Sound.ITEM_FIRECHARGE_USE),
            Passive.special("From the Ashes", "Once every 5 minutes, survive a killing blow and rise from the ashes.", Passive.Special.REBIRTH),
            ab("Firebird", 4.6, "when it flies through them", BURN, "Let a phoenix fly where you look. It goes through everyone on its way and rises into the sky at the end.")
                    .size(2, "close it has to pass somebody").reach(26, "far it flies"),
            ab("Egg of Rebirth", 4.6, "when it hatches", BURN, "Leave a burning egg where you stand. A little later you are born out of it again, with the health you had, in a blast of fire.")
                    .size(4, "far the blast reaches").after(50, "it hatches"),
            ab("Burning Sky", 1, "per rain of fire", BURN, "Become the phoenix and fly where you look for 4 seconds. Fire rains down on everyone below you, and you land in a blast.")
                    .finale(2.8, "when you land").size(5, "far around you the fire falls").lasts(80, "you fly")),

    // ======================== 1.16.0 ========================
    // Odinson (Mythic, a force out of myth like Pandora and Aeon) and Tengu (Legendary). Tengu brought the Cone and
    // Tornado ability types.

    ODINSON("Odinson", "Thor", MYTHIC, Material.HEAVY_CORE, "ᚦ", "hammered into the ground",
            "The son of Odin, thunderer of Asgard. His hammer strikes and always comes home, the rainbow bridge carries him into the fight, and even the serpent that lies around the world comes when he calls.",
            Theme.of(0x7EC8FF, 0x1D2A4D, 0xFFF07A, Material.IRON_BLOCK, Material.LIGHT_BLUE_STAINED_GLASS, "ᚦᚢᚱᛏ",
                    Sound.ITEM_TRIDENT_THUNDER, Sound.ENTITY_LIGHTNING_BOLT_IMPACT),
            Passive.effects("Odin's Blood", "Thunder runs in your blood: permanent Strength I and Speed I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.STRENGTH, 0),
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Worthy", 2.9, "per blow", NONE, "Throw Mjölnir where you look. It comes down with lightning, waits for a moment, and flies back to your hand through everyone in its way.")
                    .size(2.5, "far the lightning reaches").reach(26, "far you can throw it").after(14, "it comes back"),
            ab("Bifrost", 4.8, "when you arrive", BLIND, "The rainbow bridge takes you up and sets you down where you look, right among your enemies.")
                    .size(5, "far the blow reaches when you arrive").reach(24, "far away it can set you down").after(14, "you arrive"),
            ab("World Serpent", 1, "per squeeze", SLOW, "The serpent that lies around the world comes up where you look and winds itself around everyone there, with lightning on its scales.")
                    .size(7, "wide its coils are").reach(26, "far away it can come up").lasts(80, "it holds them")),

    TENGU("Tengu", "Susanoo", LEGENDARY, Material.DIAMOND_SWORD, "⚔", "cut down by the storm",
            "The winged mountain spirit and master of the blade, who taught swordsmen in the heart of the storm. Tengu cuts before anyone sees the blade, and its fans move the storm itself.",
            Theme.of(0xA9B8FF, 0x1A1F3D, 0xE6F3FF, Material.CALCITE, Material.BLUE_STAINED_GLASS, "嵐雷風刀",
                    Sound.ENTITY_PLAYER_ATTACK_SWEEP, Sound.ITEM_TRIDENT_HIT),
            Passive.effect("Mountain Spirit", "Permanent Strength I.", PotionEffectType.STRENGTH, 0),
            ab("One Cut", 4.6, "when the cut opens", WEAKNESS, "You are already behind them. A moment later everyone you passed is cut.")
                    .size(1.6, "close you have to pass somebody").reach(10, "far you go").after(10, "the cut opens"),
            ab("Homecoming", 1, "per feather", SLOW, "Throw eight feathers in a fan. They hang in the air for a moment, and then all of them come home to you, through whoever stands in between. Nobody is hit by more than four of them.")
                    .reach(14, "far they fly").count(8, "Feathers"),
            ab("The Great Tengu", 1, "per beat", SLOW, "A giant mask appears behind you with two fans of feathers. For 6 seconds it beats them where you look and blows everyone away.")
                    .reach(11, "far the gusts reach").lasts(120, "it stays with you")),

    // ======================== 1.32.0 ========================
    // Ten new powers, two of every rarity from Common to Mythic. Like every power they have 5 abilities and 3 ultimates
    // to choose from, none of them sharing a type. Their old name is their name: they never had another one.

    BRAMBLE("Bramble", "Bramble", COMMON, Material.SWEET_BERRIES, "❦", "overgrown",
            "The wild that takes everything back. Bramble binds its prey in roots and thorns and drags it into the undergrowth, while the whole forest fights at its side.",
            Theme.of(0x5DBB63, 0x2E4A1E, 0xE57373, Material.MOSS_BLOCK, Material.GREEN_STAINED_GLASS, "❦✿❀✾",
                    Sound.BLOCK_CHORUS_FLOWER_GROW, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH),
            Passive.special("Sunleaf", "Heals you half a heart every 2 seconds while you stand in sunlight.", Passive.Special.PHOTOSYNTHESIS),
            ab("Flytrap", 4, "when it snaps", ROOT, "Plant a flytrap where you look. It waits for 15 seconds, snaps at the first enemy who comes close and holds them.")
                    .size(2.2, "close somebody has to come").reach(16, "far away you can plant it").lasts(300, "it waits"),
            ab("Vine Swing", 4, "when you kick them", SLOW, "Throw a vine at the place you look at. It pulls you there, and you kick everyone who stands in your way.")
                    .size(3, "far your kick reaches").reach(22, "long the vine is"),
            ab("Angry Forest", 1.3, "per blow", ROOT, "Five trees with angry faces grow around the place you look at. Their roots hold everyone in there, and they beat down on them with their crowns.")
                    .size(7, "wide the forest is, from its middle").reach(22, "far away it can grow").lasts(80, "it stays")),

    TORRENT("Torrent", "Torrent", COMMON, Material.HEART_OF_THE_SEA, "♒", "swept away",
            "The flood that answers to no shore. Torrent hits like a breaking wave, drags its enemies into the deep and moves like water itself.",
            Theme.of(0x1E88E5, 0x0D2B4E, 0xB3E5FC, Material.PRISMARINE, Material.LIGHT_BLUE_STAINED_GLASS, "≈∿♒◌",
                    Sound.ITEM_TRIDENT_RIPTIDE_1, Sound.ENTITY_PLAYER_SPLASH),
            Passive.effects("Tideborn", "Permanent Speed I, Water Breathing and Dolphin's Grace.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.WATER_BREATHING, 0),
                    new Passive.Buff(PotionEffectType.DOLPHINS_GRACE, 0)),
            ab("Bubble", 4, "when it catches them", SLOW, "Blow a big bubble. It catches the first enemy it touches, floats up with them and pops.")
                    .reach(24, "far it flies").lasts(30, "it floats up"),
            ab("Surf's Up", 4, "when the wave takes them", NONE, "Ride a wave where you look and take everyone in front of you along, until it breaks.")
                    .size(3, "wide the wave is to each side").lasts(30, "you ride it"),
            ab("Kraken", 1, "per blow", NAUSEA, "Dark water rises where you look, and out of it come the arms of the kraken. They beat everyone in there, and at the end they squeeze.")
                    .finale(2.5, "when they squeeze").size(7, "wide the water is, from its middle").reach(24, "far away it can rise").lasts(100, "the kraken stays")),

    MIASMA("Miasma", "Miasma", RARE, Material.POISONOUS_POTATO, "☣", "rotted away",
            "The breath of the plague. Miasma poisons the air, curses its prey with sickness and walks unharmed through its own clouds.",
            Theme.of(0xA4D233, 0x33402A, 0xE6FF5C, Material.SLIME_BLOCK, Material.LIME_STAINED_GLASS, "☣◍❉☠",
                    Sound.ENTITY_PUFFER_FISH_BLOW_UP, Sound.ENTITY_SLIME_SQUISH),
            Passive.effects("Plaguebearer", "You are immune to poison, and permanent Speed I.", Passive.Special.POISON_IMMUNE,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Wasps", 1.1, "per sting", POISON, "Throw a nest at the enemy you look at. The wasps follow them wherever they run and sting them five times.")
                    .reach(22, "far away they can be").lasts(50, "the wasps stay"),
            ab("Plague Toad", 4.2, "when it bursts", POISON, "Let go of a toad that is full of poison. It hops after the closest enemy and bursts.")
                    .size(3.5, "far the poison splashes").reach(20, "far it can hop"),
            ab("Creeping Fog", 1.7, "per second", POISON, "A green fog comes up where you look. It grows and grows for 6 seconds, and nobody who breathes it stays well.")
                    .size(9, "wide the fog gets, from its middle").reach(24, "far away it can come up").lasts(120, "it grows")),

    VOLT("Volt", "Volt", RARE, Material.LIGHTNING_ROD, "☇", "fried",
            "Raw current in a human shape. Volt moves at the speed of a spark, chains shocks through crowds and overloads everything it touches.",
            Theme.of(0x00E5FF, 0x0A1A3F, 0xFFFF8D, Material.COPPER_BLOCK, Material.CYAN_STAINED_GLASS, "☇⌁ϟ⚡",
                    Sound.BLOCK_BEACON_POWER_SELECT, Sound.ENTITY_LIGHTNING_BOLT_IMPACT),
            Passive.effects("Live Wire", "Current runs through you: permanent Speed I and Haste I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.HASTE, 0)),
            ab("Ball Lightning", 4.2, "once", SLOW, "A ball of lightning floats slowly ahead of you. It strikes up to four enemies who get close to it, once each.")
                    .size(4.5, "close they have to get").reach(22, "far it floats").count(4, "Enemies it strikes"),
            ab("Live Wire", 4.2, "per enemy", BLIND, "Become lightning and jump from enemy to enemy, up to three of them. With nobody there you just jump ahead.")
                    .reach(18, "far away the enemies can be").count(3, "Enemies you jump to"),
            ab("High Voltage", 1, "per shock", SLOW, "Three coils rise around the place you look at, with lightning between them. Nobody gets out of the triangle, and everyone in it is shocked twice a second.")
                    .size(8, "far the coils stand from the middle").reach(22, "far away that place can be").lasts(120, "the current flows")),

    ECHO("Echo", "Echo", EPIC, Material.SCULK_SHRIEKER, "♫", "deafened",
            "The scream from the deep dark. Echo hunts by sound, smothers its prey in darkness and tears them apart with sonic booms.",
            Theme.of(0x139B9E, 0x020D10, 0xD8F7F2, Material.SCULK, Material.BLACK_STAINED_GLASS, "♫♪◌◎",
                    Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, Sound.ENTITY_WARDEN_SONIC_BOOM),
            Passive.effects("Sculk Sight", "You see in the dark and move like an echo: permanent Night Vision and Speed I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.NIGHT_VISION, 0),
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Ricochet", 4.4, "once", DARKNESS, "Sing a note. It bounces off walls and off the ground up to five times, always toward the closest enemy, and it gets higher every time.")
                    .size(1.6, "close it has to pass somebody").reach(40, "far it can travel in all").count(5, "Bounces"),
            ab("Stolen Voice", 4.4, "when they scream", SILENCE, "Steal the voice of the enemy you look at and make it scream. It hits them and everyone around them, and they have no voice left for their powers.")
                    .size(4.5, "far the scream reaches").reach(22, "far away they can be").after(12, "they scream"),
            ab("Crescendo", 1, "per beat", DARKNESS, "The music starts. Beat after beat goes out from you, each of them wider than the last, until the final chord.")
                    .finale(2.7, "with the final chord").size(10, "far the last beats reach").lasts(80, "the music plays")),

    ALCHEMIST("Alchemist", "Alchemist", EPIC, Material.BREWING_STAND, "⚗", "dissolved",
            "Every bottle is a weapon. The Alchemist hurls acid, brews curses and drinks elixirs that turn any fight around.",
            Theme.of(0xE040FB, 0x1B1035, 0x76FF03, Material.CAULDRON, Material.MAGENTA_STAINED_GLASS, "⚗☿♁☉",
                    Sound.BLOCK_BREWING_STAND_BREW, Sound.ENTITY_SPLASH_POTION_BREAK),
            Passive.effects("Philosopher's Draught", "You drink your own elixirs: permanent Speed I and Fire Resistance.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 0),
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0)),
            ab("Chain Reaction", 4.4, "once", WEAKNESS, "Throw a flask. It bursts into five smaller ones, and they burst too.")
                    .size(2.5, "far each flask splashes").reach(22, "far you can throw it").count(5, "Small flasks"),
            ab("Shrinking Brew", 4.4, "when it breaks", SLOW, "Throw a brew that makes everyone it splashes half as big for 5 seconds.")
                    .size(3, "far it splashes").reach(18, "far you can throw it").lasts(100, "they stay small"),
            ab("Midas Touch", 1.4, "per half second", ROOT, "Everyone around the place you look at slowly turns into gold, from the feet up, until they can't move at all.")
                    .size(7, "far around that place it works").reach(22, "far away that place can be").lasts(80, "the gold rises")),

    DRAKON("Drakon", "Drakon", LEGENDARY, Material.DRAGON_HEAD, "⧫", "scorched",
            "The last dragon of the End. Drakon breathes searing violet flame, beats the air with vast wings and falls on its prey from the clouds.",
            Theme.of(0x9C27B0, 0x120016, 0xFF4FD8, Material.PURPUR_BLOCK, Material.PURPLE_STAINED_GLASS, "⧫◆◇⬥",
                    Sound.ENTITY_ENDER_DRAGON_GROWL, Sound.ENTITY_ENDER_DRAGON_SHOOT),
            Passive.effects("Dragonhide", "Dragon scales cover you: permanent Fire Resistance and Resistance I, and you never take fall damage.",
                    Passive.Special.NO_FALL,
                    new Passive.Buff(PotionEffectType.FIRE_RESISTANCE, 0),
                    new Passive.Buff(PotionEffectType.RESISTANCE, 0)),
            ab("Snapping Jaws", 4.6, "per bite", BURN, "A dragon's head shoots out of you on its long neck, snaps at everyone in its way and pulls them back with it.")
                    .size(1.8, "wide the head bites").reach(11, "far the neck reaches"),
            ab("Roar of Dread", 4.6, "once", NONE, "Roar like the last dragon. Everyone around you turns around and runs, whether they want to or not.")
                    .size(8, "far they can hear you").lasts(20, "they run"),
            ab("Dragonstrafe", 1, "per burn", BURN, "A dragon comes out of the clouds behind you, flies where you look and burns a road into the ground. The road keeps burning.")
                    .size(3.5, "wide the road is, from its middle to its side").reach(34, "long the road is").lasts(80, "the road burns")),

    REAPER("Reaper", "Reaper", LEGENDARY, Material.NETHERITE_HOE, "☠", "reaped",
            "Death walks the battlefield with a scythe in hand. The Reaper harvests souls, marks the doomed and grows stronger with every life it takes.",
            Theme.of(0xCFD8DC, 0x0B0B10, 0x4DD0E1, Material.SOUL_SOIL, Material.BLACK_STAINED_GLASS, "☠✝⚰☾",
                    Sound.ENTITY_VEX_CHARGE, Sound.ENTITY_PHANTOM_BITE),
            Passive.effects("Soul Harvest", "Every soul you reap heals you for 2❤, and death keeps you light on your feet: permanent Speed I.",
                    Passive.Special.HEAL_ON_KILL,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Harvest", 2.8, "per cut", WITHER, "A scythe comes down far in front of you and sweeps back to your feet. It cuts everyone it catches, drags them along and cuts them again.")
                    .size(3, "wide the scythe cuts to each side").reach(12, "far away it comes down"),
            ab("Last Candle", 4.6, "when it goes out", SLOW, "Light a candle over the enemy you look at. When it has burned down, death brings them to you, wherever they ran.")
                    .reach(20, "far away they can be").after(60, "it goes out"),
            ab("Death Walks", 1.4, "per swing", ROOT, "Death himself steps out where you look. He goes from one enemy to the next and swings his scythe eight times.")
                    .size(4, "far each swing reaches").reach(22, "far away he can step out").lasts(80, "he stays")),

    FENRIR("Fenrir", "Fenrir", MYTHIC, Material.BONE, "ᚠ", "devoured",
            "The great wolf whose jaws will swallow the sun. Fenrir broke every chain the gods forged, and now it hunts: fast as the north wind, with a howl that breaks the will of its prey.",
            Theme.of(0x9EA7B8, 0x141821, 0xFF3030, Material.BONE_BLOCK, Material.GRAY_STAINED_GLASS, "ᚠᛖᚾᚱᛁ",
                    Sound.ENTITY_RAVAGER_ROAR, Sound.ENTITY_WOLF_GROWL),
            Passive.effects("Alpha", "The hunt never ends: permanent Speed II and Strength I.", Passive.Special.NONE,
                    new Passive.Buff(PotionEffectType.SPEED, 1),
                    new Passive.Buff(PotionEffectType.STRENGTH, 0)),
            ab("The Pack", 4.8, "per bite", SLOW, "Three wolves run ahead of you. Each of them hunts down an enemy and bites.")
                    .reach(22, "far they hunt").count(3, "Wolves"),
            ab("Over the Shoulder", 4.8, "when you bite", WITHER, "Lunge at the enemy you look at, sink your teeth in and throw them over your shoulder, far behind you.")
                    .reach(14, "far away they can be"),
            ab("True Form", 5.8, "when you howl", KNOCKUP, "Howl, and throw everyone around you off their feet. Then you are as big as the wolf of the legends for 10 seconds: your blows are harder, and you shrug off theirs.")
                    .size(6, "far the howl reaches").lasts(200, "you stay that big")),

    DJINN("Djinn", "Djinn", MYTHIC, Material.GLASS_BOTTLE, "⚱", "wished away",
            "Bound to a lamp for a thousand years and free at last. The Djinn twists sand, smoke and wishes into weapons: it strikes with a fist of smoke, is in four places at once and wakes what sleeps in the dunes.",
            Theme.of(0xFFC94D, 0x3A0F5C, 0x2EF2E2, Material.CUT_SANDSTONE, Material.YELLOW_STAINED_GLASS, "⚱✶✷❈",
                    Sound.ENTITY_BREEZE_WIND_BURST, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE),
            Passive.effects("Wishmaster", "Every wish comes faster: all your cooldowns are 15% shorter, and permanent Speed I.",
                    Passive.Special.COOLDOWN_REDUCTION,
                    new Passive.Buff(PotionEffectType.SPEED, 0)),
            ab("Genie's Fist", 4.8, "when it hits", BLIND, "A giant fist of smoke shoots out of your lamp and punches everyone in its way into the distance.")
                    .size(2, "wide the fist is, from its middle").reach(10, "far it reaches"),
            ab("Shell Game", 4.8, "when you meet", NAUSEA, "Suddenly there are four of you, one on every side of the enemy you look at. All four run at them at once, and only one is real.")
                    .size(3, "far the blow reaches when you meet").reach(24, "far away they can be").after(18, "you meet"),
            ab("Worm of the Dunes", 1, "per bite", BLIND, "The ground where you look turns into sand, and something moves in it. For 6 seconds it bursts out again and again, right under the enemies who are on it.")
                    .size(8, "wide the sand is, from its middle").reach(24, "far away it can be").lasts(120, "it hunts"));

    /** How many abilities every player has: ability 1, ability 2 and the ultimate. */
    public static final int SLOTS = 3;

    private final String displayName;
    /** The name the power had before 1.26.0, like "StrikeDown". */
    private final String oldName;
    private final Rarity rarity;
    private final Material icon;
    private final String glyph;
    private final String verb;
    private final String lore;
    private final Theme theme;
    private final Passive passive;
    /** Ability 1, ability 2 and the ultimate. */
    private final AbilitySpec[] abilities;

    Power(String displayName, String oldName, Rarity rarity, Material icon, String glyph, String verb, String lore,
          Theme theme, Passive passive, AbilitySpec.Draft one, AbilitySpec.Draft two, AbilitySpec.Draft ultimate) {
        this.displayName = displayName;
        this.oldName = oldName;
        this.rarity = rarity;
        this.icon = icon;
        this.glyph = glyph;
        this.verb = verb;
        this.lore = lore;
        this.theme = theme;
        this.passive = passive;
        this.abilities = new AbilitySpec[]{one.done(false), two.done(false), ultimate.done(true)};
    }

    public String displayName() { return displayName; }
    public Rarity rarity() { return rarity; }
    public Material icon() { return icon; }
    public String glyph() { return glyph; }
    public String verb() { return verb; }
    public String lore() { return lore; }
    public Theme theme() { return theme; }
    public Passive passive() { return passive; }

    /**
     * True for the powers whose passive is on unless config.yml says otherwise: since 2.4.0 only the VoidBorn ones, Void and Eclipse.
     * Every other power has no passive (powers.<id>.passive.enabled is false; true turns its old one back on).
     */
    public boolean passiveByDefault() { return rarity == SECRET; }

    /** The powers with a passive, by name, for the menus and the explanations in config.yml: "Void and Eclipse". */
    public static String withPassive() { return EREBUS.displayName + " and " + UMBRA.displayName; }

    /** The name this power had before 1.26.0, like "StrikeDown" for Starfall. */
    public String oldName() { return oldName; }

    /** Its folder in config.yml before 1.26.0, like "strikedown" (powers.strikedown). */
    public String oldId() { return oldName.toLowerCase(Locale.ROOT); }

    /** Ability 1, ability 2 or the ultimate (3): the same numbers as its folders in config.yml (powers.<id>.abilities). */
    public AbilitySpec ability(int slot) {
        return abilities[Math.max(1, Math.min(abilities.length, slot)) - 1];
    }

    /** How many abilities a player has: 3 for every power (one had 5 until 1.29.0). */
    public int abilityCount() {
        return SLOTS;
    }

    /** True for the slot of the ultimate (3). */
    public static boolean isUltimateSlot(int slot) {
        return slot == SLOTS;
    }

    /**
     * The two powers with the grandest effects of all, Void and Eclipse: whatever they do gets extra layers of light (Displays, Moves).
     * That is only how it looks, not what it does.
     */
    public boolean grand() {
        return this == EREBUS || this == UMBRA;
    }

    /**
     * The keys everybody starts with (each player can pick their own in /power -> Controls, see PowerManager.combos).
     * controls.layout: shift (the default since 1.17.1). F on its own swaps items between your hands like normal. Hold
     * Shift and tap F once, twice or three times for abilities 1 to 3. (The 5-key layouts are from when Erebus had 5
     * abilities; they are only kept so nothing that asks for them breaks.)
     */
    private static final Combo[] SHIFT_3 = {Combo.SHIFT_F, Combo.SHIFT_F2, Combo.SHIFT_F3};
    private static final Combo[] SHIFT_5 = {Combo.SHIFT_F, Combo.SHIFT_F2, Combo.SHIFT_F3, Combo.F3, Combo.F2};
    /** controls.layout: classic. F alone casts too, so it never swaps hands: F, Shift+F, Shift+F F. */
    private static final Combo[] CLASSIC_3 = {Combo.F, Combo.SHIFT_F, Combo.SHIFT_F2};
    private static final Combo[] CLASSIC_5 = {Combo.F, Combo.SHIFT_F, Combo.SHIFT_F3, Combo.SHIFT_F2, Combo.F2};

    /** True = the shift controls, false = the classic ones. Set from controls.layout whenever config.yml is loaded. */
    private static volatile boolean shiftLayout = true;

    public static void useShiftLayout(boolean shift) {
        shiftLayout = shift;
    }

    /** True if the server's keys are the shift controls (F on its own swaps hands like normal). */
    public static boolean shiftLayout() {
        return shiftLayout;
    }

    /** The keys a player starts with for a power with this many abilities (3; 5 is only for old saved keys). */
    public static Combo[] defaultCombos(int abilityCount) {
        if (abilityCount >= 5) return (shiftLayout ? SHIFT_5 : CLASSIC_5).clone();
        return (shiftLayout ? SHIFT_3 : CLASSIC_3).clone();
    }

    /**
     * The keys players without a swap-hands key (F) start with (1.42.0, controls.bedrock-keys): Bedrock Edition players
     * (phones, consoles and Windows, through Geyser) and Java 1.8. Sneak + Jump, Jump twice quickly and Sneak twice
     * quickly: every Bedrock device has those keys, and old Java versions send them too (through ViaBackwards).
     */
    private static final Combo[] BEDROCK_3 = {Combo.SHIFT_JUMP, Combo.DOUBLE_JUMP, Combo.DOUBLE_SHIFT};
    private static volatile Combo[] bedrockKeys = BEDROCK_3;

    /** Sets controls.bedrock-keys whenever config.yml is loaded (a wrong list keeps the defaults; ConfigCheck says why). */
    public static void useBedrockKeys(List<String> names) {
        Combo[] keys = parseKeys(names);
        bedrockKeys = keys != null ? keys : BEDROCK_3;
    }

    /** One key name for each slot, like SHIFT_JUMP, no key twice, or null if the list isn't like that. */
    public static Combo[] parseKeys(List<String> names) {
        if (names == null || names.size() != SLOTS) return null;
        return Combo.parse(String.join(",", names), SLOTS);
    }

    /** The keys a player without a swap-hands key starts with (abilityCount 3; 5 is only for old saved keys). */
    public static Combo[] bedrockCombos(int abilityCount) {
        if (abilityCount >= 5) return defaultCombos(abilityCount);
        return bedrockKeys.clone();
    }

    /**
     * Its folder in config.yml (powers.<id>) and its name in commands: the constant's name in lower case, except for the two whose
     * constant still has an old name because players' saved powers use it (Void is EREBUS, Eclipse is UMBRA).
     */
    public String id() {
        return (this == EREBUS || this == UMBRA ? displayName : name()).toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.text(glyph + " " + displayName, theme.text())
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false);
    }

    /** What Void and Eclipse were called in 2.10.0 and 2.10.1: commands and old settings still find them by it. Null for every other power. */
    public String nameIn210() { return this == EREBUS ? "Oblivion" : this == UMBRA ? "Solaris" : null; }

    /** A power from its id or name, new or old: "void", "erebus" (1.26.0 to 1.33.0) and "oblivion" (2.10.0) all give Void. */
    public static Power fromId(String id) {
        if (id == null) return null;
        String s = id.trim();
        for (Power p : values()) {
            if (p.name().equalsIgnoreCase(s) || p.displayName.equalsIgnoreCase(s) || p.oldName.equalsIgnoreCase(s) || s.equalsIgnoreCase(p.nameIn210())) return p;
        }
        return null;
    }
}
