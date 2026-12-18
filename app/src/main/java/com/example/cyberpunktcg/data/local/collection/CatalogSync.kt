package com.example.cyberpunktcg.data.local.collection

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.cyberpunktcg.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal const val ASSET_ART = "collection/card-images"
private val updateLock = Mutex()

// Only the documented endpoint and allowlisted WebP filenames are requested.
private suspend fun download(url: String): ByteArray {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 12_000
        connection.readTimeout = 20_000
        check(connection.responseCode == 200)
        return connection.inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 8_000_000)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    } finally {
        connection.disconnect()
    }
}

private fun storeThumbnail(file: File, data: ByteArray) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    require(bounds.outMimeType == "image/webp" && bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096)
    val opts = BitmapFactory.Options().apply {
        while (bounds.outWidth / inSampleSize.coerceAtLeast(1) > 512) {
            inSampleSize = inSampleSize.coerceAtLeast(1) * 2
        }
    }
    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size, opts))
    val temp = File.createTempFile("update", ".tmp", file.parentFile)
    try {
        temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
        check(temp.renameTo(file))
    } finally {
        temp.delete()
        bitmap.recycle()
    }
}

// Install new files before committing Room. Never overwrite the active snapshot on failure.
internal suspend fun updateCatalog(context: Context): Int = withContext(Dispatchers.IO) {
    check(!BuildConfig.SAMPLE_CATALOG)
    updateLock.withLock {
        val dao = CollectionDatabase.get(context).collectionDao()
        CollectionRepository(context, dao).loadCatalog()
        val previous = dao.allPrintings()
        val data = download(DECKODEX_CARDS)
        val catalog = parseDeckodex(JSONObject(data.decodeToString()))
        catalog.validateAgainst(previous)
        val bundled = context.assets.list(ASSET_ART).orEmpty().toSet()
        val dir = File(context.filesDir, "card-images").apply { mkdirs() }
        for (path in catalog.printings.mapNotNull { it.imagePath }.distinct()) {
            val name = path.substringAfterLast('/')
            val file = File(dir, name)
            if (name !in bundled && !file.exists()) {
                storeThumbnail(file, download(requireNotNull(originalUrl(path))))
            }
        }
        val hash = MessageDigest.getInstance("SHA-256").digest(data).toHexString()
        dao.applyUpdate(catalog, hash)
        catalog.cards.size
    }
}
