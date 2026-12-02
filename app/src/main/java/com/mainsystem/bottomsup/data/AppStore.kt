package com.mainsystem.bottomsup.data

import android.content.Context
import androidx.core.content.edit
import com.mainsystem.bottomsup.game.PlayerStats
import com.mainsystem.bottomsup.game.SeenStore
import org.json.JSONArray
import org.json.JSONObject

/** [stats].sips counts sips of any drink; shots are kept apart so the totals stay meaningful. */
data class LifetimeStats(val name: String, val games: Int, val stats: PlayerStats, val shots: Int = 0)

/** A game in progress, saved after every action so it survives the app being killed. */
data class SavedGame(
    val players: List<Player>,
    val order: List<Int>,
    val settings: GameSettings,
    val turnIndex: Int,
    val stats: Map<Int, PlayerStats>,
    val payback: Map<Int, Int>,
)

/** Small key-value persistence for setup, stats and the seen-card history. */
class AppStore(context: Context) : SeenStore {
    private val prefs = context.getSharedPreferences("bottoms_up", Context.MODE_PRIVATE)
    private val seenPrefs = context.getSharedPreferences("bottoms_up_seen", Context.MODE_PRIVATE)

    // --- Age gate ---
    var ageConfirmed: Boolean
        get() = prefs.getBoolean("age_ok", false)
        set(value) = prefs.edit { putBoolean("age_ok", value) }

    // --- Last setup ---
    var lastPlayerNames: List<String>
        get() = prefs.getString("players", null)?.let { s ->
            val a = JSONArray(s); (0 until a.length()).map { a.getString(it) }
        } ?: emptyList()
        set(value) = prefs.edit { putString("players", JSONArray(value).toString()) }

    var lastSettings: GameSettings
        get() = GameSettings(
            mode = GameMode.fromId(prefs.getString("mode", "") ?: "") ?: GameMode.TRUTH_OR_DARE,
            categories = (prefs.getStringSet("cats", null) ?: setOf(Category.FRIENDS.id))
                .mapNotNull(Category::fromId).toSet().ifEmpty { setOf(Category.FRIENDS) },
            intensity = Intensity.fromLevel(prefs.getInt("intensity", 2)),
            drink = DrinkType.fromId(prefs.getString("drink", null)),
        )
        set(value) = prefs.edit {
            putString("mode", value.mode.id)
            putStringSet("cats", value.categories.map { it.id }.toSet())
            putInt("intensity", value.intensity.level)
            putString("drink", value.drink.id)
        }

    // --- Seen cards (SeenStore). One key per card id keeps writes cheap. ---
    override fun isSeen(id: String) = seenPrefs.contains(id)
    override fun markSeen(id: String) = seenPrefs.edit { putBoolean(id, true) }
    override fun forget(ids: Collection<String>) = seenPrefs.edit { ids.forEach { remove(it) } }

    // --- Lifetime stats, keyed by lower-cased player name ---
    fun lifetimeStats(): List<LifetimeStats> {
        val root = JSONObject(prefs.getString("lifetime", "{}") ?: "{}")
        return root.keys().asSequence().map { key ->
            val o = root.getJSONObject(key)
            LifetimeStats(o.getString("name"), o.optInt("games"), o.toStats(), o.optInt("shots"))
        }.sortedByDescending { it.stats.sips + it.shots * 3 }.toList()
    }

    fun commitGame(game: SavedGame) {
        val root = JSONObject(prefs.getString("lifetime", "{}") ?: "{}")
        for (p in game.players) {
            val key = p.name.trim().lowercase()
            val old = root.optJSONObject(key)
            val prev = old?.toStats() ?: PlayerStats()
            val played = game.stats[p.id] ?: PlayerStats()
            val shots = old?.optInt("shots") ?: 0
            val now = if (game.settings.drink.isShots) prev + played.copy(sips = 0) else prev + played
            val newShots = if (game.settings.drink.isShots) shots + played.sips else shots
            root.put(key, now.toJson().put("name", p.name.trim()).put("games", (old?.optInt("games") ?: 0) + 1).put("shots", newShots))
        }
        prefs.edit { putString("lifetime", root.toString()) }
    }

    fun clearLifetimeStats() = prefs.edit { remove("lifetime") }

    // --- Active game ---
    var savedGame: SavedGame?
        get() = prefs.getString("active_game", null)?.let { runCatching { parseGame(JSONObject(it)) }.getOrNull() }
        set(value) = prefs.edit {
            if (value == null) remove("active_game") else putString("active_game", gameToJson(value).toString())
        }

    private fun gameToJson(g: SavedGame) = JSONObject().apply {
        put("players", JSONArray(g.players.map { JSONObject().put("id", it.id).put("name", it.name).put("color", it.colorIndex) }))
        put("order", JSONArray(g.order))
        put("mode", g.settings.mode.id)
        put("cats", JSONArray(g.settings.categories.map { it.id }))
        put("intensity", g.settings.intensity.level)
        put("drink", g.settings.drink.id)
        put("turn", g.turnIndex)
        put("stats", JSONObject().apply { g.stats.forEach { (id, s) -> put(id.toString(), s.toJson()) } })
        put("payback", JSONObject().apply { g.payback.forEach { (id, n) -> put(id.toString(), n) } })
    }

    private fun parseGame(o: JSONObject): SavedGame {
        val players = o.getJSONArray("players").let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { Player(it.getInt("id"), it.getString("name"), it.getInt("color")) }
        }
        val order = o.getJSONArray("order").let { a -> (0 until a.length()).map { a.getInt(it) } }
        val cats = o.getJSONArray("cats").let { a -> (0 until a.length()).mapNotNull { Category.fromId(a.getString(it)) } }.toSet()
        val stats = o.getJSONObject("stats").let { s -> s.keys().asSequence().associate { it.toInt() to s.getJSONObject(it).toStats() } }
        val payback = o.getJSONObject("payback").let { s -> s.keys().asSequence().associate { it.toInt() to s.getInt(it) } }
        return SavedGame(
            players, order,
            GameSettings(GameMode.fromId(o.getString("mode")) ?: GameMode.TRUTH_OR_DARE, cats, Intensity.fromLevel(o.getInt("intensity")), DrinkType.fromId(o.optString("drink"))),
            o.getInt("turn"), stats, payback,
        )
    }

    private fun PlayerStats.toJson() = JSONObject().put("completed", completed).put("passes", passes).put("fails", fails).put("sips", sips)
    private fun JSONObject.toStats() = PlayerStats(optInt("completed"), optInt("passes"), optInt("fails"), optInt("sips"))
}
