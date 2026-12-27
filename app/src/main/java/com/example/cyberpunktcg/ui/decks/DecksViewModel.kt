package com.example.cyberpunktcg.ui.decks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cyberpunktcg.data.local.decks.DeckRepository
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem
import java.util.UUID
import com.example.cyberpunktcg.domain.adjust
import com.example.cyberpunktcg.domain.restore
import com.example.cyberpunktcg.domain.section
import com.example.cyberpunktcg.domain.transfer
import com.example.cyberpunktcg.domain.DeckValidation
import com.example.cyberpunktcg.domain.countCardCopies
import com.example.cyberpunktcg.domain.validateDeck
import com.example.cyberpunktcg.domain.fits
import com.example.cyberpunktcg.domain.calculateRamLimits
import com.example.cyberpunktcg.domain.missingCopies
import com.example.cyberpunktcg.domain.CardOwnershipWarning
import com.example.cyberpunktcg.domain.ShoppingRow
import com.example.cyberpunktcg.domain.shoppingRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Home shows saved decks. The editor keeps its changes in a draft until Save.
internal class DecksViewModel(private val repository: DeckRepository) : ViewModel() {
    var decks: List<Deck> by mutableStateOf(emptyList())
        private set

    // Keep one draft per deck when the user switches screens or rotates.
    // Unsaved drafts are lost if Android stops the app process.
    private var workingCopies: Map<String, Deck> by mutableStateOf(emptyMap())
    private var previewOrders: Map<String, List<String>> by mutableStateOf(emptyMap())

    var cards: List<Card> by mutableStateOf(emptyList())
        private set
    // Keep an unrecognized list while the player switches tabs to update the catalog.
    var pendingImport by mutableStateOf("")
    var onlyOwned by mutableStateOf(false)
        private set

    fun toggleOwned() { onlyOwned = !onlyOwned }

    private var wanted: Map<String, Int> by mutableStateOf(emptyMap())
    val shoppingRows: List<ShoppingRow> get() = shoppingRows(wanted, cards, ownedQuantities)

    fun isListed(missing: List<CardOwnershipWarning>): Boolean =
        missing.all { (wanted[it.cardId] ?: 0) >= it.required }

    fun addToShopping(missing: List<CardOwnershipWarning>) =
        changeShopping { repository.raiseWanted(missing.associate { it.cardId to it.required }) }

    fun changeWanted(cardId: String, delta: Int) = changeShopping { repository.changeWanted(cardId, delta) }

    fun removeWanted(cardId: String) = changeShopping { repository.removeWanted(cardId) }

    fun clearWanted() = changeShopping { repository.clearWanted() }

    private fun changeShopping(change: suspend () -> Unit) {
        viewModelScope.launch {
            write {
                change()
                true
            }
        }
    }

    fun missingFor(selection: List<Deck>) = missingCopies(selection, cards, ownedQuantities)

    fun previewImport(text: String, fallback: String) =
        com.example.cyberpunktcg.domain.previewDeck(text, cards, ownedQuantities, fallback)

    suspend fun importDeck(text: String, fallback: String): Deck? {
        val preview = previewImport(text, fallback)
        if (!preview.canSave || isSaving || loadFailed || isLoading) return null
        val deck = preview.deck.copy(id = UUID.randomUUID().toString())
        return deck.takeIf {
            write {
                repository.createDeck(deck)
                decks = decks.filterNot { it.id == deck.id } + deck
                true
            }
        }
    }
    var ownedQuantities: Map<String, Int> by mutableStateOf(emptyMap())
        private set
    var isLoading by mutableStateOf(true)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var writeFailed by mutableStateOf(false)
        private set
    var isSaving by mutableStateOf(false)
        private set
    private var loadJob: Job? = null
    private val writes = Mutex()

    val legends: List<Card> get() = cards.filter { it.type == CardType.LEGEND }
    val mainCards: List<Card> get() = cards.filter { it.type != CardType.LEGEND }
    val ownedLegends: List<Card> get() = legends.filter { ownedQuantity(it.id) > 0 }

    init {
        retry()
    }

