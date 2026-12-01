package com.gattodex.app.data

import kotlinx.serialization.Serializable
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** Rarity tiers. Higher = stronger = rarer. */
enum class Tier(val label: String, val color: Long) {
    COMMON("Common", 0xFF9A968F),
    UNCOMMON("Uncommon", 0xFF6FE0B4),
    RARE("Rare", 0xFF6FB7FF),
    EPIC("Epic", 0xFFB98CFF),
    LEGENDARY("Legendary", 0xFFFFB547),
    MYTHIC("Mythic", 0xFFFF5C8A),
    COSMIC("Cosmic", 0xFF7DF9FF),
}

@Serializable
data class Quirk(val text: String, val tier: Int)

@Serializable
data class Weapon(val name: String, val emoji: String, val desc: String, val tier: Int, val power: Int)

@Serializable
data class Attributes(
    val personality: String,
    val personalityTier: Int,
    val quirks: List<Quirk>,
    /** Floof, Zoomies, Sass, Stealth, Chonk, Cuddle — each 1..100 (cosmic cats can exceed). */
    val stats: List<Int>,
    val weapon: Weapon? = null,
    val nemesis: String,
    val favorite: String,
    val move: String,
    val rarity: Int,
    val power: Int,
    val cosmic: Boolean = false,
    val version: Int = 1,
    // v2 extras (flavour only — they don't change rarity)
    val element: String? = null,
    val elementEmoji: String? = null,
    val title: String? = null,
    val talent: String? = null,
    val catchphrase: String? = null,
    val voice: String? = null,
) {
    val tier: Tier get() = Tier.entries[rarity.coerceIn(0, Tier.entries.lastIndex)]

    companion object {
        val STAT_NAMES = listOf("Floof", "Zoomies", "Sass", "Stealth", "Chonk", "Cuddle")
        val STAT_EMOJI = listOf("☁️", "💨", "💅", "🥷", "🍩", "🤗")
    }
}

/**
 * Rolls a cat's attributes. Deterministic per seed, so a cat always keeps its rolls
 * (no re-rolling for a Legendary!).
 */
object AttributeRoller {
    /** Chance (out of 1000) of each tier for personality / quirks. */
    private val TIER_WEIGHTS = intArrayOf(818, 106, 46, 21, 7, 2)
    /** Weapons are already rare; once you have one, the tier is rolled with these weights. */
    private val WEAPON_TIER_WEIGHTS = intArrayOf(470, 285, 155, 62, 22, 6)
    private const val WEAPON_CHANCE = 0.20
    private const val COSMIC_ONE_IN = 256

    fun roll(seed: Long): Attributes {
        val r = Random(seed)
        val cosmic = r.nextInt(COSMIC_ONE_IN) == 0

        val pTier = rollTier(r, TIER_WEIGHTS, cosmic)
        val personality = pickTier(r, PERSONALITIES, pTier)

        val quirkCount = when (r.nextInt(100)) { in 0..59 -> 2; in 60..91 -> 3; else -> 4 }
        val quirks = ArrayList<Quirk>()
        var guard = 0
        while (quirks.size < quirkCount && guard++ < 50) {
            val t = rollTier(r, TIER_WEIGHTS, cosmic)
            val (text, tt) = pickTier(r, QUIRKS, t)
            if (quirks.none { it.text == text }) quirks += Quirk(text, tt)
        }
        quirks.sortByDescending { it.tier }

        val weapon = if (cosmic || r.nextDouble() < WEAPON_CHANCE) {
            val t = rollTier(r, WEAPON_TIER_WEIGHTS, cosmic)
            val (w, wt) = pickTier(r, WEAPONS, t)
            // power grows steeply with tier, with some spread inside a tier
            val power = ((wt + 1) * (wt + 1) * 8 + r.nextInt(5 + wt * 6))
            Weapon(w.name, w.emoji, w.desc, wt, power)
        } else null

        val best = maxOf(personality.second, quirks.maxOfOrNull { it.tier } ?: 0, weapon?.tier ?: 0)
        // Stats: high numbers are rare (skewed curve), boosted a little by the cat's best tier.
        val stats = List(6) {
            val base = 1 + (r.nextDouble().pow(1.7) * 99).roundToInt()
            val boost = best * 4 + (if (cosmic) 20 else 0)
            (base + boost).coerceAtMost(if (cosmic) 150 else 100)
        }
        val power = stats.sum() + (weapon?.power ?: 0) * 3 + best * 25 + (if (cosmic) 300 else 0)

        return withExtras(Attributes(
            personality = personality.first,
            personalityTier = personality.second,
            quirks = quirks,
            stats = stats,
            weapon = weapon,
            nemesis = NEMESES[r.nextInt(NEMESES.size)],
            favorite = FAVORITES[r.nextInt(FAVORITES.size)],
            move = "${MOVE_A[r.nextInt(MOVE_A.size)]} ${MOVE_B[r.nextInt(MOVE_B.size)]}",
            rarity = if (cosmic) Tier.COSMIC.ordinal else best,
            power = power,
            cosmic = cosmic,
        ), seed)
    }

