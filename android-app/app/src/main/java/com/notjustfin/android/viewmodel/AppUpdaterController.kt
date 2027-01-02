package com.notjustfin.android.viewmodel

import android.content.Context
import com.notjustfin.android.BuildConfig
import com.notjustfin.android.data.AppUpdater
import com.notjustfin.android.data.InstallLaunchStatus
import com.notjustfin.android.data.UpdateDownloadProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates in-app GitHub release checks, APK downloads, and installation launches.
 */
internal class AppUpdaterController(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<NotJustFinUiState>
) {
    fun checkForUpdateManually(onFoundOpenDialog: () -> Unit = {}) {
        val current = uiState.value
        if (current.checkingUpdate) return
        if (current.availableUpdate != null) {
            uiState.update { it.copy(showUpdateDialog = true) }
            onFoundOpenDialog()
            return
        }
        scope.launch {
            uiState.update { it.copy(checkingUpdate = true, updateStatusNote = null) }
            val found = AppUpdater.checkForUpdate()
            if (found != null) {
                uiState.update {
                    it.copy(
                        checkingUpdate = false,
                        availableUpdate = found,
                        showUpdateDialog = true
                    )
                }
                onFoundOpenDialog()
            } else {
                uiState.update {
                    it.copy(
                        checkingUpdate = false,
                        updateStatusNote = "NotJustFin v${BuildConfig.VERSION_NAME} is up to date."
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        uiState.update { state ->
            if (!state.updateProgress.isDownloading) state.copy(showUpdateDialog = false) else state
        }
    }

    fun downloadOrInstallUpdate(context: Context) {
        val state = uiState.value
        val rel = state.availableUpdate ?: return
        if (state.installLaunchStatus == InstallLaunchStatus.SIGNATURE_MISMATCH) {
            AppUpdater.openReleasePage(context, rel)
            return
        }
        val readyFile = state.updateProgress.downloadedFile
        if (readyFile != null && readyFile.exists()) {
            val status = AppUpdater.launchApkInstaller(context, readyFile)
            if (status == InstallLaunchStatus.INVALID_APK) {
                runCatching { readyFile.delete() }
                uiState.update {
                    it.copy(
                        installLaunchStatus = status,
                        updateProgress = UpdateDownloadProgress()
                    )
                }
            } else {
                uiState.update { it.copy(installLaunchStatus = status) }
            }
        } else {
            uiState.update { it.copy(installLaunchStatus = null) }
            scope.launch {
                val file = AppUpdater.downloadApk(context, rel) { prog ->
                    uiState.update { it.copy(updateProgress = prog) }
                }
                if (file != null) {
                    val status = AppUpdater.launchApkInstaller(context, file)
                    if (status == InstallLaunchStatus.INVALID_APK) {
                        runCatching { file.delete() }
                        uiState.update {
                            it.copy(
                                installLaunchStatus = status,
                                updateProgress = UpdateDownloadProgress()
                            )
                        }
                    } else {
                        uiState.update { it.copy(installLaunchStatus = status) }
                    }
                }
            }
        }
    }

    fun bypassSignatureAndInstall(context: Context) {
        if (!BuildConfig.DEBUG) return
        val file = uiState.value.updateProgress.downloadedFile ?: return
        if (!file.exists()) return
        val status = AppUpdater.launchApkInstaller(
            context = context,
            apkFile = file,
            bypassSignatureCheck = BuildConfig.DEBUG
        )
        uiState.update { it.copy(installLaunchStatus = status) }
    }
}
