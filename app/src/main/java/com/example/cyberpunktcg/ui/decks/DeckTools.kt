package com.example.cyberpunktcg.ui.decks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import kotlinx.coroutines.launch

@Composable
internal fun DeckTools(hasDecks: Boolean, toBuy: Int, open: (String) -> Unit) = Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { open("paste") }, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.paste_deck))
        }
        if (hasDecks) {
            OutlinedButton(onClick = { open("compare") }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.compare_decks))
            }
        }
    }
    if (hasDecks || toBuy > 0) {
        OutlinedButton(onClick = { open("shopping") }, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (toBuy > 0) stringResource(R.string.shopping_open, toBuy)
                else stringResource(R.string.shopping_title),
            )
        }
    }
}

@Composable
internal fun DeckComparison(model: DecksViewModel, close: () -> Unit) {
    var ids by rememberSaveable { mutableStateOf(listOf<String>()) }
    val selected = model.decks.filter { it.id in ids }
    val missing = model.missingFor(selected)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.compare_decks)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.compare_hint))
                model.decks.forEach { deck ->
                    val checked = deck.id in ids
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(checked, role = Role.Checkbox) {
                                ids = if (it) ids + deck.id else ids - deck.id
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked, null)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(deck.name, style = MaterialTheme.typography.titleSmall)
                            Text(deck.legendIds.mapNotNull { model.findCard(it)?.name }
                                .joinToString(" · ").ifEmpty { stringResource(R.string.deck_main_count, deck.mainCardCount) },
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (selected.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        if (missing.isEmpty()) stringResource(R.string.enough_cards)
                        else stringResource(R.string.missing_total, missing.sumOf { it.required - it.owned }),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    missing.forEach {
                        Text(stringResource(R.string.shortage_line, it.cardName, it.required, it.owned, it.required - it.owned))
                    }
                    if (missing.isNotEmpty()) AddToShopping(model.isListed(missing)) { model.addToShopping(missing) }
                }
            }
        },
        confirmButton = { TextButton(close) { Text(stringResource(R.string.back)) } },
    )
}

@Composable
internal fun PasteDeck(model: DecksViewModel, close: () -> Unit, open: (String) -> Unit) {
    val text = model.pendingImport
    var tooLong by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.import_title)
    val preview = model.previewImport(text, fallback)
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(stringResource(R.string.paste_deck)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.paste_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        tooLong = it.length > 24000 || it.count { c -> c == '\n' } > 400
                        if (!tooLong) model.pendingImport = it
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !busy, minLines = 4, maxLines = 7,
                    placeholder = {
                        val legend = model.legends.firstOrNull()
                        val unit = model.mainCards.firstOrNull()
                        fun label(card: com.example.cyberpunktcg.data.model.Card?) =
                            listOfNotNull(card?.name, card?.subtitle).filter { it.isNotBlank() }.joinToString(": ")
                        Text("# ${stringResource(R.string.import_title)}\n// Legends (1)\n1 ${label(legend)}\n// Main (3)\n3 ${label(unit)}")
                    },
                )
                if (tooLong) Text(stringResource(R.string.import_size), color = MaterialTheme.colorScheme.error)
                if (model.writeFailed) Text(stringResource(R.string.import_failed), color = MaterialTheme.colorScheme.error)
                if (text.isNotBlank()) {
                    TextButton(onClick = { model.pendingImport = ""; tooLong = false }, enabled = !busy) {
                        Text(stringResource(R.string.clear_search))
                    }
                    Text(preview.deck.name, style = MaterialTheme.typography.titleMedium)
                    if (preview.issues.isNotEmpty()) {
                        Text(stringResource(R.string.import_issues), color = MaterialTheme.colorScheme.error)
                    }
                    preview.issues.take(10).forEach { issue ->
                        Text("#${issue.line + 1} · ${issue.text.take(120)}")
                        issue.choices.forEach { card ->
                            TextButton(onClick = {
                                model.pendingImport = text.lines().mapIndexed { i, line ->
                                    if (i == issue.line) {
                                        val quantity = line.trim().takeWhile(Char::isDigit)
                                        val title = listOf(card.name, card.subtitle).filter(String::isNotBlank).joinToString(": ")
                                        if (issue.choices.count { it.name == card.name && it.subtitle == card.subtitle } == 1)
                                            "$quantity $title" else "$quantity $title [${card.id}]"
                                    } else line
                                }.joinToString("\n")
                            }) { Text("${card.name} ${card.subtitle} · ${card.numbers.firstOrNull()?.substringAfterLast('-')?.uppercase().orEmpty()}") }
                        }
                    }
                    Text(stringResource(R.string.missing_total, preview.checks.missingCount))
                    DeckValidationSummary(preview.checks)
                }
            }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            Button(
                enabled = preview.canSave && !tooLong && !busy,
                onClick = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            val deck = model.importDeck(text, fallback)
                            busy = false
                            if (deck != null) {
                                model.pendingImport = ""
                                open(deck.id)
                            }
                        }
                    }
                },
            ) { Text(stringResource(R.string.save_draft)) }
        },
    )
}
