package com.mainsystem.bottomsup.game

import com.mainsystem.bottomsup.data.Card
import com.mainsystem.bottomsup.data.DrinkType
import com.mainsystem.bottomsup.data.GameMode
import com.mainsystem.bottomsup.data.GameSettings
import com.mainsystem.bottomsup.data.Player
import kotlin.random.Random

data class PlayerStats(
    val completed: Int = 0,
    val passes: Int = 0,
    val fails: Int = 0,
    val sips: Int = 0,
) {
    operator fun plus(o: PlayerStats) =
        PlayerStats(completed + o.completed, passes + o.passes, fails + o.fails, sips + o.sips)
}

enum class Phase {
    /** Truth or Dare: the player picks which one. */
    CHOOSE,
    /** Spin the Bottle: waiting for the spin button. */
    SPIN_READY,
    /** Spin the Bottle: the bottle is spinning toward [Turn.targetId]. */
    SPINNING,
    /** Forbidden Words: card is covered until the describer takes the phone. */
    HIDDEN,
    /** The challenge is showing; waiting for Done / Pass. */
    CARD,
    /** Trivia: an answer was picked and revealed. */
    RESULT,
}

data class Turn(
    val playerId: Int,
    val mode: GameMode,
    val phase: Phase,
    val card: Card? = null,
    val text: String = "",
    val targetId: Int? = null,
    /** How many times in a row this player passed before this turn. > 0 means a harder "payback" card. */
    val payback: Int = 0,
    /** Display order of trivia options (indices into card.options). */
    val optionOrder: List<Int> = emptyList(),
    val chosenOption: Int? = null,
    /** Never Have I Ever / Most Likely: players marked as drinking this round. */
    val drinkers: Set<Int> = emptySet(),
    val drink: DrinkType = DrinkType.BEER,
) {
    /** Amount, in the drink's unit, for failing / losing this card. Payback cards cost one extra sip per pass streak. */
    val sips: Int get() = drink.convert((card?.sips ?: 1) + payback)
    /** What the payback adds on top of the card's normal amount, in the drink's unit. Can be 0 for shots after rounding. */
    val paybackExtra: Int get() = if (payback <= 0) 0 else sips - drink.convert(card?.sips ?: 1)
    /** Passing always costs double (capped for strong drinks). */
    val passPenalty: Int get() = (sips * 2).coerceAtMost(drink.maxUnits).coerceAtLeast(sips)
    val answeredCorrectly: Boolean get() = card != null && chosenOption == card.answer
}

/** What just happened, for the undo snackbar. */
data class GameEvent(val message: String, val id: Long)

data class GameState(
    val players: List<Player>,
    /** Player ids in their fixed turn order, shuffled once at the start of the game. */
    val order: List<Int>,
    val settings: GameSettings,
    val turnIndex: Int,
    val stats: Map<Int, PlayerStats>,
    /** Player id -> pass streak (drives harder cards next time). */
    val payback: Map<Int, Int>,
    val turn: Turn,
    val lastEvent: GameEvent? = null,
) {
    val round: Int get() = turnIndex / order.size + 1
    fun player(id: Int): Player = players.first { it.id == id }
    val currentPlayer: Player get() = player(order[turnIndex % order.size])
    val nextPlayer: Player get() = player(order[(turnIndex + 1) % order.size])
    fun statsOf(id: Int) = stats[id] ?: PlayerStats()
}

/**
 * Pure game rules. Every action takes a state and returns the next one, which makes undo a
 * matter of keeping the previous states around.
 */
