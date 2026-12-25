package com.studio.monoblock.feature.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studio.monoblock.core.designsystem.MonoblockPalette
import com.studio.monoblock.core.designsystem.MonoblockPalettes
import com.studio.monoblock.core.designsystem.MonoblockTheme
import com.studio.monoblock.core.designsystem.ThemeMode
import com.studio.monoblock.core.engine.BitboardEngine
import com.studio.monoblock.core.engine.GameMode
import com.studio.monoblock.core.materials.MaterialType
import com.studio.monoblock.feature.monetization.ReviveAdUiState
import kotlinx.coroutines.delay

@Composable
fun GameScreen(viewModel: GameViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = MonoblockPalettes.of(state.settings.themeMode)

    var showLeaderboard by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var fpsValue by remember { mutableIntStateOf(0) }
    var visibleCallout by remember { mutableStateOf<FloatingCallout?>(null) }

    LaunchedEffect(state.callout?.id) {
        val c = state.callout ?: return@LaunchedEffect
        visibleCallout = c
        delay(1050L)
        if (visibleCallout?.id == c.id) visibleCallout = null
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(3200L)
            viewModel.dismissBanner()
        }
    }

    MonoblockTheme(palette = palette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgCanvas)
                .safeDrawingPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Barra superior minimalista
                TopBar(
                    state = state,
                    palette = palette,
                    onToggleTheme = viewModel::toggleTheme,
                    onOpenLeaderboard = {
                        viewModel.refreshLeaderboards()
                        showLeaderboard = true
                    },
                    onOpenSettings = { showSettings = true },
                    onTogglePause = viewModel::togglePause,
                    onRestart = { viewModel.startNewGame(state.mode) }
                )

                // Selector Classic / Contrarreloj Diario
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.boardSurface)
                        .padding(4.dp)
                ) {
                    ModePill(
                        label = "Classic",
                        selected = state.mode == GameMode.CLASSIC,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.switchMode(GameMode.CLASSIC) }
                    )
                    ModePill(
                        label = "Diario · ${GameMode.DAILY.dailyTargetScore} pts",
                        selected = state.mode == GameMode.DAILY,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.switchMode(GameMode.DAILY) }
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Marcador tabular + Récord + Cronómetro Diario
                ScoreHeader(
                    state = state,
                    palette = palette,
                    showFps = state.settings.showFpsOverlay,
                    fps = fpsValue
                )

                // Barra de progreso de Racha de Combos / Objetivo Diario
                ComboAndProgressStrip(state = state, palette = palette)

                // Selector rápido de material (Lana / Mármol / Gelatina)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MaterialType.entries.forEach { mat ->
                        val selected = state.settings.material == mat
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) palette.inkPrimary else palette.boardSurface)
                                .clickable { viewModel.setMaterial(mat) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mat.displayName,
                                color = if (selected) palette.bgCanvas else palette.inkMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Lienzo unificado 8x8 + Bandeja de 3 piezas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    GameBoardCanvas(
                        boardMask = state.boardMask,
                        cellStyles = state.cellStyles,
                        tray = state.tray,
                        palette = palette,
                        material = state.settings.material,
                        colorblindMode = state.settings.colorblindMode,
                        clearAnimationEvent = state.clearAnimationEvent,
                        isInputBlocked = state.isPaused || state.isGameOver || state.isDailyCompleted || showLeaderboard || showSettings,
                        showFps = state.settings.showFpsOverlay,
                        onFpsUpdated = { fpsValue = it },
                        onTryPlace = viewModel::tryPlacePiece,
                        onHoverCell = viewModel::onHoverCell,
                        onDragEnded = viewModel::onDragEnded
                    )

                    // Callout flotante de puntos / combo / All-Clear
                    this@Column.AnimatedVisibility(
                        visible = visibleCallout != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp)
                    ) {
                        visibleCallout?.let { c ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.inkPrimary
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = c.text,
                                        color = palette.bgCanvas,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    c.subText?.let { sub ->
                                        Text(
                                            text = sub,
                                            color = palette.bgCanvas.copy(alpha = 0.8f),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Banner breve de estado (ej. revive activado)
                    this@Column.AnimatedVisibility(
                        visible = state.statusBanner != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp, start = 20.dp, end = 20.dp)
                    ) {
                        state.statusBanner?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.inkPrimary
                            ) {
                                Text(
                                    text = msg,
                                    color = palette.bgCanvas,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Escudo de pausa (oculta el tablero en Reto Diario para evitar hacer trampa)
                    if (state.isPaused) {
                        PauseOverlay(
                            mode = state.mode,
                            palette = palette,
                            onResume = viewModel::togglePause,
                            onRestart = { viewModel.startNewGame(state.mode) }
                        )
                    }

                    // Overlay de Game Over con flujo Rewarded Revive
                    if (state.isGameOver) {
                        GameOverOverlay(
                            state = state,
                            palette = palette,
                            onRevive = viewModel::requestRewardedRevive,
                            onRestart = { viewModel.startNewGame(state.mode) },
                            onOpenLeaderboard = {
                                viewModel.refreshLeaderboards()
                                showLeaderboard = true
                            }
                        )
                    }

                    // Overlay de Reto Diario Completado
                    if (state.isDailyCompleted) {
                        DailyVictoryOverlay(
                            state = state,
                            palette = palette,
                            onRestart = { viewModel.startNewGame(GameMode.DAILY) },
                            onSwitchClassic = { viewModel.switchMode(GameMode.CLASSIC) },
                            onOpenLeaderboard = {
                                viewModel.refreshLeaderboards()
                                showLeaderboard = true
                            }
                        )
                    }
                }
            }
        }

        if (showLeaderboard) {
            LeaderboardDialog(
                state = state,
                palette = palette,
                onDismiss = { showLeaderboard = false }
            )
        }

        if (showSettings) {
            SettingsDialog(
                state = state,
                palette = palette,
                onDismiss = { showSettings = false },
                onSetTheme = viewModel::toggleTheme,
                onSelectMaterial = viewModel::setMaterial,
                onPreviewMaterial = viewModel::previewMaterialAnimation,
                onSelectColorblind = viewModel::setColorblindMode,
                onToggleSound = viewModel::setSoundEnabled,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onToggleRotateMaterial = viewModel::setRotateMaterial,
                onToggleAdFree = viewModel::setAdFree,
                onToggleFps = viewModel::setShowFps,
                onUpdateAlias = viewModel::setAlias,
                onDeleteAllData = viewModel::deleteAllUserData
            )
        }

        val adState = state.reviveAdState
        if (adState is ReviveAdUiState.ShowingTestAd) {
            ReviveTestAdDialog(
                adState = adState,
                palette = palette,
                onClaim = viewModel::claimTestReviveReward,
                onCancel = viewModel::cancelTestReviveAd
            )
        }
    }
}

