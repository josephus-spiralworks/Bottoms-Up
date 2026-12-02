package com.mainsystem.bottomsup

import com.mainsystem.bottomsup.data.Card
import com.mainsystem.bottomsup.data.Category
import com.mainsystem.bottomsup.data.GameMode
import com.mainsystem.bottomsup.data.GameSettings
import com.mainsystem.bottomsup.data.Intensity
import com.mainsystem.bottomsup.data.Player
import com.mainsystem.bottomsup.game.CardDealer
import com.mainsystem.bottomsup.game.GameEngine
import com.mainsystem.bottomsup.game.InMemorySeenStore
import com.mainsystem.bottomsup.game.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {
    private val friends = setOf(Category.FRIENDS)

    private fun cards(mode: GameMode, n: Int, level: Int = 1, cats: Set<Category> = friends, type: String? = null) =
        (0 until n).map { Card("${mode.id}_${type}_${level}_${cats.first().id}_$it", mode, type, "{player} card $it with {target}", cats, level, level) }

    private val players = listOf(Player(0, "Olivia", 0), Player(1, "James", 1), Player(2, "Mia", 2))

    private val content = mapOf(
        GameMode.TRUTH_OR_DARE to cards(GameMode.TRUTH_OR_DARE, 5, type = "truth") + cards(GameMode.TRUTH_OR_DARE, 5, type = "dare") +
            cards(GameMode.TRUTH_OR_DARE, 5, level = 2, type = "dare"),
        GameMode.NEVER_HAVE_I_EVER to cards(GameMode.NEVER_HAVE_I_EVER, 5),
        GameMode.TRIVIA to (0 until 5).map { Card("t$it", GameMode.TRIVIA, null, "Q$it", friends, 1, 1, listOf("a", "b", "c", "d"), 2) },
        GameMode.SPIN_THE_BOTTLE to cards(GameMode.SPIN_THE_BOTTLE, 5),
    )

    private fun engine(seed: Int = 1) =
        GameEngine({ content[it] ?: emptyList() }, CardDealer(InMemorySeenStore(), Random(seed)), Random(seed), clock = { 0L })

    private fun settings(mode: GameMode, intensity: Intensity = Intensity.MILD) = GameSettings(mode, friends, intensity)

    @Test
    fun turnOrderIsFixedAndCycles() {
        val e = engine()
        var s = e.newGame(players, settings(GameMode.NEVER_HAVE_I_EVER))
        val order = s.order
        assertEquals(3, order.toSet().size)
        val seen = mutableListOf<Int>()
        repeat(6) { seen += s.turn.playerId; s = e.complete(s) }
        assertEquals(order + order, seen)
        assertEquals(3, s.round)
    }

    @Test
    fun passCostsDoubleAndEscalatesNextCard() {
        val e = engine()
        var s = e.newGame(players, settings(GameMode.TRUTH_OR_DARE))
        val first = s.turn.playerId
        s = e.chooseType(s, "dare")
        assertEquals(1, s.turn.card!!.level)
        s = e.pass(s)
        assertEquals(2, s.statsOf(first).sips) // 1 sip card * 2
        assertEquals(1, s.statsOf(first).passes)
        // Cycle back to the player who passed.
        repeat(2) { s = e.chooseType(s, "truth"); s = e.complete(s) }
        assertEquals(first, s.turn.playerId)
        assertEquals(1, s.turn.payback)
        s = e.chooseType(s, "dare")
        assertEquals("payback card should be one level hotter", 2, s.turn.card!!.level)
        assertEquals(3, s.turn.sips) // level-2 card (2 sips) + 1 payback
        assertEquals(1, s.turn.paybackExtra)
        s = e.complete(s)
        assertEquals(0, s.payback[first] ?: 0)
    }

    @Test
    fun groupDrinkersAllGetSips() {
        val e = engine()
        var s = e.newGame(players, settings(GameMode.NEVER_HAVE_I_EVER))
        val reader = s.turn.playerId
        s = e.toggleDrinker(s, 0)
        s = e.toggleDrinker(s, 2)
        s = e.complete(s)
        assertEquals(1, s.statsOf(0).sips)
        assertEquals(0, s.statsOf(1).sips)
        assertEquals(1, s.statsOf(2).sips)
        assertEquals(1, s.statsOf(reader).completed)
    }

    @Test
    fun triviaWrongAnswerDrinks() {
        val e = engine()
        var s = e.newGame(players, settings(GameMode.TRIVIA))
        val p = s.turn.playerId
        s = e.answer(s, 0)
        assertEquals(Phase.RESULT, s.turn.phase)
        assertEquals(1, s.statsOf(p).sips)
        s = e.next(s)
        val q = s.turn.playerId
        s = e.answer(s, 2)
        assertEquals(1, s.statsOf(q).completed)
        assertEquals(0, s.statsOf(q).sips)
    }

    @Test
    fun spinPicksSomeoneElseAndFillsNames() {
        val e = engine()
        var s = e.newGame(players, settings(GameMode.SPIN_THE_BOTTLE))
        assertEquals(Phase.SPIN_READY, s.turn.phase)
        s = e.spin(s)
        val target = s.turn.targetId
        assertNotNull(target)
        assertTrue(target != s.turn.playerId)
        s = e.spinFinished(s)
        assertEquals(Phase.CARD, s.turn.phase)
        assertTrue(s.turn.text.contains(s.player(target!!).name))
        assertTrue(s.turn.text.contains(s.player(s.turn.playerId).name))
    }

    @Test
    fun dealerUsesEveryCardBeforeRepeating() {
        val dealer = CardDealer(InMemorySeenStore(), Random(3))
        val pool = cards(GameMode.NEVER_HAVE_I_EVER, 10)
        val firstTen = (1..10).map { dealer.deal(pool, friends, Intensity.MILD)!!.id }
        assertEquals(10, firstTen.toSet().size)
        assertNotNull(dealer.deal(pool, friends, Intensity.MILD)) // recycles instead of running dry
    }

    @Test
    fun nsfwCardsNeedNsfwSelected() {
        val dealer = CardDealer(InMemorySeenStore(), Random(3))
        val pool = cards(GameMode.MOST_LIKELY, 5, cats = setOf(Category.NSFW, Category.COUPLES)) + cards(GameMode.MOST_LIKELY, 5, cats = setOf(Category.COUPLES))
        repeat(20) {
            val c = dealer.deal(pool, setOf(Category.COUPLES), Intensity.MILD)!!
            assertTrue(Category.NSFW !in c.categories)
        }
    }

    @Test
    fun shotsAreScaledAndCapped() {
        val shots = com.mainsystem.bottomsup.data.DrinkType.SHOTS
        assertEquals(1, shots.convert(1))
        assertEquals(1, shots.convert(3))
        assertEquals(2, shots.convert(4))
        assertEquals(3, shots.convert(30))
        assertEquals("1 shot", shots.amount(1))
        assertEquals("2 shots", shots.amount(2))

        val e = engine()
        var s = e.newGame(players, GameSettings(GameMode.TRUTH_OR_DARE, friends, Intensity.MILD, shots))
        val p = s.turn.playerId
        s = e.chooseType(s, "truth")
        assertEquals(1, s.turn.sips)
        assertEquals(2, s.turn.passPenalty)
        s = e.pass(s)
        assertEquals(2, s.statsOf(p).sips)
        assertEquals("${s.player(p).name} passed · 2 shots", s.lastEvent!!.message)

        // Payback in shots: the extra sip only shows when it actually changes the shot count.
        val base = s.turn.copy(drink = shots, payback = 0)
        assertEquals(0, base.copy(payback = 1).paybackExtra) // 1 sip + 1 -> still 1 shot
        assertEquals(1, base.copy(payback = 3).paybackExtra) // 1 sip + 3 -> 2 shots
    }

    @Test
    fun mildNeverDealsHotterCards() {
        val dealer = CardDealer(InMemorySeenStore(), Random(5))
        val pool = cards(GameMode.MOST_LIKELY, 3, level = 1) + cards(GameMode.MOST_LIKELY, 30, level = 3)
        repeat(20) { assertEquals(1, dealer.deal(pool, friends, Intensity.MILD)!!.level) }
    }
}
