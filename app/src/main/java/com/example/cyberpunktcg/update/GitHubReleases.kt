package com.example.cyberpunktcg.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val MAX_RESPONSE_BYTES = 2_000_000

internal interface ReleaseSource {
    // Null means nothing suitable has been published yet.
    suspend fun latest(): AppRelease?

    // Leave a complete, checked file at target or throw IOException.
    suspend fun download(release: AppRelease, target: File, onProgress: (Int) -> Unit)
}

internal class GitHubReleases(private val owner: String, private val repository: String) : ReleaseSource {
    override suspend fun latest(): AppRelease? = withContext(Dispatchers.IO) {
        val connection = open("https://api.github.com/repos/$owner/$repository/releases/latest")
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub answers 404 until the first release is published.
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
            connection.requireSuccess()
            val body = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (body.size() + count > MAX_RESPONSE_BYTES) throw IOException("Response is too large")
                    body.write(buffer, 0, count)
                }
            }
            try {
                parseRelease(body.toString("UTF-8"), owner)
            } catch (e: JSONException) {
                throw IOException(e)
            }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(release: AppRelease, target: File, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val partial = File(target.parentFile, "${target.name}.part")
        val connection = open(release.url)
        try {
            connection.requireSuccess()
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > release.size) throw IOException("File is larger than announced")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        onProgress((total * 100 / release.size).toInt())
                    }
                }
            }
            if (total != release.size || (release.sha256 != null && digest.digest().toHexString() != release.sha256)) {
                throw IOException("File is damaged")
            }
            if (!partial.renameTo(target)) throw IOException("Cannot save the update")
        } finally {
            partial.delete()
            connection.disconnect()
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12_000
        readTimeout = 20_000
        // GitHub rejects requests without this header.
        setRequestProperty("User-Agent", "android-app-updater")
    }

    private fun HttpURLConnection.requireSuccess() {
        if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode")
    }
}
