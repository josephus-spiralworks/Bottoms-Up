package com.mainsystem.bottomsup.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mainsystem.bottomsup.data.Category
import com.mainsystem.bottomsup.data.DrinkType
import com.mainsystem.bottomsup.data.GameMode
import com.mainsystem.bottomsup.data.Intensity
import com.mainsystem.bottomsup.game.GameViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModesScreen(vm: GameViewModel) {
    val content by vm.content.collectAsStateWithLifecycle()
    val settings = vm.settings
    val selectedCount = vm.cardCount(content, settings.mode)

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to players", tint = Color.White) }
                Text("Pick & Play", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF8FA8))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(2) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionLabel("Who's playing")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Category.entries.forEach { c ->
                                SelectChip("${c.emoji} ${c.label}", c in settings.categories, onClick = { vm.toggleCategory(c) })
                            }
                        }
                        AnimatedVisibility(Category.NSFW in settings.categories, enter = fadeIn(), exit = fadeOut()) {
                            Text("🔞 Adults only. Everyone should be comfortable: anyone can pass any card.", color = BU.Muted, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        SectionLabel("Intensity")
                        IntensityPicker(settings.intensity, vm::setIntensity)
                        Spacer(Modifier.height(6.dp))
                        SectionLabel("What are you drinking?")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DrinkType.entries.forEach { d ->
                                SelectChip("${d.emoji} ${d.label}", d == settings.drink, onClick = { vm.setDrink(d) })
                            }
                        }
                        if (settings.drink == DrinkType.SHOTS) {
                            Text("🥃 Penalties are scaled down for shots (about 3 sips = 1 shot, never more than 3 shots at once). Small in-card rules like \"every slip costs a sip\" stay as sips. Pace yourselves.", color = BU.Muted, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        SectionLabel("Game mode")
                    }
                }
                items(GameMode.entries.filter { it != GameMode.MIX }, key = { it.id }) { mode ->
                    ModeTile(mode, selected = settings.mode == mode, count = vm.cardCount(content, mode), onClick = { vm.selectMode(mode) })
                }
                item(span = { GridItemSpan(2) }, key = GameMode.MIX.id) {
                    ModeTile(GameMode.MIX, selected = settings.mode == GameMode.MIX, count = vm.cardCount(content, GameMode.MIX), wide = true, onClick = { vm.selectMode(GameMode.MIX) })
                }
            }
            PlayBar(settings.mode, selectedCount, playerCount = vm.names.size, onPlay = vm::startGame)
        }
    }
}

@Composable
private fun IntensityPicker(selected: Intensity, onSelect: (Intensity) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Intensity.entries.forEach { level ->
            val on = level == selected
            val brush = when {
                !on -> BU.gradient(0xFF221F47 to 0xFF221F47)
                level == Intensity.MILD -> BU.gradient(0xFF2ED3A6 to 0xFF2B9BD8)
                level == Intensity.SPICY -> BU.gradient(0xFFFFB238 to 0xFFFF6A3D)
                else -> BU.gradient(0xFFFF3C5A to 0xFF9B2CFF)
            }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(brush)
                    .border(1.dp, if (on) Color.Transparent else BU.Stroke, RoundedCornerShape(16.dp))
                    .clickable { onSelect(level) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(level.emoji, fontSize = 22.sp)
                Text(level.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(level.blurb, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ModeTile(mode: GameMode, selected: Boolean, count: Int, onClick: () -> Unit, wide: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (wide) 104.dp else 168.dp)
            .shadow(if (selected) 12.dp else 0.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(BU.gradient(mode.gradient))
            .border(if (selected) 3.dp else 0.dp, if (selected) Color(0xFF3BE37A) else Color.Transparent, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        if (wide) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
                Text(mode.emoji, fontSize = 40.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(mode.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text(mode.tagline, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                    Text("All modes · $count cards", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Text(mode.emoji, fontSize = 36.sp)
                Spacer(Modifier.weight(1f))
                Text(mode.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 21.sp, maxLines = 2)
                Text(mode.tagline, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text("❓ $count cards", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).size(30.dp).clip(CircleShape).background(Color(0xFF3BE37A)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Check, "Selected", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun PlayBar(mode: GameMode, count: Int, playerCount: Int, onPlay: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(BU.Panel)
            .border(1.5.dp, Color(0xFFFFB238), RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(mode.emoji, fontSize = 26.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(mode.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (count == 0) "No cards for this mix" else "$count cards · $playerCount players", color = BU.Muted, fontSize = 13.sp)
        }
        PrimaryButton(
            text = "Play", onClick = onPlay, enabled = count > 0, color = BU.Pink,
            modifier = Modifier.width(120.dp),
        )
    }
}
