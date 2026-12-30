package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.common.AppInfo
import com.blez.caloriestracker.core.datastore.UserPreferencesDataSource
import com.blez.caloriestracker.core.domain.repository.UpdateRepository
import com.blez.caloriestracker.core.model.ReleaseInfo
import com.blez.caloriestracker.core.network.github.GitHubApi
import javax.inject.Inject

internal class UpdateRepositoryImpl @Inject constructor(
    private val api: GitHubApi,
    private val appInfo: AppInfo,
    private val prefs: UserPreferencesDataSource,
) : UpdateRepository {
    override suspend fun latestRelease(): Result<ReleaseInfo> = runCatching {
        val (owner, repo) = appInfo.githubRepo.split('/', limit = 2)
        val dto = api.latestRelease(owner, repo)
        val apk = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        val sha = dto.assets.firstOrNull { it.name.endsWith(".sha256", ignoreCase = true) }
        ReleaseInfo(
            tag = dto.tagName,
            name = dto.name ?: dto.tagName,
            notes = dto.body.orEmpty(),
            apkUrl = apk?.downloadUrl,
            sha256Url = sha?.downloadUrl,
            htmlUrl = dto.htmlUrl,
        )
    }

    override suspend fun lastCheckEpochMs(): Long = prefs.lastUpdateCheck()
    override suspend fun setLastCheck(epochMs: Long) { prefs.setLastUpdateCheck(epochMs) }
}