    /** Adds the v2 flavour extras (element, title, talent, catchphrase, voice) without touching the original roll. */
    fun withExtras(a: Attributes, seed: Long): Attributes {
        if (a.element != null) return a
        val r = Random(seed xor 0x5EED_CA7L)
        val (el, emoji) = ELEMENTS[r.nextInt(ELEMENTS.size)]
        return a.copy(
            version = 2,
            element = el,
            elementEmoji = emoji,
            title = "${ROLES[r.nextInt(ROLES.size)]} ${DOMAINS[r.nextInt(DOMAINS.size)]}",
            talent = TALENTS[r.nextInt(TALENTS.size)],
            catchphrase = CATCHPHRASES[r.nextInt(CATCHPHRASES.size)],
            voice = VOICES[r.nextInt(VOICES.size)],
        )
    }

    fun seedFor(id: String, caughtAt: Long): Long = id.hashCode().toLong() * 1_000_003L xor caughtAt

    private fun rollTier(r: Random, weights: IntArray, cosmic: Boolean): Int {
        if (cosmic && r.nextInt(3) == 0) return 3 + r.nextInt(3) // cosmic cats skew to Epic+
        var x = r.nextInt(weights.sum())
        for (i in weights.indices) {
            if (x < weights[i]) return i
            x -= weights[i]
        }
        return 0
    }

    /** Picks from the requested tier, falling back to lower tiers if a tier is empty. */
    private fun <T> pickTier(r: Random, table: List<List<T>>, tier: Int): Pair<T, Int> {
        var t = tier.coerceAtMost(table.lastIndex)
        while (t > 0 && table[t].isEmpty()) t--
        val list = table[t]
        return list[r.nextInt(list.size)] to t
    }

    // ------------------------------------------------------------------ content
    private val PERSONALITIES: List<List<String>> = listOf(
        listOf(
            "Sleepy", "Curious", "Grumpy", "Sassy", "Clingy", "Derpy", "Shy", "Chatty", "Lazy", "Hungry",
            "Playful", "Polite", "Suspicious", "Chill", "Nosy", "Fussy", "Cheerful", "Stubborn", "Dramatic",
            "Snuggly", "Grumbly", "Wiggly", "Bashful", "Peckish", "Smug", "Restless", "Squeaky", "Cuddly",
            "Moody", "Bouncy", "Dozy", "Fidgety", "Prissy", "Wholesome", "Snoozy",
        ),
        listOf(
            "Majestic", "Chaotic", "Bossy", "Goofy", "Mysterious", "Feral", "Sophisticated", "Mischievous",
            "Judgmental", "Theatrical", "Adventurous", "Paranoid", "Elegant", "Unhinged", "Sneaky",
            "Overconfident", "Dramatic Diva", "Nervous Wreck", "Loyal Knight", "Food Critic", "Fashionista",
            "Night Owl", "Gym Rat", "Conspiracy Theorist",
        ),
        listOf(
            "Evil Genius", "Philosopher", "Zen Master", "Gremlin", "Royal", "Detective", "Diva",
            "Pirate Captain", "Mad Scientist", "Mafia Boss", "Poet Laureate", "Undercover Agent",
            "Retired Hitcat", "Influencer", "Fortune Teller", "Cult Leader (benevolent)",
        ),
        listOf(
            "Chosen One", "Cosmic Wanderer", "Shadow Monarch", "Archmage", "Dimension Hopper",
            "Dragon Tamer", "Grand Strategist", "Storm Caller",
        ),
        listOf(
            "Ancient Deity", "Eldritch Floof", "Keeper of the Nine Lives", "Sphinx Reborn", "Moon Emperor",
        ),
        listOf(
            "Literally a God", "Avatar of Chaos", "The First Cat",
        ),
    )

