package com.blez.caloriestracker.feature.updates.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.AppInfo
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.SemVer
import com.blez.caloriestracker.core.domain.repository.UpdateRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.ReleaseInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

@HiltViewModel
internal class UpdatesViewModel @Inject constructor(
    private val repo: UpdateRepository,
    private val users: UserRepository,
    private val installer: UpdateInstaller,
    private val time: TimeProvider,
    val appInfo: AppInfo,
) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** App start: at most once a day, only if auto-check is on. Silent unless an update exists. */
    fun checkOnStart() = viewModelScope.launch {
        if (!users.settings.first().autoCheckUpdates) return@launch
        if (time.nowMs() - repo.lastCheckEpochMs() < DAY_MS) return@launch
        check(silent = true)
    }

    fun checkNow() = viewModelScope.launch { check(silent = false) }

    private suspend fun check(silent: Boolean) {
        if (!silent) _state.value = UpdateState.Checking
        repo.latestRelease()
            .onSuccess { r ->
                repo.setLastCheck(time.nowMs())
                _state.value = when {
                    SemVer.isNewer(r.tag, appInfo.versionName) && r.apkUrl != null -> UpdateState.Available(r)
                    silent -> UpdateState.Idle
                    else -> UpdateState.UpToDate
                }
            }
            .onFailure { e ->
                _state.value = if (silent) UpdateState.Idle else UpdateState.Failed(
                    if (e is retrofit2.HttpException && e.code() == 404) "No releases published yet." else "Couldn't reach GitHub. Check your connection.",
                )
            }
    }

    fun download(release: ReleaseInfo) = viewModelScope.launch {
        val url = release.apkUrl ?: return@launch
        _state.value = UpdateState.Downloading(release, 0f)
        runCatching {
            installer.download(url, release.sha256Url) { p -> _state.value = UpdateState.Downloading(release, p) }
        }.onSuccess { file ->
            _state.value = UpdateState.ReadyToInstall(release, file)
            install(file)
        }.onFailure { e ->
            _state.value = UpdateState.Failed(e.message ?: "Download failed")
        }
    }

    fun install(file: File) {
        if (!installer.canInstall()) installer.openInstallPermission() else installer.install(file)
    }

    fun dismiss() { _state.value = UpdateState.Idle }

    private companion object { const val DAY_MS = 24 * 60 * 60 * 1000L }
}
