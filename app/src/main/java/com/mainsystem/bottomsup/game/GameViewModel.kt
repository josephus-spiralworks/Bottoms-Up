package com.mainsystem.bottomsup.game

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.mainsystem.bottomsup.BottomsUpApp
import com.mainsystem.bottomsup.data.Category
import com.mainsystem.bottomsup.data.DrinkType
import com.mainsystem.bottomsup.data.GameMode
import com.mainsystem.bottomsup.data.GameSettings
import com.mainsystem.bottomsup.data.Intensity
import com.mainsystem.bottomsup.data.LifetimeStats
import com.mainsystem.bottomsup.data.Player
import com.mainsystem.bottomsup.data.SavedGame
import com.mainsystem.bottomsup.data.ModeContent
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class Screen { PLAYERS, MODES, GAME, SUMMARY }

/** Spectator sharing: online through Firebase when possible, otherwise the phone serves the page on local Wi-Fi. */
sealed interface ShareState {
    data object Off : ShareState
    data object Connecting : ShareState
    data class Online(val url: String) : ShareState
    data class Local(val url: String, val onlineFailed: Boolean) : ShareState
    data object Unavailable : ShareState
}

/** Ring colors for players, in the order they're handed out. */
val PlayerPalette = listOf(
    0xFFE84545, 0xFF22C8FF, 0xFFE8CF3A, 0xFF5B5BE8, 0xFF4BE05A, 0xFFFF8A3D,
    0xFFE85BC8, 0xFF2ED3A6, 0xFFB07CFF, 0xFFFF5F8F, 0xFF9BE15D, 0xFF4FA3FF,
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val bu = app as BottomsUpApp
    private val store = bu.store
    private val repo = bu.content
    private val engine = GameEngine({ repo.content.value[it]?.cards ?: emptyList() }, CardDealer(store))
    private val history = ArrayDeque<GameState>()

    var screen by mutableStateOf(Screen.PLAYERS)
        private set
    var ageConfirmed by mutableStateOf(store.ageConfirmed)
        private set

    // ---- Setup ----
    val names = mutableStateListOf<String>().apply {
        addAll(store.lastPlayerNames.ifEmpty { listOf("", "", "") })
    }
    var settings by mutableStateOf(store.lastSettings)
        private set
    var savedGame by mutableStateOf(store.savedGame)
        private set
    var lifetime by mutableStateOf(store.lifetimeStats())
        private set

    /** All loaded content; updates live when Remote Config delivers a newer pack. */
    val content: StateFlow<Map<GameMode, ModeContent>> = repo.content

    /** Number of cards a mode can deal with the current category / intensity filter. */
    fun cardCount(all: Map<GameMode, ModeContent>, mode: GameMode): Int {
        if (mode == GameMode.MIX) return GameMode.playable.sumOf { cardCount(all, it) }
        return all[mode]?.cards?.count { it.matches(settings.categories) && it.level <= settings.intensity.level } ?: 0
    }

    // ---- Game ----
    var game by mutableStateOf<GameState?>(null)
        private set
    var undoAvailable by mutableStateOf(false)
        private set
    var share by mutableStateOf<ShareState>(ShareState.Off)
        private set

    fun confirmAge() {
        store.ageConfirmed = true
        ageConfirmed = true
    }

    // ---- Players screen ----
    fun setPlayerCount(count: Int) {
        val n = count.coerceIn(MIN_PLAYERS, MAX_PLAYERS)
        while (names.size < n) names.add("")
        while (names.size > n) names.removeAt(names.lastIndex)
    }

    fun setName(index: Int, name: String) {
        if (index in names.indices) names[index] = name.take(20)
    }

    fun removePlayer(index: Int) {
        if (names.size > MIN_PLAYERS && index in names.indices) names.removeAt(index)
    }

    fun toModes() {
        // Fill blanks and make names unique so stats don't get mixed up.
        val used = mutableSetOf<String>()
        names.forEachIndexed { i, raw ->
            var name = raw.trim().ifEmpty { "Player ${i + 1}" }
            val base = name
            var k = 2
            while (!used.add(name.lowercase())) name = "$base ${k++}"
            names[i] = name
        }
        store.lastPlayerNames = names.toList()
        screen = Screen.MODES
    }

    // ---- Mode screen ----
    fun selectMode(mode: GameMode) { updateSettings(settings.copy(mode = mode)) }

    fun toggleCategory(category: Category) {
        val cats = settings.categories
        val next = if (category in cats) cats - category else cats + category
        if (next.isNotEmpty()) updateSettings(settings.copy(categories = next))
    }

    fun setIntensity(intensity: Intensity) { updateSettings(settings.copy(intensity = intensity)) }

    fun setDrink(drink: DrinkType) { updateSettings(settings.copy(drink = drink)) }

    private fun updateSettings(s: GameSettings) {
        settings = s
        store.lastSettings = s
    }

    fun back() {
        when (screen) {
            Screen.MODES -> screen = Screen.PLAYERS
            Screen.SUMMARY -> finishSummary()
            else -> Unit
        }
    }

    fun startGame() {
        // An unfinished game being replaced still counts toward lifetime stats.
        savedGame?.let { store.commitGame(it) }
        val players = names.mapIndexed { i, n -> Player(i, n, i % PlayerPalette.size) }
        history.clear()
        applyGame(engine.newGame(players, settings))
        screen = Screen.GAME
    }

    fun resumeGame() {
        val s = savedGame ?: return
        history.clear()
        applyGame(engine.resume(s.players, s.order, s.settings, s.turnIndex, s.stats, s.payback))
        screen = Screen.GAME
    }

    // ---- In-game actions ----
    fun chooseType(type: String) = act(record = false) { engine.chooseType(it, type) }
    fun spin() = act(record = false) { engine.spin(it) }
    fun spinFinished() = act(record = false) { engine.spinFinished(it) }
    fun reveal() = act(record = false) { engine.reveal(it) }
    fun toggleDrinker(id: Int) = act(record = false) { engine.toggleDrinker(it, id) }
    fun answer(option: Int) = act { engine.answer(it, option) }
    fun complete() = act { engine.complete(it) }
    fun fail() = act { engine.fail(it) }
    fun pass() = act { engine.pass(it) }
    fun next() = act { engine.next(it) }

    fun undo() {
        val prev = history.removeLastOrNull() ?: return
        applyGame(prev.copy(lastEvent = null))
    }

    private fun act(record: Boolean = true, f: (GameState) -> GameState) {
        val current = game ?: return
        val next = f(current)
        if (next === current) return
        if (record) {
            history.addLast(current)
            while (history.size > MAX_UNDO) history.removeFirst()
        }
        applyGame(next)
    }

    private fun applyGame(state: GameState?) {
        game = state
        undoAvailable = history.isNotEmpty()
        if (state != null) {
            val saved = state.toSaved()
            store.savedGame = saved
            savedGame = saved
        }
        publish(spectatorJson(state))
    }

    fun endGame() {
        val g = game ?: return
        store.commitGame(g.toSaved())
        store.savedGame = null
        savedGame = null
        lifetime = store.lifetimeStats()
        history.clear()
        undoAvailable = false
        publish(spectatorJson(null))
        screen = Screen.SUMMARY
    }

    fun playAgain() = startGame()

    fun finishSummary() {
        game = null
        stopSpectating()
        screen = Screen.PLAYERS
    }

    fun clearLifetime() {
        store.clearLifetimeStats()
        lifetime = emptyList()
    }

    fun refreshLifetime() { lifetime = store.lifetimeStats() }

    // ---- Spectators ----
    /** Opens sharing, online first. Keeps an already-open share as it is. */
    fun startSpectating() {
        when (share) {
            is ShareState.Online, is ShareState.Local, ShareState.Connecting -> return
            else -> Unit
        }
        if (!bu.room.isConfigured) { startLocal(onlineFailed = false); return }
        share = ShareState.Connecting
        bu.room.start(spectatorJson(game)) { url ->
            if (share != ShareState.Connecting) return@start // stopped or switched meanwhile
            if (url != null) share = ShareState.Online(url) else startLocal(onlineFailed = true)
        }
    }

    /** Switches to the phone's own Wi-Fi server (no internet needed, same network only). */
    fun useLocalSharing() {
        bu.room.stop()
        startLocal(onlineFailed = false)
    }

    /** Back to online sharing after choosing local, or after online failed. */
    fun retryOnlineSharing() {
        bu.spectator.stop()
        share = ShareState.Off
        startSpectating()
    }

    private fun startLocal(onlineFailed: Boolean) {
        val url = bu.spectator.start()
        bu.spectator.stateJson = spectatorJson(game)
        share = if (url != null) ShareState.Local(url, onlineFailed) else ShareState.Unavailable
    }

    fun stopSpectating() {
        bu.room.stop()
        bu.spectator.stop()
        share = ShareState.Off
    }

    private fun publish(json: String) {
        bu.spectator.stateJson = json
        bu.room.push(json)
    }

    override fun onCleared() {
        stopSpectating()
    }

    private fun GameState.toSaved() = SavedGame(players, order, settings, turnIndex, stats, payback)

    private fun spectatorJson(s: GameState?): String {
        if (s == null) return JSONObject().put("active", false).toString()
        val t = s.turn
        val player = s.player(t.playerId)
        val card = t.card
        val label: String
        val text: String
        when {
            t.phase == Phase.CHOOSE -> { label = "TRUTH OR DARE?"; text = "${player.name} is choosing…" }
            t.phase == Phase.SPIN_READY || t.phase == Phase.SPINNING -> { label = "SPIN THE BOTTLE"; text = "The bottle is spinning…" }
            t.mode == GameMode.FORBIDDEN_WORDS -> {
                // Never leak the secret word to the people guessing it.
                label = "FORBIDDEN WORDS"
                text = if (t.phase == Phase.HIDDEN) "Hand the phone to ${player.name}." else "🤫 ${player.name} is describing a secret word. Guess it!"
            }
            else -> { label = cardLabel(t); text = cardHeadline(t) }
        }
        val options = if (t.mode == GameMode.TRIVIA && card != null && t.phase >= Phase.CARD) t.optionOrder.map { card.options[it] } else emptyList()
        val o = JSONObject()
            .put("active", true)
            .put("mode", t.mode.title)
            .put("emoji", t.mode.emoji)
            .put("gradient", JSONArray(listOf(hex(t.mode.gradient.first), hex(t.mode.gradient.second))))
            .put("player", player.name)
            .put("playerColor", hex(PlayerPalette[player.colorIndex % PlayerPalette.size]))
            .put("round", s.round)
            .put("next", s.nextPlayer.name)
            .put("label", label)
            .put("text", text)
            .put("payback", t.payback > 0)
            .put("event", s.lastEvent?.message ?: "")
            .put("options", JSONArray(options))
        val drink = s.settings.drink
        o.put("drinkEmoji", drink.emoji).put("unit", drink.unitLabel)
        if (card != null && t.phase >= Phase.CARD) o.put("amount", drink.amount(t.sips)).put("passAmount", drink.amount(t.passPenalty))
        if (t.phase == Phase.RESULT && card != null) {
            o.put("correct", t.optionOrder.indexOf(card.answer))
            t.chosenOption?.let { o.put("chosen", t.optionOrder.indexOf(it)) }
        }
        o.put("players", JSONArray(s.order.map { id ->
            val p = s.player(id)
            val st = s.statsOf(id)
            JSONObject().put("name", p.name).put("color", hex(PlayerPalette[p.colorIndex % PlayerPalette.size]))
                .put("sips", st.sips).put("completed", st.completed).put("passes", st.passes)
        }))
        return o.toString()
    }

    private fun hex(argb: Long) = "#%06X".format(argb and 0xFFFFFF)

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 16
        private const val MAX_UNDO = 30

        fun cardLabel(t: Turn): String = when (t.mode) {
            GameMode.TRUTH_OR_DARE -> if (t.card?.type == "dare") "DARE" else "TRUTH"
            GameMode.NEVER_HAVE_I_EVER -> "NEVER HAVE I EVER"
            GameMode.MOST_LIKELY -> "WHO'S MOST LIKELY TO"
            GameMode.TRIVIA -> "TRIVIA" + (t.card?.topic?.let { " · ${it.uppercase()}" } ?: "")
            GameMode.SPIN_THE_BOTTLE -> "SPIN THE BOTTLE"
            GameMode.FORBIDDEN_WORDS -> "FORBIDDEN WORDS"
            GameMode.MIX -> ""
        }

        /** Card text as it should read on screen. */
        fun cardHeadline(t: Turn): String = when (t.mode) {
            GameMode.NEVER_HAVE_I_EVER -> "…" + t.text.trimEnd('.') + "."
            GameMode.MOST_LIKELY -> "…" + t.text.trimEnd('?', '.') + "?"
            else -> t.text
        }
    }
}