    private val QUIRKS: List<List<String>> = listOf(
        listOf(
            "Knocks things off tables", "Sleeps 18 hours a day", "Sits in any box", "Demands food at 5 AM",
            "Stares at walls for no reason", "Loafs professionally", "Ignores the toy, loves the box",
            "Chirps at birds", "Kneads blankets", "Hates closed doors", "Sits on keyboards",
            "Steals your spot instantly", "Slow-blinks at strangers", "Bites, then purrs",
            "Drinks only from the tap", "Sploots dramatically", "Chases its own tail", "Afraid of cucumbers",
            "Licks plastic bags", "Hides when guests visit", "Brings you 'gifts'", "Yells at the food bowl",
            "Only sleeps in sunbeams", "Attacks feet under blankets", "Pretends not to hear its name",
            "Sniffs your face at 3 AM", "Headbutts for attention", "Makes biscuits on your lap",
            "Eats grass, regrets it", "Sits in the sink", "Hates belly rubs (trap!)",
            "Meows at closed windows", "Loves paper bags", "Sleeps on your clothes",
            "Follows you to the bathroom", "Tail-flicks when annoyed", "Steals bottle caps",
            "Sleeps in the laundry basket", "Ambushes from the stairs", "Bats at dripping taps",
            "Sleeps with tongue out", "Sits like a human", "Has a crooked tail flick", "Purrs while eating",
            "Ignores the expensive bed", "Sleeps on the router", "Steals socks",
            "Paws at the water before drinking", "Loves the sound of crinkling bags",
            "Hates being picked up", "Makes eye contact while knocking things over", "Yawns dramatically",
            "Licks your hair", "Naps in plant pots", "Sits on important papers", "Bites shoelaces",
            "Sleeps on the warmest appliance", "Meows back at the TV", "Chatters at the window",
            "Rolls over but bans belly rubs", "Hides behind thin curtains (fully visible)",
            "Steals your seat the second you stand", "Insists on sitting in your lap only when you're busy",
            "Watches you shower", "Gets the zoomies after using the litter box",
            "Pushes doors open with its head", "Sleeps in a perfect circle", "Paws your face to wake you",
            "Drinks from the toilet", "Sleeps in shoeboxes", "Chews on cables", "Kicks litter everywhere",
            "Eats too fast, then regrets it", "Licks the butter", "Sits on the stairs to trip you",
            "Hates the new furniture for a week", "Sneezes on you", "Tries to bury its food",
            "Bats ornaments off the tree", "Sleeps on the remote",
        ),
        listOf(
            "3 AM Zoomies champion", "Opens doors by itself", "Fetches like a dog", "Plays piano at night",
            "Wins every staring contest", "Has a nemesis next door", "Escape artist",
            "Answers when you talk", "Hunts shadows", "Sleeps in impossible positions",
            "Fits in impossibly small spaces", "Steals hair ties", "Turns off your alarm",
            "Hogs the whole bed", "Purrs like a motorboat", "Rides the robot vacuum",
            "Hears cheese being opened from 3 rooms away", "Judges your life choices",
            "Climbs curtains like a ninja", "Sits on your homework", "Unrolls all the toilet paper",
            "Walks across your video calls", "Has a favorite human (not you)", "Drinks from your glass",
            "Screams at the mail carrier", "Fetches hair ties on command", "Opens drawers to sleep inside",
            "Turns on the faucet", "Waits outside the bathroom door, crying", "Knows exactly when it's 6 PM",
            "Herds the other pets", "Walks on a leash (sometimes)", "High-fives for treats",
            "Rings a bell for food", "Plays hide-and-seek properly", "Steals food off forks",
            "Follows the laser at warp speed", "Escapes into the ceiling", "Rides on your shoulders",
            "Hunts the vacuum cord", "Watches cat videos", "Has a stuffed-toy best friend",
            "Sleeps on the dog", "Sorts its kibble by color",
            "Climbs the bookshelf to the top every morning", "Taught itself to flush the toilet",
            "Stalks the robot vacuum at night", "Sits in the sink while you brush your teeth",
            "Plays fetch with bottle caps", "Snores loudly",
        ),
        listOf(
            "Can open the fridge", "Survived 9 baths", "Speaks fluent sarcasm", "Holds grudges for years",
            "Has a secret second family", "Runs an underground mouse trade", "Has seen things",
            "Reads your mind (mostly about food)", "Knows the Wi-Fi password",
            "Unionized the household pets", "Caught a fly mid-air, once", "Has a fan club on the block",
            "Ordered something online with your card", "Learned to use the light switch",
            "Can sense the vet appointment", "Knows how to unlock the door",
            "Has an Instagram with more followers than you", "Can sense when you're sad",
            "Learned to open the treat cabinet", "Successfully negotiated a second dinner",
            "Hid a stash of 40 hair ties", "Collects one sock from every neighbor",
            "Waits for you at the door exactly when you come home", "Taught the dog to fetch for it",
            "Has been banned from the vet (twice)", "Escaped the cat carrier from the inside",
            "Once ate an entire rotisserie chicken unnoticed", "Can identify every car engine on the street",
        ),
        listOf(
            "Phases through closed doors", "Teleports when you look away",
            "Knocks things over with its mind", "Hypnotizes with a slow blink",
            "Commands an army of pigeons", "Lands on its feet from orbit", "Has a passport",
            "Predicts the weather by napping", "Appears in old photos of the house",
            "Was seen on two rooftops at once", "Has never been seen eating, yet thrives",
            "Opens portals in the laundry basket", "Communicates with crows",
            "Leaves the room colder when it's angry", "Rearranges furniture while you sleep",
        ),
        listOf(
            "Has lived 9 lives and is on the 10th", "Was worshipped in Ancient Egypt (personally)",
            "Knows the secret of the universe; won't share", "Bends time during naps", "Owns the house deed",
            "Was the 'black cat' that crossed the path of history",
            "Sat on the throne of an ancient kingdom", "Is the reason Mondays exist",
            "Won a staring contest with the sun",
        ),
        listOf(
            "Is technically the landlord", "Invented the internet for cat videos",
            "Purrs at the frequency of creation", "Personally knocked the moon into orbit",
            "Is the cat in every cat meme ever",
        ),
    )

