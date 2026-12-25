package com.studio.monoblock.feature.monetization

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ReviveAdUiState {
    data object Idle : ReviveAdUiState
    data class ShowingTestAd(val secondsRemaining: Int, val totalSeconds: Int = 3) : ReviveAdUiState
}

/**
 * Coordinador del flujo de Rewarded Revive con protección de economía e integridad:
 * - 0 revives permitidos en Reto Diario.
 * - Máx. 1 revive por partida Classic.
 * - Cooldown de 180s entre revives con vídeo.
 * - Usuarios con paquete "Sin anuncios" conservan el mismo límite (1/partida) sin vídeo.
 *
 * Incluye un simulador de anuncio recompensado para QA en dispositivo físico antes de
 * conectar el AdUnitId real de AdMob en producción.
 */
class RewardedReviveCoordinator(
    private val cooldownMs: Long = 180_000L
) {
    private var lastGrantedAtMs: Long = 0L
    private var countdownJob: Job? = null

    private val _adState = MutableStateFlow<ReviveAdUiState>(ReviveAdUiState.Idle)
    val adState: StateFlow<ReviveAdUiState> = _adState.asStateFlow()

    fun canOfferRevive(
        isDailyMode: Boolean,
        alreadyRevivedInRun: Boolean,
        isAdFreeUser: Boolean,
        nowMs: Long
    ): Boolean {
        if (isDailyMode || alreadyRevivedInRun) return false
        if (isAdFreeUser) return true
        return lastGrantedAtMs == 0L || (nowMs - lastGrantedAtMs >= cooldownMs)
    }

    fun startRevive(
        scope: CoroutineScope,
        isAdFreeUser: Boolean,
        nowMs: Long,
        onGranted: () -> Unit
    ) {
        if (isAdFreeUser) {
            onGranted()
            return
        }
        countdownJob?.cancel()
        val total = 3
        _adState.value = ReviveAdUiState.ShowingTestAd(secondsRemaining = total, totalSeconds = total)
        countdownJob = scope.launch {
            for (sec in (total - 1) downTo 0) {
                delay(1000L)
                if (_adState.value !is ReviveAdUiState.ShowingTestAd) return@launch
                _adState.value = ReviveAdUiState.ShowingTestAd(secondsRemaining = sec, totalSeconds = total)
            }
        }
        // El usuario confirma "Reclamar y revivir" cuando secondsRemaining == 0
    }

    fun claimReward(nowMs: Long, onGranted: () -> Unit) {
        val current = _adState.value
        if (current is ReviveAdUiState.ShowingTestAd && current.secondsRemaining <= 0) {
            countdownJob?.cancel()
            lastGrantedAtMs = nowMs
            _adState.value = ReviveAdUiState.Idle
            onGranted()
        }
    }

    fun dismissWithoutReward() {
        countdownJob?.cancel()
        _adState.value = ReviveAdUiState.Idle
    }
}
