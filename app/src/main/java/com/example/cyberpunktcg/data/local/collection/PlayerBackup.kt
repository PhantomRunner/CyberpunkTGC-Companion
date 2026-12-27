package com.example.cyberpunktcg.data.local.collection

import androidx.room.withTransaction
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal const val BACKUP_LIMIT = 8_000_000
internal class MissingBackupCard : Exception()
internal data class PlayerBackup(
    val quantities: List<OwnedPrintingEntity>,
    val decks: List<Deck>,
    val unassigned: List<UnassignedEntity> = emptyList(),
    val shopping: List<ShoppingEntity> = emptyList(),
)

internal fun List<DeckItem>.itemsJson() = JSONArray(map {
    JSONObject().put("cardId", it.cardId).put("quantity", it.quantity)
})

internal suspend fun CollectionDatabase.exportBackup(): ByteArray {
    val (snapshot, catalog) = withTransaction {
        val owned = collectionDao().allPrintings().mapNotNull { it.owned }
        PlayerBackup(owned, deckDao().allDecks().map { it.toDeck() }, collectionDao().unassigned(),
            collectionDao().shopping()) to collectionDao().currentImport()?.fingerprint
    }
    val raw = JSONObject().put("format", "tcgcompanion").put("version", 2)
        .put("unassigned", JSONArray(snapshot.unassigned.map {
            JSONObject().put("cardId", it.cardId).put("quantity", it.quantity)
        }))
        // Version 2 readers skip this key, so earlier app versions still open the file.
        .put("shopping", JSONArray(snapshot.shopping.map {
            JSONObject().put("cardId", it.cardId).put("wanted", it.wanted)
        }))
        .put("catalog", catalog ?: "unknown")
        .put("owned", JSONArray(snapshot.quantities.map {
            JSONObject().put("printingId", it.printingId).put("quantity", it.quantity)
        }))
        .put("decks", JSONArray(snapshot.decks.map { deck ->
            JSONObject().put("name", deck.name).put("legends", JSONArray(deck.legendIds))
                .put("items", deck.items.itemsJson()).put("sideboard", deck.sideboard.itemsJson())
        })).toString().encodeToByteArray()
    require(raw.size <= BACKUP_LIMIT)
    return raw
}

private fun JSONObject.positive(key: String) = (get(key) as Int).also { require(it > 0) }
private fun JSONObject.label(key: String) = (get(key) as String).also { require(it.isNotBlank()) }

internal suspend fun CollectionDatabase.readBackup(bytes: ByteArray): PlayerBackup {
    require(bytes.size in 1..BACKUP_LIMIT)
    val root = JSONObject(bytes.decodeToString(throwOnInvalidSequence = true))
    val version = root.get("version") as Int
    require(root.get("format") == "tcgcompanion" && version in 1..2)
    val unspecified = if (version == 1) JSONArray() else root.getJSONArray("unassigned")
    val editions = collectionDao().allPrintings()
    val printingIds = editions.map { it.printing.id }.toSet()
    val cards = editions.associate { it.card.id to it.card }
    fun lookup(id: String) = cards[id] ?: throw MissingBackupCard()
    val records = root.getJSONArray("owned")
    val owned = List(records.length()) { i ->
        val entry = records.getJSONObject(i)
        val printingId = entry.label("printingId")
        if (printingId !in printingIds) throw MissingBackupCard()
        OwnedPrintingEntity(printingId, entry.positive("quantity"))
    }
    require(owned.distinctBy { it.printingId }.size == owned.size)
    val unassigned = List(unspecified.length()) { i ->
        val entry = unspecified.getJSONObject(i)
        UnassignedEntity(lookup(entry.label("cardId")).id, entry.positive("quantity"))
    }
    require(unassigned.distinctBy { it.cardId }.size == unassigned.size)
    val list = if (root.has("shopping")) root.getJSONArray("shopping") else JSONArray()
    val shopping = List(list.length()) { i ->
        val entry = list.getJSONObject(i)
        ShoppingEntity(lookup(entry.label("cardId")).id, entry.positive("wanted"))
    }
    require(shopping.distinctBy { it.cardId }.size == shopping.size)
    val decks = root.getJSONArray("decks")
    val restored = List(decks.length()) { n ->
        val entry = decks.getJSONObject(n)
        val leaders = entry.getJSONArray("legends")
        require(leaders.length() <= 3)
        val ids = List(leaders.length()) { leaders.get(it) as String }
        require(ids.all { lookup(it).type == CardType.LEGEND })
        require(ids.distinctBy { lookup(it).name }.size == ids.size)
        val totals = mutableMapOf<Pair<String, String>, Int>()
        fun section(key: String): List<DeckItem> {
            val items = entry.getJSONArray(key)
            return List(items.length()) { i ->
                val row = items.getJSONObject(i)
                val card = lookup(row.label("cardId"))
                val quantity = row.positive("quantity")
                require(card.type != CardType.LEGEND && quantity <= 3)
                val key = card.name to card.subtitle
                val copies = (totals[key] ?: 0) + quantity
                require(copies <= 3)
                totals[key] = copies
                DeckItem(card.id, quantity)
            }
        }
        val main = section("items")
        val side = if (version == 1) emptyList() else section("sideboard")
        require(side.distinctBy { it.cardId }.size == side.size && side.sumOf { it.quantity } <= 7)
        require(main.distinctBy { it.cardId }.size == main.size)
        // New IDs also invalidate open editor drafts that refer to replaced decks.
        Deck(UUID.randomUUID().toString(), entry.label("name"), ids, main, side)
    }
    return PlayerBackup(owned, restored, unassigned, shopping)
}

internal suspend fun CollectionDatabase.restoreBackup(backup: PlayerBackup) = withTransaction {
    val decks = deckDao()
    val collection = collectionDao()
    decks.clearDecks()
    collection.clearOwned()
    collection.session()?.let { collection.endSession(it.token) }
    collection.clearUnassigned()
    backup.unassigned.forEach { collection.putUnassigned(it) }
    collection.clearWanted()
    backup.shopping.forEach { collection.putWanted(it) }
    backup.quantities.forEach { collection.upsertOwned(it) }
    val now = System.currentTimeMillis() - backup.decks.size
    backup.decks.forEachIndexed { index, deck -> decks.insertWithCards(deck, now + index) }
}