    private class W(val name: String, val emoji: String, val desc: String)

    private val WEAPONS: List<List<W>> = listOf(
        listOf(
            W("Hardened Paws", "🐾", "Toe beans tempered like steel."),
            W("Rubber Band Slingshot", "🪀", "Never misses your ankles."),
            W("Sharpened Claws", "🗡️", "Freshly honed on your couch."),
            W("Squeaky Mouse Flail", "🐭", "Squeak. Squeak. Squeak. Doom."),
            W("Hairball Launcher", "🟤", "Disgusting. Effective."),
            W("Yarn Whip", "🧶", "Unravels enemies and sweaters."),
            W("Bottle-Cap Shield", "🛡️", "Small but personal."),
            W("Cardboard Armor", "📦", "If it fits, it protects."),
            W("Toilet Paper Lasso", "🧻", "Two-ply of pure chaos."),
            W("Catnip Pouch", "🌿", "Grants a brief, unhinged power-up."),
            W("Bubble Wrap Armor", "🫧", "Pops dramatically when hit."),
            W("Rolled-Up Newspaper", "📰", "Swats like a pro."),
            W("Pom-Pom Mace", "🎀", "Fluffy, then fearsome."),
            W("Ice Cube Sling", "🧊", "Slides across the floor at enemies."),
            W("Hair Tie Crossbow", "🏹", "Twang. Ow."),
            W("Stolen Sock Sack", "🧦", "Swung with surprising force."),
            W("Pinecone Grenade", "🌰", "Scatters in every direction."),
            W("Paperclip Rapier", "📎", "Tiny but stabby."),
            W("Q-Tip Javelin", "🥢", "Thrown with precision."),
            W("Crunchy Leaf Shield", "🍂", "Crackles menacingly."),
            W("Shoelace Garrote", "👟", "Untied. Then tied around you."),
        ),
        listOf(
            W("Safety Scissors", "✂️", "Snips ribbons, wires and dreams."),
            W("Laser Pointer", "🔴", "Controls the red dot. Controls the world."),
            W("Feather Wand Spear", "🪶", "Elegant. Tickly. Lethal."),
            W("Fish Bone Dagger", "🐟", "Smells terrible, cuts deep."),
            W("Sock Nunchucks", "🧦", "Two socks, zero mercy."),
            W("Spatula of Doom", "🍳", "Flips pancakes and enemies."),
            W("Crinkle Ball Bombs", "💥", "Deafening at 3 AM."),
            W("Water Pistol", "🔫", "Turns the tables on the spray bottle."),
            W("Pinecone Morning Star", "🌰", "Found in the yard. Weaponized."),
            W("Spray Bottle (Reversed)", "💦", "Finally, revenge."),
            W("Wooden Spoon Club", "🥄", "Borrowed from the kitchen."),
            W("Thumbtack Caltrops", "📌", "Scattered across the hallway."),
            W("Pen Cannon", "🖊️", "Knocks pens at high velocity."),
            W("Bell Collar Flail", "🔔", "Jingles of doom."),
            W("Tape Trap", "🩹", "Sticky situations, on demand."),
            W("Mouse-on-a-String Whip", "🐁", "Extremely distracting."),
            W("Mini Fan Blaster", "🌬️", "Blows enemies (and fur) away."),
        ),
        listOf(
            W("Laser Gun", "🔫", "Pew pew. The red dot, but serious."),
            W("Wizard Staff", "🪄", "Casts Fireball, mostly at the curtains."),
            W("Catnip Grenades", "💣", "Area-of-effect euphoria."),
            W("Kibble Ninja Stars", "⭐", "Crunchy and aerodynamic."),
            W("Spicy Hiss", "🔥", "Breathes a cone of pure attitude."),
            W("Freeze Glare", "🧊", "One look and you stop moving."),
            W("Thunder Purr", "⚡", "Shakes the windows."),
            W("Grappling Tail", "🪝", "Swings from bookshelf to bookshelf."),
            W("Boomerang Toy Mouse", "🪃", "Always comes back. Unlike you."),
            W("Kibble Gatling Gun", "🔫", "2,000 kibble per minute."),
            W("Frying Pan of Justice", "🍳", "CLANG."),
            W("Bubble Gun", "🫧", "Traps foes in floating bubbles."),
            W("Hiss of Fear", "😾", "Enemies flee in terror."),
            W("Magnet Paws", "🧲", "Pulls every metal object off the counter."),
            W("Echo Meow", "📢", "Shatters glass at 3 AM."),
            W("Sunbeam Sword", "☀️", "Forged from the warmest spot in the house."),
            W("Shuriken Bottle Caps", "⭐", "Collected for years for this moment."),
        ),
        listOf(
            W("Plasma Claws", "⚔️", "Glow-hot claws that cut through couches."),
            W("Tome of Infinite Naps", "📖", "Sends enemies to sleep, too."),
            W("Telekinesis", "🌀", "Knocks cups off tables from across the room."),
            W("Shadow Step", "🌑", "Teleports between dark corners."),
            W("Rocket Boots", "🚀", "Zoomies, but at Mach 2."),
            W("Cardboard Mech Suit", "🤖", "A box with ambition."),
            W("Pigeon Summoning", "🐦", "Calls a flock to its aid."),
            W("Storm Tail", "🌩️", "Each flick is a lightning bolt."),
            W("Lightning Whiskers", "⚡", "Static so strong it hurts."),
            W("Gravity Paw", "🪐", "Makes anything fall off anything."),
            W("Invisibility Fur", "👻", "Vanishes in plain sight."),
            W("Nine-Tailed Fury", "🦊", "Briefly grows extra tails."),
            W("Phantom Claws", "💀", "Scratches from the other side."),
            W("Hairball Golem", "🗿", "Summons a fuzzy guardian."),
            W("Laser Eye Beams (Lite)", "👀", "Mostly singes curtains."),
        ),
        listOf(
            W("Staff of Infinite Treats", "🍗", "Never runs out. Ever."),
            W("Time-Stop Meow", "⏳", "Freezes time; uses it to eat your sandwich."),
            W("Hairball Hurricane", "🌪️", "A natural disaster with fur."),
            W("Dragon Form", "🐉", "Briefly becomes a very large lizard-cat."),
            W("Golden Scissors of Fate", "✂️", "Snips the red string of destiny."),
            W("Excalipaw", "🗡️", "Pulled from a scratching post."),
            W("Meteor Pounce", "☄️", "Leaps from orbit."),
            W("Crown of a Thousand Naps", "💤", "Puts entire cities to sleep."),
            W("Phoenix Purr", "🔥", "Rises again after every bath."),
        ),
        listOf(
            W("Cosmic Laser Eyes", "👁️", "Twin beams of judgement from the stars."),
            W("Reality-Warping Purr", "🌌", "Rewrites physics, then naps."),
            W("The Ninth Life Crown", "👑", "Cannot be defeated. Only distracted."),
            W("Big Bang Biscuit", "💥", "Kneading that created a universe."),
            W("Black Hole Box", "🕳️", "If it fits, it sits… forever."),
            W("Eye of the Sphinx", "🔺", "Sees all. Judges all."),
        ),
    )

