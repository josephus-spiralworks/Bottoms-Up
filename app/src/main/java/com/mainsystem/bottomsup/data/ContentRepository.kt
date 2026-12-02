package com.mainsystem.bottomsup.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Holds every card the app can deal. Content for each mode comes from either the copy bundled
 * in assets/content/<mode>.json or a newer copy downloaded from Remote Config and cached in
 * filesDir/content/<mode>.json, whichever has the higher version. Everything works offline.
 */
class ContentRepository(private val context: Context) {

    private val _content = MutableStateFlow<Map<GameMode, ModeContent>>(emptyMap())
    val content: StateFlow<Map<GameMode, ModeContent>> = _content

    private val cacheDir get() = File(context.filesDir, "content")

    fun load() {
        val result = mutableMapOf<GameMode, ModeContent>()
        for (mode in GameMode.playable) {
            val bundled = readAsset(mode)
            val cached = readCache(mode)
            val best = listOfNotNull(bundled, cached).maxByOrNull { it.version }
            result[mode] = best ?: ModeContent(mode, 0, emptyList())
        }
        _content.value = result
    }

    fun versionOf(mode: GameMode): Int = _content.value[mode]?.version ?: 0

    /**
     * Validates a JSON payload from Remote Config and, if it is newer than what we have, stores it
     * for offline use. Returns true if the content was replaced.
     */
    fun offerUpdate(mode: GameMode, json: String): Boolean {
        val parsed = try {
            ContentParser.parse(mode, json)
        } catch (e: Exception) {
            Log.w(TAG, "Ignoring invalid remote content for ${mode.id}", e)
            return false
        }
        if (parsed.cards.size < MIN_CARDS || parsed.version <= versionOf(mode)) return false
        cacheDir.mkdirs()
        File(cacheDir, "${mode.id}.json").writeText(json)
        _content.value = _content.value + (mode to parsed)
        Log.i(TAG, "Updated ${mode.id} to v${parsed.version} (${parsed.cards.size} cards)")
        return true
    }

    private fun readAsset(mode: GameMode): ModeContent? = try {
        context.assets.open("content/${mode.id}.json").bufferedReader().use {
            ContentParser.parse(mode, it.readText())
        }
    } catch (e: Exception) {
        Log.w(TAG, "No bundled content for ${mode.id}", e)
        null
    }

    private fun readCache(mode: GameMode): ModeContent? {
        val file = File(cacheDir, "${mode.id}.json")
        if (!file.exists()) return null
        return try {
            ContentParser.parse(mode, file.readText())
        } catch (e: Exception) {
            Log.w(TAG, "Corrupt cached content for ${mode.id}, deleting", e)
            file.delete()
            null
        }
    }

    companion object {
        private const val TAG = "ContentRepository"
        private const val MIN_CARDS = 10
    }
}

object ContentParser {
    fun parse(mode: GameMode, json: String): ModeContent {
        val root = JSONObject(json)
        val version = root.optInt("version", 1)
        val array = root.getJSONArray("cards")
        val cards = ArrayList<Card>(array.length())
        for (i in 0 until array.length()) {
            parseCard(mode, array.getJSONObject(i), i)?.let(cards::add)
        }
        return ModeContent(mode, version, cards)
    }

    private fun parseCard(mode: GameMode, o: JSONObject, index: Int): Card? {
        val text = o.optString("text").trim()
        if (text.isEmpty()) return null
        val categories = o.optJSONArray("cat").strings().mapNotNull(Category::fromId).toSet()
            .ifEmpty { setOf(Category.FRIENDS) }
        val level = o.optInt("lvl", 1).coerceIn(1, 3)
        val type = o.optString("type").takeIf { it.isNotBlank() }
        val options = o.optJSONArray("options").strings()
        val answer = o.optInt("answer", -1)
        when (mode) {
            GameMode.TRUTH_OR_DARE -> if (type != "truth" && type != "dare") return null
            GameMode.TRIVIA -> if (options.size < 2 || answer !in options.indices) return null
            GameMode.SPIN_THE_BOTTLE -> if (!text.contains("{target}")) return null
            else -> Unit
        }
        return Card(
            id = o.optString("id").ifBlank { "${mode.id}_$index" },
            mode = mode,
            type = type,
            text = text,
            categories = categories,
            level = level,
            sips = o.optInt("sips", level).coerceIn(1, 10),
            options = options,
            answer = answer,
            topic = o.optString("topic").takeIf { it.isNotBlank() },
            forbidden = o.optJSONArray("forbidden").strings(),
        )
    }

    private fun JSONArray?.strings(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    }
}
