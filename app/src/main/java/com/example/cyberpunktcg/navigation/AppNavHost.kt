package com.example.cyberpunktcg.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.cyberpunktcg.ui.card.CardDetailsScreen
import com.example.cyberpunktcg.ui.components.LocalCardScreen
import com.example.cyberpunktcg.ui.components.LocalCardTransition
import com.example.cyberpunktcg.ui.browser.CardBrowserViewModel
import com.example.cyberpunktcg.ui.decks.DeckCardsScreen
import com.example.cyberpunktcg.ui.decks.DeckEditorScreen
import com.example.cyberpunktcg.ui.decks.DeckPreviewScreen
import com.example.cyberpunktcg.ui.decks.DeckNotFoundScreen
import com.example.cyberpunktcg.ui.decks.DecksViewModel
import com.example.cyberpunktcg.ui.decks.DeckDataState
import com.example.cyberpunktcg.ui.decks.MyDecksScreen
import com.example.cyberpunktcg.ui.decks.shareDeck
import com.example.cyberpunktcg.ui.home.HomeScreen
import com.example.cyberpunktcg.ui.home.HomeViewModel
import com.example.cyberpunktcg.ui.settings.SettingsPage
import com.example.cyberpunktcg.ui.settings.SettingsScreen
import com.example.cyberpunktcg.ui.settings.UpdateViewModel
import com.example.cyberpunktcg.data.model.ThemeMode
import com.example.cyberpunktcg.data.local.collection.CollectionRepository
import com.example.cyberpunktcg.sensors.SensorsViewModel
import kotlinx.coroutines.launch

private const val TAB_FADE_DURATION_MILLIS = 180
private const val SCREEN_FADE_DURATION_MILLIS = 240
private const val CARD_FADE_OUT_MILLIS = 120
private const val CARD_FADE_IN_MILLIS = 220
private const val CARD_FADE_DELAY_MILLIS = 80

private val tabByRoute = AppDestination.entries
    .filterNot { it == AppDestination.Scanner }
    .associate { it.route to it.mainTab }

