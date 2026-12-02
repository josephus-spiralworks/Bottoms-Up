package com.mainsystem.bottomsup.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mainsystem.bottomsup.data.GameMode
import com.mainsystem.bottomsup.game.GameState
import com.mainsystem.bottomsup.game.ShareState
import com.mainsystem.bottomsup.game.GameViewModel
import com.mainsystem.bottomsup.game.Phase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GameScreen(vm: GameViewModel) {
    val game = vm.game ?: return
    var confirmEnd by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current

    BackHandler { confirmEnd = true }

    // "Olivia passed · 4 sips   UNDO" after every Done / Pass.
    LaunchedEffect(game.lastEvent?.id) {
        val event = game.lastEvent ?: return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        val result = snackbar.showSnackbar(event.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) vm.undo()
    }

    Backdrop(tint = Color(game.turn.mode.gradient.first)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            GameTopBar(
                game = game,
                undoEnabled = vm.undoAvailable,
                onClose = { confirmEnd = true },
                onUndo = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.undo() },
                onStats = { vm.refreshLifetime(); showStats = true },
                sharing = vm.share is ShareState.Online || vm.share is ShareState.Local,
                onShare = { vm.startSpectating(); showShare = true },
            )
            AnimatedContent(
                targetState = game.turnIndex,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "turn",
            ) { turnIndex ->
                // Render from the live state only when it matches this slot, so the outgoing turn keeps its look.
                val state = if (vm.game?.turnIndex == turnIndex) vm.game!! else game
                TurnBody(state, vm)
            }
            ActionBar(game, vm)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp)) { data ->
            Snackbar(data, containerColor = Color(0xFF2E2A5C), contentColor = Color.White, actionColor = BU.Accent, shape = RoundedCornerShape(14.dp))
        }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("End the game?") },
            text = { Text("You'll see the final scoreboard. Stats are saved to everyone's all-time totals.") },
            confirmButton = { ConfirmText("End game", { confirmEnd = false; vm.endGame() }, BU.Pink) },
            dismissButton = { ConfirmText("Keep playing", { confirmEnd = false }) },
            containerColor = BU.Panel,
        )
    }
    if (showStats) GameStatsSheet(game, vm.lifetime, onDismiss = { showStats = false })
    if (showShare) SpectatorDialog(
        share = vm.share,
        onUseLocal = vm::useLocalSharing,
        onRetryOnline = vm::retryOnlineSharing,
        onStop = { vm.stopSpectating(); showShare = false },
        onDismiss = { showShare = false },
    )
}

@Composable
private fun GameTopBar(game: GameState, undoEnabled: Boolean, onClose: () -> Unit, onUndo: () -> Unit, onStats: () -> Unit, sharing: Boolean, onShare: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "End game", tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text("Round ${game.round}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("${game.turn.mode.emoji} ${game.turn.mode.title} · ${game.settings.intensity.emoji} ${game.settings.intensity.label} · ${game.settings.drink.emoji}", color = BU.Muted, fontSize = 12.sp, maxLines = 1)
        }
        IconButton(onClick = onUndo, enabled = undoEnabled) {
            Icon(Icons.AutoMirrored.Rounded.Undo, "Undo last action", tint = if (undoEnabled) Color.White else Color.White.copy(alpha = 0.25f))
        }
        IconButton(onClick = onStats) { Icon(Icons.Rounded.Leaderboard, "Scoreboard", tint = Color.White) }
        IconButton(onClick = onShare) {
            Icon(Icons.Rounded.QrCode2, if (sharing) "Sharing live: show QR code" else "Let others follow along", tint = if (sharing) BU.Accent else Color.White)
        }
    }
}

