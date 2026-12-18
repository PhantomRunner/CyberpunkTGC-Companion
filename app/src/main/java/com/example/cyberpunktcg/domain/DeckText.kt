package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem

private val heading = Regex("""(Legends|Main|Легенды|Основные)(?:\s*\(\d+\))?:?""", RegexOption.IGNORE_CASE)
private val entry = Regex("""(\d{1,4})(?:\s*[xX×хХ]\s*|\s+)(.+)""")
private val suffix = Regex("""\s+\[([^\[\]]+)]$""")

internal data class ImportIssue(val line: Int, val text: String, val choices: List<Card> = emptyList())
internal data class ImportPreview(val deck: Deck, val issues: List<ImportIssue>, val checks: DeckValidation) {
    val canSave: Boolean get() = issues.isEmpty() && checks.copyWarnings.isEmpty() &&
        checks.duplicateLegendNames.isEmpty() && deck.legendIds.size <= 3 &&
        (deck.items.isNotEmpty() || deck.legendIds.isNotEmpty()) && deck.name.isNotBlank()
}

internal fun previewDeck(
    input: String, cards: List<Card>, owned: Map<String, Int>, defaultName: String,
): ImportPreview {
    val issues = mutableListOf<ImportIssue>()
    val legends = mutableListOf<String>()
    val quantities = linkedMapOf<String, Int>()
    val byId = cards.associateBy { it.id }
    val lines = input.lines().withIndex().filter { it.value.isNotBlank() }
    // A native share has a blank line after the title, even when it starts with a number.
    val hasTitle = lines.size >= 2 && heading.matches(lines[1].value.trim()) &&
        (lines[1].index > lines[0].index + 1 ||
            (!entry.matches(lines[0].value.trim()) && !heading.matches(lines[0].value.trim())))
    val title = if (hasTitle) lines.first().value.trim() else defaultName
    var section: Boolean? = null
    for ((i, raw) in lines.drop(if (hasTitle) 1 else 0)) {
        val text = raw.trim()
        val group = heading.matchEntire(text)?.groupValues?.get(1)
        if (group != null) {
            section = group.equals("Legends", true) || group.equals("Легенды", true)
            continue
        }
        if (section != null && text.equals("None", true)) continue
        val row = entry.matchEntire(text)
        val quantity = row?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if (row == null || quantity !in 1..999) {
            issues += ImportIssue(i, text)
            continue
        }
        val label = row.groupValues[2].trim()
        val id = suffix.find(label)?.groupValues?.get(1)
        val name = label.replace(suffix, "").replace(" — ", ": ")
        fun labelMatches(card: Card) = card.id.equals(name, true) || card.name.equals(name, true) ||
            (card.name + ": " + card.subtitle).equals(name, true)
        val matches = if (id != null) listOfNotNull(byId[id]?.takeIf { labelMatches(it) })
            else cards.filter { labelMatches(it) }
        val card = matches.singleOrNull()
        if (card == null) {
            issues += ImportIssue(i, text, matches)
            continue
        }
        val legend = card.type == CardType.LEGEND
        if ((section != null && section != legend) || (legend && (quantity != 1 || legends.size >= 3))) {
            issues += ImportIssue(i, text)
        } else if (legend) {
            legends += card.id
        } else {
            quantities[card.id] = (quantities[card.id] ?: 0) + quantity
        }
    }
    val draft = Deck("", title, legends, quantities.map { DeckItem(it.key, it.value) })
    return ImportPreview(draft, issues, validateDeck(draft, cards, owned))
}
