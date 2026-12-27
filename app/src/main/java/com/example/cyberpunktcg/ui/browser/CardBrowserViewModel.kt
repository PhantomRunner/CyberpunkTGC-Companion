package com.example.cyberpunktcg.ui.browser

import com.example.cyberpunktcg.domain.*
import com.example.cyberpunktcg.data.model.Card
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.cyberpunktcg.data.model.BrowsableCard
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType

// Keep one browser's settings here. Android can restore them with the screen through
// SavedStateHandle.
internal class CardBrowserViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    var uiState by mutableStateOf(
        CardBrowserState(
            query = savedStateHandle[QUERY] ?: "",
            selectedTypes = savedStateHandle.get<ArrayList<String>>(TYPES)
                ?.map { CardType.valueOf(it) }?.toSet() ?: emptySet(),
            selectedColors = savedStateHandle.get<ArrayList<String>>(COLORS)
                ?.map { CardColor.valueOf(it) }?.toSet() ?: emptySet(),
            sortField = savedStateHandle.get<String>(SORT_FIELD)
                ?.let { CardSortField.valueOf(it) } ?: CardSortField.NAME,
            sortDirection = savedStateHandle.get<String>(SORT_DIRECTION)
                ?.let { SortDirection.valueOf(it) } ?: SortDirection.ASCENDING,
            setId = savedStateHandle[SET],
            missingOnly = savedStateHandle[MISSING] ?: false,
        ),
    )
        private set

    fun setQuery(query: String) {
        savedStateHandle[QUERY] = query
        uiState = uiState.copy(query = query)
    }

    fun setSelectedTypes(types: Set<CardType>) {
        // Save the option names so old settings still work if the order changes.
        savedStateHandle[TYPES] = ArrayList(types.map { it.name })
        uiState = uiState.copy(selectedTypes = types)
    }

    fun setSelectedColors(colors: Set<CardColor>) {
        savedStateHandle[COLORS] = ArrayList(colors.map { it.name })
        uiState = uiState.copy(selectedColors = colors)
    }

    fun setSortField(field: CardSortField) {
        savedStateHandle[SORT_FIELD] = field.name
        uiState = uiState.copy(sortField = field)
    }

    fun setSortDirection(direction: SortDirection) {
        savedStateHandle[SORT_DIRECTION] = direction.name
        uiState = uiState.copy(sortDirection = direction)
    }

    fun setSet(setId: String?) {
        savedStateHandle[SET] = setId
        uiState = uiState.copy(setId = setId)
    }

    fun setMissingOnly(missingOnly: Boolean) {
        savedStateHandle[MISSING] = missingOnly
        uiState = uiState.copy(missingOnly = missingOnly)
    }

    // Filter the list shown on the screen. Leave the original list as it is.
    fun <T : BrowsableCard> visibleCards(
        cards: List<T>,
        matchesEdition: (T, String) -> Boolean = { _, _ -> false },
    ): List<T> = sortCards(
        filterCards(cards, uiState, matchesEdition), uiState.sortField, uiState.sortDirection,
    ).let { sorted ->
        val q = uiState.query.trim()
        if (q.isCardNumber()) sorted.sortedBy { (it as? Card)?.numberRankFor(q) ?: 0 } else sorted
    }

    // Keep these keys. Each screen that owns a browser has its own SavedStateHandle.
    private companion object {
        const val QUERY = "collection_query"
        const val TYPES = "collection_types"
        const val COLORS = "collection_colors"
        const val SORT_FIELD = "collection_sort_field"
        const val SORT_DIRECTION = "collection_sort_direction"
        const val SET = "collection_set"
        const val MISSING = "collection_missing"
    }
}
