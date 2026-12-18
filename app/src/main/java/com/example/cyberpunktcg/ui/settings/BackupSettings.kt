package com.example.cyberpunktcg.ui.settings

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.local.collection.*
import kotlinx.coroutines.*

internal class BackupModel(app: Application) : AndroidViewModel(app) {
    private val database = CollectionDatabase.get(app)
    private val resolver = app.contentResolver
    private val repository = CollectionRepository(app)
    var pending by mutableStateOf<PlayerBackup?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableIntStateOf(0)
        private set

    private fun perform(action: suspend () -> Int) {
        if (busy) return
        busy = true
        message = 0
        viewModelScope.launch {
            try {
                message = action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: MissingBackupCard) {
                message = R.string.backup_unknown
            } catch (_: Exception) {
                message = R.string.backup_error
            } finally {
                busy = false
            }
        }
    }

    fun export(uri: Uri) = perform {
        withContext(Dispatchers.IO) {
            val bytes = database.exportBackup()
            checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }
        R.string.backup_saved
    }

    fun preview(uri: Uri) = perform {
        pending = withContext(Dispatchers.IO) {
            repository.loadCatalog()
            val bytes = checkNotNull(resolver.openInputStream(uri)).use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16384)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(out.size() + count <= BACKUP_LIMIT)
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
            database.readBackup(bytes)
        }
        0
    }

    fun cancel() { pending = null }

    fun restore() {
        val backup = pending ?: return
        pending = null
        perform {
            database.restoreBackup(backup)
            com.example.cyberpunktcg.ui.scanner.cleanReview(getApplication())
            R.string.backup_restored
        }
    }
}

@Composable
internal fun BackupSettings(model: BackupModel = viewModel()) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::preview) }
    HorizontalDivider()
    Text(stringResource(R.string.backup_heading), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.backup_explain), style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton(
        onClick = { export.launch("tcg-companion-${System.currentTimeMillis()}.json") },
        enabled = !model.busy, modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.backup_save)) }
    OutlinedButton(
        onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        enabled = !model.busy, modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.backup_open)) }
    if (model.busy) LinearProgressIndicator()
    if (model.message != 0) Text(stringResource(model.message))
    model.pending?.let { backup ->
        AlertDialog(
            onDismissRequest = model::cancel,
            title = { Text(stringResource(R.string.replace_title)) },
            text = { Text(stringResource(R.string.replace_info,
                backup.quantities.sumOf { it.quantity.toLong() } + backup.unassigned.sumOf { it.quantity.toLong() }, backup.decks.size)) },
            dismissButton = { TextButton(model::cancel) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { Button(model::restore) { Text(stringResource(R.string.replace_all)) } },
        )
    }
}