class GameEngine(
    private val cardsFor: (GameMode) -> List<Card>,
    private val dealer: CardDealer,
    private val random: Random = Random.Default,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun newGame(players: List<Player>, settings: GameSettings): GameState =
        resume(players, players.map { it.id }.shuffled(random), settings, 0, emptyMap(), emptyMap())

    fun resume(
        players: List<Player>,
        order: List<Int>,
        settings: GameSettings,
        turnIndex: Int,
        stats: Map<Int, PlayerStats>,
        payback: Map<Int, Int>,
    ): GameState {
        val base = GameState(players, order, settings, turnIndex, stats, payback, Turn(order[0], GameMode.TRUTH_OR_DARE, Phase.CARD))
        return base.copy(turn = startTurn(base, turnIndex, previousMode = null))
    }

    private fun startTurn(state: GameState, turnIndex: Int, previousMode: GameMode?): Turn {
        val playerId = state.order[turnIndex % state.order.size]
        val mode = if (state.settings.mode == GameMode.MIX) {
            GameMode.playable.filter { it != previousMode && cardsFor(it).isNotEmpty() }
                .ifEmpty { GameMode.playable }.random(random)
        } else state.settings.mode
        val turn = Turn(playerId = playerId, mode = mode, phase = Phase.CARD, payback = state.payback[playerId] ?: 0, drink = state.settings.drink)
        return when (mode) {
            GameMode.TRUTH_OR_DARE -> turn.copy(phase = Phase.CHOOSE)
            GameMode.SPIN_THE_BOTTLE -> turn.copy(phase = Phase.SPIN_READY)
            GameMode.FORBIDDEN_WORDS -> withCard(state, turn.copy(phase = Phase.HIDDEN), null)
            else -> withCard(state, turn, null)
        }
    }

    private fun withCard(state: GameState, turn: Turn, type: String?): Turn {
        val s = state.settings
        val card = dealer.deal(cardsFor(turn.mode), s.categories, s.intensity, escalated = turn.payback > 0, type = type)
            ?: return turn.copy(card = null, text = "No cards available for this mode. Pick other categories.")
        val others = state.players.filter { it.id != turn.playerId }
        val randomOther = others.randomOrNull(random)
        val text = card.text
            .replace("{player}", state.player(turn.playerId).name)
            .replace("{target}", turn.targetId?.let { state.player(it).name } ?: randomOther?.name ?: "someone")
            .replace("{random}", randomOther?.name ?: "someone")
        val order = if (card.options.isNotEmpty()) card.options.indices.shuffled(random) else emptyList()
        return turn.copy(card = card, text = text, optionOrder = order)
    }

    fun chooseType(state: GameState, type: String): GameState {
        if (state.turn.phase != Phase.CHOOSE) return state
        return state.copy(turn = withCard(state, state.turn.copy(phase = Phase.CARD), type), lastEvent = null)
    }

    fun spin(state: GameState): GameState {
        if (state.turn.phase != Phase.SPIN_READY) return state
        val target = state.players.filter { it.id != state.turn.playerId }.random(random)
        return state.copy(turn = state.turn.copy(phase = Phase.SPINNING, targetId = target.id), lastEvent = null)
    }

    fun spinFinished(state: GameState): GameState {
        if (state.turn.phase != Phase.SPINNING) return state
        return state.copy(turn = withCard(state, state.turn.copy(phase = Phase.CARD), null))
    }

    fun reveal(state: GameState): GameState {
        if (state.turn.phase != Phase.HIDDEN) return state
        return state.copy(turn = state.turn.copy(phase = Phase.CARD), lastEvent = null)
    }

    fun toggleDrinker(state: GameState, playerId: Int): GameState {
        val d = state.turn.drinkers
        return state.copy(turn = state.turn.copy(drinkers = if (playerId in d) d - playerId else d + playerId))
    }

    /** Trivia: lock in an answer. Correct = completed, wrong = drink. */
    fun answer(state: GameState, optionIndex: Int): GameState {
        val turn = state.turn
        if (turn.phase != Phase.CARD || turn.card == null) return state
        val answered = turn.copy(phase = Phase.RESULT, chosenOption = optionIndex)
        val name = state.player(turn.playerId).name
        return if (answered.answeredCorrectly) {
            state.copy(
                turn = answered,
                stats = state.addStats(turn.playerId, PlayerStats(completed = 1)),
                payback = state.payback - turn.playerId,
                lastEvent = event("$name got it right"),
            )
        } else {
            state.copy(
                turn = answered,
                stats = state.addStats(turn.playerId, PlayerStats(fails = 1, sips = turn.sips)),
                payback = state.payback - turn.playerId,
                lastEvent = event("$name was wrong · ${state.settings.drink.amount(turn.sips)}"),
            )
        }
    }

    /** Challenge done. In group modes the marked players drink. */
    fun complete(state: GameState): GameState {
        val turn = state.turn
        if (turn.phase != Phase.CARD) return state
        var stats = state.addStats(turn.playerId, PlayerStats(completed = 1))
        for (id in turn.drinkers) stats = stats.plusStats(id, PlayerStats(sips = turn.sips))
        val name = state.player(turn.playerId).name
        val msg = when {
            turn.drinkers.isNotEmpty() -> "${turn.drinkers.size} drinking · ${state.settings.drink.amount(turn.sips)} each"
            else -> "$name completed it"
        }
        return advance(state.copy(stats = stats, payback = state.payback - turn.playerId), event(msg))
    }

    /** Tried and failed (e.g. said a forbidden word): drink the card's sips, no extra penalty. */
    fun fail(state: GameState): GameState {
        val turn = state.turn
        if (turn.phase != Phase.CARD) return state
        val stats = state.addStats(turn.playerId, PlayerStats(fails = 1, sips = turn.sips))
        val name = state.player(turn.playerId).name
        return advance(state.copy(stats = stats, payback = state.payback - turn.playerId), event("$name failed · ${state.settings.drink.amount(turn.sips)}"))
    }

    /** Chickened out: double sips now, and a harder card next time. */
    fun pass(state: GameState): GameState {
        val turn = state.turn
        if (turn.phase == Phase.RESULT || turn.phase == Phase.SPINNING) return state
        val stats = state.addStats(turn.playerId, PlayerStats(passes = 1, sips = turn.passPenalty))
        val streak = (state.payback[turn.playerId] ?: 0) + 1
        val name = state.player(turn.playerId).name
        return advance(
            state.copy(stats = stats, payback = state.payback + (turn.playerId to streak)),
            event("$name passed · ${state.settings.drink.amount(turn.passPenalty)}"),
        )
    }

    /** After a trivia result. */
    fun next(state: GameState): GameState {
        if (state.turn.phase != Phase.RESULT) return state
        return advance(state, null)
    }

    private fun advance(state: GameState, event: GameEvent?): GameState {
        val nextIndex = state.turnIndex + 1
        val moved = state.copy(turnIndex = nextIndex)
        return moved.copy(turn = startTurn(moved, nextIndex, state.turn.mode), lastEvent = event)
    }

    private fun event(message: String) = GameEvent(message, clock())

    private fun GameState.addStats(id: Int, delta: PlayerStats) = stats.plusStats(id, delta)
    private fun Map<Int, PlayerStats>.plusStats(id: Int, delta: PlayerStats) =
        this + (id to ((this[id] ?: PlayerStats()) + delta))

}
