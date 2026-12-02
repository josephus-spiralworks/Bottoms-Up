package com.mainsystem.bottomsup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mainsystem.bottomsup.game.GameViewModel
import com.mainsystem.bottomsup.game.PlayerPalette

@Composable
fun PlayersScreen(vm: GameViewModel) {
    var showStats by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { vm.refreshLifetime(); showStats = true }) {
                    Icon(Icons.Rounded.Leaderboard, contentDescription = "All-time stats", tint = BU.Muted)
                }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        "Players", style = androidx.compose.material3.MaterialTheme.typography.displaySmall,
                        color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    )
                }
                vm.savedGame?.let { saved ->
                    item {
                        ResumeBanner(
                            text = "${saved.settings.mode.emoji} ${saved.settings.mode.title} · Round ${saved.turnIndex / saved.order.size + 1}",
                            onResume = vm::resumeGame,
                        )
                    }
                }
                item {
                    PlayerCountStepper(
                        count = vm.names.size,
                        onMinus = { vm.setPlayerCount(vm.names.size - 1) },
                        onPlus = { vm.setPlayerCount(vm.names.size + 1) },
                    )
                    Spacer(Modifier.height(4.dp))
                }
                itemsIndexed(vm.names, key = { i, _ -> i }) { i, name ->
                    val last = i == vm.names.lastIndex
                    PlayerRow(
                        name = name,
                        placeholder = "Player ${i + 1}",
                        colorIndex = i % PlayerPalette.size,
                        canRemove = vm.names.size > GameViewModel.MIN_PLAYERS,
                        imeAction = if (last) ImeAction.Done else ImeAction.Next,
                        onImeAction = { if (last) focus.clearFocus() else focus.moveFocus(FocusDirection.Down) },
                        onChange = { vm.setName(i, it) },
                        onRemove = { vm.removePlayer(i) },
                    )
                }
            }
            PrimaryButton(
                text = "Next",
                onClick = { focus.clearFocus(); vm.toModes() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }

    if (showStats) LifetimeStatsSheet(vm.lifetime, onClear = vm::clearLifetime, onDismiss = { showStats = false })
}

@Composable
private fun ResumeBanner(text: String, onResume: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BU.gradient(0xFF5B5F97 to 0xFF9B5DE5))
            .clickable(onClick = onResume)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Game in progress", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
        Text("Resume", color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PlayerCountStepper(count: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Number of players", color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
        IconButton(onClick = onMinus, enabled = count > GameViewModel.MIN_PLAYERS) {
            Icon(Icons.Rounded.Remove, "Fewer players", tint = if (count > GameViewModel.MIN_PLAYERS) Color.White else BU.Muted.copy(alpha = 0.4f))
        }
        Text("$count", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
        IconButton(onClick = onPlus, enabled = count < GameViewModel.MAX_PLAYERS) {
            Icon(Icons.Rounded.Add, "More players", tint = if (count < GameViewModel.MAX_PLAYERS) Color.White else BU.Muted.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun PlayerRow(
    name: String,
    placeholder: String,
    colorIndex: Int,
    canRemove: Boolean,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    onChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White, Color(0xFFE4E4EC))))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerRing(colorIndex, size = 30.dp, stroke = 4.dp)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f)) {
            if (name.isEmpty()) Text(placeholder, color = BU.RowText.copy(alpha = 0.35f), fontSize = 18.sp)
            BasicTextField(
                value = name,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = BU.RowText, fontSize = 18.sp),
                cursorBrush = SolidColor(BU.RowText),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
                keyboardActions = KeyboardActions(onAny = { onImeAction() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (canRemove) {
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Remove player", tint = BU.RowText) }
        } else Spacer(Modifier.size(48.dp))
    }
}

@Composable
fun ConfirmText(text: String, onClick: () -> Unit, color: Color = BU.Accent) {
    TextButton(onClick = onClick) { Text(text, color = color, fontWeight = FontWeight.SemiBold) }
}

@Suppress("unused")
private val circle = CircleShape
