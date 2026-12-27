package com.example.cyberpunktcg.data.local.decks

import android.content.Context
import com.example.cyberpunktcg.data.local.collection.CollectionDatabase
import com.example.cyberpunktcg.data.local.collection.CollectionRepository
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.Deck
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Give the editor each card's details and total owned count.
internal data class DeckCatalog(val cards: List<Card>, val ownedQuantities: Map<String, Int>)

// This interface lets tests give the deck ViewModel their own data without Room.
internal interface DeckRepository {
    val decks: Flow<List<Deck>>
    val catalog: Flow<DeckCatalog>
    suspend fun loadCatalog()
    suspend fun createDeck(deck: Deck)
    suspend fun saveDeck(deck: Deck): Boolean
    suspend fun deleteDeck(deckId: String)

    // Card IDs with the number of copies the player wants to own.
    val shopping: Flow<Map<String, Int>>
    suspend fun raiseWanted(wanted: Map<String, Int>)
    suspend fun changeWanted(cardId: String, delta: Int)
    suspend fun removeWanted(cardId: String)
    suspend fun clearWanted()
}

// Read saved decks from Room and get the editor's cards from the collection.
internal class RoomDeckRepository(
    context: Context,
    database: CollectionDatabase = CollectionDatabase.get(context),
) : DeckRepository {
    private val cards = database.collectionDao()
    private val collection = CollectionRepository(context, cards)
    private val dao = database.deckDao()

    override val decks = dao.observeDecks().map { decks -> decks.map { it.toDeck() } }
    // A deck uses one ID for all editions of a card. Pick an edition with art for the preview
    // if there is one.
    override val catalog = collection.printings.map(::deckCatalog)

    override suspend fun loadCatalog() {
        collection.loadCatalog()
    }

    override suspend fun createDeck(deck: Deck) {
        dao.insertWithCards(deck, System.currentTimeMillis())
    }

    override suspend fun saveDeck(deck: Deck): Boolean = dao.saveDeck(deck)

    override suspend fun deleteDeck(deckId: String) {
        dao.deleteDeck(deckId)
    }

    override val shopping = cards.observeShopping().map { rows -> rows.associate { it.cardId to it.wanted } }

    override suspend fun raiseWanted(wanted: Map<String, Int>) = cards.raiseWanted(wanted)

    override suspend fun changeWanted(cardId: String, delta: Int) = cards.changeWanted(cardId, delta)

    override suspend fun removeWanted(cardId: String) = cards.removeWanted(cardId)

    override suspend fun clearWanted() = cards.clearWanted()
}

internal fun deckCatalog(printings: List<com.example.cyberpunktcg.data.local.collection.CollectionPrinting>): DeckCatalog {
    val byCard = printings.groupBy { it.card.id }
    val cards = byCard.values.map { editions ->
        val representative = editions.firstOrNull { it.printing.imagePath != null } ?: editions.first()
        val card = representative.card
        Card(
            id = card.id, name = card.name, subtitle = card.subtitle, type = card.type, color = card.color,
            cost = card.cost, power = card.power, ram = card.ram, unitTypes = card.unitTypes,
            description = card.description, powerLabel = card.powerLabel, eddies = card.eddies,
            imagePath = representative.printing.imagePath,
            numbers = editions.map { it.printing.collectorNumber },
        )
    }
    // Add up copies from every edition to see whether the player can use another copy.
    val quantities = byCard.mapValues { (_, editions) ->
        (editions.sumOf { it.quantity.toLong() } + (editions.first().unassigned?.quantity ?: 0)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
    return DeckCatalog(cards, quantities)
}