@Composable
private fun TopBar(
    state: GameUiState,
    palette: MonoblockPalette,
    onToggleTheme: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePause: () -> Unit,
    onRestart: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "MONOBLOCK",
            color = palette.inkPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.6.sp,
            modifier = Modifier.padding(start = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTogglePause) {
                Icon(
                    if (state.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = "Pausa",
                    tint = palette.inkPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onRestart) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reiniciar", tint = palette.inkPrimary, modifier = Modifier.size(21.dp))
            }
            IconButton(onClick = onToggleTheme) {
                Icon(
                    if (state.settings.themeMode == ThemeMode.PAPER) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    contentDescription = "Tema",
                    tint = palette.inkPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            IconButton(onClick = onOpenLeaderboard) {
                Icon(Icons.Outlined.Leaderboard, contentDescription = "Ranking", tint = palette.inkPrimary, modifier = Modifier.size(21.dp))
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Tune, contentDescription = "Ajustes", tint = palette.inkPrimary, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun ScoreHeader(
    state: GameUiState,
    palette: MonoblockPalette,
    showFps: Boolean,
    fps: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column {
            Text(
                text = if (state.mode == GameMode.CLASSIC) "PUNTUACIÓN" else "PROGRESO DIARIO",
                color = palette.inkMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = if (state.mode == GameMode.CLASSIC) {
                    "${state.score}"
                } else {
                    "${state.score} / ${GameMode.DAILY.dailyTargetScore}"
                },
                color = palette.inkPrimary,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            if (showFps) {
                Text(
                    text = "$fps FPS",
                    color = palette.accentSuccess,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            if (state.mode == GameMode.CLASSIC) {
                Text(
                    text = "RÉCORD ${state.classicBest}",
                    color = palette.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TOP GLOBAL ${state.globalTopClassic}",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                Text(
                    text = formatTimeMs(state.elapsedMs),
                    color = palette.inkPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "MEJOR ${state.globalBestDailyMs?.let { formatTimeMs(it) } ?: "--"}",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun ComboAndProgressStrip(state: GameUiState, palette: MonoblockPalette) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val comboText = if (state.comboStreak > 0) {
                "RACHA ${state.comboStreak} · x${"%.2f".format(BitboardEngine.comboMultiplierFor(state.comboStreak))}"
            } else {
                "RACHA INACTIVA"
            }
            Text(
                text = comboText,
                color = if (state.comboStreak > 0) palette.accentWarning else palette.inkMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = if (state.streakWindow > 0) "${state.streakWindow} turnos" else "${state.movesCount} jugadas",
                color = palette.inkMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(Modifier.height(4.dp))
        val progress = if (state.mode == GameMode.DAILY) {
            (state.score.toFloat() / GameMode.DAILY.dailyTargetScore.toFloat()).coerceIn(0f, 1f)
        } else {
            state.streakWindow / BitboardEngine.STREAK_WINDOW_TURNS.toFloat()
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (state.mode == GameMode.DAILY) palette.accentSuccess else if (state.comboStreak > 0) palette.accentWarning else palette.inkPrimary,
            trackColor = palette.boardSurface
        )
    }
}

@Composable
private fun PauseOverlay(
    mode: GameMode,
    palette: MonoblockPalette,
    onResume: () -> Unit,
    onRestart: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas.copy(alpha = 0.96f))
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "PAUSA",
                color = palette.inkPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (mode == GameMode.DAILY) {
                    "El tablero se oculta en pausa para proteger la equidad del cronómetro diario."
                } else {
                    "Tu partida quedó guardada automáticamente en el dispositivo."
                },
                color = palette.inkMuted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onResume,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.bgCanvas),
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Reanudar")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRestart,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Reiniciar partida", color = palette.inkPrimary)
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    state: GameUiState,
    palette: MonoblockPalette,
    onRevive: () -> Unit,
    onRestart: () -> Unit,
    onOpenLeaderboard: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas.copy(alpha = 0.90f))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surfaceCard,
            border = BorderStroke(1.5.dp, palette.inkPrimary)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SIN MOVIMIENTOS",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${state.score}",
                    color = palette.inkPrimary,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${state.movesCount} jugadas · Max combo ${state.maxCombo}",
                    color = palette.inkMuted,
                    fontSize = 12.sp
                )
                state.lastReplayHashShort?.let { hash ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Replay ${state.lastReplayBytes} B · SHA $hash",
                        color = palette.accentSuccess,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(Modifier.height(18.dp))

                if (state.canOfferRevive) {
                    Button(
                        onClick = onRevive,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentWarning, contentColor = Color.White)
                    ) {
                        Text(
                            if (state.settings.isAdFree) "Despejar centro 4×4 (Sin anuncios)"
                            else "Revivir · Anuncio (despejar 4×4)"
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Button(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.bgCanvas)
                ) {
                    Text("Nueva partida")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenLeaderboard,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Ver clasificación", color = palette.inkPrimary)
                }
            }
        }
    }
}

@Composable
private fun DailyVictoryOverlay(
    state: GameUiState,
    palette: MonoblockPalette,
    onRestart: () -> Unit,
    onSwitchClassic: () -> Unit,
    onOpenLeaderboard: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas.copy(alpha = 0.92f))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surfaceCard,
            border = BorderStroke(1.5.dp, palette.accentSuccess)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "RETO DIARIO COMPLETADO",
                    color = palette.accentSuccess,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = formatTimeMs(state.elapsedMs),
                    color = palette.inkPrimary,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${state.score} pts · ${state.movesCount} jugadas · Max combo ${state.maxCombo}",
                    color = palette.inkMuted,
                    fontSize = 12.sp
                )
                state.lastReplayHashShort?.let { hash ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${state.lastVerificationStatus ?: "Verificado"} · ${state.lastReplayBytes} B · $hash",
                        color = palette.accentSuccess,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onOpenLeaderboard,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.bgCanvas)
                ) {
                    Text("Ver ranking diario")
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRestart,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Reintentar", color = palette.inkPrimary) }
                    OutlinedButton(
                        onClick = onSwitchClassic,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Classic", color = palette.inkPrimary) }
                }
            }
        }
    }
}
