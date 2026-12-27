package com.example.cyberpunktcg.data.local.decks

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cyberpunktcg.data.local.collection.*
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.domain.*
import com.example.cyberpunktcg.data.model.DeckItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DeckDatabaseTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "deck-test-${UUID.randomUUID()}.db"
    private var database: CollectionDatabase? = null

    @After
    fun cleanup() {
        database?.close()
        context.deleteDatabase(name)
    }

    private fun open(): CollectionDatabase = Room.databaseBuilder(context, CollectionDatabase::class.java, name)
        .build().also { database = it }

    @Test
    fun localDeckListRoundTripsThroughBackupAndText() = runBlocking {
        val assets = instrumentation.context.assets
        if (com.example.cyberpunktcg.BuildConfig.SAMPLE_CATALOG ||
            assets.list("").orEmpty().none { it == "stack-reference.txt" }) return@runBlocking
        val list = assets.open("stack-reference.txt").bufferedReader().use { it.readText() }
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(context.assets.open("collection/catalog.json").bufferedReader().use { it.readText() }))
        val catalog = deckCatalog(dao.allPrintings())
        fun parse(source: String): Deck {
            val parsed = com.example.cyberpunktcg.domain.previewDeck(source, catalog.cards, emptyMap(), "fallback")
            assertTrue(parsed.issues.toString(), parsed.canSave)
            return parsed.deck
        }
        val original = parse(list)
        assertEquals(list.lineSequence().first().removePrefix("# "), original.name)
        assertEquals(listOf(3, 40, 7), listOf(original.legendIds.size, original.mainCardCount, original.sideCount))
        assertEquals(27, original.legendIds.size + original.allItems.size)
        assertEquals(5, original.sideboard.count { row -> original.items.any { it.cardId == row.cardId } })
        db.deckDao().insertWithCards(original.copy(id = "test"), 1)
        db.restoreBackup(db.readBackup(db.exportBackup()))
        val restored = db.deckDao().allDecks().single().toDeck()
        val text = com.example.cyberpunktcg.ui.decks.deckShareText(restored, catalog.cards.associateBy { it.id }::get)
        assertEquals(original, parse(text))
        assertEquals(list.trim(), text)
        assertTrue(dao.allPrintings().none { it.quantity != 0 || it.unassigned != null })
    }

    @Test
    fun scanResumesAndCommitsOnlyOnceEvenAfterFailure() = runBlocking {
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        val catalog = deckCatalog(dao.allPrintings())
        val stack = ScanStack(ScanTarget.NEW, name = "Example", lines = listOf(
            ScanLine("main", "main-paper", 1), ScanLine("main", quantity = 3)), mode = StockMode.ALL)
        val bad = stack.copy(lines = stack.lines + ScanLine("main", "missing"))
        dao.startSession(bad.record())
        val plan = bad.plan(catalog.cards, emptyMap())
        assertTrue(runCatching { db.confirmStack(bad, plan, null, null) }.isFailure)
        assertTrue(db.deckDao().allDecks().isEmpty())
        assertEquals(0L, calculateCollectionStatistics(dao.allPrintings()).totalCards)
        assertEquals(1, dao.updateSession(stack.token, stack.record().payload))
        db.close()
        val again = open()
        val resumed = again.collectionDao().session()!!.decodeStack()
        assertEquals(stack, resumed)
        val valid = resumed.plan(catalog.cards, emptyMap())
        again.confirmStack(resumed, valid, null, null)
        assertTrue(runCatching { again.confirmStack(resumed, valid, null, null) }.isFailure)
        assertEquals(0, again.collectionDao().updateSession(stack.token, stack.record().payload))
        assertEquals(3, again.deckDao().allDecks().single().toDeck().mainCardCount)
        assertEquals(4L, calculateCollectionStatistics(again.collectionDao().allPrintings()).totalCards)
        assertEquals(null, again.collectionDao().session())
    }

    @Test
    fun scanIntoExistingDraftUsesUnknownStockAndRejectsRacingChanges() = runBlocking {
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        dao.putUnassigned(UnassignedEntity("main", 2))
        val catalog = deckCatalog(dao.allPrintings())
        val saved = Deck("a", "Deck", listOf("legend"))
        val draft = saved.copy(items = listOf(DeckItem("main", 2)), name = "Draft")
        db.deckDao().insertWithCards(saved, 1)
        val stack = ScanStack(ScanTarget.SIDE, saved.id, mode = StockMode.MISSING, saved = saved, draft = draft,
            lines = listOf(ScanLine("main", "main-paper", 2)))
        dao.startSession(stack.record())
        assertEquals(stack, dao.session()!!.decodeStack())
        val result = stack.plan(catalog.cards, catalog.ownedQuantities, draft)
        assertEquals(1, result.added)
        assertEquals(1, result.stocked)
        val newer = saved.copy(name = "Renamed")
        db.deckDao().saveDeck(newer)
        assertTrue(runCatching { db.confirmStack(stack, result, saved, draft) }.isFailure)
        assertEquals(newer, db.deckDao().allDecks().single().toDeck())
        assertEquals(stack, dao.session()!!.decodeStack())
        val revised = draft.copy(name = "Renamed")
        db.confirmStack(stack, stack.plan(catalog.cards, catalog.ownedQuantities, revised), newer, revised)
        assertEquals(revised.copy(sideboard = listOf(DeckItem("main", 1))), db.deckDao().allDecks().single().toDeck())
        assertEquals(3, deckCatalog(dao.allPrintings()).ownedQuantities["main"])
    }

    @Test
    fun unknownEditionAndSideboardRoundTripWithoutDoubleCounting() = runBlocking {
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        dao.putUnassigned(UnassignedEntity("main", 3))
        val deck = Deck("a", "Deck", listOf("legend"), listOf(DeckItem("main", 2)), listOf(DeckItem("main", 1)))
        db.deckDao().insertWithCards(deck, 1)
        val bytes = db.exportBackup()
        assertTrue(dao.assign("main", "main-paper", 2))
        assertTrue(!dao.assign("main", "missing", 1))
        assertTrue(!dao.assign("main", "main-paper", 2))
        val left = dao.unassignedCount("main") ?: 0
        assertTrue(dao.restoreUnassigned("main", 1))
        assertEquals(left + 1, dao.unassignedCount("main"))
        assertTrue(dao.assign("main", null, 1))
        assertEquals(left, dao.unassignedCount("main") ?: 0)
        assertEquals(1, dao.unassignedCount("main"))
        assertEquals(CollectionStatistics(3, 1, 1), calculateCollectionStatistics(dao.allPrintings()))
        assertEquals(3, deckCatalog(dao.allPrintings()).ownedQuantities["main"])
        dao.startSession(ScanSessionEntity("pending", "local"))
        db.restoreBackup(db.readBackup(bytes))
        assertEquals(null, dao.session())
        assertEquals(bytes.decodeToString(), db.exportBackup().decodeToString())
        assertEquals(deck.sideboard, db.deckDao().allDecks().single().toDeck().sideboard)
        val json = JSONObject(bytes.decodeToString())
        val row = json.getJSONArray("decks").getJSONObject(0)
        row.getJSONArray("sideboard").getJSONObject(0).put("quantity", 2)
        assertTrue(runCatching { db.readBackup(json.toString().encodeToByteArray()) }.isFailure)
        row.remove("sideboard")
        json.put("version", 1).remove("unassigned")
        db.restoreBackup(db.readBackup(json.toString().encodeToByteArray()))
        assertTrue(db.deckDao().allDecks().single().sideboard.isEmpty())
        assertTrue(dao.unassigned().isEmpty())
    }

    @Test
    fun shoppingListIsStoredAndTravelsWithTheBackup() = runBlocking {
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        dao.raiseWanted(mapOf("main" to 3, "legend" to 1))
        dao.raiseWanted(mapOf("main" to 2))
        dao.changeWanted("main", 1)
        dao.changeWanted("legend", -1)
        val saved = listOf(ShoppingEntity("main", 4))
        assertEquals(saved, dao.shopping())
        // A catalog update must not drop the list.
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        val bytes = db.exportBackup()
        dao.clearWanted()
        db.restoreBackup(db.readBackup(bytes))
        assertEquals(saved, dao.shopping())
        // Backups from earlier versions have no list. Restoring one replaces everything.
        val old = JSONObject(bytes.decodeToString()).apply { remove("shopping") }
        db.restoreBackup(db.readBackup(old.toString().encodeToByteArray()))
        assertTrue(dao.shopping().isEmpty())
    }

    @Test
    fun backupRestoresExactEditionsAndRollsBackOnFailure() = runBlocking {
        val db = open()
        val dao = db.collectionDao()
        dao.importCatalog(parseCollectionCatalog(SAMPLE_CATALOG))
        dao.changeQuantity("main-paper", 1)
        dao.changeQuantity("main-foil", 3)
        val deck = Deck("a", "Deck", listOf("legend"), listOf(DeckItem("main", 2)))
        db.deckDao().insertWithCards(deck, 1)
        val bytes = db.exportBackup()
        dao.changeQuantity("main-paper", -1)
        db.deckDao().deleteDeck("a")
        db.restoreBackup(db.readBackup(bytes))
        assertEquals(bytes.decodeToString(), db.exportBackup().decodeToString())
        assertTrue(runCatching { db.readBackup(bytes.decodeToString().replace("main-paper", "gone").encodeToByteArray()) }
            .exceptionOrNull() is MissingBackupCard)
        assertTrue(runCatching { db.readBackup("{}".encodeToByteArray()) }.isFailure)
        val broken = PlayerBackup(emptyList(), listOf(deck.copy(legendIds = listOf("bad-id"))))
        assertTrue(runCatching { db.restoreBackup(broken) }.isFailure)
        assertEquals(bytes.decodeToString(), db.exportBackup().decodeToString())
    }

    @Test
    fun downloadedCatalogSurvivesRestartAndRejectsRelabeledPrintings() = runBlocking {
        val db = open()
        val old = parseCollectionCatalog(SAMPLE_CATALOG)
        val dao = db.collectionDao()
        dao.loadBundledCatalog { SAMPLE_CATALOG.encodeToByteArray() }
        dao.changeQuantity("main-foil", 3)
        val expanded = old.copy(printings = old.printings + old.printings.last().copy(id = "new"))
        dao.applyUpdate(expanded, "new")
        assertTrue(runCatching { dao.applyUpdate(old, "older") }.isFailure)
        val swapped = expanded.copy(printings = expanded.printings.map {
            if (it.id == "main-foil") it.copy(cardId = "legend") else it
        })
        assertTrue(runCatching { dao.applyUpdate(swapped, "bad") }.isFailure)
        db.close()
        val reopened = open().collectionDao()
        assertTrue("new" in reopened.loadBundledCatalog { SAMPLE_CATALOG.encodeToByteArray() }!!)
        assertEquals(3, reopened.allPrintings().first { it.printing.id == "main-foil" }.quantity)
    }

    @Test
    fun savedDeckSurvivesReimportOwnershipRemovalAndReopen() = runBlocking {
        val db = open()
        val collection = db.collectionDao()
        val snapshot = parseCollectionCatalog(SAMPLE_CATALOG)
        collection.importCatalog(snapshot)
        collection.changeQuantity("main-paper", 1)
        collection.changeQuantity("main-foil", 1)
        collection.changeQuantity("main-foil", 1)
        collection.changeQuantity("legend-paper", 1)
        val repository = RoomDeckRepository(context, db)
        assertEquals(3, repository.catalog.first().ownedQuantities.getValue("main"))
        val deck = Deck("saved", "Local deck", listOf("legend"), listOf(DeckItem("main", 2)))
        repository.createDeck(deck)
        assertTrue(repository.saveDeck(deck))

        try {
            repository.saveDeck(deck.copy(name = "Invalid write", items = listOf(DeckItem("missing-card", 1))))
            fail("Unknown card should roll back the entire save")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            assertEquals(deck, repository.decks.first().single())
        }
        collection.changeQuantity("main-paper", -1)
        repeat(2) { collection.changeQuantity("main-foil", -1) }
        collection.importCatalog(snapshot)
        db.close()

        val reopened = RoomDeckRepository(context, open())
        assertEquals(deck, reopened.decks.first().single())
        assertEquals(0, reopened.catalog.first().ownedQuantities.getValue("main"))
        reopened.deleteDeck(deck.id)
        assertTrue(reopened.decks.first().isEmpty())
    }

    @Test
    fun upgradingVersionOneKeepsTheExistingCollection() = runBlocking {
        createLegacyCollection(1)
        val db = open()
        val printing = db.collectionDao().observePrintings().first().single()
        assertEquals(2, printing.quantity)
        assertEquals(0, printing.card.power)
        val repository = RoomDeckRepository(context, db)
        assertTrue(repository.decks.first().isEmpty())
        repository.createDeck(Deck("after-upgrade", "Upgraded"))
        assertEquals("Upgraded", repository.decks.first().single().name)
    }

    @Test
    fun upgradingVersionTwoKeepsOwnedPrintingsAndDecks() = runBlocking {
        createLegacyCollection(2) {
            execSQL("INSERT INTO decks VALUES ('saved', 'Version two deck', 1)")
            execSQL("INSERT INTO deck_items VALUES ('saved', 'main', 2, 0)")
        }

        val db = open()
        val dao = db.collectionDao()
        assertEquals(2, dao.observePrintings().first().single().quantity)
        assertEquals(
            setOf("legend-paper", "main-paper", "main-foil"),
            dao.loadBundledCatalog { SAMPLE_CATALOG.encodeToByteArray() },
        )
        assertEquals(2, dao.observePrintings().first().single { it.printing.id == "paper" }.quantity)
        val repository = RoomDeckRepository(context, db)
        assertEquals(
            Deck("saved", "Version two deck", items = listOf(DeckItem("main", 2))),
            repository.decks.first().single(),
        )
    }

    @Test
    fun upgradingVersionFiveAddsAnEmptyShoppingList() = runBlocking {
        createLegacyCollection(5) {
            execSQL("INSERT INTO decks VALUES ('saved', 'Version five deck', 1)")
            execSQL("INSERT INTO unassigned VALUES ('main', 1)")
        }
        val db = open()
        val dao = db.collectionDao()
        assertTrue(dao.shopping().isEmpty())
        dao.raiseWanted(mapOf("main" to 4))
        assertEquals(4, dao.shopping().single().wanted)
        assertEquals(3, deckCatalog(dao.allPrintings()).ownedQuantities["main"])
        assertEquals("Version five deck", db.deckDao().allDecks().single().deck.name)
    }

    private fun createLegacyCollection(schemaVersion: Int, addRows: SQLiteDatabase.() -> Unit = {}) {
        val schema = instrumentation.context.assets.open("${CollectionDatabase::class.java.name}/$schemaVersion.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        context.openOrCreateDatabase(name, android.content.Context.MODE_PRIVATE, null).use { database ->
            val entities = schema.getJSONArray("entities")
            repeat(entities.length()) { index ->
                val entity = entities.getJSONObject(index)
                val tableName = entity.getString("tableName")
                database.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
                entity.optJSONArray("indices")?.let { indices ->
                    repeat(indices.length()) { indexPosition ->
                        database.execSQL(indices.getJSONObject(indexPosition).getString("createSql").replace("\${TABLE_NAME}", tableName))
                    }
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { database.execSQL(setup.getString(it)) }
            database.execSQL("INSERT INTO cards (id, name, subtitle, type, color, cost, power, ram, unitTypes, eddies, powerLabel) " +
                "VALUES ('main', 'Test Signal', '', 'GEAR', 'BLUE', NULL, 0, 1, '[]', NULL, NULL)")
            database.execSQL("INSERT INTO card_sets VALUES ('test', 'Test Set', 'en')")
            database.execSQL("INSERT INTO card_printings VALUES ('paper', 'main', 'test', '001', NULL, NULL, NULL)")
            database.execSQL("INSERT INTO owned_printings VALUES ('paper', 2)")
            database.addRows()
            database.version = schemaVersion
        }
    }

    private companion object {
        const val SAMPLE_CATALOG = """
          {"version":1,
           "sets":[{"id":"test","name":"Test Set","language":"en"}],
           "cards":[
             {"id":"legend","name":"Relay Leader","subtitle":"","type":"LEGEND","color":"BLUE",
              "cost":null,"power":null,"ram":2,"unitTypes":[]},
             {"id":"main","name":"Test Signal","subtitle":"","type":"GEAR","color":"BLUE",
              "cost":1,"power":0,"ram":1,"unitTypes":[]}
           ],
           "printings":[
             {"id":"legend-paper","cardId":"legend","setId":"test","collectorNumber":"001"},
             {"id":"main-paper","cardId":"main","setId":"test","collectorNumber":"002"},
             {"id":"main-foil","cardId":"main","setId":"test","collectorNumber":"002","finish":"Foil"}
           ]}
        """
    }
}