    private val NEMESES = listOf(
        "The Vacuum", "Cucumbers", "The Mail Carrier", "The Red Dot", "Bath Time", "The Neighbor's Dog",
        "Closed Doors", "The Vet", "Aluminum Foil", "Its Own Reflection", "The Spray Bottle", "Balloons",
        "The Hair Dryer", "Mondays", "Squirrels", "The Robot Vacuum", "Thunder", "The Christmas Tree",
        "Citrus", "The Cat Carrier", "Doorbells", "Ceiling Fans", "Plastic Bags", "The Bird Outside",
        "The Empty Food Bowl", "Car Rides", "Nail Clippers", "The Other Cat", "The Printer", "Hiccups",
        "Its Own Tail", "Sneezes", "The Blender", "Moths", "Rain", "The Cone of Shame", "Slippery Floors",
        "The Fridge Hum", "Pigeons", "Zippers", "The Dishwasher", "Fireworks", "Your Ex", "The Smoke Alarm",
        "Wind", "Snowflakes", "Toddlers", "Lemons", "Banana Peels", "Cucumber Imposters",
        "The Garbage Truck", "The Neighbor's Cat", "Socks With Grip Dots", "The Couch Gap", "The Bathtub",
        "Fake Plants", "Garden Gnomes", "Its Own Shadow", "The Dentist (yours)", "Cardboard Cutouts",
        "Tinsel", "Grapes (for some reason)", "The Laundry Machine", "Headphones", "Stairs at Night",
        "The Microwave Beep", "Leaf Blowers", "Squeaky Floorboards", "The Lawn Mower", "Hats",
        "Bluetooth Speakers", "The Toaster", "Cameras", "Gravity", "Mirrors in the Dark",
    )

