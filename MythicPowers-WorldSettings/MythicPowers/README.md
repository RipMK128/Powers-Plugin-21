# MythicPowers (Paper 1.21.11)

On their first join, every player picks one of **the Cards of Fate** (1.44.0): five cards dealt face down in front of
them, and the one they pick turns over to show 1 of 30 powers (see below). Every
power has **2 abilities and an ultimate**, and no two of the 90 are alike (2.10.0). The rarest rarity is **VoidBorn**:
it holds **Void** and **Eclipse**, 1 roll in 100 lands on one of them, and they are the only powers with a passive (2.4.0). Your
power's orb floats at your left side and points the way you look (2.2.0). A skill bar above the hotbar has a tile for every
ability, and every menu looks like it (2.7.0). Every effect is made of drawn light (2.8.0) and 3D things (2.10.0), and every
sound (1.41.0), orb and icon (2.1.0) is MythicPowers' own too.
When you get a power it speaks to you, and the rarer it is, the prouder it is (2.3.0).

**2.11.0:** **VoidBorn is back, with Void and Eclipse in it.** (2.10.0 had called them Oblivion and Solaris and made them Mythic.) The
rarity has its own straight chance again, like until 2.9.4: 1 roll in 100 lands on it, about 1 in 200 for each of the two, and the six
Mythic powers are as likely as they were then. The two keep their new abilities of 2.10.0; how hard they hit and how fast they recharge
didn't change. The big title for the whole server is for VoidBorn rolls only again. Whoever has one of the two keeps it, with all their
kills, and is told its name once.
An existing config.yml changes over by itself. A file of 2.10.0 or 2.10.1 is kept as `config-before-2.11.yml`, and VoidBorn gets the chance
it had before those versions, if their copy (`config-before-2.10.yml`) is still there; otherwise it is the usual 1%. The resource pack didn't change.

**2.10.1:** a hunt for bugs in 2.10.0. Fixed: whoever an ability hides (Between Worlds, Crimson Hunt, Swarm of Bats...) vanished from
everybody's player list (TAB) too, as if they had left; abilities aimed at water appeared at the bottom of the lake (now they stand on its
surface, and a diver still gets the ground down there); Geode's first ability was called SHAT-TERSTAR on its card in `/power`, and long names
touched the edge of theirs; abilities dragged animals and villagers out of a claim; Save Point could put somebody into a block that had been
built there in the meantime; and if anything ever goes wrong while an ability begins, it still has its cooldown, nothing of it stays behind and
nobody stays invisible.

**2.10.0:** **90 new abilities, and no two of them are alike.** Until now all powers shared 34 kinds of abilities: seven of them had
the same prison, only in other colours. Now each of the 30 powers has three that nobody else has: a flytrap that waits for somebody, a giant
die, a coffin, a kraken, a volcano, a clock on the ground whose hands sweep through everyone (see "The 90 abilities" below). How hard they
hit and how fast they recharge is exactly what it was.
Void was called Oblivion and Eclipse Solaris, both were Mythic, and the VoidBorn rarity was gone (2.11.0 took all of that back). Their
abilities have the grandest looks of all, and while one of their ultimates goes on, night falls for everybody within 80 blocks
(`vfx.dark-sky`). The list of other abilities that a server could let its players choose
from (`choices.enabled`, off since 1.34.0) is gone.
An existing config.yml changes over by itself: the old abilities leave the file, and what was set
about ability 1, ability 2 and the ultimate (how hard they hit, their own cooldown, on or off) counts for the new ones. The old file is
kept as `config-before-2.10.yml`. Players' games download the resource pack once more (about 6 MB).

**2.9.4:** **the same cooldowns for every power:** 15 seconds for ability 1, 30 for ability 2 and 100 for the ultimate. Until now every
ability had its own (12 to 36 seconds, ultimates 2 to 3 minutes). They are three numbers in one place now: `/power config` ›
Abilities, or `abilities:` in config.yml. An existing config.yml changes over by itself, for every power; if somebody had picked
cooldowns, the old file is kept as `config-before-2.9.4.yml`.

**2.9.3:** **the light around players is back.** Specks, sparks, rings, lightning and the orb's stream of light are around everybody
again, exactly like in 2.9.0. Whoever doesn't want them types `/power particles off`, and `/power orbs off` for the orb; what a
player chose in 2.9.2 stays. An existing config.yml changes over by itself.

**2.9.2:** **every player chooses.** `/power orbs on` or `off`: the orb at your side (off = nobody sees one around you).
`/power particles on` or `off`: the light that floats around you. Both are in the `/power` menu too, and they stay when you log out.
Until somebody chooses, they have their orb and no particles (since 2.9.3 they have both). `/power orb`, which only changed your
own view of it, is `/power orbs view` now.

**2.9.1:** **no more light around players** (2.9.3 brought it back). Specks, sparks, rings and lightning no longer float around
somebody who casts nothing, and the orb no longer leaves a stream of light behind. Only the orb is left, at everybody's side. What
abilities and ultimates look like is the same.

**2.9.0:** **30 powers.** The twenty that 1.40.0 had added are out again (their names are under "The 30 powers" below). Whoever had one of
them gets a new power for free the next time they join, and keeps all their kills. Every rarity is as likely as it was: with fewer
powers a Mythic one would suddenly have been almost twice as likely, so the weights in config.yml go up by themselves
(`rarity-weights`), also where you had changed them. A copy of your old file is kept as `config-before-2.9.yml`. The whole Codex fits on
one page, and the resource pack is about a megabyte smaller (about 4 MB), so players' games download it once more.

**2.8.1:** fixed: **the names over other players' heads were gone** (their orb rode on them in everybody's game, see "Your orb");
wings, shields and signs were a little ahead of somebody who runs; everybody saw only dust where the owner's link (`sounds.url`)
still has an older pack; players without the resource pack saw no effects at all where `vfx.other-versions-particles` is off; the dealer
of the Cards of Fate left with one of Minecraft's sounds; spikes and fire around an ultimate floated or were buried where the
ground isn't flat; ability names with signs like & or ! had little boxes on their cards in `/power`; `/power orb` said that it worked
on a server without orbs. A new test (`tests/ChaosTest.java`) lets eight players do random things all at once for a long time.

**2.8.0:** **real light, dark sounds, and an orb that never leaves you.** Until now every effect was made of flat, coloured
squares. Now it is drawn light: explosions that billow and turn to smoke, lightning, shock waves, a magic circle for every kind
of power, sparks in the shape of each one (flames, snowflakes, skulls, feathers...), tornadoes, portals, and hands and spikes
that come out of the ground (see "Real light" below). Every ultimate shows something of its power: wings that beat, a wraith or
a skull over the caster, an eye in the sky, fire. It takes less than half as many entities as before. All 114 sounds are made
anew with models of real throats, bones, iron, stone, storms and caves: darker, scarier, and less like a computer (see
"Sounds"). Your orb rides on you now, so it doesn't lag behind, doesn't vanish, and you also see it yourself (see "Your orb").
The Cards of Fate are bigger, drawn cards with an eye on their back, and a hooded figure deals them. `/power` is a screen of its
own with a card for every ability. The skill bar shows how far it is to your next unlock and how much your last cast did. An
existing config.yml changes over by itself, and players' games download the resource pack once more (about 5 MB).

**2.7.0:** **a new skill bar, dark menus, and a long list of fixed bugs.** The line of text above the hotbar is a real skill
bar now: your orb and a tile for every ability, with the cooldown turning away like the hand of a clock (see "The skill bar"
below). Every menu has the same dark look. What happens around you (an ultimate, a kill, meteors) is in a bar at the top of the
screen, so it never covers your cooldowns. Fixed, among others: shots flew through walls one block thick; a blink could end
half inside a wall and a rewind in blocks that somebody had put there; players hung in the air as if they were stuck when they
came down from an ultimate; a vortex or a tornado dragged players out of a spawn or a claim where nobody can hurt them; the
Reverse Card was lost when its player left right after using it, and used up when they only opened a chest; coming back to the
server ended a silence; and after a `/reload` the items of an open menu could be taken out. An existing config.yml changes over
by itself, and players' games download the resource pack once more. HOW-TO-BUILD.txt lists everything.

**2.6.0:** **a power only speaks when you get it.** It says what it thinks of that, in the chat and on the screen, and
nothing more: `/chat` and talking out loud are gone (see "Its first words" below). The Common powers, which were humble
until now, are proud too. An existing config.yml changes over by itself.

**2.5.0:** **ascending is gone again:** no souls, no forms with wings and gifts, no last blast and no `/power ascend`. Kill
streaks, mastery and the statistics stay.

**2.4.0:** **only the VoidBorn powers have a passive.** Void and Eclipse give Fire Resistance II, Strength II, Speed II and
Dolphin's Grace II, for as long as a player has them. The other 48 powers have no passive effect at all. An existing
config.yml changes over by itself (see "Passives" below). After a teleport or a leap nobody takes fall damage until they
land.

**2.3.1:** bug fixes. Warnings above the hotbar stay long enough to read, leaving a cage or a leap by a teleport no longer
throws players around, Rewind can't undo a death, a death that another plugin cancels is no kill, statistics are always saved
when the server stops, a chat line is never taken for a setting after you opened a menu again, and a power always answers a
serious message, even before its first words.

**2.3.0:** **the powers speak.** Each of the 50 powers has its own personality, and the rarer it is, the more arrogant it is.
When you get it, it says what it thinks of that: "So THIS is the mortal who gets my power." (see "Its first words" below).
Until 2.6.0 you could also talk to it with `/chat`.

**2.2.1:** the orbs that abilities make don't spin either: they point where they fly (see "Your orb" below).

**2.2.0:** **one orb** instead of three that circle you. It floats at your left side, about as big as a head, it doesn't
spin, and it points the way you look. A cast throws it forward (see "Your orb" below). `vfx.aura-orb-style: circle`
brings the circling orbs back.

**2.1.0:** no more Minecraft heads. Every power has **its own 3D orb**, made only for MythicPowers, and every ability type
and menu button its own drawn icon (see "The orbs and icons" below). They come in the MythicPowers Resource Pack, which
now goes through the game's own port, so no other port has to be open. `/power pack` (it was `/power sounds`) sends it
again.