    // Restart loading after an error. Leave the current job alone if it is still running.
    fun retry() {
        if (loadJob?.isActive == true) return
        isLoading = true
        loadFailed = false
        // viewModelScope keeps the job running through rotation and stops it when the ViewModel
        // is cleared.
        loadJob = viewModelScope.launch {
            try {
                repository.loadCatalog()
                // Update the screen when either the deck list or the owned cards change.
                combine(repository.decks, repository.catalog, repository.shopping, ::Triple)
                    .collect { (saved, catalog, shopping) ->
                        decks = saved
                        cards = catalog.cards
                        ownedQuantities = catalog.ownedQuantities
                        wanted = shopping
                        // Remove drafts and preview orders for decks no longer in Room.
                        workingCopies = workingCopies.filterKeys { id -> saved.any { it.id == id } }
                        previewOrders = previewOrders.filterKeys { id -> saved.any { it.id == id } }
                        isLoading = false
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadFailed = true
                isLoading = false
            }
        }
    }

    fun ownedQuantity(cardId: String): Int = ownedQuantities[cardId] ?: 0

    fun findCard(cardId: String?): Card? = cards.firstOrNull { it.id == cardId }

    fun selectableMainCards(deckId: String?): List<Card> {
        val selected = editingDeck(deckId)?.legendIds.orEmpty().mapNotNull(::findCard)
        val limits = calculateRamLimits(selected)
        return mainCards.filter { (!onlyOwned || ownedQuantity(it.id) > 0) && it.fits(selected, limits) }
    }

    fun removeIncompatible(deckId: String, side: Boolean? = null) {
        val deck = editingDeck(deckId) ?: return
        val ids = validation(deckId)?.incompatibleIds.orEmpty()
        if (ids.isEmpty()) return
        workingCopies = workingCopies + (deckId to deck.copy(
            items = if (side == true) deck.items else deck.items.filterNot { it.cardId in ids },
            sideboard = if (side == false) deck.sideboard else deck.sideboard.filterNot { it.cardId in ids },
        ))
        previewOrders = previewOrders - deckId
    }

    // Create an empty saved deck before the editor opens.
    suspend fun createDeck(name: String): Deck? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || isLoading || loadFailed) {
            return null
        }

