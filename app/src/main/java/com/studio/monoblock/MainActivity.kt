package com.studio.monoblock

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.studio.monoblock.core.engine.GameMode
import com.studio.monoblock.feature.game.GameScreen
import com.studio.monoblock.feature.game.GameViewModel

class MainActivity : ComponentActivity() {
    private val gameViewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleStartModeIntent(intent)
        setContent {
            GameScreen(viewModel = gameViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStartModeIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        gameViewModel.onAppPaused()
    }

    private fun handleStartModeIntent(intent: Intent?) {
        val modeId = intent?.getStringExtra(EXTRA_START_MODE) ?: return
        val mode = GameMode.entries.firstOrNull { it.id == modeId } ?: return
        gameViewModel.startModeFromIntent(mode)
    }

    companion object {
        const val EXTRA_START_MODE = "com.studio.monoblock.EXTRA_START_MODE"
    }
}
