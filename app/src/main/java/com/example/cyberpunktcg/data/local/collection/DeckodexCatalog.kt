package com.example.cyberpunktcg.data.local.collection

import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import org.json.JSONObject

internal const val DECKODEX_CARDS = "https://deckodex.com/api/v1/cyberpunk/cards"
internal const val DECKODEX_ART = "https://img.deckodex.com/"
private val artName = Regex("[A-Za-z0-9_-]{1,140}\\.webp")
internal fun originalUrl(path: String?): String? = path?.substringAfter("card-images/", "")
    ?.takeIf { artName.matches(it) }?.let { DECKODEX_ART + it }

// The parent cardNumber is the playable card. cardId on a print identifies one edition.
internal fun parseDeckodex(root: JSONObject): CollectionCatalog {
    require(root.getString("game") == "cyberpunk" && root.getString("version") == "v1")
    val rows = root.getJSONArray("cards")
    require(rows.length() in 1..20000 && rows.length() == root.getInt("count"))
    val sets = linkedMapOf<String, CardSetEntity>()
    val printings = mutableListOf<CardPrintingEntity>()
    val cards = List(rows.length()) { i ->
        val row = rows.getJSONObject(i)
        val id = row.requiredString("cardNumber")
        val title = row.requiredString("name")
        val prints = row.getJSONArray("prints")
        require(prints.length() > 0)
        repeat(prints.length()) { j ->
            val print = prints.getJSONObject(j)
            val printId = print.requiredString("cardId")
            val setName = print.requiredString("setName")
            val code = print.requiredString("setCode")
            val set = code + if (setName.endsWith(" (Beta)")) "-beta" else ""
            val info = CardSetEntity(set, setName, "en")
            require(sets.getOrPut(set) { info } == info)
            val url = print.requiredString("imageUrl")
            require(url.startsWith(DECKODEX_ART))
            val path = "card-images/" + url.removePrefix(DECKODEX_ART)
            require(originalUrl(path) == url)
            printings += CardPrintingEntity(
                printId, id, set, printId, print.optionalString("rarity"), null, path,
            )
        }
        val traits = row.optJSONArray("traits")
        CardEntity(
            id, title.substringBefore(": "), title.substringAfter(": ", ""),
            CardType.valueOf(row.requiredString("type").uppercase()),
            CardColor.valueOf(row.requiredString("color").uppercase()),
            row.stat("cost"), row.stat("power"), row.stat("ram"),
            List(traits?.length() ?: 0) { traits!!.getString(it) },
            if (row.isNull("isEddiable")) null else row.getBoolean("isEddiable"),
            null, row.optionalString("effect").orEmpty(),
        )
    }
    require(cards.distinctBy { it.id }.size == cards.size)
    require(printings.distinctBy { it.id }.size == printings.size)
    return CollectionCatalog(sets.values.toList(), cards, printings)
}

// An incomplete response or reassigned ID must not take away cards or relabel owned copies.
internal fun CollectionCatalog.validateAgainst(previous: List<CollectionPrinting>) {
    val editions = printings.associateBy { it.id }
    val parents = cards.associateBy { it.id }
    for (old in previous) {
        val next = requireNotNull(editions[old.printing.id])
        require(next.cardId == old.card.id && next.setId == old.cardSet.id)
        val card = requireNotNull(parents[next.cardId])
        require(card.name == old.card.name && card.subtitle == old.card.subtitle && card.type == old.card.type)
    }
}
