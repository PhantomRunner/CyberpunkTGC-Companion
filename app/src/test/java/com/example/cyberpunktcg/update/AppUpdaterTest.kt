package com.example.cyberpunktcg.update

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppUpdaterTest {
    @get:Rule val folder = TemporaryFolder()
    private val directory by lazy { File(folder.root, "updates") }
    private var release: AppRelease? = AppRelease("1.3.0", "https://example.test/app.apk", 3, "aa")
    private var online = true
    private var downloads = 0
    private var installs = 0
    private var accepted = true
    private var silent = true
    private var beforeDownload: suspend () -> Unit = {}
    private val memory = object : UpdateMemory {
        override var automatic = true
        override var lastCheck = 0L
        override var rejectedFile: String? = null
    }
    private lateinit var updater: AppUpdater

    @Before fun create() {
        updater = AppUpdater(
            directory,
            "1.2.0",
            object : ReleaseSource {
                override suspend fun latest() = if (online) release else throw IOException()
                override suspend fun download(release: AppRelease, target: File, onProgress: (Int) -> Unit) {
                    beforeDownload()
                    downloads++
                    target.writeText("apk")
                }
            },
            object : UpdateInstaller {
                override val unattended get() = silent
                override suspend fun accepts(apk: File) = accepted
                override suspend fun install(apk: File) { installs++ }
            },
            memory,
        )
    }

    @Test fun backgroundUpdateWaitsUntilEveryScreenIsClosed() = runTest {
        updater.openScreens = 1
        assertTrue(updater.update(UpdateRequest.BACKGROUND))
        assertEquals(UpdateState(UpdateStep.READY, "1.3.0"), updater.state.value)
        assertEquals(0, installs)
        updater.openScreens = 0
        assertFalse(updater.update(UpdateRequest.BACKGROUND))
        assertEquals(1, installs)
        // The finished download is reused.
        assertEquals(1, downloads)
    }

    @Test fun manualCheckInstallsOnlyWhenAsked() = runTest {
        updater.openScreens = 1
        updater.update(UpdateRequest.CHECK)
        assertEquals(UpdateStep.READY, updater.state.value.step)
        assertEquals(0, installs)
        updater.update(UpdateRequest.INSTALL)
        assertEquals(1, installs)
    }

    @Test fun backgroundUpdateWaitsForThePlayerWhenAndroidMustAsk() = runTest {
        silent = false
        assertFalse(updater.update(UpdateRequest.BACKGROUND))
        assertEquals(UpdateStep.READY, updater.state.value.step)
        assertEquals(0, installs)
    }

    @Test fun unsuitableFileIsNotDownloadedEveryDay() = runTest {
        accepted = false
        updater.update(UpdateRequest.BACKGROUND)
        updater.update(UpdateRequest.BACKGROUND)
        assertEquals(1, downloads)
        assertEquals(UpdateStep.REJECTED, updater.state.value.step)
        // The file was replaced in the same release.
        accepted = true
        release = release?.copy(sha256 = "bb")
        updater.update(UpdateRequest.BACKGROUND)
        assertEquals(1, installs)
    }

    @Test fun nothingNewerOrNoConnectionLeavesTheAppAlone() = runTest {
        for (current in listOf(null, release?.copy(version = "1.2.0"), release?.copy(version = "1.1.9"))) {
            release = current
            assertFalse(updater.update(UpdateRequest.BACKGROUND))
            assertEquals(UpdateStep.CURRENT, updater.state.value.step)
        }
        online = false
        assertTrue(updater.update(UpdateRequest.BACKGROUND))
        assertFalse(updater.update(UpdateRequest.CHECK))
        assertEquals(UpdateStep.NO_CONNECTION, updater.state.value.step)
        assertEquals(0, downloads + installs)
    }

    @Test fun onlyOneUpdateRunsAndCancellingRestoresTheState() = runTest {
        beforeDownload = { CompletableDeferred<Unit>().await() }
        val job = launch { updater.update(UpdateRequest.CHECK) }
        yield()
        assertEquals(UpdateStep.DOWNLOADING, updater.state.value.step)
        assertFalse(updater.update(UpdateRequest.INSTALL))
        job.cancel()
        job.join()
        assertEquals(UpdateState(), updater.state.value)
    }

    @Test fun finishedDownloadIsRememberedAndOldFilesAreDeleted() = runTest {
        directory.mkdirs()
        val old = File(directory, "1.2.0.apk").apply { writeText("x") }
        val partial = File(directory, "1.3.0.apk.part").apply { writeText("x") }
        File(directory, "1.2.5.apk").writeText("x")
        updater.restore()
        assertFalse(old.exists() || partial.exists())
        assertEquals(UpdateState(UpdateStep.READY, "1.2.5"), updater.state.value)
    }

    @Test fun closingTheSystemDialogKeepsTheUpdateReady() = runTest {
        updater.update(UpdateRequest.INSTALL)
        assertEquals(UpdateStep.INSTALLING, updater.state.value.step)
        updater.onInstallResult(InstallResult.WAITING)
        assertEquals(UpdateState(UpdateStep.READY, "1.3.0"), updater.state.value)
        updater.onInstallResult(InstallResult.UNSUITABLE)
        assertEquals(UpdateState(UpdateStep.REJECTED, "1.3.0"), updater.state.value)
    }
}
