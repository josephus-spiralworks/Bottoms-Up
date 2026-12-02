package com.mainsystem.bottomsup.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mainsystem.bottomsup.data.LifetimeStats
import com.mainsystem.bottomsup.game.GameState
import com.mainsystem.bottomsup.game.PlayerStats
import com.mainsystem.bottomsup.game.ShareState
import com.mainsystem.bottomsup.spectator.QrCode

data class StatRow(val name: String, val colorIndex: Int?, val stats: PlayerStats, val games: Int? = null, val shots: Int? = null)

@Composable
fun StatsTable(rows: List<StatRow>, showGames: Boolean = false, drinkHeader: String = "🍺 SIPS") {
    val showShots = rows.any { it.shots != null }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text("PLAYER", color = BU.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (showGames) HeaderCell("GAMES")
            HeaderCell(drinkHeader)
            if (showShots) HeaderCell("🥃 SHOTS")
            HeaderCell("✓ DONE")
            HeaderCell("✋ PASS")
        }
        rows.forEachIndexed { i, r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (i % 2 == 0) Color.White.copy(alpha = 0.05f) else Color.Transparent)
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (r.colorIndex != null) { PlayerRing(r.colorIndex, size = 16.dp, stroke = 3.dp); Spacer(Modifier.width(8.dp)) }
                    Text(r.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (showGames) NumCell(r.games ?: 0)
                NumCell(r.stats.sips)
                if (showShots) NumCell(r.shots ?: 0)
                NumCell(r.stats.completed)
                NumCell(r.stats.passes)
            }
        }
    }
}

@Composable private fun HeaderCell(t: String) =
    Text(t, color = BU.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)

@Composable private fun NumCell(n: Int) =
    Text("$n", color = Color.White, fontSize = 16.sp, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)

fun GameState.drinkHeader() = "${settings.drink.emoji} ${settings.drink.unitLabel.uppercase()}"

fun GameState.statRows(): List<StatRow> =
    order.map { player(it) }.map { StatRow(it.name, it.colorIndex, statsOf(it.id)) }.sortedByDescending { it.stats.sips }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameStatsSheet(game: GameState, lifetime: List<LifetimeStats>, onDismiss: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = BU.Panel) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("Scoreboard", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectChip("This game", tab == 0, { tab = 0 })
                SelectChip("All time", tab == 1, { tab = 1 })
            }
            Spacer(Modifier.height(12.dp))
            if (tab == 0) {
                StatsTable(game.statRows(), drinkHeader = game.drinkHeader())
                Spacer(Modifier.height(10.dp))
                Text("Turn order: " + game.order.joinToString(" → ") { game.player(it).name }, color = BU.Muted, fontSize = 13.sp)
            } else {
                val names = game.players.map { it.name.lowercase() }.toSet()
                val rows = lifetime.filter { it.name.lowercase() in names }
                if (rows.isEmpty()) Text("All-time stats are saved when a game ends.", color = BU.Muted)
                else StatsTable(rows.map { StatRow(it.name, null, it.stats, it.games, it.shots) }, showGames = true)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifetimeStatsSheet(lifetime: List<LifetimeStats>, onClear: () -> Unit, onDismiss: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = BU.Panel) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("All-time stats", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Totals per player name across every game on this phone.", color = BU.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            if (lifetime.isEmpty()) {
                Text("No finished games yet. Stats are saved when you end a game.", color = BU.Muted)
            } else {
                StatsTable(lifetime.map { StatRow(it.name, null, it.stats, it.games, it.shots) }, showGames = true)
                Spacer(Modifier.height(8.dp))
                ConfirmText("Reset all stats", { confirmClear = true }, BU.Bad)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Reset all-time stats?") },
            text = { Text("This permanently deletes every player's totals on this phone.") },
            confirmButton = { ConfirmText("Reset", { onClear(); confirmClear = false }, BU.Bad) },
            dismissButton = { ConfirmText("Cancel", { confirmClear = false }) },
            containerColor = BU.Panel,
        )
    }
}

@Composable
fun SpectatorDialog(
    share: ShareState,
    onUseLocal: () -> Unit,
    onRetryOnline: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val url = when (share) {
        is ShareState.Online -> share.url
        is ShareState.Local -> share.url
        else -> null
    }
    val qr = remember(url) { url?.let { QrCode.render(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BU.Panel,
        title = { Text("Let others follow along") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                when (share) {
                    ShareState.Off, ShareState.Connecting -> {
                        Spacer(Modifier.height(12.dp))
                        CircularProgressIndicator(color = BU.Accent)
                        Spacer(Modifier.height(14.dp))
                        Text("Creating a live link…", color = BU.Muted)
                    }
                    ShareState.Unavailable -> {
                        Text("📶", fontSize = 40.sp)
                        Text(
                            "Couldn't share the game. Connect to the internet, or to Wi-Fi or this phone's hotspot, then try again.",
                            color = BU.Muted, textAlign = TextAlign.Center,
                        )
                    }
                    is ShareState.Online, is ShareState.Local -> {
                        if (share is ShareState.Local && share.onlineFailed) {
                            Text(
                                "No internet, so this phone is sharing over Wi-Fi instead.",
                                color = Color(0xFFFFD23F), fontSize = 13.sp, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        if (qr != null && url != null) {
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(10.dp)) {
                                Image(qr, contentDescription = "QR code for $url", modifier = Modifier.size(220.dp), filterQuality = FilterQuality.None)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (share is ShareState.Online) {
                            val code = url!!.substringAfter("?r=")
                            Text("Game code", color = BU.Muted, fontSize = 12.sp)
                            Text(code.chunked(4).joinToString(" "), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Friends scan this with their camera to watch live in their browser, on any network. No app needed. Only you control the game.",
                                color = BU.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            ConfirmText("Send link", {
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, "Watch our Bottoms Up game live: $url")
                                context.startActivity(Intent.createChooser(send, "Send game link"))
                            })
                            ConfirmText("No internet? Share over Wi-Fi", onUseLocal, BU.Muted)
                        } else {
                            Text(url ?: "", color = BU.Accent, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Friends join the same Wi-Fi or this phone's hotspot, then scan this to watch in their browser. " +
                                    "If it won't load, the network may block devices from seeing each other: try online sharing instead.",
                                color = BU.Muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            ConfirmText("Share online instead", onRetryOnline)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (share == ShareState.Unavailable) ConfirmText("Try again", onRetryOnline) else ConfirmText("Done", onDismiss)
        },
        dismissButton = {
            if (share != ShareState.Off) ConfirmText("Stop sharing", onStop, BU.Bad)
        },
    )
}

@Composable
fun AgeGateDialog(onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = BU.Panel,
        title = { Text("🍻 Welcome to Bottoms Up") },
        text = {
            Text(
                "This is a drinking game for adults of legal drinking age. Know your limits, pace yourselves, " +
                    "and never drink and drive. Sips can always be swapped for water.",
            )
        },
        confirmButton = { ConfirmText("I'm of legal drinking age", onConfirm) },
    )
}