    private val FAVORITES = listOf(
        "Cardboard boxes", "Sunbeams", "Tuna", "Your keyboard", "Bottle caps", "Hair ties", "Paper bags",
        "Laundry baskets", "Warm laptops", "Feather wands", "Cheese", "Fresh laundry", "Window birds",
        "Your chair", "Crinkle balls", "The bathroom sink", "Bread", "String", "Catnip bananas",
        "Head scratches", "Chin rubs", "The top of the fridge", "Shoelaces", "Your pillow", "Running water",
        "Packing peanuts", "Bubble wrap", "Plastic straws", "Rotisserie chicken", "Midnight snacks",
        "Your phone screen", "Pens (to knock over)", "Your hoodie", "The radiator", "Ribbons", "Ice cubes",
        "Grass", "The car hood", "Tape", "The dishwasher", "Your chair (when you're in it)", "Q-tips",
        "Rubber bands", "Plastic bottle rings", "The top of the bookshelf", "Your sweater",
        "Toilet paper rolls", "Cheese wrappers", "Yogurt lids", "Corn chips", "Bird videos", "Window ledges",
        "Bubble baths (watching)", "Fresh sheets", "Cardboard scratchers", "Earbuds", "Paper towels",
        "Muffins", "Your desk", "Car keys", "Spinning chairs", "Dryer lint", "Feathers", "Cotton balls",
        "Sunny car seats", "Christmas ribbon", "Sandals", "Whipped cream", "Sock drawers", "Cereal boxes",
        "Your face (at 4 AM)", "Pistachio shells", "Bread clips", "Cotton candy (forbidden)",
        "Cardboard castles",
    )

