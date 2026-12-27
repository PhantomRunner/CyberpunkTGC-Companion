package com.example.cyberpunktcg.ui.scanner

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cyberpunktcg.data.local.collection.*
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.domain.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.File

private fun reviewDir(context: Context) = File(context.cacheDir, "stack_review")

internal suspend fun cleanReview(context: Context, keep: ScanStack? = null) = withContext(Dispatchers.IO) {
    val names = keep?.lines?.mapNotNull { it.photo }.orEmpty().toSet()
    reviewDir(context).listFiles()?.filter { it.name !in names && it.extension == "jpg" }?.forEach { it.delete() }
}

internal class StackViewModel(app: Application) : AndroidViewModel(app) {
    private val db = CollectionDatabase.get(app)
    private val dao = db.collectionDao()
    private val queue = Mutex()
    private val reader = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull()
    private val directory = reviewDir(app)
    var catalog by mutableStateOf<List<CollectionPrinting>>(emptyList())
        private set
    var stack by mutableStateOf<ScanStack?>(null)
        private set
    var live by mutableStateOf(false)
        private set
    var retryKey by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf(false)
        private set
    var pending by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var restored by mutableStateOf(false)
        private set

    // Keep the photo of the last deleted row until another change, so Undo can bring it back.
    private var removed: ScanLine? = null

    init { load() }

    fun load() {
        loading = true
        operation {
            val ids = CollectionRepository(getApplication()).loadCatalog()
            catalog = dao.allPrintings().filter { ids == null || it.printing.id in ids }
            stack = dao.session()?.decodeStack()
            restored = stack != null
            cleanReview(getApplication(), stack)
            loading = false
        }
    }

    private fun operation(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        viewModelScope.launch {
            try {
                queue.withLock { task() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
                live = false
                loading = false
            } finally {
                busy = false
            }
        }
    }

    fun start(value: ScanStack, camera: Boolean) = operation {
        dao.startSession(value.record())
        removed = null
        stack = value
        restored = false
        if (camera) resume()
    }

    fun resume(key: String? = null) {
        retryKey = key
        live = true
        error = false
    }

    fun review() { live = false }

    private suspend fun store(next: ScanStack) {
        withContext(Dispatchers.IO) {
            check(dao.updateSession(next.token, next.record().payload) == 1)
        }
        stack = next
    }

    fun edit(transform: (ScanStack) -> ScanStack) = operation {
        val current = checkNotNull(stack)
        val hadPhotos = current.lines.any { it.photo != null } || removed?.photo != null
        val next = transform(current)
        store(next)
        if (hadPhotos) clean(next)
    }

    private suspend fun clean(next: ScanStack) =
        cleanReview(getApplication(), next.copy(lines = next.lines + listOfNotNull(removed)))

    fun remove(line: ScanLine) = edit { current ->
        removed = line
        current.copy(lines = current.lines.filterNot { it.key == line.key })
    }

    // Wait for a running save. The undo tap must not be lost.
    fun restore(token: String, line: ScanLine, index: Int) {
        viewModelScope.launch {
            snapshotFlow { busy }.first { !it }
            if (stack?.token != token) return@launch
            edit { current ->
                removed = null
                if (current.lines.any { it.key == line.key }) return@edit current
                current.copy(lines = current.lines.toMutableList().apply { add(index.coerceIn(0, size), line) })
            }
        }
    }

    fun replace(key: String, line: ScanLine?) = edit { current ->
        current.copy(lines = current.lines.mapNotNull { if (it.key == key) line else it })
    }

    fun photo(name: String): File = File(directory, File(name).name)

    // CameraX never waits for OCR. Keep the queue bounded and stop visibly on overload.
    fun frame(bitmap: Bitmap) {
        if (!live || stack == null || (retryKey != null && pending > 0)) {
            bitmap.recycle()
            return
        }
        if (pending >= 4) {
            bitmap.recycle()
            live = false
            error = true
            return
        }
        val replace = retryKey
        if (replace != null) live = false
        pending++
        viewModelScope.launch {
            try {
                queue.withLock {
                    val current = stack ?: return@withLock
                    val result = analyze(bitmap)
                    val rows = if (replace == null) current.lines + result else current.lines.map {
                        if (it.key == replace) result.copy(key = it.key) else it
                    }
                    val next = current.copy(lines = rows)
                    store(next)
                    if (replace != null) clean(next)
                    val tone = if (result.cardId == null) ToneGenerator.TONE_PROP_NACK else ToneGenerator.TONE_PROP_BEEP
                    tones?.startTone(tone, 130)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                live = false
                error = true
            } finally {
                bitmap.recycle()
                pending--
            }
        }
    }

    private suspend fun analyze(bitmap: Bitmap): ScanLine = withContext(Dispatchers.Default) {
        val text = try {
            withContext(NonCancellable) {
                reader.value.process(InputImage.fromBitmap(bitmap, 0)).await().text
            }
        } catch (_: Exception) {
            ""
        }
        val row = identifyScan(text, catalog)
        if (row.cardId != null) return@withContext row
        val file = photo(row.key + ".jpg")
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it)) }
        }
        row.copy(photo = file.name)
    }

    fun discard(done: () -> Unit) = operation {
        stack?.let { dao.endSession(it.token) }
        stack = null
        cleanReview(getApplication())
        done()
    }

    fun confirm(value: ScanStack, plan: ScanPlan, saved: Deck?, source: Deck?, done: (Deck?) -> Unit) = operation {
        db.confirmStack(value, plan, saved, source)
        stack = null
        cleanReview(getApplication())
        done(plan.deck.takeIf { plan.added > 0 })
    }

    override fun onCleared() {
        tones?.release()
        if (reader.isInitialized()) reader.value.close()
    }
}
