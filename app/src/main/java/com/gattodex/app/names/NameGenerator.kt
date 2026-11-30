package com.gattodex.app.names

import kotlin.random.Random

enum class NameStyle(val label: String, val emoji: String) {
    MEDIEVAL("Medieval", "⚔️"),
    MEME("Meme", "🐸"),
    FUNNY("Funny", "🤪"),
    EVIL("Evil", "😈"),
    HOLY("Holy", "😇"),
}

object NameGenerator {

    fun generate(style: NameStyle, random: Random = Random.Default): String = when (style) {
        NameStyle.MEDIEVAL -> "${MED_TITLES.pick(random)} ${MED_NAMES.pick(random)} ${MED_EPITHETS.pick(random)}"
        NameStyle.MEME ->
            if (random.nextInt(4) == 0) MEME_SPECIALS.pick(random)
            else "${MEME_PREFIX.pick(random)} ${MEME_CORE.pick(random)}${MEME_SUFFIX.pick(random)}"
        NameStyle.FUNNY ->
            if (random.nextBoolean()) FUNNY_PUNS.pick(random)
            else "${FUNNY_FIRST.pick(random)} ${FUNNY_LAST.pick(random)}"
        NameStyle.EVIL -> "${EVIL_TITLES.pick(random)} ${EVIL_NAMES.pick(random)} ${EVIL_EPITHETS.pick(random)}"
        NameStyle.HOLY -> "${HOLY_TITLES.pick(random)} ${HOLY_NAMES.pick(random)} ${HOLY_EPITHETS.pick(random)}"
    }

    private fun <T> List<T>.pick(r: Random): T = this[r.nextInt(size)]

    private val MED_TITLES = listOf(
        "Sir", "Lady", "Lord", "Dame", "Baron", "Duchess", "King", "Queen", "Squire",
        "Count", "Earl", "Knight-Commander", "Archduke", "Prince", "Princess",
    )
    private val MED_NAMES = listOf(
        "Whiskerton", "Pawcival", "Mewlin", "Purrcival", "Fluffington", "Clawdette",
        "Gwenpurr", "Lancelick", "Mittensworth", "Tuftsbury", "Furdinand", "Catherine",
        "Bartholomew", "Eleanor of Tuna", "Galapaw",
    )
    private val MED_EPITHETS = listOf(
        "the Bold", "of House Tuna", "the Unnappable", "Slayer of Mice", "the Fluffy",
        "of the Round Litterbox", "Keeper of the Sunbeam", "the Lionhearted", "of Catmelot",
        "the Twice-Fed", "Defender of the Windowsill", "the Long-Whiskered",
        "Warden of the Cardboard Keep", "of the Northern Couch",
    )

    private val MEME_PREFIX = listOf("Big", "Smol", "Absolute", "Certified", "Lil", "Ultra", "Mega", "Chief", "Professional", "Feral")
    private val MEME_CORE = listOf("Chungus", "Chonk", "Loaf", "Floof", "Boi", "Bean", "Unit", "Gremlin", "Void", "Menace", "Goblin", "Sploot", "Blep", "Mlem")
    private val MEME_SUFFIX = listOf("", "", " 3000", ".exe", " Supreme", " Jr.", " (Real)", " the Vibe Checker", " Deluxe", " No Cap")
    private val MEME_SPECIALS = listOf(
        "Keyboard Cat II", "Nyan Nyan", "Grumpus Maximus", "Bongo", "Polite Cat", "Maxwell",
        "Huh Cat", "Big Floppa", "Smudge (Not Today)", "Vibing Cat", "Pop Cat", "Crunchy Cat",
        "Banana Cat", "Uni Cat", "Sad Hamster's Rival", "Chipi Chipi",
    )

    private val FUNNY_PUNS = listOf(
        "Chairman Meow", "Catrick Swayze", "Purrlock Holmes", "Leonardo DiCatprio", "Meowly Cyrus",
        "Catsanova", "Fuzz Aldrin", "Clawdia Schiffer", "Sir Napsalot", "Count Fluffula",
        "Pablo Picatso", "Kitty Purry", "Furry Potter", "Santa Paws", "Catzilla",
        "Meowtallica", "Pawdrey Hepburn", "Hairy Pawter", "Vincent van Meow", "Obi-Wan Catnobi",
    )
    private val FUNNY_FIRST = listOf("Meatball", "Pickles", "Toast", "Nugget", "Beans", "Waffles", "Noodle", "Potato", "Tater Tot", "Biscuit", "Dumpling", "Cheeto")
    private val FUNNY_LAST = listOf(
        "McFluff", "Von Snuggles", "Esq.", "the Third", "Wigglebottom", "Fuzzbutt",
        "Snorington", "McNapface", "Crumbs", "Sneezeworth", "Bonkers", "Thunderpaws",
    )

    private val EVIL_TITLES = listOf("Lord", "Dread Baron", "Dark Overlord", "Countess", "Emperor", "Warlock", "Doom-Duke", "Shadow Queen", "Grand Inquisitor", "Necromancer")
    private val EVIL_NAMES = listOf(
        "Clawdius", "Hissandra", "Shadowfang", "Mittens", "Nightpaw", "Fluffernox",
        "Vexpurr", "Scratchula", "Hairball", "Grimalkin", "Malphurr", "Morgana Meowfay",
    )
    private val EVIL_EPITHETS = listOf(
        "the Destroyer", "of the Shattered Vase", "Bringer of 3AM Zoomies", "the Knocker of Cups",
        "Devourer of Socks", "the Merciless", "Who Sits on Keyboards", "of the Eternal Hunger",
        "Ruler of the Abyss Under the Bed", "the Unforgiving", "Shredder of Curtains",
    )

    private val HOLY_TITLES = listOf("Saint", "Brother", "Sister", "Pope", "Archangel", "Bishop", "Father", "Mother Superior", "Blessed", "Friar", "Cardinal", "Abbess")
    private val HOLY_NAMES = listOf(
        "Purrnadette", "Meowchael", "Biscuit", "Fluffius", "Whiskerius", "Gabrielle",
        "Pawl", "Catherine", "Tobias", "Benedict", "Felicity", "Ignatius",
    )
    private val HOLY_EPITHETS = listOf(
        "the Merciful", "IX", "of the Holy Sunbeam", "Patron of Naps", "the Most Purrful",
        "of Assisi", "the Serene", "Keeper of the Sacred Lap", "the Radiant",
        "of the Blessed Tuna", "Guardian of Lost Hair Ties",
    )
}
