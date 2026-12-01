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

        return Attributes(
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
        listOf("Sleepy", "Curious", "Grumpy", "Sassy", "Clingy", "Derpy", "Shy", "Chatty", "Lazy", "Hungry", "Playful",
            "Polite", "Suspicious", "Chill", "Nosy", "Fussy", "Cheerful", "Stubborn", "Dramatic", "Snuggly"),
        listOf("Majestic", "Chaotic", "Bossy", "Goofy", "Mysterious", "Feral", "Sophisticated", "Mischievous",
            "Judgmental", "Theatrical", "Adventurous", "Paranoid"),
        listOf("Evil Genius", "Philosopher", "Zen Master", "Gremlin", "Royal", "Detective", "Diva", "Pirate Captain"),
        listOf("Chosen One", "Cosmic Wanderer", "Shadow Monarch", "Archmage"),
        listOf("Ancient Deity", "Eldritch Floof"),
        listOf("Literally a God"),
    )

    private val QUIRKS: List<List<String>> = listOf(
        listOf(
            "Knocks things off tables", "Sleeps 18 hours a day", "Sits in any box", "Demands food at 5 AM",
            "Stares at walls for no reason", "Loafs professionally", "Ignores the toy, loves the box", "Chirps at birds",
            "Kneads blankets", "Hates closed doors", "Sits on keyboards", "Steals your spot instantly",
            "Slow-blinks at strangers", "Bites, then purrs", "Drinks only from the tap", "Sploots dramatically",
            "Chases its own tail", "Afraid of cucumbers", "Licks plastic bags", "Hides when guests visit",
            "Brings you 'gifts'", "Yells at the food bowl", "Only sleeps in sunbeams", "Attacks feet under blankets",
            "Pretends not to hear its name", "Sniffs your face at 3 AM", "Headbutts for attention",
            "Makes biscuits on your lap", "Eats grass, regrets it", "Sits in the sink", "Hates belly rubs (trap!)",
            "Meows at closed windows", "Loves paper bags", "Sleeps on your clothes", "Follows you to the bathroom",
            "Tail-flicks when annoyed", "Steals bottle caps", "Sleeps in the laundry basket", "Ambushes from the stairs",
            "Bats at dripping taps",
        ),
        listOf(
            "3 AM Zoomies champion", "Opens doors by itself", "Fetches like a dog", "Plays piano at night",
            "Wins every staring contest", "Has a nemesis next door", "Escape artist", "Answers when you talk",
            "Hunts shadows", "Sleeps in impossible positions", "Fits in impossibly small spaces", "Steals hair ties",
            "Turns off your alarm", "Hogs the whole bed", "Purrs like a motorboat", "Rides the robot vacuum",
            "Hears cheese being opened from 3 rooms away", "Judges your life choices", "Climbs curtains like a ninja",
            "Sits on your homework", "Unrolls all the toilet paper", "Walks across your video calls",
            "Has a favorite human (not you)", "Drinks from your glass", "Screams at the mail carrier",
        ),
        listOf(
            "Can open the fridge", "Survived 9 baths", "Speaks fluent sarcasm", "Holds grudges for years",
            "Has a secret second family", "Runs an underground mouse trade", "Has seen things",
            "Reads your mind (mostly about food)", "Knows the Wi-Fi password", "Unionized the household pets",
            "Caught a fly mid-air, once", "Has a fan club on the block", "Ordered something online with your card",
            "Learned to use the light switch", "Can sense the vet appointment",
        ),
        listOf(
            "Phases through closed doors", "Teleports when you look away", "Knocks things over with its mind",
            "Hypnotizes with a slow blink", "Commands an army of pigeons", "Lands on its feet from orbit",
            "Has a passport", "Predicts the weather by napping",
        ),
        listOf(
            "Has lived 9 lives and is on the 10th", "Was worshipped in Ancient Egypt (personally)",
            "Knows the secret of the universe; won't share", "Bends time during naps", "Owns the house deed",
        ),
        listOf("Is technically the landlord", "Invented the internet for cat videos", "Purrs at the frequency of creation"),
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
        ),
        listOf(
            W("Staff of Infinite Treats", "🍗", "Never runs out. Ever."),
            W("Time-Stop Meow", "⏳", "Freezes time; uses it to eat your sandwich."),
            W("Hairball Hurricane", "🌪️", "A natural disaster with fur."),
            W("Dragon Form", "🐉", "Briefly becomes a very large lizard-cat."),
            W("Golden Scissors of Fate", "✂️", "Snips the red string of destiny."),
        ),
        listOf(
            W("Cosmic Laser Eyes", "👁️", "Twin beams of judgement from the stars."),
            W("Reality-Warping Purr", "🌌", "Rewrites physics, then naps."),
            W("The Ninth Life Crown", "👑", "Cannot be defeated. Only distracted."),
        ),
    )

    private val NEMESES = listOf(
        "The Vacuum", "Cucumbers", "The Mail Carrier", "The Red Dot", "Bath Time", "The Neighbor's Dog", "Closed Doors",
        "The Vet", "Aluminum Foil", "Its Own Reflection", "The Spray Bottle", "Balloons", "The Hair Dryer", "Mondays",
        "Squirrels", "The Robot Vacuum", "Thunder", "The Christmas Tree", "Citrus", "The Cat Carrier", "Doorbells",
        "Ceiling Fans", "Plastic Bags", "The Bird Outside", "The Empty Food Bowl", "Car Rides", "Nail Clippers",
        "The Other Cat", "The Printer", "Hiccups", "Its Own Tail", "Sneezes", "The Blender", "Moths", "Rain",
        "The Cone of Shame", "Slippery Floors", "The Fridge Hum", "Pigeons", "Zippers",
    )

    private val FAVORITES = listOf(
        "Cardboard boxes", "Sunbeams", "Tuna", "Your keyboard", "Bottle caps", "Hair ties", "Paper bags",
        "Laundry baskets", "Warm laptops", "Feather wands", "Cheese", "Fresh laundry", "Window birds", "Your chair",
        "Crinkle balls", "The bathroom sink", "Bread", "String", "Catnip bananas", "Head scratches", "Chin rubs",
        "The top of the fridge", "Shoelaces", "Your pillow", "Running water", "Packing peanuts", "Bubble wrap",
        "Plastic straws", "Rotisserie chicken", "Midnight snacks", "Your phone screen", "Pens (to knock over)",
        "Your hoodie", "The radiator", "Ribbons", "Ice cubes", "Grass", "The car hood", "Tape", "The dishwasher",
    )

    private val MOVE_A = listOf(
        "Biscuit", "Midnight", "Turbo", "Judgmental", "Sploot", "Tail Whip", "Purr", "Loaf", "Shadow", "Zoomie",
        "Hairball", "Whisker", "Velvet", "Thunder", "Catnip", "Feral", "Fluffy", "Yowling", "Sneaky", "Royal",
        "Chaos", "Butt-Wiggle", "Box", "Toe-Bean", "Sunbeam",
    )
    private val MOVE_B = listOf(
        "Barrage", "Pounce", "Stare", "Slam", "Tornado", "Pulse", "Fortress", "Strike", "Ambush", "Combo", "Swipe",
        "Uppercut", "Dash", "Frenzy", "Nap", "Shriek", "Flurry", "Kick", "Rush", "Rampage", "Takedown", "Spin",
        "Smackdown", "Ritual", "Meteor",
    )
}
