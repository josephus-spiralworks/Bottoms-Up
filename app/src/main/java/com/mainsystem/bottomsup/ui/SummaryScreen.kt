package com.mainsystem.bottomsup.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mainsystem.bottomsup.game.GameViewModel

@Composable
fun SummaryScreen(vm: GameViewModel) {
    val game = vm.game ?: return
    BackHandler { vm.finishSummary() }
    val rows = game.statRows()
    val awards = buildList {
        rows.maxByOrNull { it.stats.sips }?.takeIf { it.stats.sips > 0 }?.let { add(Triple(game.settings.drink.emoji, "Thirstiest", "${it.name} · ${game.settings.drink.amount(it.stats.sips)}")) }
        rows.maxByOrNull { it.stats.completed }?.takeIf { it.stats.completed > 0 }?.let { add(Triple("🏆", "Fearless", "${it.name} · ${it.stats.completed} done")) }
        rows.maxByOrNull { it.stats.passes }?.takeIf { it.stats.passes > 0 }?.let { add(Triple("🐔", "Chicken of the night", "${it.name} · ${it.stats.passes} passes")) }
        rows.filter { it.stats.passes == 0 && it.stats.completed > 0 }.takeIf { it.isNotEmpty() }?.let { r ->
            add(Triple("😇", "Never passed", r.joinToString { it.name }))
        }
    }

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text("🍻", fontSize = 56.sp)
                Text("Game over", style = androidx.compose.material3.MaterialTheme.typography.displaySmall, color = Color.White)
                Text("${game.turnIndex} " + (if (game.turnIndex == 1) "turn" else "turns") + " · round ${game.round}", color = BU.Muted)
                Spacer(Modifier.height(20.dp))
                awards.forEach { (emoji, title, who) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(BU.Panel).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(emoji, fontSize = 28.sp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(who, color = BU.Muted)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                StatsTable(rows, drinkHeader = game.drinkHeader())
                Spacer(Modifier.height(12.dp))
                Text("Saved to everyone's all-time stats. Get home safe! 🚕", color = BU.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("New setup", vm::finishSummary, Modifier.weight(1f))
                PrimaryButton("Play again", { vm.playAgain() }, Modifier.weight(1f))
            }
        }
    }
}
