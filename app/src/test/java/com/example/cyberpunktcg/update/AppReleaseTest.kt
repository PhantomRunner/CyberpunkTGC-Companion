package com.example.cyberpunktcg.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

class AppReleaseTest {
    @get:Rule val folder = TemporaryFolder()

    private val apkUrl = "https://github.com/owner/app/releases/download/v1.2.0/app-release.apk"

    private fun json(tag: String = "v1.2.0", url: String = apkUrl, extra: String = "") =
        """{"tag_name":"$tag","draft":false$extra,"assets":[
            {"name":"app-release.apk.sha256","size":5,"browser_download_url":"$apkUrl.sha256"},
            {"name":"app-release.apk","size":10,"digest":"sha256:AB","browser_download_url":"$url"}]}"""

    @Test fun readsTheApkOfAStableRelease() {
        assertEquals(AppRelease("1.2.0", apkUrl, 10, "ab"), parseRelease(json(), "owner"))
        // The repository was renamed after this version was installed.
        val renamed = apkUrl.replace("/app/", "/new-name/")
        assertEquals(renamed, parseRelease(json(url = renamed), "owner")?.url)
    }

    @Test fun ignoresOtherReleasesAndForeignFiles() {
        assertNull(parseRelease(json(tag = "v1.2.0-rc.1"), "owner"))
        assertNull(parseRelease(json(tag = "../evil"), "owner"))
        assertNull(parseRelease(json(url = "https://example.test/app-release.apk"), "owner"))
        assertNull(parseRelease(json(url = apkUrl.replace("/owner/", "/owner-2/")), "owner"))
        assertNull(parseRelease(json(extra = ",\"prerelease\":true"), "owner"))
        assertNull(parseRelease("""{"tag_name":"v1.2.0","assets":[]}""", "owner"))
    }

    @Test fun comparesVersionsByNumber() {
        assertTrue(isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(isNewerVersion("2", "1.9"))
        assertTrue(isNewerVersion("1.0.1", "1.0"))
        assertTrue(isNewerVersion("1.2.0", "1.2.0-rc.1"))
        assertFalse(isNewerVersion("1.1.0", "1.2.0-rc.1"))
        assertFalse(isNewerVersion("1.0.0", "1.0"))
        assertFalse(isNewerVersion("0.9", "1.0.0"))
        assertFalse(isNewerVersion("latest", "1.0"))
    }

    @Test fun downloadIsCheckedAgainstSizeAndChecksum() = runBlocking {
        val body = ByteArray(200_000) { it.toByte() }
        val hash = MessageDigest.getInstance("SHA-256").digest(body).toHexString()
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { socket ->
                    val request = socket.getInputStream().bufferedReader()
                    while (request.readLine().isNotEmpty()) Unit
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
        try {
            val source = GitHubReleases("owner", "app")
            val good = AppRelease("2.0", "http://127.0.0.1:${server.localPort}/a.apk", body.size.toLong(), hash)
            val target = File(folder.root, "good.apk")
            var progress = 0
            source.download(good, target) { progress = it }
            assertArrayEquals(body, target.readBytes())
            assertEquals(100, progress)
            val bad = File(folder.root, "bad.apk")
            for (wrong in listOf(good.copy(sha256 = "00"), good.copy(size = 10), good.copy(size = 300_000))) {
                assertTrue(runCatching { source.download(wrong, bad) {} }.exceptionOrNull() is IOException)
                assertFalse(bad.exists() || File(folder.root, "bad.apk.part").exists())
            }
        } finally {
            server.close()
        }
    }
}