@Composable
private fun TurnBody(game: GameState, vm: GameViewModel) {
    val turn = game.turn
    val player = game.player(turn.playerId)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerRing(player.colorIndex, size = 30.dp, stroke = 5.dp)
            Spacer(Modifier.width(12.dp))
            Text(player.name, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text("your turn", color = BU.Muted, fontSize = 15.sp)
        if (turn.payback > 0) {
            Spacer(Modifier.height(10.dp))
            val extra = if (turn.paybackExtra > 0) " (+${turn.drink.amount(turn.paybackExtra)})" else ""
            StatPill("🔥 Payback card: you passed last time, so this one's harder$extra")
        }
        Spacer(Modifier.height(18.dp))

        when (turn.phase) {
            Phase.CHOOSE -> TruthOrDareChooser(onPick = vm::chooseType)
            Phase.SPIN_READY, Phase.SPINNING -> SpinTheBottle(game, onSpin = vm::spin, onSpinDone = vm::spinFinished)
            Phase.HIDDEN -> HiddenCard(game, onReveal = vm::reveal)
            Phase.CARD, Phase.RESULT -> ChallengeCard(game, vm)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TruthOrDareChooser(onPick: (String) -> Unit) {
    Text("Truth or dare?", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BigChoice("🤔", "Truth", BU.gradient(0xFF4FA3FF to 0xFF6B6BFF), Modifier.weight(1f)) { onPick("truth") }
        BigChoice("😈", "Dare", BU.gradient(0xFFFF5F8F to 0xFFFF9466), Modifier.weight(1f)) { onPick("dare") }
    }
}

@Composable
private fun BigChoice(emoji: String, label: String, brush: Brush, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .aspectRatio(0.8f)
            .clip(RoundedCornerShape(28.dp))
            .background(brush)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 64.sp)
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun SpinTheBottle(game: GameState, onSpin: () -> Unit, onSpinDone: () -> Unit) {
    val turn = game.turn
    val players = game.order.map { game.player(it) }
    val rotation = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(turn.phase, turn.targetId) {
        if (turn.phase == Phase.SPINNING && turn.targetId != null) {
            val index = players.indexOfFirst { it.id == turn.targetId }
            val targetAngle = 360f * index / players.size
            val current = rotation.value
            val base = current - (current % 360f)
            rotation.animateTo(
                base + 360f * 5 + targetAngle,
                tween(durationMillis = 3200, easing = CubicBezierEasing(0.15f, 0.85f, 0.25f, 1f)),
            )
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(700)
            onSpinDone()
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        val radius = with(LocalDensity.current) { (constraints.maxWidth / 2f) - 44.dp.toPx() }
        players.forEachIndexed { i, p ->
            val angle = Math.toRadians(360.0 * i / players.size - 90.0)
            val x = (cos(angle) * radius).roundToInt()
            val y = (sin(angle) * radius).roundToInt()
            val isTarget = turn.phase == Phase.SPINNING && p.id == turn.targetId && !rotation.isRunning
            val isSelf = p.id == turn.playerId
            Box(Modifier.offset { IntOffset(x, y) }) {
                Text(
                    p.name,
                    color = when { isTarget -> Color(0xFF04131F); isSelf -> BU.Muted; else -> Color.White },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isTarget) BU.Accent else BU.Panel)
                        .border(2.dp, BU.player(p.colorIndex), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Bottle(
            Modifier
                .size(maxWidth * 0.42f)
                .rotate(rotation.value)
                .clickable(enabled = turn.phase == Phase.SPIN_READY) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch { onSpin() }
                },
        )
    }
    Text(
        if (turn.phase == Phase.SPIN_READY) "Tap the bottle to spin" else "Spinning…",
        color = BU.Muted, fontSize = 16.sp,
    )
}

/** A simple bottle that points "up" at rotation 0. */
@Composable
private fun Bottle(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bodyW = w * 0.26f
        val neckW = w * 0.11f
        val glass = Brush.horizontalGradient(listOf(Color(0xFF1F9E5A), Color(0xFF5BF29A), Color(0xFF178A4C)), startX = (w - bodyW) / 2, endX = (w + bodyW) / 2)
        // Body
        drawRoundRect(glass, topLeft = Offset((w - bodyW) / 2, h * 0.42f), size = Size(bodyW, h * 0.56f), cornerRadius = CornerRadius(bodyW * 0.3f))
        // Shoulders + neck
        drawRoundRect(glass, topLeft = Offset((w - neckW) / 2, h * 0.08f), size = Size(neckW, h * 0.42f), cornerRadius = CornerRadius(neckW * 0.3f))
        drawCircle(glass, radius = bodyW * 0.5f, center = Offset(w / 2, h * 0.47f))
        // Cap and label
        drawRoundRect(Color(0xFFFFD34D), topLeft = Offset((w - neckW * 1.15f) / 2, h * 0.04f), size = Size(neckW * 1.15f, h * 0.07f), cornerRadius = CornerRadius(6f))
        drawRoundRect(Color.White.copy(alpha = 0.85f), topLeft = Offset((w - bodyW) / 2, h * 0.62f), size = Size(bodyW, h * 0.16f))
    }
}

@Composable
private fun HiddenCard(game: GameState, onReveal: () -> Unit) {
    val name = game.player(game.turn.playerId).name
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(BU.gradient(game.turn.mode.gradient))
            .clickable(onClick = onReveal)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🤫", fontSize = 64.sp)
        Spacer(Modifier.height(10.dp))
        Text("Hand the phone to $name", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("Everyone else, look away! $name gets 60 seconds to make you guess the word without saying the forbidden ones.", color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        StatPill("👆 Tap to reveal and start the timer")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChallengeCard(game: GameState, vm: GameViewModel) {
    val turn = game.turn
    val card = turn.card
    val drink = game.settings.drink
    fun amt(n: Int) = drink.amount(n)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(BU.gradient(turn.mode.gradient))
            .padding(22.dp),
    ) {
        Text(GameViewModel.cardLabel(turn), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
        if (turn.mode == GameMode.SPIN_THE_BOTTLE && turn.targetId != null) {
            Text("🍾 The bottle picked ${game.player(turn.targetId).name}", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
        when (turn.mode) {
            GameMode.FORBIDDEN_WORDS -> ForbiddenWordBody(game)
            else -> Text(
                GameViewModel.cardHeadline(turn),
                color = Color.White, fontSize = if (turn.text.length > 110) 22.sp else 27.sp,
                fontWeight = FontWeight.Bold, lineHeight = if (turn.text.length > 110) 29.sp else 34.sp,
            )
        }
        if (turn.mode == GameMode.TRIVIA && card != null) {
            Spacer(Modifier.height(16.dp))
            TriviaOptions(game, onAnswer = vm::answer)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            when (turn.mode) {
                GameMode.TRIVIA -> "${drink.emoji} Wrong answer: ${amt(turn.sips)} · Pass: ${amt(turn.passPenalty)}"
                GameMode.NEVER_HAVE_I_EVER -> "${drink.emoji} Everyone who has: ${amt(turn.sips)}"
                GameMode.MOST_LIKELY -> "${drink.emoji} Most votes: ${amt(turn.sips)} · point on 3!"
                GameMode.FORBIDDEN_WORDS -> "${drink.emoji} Busted or out of time: ${amt(turn.sips)}"
                else -> "${drink.emoji} Pass: ${amt(turn.passPenalty)}"
            },
            color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp,
        )
    }

    if (turn.mode == GameMode.NEVER_HAVE_I_EVER || turn.mode == GameMode.MOST_LIKELY) {
        Spacer(Modifier.height(18.dp))
        Text(
            if (turn.mode == GameMode.NEVER_HAVE_I_EVER) "Tap everyone who has done it" else "Tap who got the most votes",
            color = BU.Muted, fontSize = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            game.order.map { game.player(it) }.forEach { p ->
                val on = p.id in turn.drinkers
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) BU.player(p.colorIndex) else BU.Panel)
                        .border(2.dp, BU.player(p.colorIndex), RoundedCornerShape(50))
                        .clickable { vm.toggleDrinker(p.id) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text((if (on) "${drink.emoji} " else "") + p.name, color = if (on) Color(0xFF0E0C22) else Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TriviaOptions(game: GameState, onAnswer: (Int) -> Unit) {
    val turn = game.turn
    val card = turn.card ?: return
    val answered = turn.phase == Phase.RESULT
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        turn.optionOrder.forEachIndexed { i, optionIndex ->
            val isAnswer = optionIndex == card.answer
            val isChosen = optionIndex == turn.chosenOption
            val bg = when {
                answered && isAnswer -> BU.Good
                answered && isChosen -> BU.Bad
                else -> Color.White.copy(alpha = 0.2f)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .clickable(enabled = !answered) { onAnswer(optionIndex) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${'A' + i}", color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                Text(card.options[optionIndex], color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (answered && isAnswer) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        if (answered) {
            val name = game.player(turn.playerId).name
            Text(
                if (turn.answeredCorrectly) "🎉 Correct! Nice one, $name." else "❌ Wrong! $name drinks ${game.settings.drink.amount(turn.sips)}.",
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            Text("Say your answer out loud, then tap it.", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForbiddenWordBody(game: GameState) {
    val turn = game.turn
    val card = turn.card ?: return
    var secondsLeft by rememberSaveable(game.turnIndex) { mutableIntStateOf(60) }
    LaunchedEffect(game.turnIndex) {
        while (secondsLeft > 0) { delay(1000); secondsLeft-- }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(turn.text, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), lineHeight = 38.sp)
        Box(
            Modifier.size(58.dp).clip(CircleShape).background(if (secondsLeft <= 10) BU.Bad else Color.Black.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (secondsLeft > 0) "$secondsLeft" else "⏰", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(14.dp))
    Text("DON'T SAY", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        card.forbidden.forEach { word ->
            Text(
                "🚫 $word", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
    if (secondsLeft == 0) {
        Spacer(Modifier.height(12.dp))
        Text("Time's up! Didn't get it? That's a drink.", color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionBar(game: GameState, vm: GameViewModel) {
    val turn = game.turn
    val haptics = LocalHapticFeedback.current
    fun tap(f: () -> Unit) = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); f() }
    val drink = game.settings.drink
    val passLabel = "Pass · ${drink.emoji}${turn.passPenalty}"

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(
            "Up next: ${game.nextPlayer.name}",
            color = BU.Muted, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                turn.phase == Phase.RESULT ->
                    PrimaryButton("Next player →", tap(vm::next), Modifier.weight(1f))
                turn.phase == Phase.SPINNING -> PrimaryButton("Spinning…", {}, Modifier.weight(1f), enabled = false)
                turn.phase == Phase.SPIN_READY -> {
                    SecondaryButton(passLabel, tap(vm::pass), Modifier.weight(1f))
                    PrimaryButton("Spin 🍾", tap(vm::spin), Modifier.weight(1f))
                }
                turn.phase != Phase.CARD -> SecondaryButton(passLabel, tap(vm::pass), Modifier.weight(1f))
                turn.mode == GameMode.TRIVIA -> SecondaryButton(passLabel, tap(vm::pass), Modifier.weight(1f))
                turn.mode == GameMode.FORBIDDEN_WORDS -> {
                    SecondaryButton("Pass", tap(vm::pass), Modifier.weight(0.8f))
                    PrimaryButton("Busted ${drink.emoji}", tap(vm::fail), Modifier.weight(1f), color = BU.Pink)
                    PrimaryButton("Got it ✓", tap(vm::complete), Modifier.weight(1f))
                }
                turn.mode == GameMode.NEVER_HAVE_I_EVER || turn.mode == GameMode.MOST_LIKELY -> {
                    SecondaryButton(passLabel, tap(vm::pass), Modifier.weight(1f))
                    PrimaryButton(if (turn.drinkers.isEmpty()) "Next ✓" else "Drink up ✓", tap(vm::complete), Modifier.weight(1f))
                }
                else -> {
                    SecondaryButton(passLabel, tap(vm::pass), Modifier.weight(1f))
                    PrimaryButton("Done ✓", tap(vm::complete), Modifier.weight(1f))
                }
            }
        }
    }
}
