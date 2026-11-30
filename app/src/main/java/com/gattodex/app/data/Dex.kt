package com.gattodex.app.data

enum class Habitat(val label: String) { DOMESTIC("Domestic"), WILD("Wild"), MYSTERY("Mystery") }

data class DexEntry(
    val id: String,
    val number: Int,
    val name: String,
    val habitat: Habitat,
    val color: Long,
    val blurb: String,
    /** ImageNet labels from the on-device model that map to this entry. */
    val modelLabels: List<String> = emptyList(),
)

object Dex {
    const val MYSTERY_ID = "mystery"

    val entries: List<DexEntry> = listOf(
        // ---- Domestic ----
        DexEntry("tabby", 1, "Tabby", Habitat.DOMESTIC, 0xFFE0A35B,
            "The classic swirl-coated house cat. Marked with an 'M' on the forehead — M for Menace.",
            listOf("tabby")),
        DexEntry("mackerel", 2, "Mackerel Tabby", Habitat.DOMESTIC, 0xFFC98A4B,
            "Tiger-striped and proud of it. Believes it is a much larger animal.",
            listOf("tiger cat")),
        DexEntry("persian", 3, "Persian", Habitat.DOMESTIC, 0xFFE8D3B9,
            "A flat-faced cloud of luxury. Sheds enough per year to build a second Persian.",
            listOf("persian cat")),
        DexEntry("siamese", 4, "Siamese", Habitat.DOMESTIC, 0xFFB7A48C,
            "Blue-eyed, color-pointed and extremely vocal. Will tell you about its day. Loudly.",
            listOf("siamese cat")),
        DexEntry("egyptian_mau", 5, "Egyptian Mau", Habitat.DOMESTIC, 0xFFB5B8A0,
            "Naturally spotted speedster, descended from cats the pharaohs worshipped. It remembers.",
            listOf("egyptian cat")),
        DexEntry("maine_coon", 6, "Maine Coon", Habitat.DOMESTIC, 0xFF9C6B45,
            "Gentle giant with lynx-tipped ears and a lion's ruff. Mostly floof by volume."),
        DexEntry("bengal", 7, "Bengal", Habitat.DOMESTIC, 0xFFD58A3A,
            "A tiny leopard with the energy of a caffeinated squirrel. Loves water, hates boredom."),
        DexEntry("ragdoll", 8, "Ragdoll", Habitat.DOMESTIC, 0xFFCFD7E6,
            "Goes completely limp when picked up. Professional at being held."),
        DexEntry("british_shorthair", 9, "British Shorthair", Habitat.DOMESTIC, 0xFF8C97A8,
            "A round, plush teddy bear with a permanent polite smile. Tea not included."),
        DexEntry("russian_blue", 10, "Russian Blue", Habitat.DOMESTIC, 0xFF7E93AD,
            "Silver-blue coat and emerald eyes. Shy, elegant, secretly a goofball."),
        DexEntry("sphynx", 11, "Sphynx", Habitat.DOMESTIC, 0xFFE7B4A6,
            "Hairless, warm as a hot-water bottle, and always looking for your lap."),
        DexEntry("scottish_fold", 12, "Scottish Fold", Habitat.DOMESTIC, 0xFFC4B09A,
            "Folded ears give it the look of a permanently surprised owl."),
        DexEntry("abyssinian", 13, "Abyssinian", Habitat.DOMESTIC, 0xFFC7743B,
            "Ticked golden coat and endless curiosity. Has opened every cupboard you own."),
        DexEntry("norwegian_forest", 14, "Norwegian Forest", Habitat.DOMESTIC, 0xFF8A7A63,
            "A viking in a fur coat. Built for snow, used for napping."),
        DexEntry("orange", 15, "Orange Cat", Habitat.DOMESTIC, 0xFFFF9A3C,
            "Shares a single brain cell with every other orange cat. Today is not its turn."),
        DexEntry("black", 16, "Black Cat", Habitat.DOMESTIC, 0xFF6B6F86,
            "A pocket-sized void. Brings good luck to anyone smart enough to adopt one."),
        DexEntry("tuxedo", 17, "Tuxedo", Habitat.DOMESTIC, 0xFFA2A6BC,
            "Always dressed for a gala. Behaves like it crashed one."),
        DexEntry("calico", 18, "Calico", Habitat.DOMESTIC, 0xFFE58F6B,
            "A patchwork of orange, black and white — and nearly always female. Spicy."),
        DexEntry("tortie", 19, "Tortoiseshell", Habitat.DOMESTIC, 0xFFA6603F,
            "Brindled chaos in feline form. Famous for 'tortitude'."),
        DexEntry("domestic", 20, "Domestic Shorthair", Habitat.DOMESTIC, 0xFFB79C80,
            "The beloved everycat. No pedigree, all personality."),
        // ---- Wild ----
        DexEntry("lion", 21, "Lion", Habitat.WILD, 0xFFE2B15B,
            "King of the savanna. Sleeps up to 20 hours a day, so basically a big house cat.",
            listOf("lion")),
        DexEntry("tiger", 22, "Tiger", Habitat.WILD, 0xFFFF7A2F,
            "The largest cat on Earth. Every stripe pattern is unique, like a fingerprint.",
            listOf("tiger")),
        DexEntry("leopard", 23, "Leopard", Habitat.WILD, 0xFFE0B04B,
            "Rosette-spotted climber that hauls its dinner up trees.",
            listOf("leopard")),
        DexEntry("jaguar", 24, "Jaguar", Habitat.WILD, 0xFFCF8E3C,
            "The Americas' powerhouse with the strongest bite of any big cat. Loves a swim.",
            listOf("jaguar")),
        DexEntry("cheetah", 25, "Cheetah", Habitat.WILD, 0xFFF0C46B,
            "0 to 100 km/h in about three seconds. Chirps instead of roaring.",
            listOf("cheetah")),
        DexEntry("snow_leopard", 26, "Snow Leopard", Habitat.WILD, 0xFFBFC9D6,
            "Ghost of the mountains. Uses its enormous fluffy tail as a scarf.",
            listOf("snow leopard")),
        DexEntry("cougar", 27, "Cougar", Habitat.WILD, 0xFFC49A6C,
            "Also puma, mountain lion, panther... holds the record for the most names.",
            listOf("cougar")),
        DexEntry("lynx", 28, "Lynx", Habitat.WILD, 0xFFB59D80,
            "Snowshoe paws, tufted ears and a judgmental beard.",
            listOf("lynx")),
        DexEntry("bobcat", 29, "Bobcat", Habitat.WILD, 0xFFA88762,
            "The lynx's smaller cousin with a stubby 'bobbed' tail."),
        DexEntry("caracal", 30, "Caracal", Habitat.WILD, 0xFFC98C55,
            "Big Floppa himself. Can leap 3 m straight up to snatch birds mid-air."),
        DexEntry("serval", 31, "Serval", Habitat.WILD, 0xFFE3B067,
            "Longest legs relative to body of any cat. Ears like satellite dishes."),
        DexEntry("ocelot", 32, "Ocelot", Habitat.WILD, 0xFFD9A15C,
            "Painted-looking jungle cat. Salvador Dalí once took one to restaurants."),
        DexEntry("sand_cat", 33, "Sand Cat", Habitat.WILD, 0xFFE6C68E,
            "Desert kitten forever. Furry paw-pads let it walk on scorching sand."),
        DexEntry("pallas_cat", 34, "Pallas's Cat", Habitat.WILD, 0xFF9C8E80,
            "The manul: maximum fluff, maximum grump. Has the face of a disappointed grandpa."),
        // ---- Mystery ----
        DexEntry(MYSTERY_ID, 35, "Mystery Cat", Habitat.MYSTERY, 0xFFB57BFF,
            "Unidentified feline object. Could be anything. Could be a loaf."),
    )

    private val byId: Map<String, DexEntry> = entries.associateBy { it.id }
    val mystery: DexEntry = byId.getValue(MYSTERY_ID)

    fun get(id: String?): DexEntry = byId[id] ?: mystery
    fun contains(id: String): Boolean = byId.containsKey(id)

    /** label (lowercase) -> entry id */
    val labelIndex: Map<String, String> =
        entries.flatMap { e -> e.modelLabels.map { it to e.id } }.toMap()
}
