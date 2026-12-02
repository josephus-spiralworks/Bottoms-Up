package com.mainsystem.bottomsup

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import com.mainsystem.bottomsup.game.GameViewModel
import com.mainsystem.bottomsup.game.Screen
import com.mainsystem.bottomsup.ui.AgeGateDialog
import com.mainsystem.bottomsup.ui.BottomsUpTheme
import com.mainsystem.bottomsup.ui.GameScreen
import com.mainsystem.bottomsup.ui.ModesScreen
import com.mainsystem.bottomsup.ui.PlayersScreen
import com.mainsystem.bottomsup.ui.SummaryScreen

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // The phone sits on the table between turns; don't let it lock.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            BottomsUpTheme {
                if (vm.screen == Screen.MODES) BackHandler { vm.back() }
                AnimatedContent(vm.screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { screen ->
                    when (screen) {
                        Screen.PLAYERS -> PlayersScreen(vm)
                        Screen.MODES -> ModesScreen(vm)
                        Screen.GAME -> GameScreen(vm)
                        Screen.SUMMARY -> SummaryScreen(vm)
                    }
                }
                if (!vm.ageConfirmed) AgeGateDialog(onConfirm = vm::confirmAge)
            }
        }
    }
}
