package com.example.cyberpunktcg.ui.scanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.ui.components.LocalUndo
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.domain.*
import com.example.cyberpunktcg.ui.decks.DecksViewModel

internal fun Card.scanTitle() = listOf(name, subtitle).filter(String::isNotBlank).joinToString(": ")

@Composable
internal fun StackScreen(
    decks: DecksViewModel,
    single: () -> Unit,
    exit: () -> Unit,
    model: StackViewModel = viewModel(),
) {
    val context = LocalContext.current
    val current = model.stack
    val busy = model.busy || model.pending != 0
    var manual by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var unavailable by rememberSaveable { mutableStateOf(false) }
    val back: () -> Unit = {
        when {
            model.live -> model.review()
            manual -> manual = false
            !busy -> exit()
        }
    }
    BackHandler(onBack = back)
    val undo = LocalUndo.current
    LaunchedEffect(model.live) { undo?.dismiss() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back, enabled = !busy || model.live) {
                Text(stringResource(if (model.live) R.string.stack_review else R.string.back))
            }
            Text(stringResource(when {
                model.live -> R.string.live_stack
                current != null -> R.string.stack_review
                else -> R.string.scan_to
            }), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        if (model.error) Text(stringResource(R.string.stack_error), color = MaterialTheme.colorScheme.error)
        when {
            model.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            model.catalog.isEmpty() -> {
                Text(stringResource(R.string.collection_catalog_failed))
                Button(model::load, enabled = !busy) { Text(stringResource(R.string.collection_retry)) }
            }
            current == null -> StackSetup(decks, model, single) { manual = true }
            model.live -> LiveStack(model, decks, current, Modifier.weight(1f),
                onManual = { model.review(); manual = true },
                failed = { model.review(); unavailable = true })
            else -> {
                if (unavailable) Text(stringResource(R.string.camera_unavailable), color = MaterialTheme.colorScheme.error)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val saved = decks.findDeck(current.deckId)
                val existing = decks.editingDeck(current.deckId)
                val recovered = current.recoverableDraft(saved, existing)
                var restoreDraft by rememberSaveable(current.token, recovered) { mutableStateOf(false) }
                val source = if (restoreDraft && recovered != null) recovered else existing
                val plan = remember(current, decks.cards, decks.ownedQuantities, source) {
                    if (source == null && current.target in listOf(ScanTarget.MAIN, ScanTarget.SIDE)) null
                    else current.plan(decks.cards, decks.ownedQuantities, source)
                }
                StackReview(
                    current, model, decks, plan, Modifier.weight(1f), manual, { manual = it },
                    recoverable = recovered, useDraft = restoreDraft, toggleDraft = { restoreDraft = !restoreDraft },
                    discard = { discard = true },
                    resume = { unavailable = false; model.resume(it) },
                    confirm = {
                        if (plan != null) model.confirm(current, plan, saved, source) { updated ->
                            if (updated != null) decks.scannedDeckSaved(updated)
                            Toast.makeText(context, R.string.stack_applied, Toast.LENGTH_SHORT).show()
                            exit()
                        }
                    },
                )
            }
        }
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.stack_discard_title)) },
            text = { Text(stringResource(R.string.stack_discard_note)) },
            confirmButton = { TextButton({ discard = false; model.discard(exit) }) { Text(stringResource(R.string.stack_discard)) } },
            dismissButton = { TextButton({ discard = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun StackSetup(decks: DecksViewModel, model: StackViewModel, single: () -> Unit, manual: () -> Unit) {
    var target by rememberSaveable { mutableStateOf(ScanTarget.STASH) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    val existing = target == ScanTarget.MAIN || target == ScanTarget.SIDE
    val deck = if (existing) decks.editingDeck(selected) else null
    val ready = !model.busy && !decks.isSaving && (!existing || deck?.name?.isNotBlank() == true) &&
        (target != ScanTarget.NEW || name.isNotBlank())
    fun start(camera: Boolean) {
        if (!camera) manual()
        val saved = decks.findDeck(deck?.id)
        model.start(ScanStack(target, deck?.id, name.trim(),
            draft = deck?.takeIf { it != saved }, saved = saved), camera)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScanTarget.entries.forEach { option ->
                FilterChip(target == option, { target = option }, label = {
                    Text(stringResource(when (option) {
                        ScanTarget.STASH -> R.string.scan_stash
                        ScanTarget.NEW -> R.string.scan_new
                        ScanTarget.MAIN -> R.string.scan_existing
                        ScanTarget.SIDE -> R.string.scan_side
                    }))
                })
            }
        }
        if (target == ScanTarget.NEW) {
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.deck_name)) })
        }
        if (existing) {
            if (decks.decks.isEmpty()) Text(stringResource(R.string.scan_create_first))
            for (saved in decks.decks) {
                val draft = decks.editingDeck(saved.id) ?: saved
                FilterChip(selected == saved.id, { selected = saved.id }, label = {
                    Text("${draft.name} · ${draft.mainCardCount} + ${draft.sideCount}/7")
                })
            }
        }
        Text(stringResource(R.string.stack_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ start(true) }, Modifier.fillMaxWidth(), enabled = ready) { Text(stringResource(R.string.live_stack)) }
        OutlinedButton({ start(false) }, Modifier.fillMaxWidth(), enabled = ready) {
            Text(stringResource(R.string.scanner_find_manually))
        }
        HorizontalDivider()
        TextButton(single, enabled = !model.busy) { Text(stringResource(R.string.single_stash)) }
    }
}

@Composable
private fun LiveStack(
    model: StackViewModel, decks: DecksViewModel, current: ScanStack,
    modifier: Modifier, onManual: () -> Unit, failed: () -> Unit,
) {
    val context = LocalContext.current
    val camera = Manifest.permission.CAMERA
    fun allowed() = ContextCompat.checkSelfPermission(context, camera) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LifecycleResumeEffect(context) {
        granted = allowed()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { if (!granted) request.launch(camera) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!granted) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.camera_permission_message))
                Button({ request.launch(camera) }) { Text(stringResource(R.string.camera_grant_access)) }
                TextButton({
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                }) { Text(stringResource(R.string.camera_open_settings)) }
                TextButton(onManual) { Text(stringResource(R.string.scanner_find_manually)) }
            }
            return@Column
        }
        val count = current.lines.filter { it.cardId != null }.sumOf { it.quantity }
        Text(stringResource(R.string.stack_status, count, current.lines.count { it.cardId == null }),
            style = MaterialTheme.typography.titleMedium)
        StackCamera(Modifier.fillMaxWidth().weight(1f), model, failed)
        val last = current.lines.lastOrNull()
        val known = decks.findCard(last?.cardId)
        Text(when {
            model.pending > 0 -> stringResource(R.string.scanner_ocr_reading)
            last == null || model.retryKey != null -> stringResource(R.string.camera_align_card)
            else -> known?.scanTitle() ?: stringResource(R.string.stack_set_aside)
        }, color = if (last != null && known == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            maxLines = 2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ if (last != null) model.replace(last.key, null) },
                enabled = last != null && model.pending == 0 && !model.busy) { Text(stringResource(R.string.undo_scan)) }
            Button(model::review) { Text(stringResource(R.string.stack_review)) }
        }
    }
}
