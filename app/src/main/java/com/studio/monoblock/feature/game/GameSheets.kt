package com.studio.monoblock.feature.game

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.studio.monoblock.core.data.LeaderboardEntry
import com.studio.monoblock.core.designsystem.ColorblindMode
import com.studio.monoblock.core.designsystem.MonoblockPalette
import com.studio.monoblock.core.designsystem.ThemeMode
import com.studio.monoblock.core.engine.GameMode
import com.studio.monoblock.core.materials.MaterialType
import com.studio.monoblock.feature.monetization.ReviveAdUiState

@Composable
fun LeaderboardDialog(
    state: GameUiState,
    palette: MonoblockPalette,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(state.mode) }
    val entries = if (selectedTab == GameMode.CLASSIC) state.leaderboardClassic else state.leaderboardDaily

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.bgCanvas,
            border = BorderStroke(1.dp, palette.surfaceStroke)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Clasificación Global",
                            color = palette.inkPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Verificación offline con Replay SHA-256",
                            color = palette.inkMuted,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cerrar", tint = palette.inkPrimary)
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Selector Classic / Diario
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.boardSurface)
                        .padding(4.dp)
                ) {
                    ModePill(
                        label = "Classic",
                        selected = selectedTab == GameMode.CLASSIC,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = GameMode.CLASSIC }
                    )
                    ModePill(
                        label = "Diario ${state.challengeDateUtc.takeLast(5)}",
                        selected = selectedTab == GameMode.DAILY,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = GameMode.DAILY }
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (selectedTab == GameMode.DAILY) {
                    Text(
                        text = "Semilla UTC: ${state.dailySeedHex.take(16)}… · Objetivo: 3.000 pts",
                        color = palette.inkMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(entries) { idx, entry ->
                        LeaderboardRow(idx + 1, entry, selectedTab, palette)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Nota: los puntajes locales se validan con el verificador determinista (ReplayCodec 2 bytes/jugada). Conecta backend Supabase/Firebase usando backend/supabase_schema.sql para ranking multiusuario en línea.",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    entry: LeaderboardEntry,
    mode: GameMode,
    palette: MonoblockPalette
) {
    val bg = if (entry.isCurrentUser) palette.inkPrimary else palette.surfaceCard
    val fg = if (entry.isCurrentUser) palette.bgCanvas else palette.inkPrimary
    val muted = if (entry.isCurrentUser) palette.bgCanvas.copy(alpha = 0.72f) else palette.inkMuted

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#$rank",
                color = muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (entry.isCurrentUser) "${entry.alias} (Tú)" else entry.alias,
                        color = fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.verified) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.Verified,
                            contentDescription = "Verificado",
                            tint = if (entry.isCurrentUser) palette.bgCanvas else palette.accentSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "${entry.movesCount} jugadas · Max combo ${entry.maxCombo} · ${entry.replaySha256.take(8)}",
                    color = muted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = if (mode == GameMode.CLASSIC) "${entry.score}" else formatTimeMs(entry.elapsedMs),
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun SettingsDialog(
    state: GameUiState,
    palette: MonoblockPalette,
    onDismiss: () -> Unit,
    onSetTheme: () -> Unit,
    onSelectMaterial: (MaterialType) -> Unit,
    onPreviewMaterial: (MaterialType) -> Unit,
    onSelectColorblind: (ColorblindMode) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleRotateMaterial: (Boolean) -> Unit,
    onToggleAdFree: (Boolean) -> Unit,
    onToggleFps: (Boolean) -> Unit,
    onUpdateAlias: (String) -> Unit,
    onDeleteAllData: () -> Unit
) {
    val s = state.settings
    var aliasDraft by remember(s.playerAlias) { mutableStateOf(s.playerAlias) }
    var confirmDelete by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.bgCanvas,
            border = BorderStroke(1.dp, palette.surfaceStroke)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ajustes y Diagnóstico",
                        color = palette.inkPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Cerrar", tint = palette.inkPrimary)
                    }
                }

                Spacer(Modifier.height(8.dp))
                SectionTitle("Estética y Tema", palette)
                SettingSwitchRow(
                    title = "Modo oscuro alto contraste",
                    subtitle = if (s.themeMode == ThemeMode.OBSIDIAN) "Obsidian (#0C0C0E)" else "Hueso / Paper (#F8F6F1)",
                    checked = s.themeMode == ThemeMode.OBSIDIAN,
                    palette = palette,
                    onCheckedChange = { onSetTheme() }
                )

                Spacer(Modifier.height(10.dp))
                SectionTitle("Material y Animación de Limpieza", palette)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MaterialType.entries.forEach { mat ->
                        val selected = s.material == mat
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectMaterial(mat) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.inkPrimary else palette.boardSurface,
                            border = BorderStroke(1.dp, palette.surfaceStroke)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = mat.displayName,
                                    color = if (selected) palette.bgCanvas else palette.inkPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = mat.clearVerb,
                                    color = if (selected) palette.bgCanvas.copy(alpha = 0.72f) else palette.inkMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onPreviewMaterial(s.material)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.inkPrimary)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = palette.inkPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Probar animación de ${s.material.displayName}",
                        color = palette.inkPrimary,
                        fontSize = 13.sp
                    )
                }
                SettingSwitchRow(
                    title = "Rotar material en cada partida",
                    subtitle = "Cambia entre Lana, Mármol y Gelatina",
                    checked = s.rotateMaterialPerGame,
                    palette = palette,
                    onCheckedChange = onToggleRotateMaterial
                )

                Spacer(Modifier.height(10.dp))
                SectionTitle("Accesibilidad (Daltonismo)", palette)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ColorblindMode.entries.forEach { mode ->
                        val selected = s.colorblindMode == mode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectColorblind(mode) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.inkPrimary else palette.surfaceCard,
                            border = BorderStroke(1.dp, palette.surfaceStroke)
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) palette.bgCanvas else palette.inkPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SectionTitle("Audio, Háptica y Rendimiento", palette)
                SettingSwitchRow("Audio reactivo al combo", "Escala pentatónica ascendente", s.soundEnabled, palette, onToggleSound)
                SettingSwitchRow("Vibración háptica sutil", "Respuesta por material y encaje", s.hapticsEnabled, palette, onToggleHaptics)
                SettingSwitchRow("Mostrar contador FPS", "Para validar 60/120 Hz en el celular", s.showFpsOverlay, palette, onToggleFps)

                Spacer(Modifier.height(10.dp))
                SectionTitle("Perfil y Monetización (QA)", palette)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = aliasDraft,
                        onValueChange = { aliasDraft = it.take(20) },
                        label = { Text("Alias leaderboard") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onUpdateAlias(aliasDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.bgCanvas),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("OK")
                    }
                }
                Spacer(Modifier.height(6.dp))
                SettingSwitchRow(
                    title = "Simular paquete \"Sin anuncios\"",
                    subtitle = "1 revive/partida en Classic sin vídeo",
                    checked = s.isAdFree,
                    palette = palette,
                    onCheckedChange = onToggleAdFree
                )

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = palette.surfaceStroke)
                Spacer(Modifier.height(10.dp))

                if (!confirmDelete) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFB33A3A))
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFB33A3A))
                        Spacer(Modifier.width(6.dp))
                        Text("Eliminar mis datos locales", color = Color(0xFFB33A3A))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { confirmDelete = false },
                            modifier = Modifier.weight(1f)
                        ) { Text("Cancelar", color = palette.inkPrimary) }
                        Button(
                            onClick = {
                                confirmDelete = false
                                onDeleteAllData()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB33A3A), contentColor = Color.White)
                        ) { Text("Confirmar") }
                    }
                }
            }
        }
    }
}

