package com.mainsystem.bottomsup.data

enum class GameMode(
    val id: String,
    val title: String,
    val emoji: String,
    val tagline: String,
    /** Two ARGB colors for the tile gradient. */
    val gradient: Pair<Long, Long>,
    /** False for the "Mix" pseudo-mode which has no cards of its own. */
    val hasContent: Boolean = true,
) {
    TRUTH_OR_DARE("truth_or_dare", "Truth or Dare", "😈", "Spill a secret or do the dare", 0xFFFF5F8F to 0xFFFF9466),
    NEVER_HAVE_I_EVER("never_have_i_ever", "Never Have I Ever", "🙊", "Guilty? Take a sip", 0xFFB45CF0 to 0xFFF0508C),
    MOST_LIKELY("most_likely", "Who's Most Likely To", "👉", "Point, judge, drink", 0xFFFFB238 to 0xFFFF6A3D),
    TRIVIA("trivia", "Trivia Battle", "🧠", "Wrong answer? Drink up", 0xFF4FA3FF to 0xFF6B6BFF),
    SPIN_THE_BOTTLE("spin_the_bottle", "Spin the Bottle", "🍾", "The bottle picks your partner", 0xFF2ED3A6 to 0xFF2B9BD8),
    FORBIDDEN_WORDS("forbidden_words", "Forbidden Words", "🤐", "Describe it without the obvious", 0xFFFF7A59 to 0xFFE03E6B),
    MIX("mix", "Mix It Up", "🎲", "A different game every turn", 0xFF5B5F97 to 0xFF9B5DE5, hasContent = false);

    companion object {
        val playable = entries.filter { it.hasContent }
        fun fromId(id: String) = entries.firstOrNull { it.id == id }
    }
}

enum class Category(val id: String, val label: String, val emoji: String) {
    FRIENDS("friends", "Friends", "🍻"),
    COUPLES("couples", "Couples", "💞"),
    COWORKERS("coworkers", "Coworkers", "💼"),
    STRANGERS("strangers", "New Crowd", "👋"),
    NSFW("nsfw", "NSFW 18+", "🔞");

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id }
    }
}

enum class Intensity(val level: Int, val label: String, val emoji: String, val blurb: String) {
    MILD(1, "Mild", "🍹", "Easy going"),
    SPICY(2, "Spicy", "🌶️", "Things get personal"),
    CHAOTIC(3, "Chaotic", "🔥", "No mercy");

    companion object {
        fun fromLevel(level: Int) = entries.firstOrNull { it.level == level } ?: MILD
    }
}

data class Card(
    val id: String,
    val mode: GameMode,
    /** "truth" / "dare" for Truth or Dare, null otherwise. */
    val type: String?,
    val text: String,
    val categories: Set<Category>,
    val level: Int,
    val sips: Int,
    val options: List<String> = emptyList(),
    val answer: Int = -1,
    val topic: String? = null,
    val forbidden: List<String> = emptyList(),
) {
    fun matches(selected: Set<Category>): Boolean {
        if (Category.NSFW in categories && Category.NSFW !in selected) return false
        return categories.any { it in selected }
    }
}

data class ModeContent(val mode: GameMode, val version: Int, val cards: List<Card>)

data class Player(val id: Int, val name: String, val colorIndex: Int)

/**
 * What the group is drinking. Cards are written in "sips"; each drink converts that into its own
 * unit. Shots are much stronger than sips, so 3 sips' worth rounds up to 1 shot instead of 1:1.
 */
enum class DrinkType(
    val id: String,
    val label: String,
    val emoji: String,
    private val singular: String,
    private val plural: String,
    private val sipsPerUnit: Int = 1,
    /** Upper bound for a single penalty, so a pass streak can never demand a dangerous amount. */
    val maxUnits: Int = 20,
) {
    BEER("beer", "Beer", "🍺", "sip", "sips"),
    WINE("wine", "Wine", "🍷", "sip", "sips"),
    SHOTS("shots", "Shots", "🥃", "shot", "shots", sipsPerUnit = 3, maxUnits = 3),
    COCKTAILS("cocktails", "Cocktails", "🍹", "sip", "sips"),
    MIXED("mixed", "Mixed", "🍻", "sip", "sips"),
    SOBER("sober", "Non-alcoholic", "🧃", "sip", "sips");

    val isShots get() = this == SHOTS

    /** Converts a card's sip value to this drink's unit (never less than 1). */
    fun convert(sips: Int): Int = if (sips <= 0) 0 else ((sips + sipsPerUnit - 1) / sipsPerUnit).coerceAtMost(maxUnits)

    /** "1 shot", "4 sips"… */
    fun amount(units: Int) = "$units ${if (units == 1) singular else plural}"

    val unitLabel: String get() = plural

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: BEER
    }
}

data class GameSettings(
    val mode: GameMode,
    val categories: Set<Category>,
    val intensity: Intensity,
    val drink: DrinkType = DrinkType.BEER,
)
