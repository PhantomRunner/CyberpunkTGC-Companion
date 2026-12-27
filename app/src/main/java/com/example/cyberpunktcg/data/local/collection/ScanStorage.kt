package com.example.cyberpunktcg.data.local.collection

import androidx.room.withTransaction
import com.example.cyberpunktcg.data.local.decks.deckCatalog
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem
import com.example.cyberpunktcg.domain.*
import org.json.JSONArray
import org.json.JSONObject

private fun Deck.json() = JSONObject().put("id", id).put("name", name)
    .put("legends", JSONArray(legendIds)).put("items", items.itemsJson()).put("side", sideboard.itemsJson())

private fun JSONArray.strings() = List(length()) { getString(it) }
private fun JSONObject.deck(): Deck {
    fun items(key: String) = getJSONArray(key).let { rows ->
        List(rows.length()) { i ->
            val item = rows.getJSONObject(i)
            DeckItem(item.getString("cardId"), item.getInt("quantity"))
        }
    }
    return Deck(getString("id"), getString("name"), getJSONArray("legends").strings(), items("items"), items("side"))
}

internal fun ScanStack.record(): ScanSessionEntity {
    val json = JSONObject().put("target", target.name).put("deck", deckId).put("name", name)
        .put("mode", mode.name).put("draft", draft?.json()).put("saved", saved?.json())
        .put("lines", JSONArray(lines.map {
            JSONObject().put("key", it.key).put("card", it.cardId).put("edition", it.printingId)
                .put("quantity", it.quantity).put("suggestions", JSONArray(it.suggestions)).put("photo", it.photo)
        }))
    return ScanSessionEntity(token, json.toString())
}

internal fun ScanSessionEntity.decodeStack(): ScanStack {
    val json = JSONObject(payload)
    val rows = json.getJSONArray("lines")
    return ScanStack(
        target = ScanTarget.valueOf(json.getString("target")),
        deckId = json.opt("deck") as? String,
        name = json.getString("name"),
        mode = StockMode.valueOf(json.getString("mode")),
        token = token,
        draft = json.optJSONObject("draft")?.deck(),
        saved = json.optJSONObject("saved")?.deck(),
        lines = List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            ScanLine(row.opt("card") as? String, row.opt("edition") as? String, row.getInt("quantity"),
                row.getJSONArray("suggestions").strings(), row.opt("photo") as? String, row.getString("key"))
        },
    )
}

// Session consumption, ownership and deck changes either all succeed or all roll back.
internal suspend fun CollectionDatabase.confirmStack(
    stack: ScanStack,
    expected: ScanPlan,
    savedDeck: Deck?,
    source: Deck?,
) = withTransaction {
    val dao = collectionDao()
    check(dao.session()?.decodeStack() == stack)
    check(dao.endSession(stack.token) == 1)
    val catalog = deckCatalog(dao.allPrintings())
    val ids = catalog.cards.map { it.id }.toSet()
    require(stack.lines.isNotEmpty() && stack.lines.all { it.cardId in ids && it.quantity in 1..999 })
    if (stack.target == ScanTarget.MAIN || stack.target == ScanTarget.SIDE) {
        require(source != null && source.id == stack.deckId)
        val current = deckDao().allDecks().single { it.deck.id == stack.deckId }.toDeck()
        check(current == savedDeck)
    }
    val result = stack.plan(catalog.cards, catalog.ownedQuantities, source)
    check(result == expected)
    require(result.added > 0 || result.stocked > 0)
    if (result.added > 0) {
        val deck = requireNotNull(result.deck)
        if (stack.target == ScanTarget.NEW) deckDao().insertWithCards(deck, System.currentTimeMillis())
        else check(deckDao().saveDeck(deck))
    }
    for (row in result.stock) {
        val cardId = requireNotNull(row.cardId)
        if (row.printingId != null) {
            require(dao.cardOf(row.printingId) == cardId)
            check(dao.changeQuantity(row.printingId, row.quantity))
        } else {
            val total = (dao.unassignedCount(cardId) ?: 0).toLong() + row.quantity
            require(total <= Int.MAX_VALUE)
            dao.putUnassigned(UnassignedEntity(cardId, total.toInt()))
        }
    }
}
