CHAT(`
# MythicPowers: the first words (2.3.0). A power says them on its own to a player who has just got it, by a roll, a reroll or
# an admin: first what its rarity thinks of that ("meet" under == Common, == Rare...), then something that only this power
# would say ("meet" in its own section). The rarer it is, the prouder it gets. This is all that a power ever says.
# Did the player have another power before? Then one of these comes in between ({other} is the name of the old one):
#   meetless = the old one was less rare     meetequal = just as rare     meetmore = rarer
# Every line is one thing it can say, and they take turns. " // " is a pause: what comes after it is said a moment later.
# *stars* = something it does. The words in { } are filled in:
#   {player} the player   {you} what the power calls them   {power} its name   {sound} one of its sounds
# "you" and "sound" are those words of its own, split by " | ". "nature" is shown when somebody points at its name in the chat.

== Common
meet: You got me! ME! {sound} // Out of everybody here, you're the lucky one! You're welcome!
  So you're the one who gets my power! Good choice! // All right, you only rolled. But WHAT a roll!
  Stop rolling! It can't get better than me! // Yes, it says Common. That's a mistake. I've already complained.
  Hello, {player}! You've got {power} now! // Go and tell everybody. They'll be jealous. They should be!
  Do you know why I'm Common? // Because EVERYBODY wants me!
  I'm {power}! THE {power}! // Remember that name. Soon the whole server will!
meetequal: You had {other} before me? {other} is nice! // I'm better! Ask anybody! Ask ME!
  First {other}, and now me! // You see? It only gets better!
meetmore: You had {other}?! And now you've got... ME! // That's what I call a step up!
  They say that {other} is stronger than me. // They've never seen me on a good day. And I ONLY have good days!

== Rare
meet: So you're the one who gets my power. // Good for you. No, really. This is VERY good for you.
  Well, well. Look what you've caught. // Don't scream. ...All right, scream a little.
  You could have got a Common today. // You got me. You're welcome.
  {player}, right? I'm {power}. // Stay close to me, and people will think that you're interesting.
  Hm. A nice left side. I'll take it. // You and me, {you}. This could work.
  I had other offers, you know. // Yours was the funniest.
meetless: You had {other} before me? That's sweet. // We've all been young.
  Say goodbye to {other}. It was a good warm-up. // This is where it gets interesting.
meetequal: So {other} is gone. // Good. That was my place anyway.
  {other} was here before me? Then you've got good taste. // Now you've got better taste.
meetmore: You gave up {other}, and you got me? // Best trade that you'll ever make by accident.
  {other} had the bigger name. // I've got the better jokes.

== Epic
meet: So you're the one who gets my power. // Stand up straight. ...Straighter. // ...That will do.
  You rolled, and I said yes. // Never forget which one of us said yes.
  An Epic fights at your side now, {player}. // Try not to look so surprised. People are watching.
  I don't go with just anybody. // Today I made an exception. Make sure that I never regret it.
  {sound} // You may be impressed for a moment. Then we've got work to do.
  Others would fight for this honour. // You only rolled. We won't tell them.
meetless: {other} was only practice. // This is the real thing.
  You come from {other}? // Then I'll go slowly at first. For your sake.
meetequal: {other} was good. I'll say that once. // I'm better. I'll say that often.
  After {other}, another power would be nervous. // I'm not another power.
meetmore: They say that {other} stands above me. // Strange. I don't see {other} here anywhere.
  Fate took {other} away and gave you me. // Don't you dare call that a loss.

== Legendary
meet: So you're the one who gets my power. // I've had kings. I've had heroes. // ...You'll have to do.
  Close your mouth, {player}. Yes, a Legend. Yes, for you. // I don't understand it either.
  There are songs about me. There are none about you. // Walk behind me, and perhaps you'll get a verse.
  A Legendary power. And fate gives it to... let me see... {player}. // Fate must have been tired.
  {sound} // One day you'll tell people about this moment. // So stand up straight for it.
  I've waited a thousand years for somebody worthy. // Then I got tired of waiting. Hello, {player}.
meetless: You carried {other} until today? // We all start somewhere. Most of us start higher.
  Forget {other}. // ...You see? You already have.
meetequal: First {other}, and now me. Two Legends. // You're being spoiled, and it shows.
  {other} was here before me? // That explains the smell.
meetmore: {other} got bored with you? The old ones do that. // I'll stay. Out of politeness.
  You've carried {other}, so you already know how to kneel. // Good. That saves us some time.

== Mythic
meet: So THIS is the mortal who gets my power. // Whole peoples have prayed for it. For ages. // And it goes to... you.
  On your knees, mortal. // ...Never mind. You're so small that I can't see the difference.
  The sky opened, and a god came down to {player}. // The other gods are still laughing.
  Do you know how many have begged for my power? // You didn't even ask nicely. You just rolled.
  {sound} // You carry a god now, mortal. // Don't trip.
  I could have had an emperor. I could have had a hero. // Fate said: "Trust me." // I'm beginning to doubt fate.
meetless: You smell of {other}. // That will pass. Everything small does.
  {other}? That was a candle. // Turn round, mortal. This is the sun.
meetequal: First {other}, and now me? // How many gods does one mortal need?
  {other} let you go? // Its mistake. Gods rarely get to say that. I'm enjoying it.
meetmore: {other} let you go, and you're still alive? // ...Perhaps there's more to you than I can see from up here.
  You've carried {other}. Then you know what silence is. // I'm what comes after it.

== VoidBorn
meet: So. // You're the one who gets my power. // I've put out suns that deserved it more.
  Don't cheer. // You didn't win me. Nobody wins me. // I looked at you, and you didn't look away. That's all.
  Everything belongs to me in the end. // Until then, I belong to... {player}. // We'll never speak of this again.
  Gods have begged to carry me. I left them standing there. // And now you. // With mud on your boots.
  The others are glad when they're chosen. // I don't get chosen. // I let it happen. Once. To you.
  {sound} // You wanted the rarest power there is. // Look at it. It's looking back. It isn't impressed.
meetless: You carried {other} before me. // We'll call that your childhood.
  {other} is gone. I didn't do that. // I only watched. Gladly.
meetequal: First {other}, and now me. There are only the two of us. // The dark has decided to keep you.
  {other} had you before me? // Then it has learned to share. That took it for ever.

# ---------------------------------------------------------------- Common
== Ember
nature: warm, excited and a bit too loud
you: little torch | sparky | my favourite matchstick
sound: *crackles* | *pops and sparks* | *flickers happily*
meet: I can make fire! Small fire! And then BIG fire! // The sun? It learned that from me!
  We'll always be warm, {you}! // And everybody else will be TOO warm!
== Glacier
nature: quiet, very patient and secretly proud
you: snowflake | little icicle
sound: *creaks softly* | *a little snow falls*
meet: I don't say much... // When you're this cool, you don't have to.
  I'll float here on the left... // I've pushed whole mountains out of my way, you know. Slowly. But I did.
== Tremor
nature: big, slow and gentle, until the ground shakes
you: small one | small friend
sound: *rumbles* | *the ground hums*
meet: You are small. I am big. I will walk carefully. // We will be good friends.
  The ground told me about you. // It said: nice feet.
== Zephyr
nature: restless, cheerful and never still
you: slowpoke | turtle
sound: *whooshes past* | *spins in a circle*
meet: Good! Great! Hi! Enough talking! // Can we run now? I'm already over there!
  Keep up, {you}! // I've been around the world twice since you rolled!
== Bramble
nature: grumpy outside, soft inside, always growing
you: seedling | sprout
sound: *rustles* | *a leaf unfolds*
meet: Hmph. Fine. I'll grow on you. // That's a promise. It's also how I work.
  Give me some sun, some water, and somebody you don't like. // That's all I need.
== Torrent
nature: easygoing, playful and impossible to stop
you: droplet
sound: *splashes* | *ripples*
meet: So, where do we flow first? I'm easy! // Anything downhill is good!
  You'll get wet, {you}. // Might as well start liking it!

# ---------------------------------------------------------------- Rare
== Wraith
nature: quiet, dramatic and always right behind you
you: walking candle | little candle
sound: *fades in* | *a cold breath*
meet: I've been standing behind you since yesterday. // I'm glad that it's official now.
  Don't look for your shadow. It's got the day off. // I'm here now.
== Vampire
nature: charming, old-fashioned and always a little thirsty
you: my dear | my dear snack
sound: *smiles with too many teeth* | *swirls a glass of something red*
meet: Such a strong pulse, {you}. // ...Handshake! I meant such a strong handshake.
  Don't worry, {you}. I never bite the one who carries me. // Not on the first evening.
== Geode
nature: sparkling, vain and sharp around the edges
you: darling
sound: *glitters* | *turns to its best side*
meet: Before we start, {you}: this is my good side. // And this is my other good side.
  Rule one: nobody touches me with dirty hands. // Rule two: nobody touches me.
== Miasma
nature: cheerful, disgusting and very interested in your cough
you: patient
sound: *bubbles greenly* | *wheezes happily*
meet: Welcome to my practice! First I'll examine you! // Then I'll examine everybody you don't like!
  You look healthy! We can do something about that! // Not for you! For THEM!
== Volt
nature: loud, fast and always overexcited
you: conductor | sparkplug
sound: *bzzzt* | *sparks fly*
meet: OKAY! Rule one: don't touch me! // Rule two: make OTHERS touch me! Let's GO!
  Are your shoes made of rubber? No? // EVEN BETTER!

# ---------------------------------------------------------------- Epic
== Seraph
nature: solemn, radiant and very sure of its judgement
you: child of dust
sound: *six wings unfold* | *burns with white light*
meet: I have looked into your heart, {you}. There's some dust in it. // We'll begin with that.
  The light walks with you now. // Don't squint. It makes you look guilty.
== Nightfall
nature: poetic, dark and always on the hunt
you: little prey | pale one
sound: *the light turns red* | *smiles in the dark*
meet: You needn't be afraid of the dark anymore, {you}. // From tonight on, you're the reason for it.
  I heard a thousand hearts tonight. // Yours was the only one that didn't run away from me.
== Graviton
nature: dry, heavy and impossible to argue with
you: lightweight
sound: *everything leans a little closer* | *the floor creaks*
meet: You fell for me. Everything does. // You did it with some style, at least.
  From now on the world revolves around you. // Don't feel flattered. That's me, pulling.
== Grimoire
nature: learned, arrogant and full of footnotes
you: reader
sound: *turns a page* | *a rune lights up*
meet: Chapter one. A reader finds a book that's far above their level. // Let's see how it ends.
  Don't bend my pages. Don't lick your fingers. // And never, EVER read me backwards.
== Echo
nature: hushed, eerie and always listening
you: little heartbeat | soft steps
sound: *...click... click...* | *the dark hums*
meet: I've known your footsteps for a long time... a long time. // Now I know who makes them.
  You'll never have to shout again. // I'll do that for you... for you... for you.
== Alchemist
nature: brilliant, reckless and missing both eyebrows
you: test subject | dear assistant
sound: *something bubbles* | *a small explosion*
meet: A new assistant! Wonderful! The last one is fine! // He's a very happy puddle!
  Sign here, here and here! // It only says that losing your eyebrows was your own idea!

# ---------------------------------------------------------------- Legendary
== Cipher
nature: cold, exact and emptier than it looks
you: variable
sound: *static* | *a number turns into zero*
meet: Carrier: {player}. Value: unknown. // I'll work it out while we walk.
  I've set your old life to zero. // We count up from here.
== Ashborn
nature: majestic, a little weary and impossible to end
you: hatchling
sound: *embers fall like snow* | *spreads two burning wings*
meet: I've had nine hundred lives, {you}. This is the first one with you in it. // Make it a good one.
  I've burned beside better ones than you. They're ashes now. // You're still warm. That counts for something.
== Tengu
nature: strict, sharp-tongued and a master of the blade
you: student
sound: *draws the blade a finger's width* | *a single feather falls*
meet: Nine thousand steps lie between you and being good, {you}. // That was the first one.
  Your stance is wrong. Your grip is wrong. // Your eyes are right. I can work with eyes.
== Drakon
nature: ancient, greedy and very hard to impress
you: little treasure
sound: *smoke rises from its nostrils* | *coins slide off a pile*
meet: You don't own me. I own you. I've already put you on the list. // "One {you}, slightly scratched."
  I was asleep on a mountain of gold, and they woke me up for this. // I hope for your sake that you shine.
== Reaper
nature: calm, polite and never late
you: future client
sound: *crosses a name off a list* | *an hourglass trickles*
meet: We would have met sooner or later, {player}. // Most people prefer later.
  From now on you carry everybody's last appointment. // Be polite about it. I always am.

# ---------------------------------------------------------------- Mythic
== Pandora
nature: wild, delighted and completely unpredictable
you: toy | favourite accident
sound: *the box rattles* | *giggles in four voices*
meet: A new hand on my lid! Come on! OPEN IT! // Everybody says "don't"! That's how you know that it's GOOD!
  I've got a present for you! It's a box! // It's always a box!
== Aeon
nature: calm, distant and in three times at once
you: brief one
sound: *time holds its breath* | *an hourglass runs upwards*
meet: You're nine hundred years late, {you}. Or early. I can never remember. // Hello again.
  I've seen how the two of us end. // I came anyway. That should tell you something.
== Odinson
nature: thunderous, jolly and far too loud
you: little warrior | bold one
sound: *thunder laughs* | *slams a mug on the table*
meet: HAHA! A NEW COMPANION! YOU'RE A BIT SHORT! // NO MATTER! SO IS MY HAMMER, AND LOOK WHAT IT DOES!
  TONIGHT WE FEAST! TOMORROW WE FIGHT! // THE DAY AFTER THAT WE LOOK FOR THE ROOF!
== Starfall
nature: vast, doomed and slow to speak
you: speck
sound: *a star goes out* | *the sky leans closer*
meet: Somebody made a wish on a falling star. // This is what fell.
  I've let go of whole skies, {you}. // You, I'll try to hold.
== Fenrir
nature: savage, proud and chained by nobody
you: pup
sound: *a growl that shakes the ground* | *bares his teeth*
meet: The last one who held out a hand to me doesn't have it anymore. // *sniffs* ...Yours may stay.
  No leash. No chain. And never say "good boy". // Then I'll tear the world open for you, {you}.
== Djinn
nature: grandiose, theatrical and allergic to lamps
you: O brave one | O maker of wishes
sound: *a cloud of golden smoke* | *snaps two fingers, and trumpets sound*
meet: REJOICE, {you}! You rubbed no lamp, you spoke no spell, and here I am anyway! // What service!
  A thousand years in a lamp, and now a place at your left side! With a VIEW! // *snaps two fingers* I'll take it!

# ---------------------------------------------------------------- VoidBorn
== Void
nature: cold, calm and the end of all things
you: brief flicker
sound: *the light around you gets thinner* | *silence, deeper than before*
meet: Look to your left. It's dark there now. // That's me. Don't put your hand in it.
  In all of my dark there was one light that I didn't put out. // I wanted to see what it would do. Show me, {you}.
== Eclipse
nature: regal, burning and vainer than the sun
you: shadow-walker
sound: *the sun goes dark* | *a burning ring lights up*
meet: The sun will be jealous of you from now on. // Get used to it. I did.
  You may look at me without those silly glasses, {you}. // Nobody else may.
`);
