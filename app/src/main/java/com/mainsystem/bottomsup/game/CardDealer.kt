package com.mainsystem.bottomsup.game

import com.mainsystem.bottomsup.data.Card
import com.mainsystem.bottomsup.data.Category
import com.mainsystem.bottomsup.data.Intensity
import kotlin.math.abs
import kotlin.random.Random

/** Remembers which cards were already played (persisted across games so a group sees new cards). */
interface SeenStore {
    fun isSeen(id: String): Boolean
    fun markSeen(id: String)
    fun forget(ids: Collection<String>)
}

class InMemorySeenStore : SeenStore {
    private val seen = HashSet<String>()
    override fun isSeen(id: String) = id in seen
    override fun markSeen(id: String) { seen += id }
    override fun forget(ids: Collection<String>) { seen -= ids.toSet() }
}

/**
 * Picks cards matching the chosen categories and intensity, preferring cards this device has
 * never shown. Only when every eligible card has been played does it start recycling them.
 */
class CardDealer(private val seen: SeenStore, private val random: Random = Random.Default) {

    fun deal(
        cards: List<Card>,
        categories: Set<Category>,
        intensity: Intensity,
        escalated: Boolean = false,
        type: String? = null,
    ): Card? {
        val ofType = if (type == null) cards else cards.filter { it.type == type }
        var pool = ofType.filter { it.matches(categories) }
        if (pool.isEmpty()) {
            // Nothing written for this exact category mix: fall back to any card that respects the NSFW switch.
            val nsfwOk = Category.NSFW in categories
            pool = ofType.filter { nsfwOk || Category.NSFW !in it.categories }
        }
        if (pool.isEmpty()) return null

        val target: Int
        val maxLevel: Int
        if (escalated) {
            target = (intensity.level + 1).coerceAtMost(3)
            maxLevel = target
        } else {
            target = pickLevel(intensity)
            maxLevel = intensity.level
        }
        // Prefer the target level, then the closest levels (lower before higher).
        val levels = (1..maxLevel).sortedBy { abs(it - target) * 2 + if (it > target) 1 else 0 }

        for (level in levels) {
            val fresh = pool.filter { it.level == level && !seen.isSeen(it.id) }
            if (fresh.isNotEmpty()) return fresh.random(random).also { seen.markSeen(it.id) }
        }
        // Everything eligible was already played: start the cycle over.
        val eligible = pool.filter { it.level <= maxLevel }.ifEmpty { pool }
        seen.forget(eligible.map { it.id })
        val atTarget = eligible.filter { it.level == target }.ifEmpty { eligible }
        return atTarget.random(random).also { seen.markSeen(it.id) }
    }

    /** Mild stays mild; spicy and chaotic lean hard toward their own level with some breathers. */
    fun pickLevel(intensity: Intensity): Int {
        val roll = random.nextInt(100)
        return when (intensity) {
            Intensity.MILD -> 1
            Intensity.SPICY -> if (roll < 70) 2 else 1
            Intensity.CHAOTIC -> when {
                roll < 60 -> 3
                roll < 90 -> 2
                else -> 1
            }
        }
    }
}