    private val MOVE_A = listOf(
        "Biscuit", "Midnight", "Turbo", "Judgmental", "Sploot", "Tail Whip", "Purr", "Loaf", "Shadow",
        "Zoomie", "Hairball", "Whisker", "Velvet", "Thunder", "Catnip", "Feral", "Fluffy", "Yowling",
        "Sneaky", "Royal", "Chaos", "Butt-Wiggle", "Box", "Toe-Bean", "Sunbeam", "Pancake", "Kitten",
        "Velociraptor", "Burrito", "Disco", "Ninja", "Grumpy", "Moonlight", "Tuna", "Crunchy",
    )

    private val MOVE_B = listOf(
        "Barrage", "Pounce", "Stare", "Slam", "Tornado", "Pulse", "Fortress", "Strike", "Ambush", "Combo",
        "Swipe", "Uppercut", "Dash", "Frenzy", "Nap", "Shriek", "Flurry", "Kick", "Rush", "Rampage",
        "Takedown", "Spin", "Smackdown", "Ritual", "Meteor", "Blast", "Breakdance", "Hug", "Slap", "Sneeze",
        "Wobble", "Headbutt", "Purrnado", "Cannonball", "Biscuit-Bomb",
    )

    val ELEMENTS: List<Pair<String, String>> = listOf(
        "Floof" to "☁️",
        "Sunbeam" to "☀️",
        "Nap" to "💤",
        "Snack" to "🍤",
        "Cardboard" to "📦",
        "Shadow" to "🌑",
        "Chaos" to "🌀",
        "Zoomie" to "💨",
        "Frost" to "❄️",
        "Spice" to "🌶️",
        "Thunder" to "⚡",
        "Moonlight" to "🌙",
        "Static" to "🧲",
        "Catnip" to "🌿",
        "Void" to "🕳️",
        "Arcane" to "🔮",
        "Plasma" to "🟣",
        "Celestial" to "✨",
        "Chrono" to "⏳",
        "Primordial" to "🌋",
        "Ocean" to "🌊",
        "Forest" to "🌲",
        "Ember" to "🔥",
        "Crystal" to "💎",
    )

