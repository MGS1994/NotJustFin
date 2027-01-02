package com.notjustfin.android.viewmodel

import com.notjustfin.android.BuildConfig
import com.notjustfin.android.data.DevicePollOutcome
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.ScrobbleServiceSession
import com.notjustfin.android.data.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates Trakt and Simkl device-code OAuth pairing and session cleanup.
 */
internal class ScrobbleController(
    private val scope: CoroutineScope,
    private val sessionManager: SessionManager,
    private val uiState: MutableStateFlow<NotJustFinUiState>
) {
    private var pairingJob: Job? = null

    fun startTraktPairing(clientIdInput: String, clientSecretInput: String) {
        val cleanId = clientIdInput.trim().ifBlank { BuildConfig.TRAKT_CLIENT_ID.trim() }
        val cleanSecret = clientSecretInput.trim().ifBlank { BuildConfig.TRAKT_CLIENT_SECRET.trim() }
        pairingJob?.cancel()
        pairingJob = scope.launch {
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        isRequestingCode = true
                    )
                )
            }
            val codeResult = ScrobbleManager.requestTraktDeviceCode(cleanId)
            val prompt = codeResult.getOrElse { err ->
                uiState.update {
                    it.copy(
                        scrobblePairing = ScrobblePairingUiState(
                            service = "trakt",
                            error = err.message ?: "Unable to reach Trakt."
                        )
                    )
                }
                return@launch
            }
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        prompt = prompt,
                        isPolling = true
                    )
                )
            }
            var intervalSec = prompt.intervalSec.coerceAtLeast(2)
            val deadlineMs = System.currentTimeMillis() + prompt.expiresInSec * 1000L
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalSec * 1000L)
                when (val outcome = ScrobbleManager.pollTraktDeviceToken(cleanId, cleanSecret, prompt.deviceCode)) {
                    DevicePollOutcome.Pending -> Unit
                    DevicePollOutcome.SlowDown -> intervalSec += 2
                    is DevicePollOutcome.Success -> {
                        withContext(Dispatchers.IO) {
                            sessionManager.saveTraktSession(outcome.session)
                        }
                        uiState.update {
                            it.copy(
                                traktSession = outcome.session,
                                scrobblePairing = null
                            )
                        }
                        return@launch
                    }
                    is DevicePollOutcome.Failed -> {
                        uiState.update {
                            it.copy(
                                scrobblePairing = ScrobblePairingUiState(
                                    service = "trakt",
                                    error = outcome.message
                                )
                            )
                        }
                        return@launch
                    }
                }
            }
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        error = "Trakt pairing timed out. Try again."
                    )
                )
            }
        }
    }

    fun startSimklPairing(clientIdInput: String) {
        val cleanId = clientIdInput.trim().ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }
        pairingJob?.cancel()
        pairingJob = scope.launch {
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        isRequestingCode = true
                    )
                )
            }
            val codeResult = ScrobbleManager.requestSimklPin(cleanId)
            val prompt = codeResult.getOrElse { err ->
                uiState.update {
                    it.copy(
                        scrobblePairing = ScrobblePairingUiState(
                            service = "simkl",
                            error = err.message ?: "Unable to reach Simkl."
                        )
                    )
                }
                return@launch
            }
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        prompt = prompt,
                        isPolling = true
                    )
                )
            }
            val intervalSec = prompt.intervalSec.coerceAtLeast(3)
            val deadlineMs = System.currentTimeMillis() + prompt.expiresInSec * 1000L
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalSec * 1000L)
                when (val outcome = ScrobbleManager.pollSimklPinToken(cleanId, prompt.userCode)) {
                    DevicePollOutcome.Pending -> Unit
                    DevicePollOutcome.SlowDown -> delay(2000L)
                    is DevicePollOutcome.Success -> {
                        withContext(Dispatchers.IO) {
                            sessionManager.saveSimklSession(outcome.session)
                        }
                        uiState.update {
                            it.copy(
                                simklSession = outcome.session,
                                scrobblePairing = null
                            )
                        }
                        return@launch
                    }
                    is DevicePollOutcome.Failed -> {
                        uiState.update {
                            it.copy(
                                scrobblePairing = ScrobblePairingUiState(
                                    service = "simkl",
                                    error = outcome.message
                                )
                            )
                        }
                        return@launch
                    }
                }
            }
            uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        error = "Simkl PIN expired. Try again."
                    )
                )
            }
        }
    }

    fun cancelPairing() {
        pairingJob?.cancel()
        pairingJob = null
        uiState.update { it.copy(scrobblePairing = null) }
    }

    fun disconnectTrakt() {
        pairingJob?.cancel()
        sessionManager.clearTraktSession()
        uiState.update { it.copy(traktSession = ScrobbleServiceSession(), scrobblePairing = null) }
    }

    fun disconnectSimkl() {
        pairingJob?.cancel()
        sessionManager.clearSimklSession()
        uiState.update { it.copy(simklSession = ScrobbleServiceSession(), scrobblePairing = null) }
    }
}