**2.0.0 "Ascension"** (2.5.0 took ascending out again; kill streaks, mastery and the statistics stayed): fight to fill your **souls** (the damage you deal and take, and your kills). When they are full,
stand still and hold Sneak (or type `/power ascend`) and you **ascend**: for 20 seconds you wear your power's form, with
wings, a crown and a sigil of light in the power's own colours. Your abilities recharge twice as fast, you take less
damage and hit harder, pressing Jump in the air beats your wings, and every form has a **gift** of its own (lightning,
fire, frost, a pull, healing, a shield that hits back, faster recharge, or a hit that goes right through you). When the
time is up the form breaks in one last blast. Also new: **kill streaks** (everyone is told), **mastery** of each power
(the more you play it, the bigger its form's wings), and `/power stats` and `/power top`. Every number is in config.yml
(the ascension, streaks and mastery sections).

**1.47.0:** even better sounds: a real-sounding room around every sound, voices and choirs made from a model of
real vocal folds and a five-formant throat, shots and swoops that really fly away or rush past (Doppler), and three
different takes of every power's cast and hit sounds so they never repeat exactly.

**1.46.0:** every sound is darker, heavier and scarier, and less synthetic: no glitter or tinkling (magic crackles
and whispers), war horns and drums in a minor key instead of bright fanfares, deep old bells, creature voices that
drift and croak like real throats. The roll's tunes are in a minor key too.

**1.45.5:** bug fixes: a roll that breaks while starting no longer leaves the player stuck; Swap no longer pulls
players out of protected areas (it hits first and only swaps if the hit counts); one player's error no longer stops
everyone's orbs and HUD; key taps don't carry over to another world.

**1.45.4:** the orbs around a player all look the same (the same size, light and path), whatever their abilities are
doing; an orb only pops for a moment when its ability is ready again.

**1.45.3:** Bedrock players see the Reverse Card's picture too, through Geyser (see "Reverse Card" below).

**1.45.2:** the Reverse Card has its own picture, a red reverse card, in the MythicPowers Resource Pack (see "Reverse
Card" below).

**1.45.1:** the Cards of Fate look a little better: a gold diamond around the star on every card's back, and a soft
light behind the card you look at that follows your picked card, taking each rarity's colour as its back climbs.

**1.45.0:** Void has 3 orbs like every other power and no orb glows (`vfx.aura-orb-glow`); Eclipse's ultimate uses
Eclipse's own orb, like Void's ultimate, instead of a flat black ball; and every sound is deeper and heavier: no more
tiny high tinkles, chirps and squeaks (see "Sounds" below).

**1.44.0:** a new roll, **the Cards of Fate** (`roll.style: cards`, the new default): a deck of five gold-edged cards
shuffles and deals itself out face down; you look at a card and click to pick it. It trembles, its back lights up
through the rarities, and it turns over to show your power; then the other cards show what else was there, often a
rarer power right beside yours. Then the same reveal as the reel (see "The Cards of Fate" below). The Reel of Fate is
still there: `roll.style: reel`.

**1.43.0:** the Reel of Fate is a slot machine you play: you pull its lever and stop the reel yourself, a near miss
creeps toward the rarer card and falls back, the card climbs up the rarities to its own, and your power's name is forged
letter by letter under confetti. It looks the part too: real cards with bright rims, a neon glow, a lit middle slot,
gems on the corners, a "✦ REEL OF FATE ✦" sign with a shine, motion blur at speed and rays of light behind your power
(see "The Reel of Fate" below).

**1.41.0:** MythicPowers has its own sounds: every one of the 114 sounds it plays is made from scratch for it, none is a
Minecraft sound (see "Sounds" below). The GitHub build makes them, so the build file changed: see HOW-TO-BUILD.txt.

**1.40.0:** Eclipse (Umbra) is back in VoidBorn next to Void, and twenty new powers came, five each for Legendary,
Epic, Rare and Common (2.9.0 took these twenty out again), so Mythic is much rarer to roll.

**1.39.0:** an ability you aim at someone (the Chain, Prison, Mark, Tether, Hook, Swap and Hex types, ultimates too)
still goes on cooldown when you miss. Before, "No target in sight" let you try again for free; now it says
"✖ Missed: no target in sight (on cooldown)", fizzles in front of you and the cooldown starts like after any cast (without
the cast effects). `abilities.cooldown-on-miss` (new section `abilities:`, `true`) turns it off again. Other reasons an
ability can't go off (no space to teleport, nothing to rewind, riding something) still cost nothing.

## Every Minecraft version (1.42.0)
The server runs Paper 1.21.11, but players can join on other Java versions (through ViaVersion, plus ViaBackwards for
older ones) and on Bedrock Edition: phones, consoles and Windows (through Geyser and Floodgate). MythicPowers finds out
which game each player has (`util.Clients`: Floodgate or Geyser for Bedrock, also Floodgate's player ids when it only
runs on a proxy, and ViaVersion's API for the Java version; all asked by name, so none of them is needed) and adapts:

- **Keys.** Bedrock and Java 1.8 have no swap-hands key (F). Unless they picked their own keys, they start with
  `controls.bedrock-keys`: Sneak + Jump (ability 1), Jump twice quickly (ability 2), Sneak twice quickly (the
  ultimate); every Bedrock device has those, and ViaBackwards sends them from old Java versions too. `/power keybinds`
  and "Press a key" work for them like for anyone, without the F keys in the list. Bedrock shows key names in text
  as "key.sneak", so its players get words instead: Sneak, Jump, Offhand (and on the bar Sneak+Jump, Jump², Sneak²).
- **Effects.** Every effect is made of display entities. Bedrock shows the floating orbs not at all and every
  panel of light as a square; Java before 1.19.4 gets full-size blocks and armor stands. So those players never get
  the displays (`PlayerTrackEntityEvent` is cancelled for them) and `fx.ParticleView` draws each one near them for them
  alone with dust in its colours every 2 ticks: beams, bars and pillars as dots along their length, sparks as dots,
  rings as circles facing them, the orbs as glowing dots. `vfx.other-versions-particles`
  turns it off, `vfx.other-versions-particle-limit` (60) caps the dust per player per update.
- **The roll.** A reel made of particles can't be read, so their roll plays on the screen (`gui.TitleRoll`): power names
  flash past in their rarity colours, slower and slower, with ticks and a heartbeat, and stop on their power; then the
  normal reveal.
- **Icons.** Icons inside text (the bar, chat) are letters of the resource pack's own font (2.1.0), so only players who
  have the pack get them, on Java from 1.16 and on Bedrock through Geyser. Everyone else gets each power's symbol
  instead (`Heads.icon` while `Clients.view` is open).

## Real light (2.8.0)
Until 2.7.0 "light" was what a server can show without a resource pack: text displays with a coloured background, so flat
squares, turned and stretched into sparks, beams and rings. Now that every player has the pack anyway, effects are made of
**drawn pictures**. They are letters of a font on those same text displays (`fx/LightFont.java`), so the game moves, turns, grows
and fades them smoothly, always at full brightness. When the server starts, the plugin draws all of them (`fx/LightArt.java`,
about a second) and puts them into the resource pack. Nothing of it comes from Minecraft, and no picture file is in this folder.

- **Every power has its own sparks**: flames for Ember, snowflakes for Glacier, feathers for Tengu, skulls for Reaper, drops of
  blood for Vampire, gears for Aeon, notes for Echo, broken pixels for Cipher... 21 kinds (`LightFont.spark`).
- **And its own magic circle**, one of eight: the arcane, fire, frost, the void, holy light, the wild, thunder, and the dead
  (`LightFont.circle`). It opens under your feet with every cast, and its two halves turn against each other.
- **Abilities are light and real things** (2.10.0): 84 things sculpted in code like the orbs, from a coffin to a kraken's arm, stand,
  fly, open and break in the world, with light around them. The Black Moon is ten blocks wide (see "The 90 abilities").
- **Ultimates have an omen** (`Displays.omen`): Seraph, Tengu and Ashborn spread wings that beat; Reaper
  and Wraith have a wraith behind them; a skull looms over Vampire, Miasma and Nightfall; an eye opens over Void,
  Graviton, Djinn and Zephyr; fire or spikes rise behind the wild, burning and frozen ones; lightning strikes around the thunder
  gods; and behind the others their circle stands like a gate. What is in front of the caster stays free.
- **A kill**: the ground cracks, and a skull or a wraith in the killer's colour rises out of the victim.
- **Hits** burst in front of the body, whoever looks at it from wherever, and the damage number jumps out: the harder the hit,
  the bigger. Nothing big starts right before anybody's own eyes.
- **It is lighter than before**: a ring used to be up to 24 small squares that were made anew all the time. Now it is one picture
  that keeps turning. All abilities together need almost 60% fewer entities.
- **Nothing flickers**: a graphics card can't tell which of two pictures is in front if they are in exactly the same place, so no
  two ever are. What is new on the ground lies on top of what is there (`Displays.lay`), a glow is a hair behind its middle.
- **Who hasn't got the pack** (it is still loading, or they said no) sees the same effects as coloured dust instead
  (`fx/ParticleView.java`), like Bedrock players.
- `vfx.real-light: false` brings the flat look from before back, for everybody. Without a pack (`sounds.pack-host: none`) it is
  used by itself.

For a new ability: `Displays` has a method for every shape of light, and `ability/Moves.java` everything else (see "How they are made"
below). To see all of it without the game, MythicPowers-build on the owner's Mac has a camera
(`effects.sh`) that films abilities and rolls.

## The orbs and icons (2.1.0)
Until 2.0.0 every power's orb and icon was a Minecraft player head with a texture from a head database, which any other
plugin can use too. Now all of them are MythicPowers' own:

- **30 orbs**, one for each power: 3D models sculpted in code out of tiny cubes, and most of them move. Void is a black
  hole with a tilted, swirling ring of light, Aeon an hourglass whose sand never stops, Seraph an eye with six burning
  wings, Miasma a plague doctor's mask, Fenrir a wolf's head that bares its teeth...
- **84 things that abilities are made of** (2.10.0): teeth, moons, a coffin, a volcano, wolves, a kraken's arms... (`Heads.Thing`).
- **90 ability icons**, one for every ability (2.10.0), **and 7 menu icons**, drawn as flat pictures in the colour of the power they
  belong to.

To see them all, open `sounds/orbs.html` in a browser: they are drawn there from the very models and pictures the game
gets, and "In the game" at the top shows a player with the orb of any power at their side (2.2.0). That page holds the
designs themselves. While the jar is built, `sounds/orbs.js` reads them out of it and writes the
models, the textures and the font into the resource pack (`sounds/generate-sounds.js` calls it), so changing a design
there changes the orb in the game.

In the game an orb is a firework star with a custom model data number (`power/Heads.java`). With the pack that star looks
like the orb. Without it (somebody who said no, or whose pack is still loading) it is a small star in the power's colour.
A first roll waits up to a minute for the pack, so new players see it with the real orbs. Bedrock can't show 3D item
models, so Bedrock players see a picture of each orb in menus and text (Geyser's `enable-custom-content` must be on).

## Sounds (1.41.0; made anew in 2.8.0: dark and real)
Every sound MythicPowers plays is its own: casts, hits, blasts, roars, thunder, the rolls, the orbs' chime, menu clicks,
92 sounds in all (210 takes, since most have two to four that the game picks from at random, so nothing repeats exactly).
None is recorded and none comes from Minecraft: `sounds/generate-sounds.js` works each one out sample by sample while the
jar is built (the same seeds always give the same sounds).

Since 2.8.0 it doesn't shape beeps and hiss until they resemble something. It has small models of the things themselves:

- **Throats**: vocal folds that open, slap shut and tire, in a throat and a mouth that move. Growls, roars, screams, choirs and
  whispers are made with them.
- **Things that are struck**: iron, bronze, stone, bone, wood and glass ring the way their size and shape make them ring, with
  the scrape, the crack and the splinters of the moment they are hit.
- **Air, fire, water and earth**: shock waves, rubble that rolls out, storms, boiling, wings, chains, a heart.
- **Places**: every sound is somewhere: in a cave, a crypt, a hall or under an open sky, with the echoes that place would give.
- And every one is balanced like a real recording: deep, but not a rumble without an end, and never shrill.

`oggenc` turns them into .ogg files, and they go into a small resource pack inside the jar, the **MythicPowers Resource Pack**
(`MythicPowers-Resource-Pack.zip`), together with the orbs and icons; the server adds the light and the skill bar's pictures
(about 6 MB in all). The note sounds keep Minecraft's tuning (bass F#2, pling and bit F#4, bell and chime F#6), so the tunes
the rolls play stay in key. To hear them all without building anything, open `sounds/preview.html` in a browser and click a
sound (with a pitch slider, like the plugin's).

In the code every sound is still named after the Minecraft sound whose job it does (`Sound.BLOCK_BEACON_ACTIVATE` is a
power coming on); `fx/Sounds.java` plays MythicPowers' own one instead (`mythicpowers:block.beacon.activate`), to each
player who has the pack. `fx/SoundPack.java` sends the pack when players join (their game asks them once) and keeps
track of who has it.

- `sounds.pack-host: auto` (default): players download the pack from your GitHub Releases page, where the build puts it
  next to the jar, if everyone can get it there (the plugin checks at every start that the very same pack is there; that
  only works with a public repository). Otherwise the server hands it out itself. `github` and `self` pick one of the
  two; `url` uses your own link (`sounds.url`; upload `plugins/MythicPowers/MythicPowers-Resource-Pack.zip` there); `none`
  sends no pack at all.
- `sounds.game-port: true` (2.1.0, the default): the server hands the pack out through the game's own port
  (`fx/GamePort.java`), so whoever can join can also download it and no other port has to be open. Where that isn't
  possible it uses a tiny web server on `sounds.port` (8164, TCP), which must then be open to players like the game port.
  Behind a proxy (Velocity, BungeeCord) players reach the proxy and not this server: use `url` there.
- When a player's game can't download the pack one way, it gets the next one right away, and a way that worked for
  somebody comes first from then on (2.1.0).
- `sounds.required: true` (the default): every player must take the pack, and saying no sends them back to the server
  list, so everyone sees the real orbs and hears the real sounds. The game may also send players back when a required
  pack can't be downloaded, so the pack is only required once it is known to work (the plugin found the very same pack
  on GitHub, or one player got it); until then it is offered as optional. With `false`, whoever says no sees small stars
  instead of the orbs, hears Minecraft's sounds (`sounds.fallback: vanilla`) or nothing (`none`), and gets the pack after
  all with `/power pack`.
- Every Java version from 1.20 on loads the pack: its pack.mcmeta has `min_format`/`max_format` for 1.21.9 and later
  and `pack_format`/`supported_formats` for older versions (players on another version than the server need ViaVersion
  to join). Players on 1.20.2 or older can only have one server pack at a time, so with PocketPhone too they get one.
- Bedrock players (through Geyser) can't use Java packs, so the build also makes `MythicPowers-Resource-Pack.mcpack` with
  the same sounds and pictures of the orbs and icons. Geyser hands sounds it doesn't know to Bedrock by name, so Bedrock players hear
  `mythicpowers.block.beacon.activate` and so on, which that pack defines. `sounds.bedrock: auto` (default): with Geyser
  on this server the plugin puts the pack in Geyser's `packs` folder itself and Geyser sends it to Bedrock players (the
  first time after the next restart or `/geyser reload`; until then they hear Minecraft's sounds, never nothing). `on`:
  Geyser runs on a proxy and you copied the pack there. `off`: Bedrock players hear Minecraft's sounds. Players are
  told apart by Floodgate or Geyser (asked by name, so neither is needed to build or run MythicPowers).
- `/power pack` (`/power sounds` until 2.0.0, which still works) also tells admins where the pack comes from and how many
  players online have it.
- `sounds.enabled: false` plays Minecraft's sounds again. The pack still goes out, for the orbs and icons (2.1.0).
- The game's own sounds stay Minecraft's: getting hurt, burning, footsteps and so on.

## The skill bar and the menus (2.7.0)
Your power's orb in a round frame above the hotbar, and a tile for each of your three abilities with its icon at full size and
your own key under it (`hud/TileBar.java`; `hud.style: tiles`, the default):

- **Ready**: the icon and its border shine in your power's colour, and the tile flashes the moment the ability comes back. A
  ready **ultimate** has a golden border with a light running around it.
- **Recharging**: a shadow turns away like the hand of a clock, with the seconds left in the middle (tenths in the last three).
- **Cast**: the tile lights up and the ability's name is next to the bar for a moment, with the damage it has done so far while
  it hits (2.8.0). You also hear a dull thud when you hit.
- **Locked**: a padlock, a thin bar that fills up with every kill, and the numbers (`3/20`).
- **A key pressed too early**: that tile turns red and shakes. Why an ability can't be cast ("No target in sight") is next to
  the bar in a few words.
- **Silenced**: every tile is struck through, with the seconds left. **Low health**: the orb becomes a beating heart.
- **The ring around your orb** fills up with your kills until the next ability unlocks (2.8.0); then it shines in your colour.
- Three or more kills in a row: a flame and the number under your orb. With its old passive turned back on (2.4.0), Ashborn
  sees its rebirth there.

The bar never moves or changes its width, whatever happens. The names of keys come from every player's own game and are made
short: mouse button 4 is `B4`, Left Shift `LS`. `/power hud` hides the bar and `/power hud keys` only the keys on it, for that
player (or the button in `/power`: click, or right-click). What happens around you (someone's ultimate, a kill and how many you
still need, meteors) is in a bar at the top of the screen for a few seconds (`hud/News.java`); `hud.news: hotbar` puts it above
the hotbar as before.

**The menus** have the same dark look (`hud/MenuLook.java`, `gui/Menus.java`): a panel with a place for every button and lines
in the power's colour. `hud.menus: false` brings Minecraft's grey chests with glass panes back.

**`/power`** is a screen of its own (2.8.0, `MenuLook.power`): your orb over your power's magic circle, your rarity and your kills,
and a card for each ability with its name and your key for it. A locked one is in chains and says how many kills it still takes;
the ultimate's card is gold. A click on the orb turns the one at your side on or off, and a right-click only hides it from your own
view (`/power orbs`). Next to the switch of the skill bar is one for the light around you (`/power particles`).

It is all text in a font of its own, because that is what a server can put there. When the server starts, the plugin draws the
pictures (`hud/HudArt.java`) and puts them into the resource pack (`hud/HudFont.java`). So it needs the pack and Java 1.20 or
newer. Everybody else, Bedrock too, gets the bar in text and the grey menus:

- `hud.style: compact`: for every ability your key, a small icon and a meter of ten pipes (`hud/PowerBar.java`). A ready one
  glows with a light running along it (a ready ultimate is gold), a recharging one fills up with the seconds left behind it.
- `hud.style: full` adds your power's name in its colours and every ability's name.
- `hud.style: classic` is the plain text bar from before 1.38.0 (`[orb] ⇧F✔  ⇧F² 4.2s  ⇧F³ ⛓3/20`).

## Your orb (2.2.0)
Every player with a power has **one** orb of it (its own 3D orb) next to them (`fx/Aura.java`):

- **At your left side**, beside the shoulder and about as big as a head. It **doesn't spin**, and it **points the way you
  look**: Fenrir's wolf looks ahead with you, and Djinn's lamp points its spout forward. It only bobs up and down a little.
  `vfx.aura-orb-side: right` puts it on the other side; `vfx.aura-orb-height`, `-distance` and `-size` move and resize it;
  `vfx.aura-shards: false` takes it away.
- **You see it too** (2.8.0): in first person it floats in the upper corner of your view, out of the way of the crosshair, and
  it looks where you look. Whoever doesn't want it there: `/power orbs view`, or a right-click on the orb in `/power`
  (`vfx.aura-orb-own-view: false` turns it off for everybody; then you only see it with F5).
- **It reacts**: a cast throws it forward for a moment, an ultimate further and bigger. When an ability is ready again it
  pops, with a soft chime only you hear, and it pops bigger when you unlock one (`vfx.aura-orb-cooldowns` and
  `vfx.aura-orb-chime` turn those off). It flies out of you when it appears, comes down with you while you sneak or swim,
  and leaves a stream of light behind it while you run or fly (not after `/power particles off`).
- **You can do without it** (2.9.2): `/power orbs off`, or a click on the orb in `/power`. Then nobody sees one around you, none
  flares up when you cast, and there is no chime. `/power orbs on` brings it back.
- **It is always there** (2.8.0, `fx/Riding.java`): in your own game it rides on you, so it moves with you every frame, however
  fast you are and however bad the connection is. Until 2.7.0 the server had to send it after you, so it lagged behind when you
  ran, and after a pearl, a `/home` or a portal it was gone for a while. The server knows nothing about the riding, because a
  player that something rides can't be teleported to another world there, and that would break other plugins. If it ever vanishes
  (something like `/kill @e` takes it) it is back within a second. In a corner or under a low ceiling it comes closer instead of
  going into the wall. While you are invisible or vanished only you see it.
- **What everybody else sees** (2.8.1, `Aura.follow`): their games glide another player to every new place in 3 steps. The orb is
  sent to the same place and glides in 3 steps too, so the two always move the same way. In 2.8.0 it rode on you in their games
  as well, but Minecraft doesn't show the name over a player whom something rides: everybody's name was gone (except on servers
  with scoreboard teams). Wings, shields and the signs over somebody glide like that now, too (`Displays.WITH_THEM`): they were a
  little ahead of whoever ran.
- **One thing Minecraft does with the orb in your own game**: mobs and other players can't push you while something rides on you.
  Nothing else is different, and hits still knock you back.
- **Lag**: it is less to send than the three orbs before it, and while the server is busy (`vfx.auto-reduce`) it is sent
  half as often.

**The circling orbs from before 2.2.0** come back with `vfx.aura-orb-style: circle` (an `aura-orb-size` of 0.34 suits them
best): `vfx.aura-orbs` of them (3), which turn around themselves and circle you. Every power flies them its own way (23
patterns, `fx/Orbit.java`): Seraph's are a halo over the head, Zephyr's and Djinn's a little tornado, Aeon's a figure
eight, Void's a wide tilted ring that breathes in and out... `/power info` and the power menu show each power's pattern
then. Orb 1 is ability 1, orb 2 is ability 2 and orb 3 the ultimate: each one pops when its ability is ready again.

## Its first words (2.3.0)
A player who gets a power (a roll, a reroll or `/power set`) hears what it thinks of that as soon as the big title with its
name is gone: in the chat, with a voice of its own while its orb moves along with the words, and on the screen like
subtitles. If they had another power before, it has something to say about that one too. Only that player sees it, and it is
all a power ever says. (From 2.3.0 to 2.5.0 players could also talk to it.)

**The rarer it is, the prouder it is:**

| Rarity | How it talks | For example |
|---|---|---|
| Common | small, but loud about it | "Do you know why I'm Common? Because EVERYBODY wants me!" |
| Rare | cheeky and sure of itself | "You could have got a Common today. You got me. You're welcome." |
| Epic | proud | "You rolled, and I said yes. Never forget which one of us said yes." |
| Legendary | haughty | "So you're the one who gets my power. I've had kings. I've had heroes. ...You'll have to do." |
| Mythic | a god talking to a mortal | "So THIS is the mortal who gets my power. Whole peoples have prayed for it. For ages. And it goes to... you." |
| VoidBorn | cold and short, looks down on everybody | "So. You're the one who gets my power. I've put out suns that deserved it more." |

| Setting | What it does |
|---|---|
| `first-words.enabled` | Whether a power speaks when a player gets it |
| `first-words.on-screen` | Whether that is on the screen too, or only in the chat |
| `first-words.sound` / `orb-speaks` | Its voice, and whether its orb moves while it speaks |

**Change what they say:** it is all in the text file `src/main/resources/chat/first-words.js`, which explains itself at the
top. In the code: `chat/Lines.java` reads it and `chat/FirstWords.java` does the rest. `tests/` tries it without a server (and the rest of the
plugin too since 2.7.0: every ability, menu, roll and command, and what happens when somebody dies, leaves or walks through a
portal in the middle of them).

## The Cards of Fate (how a power is rolled, since 1.44.0)
It plays in the world in front of the player (`roll.style: cards`, the default). Since 2.8.0 the cards are drawn (an ornate
metal edge, a worn dark face, and on the back a seal with an eye that watches you and blinks), a magic circle glows under them,
and a hooded figure stands behind the table while you choose (where there is room for it). On its front a card has a window for
the orb and a ribbon for its name, in its rarity's metal.


1. **The deal.** A deck of five cards appears in the middle: deep violet backs with a gold edge, a thin gold line
   inside it and a star in a gold diamond in the middle (1.45.1). It riffles twice, the cards fluttering, and deals
   itself out face down into a fan, like a hand of cards: the outer ones a little lower, leaning out.
2. **The pick.** The card you look at comes up toward you and shines, a soft light behind it (1.45.1), with a soft
   tick; the stars on the others twinkle and the fan sways a little. Click to pick it (`roll.interactive`). After 10 seconds the one you look at is
   picked (the boss bar shows the time left); with `roll.interactive: false` a light runs along the cards, slower and
   slower, and stops on one by itself.
3. **The flip.** Your card comes to the front and the others step back into the dark. It trembles with a heartbeat,
   its back lights up through the rarities, grey, blue, purple, gold, red, violet, to its own, a chime higher each
   step, and it turns over: your power, a flash, the fanfare and the odds ("✔ LEGENDARY · 1 in 13"). Then the other
   cards turn over one by one to show what else was there, and more than half the time a rarer power lies right
   beside yours ("✦ So close... Mythic was right beside it!").
4. **The reveal.** The same as the reel's (step 6 below): the other cards fall away, your power grows in the middle
   with rays of light turning behind it, its name flies together letter by letter, confetti and fireworks of light,
   its abilities sink into it and it flies into you.

Your card always holds the power you rolled: the power is decided before the deal, and what the other cards hold is
only drawn once you have picked. Sneaking skips to the reveal. Bedrock players and Java players before 1.19.4 get
the cards on their screen: five cards in the title, turning the head left or right lights the next one, a click picks
it, then the rarity climbs, the power shows, and the action bar shows the other cards and the "so close" one. A
config.yml that still has the old default (`reel`) switches to `cards` once when 1.44.0 first starts; `awakening` and
`wheel` stay, and `roll.style: reel` brings the reel back. The website (`power-guide.html`) deals the cards too, with
a switch to try the reel.

## The Reel of Fate (`roll.style: reel`, the default from 1.36.0 to 1.43.0; a slot machine you play since 1.43.0)
It plays in the world in front of the player:

1. **The window.** A dark window opens with a golden marker in the middle (▼ above, ▲ below) and marquee bulbs all
   round it, and a reel of power cards pops in from the middle out. Every card is a power's icon on a dark face inside
   a bright rim in its rarity's colour (1.43.0): grey Common, blue Rare, purple Epic, gold Legendary, red Mythic, violet
   VoidBorn, and the rims of Legendary and rarer cards shimmer. The reel is made with the real chances (every rarity
   shows up at least now and then), so the cards themselves show how rare each rarity is. Since 1.43.0 the window
   glows violet like neon, the middle slot (the pay line) is lit gold, a gem sits on each corner, and a
   "✦ REEL OF FATE ✦" sign with a shine running across it hangs over it (when the ceiling leaves room).
2. **The lever (1.43.0).** A golden lever with a red knob stands beside the window: click (left or right) to pull it,
   and it swings down with a clunk and springs back. It pulls itself after 3 seconds.
3. **The spin.** The reel races past the marker, the bulbs chasing it and the cards smearing sideways with speed
   (motion blur, 1.43.0), until you click to stop it (it stops by itself after 4 seconds): the brake comes down with a
   clunk and sparks, and it slows down, fast at first, then slower and slower. Every card that crosses the marker
   ticks, higher as it slows; the marker and the bulbs take the card's colour once it is slow, and its name shows
   under the window. A heartbeat and then a drumroll join in for the last
   stretch, and every card rarer than any before it (from Epic up) that crawls past rings out with a flash. It stops
   on a card, and more than half the time a rarer power sits right after it.
4. **So close (1.43.0).** With a rarer power right after it, the reel creeps on toward that one, to just before it would
   tick over, holds there with a heartbeat and the rarer one's name showing... and falls back with a clunk.
5. **The climb (1.43.0).** The reel slides the card under the marker, and the card powers up through the rarities, grey,
   blue, purple, gold, red, violet, the card, the marker, the bulbs, the gems and the sign (which names the rarity) in
   each colour with a chime a little higher, until it reaches its own (no climb for Common, five steps for VoidBorn).
   Then it locks in with a fanfare (2 notes for Common, 7 for VoidBorn) and its odds ("✔ LEGENDARY · 1 in 13").
6. **The reveal.** The other cards drop out of the reel, the bulbs, the sign and the lever go, and the power grows in
   the middle under its rarity's name, rays of light in its colours turning slowly behind it (1.43.0: 6 faint rays
   for Common up to 16 long, bright ones for VoidBorn). Its own name flies together under it letter by letter, each
   letter snapping into place with a crystal click, and a shine runs across it (1.43.0). Confetti of light rains down
   and fireworks of light go off (1 for Common, up to 10 for VoidBorn, `roll.fireworks`). From Legendary up a golden
   shower falls around the player (1.43.0), a pillar of light shoots up, the player's own sky turns to dusk, night or
   a storm (`roll.dramatic-sky`) and players nearby see what the reel landed on; from Mythic up lightning strikes around it,
   and VoidBorn shatters the window and tears a black hole open behind it. Its 3 abilities circle it and sink into it
   one note higher each time, then it flies into the player's chest with its name: the title, the chat card and (for
   rare rolls) the server announcement.

The click only decides when the reel slows down, never what it lands on: the power is decided before anything is shown,
and the moment the brake comes down the power is put on the reel exactly as far ahead as the reel needs to slow down
(out of sight). `roll.interactive: false` makes the reel play by itself, without the lever. While rolling, clicks
don't break, place, use or hit anything.

The window faces open space, gets narrower in tight spaces and hangs lower under low ceilings. Sneaking skips to the
reveal (the power is decided before anything is shown, so skipping or quitting can't change it). `roll.style: reel`
plays the reel (the default until 1.43.0; `cards` since 1.44.0); `awakening` plays the Awakening below instead and
`wheel` the classic wheel (a config.yml that still had the old default, `awakening`, switched to the reel once when
1.36.0 first started). The website (`power-guide.html`) has a reel too, with the same chances.

**1.35.0:** abilities give no potion effects either: `effects.potion-effects` (new, `false`).
- Nobody hit by an ability gets Slowness, Root, Blindness, Darkness, Wither, Poison, Weakness, Nausea or Glowing.
  Abilities still hit hard, burn, freeze, launch, pull, steal life and silence; Levitation lifts them up instead, and a
  random curse picks between fire, frost, a lift and a launch.
- The caster gets none either: Barrier and Frenzy give no Resistance, Speed or Strength, but still take their share
  off every hit (Barrier 40%, Frenzy 20%), and a Frenzy still makes melee hits 1.5❤ stronger. A Decoy no longer turns
  you invisible. Ultimates that lift you into the sky let you float down with no fall damage, without Slow Falling.
- No Speed burst at low health and no Darkness during Void's roll or ultimate. The descriptions of the abilities
  players use no longer promise those effects. `effects.potion-effects: true` brings every effect back.

**1.34.0:**
- Players don't choose their abilities anymore: every power has its 2 abilities and ultimate again (the ones it had
  before 1.29.0), and the choice menu, `/power choose` and the lists of every ability are gone. Admins can still turn
  choosing back on with `choices.enabled` (now `false`); the rest of each power's list is only used then.
- No power gives its player a potion effect anymore: `passives.potion-effects` (new, `false`). A passive that was
  only potion effects does nothing and isn't shown. The others keep the rest: no fall damage, healing on kills,
  rebirth, shorter cooldowns, poison immunity, and Bramble's sunlight (it heals straight away now).
- The ??? rarity is called **VoidBorn** and Erebus is called **Void** again. Its folder is `powers.void` again, and the
  settings named after it are `roll.void-intro` and `vfx.void-extra-sparks-per-tick` (your numbers move over by
  themselves). `erebus` still works in commands.
- The black hole that floated over a Void player's head is gone, and so are the ones that opened over their head on
  every cast.

## The Awakening (`roll.style: awakening`, the default until 1.36.0)
It plays in the world in front of the player, in four acts:

1. **The ladder.** The rarities light up rung by rung, from Common at the bottom to VoidBorn at the top, each with its
   real chance (`★★★★★★ VOIDBORN 1.0%`). The player's soul streams out of their chest and gathers into an orb of light
   on the bottom rung.
2. **The climb.** The soul charges up (shaking, pulling in light, a rising tone, the next rarity's name flickering) and
   breaks through to the next rarity, again and again, up to the one that was rolled. Every charge looks the same, so
   nobody can tell when it will stop, and sometimes it charges one more time and fizzles: "…so close". From Epic up a
   heartbeat joins in, from Legendary up lightning crackles down onto it, and the player's own sky turns to dusk, then
   night, then a storm. Players nearby see how high it got ("Steve's power is awakening: MYTHIC"). When it stops, the
   rarity is locked in with a little fanfare (2 notes for Common, 7 for VoidBorn), its odds ("✔ LEGENDARY · 1 in 13")
   and, from Rare up, fireworks of light (1 for Rare, up to 8 for VoidBorn).
3. **The choosing.** Every power of that rarity bursts out of the soul and circles it like a roulette, the one under
   the ▼ glowing with its name inside the circle. The roulette ticks higher as powers are knocked out ("✖ Glacier"),
   until only one is left. Since 1.33.0 **every power knocks the others out in its own way**:

   | Ending | Powers |
   |---|---|
   | Lightning out of the sky | Odinson, Volt, Tengu, Seraph |
   | Burnt to ash | Ember, Ashborn, Drakon |
   | Frozen solid, then shattered | Glacier, Geode, Aeon |
   | Blown out of the circle, spinning | Zephyr, Djinn, Torrent |
   | Withered, crumbling into dark dust | Miasma, Reaper, Nightfall, Wraith |
   | Dragged into the soul and swallowed | Graviton, Fenrir, Vampire |
   | Glitched out of existence, leaving runes | Cipher, Echo, Grimoire |
   | Pulled under by thorny vines | Bramble |
   | Melted in acid | Alchemist |
   | Smashed by a spike of stone | Tremor |
   | A different one every time | Pandora |
   | Swallowed by a black hole | Void |
   | Smashed by meteors | Starfall |
   | Burnt away under a black sun | Eclipse |
4. **The bond.** The power's 2 abilities and its ultimate circle it and sink into it one by one, each a note higher,
   while fireworks of light go off (2 for Common, up to 10 for VoidBorn). Then it flies into the player's chest on a
   big chord: the title, the chat card and (for rare rolls) the server announcement.

A boss bar follows the whole roll: the rarity reached (one notch per rarity), then the powers left, then the power.
Sneaking skips straight to the bond (the power is decided before anything is shown, so skipping or quitting can't
change it). The scene moves closer in tight spaces and shrinks under low ceilings (no fireworks under a low roof).
Settings under `roll:` in config.yml: `style` (`awakening`, or `wheel` for the classic spinning wheel), `skippable`,
`dramatic-sky`, `void-intro`, `starfall-intro`, `eclipse-intro` for those three endings, `signature-endings` for the
endings of all the other powers, and `fireworks`. The fireworks are light effects like every other, not real rockets,
so they hurt nobody. Reverse Cards and admin rerolls (also rigged ones) use the same roll; a reroll opens with
"FATE REWRITTEN" instead of "THE AWAKENING".
All visuals are custom, with no Minecraft blocks or particles as the main effects: drawn light in each power's exact colours (see
"Real light" above), and 3D things out of the resource pack.
The HUD and menus show each player's own keybinds (swap-offhand and sneak), so a player who rebinds F to G sees G.

Every power has its own orb and every ability its own icon (see "The orbs and icons" above). They show in the rolls,
in the menus, on the hotbar bar and inline in chat (`/power list`).

Extra effects:
- A sigil under your feet, a crown of round orbs, a pulse of light and the ability name floating above you on every cast.
- Ultimates fire a pillar of light into the sky, and nearby players see what you cast.
- An X-shaped flash of light shards and a ring of light on every hit, and rings bursting out of every explosion.
- A "soul shatter" with your power's orb rising where you kill a player.
- The orb of your power, always at your left side (see "Your orb" above).
- Light around every player, also when they cast nothing: specks that come off the orb, a stream of light behind it while they
  run, sparks that drift up, a glowing ring at their feet from an intensity of 1.8, and rings and bolts of light around Void,
  Eclipse and Starfall. Whoever doesn't want it turns it off with `/power particles off` (2.9.2).

`vfx.intensity` (1.0 by default since 1.20.0) sets how many effects every power makes. From 1.8 up, every power also
gets extra layers: twin beams, double implosions and a halo on every cast. Above 2.0, more intensity adds effects more
slowly (the 10 of Void and Eclipse makes about 4.5× the sparks of a normal power). `vfx.max-sparks-per-tick` (50 by default) caps how many
flying sparks the whole server makes per tick, and `vfx.max-live-effects` (800 by default) caps how many effects can be
on screen at once (sparks and glows, and since 1.16.0 also beams, pillars, flashes and black holes), so the
biggest ultimates (like Starfall's Zodiac) don't lag the server or the players. With `vfx.auto-reduce` (on by default)
the plugin also watches the server: while a tick takes 40 ms or more on average every effect limit is halved, from 50 ms
it is quartered and the light around players pauses, until the server catches up. Only the looks are skipped, never
what an ability does. Still laggy? Lower `vfx.intensity`, or try `vfx.style: vanilla`.
Orbs and sparks are hidden for players who are invisible or vanished (vanish plugins).

You can turn each effect off under `vfx:` in `config.yml`.

## Turning MythicPowers on and off (1.30.0)
Admins can switch the whole plugin off and on again without removing the jar from the plugins folder:

- `/power plugin off`: nobody can use powers anywhere. No rolls (also no Reverse Cards), no abilities, no passives, no
  HUD, orbs or effects, kills don't count, and every key does its normal Minecraft job again. Rolls that are playing stop
  (the rolled power stays theirs), and abilities that were already cast fade out without hurting anyone. Players who
  type `/power` are told MythicPowers is turned off.
- `/power plugin on`: everything comes back at once: passives and orbs, and rolls for players without a power.
- `/power plugin` (or `status`): shows whether it is on, with a [Turn on] / [Turn off] button. `toggle` flips it.

Nobody loses anything: powers, kills, keybinds and trusted players all stay. The switch is also the first
button in `/power config` (shift+click turns it off, so it can't happen by accident) and `plugin.enabled` at the top of
config.yml (change it by hand, then `/power reload`). It stays the way you set it after a restart, and admins who join
while it is off get a reminder with a [Turn it on] button. Only `mythicpowers.admin` can switch it.

A config.yml from an older version is tidied once when 1.30.0 first starts: Bukkit adds new settings at the very
bottom of an existing file (under every power), so `plugin:` is moved to where a new
config.yml has it (at the top). Every number and comment stays the same.

## Per-world settings (works with Multiverse-Core)
Admins can turn the whole plugin on or off for each world with `/power settings`:

- `/power settings` lists every world (vanilla and Multiverse) with a clickable **[Turn on] / [Turn off]** button.
- `/power settings disable [world]` turns powers off. With no world name, it uses the world you are standing in.
- `/power settings enable [world]` turns them back on, and `/power settings toggle [world]` switches them.

In a **disabled** world:
- nobody rolls: the first-join spin, `/power`, `/power roll` and `/power reroll` all wait
  until the player is in an enabled world;
- abilities can't be cast, and the F key just swaps hands like normal;
- passives (the four effects of the VoidBorn powers) are off;
- the cooldown HUD, the orb at your side and ambient effects don't show;
- kills there don't count toward unlocks, and abilities can't hit anyone standing in it.

Players keep their power. It comes back the moment they walk, portal or `/mv tp` into an enabled world.
The setting is saved by world name in `config.yml` under `disabled-worlds`, so it also works for Multiverse
worlds that aren't loaded yet. MythicPowers loads after Multiverse-Core (`softdepend`) but doesn't need it.

## Settings menu (one menu for everything)
Admins see a **⚙ Server Settings** button in the `/power` menu (also in the Codex). It opens one menu with
**everything**, so nothing needs a command or editing config.yml by hand, and there's no restart:

- **Every setting** in `config.yml`: rolls, rarity chances, unlock kills, damage, protection, ultimates,
  effects, passives, controls, HUD, visual effects, Reverse Card, and a folder for every power. For each power:
  on/off, roll chance (the folder shows the real chance, like "0.5%, about 1 in 200"), visual intensity, unlock
  kills, its passive, and for every ability: on/off, name, damage (in hearts), finale damage (for big final blasts),
  cooldown (in seconds), radius, range, duration and the effect it puts on enemies.
- **🌍 Worlds**: click a world to turn powers on or off there (Multiverse worlds too, even ones that aren't loaded).
- **👥 Players**: click an online player to give them a power, reroll it, do a rigged reroll (you pick what the
  wheel lands on), remove it, set their kills, reset their cooldowns or give them Reverse Cards.
- **⟳ Reload config.yml**: after you edited the file by hand.

Admins in a world where powers are off get the settings menu when they type `/power`. `/power config` and
`/power settings` still work and open the same menus.

Settings added in 1.8.0:

| Setting | What it does |
|---|---|
| `powers.<name>.abilities.<slot>.enabled` | Turn a single ability off. Casting it just says it's turned off |
| `powers.<name>.abilities.<slot>.effect` | What the ability does to whoever it hits: NONE, SLOW, ROOT, BLIND, DARKNESS, WITHER, POISON, BURN, FREEZE, LEVITATE, WEAKNESS, NAUSEA, KNOCKUP, PULL, LIFESTEAL, GLOW, SILENCE or RANDOM |
| `abilities.ability-1-cooldown` / `ability-2-cooldown` / `ultimate-cooldown` | (2.9.4) How many seconds ability 1, ability 2 and the ultimate of every power take to recharge: 15, 30 and 100 |
| `powers.<name>.passive.enabled` | Turn a power's passive on or off. Since 2.4.0 it is `true` for Void and Eclipse only (see "Passives" below) |
| `powers.<name>.passive.effects` | The passive's permanent potion effects, like `[SPEED 2, STRENGTH 1]` (2 = level II), `[]` for none. Only used while the passive is on, and `passives.potion-effects` too (`true` again since 2.4.0) |
| `effects.<effect>-seconds` / `-level` | How long each effect lasts and how strong it is (slow, root, blind, darkness, wither, poison, burn, freeze, levitate, weakness, nausea, glow) |
| `effects.knockup-strength` / `pull-strength` | How hard Knock-up launches and Pull drags enemies |
| `vfx.hit-rings` / `cast-crown` | Turn the rings on hits and the crown of sparks on casts on or off |
| `vfx.ambient-particles` / `ambient-sparks` | Whether light floats around players who haven't chosen with `/power particles`, and whether drifting sparks are a part of it |
| `vfx.aura-orb-style` / `aura-orb-side` | (2.2.0) One orb at the player's side (`side`) or orbs that circle them (`circle`), and which side: `left` or `right` |
| `vfx.aura-orb-size` / `aura-orb-distance` / `aura-orb-height` | How big the orb at each player's side is, how far out and how high it floats |
| `vfx.aura-orb-cooldowns` / `aura-orb-chime` | (1.37.0) Whether the orb pops when an ability is ready again, and the chime |
| `roll.starfall-intro` | Turn Starfall's meteor intro on the wheel on or off (`roll.strikedown-intro` before 1.26.0) |

| Item | How to change it |
|---|---|
| 📁 Folder | Click to open |
| On/off | Click to switch |
| Number | Left click +, right click -. Shift+left click opens a number pad: ±0.01 to ±100, reset, or type an exact number |
| Choice (like an ability's effect) | Left click: next option, right click: previous, shift+left click: type it |
| A passive's potion effects | Its own menu: left click a potion effect for +1 level, right click for -1 (0 = off) |
| Unlock kills | Its own menu: the kills each ability needs, +1/-1 per click (shift: ±5) |
| Announced rarities | Its own menu: click a rarity to switch it |
| Text (ability names, the card's item) | Click, then type the new value in chat |
| Anything | Shift+right click resets it to the default |

Every setting says what it does: its comment from your `config.yml`, the plugin's own comment if your file is older
than the setting, or a built-in explanation. Every power and ability setting is explained, including what radius,
range and duration mean for that very ability ("How wide the mouth is, from its middle to its teeth"), and an ability only has the
numbers that mean something for it. Damage also shows hearts, and durations show seconds.
Changes are saved and applied immediately, like `/power reload`.
You can also jump straight to a section with `/power config damage`, or to a power with `/power config power void`.

Since 1.22.0 every page of the menu also has:

| Button | What it does |
|---|---|
| 🔍 Search | Type a word (like `cooldown`, `void`, `burn` or `lag`) and see every setting that matches, wherever it is. Also `/power config search <words>` |
| ✎ Changed settings | Every setting that isn't at its default, with the folder it's in. Shift+right click one to reset it. Also `/power config changes` |
| ↶ Undo | Takes back your last change (up to 30), including a whole folder reset |
| ⚠ Problems | Mistakes in config.yml: typos, wrong values, settings that don't exist. Click one to go to it; shift+right click a setting that doesn't exist to delete it. Also `/power config problems` |
| ↺ Reset this folder | (top right, in a folder with changes) Puts everything in the folder back to its default. Shift+click |

Changed settings are gold with a ✎, and every folder says how many settings changed inside it. A power's folder lists
its abilities with their damage and cooldown, and an ability's folder shows its damage, final blast, cooldown, radius,
range, duration and effect at a glance. Numbers can't be set outside what they allow (like 0 to 1 for armor bypass).

## Editing config.yml by hand
`config.yml` explains itself: a header with the units (hearts, seconds, ticks, blocks) and a table of contents, then
numbered sections where every setting says what it does and its default. At the bottom, every power has a block that
says its rarity, roll chance and passive, and every ability a block with its name and description; each ability
line ends with what that number means for it (`radius: 3.5 # How wide the mouth is, from its middle to its teeth, in blocks.`), and durations
show their seconds. The plugin rewrites those comments each time it loads, so they always match your numbers (it
never changes a number).

After `/power reload` (and in the console at startup) the plugin lists any mistakes it finds: a setting that doesn't
exist (with "did you mean ...?"), text where a number belongs, an effect or option that doesn't exist, a number out of
range, an unlock list that's too short. Each one uses its default until it's fixed, and admins see a clickable notice
when they join. A file that can't be read at all is never overwritten. The first time 1.22.0 starts it keeps a copy of
your old file as `config-before-1.22.yml` and gives your file the new explanations (your values stay the same).

## Reverse Card (craftable reroll)
A red **⟲ REVERSE CARD ⟳** lets a player reroll their own power. Since 1.45.2 it has its own picture in the
MythicPowers Resource Pack:
- **The picture:** a red reverse card, with a white border, a tilted white oval and two red arrows pointing opposite
  ways. It's drawn by `sounds/generate-sounds.js` and shows on every Java version from 1.20.
- **The setting:** `reroll-card.custom-model-data: 7140` on PAPER. 0 = plain paper; another number = your own pack.
- **Bedrock (1.45.3):** Bedrock players see it too.
  - How: the picture is in the Bedrock pack, and the plugin puts `mythicpowers.json` in Geyser's `custom_mappings`
    folder.
  - When: after the next restart.
  - Geyser setting: `enable-custom-content` must be on.
  - Geyser on a proxy: copy `plugins/MythicPowers/MythicPowers-Geyser-Mappings.json` there as `mythicpowers.json`.
- **Where it doesn't show:** for a player without the pack, the card is plain paper.
- **Old cards:** cards made before 1.45.2 get the picture when their player joins.

Craft it with 8 netherite ingots around a nether star (the star the Wither drops):

```
N N N
N ★ N      N = netherite ingot, ★ = nether star
N N N
```

Right-click the card to use it up. A red "REVERSE!" flash plays, then the power wheel spins again. You always get a
different power from the one you had, and your player kills are kept. The card won't work while you're rolling or in
a world where powers are disabled (`/power settings`). If you walk into one during the flash, you get the card back.
It can't be used as paper in other recipes.
Admins can give cards with `/power givecard [player] [amount]`. Settings are under `reroll-card:` in config.yml.
Without a resource pack the card is a glowing piece of paper with a red name. If you add a pack with a real
reverse-card texture, put its number in `reroll-card.custom-model-data`.

## VoidBorn: Void and Eclipse, the rarest powers
**VoidBorn** is the rarity above Mythic (★★★★★★), with **Void** and **Eclipse** in it. Unlike the other rarities it has a straight
chance: **1 roll in 100** (1%) lands on VoidBorn, whatever the other weights are, and the two share it (about 1 roll in 200 each); the
other rarities share the other 99%. Change it with `rarity-weights.SECRET` in config.yml or Rarity Weights › VoidBorn in `/power config` (a
percent from 0 to 100; with 2.0 each of the two is 1 in 100). Rerolls use the same chance, but never land on the power you already have.

- **They look the grandest.** Both have 10× the effect intensity of a normal power (their cap is 20, for all others it is 10), pictures of
  their own that no other power uses (`LightArt.wonders`: a corona, streamers, a disk of light around a black hole, light that a hole bends
  around itself, a throat, a wheel of the sun, a sky full of stars, a tear in space), and something special on every cast: around
  Void dark lightning strikes and a pillar of nothing shoots into the sky, around Eclipse fire leaps up and a corona opens.
  `vfx.void-extra-sparks-per-tick` gives both extra sparks once the server-wide `vfx.max-sparks-per-tick` is used up.
- **Their ultimates make it night** (`vfx.dark-sky`, 2.10.0): the sun races down and the stars come out for everybody within 80 blocks, and
  afterwards it is day again. It is only what these players see (their personal time): on the server it is the same time all along, so
  nothing burns or spawns because of it, and another plugin's time for a player (like `/ptime`) comes back afterwards. (A server tells the
  games the time only once a second, so while it changes the plugin does it itself: `AbilityEngine.Clock`.)
- **Their passives**: Void's is called Primordial and Eclipse's Solar Fury, and both give the same four effects (see "Passives" below).
- **They hit like they always did**: Void 5❤ with a single hit, more than any other power, and Eclipse in many small ones.
- **Their own endings** in the Awakening and the wheel are `roll.void-intro` and `roll.eclipse-intro`.
- **Everybody hears of it**: when somebody rolls one of them, the whole server sees "VoidBorn HAS AWAKENED" in big letters.

**Their other names:** from 1.26.0 to 1.33.0 the rarity was called ??? and Void Erebus, Eclipse was called Umbra and was Mythic from 1.26.0
to 1.39.0, and in 2.10.0 and 2.10.1 they were called Oblivion and Solaris, both of them Mythic. The commands still know all of these names. In
the code they are `Power.EREBUS` and `Power.UMBRA`, because that is what is saved with the players, and the rarity is `Rarity.SECRET`. Their
folders in config.yml are `powers.void` and `powers.eclipse`, and move over by themselves from any older name.

## Starfall
Rolling Starfall on the wheel plays its own intro instead of the normal one (`roll.starfall-intro`): two meteors fall out of the sky and
smash the wheel, it explodes, and a huge "⚡ STARFALL ⚡" appears where it was. Starfall has 6× the effect intensity of a normal power, its
players crackle with lightning all the time, and lightning slams down onto every hit they land.

## The 90 abilities (2.10.0)
Every power has two abilities and an ultimate, and no two of the ninety are alike: each has a shape, a way to be aimed and a way to be
dodged that no other one has. Behind the name is what one hit takes, in hearts; one cast never takes more than 7❤ from a player
(`damage.max-per-cast`).

### VoidBorn

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ◈ **Void** | **Maw of Nothing** (5❤ when it snaps shut): The ground opens its mouth where you look, with two rows of teeth and eyes around it. Hands reach out for everyone inside, and a moment later it snaps shut and drags them to the middle. | **Between Worlds** (5❤ when you come back): You break like glass and step out of the world: nobody can see you or hurt you, and you fly among the stars where you look. Space stays torn open behind you, and where you come back it folds in on everyone around. | **The Black Moon** (1❤ per pull, 3❤ in each of its two collapses): Night falls, and a black moon sinks out of the sky above you. It tears pieces out of the ground, lifts everyone under it into the air, strikes at them with lightning made of nothing, and collapses twice. |
| ◉ **Eclipse** | **Six Suns** (1.3❤ per sun): A wheel of light turns behind your shoulders with six burning suns on it. One after the other they fly where you look. | **Ring of Fire** (1.3❤ per wave of heat, 2.5❤ when the ring closes): A small eclipse hangs over the place you look at, and a wall of fire falls around it. It closes in, nobody gets out of it, and then the eclipse comes down. | **Totality** (1❤ per beam, 3❤ when the diamond ring flashes): It turns dark. A giant sun and a giant moon rise and meet in the sky, and in their shadow spokes of fire sweep over the ground around you, until the diamond ring flashes and the fire of the sun comes down. |

### Mythic

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ⚡ **Starfall** | **Constellation** (4.8❤ when it snaps tight): Stars light up over up to five enemies in front of you, and lines of light join them. When the picture is finished it snaps tight and throws them all together. | **Morningstar** (4.8❤ when the star hits): Swing a burning star on a golden chain once around you, wider and wider. Whoever it hits goes flying and can't use their powers for a moment. | **Zodiac** (1❤ per lance of light, 2.9❤ when the wheel falls): The twelve signs of the zodiac light up in a wheel over your head. Lances of light fall out of them on everyone below, and at the end the whole wheel comes down. |
| ✺ **Pandora** | **Loaded Dice** (4.8❤ when it lands next to them): Throw a giant die. It bounces three times, each time with a shock wave, and everyone it hits gets a curse that not even you can guess. | **Jack-in-the-Box** (4.8❤ when the jester jumps out): Put a music box where you look. It plays its little song, and then the jester jumps out and throws everyone around into the air. | **All Evils** (1❤ per evil, 2.9❤ when the lid slams): Open the box that should have stayed shut. Everything bad in the world flies out at everyone around, and then the lid slams and drags them in. |
| ⌛ **Aeon** | **Pendulum** (4.8❤ when it swings through them): A giant pendulum hangs down out of nowhere and swings across in front of you. | **Yesterday** (4.8❤ when it runs through them): Who you were three seconds ago comes running after you, the same way you came, through everyone who stands there now. | **Stroke of Midnight** (1.5❤ per hand): The face of a giant clock lights up on the ground where you look. Time is as thick as honey on it, and its hands sweep through everyone, again and again. |
| ᚦ **Odinson** | **Worthy** (2.9❤ per blow): Throw Mjölnir where you look. It comes down with lightning, waits for a moment, and flies back to your hand through everyone in its way. | **Bifrost** (4.8❤ when you arrive): The rainbow bridge takes you up and sets you down where you look, right among your enemies. | **World Serpent** (1❤ per squeeze): The serpent that lies around the world comes up where you look and winds itself around everyone there, with lightning on its scales. |
| ᚠ **Fenrir** | **The Pack** (4.8❤ per bite): Three wolves run ahead of you. Each of them hunts down an enemy and bites. | **Over the Shoulder** (4.8❤ when you bite): Lunge at the enemy you look at, sink your teeth in and throw them over your shoulder, far behind you. | **True Form** (5.8❤ when you howl): Howl, and throw everyone around you off their feet. Then you are as big as the wolf of the legends for 10 seconds: your blows are harder, and you shrug off theirs. |
| ⚱ **Djinn** | **Genie's Fist** (4.8❤ when it hits): A giant fist of smoke shoots out of your lamp and punches everyone in its way into the distance. | **Shell Game** (4.8❤ when you meet): Suddenly there are four of you, one on every side of the enemy you look at. All four run at them at once, and only one is real. | **Worm of the Dunes** (1❤ per bite): The ground where you look turns into sand, and something moves in it. For 6 seconds it bursts out again and again, right under the enemies who are on it. |

### Legendary

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ∅ **Cipher** | **Save Point** (4.6❤ when they are loaded back): Save up to five enemies in front of you exactly where they stand. Two seconds later they are loaded again: back there, hurt, and without their powers for a moment. | **Cut and Paste** (4.6❤ when they are pasted): Cut a box out of the world right in front of you, and paste everyone in it behind your back. | **Format** (1.4❤ per scan): A cube of light closes around the place you look at. A scanner runs through it eight times and erases a little of everyone inside. Nobody gets out, and no power works in there. |
| ❂ **Ashborn** | **Firebird** (4.6❤ when it flies through them): Let a phoenix fly where you look. It goes through everyone on its way and rises into the sky at the end. | **Egg of Rebirth** (4.6❤ when it hatches): Leave a burning egg where you stand. A little later you are born out of it again, with the health you had, in a blast of fire. | **Burning Sky** (1❤ per rain of fire, 2.8❤ when you land): Become the phoenix and fly where you look for 4 seconds. Fire rains down on everyone below you, and you land in a blast. |
| ⚔ **Tengu** | **One Cut** (4.6❤ when the cut opens): You are already behind them. A moment later everyone you passed is cut. | **Homecoming** (1❤ per feather): Throw eight feathers in a fan. They hang in the air for a moment, and then all of them come home to you, through whoever stands in between. Nobody is hit by more than four of them. | **The Great Tengu** (1❤ per beat): A giant mask appears behind you with two fans of feathers. For 6 seconds it beats them where you look and blows everyone away. |
| ⧫ **Drakon** | **Snapping Jaws** (4.6❤ per bite): A dragon's head shoots out of you on its long neck, snaps at everyone in its way and pulls them back with it. | **Roar of Dread** (4.6❤ once): Roar like the last dragon. Everyone around you turns around and runs, whether they want to or not. | **Dragonstrafe** (1❤ per burn): A dragon comes out of the clouds behind you, flies where you look and burns a road into the ground. The road keeps burning. |
| ☠ **Reaper** | **Harvest** (2.8❤ per cut): A scythe comes down far in front of you and sweeps back to your feet. It cuts everyone it catches, drags them along and cuts them again. | **Last Candle** (4.6❤ when it goes out): Light a candle over the enemy you look at. When it has burned down, death brings them to you, wherever they ran. | **Death Walks** (1.4❤ per swing): Death himself steps out where you look. He goes from one enemy to the next and swings his scythe eight times. |

### Epic

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ✦ **Seraph** | **Dawn's Edge** (4.4❤ once): A blade of morning light, twelve blocks long, swings from your left to your right and cuts everyone in front of you. | **Halo** (2.6❤ per touch): A ring of light burns around you for 5 seconds. Whoever touches it is hurt and thrown back, and arrows burn up in it. | **Six Wings** (1.1❤ per volley): Rise into the air on six burning wings. While you hang there, volley after volley of golden lances flies at the spot you look at. |
| ☽ **Nightfall** | **Closing Moons** (2.6❤ per moon): Two crescent moons fly out to your left and to your right, curve around and close on the place you look at like a pair of jaws. | **Shadow Nail** (1.1❤ per bite, 2.2❤ when the nail bursts): Nail the shadow of the enemy you look at to the ground. For 3 seconds they can't get away from it, and it bites them. Then the nail bursts. | **Crimson Hunt** (1❤ per slash): The moon turns red and you become a part of the night: nobody can see you. Every half second your claws find the three enemies closest to you. |
| ⊗ **Graviton** | **One Thousand Tons** (4.4❤ when it lands): An iron weight falls out of the sky where you look. How heavy it is stands on it. Everyone close by is pulled into the crater. | **Satellite** (4.4❤ when you catch them): Catch the enemy you look at and pull them into an orbit around you. After one and a half turns you let go, and they fly where you look. | **Fall Up** (1.1❤ per half second, 2.7❤ when they hit the ground): Turn gravity around where you look. Everyone falls up and hangs there, helpless. Then it comes back, five times as strong. |
| ᚨ **Grimoire** | **Paper Cuts** (1.9❤ per page): Three pages fly out of your book, circle the enemy you look at and cut through them from three sides. | **Slammed Shut** (4.4❤ when it shuts): A giant book lies open under the place you look at. It slams shut on everyone who stands on it, and they lose their words and their powers for a moment. | **The Last Word** (1❤ per stroke, 2.7❤ when the word is spoken): A giant quill writes a rune around you. Everyone inside feels every stroke, and when the last one is done the word is spoken. |
| ♫ **Echo** | **Ricochet** (4.4❤ once): Sing a note. It bounces off walls and off the ground up to five times, always toward the closest enemy, and it gets higher every time. | **Stolen Voice** (4.4❤ when they scream): Steal the voice of the enemy you look at and make it scream. It hits them and everyone around them, and they have no voice left for their powers. | **Crescendo** (1❤ per beat, 2.7❤ with the final chord): The music starts. Beat after beat goes out from you, each of them wider than the last, until the final chord. |
| ⚗ **Alchemist** | **Chain Reaction** (4.4❤ once): Throw a flask. It bursts into five smaller ones, and they burst too. | **Shrinking Brew** (4.4❤ when it breaks): Throw a brew that makes everyone it splashes half as big for 5 seconds. | **Midas Touch** (1.4❤ per half second): Everyone around the place you look at slowly turns into gold, from the feet up, until they can't move at all. |

### Rare

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ◐ **Wraith** | **Restless Soul** (4.2❤ when it screams): Send out a ghost and lead it with your eyes: it flies where you look. When it finds somebody it screams, and everyone around is hit. | **Behind You** (4.2❤ per stab): Step into the shadows, step out of them right behind the enemy you look at, and stab. | **Funeral March** (1❤ per row): Twelve rows of ghosts with lanterns march past you and straight on, through walls and through everyone in their way. |
| ✚ **Vampire** | **Swarm of Bats** (4.2❤ per bite): Burst into a swarm of bats and fly where you look. Everyone you fly through is bitten once, and their blood heals you. | **Buried Alive** (4.2❤ when it opens): A coffin rises around the enemy you look at and shuts. When it opens again they are pale, and you feel better. | **Blood Chalice** (1.2❤ per sip, 2.6❤ when it tips over): A giant cup rises where you look and drinks from everyone around it. When it is full it tips over, and you drink too. |
| ❖ **Geode** | **Shatterstar** (4.2❤ once): Throw a crystal as big as your head. On its way it breaks into seven splinters that fly on like a fan. | **Prism** (2.5❤ per beam): A prism floats where you look and breaks the light into three beams. They turn around it for 6 seconds and burn whoever they touch. | **Crystal Tide** (1.3❤ per wave): Stamp on the ground, and crystals roll away from you in eight waves, like rings on a pond. |
| ☣ **Miasma** | **Wasps** (1.1❤ per sting): Throw a nest at the enemy you look at. The wasps follow them wherever they run and sting them five times. | **Plague Toad** (4.2❤ when it bursts): Let go of a toad that is full of poison. It hops after the closest enemy and bursts. | **Creeping Fog** (1.7❤ per second): A green fog comes up where you look. It grows and grows for 6 seconds, and nobody who breathes it stays well. |
| ☇ **Volt** | **Ball Lightning** (4.2❤ once): A ball of lightning floats slowly ahead of you. It strikes up to four enemies who get close to it, once each. | **Live Wire** (4.2❤ per enemy): Become lightning and jump from enemy to enemy, up to three of them. With nobody there you just jump ahead. | **High Voltage** (1❤ per shock): Three coils rise around the place you look at, with lightning between them. Nobody gets out of the triangle, and everyone in it is shocked twice a second. |

### Common

| Power | Ability 1 | Ability 2 | Ultimate |
|---|---|---|---|
| ♨ **Ember** | **Sticky Ember** (4❤ when it bursts): Throw a glowing coal. It sticks to whatever or whoever it hits, glows faster and faster, and bursts. | **Trail of Fire** (1❤ per burn): For 5 seconds you run faster, and every step you take leaves fire behind. Whoever follows you burns. | **Volcano** (1❤ per lava bomb): A volcano breaks out of the ground where you look and throws lava bombs at everyone around it. |
| ❄ **Glacier** | **Snowball** (4❤ when it rolls over them): Roll a snowball away from you. It grows and grows, takes everyone it hits along, and bursts at the end of its way. | **Black Ice** (4❤ when the icicles shoot up): The ground where you look turns into black ice. Nobody on it can stop sliding, and then icicles shoot up out of it. | **Snow Globe** (1.3❤ per shake): Put a snow globe over everyone where you look, and shake it eight times. Nobody gets out before the glass breaks. |
| ▲ **Tremor** | **Boulder Belt** (2.4❤ per boulder): Four boulders circle you for 5 seconds. They smash whoever comes close, and arrows break on them. | **Catapult** (4❤ when it shoots up): A stone pillar shoots out of the ground where you look and throws everyone on it into the sky. Look at your own feet, and it throws you. | **Earthquake** (1❤ per tremor): The ground around you breaks open and shakes for 6 seconds. It hits everyone who stands on it. Whoever is in the air is safe. |
| ༄ **Zephyr** | **Skybound** (4❤ when you take off): Blast yourself high into the sky and throw everyone around you aside. Then glide where you look. | **Deep Breath** (2.4❤ per breath): Breathe in, and everyone in front of you is pulled close. Breathe out, and they fly. | **Jet Stream** (1❤ per gust): A river of wind flows from you to the place you look at. It carries everyone in it along and batters them. You can ride it too. |
| ❦ **Bramble** | **Flytrap** (4❤ when it snaps): Plant a flytrap where you look. It waits for 15 seconds, snaps at the first enemy who comes close and holds them. | **Vine Swing** (4❤ when you kick them): Throw a vine at the place you look at. It pulls you there, and you kick everyone who stands in your way. | **Angry Forest** (1.3❤ per blow): Five trees with angry faces grow around the place you look at. Their roots hold everyone in there, and they beat down on them with their crowns. |
| ♒ **Torrent** | **Bubble** (4❤ when it catches them): Blow a big bubble. It catches the first enemy it touches, floats up with them and pops. | **Surf's Up** (4❤ when the wave takes them): Ride a wave where you look and take everyone in front of you along, until it breaks. | **Kraken** (1❤ per blow, 2.5❤ when they squeeze): Dark water rises where you look, and out of it come the arms of the kraken. They beat everyone in there, and at the end they squeeze. |

### How they are made
They are in the package `ability`: `Dark` (Void, Eclipse, Nightfall, Wraith, Reaper, Vampire), `Sky` (Starfall, Seraph, Odinson, Tengu,
Zephyr, Volt), `Beasts` (Ember, Ashborn, Drakon, Djinn, Fenrir), `Earth` (Tremor, Geode, Graviton, Bramble, Glacier, Torrent) and `Arcane`
(Cipher, Pandora, Aeon, Grimoire, Echo, Alchemist, Miasma), one method each. `Moves` has what they are made with:

- `Act`: an ability while it goes on. It calls a step every tick, counts whom it hit how often, and takes everything away at its end, however
  that comes. `self()`: it is about the caster, so it ends when they die.
- `Prop`: a 3D thing out of the resource pack (`Heads.Thing`), which can be moved, turned, stretched and hidden from somebody.
- `Ray`, `face`, `Displays`: light.
- `Cast.grip`: how hard somebody may be pushed or held (nothing where they are safe), and `AbilityEngine.soften`: no damage from the fall.

`Power` says what an ability is called, how hard it hits and what its numbers mean; the menus, config.yml and these tables take it from there.
The things themselves are sculpted in `sounds/orbs.html`. `tests/AbilityTest.java` tries every one of the ninety: whether it does what its
description says, how much it hurts, what everybody sees, and what happens when somebody dies, leaves or stands in a cave in the middle of it.

(Until 2.9.4 there were 34 kinds of abilities, like beam, vortex or prison, that all powers shared, and every power had a list of 8 to 10 of
them. From 1.29.0 to 1.33.0 players chose three out of that list.)

## Config
Every power has its own section under `powers:` in config.yml, filled in automatically. Each section has:
on/off, roll chance, visual-effect intensity, unlock kills, and the name, damage, cooldown, radius, range and
duration of every ability. An ability's `damage` is in hearts and is exactly what one hit does (`finale-damage` is
exactly what its final blast does, for abilities that have one); its `cooldown` is `-1` (it recharges as fast as in every power, see
`abilities:`) or a number of seconds of its own. Nothing is multiplied on top; the only limit is `damage.max-per-cast` (7❤ by default): one cast never takes
more than that from one player, so nothing one-shots (0 turns it off). Ability damage goes straight through armor,
Protection, potions and beacons; only Fenrir's True Form lowers it while it lasts (`damage.resistance-protects: true` lets
every Resistance effect lower it). Global options include `vfx.intensity`, effect durations,
passive settings and worlds where powers are disabled. Apply changes with `/power reload`.
If config.yml has a mistake (like a missing space after `:`), the plugin says so in the console and never saves over
the file. `/power reload` keeps the current settings until the file is fixed. If the server starts with a broken
config.yml, the default settings are used until you fix it and run `/power reload`.

## Controls
**F** (Swap Item With Offhand) swaps items between your hands like normal Minecraft: weapons, shields, totems,
anything. Abilities are cast by holding **Shift** while tapping F:

| Key | Action |
|---|---|
| **F** | Swaps hands, like normal |
| **Shift + F** | Ability 1 |
| **Shift + double-tap F** | Ability 2 (unlocks at 5 player kills) |
| **Shift + triple-tap F** | Ultimate (unlocks at 20 player kills) |
| `/power cast 1/2/3` | Same, for keybind mods |

Every power uses these 3 keys. Ability 1 fires about a third of a second after the tap,
because the plugin waits to see if more taps follow.

`controls.layout: classic` brings back the controls from before 1.17.1, where F alone casts ability 1 (so F can't swap
hands): F = ability 1, Shift + F = ability 2, Shift + double-tap F = ultimate. Kill requirements, the double-tap speed
and kill-farm protection are set in `config.yml` (`unlock:` and `controls:`).

`unlock.reset-kills-on-death` (1.28.0, off by default; also in `/power config` → Unlock): when it's on, a player who
dies loses all their kills, so their abilities lock again until they get the kills back. Only deaths in worlds where
powers are on count. They get a message telling them how many kills they lost.

### Your own keybinds
Those are the keys everybody starts with. Each player can give every ability their own key with `/power keybinds`
(or Controls in the `/power` menu): it shows every ability with its key. Clicking one opens a list of keys and a
**Press a key** button: click it, press the key (or Shift combo, or 2-3 taps) you want, and it is saved. Picking a key
another ability already has swaps the two. The list has 52 choices (counting "no key"), on two pages:

| Keys | Notes |
|---|---|
| F (1-3 taps), Shift + F (1-3 taps) | F on its own still swaps hands unless 1 tap of F casts something |
| Shift + 1 to 9 | While sneaking that hotbar key casts instead of picking the slot |
| Shift + mouse wheel up / down (1.24.0) | The hotbar slot doesn't move. While sneaking, the number key next to your slot counts as a scroll too |
| Shift + Q, Shift + left click at the air | Q needs an item in your hand; hitting a mob doesn't count as a click |
| Shift + right click at the air (1.24.0) | Needs an item in your hand, and the item isn't used; clicks on blocks still build |
| Shift + Jump, Shift + Sprint | |
| 2 or 3 taps of Shift (3 taps: 1.24.0) | With both in use, a double-tap waits a moment to see if a third tap comes |
| Shift + double-tap W, A, S or D (1.24.0) | You only shuffle a little, so it rarely goes off by accident |
| Double-tap A, S or D (1.24.0) | A dash, like in other games. Not W: double-tapping W is how you sprint |
| Double-tap Jump or Sprint (1.24.0) | Holding Jump down doesn't count |
| Sprint (Ctrl) + F, Q, left click, right click, 1 to 9, mouse wheel up / down (1.25.0) | The sprint key works like a second Shift: these count while it is held and Shift isn't. Sprint + Q casts instead of dropping the whole stack. With toggle sprint on, it counts as held while sprinting is toggled on |
| Shift + double left click / double right click at the air (1.25.0) | With both a single and a double click in use, one click waits a moment for a second. Holding the right button down counts as a double click |
| Hold Shift for 1 second, standing still (1.25.0) | Pressing Shift again, letting go or walking cancels it. Standing still while sneaking (at a ledge) casts it too |
| No key | Only `/power cast` works |

How fast the taps must be is `controls.double-tap-ticks`. A player's keys are saved on them and stay when they log out; "Back to the server's keys"
undoes them. Players see that whole list with their own key names in the "Keys you can choose" book of
`/power keybinds`, on the "Press a key" button, in chat while "Press a key" waits (a countdown shows above the hotbar),
and when they hover `/power keybinds` in `/power help` or in the message after rolling a power.

Any key works, but Minecraft only sends a server the keys that have a Minecraft control on them (swap hands, drop,
attack, use, sneak, jump, sprint, walk forwards/left/backwards/right, hotbar 1-9, and the mouse wheel). For a key like R, a player first puts one of those controls on R in
Options → Controls → Key Binds (for example "Swap Item With Offhand"), then presses R in "Press a key". When nothing
arrives, the plugin explains this in chat. Every menu and the HUD show each player's own keys.
`controls.custom-keybinds: false` turns picking off, so everyone uses `controls.layout` and `/power keybinds` only
shows the keys.

## Trust
`/power trust <name>` (or the Trusted Players button in `/power`) keeps your abilities off a player: no damage, no
effects, no pulls or knockback, and their pets are safe too. Offline players can be trusted as well. It works one way,
so the trusted player gets a message with a [Trust them back] button. Each player's list is saved on them.
`trust.enabled: false` turns it off for everyone; `trust.max-trusted` limits how many players one player can trust
(0 = no limit).

## Commands
Players need `mythicpowers.use` (everyone has it by default) to cast abilities, roll, open the menu and use Reverse Cards.
Take it away with a permissions plugin to keep someone from using powers.

- `/power` (aliases `/powers`, `/mp`): opens your power menu (abilities, live cooldowns, lock status, passive), or spins if you have no power yet
- `/power list`: every power in chat with its two abilities and its ultimate, only you see it. Hover a power for its
  full details, or an ability for what it does.
- `/power keybinds` (or `/power keys`): see the key for each of your abilities and change it
- `/power trust <player>`: your abilities never hurt that player (or their pets) anymore; `/power untrust <player>`
  undoes it, `/power trusted` lists who you trust, and `/power trust` alone opens the Trusted Players menu
- `/power info [power]`: your power in chat, or any other one (2.7.0), `/power roll`
- `/power orbs on` or `off`: the orb at your side (2.9.2). `/power orbs view on` or `off`: only whether you see it yourself, in the
  corner of your view (2.8.0). Without on or off they change over
- `/power particles on` or `off`: the light that floats around you (2.9.2)
- `/power hud` (or `/power hud on` or `off`): the skill bar on or off, only for you; `/power hud keys`: with or without your keys under it (2.7.0). Both are
  on a button in the menu too
- `/power pack`: get the MythicPowers Resource Pack (the orbs, icons and sounds) if you said no to it (admins also see
  where it comes from and how many players have it)
- `/power version`: which game MythicPowers found you on (Bedrock, or which Java version) and what it does for it.
  Admins: `/power version <player>`, or without a name everyone online it adapts to (1.42.0)
- `/power recipe`: opens a menu showing how to craft the Reverse Card (you can't take anything out of it)
- Admin (`mythicpowers.admin`): `/power plugin <on|off|toggle|status>` (all of MythicPowers on or off, see above),
  `/power reroll [player]`,
  `/power reroll set <player> <power>` (the roll plays as usual but ends on the power you pick), `/power set <player> <power>`, `/power reset <player>`,
  `/power resetcd [player]`,
  `/power kills <player> [amount]`, `/power reload`,
  `/power settings [enable|disable|toggle] [world]`, `/power givecard [player] [amount]`, `/power config [section]`

## Passives (2.4.0)
Only the two VoidBorn powers have a passive: **Void** (Primordial) and **Eclipse** (Solar Fury). Both give the same four
effects, for as long as a player has the power:

| Effect | What it does |
|---|---|
| Fire Resistance II | No damage from fire and lava. (In Minecraft, level II does exactly the same as level I) |
| Strength II | Normal hits do 3❤ more. Abilities don't change: they always do the number in config.yml |
| Speed II | 40% faster on foot |
| Dolphin's Grace II | Much faster in water. (Level II does the same as level I, and Bedrock Edition doesn't have this effect) |

There are no particles and no icons on the screen; the inventory (E) lists the effects. They stop when a player gets
another power or walks into a world where powers are off.

The other 28 powers have **no passive at all**. Their old ones are only switched off: `powers.<name>.passive.enabled: true`
gives a power its old one back, and `powers.<name>.passive.effects` changes which potion effects a passive gives, also for
Void and Eclipse. Both are in `/power config` too. The first time 2.4.0 starts, it changes these settings in an existing
config.yml by itself; after that they are yours.

Whoever an ability lifts, throws or carries takes no fall damage until they land (2.4.0 for the caster, 2.10.0 for everybody).

## Damage vs armor
Abilities go through the normal damage event (so claim/region plugins still work). Any damage that armor,
Protection IV or Resistance removed is then put back. With `damage.armor-bypass: 1.0` (the default), full Prot IV netherite
takes the same ability damage as no armor. Lower the value in `config.yml` (for example `0.6`) if that is too strong.

Every ability's damage is set in its power's folder, in hearts: `powers.<power>.abilities.<slot>.damage: 4` means every
hit does exactly 4❤, to players and mobs alike. Nothing is multiplied on top. Abilities that end in one big blow also have
`finale-damage`: exactly what that last blow does. Rarer powers start with harder hits.

Every power has the same cooldowns (2.9.4): 15 seconds for ability 1, 30 for ability 2 and 100 for the ultimate. They are
`abilities.ability-1-cooldown`, `abilities.ability-2-cooldown` and `abilities.ultimate-cooldown`: change one, and it changes in every
power. Should only one ability take longer or shorter, give it a number of its own:
`powers.<power>.abilities.<slot>.cooldown` (`-1` = like every power). Cooldowns are exactly their seconds, counted from the cast, and a
change counts straight away, even for a cooldown that is already running.

What an ability's `duration` (in ticks, 20 = 1 second), `radius` and `range` are is written next to them, for every ability in its own
words, and only the numbers that mean something for it are there.

The default numbers are made for an SMP where everyone wears netherite (1.31.0): ability damage goes straight through
armor, Protection, potions and beacons, every power hits hard (even a Common one), and every hit does at least 1❤, so
nothing just tickles. Nothing one-shots a player either: one cast never takes more than 7❤ from a player
(`damage.max-per-cast`), even an ultimate they stand in the whole time, but two abilities can kill someone at full
health. The rarities are close together, so every power can win a fight:

| | Common | Rare | Epic | Legendary | Mythic | VoidBorn |
|---|---|---|---|---|---|---|
| An ability that hits once | 4❤ | 4.2❤ | 4.4❤ | 4.6❤ | 4.8❤ | 5❤ |
| Most one cast takes from a player | 7❤ | 7❤ | 7❤ | 7❤ | 7❤ | 7❤ |

An ability that hits several times does less with each hit, and ultimates hit again and again, for 1 to 1.7❤, many of them with a last blow
of 2.5 to 3❤ (only Fenrir's howl hits once, for 5.8❤). These are the numbers of 2.9.4: 2.10.0 gave every power new abilities and kept how hard it hits.

Fenrir's True Form lowers ability damage by the Resistance it gives (20% by default) while it lasts; every other Resistance (potions,
beacons, golden apples) only works on normal damage, unless `damage.resistance-protects: true`.

Only Void and Eclipse give Strength just for having them (2.4.0, see "Passives" above). It makes their players' normal hits
stronger, not their abilities. No power gives Resistance that way.

The protection against fast kills (`damage.protection`) is off by default, because it makes some hits smaller than
their number. With `enabled: true`, ability damage beyond 10❤ in 4 seconds is reduced by 50% (`burst-cap: 10`,
`burst-reduction: 0.5`), but never below half a heart per hit (`min-per-hit: 0.5`), and a player above half health
can't die to a single hit. All of these are in hearts.

## The 30 powers
| Rarity | Chance | Powers |
|---|---|---|
| VoidBorn | 1% (0.5% each) | Void, Eclipse |
| Mythic | 2.3% (0.4% each) | Starfall, Pandora, Aeon, Odinson, Fenrir, Djinn |
| Legendary | 8.7% | Cipher, Ashborn, Tengu, Drakon, Reaper |
| Epic | 19.0% | Seraph, Nightfall, Graviton, Grimoire, Echo, Alchemist |
| Rare | 26.9% | Wraith, Vampire, Geode, Miasma, Volt |
| Common | 42.1% | Ember, Glacier, Tremor, Zephyr, Bramble, Torrent |

What each of them does is under "The 90 abilities" above.

### The powers that are gone (2.9.0)
From 1.40.0 to 2.8.1 there were twenty more: Spore, Hive, Forge, Reef and Crow (Common), Lodestone, Puppeteer, Sandman, Wisp and Ooze
(Rare), Valkyrie, Siren, Minotaur, Wendigo and Clockwork (Epic), Leviathan, Cerberus, Gryphon, Behemoth and Manticore
(Legendary). 2.9.0 took them out, with their orbs, their first words and the 22 sounds that only they used. The first time it starts:

- **Players** who had one of them get a new roll for free the next time they join, also where `roll.on-first-join` is off. They
  keep all their kills, so what they had unlocked stays unlocked. The experience with the old power stays in `stats.yml`.
- **config.yml** is copied to `config-before-2.9.yml`, and the folders of the twenty leave it.
- **The chances stay the same.** A weight in `rarity-weights` counts once for every power, so each one goes up until its rarity is as
  likely as before: Common 40 → 73, Rare 28 → 56, Epic 18 → 33, Legendary 9 → 18, and Mythic stays 4. With numbers of your own it is worked
  out from those, and powers you had turned off or given a `roll-weight` of their own count the way they did.
- **The orbs of the others keep their numbers** in the resource pack (`FREE` in `sounds/orbs.js`), and every spark keeps its letter
  (`LightFont.Spark`), so an older pack behind your own link (`sounds.url`) still shows the right ones.

Never use one of those names for a new power: saved players and old config files still have them (`Power.java` lists every name that
is taken).

### Their old names
Bramble, Torrent, Miasma, Volt, Echo, Alchemist, Drakon, Reaper, Fenrir and Djinn came with 1.32.0 and were never called anything else.
1.26.0 gave all the others a new name. (Void and Eclipse have their first ones again: they were also called Erebus and Umbra, and in
2.10.0 and 2.10.1 Oblivion and Solaris.)

| Now | Before | | Now | Before |
|---|---|---|---|---|
| Void | Erebus, Oblivion | | Seraph | Light |
| Starfall | StrikeDown | | Nightfall | Dark |
| Eclipse | Umbra, Solaris | | Graviton | Gravity |
| Pandora | Chaos | | Grimoire | Arcane |
| Aeon | Chrono | | Wraith | Shadow |
| Odinson | Thor | | Vampire | Blood |
| Cipher | Null | | Geode | Crystal |
| Ashborn | Phoenix | | Ember | Inferno |
| Tengu | Susanoo | | Glacier | Frost |
| Tremor | Terra | | Zephyr | Gale |

Players keep their power, commands still accept every old name (`/power set Steve void`), and an old config.yml moves every power's folder
to its new name by itself, with a copy of the file before that (`config-before-1.26.yml`, `config-before-2.11.yml`).

1.21.0 took twenty powers out: Astral, Tempest, Verdant, Tidal, Fate, Gorgon, Soul, Venom, Nebula, Abyss, Quantum,
Nightmare, Prism, Anansi, Hydra, Quetzalcoatl, Anubis, Ouroboros, Banshee and Kitsune. Their settings are cleared from
`config.yml` the first time 1.21.0 starts, and a player who had one of them gets a new spin the next time they join.