    private val ROLES = listOf(
        "Duke", "Duchess", "Keeper", "Warden", "Baron", "Emperor", "Guardian", "Thief", "Champion",
        "Professor", "Overlord", "Saint", "Captain", "Bandit", "Inspector", "Chancellor", "Sovereign",
        "Knight", "Prophet", "Collector", "Destroyer", "Archivist", "Queen", "King", "Sheriff", "Wizard",
    )

    private val DOMAINS = listOf(
        "of the Windowsill", "of Cardboard", "of 3 AM", "of Unattended Snacks", "of the Laundry Pile",
        "of Houseplants", "of the Top Shelf", "of Hair Ties", "of the Sunbeam", "of Closed Doors",
        "of the Couch", "of Bottle Caps", "of Midnight Zoomies", "of the Fridge", "of the Keyboard",
        "of Empty Boxes", "of Forbidden Places", "of Lost Socks", "of the Bathroom Sink", "of Gentle Chaos",
        "of the Warm Laptop", "of Crumbs",
    )

    private val TALENTS = listOf(
        "Perfect balance on fence tops", "Opening treat bags in total silence",
        "Finding the one sunbeam in the house", "Fitting through a 3-inch gap",
        "Sleeping through anything except a can opener", "Catching flies mid-air",
        "Timing meows to your alarm", "Sensing open cheese from upstairs",
        "Landing every jump (when watched)", "Picking the most expensive item to sit on",
        "Opening cabinets with one paw", "Appearing the moment you sit down", "Purring on command",
        "Looking innocent next to broken things", "Walking across keyboards without typing (it claims)",
        "Hiding in plain sight", "Climbing anything vertical", "Making biscuits at 200 per minute",
        "Stealing food without leaving evidence", "Waking you exactly 5 minutes before the alarm",
        "Shedding exclusively on black clothes", "Finding every hair tie ever lost",
        "Detecting the vet carrier from three rooms away", "Melting into a puddle when petted",
        "Napping in impossible poses", "Winning staring contests with dogs",
        "Hearing a treat bag from outside", "Choosing the exact middle of the bed",
        "Drinking from a glass without spilling (mostly)", "Making toddlers giggle",
    )

    private val CATCHPHRASES = listOf(
        "Mrrp?", "I wasn't asleep.", "This is my chair now.", "Feed me or face the consequences.",
        "You call that a treat?", "I fits, therefore I sits.", "Nap first, questions later.",
        "Bold of you to assume I'll come when called.", "Everything is mine.",
        "I've been starving for 5 minutes.", "Gravity is a suggestion.", "Your keyboard was warm.",
        "No thoughts, just loaf.", "I saw a bird once.", "Pspsps? Make me.", "I regret nothing.",
        "It was like that when I got here.", "Pet me. No, not like that.", "The red dot will be mine.",
        "Behold, a gift (it's a sock).", "Is that tuna?", "I am the night.", "Zoom zoom.",
        "Respect the floof.", "I knocked it over for science.", "Talk to the paw.",
        "Born to nap, forced to purr.", "Meow means no.", "One more nap and then world domination.",
        "I'm not fat, I'm fluffy.",
    )

    private val VOICES = listOf(
        "Tiny squeak", "Foghorn MEOW", "Chirps like a bird", "Silent meow", "Opera soprano", "Goat scream",
        "Trills on every step", "Yodels at night", "Raspy grandpa voice", "Motorboat purr", "Polite 'mrr'",
        "Dramatic wail", "Sounds like a dial-up modem", "Squeaky toy impression", "Deep growly purr",
        "Says 'hello' (almost)", "Duck-like quack", "Whistling sneeze", "Chatters like a dolphin",
        "Only meows in the bathroom", "Sings to its toys", "Howls at the vacuum", "Questioning 'mrrow?'",
        "Whisper-meow", "Rusty door creak",
    )
}