        val deck = Deck(id = UUID.randomUUID().toString(), name = trimmedName)
        val saved = write {
            repository.createDeck(deck)
            decks = decks.filterNot { it.id == deck.id } + deck
            true
        }
        return deck.takeIf { saved }
    }

    fun findDeck(deckId: String?): Deck? {
        return decks.firstOrNull { it.id == deckId }
    }

    fun randomSavedDeckId(): String? = decks.randomOrNull()?.id

    // Keep the shuffled order while the draft still has the same card IDs.
    fun previewItems(deckId: String?): List<DeckItem> {
        val deck = editingDeck(deckId) ?: return emptyList()
        val order = previewOrders[deck.id] ?: return deck.items
        if (order.toSet() != deck.items.map { it.cardId }.toSet()) return deck.items
        val positions = order.withIndex().associate { it.value to it.index }
        return deck.items.sortedBy { positions.getValue(it.cardId) }
    }

    // Shuffle what Preview shows. Leave the draft itself in the same order.
    fun shufflePreview(deckId: String?) {
        val deck = editingDeck(deckId) ?: return
        val current = previewItems(deckId).map { it.cardId }
        if (current.size < 2) return
        val shuffled = current.shuffled()
        // If the shuffle gives the same order, move the first card to the end.
        val order = if (shuffled == current) current.drop(1) + current.first() else shuffled
        previewOrders = previewOrders + (deck.id to order)
    }

    // Use the draft if there is one. Otherwise show the saved deck.
    fun editingDeck(deckId: String?): Deck? {
        val saved = findDeck(deckId) ?: return null
        return workingCopies[deckId] ?: saved
    }

    // Before going back, compare the draft with the saved deck to see if the player needs a
    // warning.
    fun hasUnsavedChanges(deckId: String?): Boolean {
        return editingDeck(deckId) != findDeck(deckId)
    }

    fun hasAnyUnsavedChanges(): Boolean = workingCopies.keys.any(::hasUnsavedChanges)

    // Keep the name as typed in the draft. Check it and trim spaces when saving.
    fun renameDeck(deckId: String, name: String) {
        val deck = editingDeck(deckId) ?: return
        workingCopies = workingCopies + (deckId to deck.copy(name = name))
    }

    // Ownership is informational. Duplicate Legend names are not allowed.
    fun canAddLegend(deckId: String, cardId: String): Boolean {
        val deck = editingDeck(deckId) ?: return false
        val legend = legends.firstOrNull { it.id == cardId } ?: return false
        val selectedNames = legends.filter { it.id in deck.legendIds }.map { it.name }
        return deck.legendIds.size < 3 && legend.name !in selectedNames
    }

    // Check the Legend rules again before adding it, even if the button was enabled.
    fun addLegend(deckId: String, cardId: String) {
        if (!canAddLegend(deckId, cardId)) return
        val deck = editingDeck(deckId) ?: return
        workingCopies = workingCopies + (deckId to deck.copy(legendIds = deck.legendIds + cardId))
    }

    // Leave the Main cards where they are. The editor can warn about cards that lost their
    // matching Legend colour.
    fun removeLegend(deckId: String, cardId: String) {
        val deck = editingDeck(deckId) ?: return
        workingCopies = workingCopies + (deckId to deck.copy(legendIds = deck.legendIds - cardId))
    }

    fun restoreLegend(deckId: String, cardId: String, index: Int) {
        if (!canAddLegend(deckId, cardId)) return
        val deck = editingDeck(deckId) ?: return
        val legends = deck.legendIds.toMutableList().apply { add(index.coerceIn(0, size), cardId) }
        workingCopies = workingCopies + (deckId to deck.copy(legendIds = legends))
    }

    fun cardQuantity(deckId: String, cardId: String, side: Boolean = false): Int =
        editingDeck(deckId)?.section(side)?.firstOrNull { it.cardId == cardId }?.quantity ?: 0

    fun canAddCard(deckId: String, cardId: String, side: Boolean = false): Boolean {
        val deck = editingDeck(deckId) ?: return false
        if (side && deck.sideCount >= 7) return false
        val card = mainCards.firstOrNull { it.id == cardId } ?: return false
        val selected = deck.legendIds.mapNotNull(::findCard)
        return card.fits(selected, calculateRamLimits(selected)) && countCardCopies(deck.allItems, cards, card) < 3
    }

    fun addCard(deckId: String, cardId: String, side: Boolean = false) {
        if (!canAddCard(deckId, cardId, side)) return
        val deck = editingDeck(deckId) ?: return
        updateItems(deck.adjust(cardId, side, 1))
    }

    fun removeCard(deckId: String, cardId: String, side: Boolean = false) {
        val deck = editingDeck(deckId) ?: return
        updateItems(deck.adjust(cardId, side, -1))
    }

    fun restoreCard(deckId: String, cardId: String, side: Boolean, count: Int, index: Int) {
        val deck = editingDeck(deckId) ?: return
        updateItems(deck.restore(cardId, side, count, index))
    }

    fun transfer(deckId: String, id: String, fromSide: Boolean, exchange: String?) {
        val deck = editingDeck(deckId) ?: return
        val blocked = validation(deckId)?.incompatibleIds.orEmpty()
        if (id in blocked || (exchange != null && exchange in blocked)) return
        updateItems(deck.transfer(id, fromSide, exchange))
    }

    private fun updateItems(deck: Deck) {
        workingCopies = workingCopies + (deck.id to deck)
        previewOrders = previewOrders - deck.id
    }

    // Check the draft against the latest cards and counts so warnings stay up to date.
    fun validation(deckId: String?): DeckValidation? {
        val deck = editingDeck(deckId) ?: return null
        return validateDeck(deck, cards, ownedQuantities)
    }

    // Save the draft as it was when Save was tapped.
    suspend fun saveDraft(deckId: String): Boolean {
        val deck = editingDeck(deckId) ?: return false
        val name = deck.name.trim()
        if (name.isEmpty()) return false
        // Write the name without extra spaces. Use the draft as typed to check for later edits.
        val saved = deck.copy(name = name)
        return write {
            if (!repository.saveDeck(saved)) return@write false
            decks = decks.map { if (it.id == deckId) saved else it }
            // The player can keep editing while Room saves.
            // Clear the draft only if it still matches what we started saving.
            if (workingCopies[deckId] == deck) workingCopies = workingCopies - deckId
            true
        }
    }

    // After deleting the deck, remove its draft and preview order too.
    suspend fun deleteDeck(deckId: String) {
        write {
            repository.deleteDeck(deckId)
            decks = decks.filterNot { it.id == deckId }
            workingCopies = workingCopies - deckId
            previewOrders = previewOrders - deckId
            true
        }
    }

    fun scannedDeckSaved(deck: Deck) {
        decks = if (decks.any { it.id == deck.id }) decks.map { if (it.id == deck.id) deck else it } else decks + deck
        discardChanges(deck.id)
    }

    // Throw away the edits and preview order. Keep the saved deck.
    fun discardChanges(deckId: String) {
        workingCopies = workingCopies - deckId
        previewOrders = previewOrders - deckId
    }

    // Run one database write at a time so create, save and delete cannot overlap.
    private suspend fun write(operation: suspend () -> Boolean): Boolean = writes.withLock {
        isSaving = true
        writeFailed = false
        try {
            operation().also { writeFailed = !it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            writeFailed = true
            false
        } finally {
            isSaving = false
        }
    }
}