@Composable
fun ReviveTestAdDialog(
    adState: ReviveAdUiState.ShowingTestAd,
    palette: MonoblockPalette,
    onClaim: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.bgCanvas,
            border = BorderStroke(1.5.dp, palette.inkPrimary)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "ANUNCIO RECOMPENSADO (PRUEBA)",
                    color = palette.inkMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (adState.secondsRemaining > 0) "${adState.secondsRemaining}s" else "Listo",
                    color = palette.inkPrimary,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Simulación local del SDK de Rewarded Ads. Tu puntaje competitivo oficial quedará sellado antes de despejar el centro 4×4.",
                    color = palette.inkMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onClaim,
                    enabled = adState.secondsRemaining <= 0,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.bgCanvas)
                ) {
                    Text(if (adState.secondsRemaining > 0) "Esperando…" else "Despejar 4×4 y continuar")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cerrar sin recompensa", color = palette.inkPrimary)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, palette: MonoblockPalette) {
    Text(
        text = text.uppercase(),
        color = palette.inkMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: MonoblockPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = palette.inkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.inkMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ModePill(
    label: String,
    selected: Boolean,
    palette: MonoblockPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) palette.inkPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.bgCanvas else palette.inkMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

fun formatTimeMs(ms: Long): String {
    val totalTenths = (ms.coerceAtLeast(0L)) / 100L
    val tenths = totalTenths % 10
    val totalSec = totalTenths / 10
    val sec = totalSec % 60
    val min = totalSec / 60
    return "%d:%02d.%d".format(min, sec, tenths)
}
