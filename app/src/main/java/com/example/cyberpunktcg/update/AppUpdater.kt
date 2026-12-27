package com.example.cyberpunktcg.update

import android.content.Context
import com.example.cyberpunktcg.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val CHECK_ON_OPEN_AFTER_MS = 12L * 60 * 60 * 1000

internal enum class UpdateStep { IDLE, CHECKING, CURRENT, DOWNLOADING, READY, INSTALLING, NO_CONNECTION, REJECTED, FAILED }

internal data class UpdateState(
    val step: UpdateStep = UpdateStep.IDLE,
    val version: String? = null,
    val percent: Int = 0,
) {
    val busy get() = step == UpdateStep.CHECKING || step == UpdateStep.DOWNLOADING || step == UpdateStep.INSTALLING
}

// BACKGROUND installs by itself. CHECK only downloads so the player can choose when to install.
internal enum class UpdateRequest { BACKGROUND, CHECK, INSTALL }

// Find, download and install newer releases of this app.
internal class AppUpdater(
    private val directory: File,
    private val installedVersion: String,
    private val releases: ReleaseSource,
    private val installer: UpdateInstaller,
    private val memory: UpdateMemory,
) {
    private val mutableState = MutableStateFlow(UpdateState())
    val state = mutableState.asStateFlow()
    private val running = Mutex()

    // An open screen can hold unsaved deck edits even while another app is in front.
    @Volatile var openScreens = 0
    @Volatile var visibleScreens = 0

    val checkOverdue get() = System.currentTimeMillis() - memory.lastCheck > CHECK_ON_OPEN_AFTER_MS

    // Remember a finished download after a restart and delete files that are already installed.
    suspend fun restore() = withContext(Dispatchers.IO) {
        if (!running.tryLock()) return@withContext
        try {
            val files = directory.listFiles().orEmpty().toList()
            val ready = files.filter { it.extension == "apk" && isNewerVersion(it.nameWithoutExtension, installedVersion) }
            (files - ready.toSet()).forEach { it.delete() }
            ready.firstOrNull()?.let {
                mutableState.compareAndSet(UpdateState(), UpdateState(UpdateStep.READY, it.nameWithoutExtension))
            }
        } finally {
            running.unlock()
        }
    }

    // Return true if a background request should be repeated soon.
    suspend fun update(request: UpdateRequest): Boolean {
        if (!running.tryLock()) return false
        val before = mutableState.value
        try {
            mutableState.value = UpdateState(UpdateStep.CHECKING, before.version)
            return run(request)
        } catch (e: CancellationException) {
            mutableState.value = before
            throw e
        } catch (_: IOException) {
            mutableState.value = UpdateState(UpdateStep.NO_CONNECTION)
            return request == UpdateRequest.BACKGROUND
        } catch (_: Exception) {
            mutableState.value = UpdateState(UpdateStep.FAILED)
            return false
        } finally {
            running.unlock()
        }
    }

    private suspend fun run(request: UpdateRequest): Boolean {
        val release = releases.latest()
        memory.lastCheck = System.currentTimeMillis()
        if (release == null || !isNewerVersion(release.version, installedVersion)) {
            withContext(Dispatchers.IO) { directory.deleteRecursively() }
            mutableState.value = UpdateState(UpdateStep.CURRENT)
            return false
        }
        val rejected = UpdateState(UpdateStep.REJECTED, release.version)
        if (request == UpdateRequest.BACKGROUND && memory.rejectedFile == release.fileKey) {
            // Do not download the same unsuitable file every day.
            mutableState.value = rejected
            return false
        }
        val apk = File(directory, "${release.version}.apk")
        if (apk.length() != release.size) {
            mutableState.value = UpdateState(UpdateStep.DOWNLOADING, release.version)
            withContext(Dispatchers.IO) {
                directory.deleteRecursively()
                if (!directory.mkdirs()) throw IOException("Cannot save the update")
            }
            releases.download(release, apk) {
                mutableState.value = UpdateState(UpdateStep.DOWNLOADING, release.version, it)
            }
        }
        if (!installer.accepts(apk)) {
            withContext(Dispatchers.IO) { apk.delete() }
            memory.rejectedFile = release.fileKey
            mutableState.value = rejected
            return false
        }
        val ready = UpdateState(UpdateStep.READY, release.version)
        mutableState.value = ready
        if (request == UpdateRequest.CHECK) return false
        if (request == UpdateRequest.BACKGROUND) {
            if (!installer.unattended) return false
            if (openScreens > 0) return true
        }
        mutableState.value = ready.copy(step = UpdateStep.INSTALLING)
        installer.install(apk)
        return false
    }

    fun onInstallResult(result: InstallResult) {
        val version = mutableState.value.version
        mutableState.value = when (result) {
            InstallResult.SUCCESS -> UpdateState(UpdateStep.CURRENT)
            InstallResult.WAITING -> UpdateState(UpdateStep.READY, version)
            InstallResult.UNSUITABLE -> UpdateState(UpdateStep.REJECTED, version)
            InstallResult.FAILED -> UpdateState(UpdateStep.FAILED, version)
        }
    }

    companion object {
        @Volatile private var instance: AppUpdater? = null

        // The screens, the daily job and the install receiver share one updater.
        fun get(context: Context): AppUpdater = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app ->
                AppUpdater(
                    directory = File(app.cacheDir, "updates"),
                    installedVersion = BuildConfig.VERSION_NAME,
                    releases = GitHubReleases(BuildConfig.UPDATE_OWNER, BuildConfig.UPDATE_REPOSITORY),
                    installer = PackageUpdateInstaller(app),
                    memory = UpdatePreferences(app),
                ).also { instance = it }
            }
        }
    }
}