// Use route IDs to find the right data. Pass screens the actions they need.
@Composable
internal fun AppNavHost(
    navController: NavHostController,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    sensors: SensorsViewModel,
    decksViewModel: DecksViewModel,
    updates: UpdateViewModel,
    onEditorBack: () -> Unit,
    onSingleScanner: () -> Unit,
    onTabSelected: (AppDestination) -> Unit,
    settingsPage: SettingsPage?,
    onSettingsPageChange: (SettingsPage?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Start database writes from button clicks in the navigation host's coroutine scope.
    val scope = rememberCoroutineScope()
    // Go back to the deck list if it is in the back stack. Open it if it is missing.
    val onBackToDecks: () -> Unit = {
        if (!navController.popBackStack(AppDestination.Decks.route, false)) {
            navController.navigate(AppDestination.Decks.route) { launchSingleTop = true }
        }
    }
    val reducedMotion = LocalCardTransition.current?.reducedMotion == true
    NavHost(
        navController = navController,
        startDestination = AppDestination.Home.route,
        modifier = modifier,
        enterTransition = {
            when {
                reducedMotion -> EnterTransition.None
                !isCardOpening() -> fadeIn(tween(fadeDurationMillis()))
                // The art lands first. The text follows it up from a short distance.
                targetState.isCardDetails() -> fadeIn(tween(CARD_FADE_IN_MILLIS, CARD_FADE_DELAY_MILLIS)) +
                    slideInVertically(tween(CARD_FADE_IN_MILLIS + CARD_FADE_DELAY_MILLIS)) { it / 24 }
                else -> fadeIn(tween(CARD_FADE_IN_MILLIS))
            }
        },
        exitTransition = {
            when {
                reducedMotion -> ExitTransition.None
                isCardOpening() -> fadeOut(tween(CARD_FADE_OUT_MILLIS))
                else -> fadeOut(tween(fadeDurationMillis()))
            }
        },
    ) {
        deckDestination(AppDestination.Home, decksViewModel) {
            val context = LocalContext.current.applicationContext
            val factory = remember(context) {
                viewModelFactory { initializer { HomeViewModel(CollectionRepository(context).statistics) } }
            }
            val home: HomeViewModel = viewModel(factory = factory)
            val statistics by home.state.collectAsStateWithLifecycle()
            val decks = decksViewModel.decks
            // Room gives us the oldest decks first. Reverse the last few to show the newest on
            // Home.
            val recentDecks = decks.takeLast(3).asReversed()
            val legendsByDeck = recentDecks.associate { deck ->
                deck.id to deck.legendIds.mapNotNull { id ->
                    decksViewModel.legends.firstOrNull { it.id == id }
                }
            }
            // This Home button should open the deck list even if that tab last showed a detail
            // screen.
            val onViewAllDecks: () -> Unit = {
                onTabSelected(AppDestination.Decks)
                navController.popBackStack(AppDestination.Decks.route, false)
            }
            HomeScreen(
                deckCount = decks.size,
                recentDecks = recentDecks,
                legendsByDeck = legendsByDeck,
                statistics = statistics,
                onRetryStatistics = home::retry,
                onBrowseCollection = { onTabSelected(AppDestination.Collection) },
                onViewAllDecks = onViewAllDecks,
                onOpenDeck = { deckId ->
                    onViewAllDecks()
                    navController.navigate(deckEditorRoute(deckId)) { launchSingleTop = true }
                },
            )
        }
        collectionDestinations(navController)
        deckDestination(AppDestination.Decks, decksViewModel) {
            val context = LocalContext.current
            val openDeck: (String) -> Unit = { deckId ->
                navController.navigate(deckEditorRoute(deckId)) { launchSingleTop = true }
            }
            MyDecksScreen(
                model = decksViewModel,
                decks = decksViewModel.decks,
                legends = decksViewModel.legends,
                onDeleteDeck = { id -> scope.launch { decksViewModel.deleteDeck(id) } },
                onShareDeck = { id ->
                    decksViewModel.findDeck(id)?.let { shareDeck(context, it, decksViewModel::findCard) }
                },
                onCreateDeck = { name ->
                    scope.launch {
                        val deck = decksViewModel.createDeck(name)
                        // Saving can finish after the user switches tabs. Open the editor only
                        // if they are still here.
                        if (deck != null && navController.currentDestination?.route == AppDestination.Decks.route) {
                            navController.navigate(deckEditorRoute(deck.id)) {
                                launchSingleTop = true
                            }
                        }
                    }
                },
                onOpenDeck = openDeck,
                shakeEvents = sensors.shakes,
                accelerometerAvailable = sensors.accelerometerAvailable,
                onRandomDeck = { decksViewModel.randomSavedDeckId()?.let(openDeck) },
            )
        }
        deckDestination(
            destination = AppDestination.DeckEditor,
            decksViewModel = decksViewModel,
            arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
        ) { entry ->
            // Use the deck ID to get the latest draft from the shared ViewModel.
            val deckId = entry.arguments?.getString("deckId")
            val deck = decksViewModel.editingDeck(deckId)
            val validation = decksViewModel.validation(deckId)
            val missing = validation?.ownershipWarnings.orEmpty()
            DeckEditorScreen(
                deck = deck,
                validation = validation,
                missingListed = decksViewModel.isListed(missing),
                onAddMissing = { decksViewModel.addToShopping(missing) },
                onBack = onEditorBack,
                legends = decksViewModel.legends,
                onlyOwned = decksViewModel.onlyOwned,
                onToggleOwned = decksViewModel::toggleOwned,
                onRemoveIncompatible = { side -> deckId?.let { decksViewModel.removeIncompatible(it, side) } },
                onTransfer = { id, side, other -> deckId?.let { decksViewModel.transfer(it, id, side, other) } },
                onRemoveCard = { card, side -> deckId?.let { decksViewModel.removeCard(it, card, side) } },
                onRestoreCard = { card, side, count, index ->
                    deckId?.let { decksViewModel.restoreCard(it, card, side, count, index) }
                },
                canAddCard = { card, side -> deckId != null && decksViewModel.canAddCard(deckId, card, side) },
                onAddCard = { card, side -> deckId?.let { decksViewModel.addCard(it, card, side) } },
                ownedQuantity = decksViewModel::ownedQuantity,
                mainCards = decksViewModel.mainCards,
                isSaving = decksViewModel.isSaving,
                onAddCards = { side -> deckId?.let { navController.navigate(deckCardsRoute(it, side)) { launchSingleTop = true } } },
                onPreview = { deckId?.let { navController.navigate(deckPreviewRoute(it)) { launchSingleTop = true } } },
                onOpenCard = { cardId ->
                    deckId?.let { navController.navigate(deckCardDetailsRoute(it, cardId)) { launchSingleTop = true } }
                },
                hasUnsavedChanges = decksViewModel.hasUnsavedChanges(deckId),
                onNameChange = { name -> deckId?.let { decksViewModel.renameDeck(it, name) } },
                canAddLegend = { cardId -> deckId != null && decksViewModel.canAddLegend(deckId, cardId) },
                onAddLegend = { cardId -> deckId?.let { decksViewModel.addLegend(it, cardId) } },
                onRemoveLegend = { cardId -> deckId?.let { decksViewModel.removeLegend(it, cardId) } },
                onRestoreLegend = { cardId, index -> deckId?.let { decksViewModel.restoreLegend(it, cardId, index) } },
                onSaveDraft = { deckId?.let { scope.launch { decksViewModel.saveDraft(it) } } },
                onBackToDecks = onBackToDecks,
            )
        }
        deckDestination(
            destination = AppDestination.DeckCards,
            decksViewModel = decksViewModel,
            arguments = listOf(navArgument("deckId") { type = NavType.StringType },
                navArgument("side") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val deckId = entry.arguments?.getString("deckId")
            val deck = decksViewModel.editingDeck(deckId)


            // Keep the Add Cards filters with the editor so they are there next time it opens.
            val browserOwner = remember(entry, deckId) {
                if (deckId != null && decksViewModel.findDeck(deckId) != null) {
                    navController.getBackStackEntry(deckEditorRoute(deckId))
                } else entry
            }
            val browser: CardBrowserViewModel = viewModel(viewModelStoreOwner = browserOwner, key = "deck_cards")
            val side = entry.arguments?.getBoolean("side") == true
            DeckCardsScreen(
                side = side,
                deck = deck,
                validation = decksViewModel.validation(deckId),
                cards = browser.visibleCards(decksViewModel.selectableMainCards(deckId)),
                onlyOwned = decksViewModel.onlyOwned,
                onToggleOwned = decksViewModel::toggleOwned,
                state = browser.uiState,
                onQueryChange = browser::setQuery,
                onTypesChange = browser::setSelectedTypes,
                onColorsChange = browser::setSelectedColors,
                onSortFieldChange = browser::setSortField,
                onSortDirectionChange = browser::setSortDirection,
                canAddCard = { cardId -> deckId != null && decksViewModel.canAddCard(deckId, cardId, side) },
                ownedQuantity = decksViewModel::ownedQuantity,
                onAddCard = { cardId -> deckId?.let { decksViewModel.addCard(it, cardId, side) } },
                onRemoveCard = { cardId -> deckId?.let { decksViewModel.removeCard(it, cardId, side) } },
                onBackToDecks = onBackToDecks,
            )
        }
        deckDestination(
            destination = AppDestination.DeckPreview,
            decksViewModel = decksViewModel,
            arguments = listOf(navArgument("deckId") { type = NavType.StringType }),
        ) { entry ->
            val deckId = entry.arguments?.getString("deckId")
            DeckPreviewScreen(
                deck = decksViewModel.editingDeck(deckId),
                legends = decksViewModel.legends,
                mainCards = decksViewModel.mainCards,
                previewItems = decksViewModel.previewItems(deckId),
                shakeEvents = sensors.shakes,
                accelerometerAvailable = sensors.accelerometerAvailable,
                onShuffle = { decksViewModel.shufflePreview(deckId) },
                onOpenCard = { cardId ->
                    deckId?.let { navController.navigate(deckCardDetailsRoute(it, cardId)) { launchSingleTop = true } }
                },
                onBackToDecks = onBackToDecks,
            )
        }
        deckDestination(
            destination = AppDestination.DeckCardDetails,
            decksViewModel = decksViewModel,
            arguments = listOf(
                navArgument("deckId") { type = NavType.StringType },
                navArgument("cardId") { type = NavType.StringType },
            ),
        ) { entry ->
            val deck = decksViewModel.editingDeck(entry.arguments?.getString("deckId"))
            if (deck == null) {
                DeckNotFoundScreen(onBackToDecks)
            } else {
                val cardId = entry.arguments?.getString("cardId")
                // Show the card only if it is still in the open deck.
                val card = decksViewModel.findCard(cardId)?.takeIf { card ->
                    card.id in deck.legendIds || deck.allItems.any { it.cardId == card.id }
                }
                CardDetailsScreen(card)
            }
        }
        composable(AppDestination.Scanner.route) {
            DeckDataState(decksViewModel) {
                com.example.cyberpunktcg.ui.scanner.StackScreen(
                    decks = decksViewModel,
                    single = onSingleScanner,
                    exit = { navController.popBackStack() },
                )
            }
        }
        composable(AppDestination.Settings.route) {
            val light = if (themeMode == ThemeMode.AUTO) {
                sensors.light.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED).value
            } else null
            SettingsScreen(
                page = settingsPage,
                onPageChange = onSettingsPageChange,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                light = light,
                updates = updates,
                unsavedDeck = decksViewModel.hasAnyUnsavedChanges(),
            )
        }
    }
}

private fun NavBackStackEntry.isCardDetails() =
    destination.route == AppDestination.CardDetails.route || destination.route == AppDestination.DeckCardDetails.route

// A card opens or closes inside its own tab. A switch between tabs keeps the plain fade.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isCardOpening() =
    (initialState.isCardDetails() || targetState.isCardDetails()) &&
        tabByRoute[initialState.destination.route] == tabByRoute[targetState.destination.route]

// Card lists and details share this scope so the art can move between them.
internal fun NavGraphBuilder.cardScreen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route, arguments) { entry ->
        CompositionLocalProvider(LocalCardScreen provides this) { content(entry) }
    }
}

// Use a shorter fade between tabs than within a tab.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.fadeDurationMillis(): Int {
    val initialTab = tabByRoute[initialState.destination.route]
    val targetTab = tabByRoute[targetState.destination.route]
    return if (initialTab != null && targetTab != null && initialTab != targetTab) {
        TAB_FADE_DURATION_MILLIS
    } else {
        SCREEN_FADE_DURATION_MILLIS
    }
}

// Share the same loading and error screens for routes that need deck data.
private fun NavGraphBuilder.deckDestination(
    destination: AppDestination,
    decksViewModel: DecksViewModel,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    cardScreen(destination.route, arguments) { entry ->
        DeckDataState(decksViewModel) { content(entry) }
    }
}
