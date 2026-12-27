package com.example.cyberpunktcg.data.local.collection

import android.content.Context
import androidx.room.AutoMigration
import com.example.cyberpunktcg.data.local.decks.SideboardEntity
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.example.cyberpunktcg.data.local.decks.DeckDao
import com.example.cyberpunktcg.data.local.decks.DeckEntity
import com.example.cyberpunktcg.data.local.decks.DeckItemEntity
import com.example.cyberpunktcg.data.local.decks.DeckLegendEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest

// Decks and the collection use one database because decks refer to cards in the collection.
@Database(
    entities = [
        CardEntity::class, CardSetEntity::class, CardPrintingEntity::class, OwnedPrintingEntity::class,
        DeckEntity::class, DeckLegendEntity::class, DeckItemEntity::class, CatalogImportEntity::class,
        SideboardEntity::class, UnassignedEntity::class, ScanSessionEntity::class,
        ShoppingEntity::class,
    ],
    version = 6,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6)],
    exportSchema = true,
)
@TypeConverters(CollectionConverters::class)
internal abstract class CollectionDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao
    abstract fun deckDao(): DeckDao

    // Share one Room database. Use the app context so Room does not hold on to either Activity.
    companion object {
        @Volatile private var instance: CollectionDatabase? = null

        // Check again after taking the lock. Another caller may have opened the database first.
        fun get(context: Context): CollectionDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                CollectionDatabase::class.java,
                "collection.db",
            ).build().also { instance = it }
        }
    }
}

// The collection uses this DAO to load the catalog and read or change how many copies are
// owned.
@Dao
internal abstract class CollectionDao {
    private val catalogLoadLock = Mutex()
    private var bundledPrintingIds: Set<String>? = null

    // Read each edition with its card, set and owned count. Room sends a new list when those
    // rows change.
    @Transaction
    @Query("SELECT * FROM card_printings ORDER BY id")
    abstract fun observePrintings(): Flow<List<CollectionPrinting>>

    // Return the IDs from the catalog file, or null if the file is missing.
    suspend fun loadBundledCatalog(readAsset: () -> ByteArray?): Set<String>? = catalogLoadLock.withLock {
        // Keep these IDs in memory so the next screen can skip opening the file.
        bundledPrintingIds?.let { return@withLock it }
        currentImport()?.takeIf { it.fingerprint.startsWith("api:") }?.let { saved ->
            return@withLock saved.printingIds.toSet().also { bundledPrintingIds = it }
        }
        val bytes = readAsset() ?: return@withLock null
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        // Save the IDs with a hash of the file. If the file is the same after a restart, skip
        // the import.
        val imported = findCatalogImport(fingerprint) ?: run {
            val catalog = parseCollectionCatalog(bytes.decodeToString())
            val state = CatalogImportEntity(fingerprint, catalog.printings.map { it.id })
            writeCatalog(catalog, state)
            state
        }
        imported.printingIds.toSet().also { bundledPrintingIds = it }
    }

    @Query("SELECT * FROM catalog_import WHERE id = 0")
    abstract suspend fun currentImport(): CatalogImportEntity?

    @Query("SELECT * FROM catalog_import WHERE id = 0")
    abstract fun observeImport(): Flow<CatalogImportEntity?>

    @Transaction
    @Query("SELECT * FROM card_printings ORDER BY id")
    abstract suspend fun allPrintings(): List<CollectionPrinting>

    suspend fun applyUpdate(catalog: CollectionCatalog, hash: String) = catalogLoadLock.withLock {
        catalog.validateAgainst(allPrintings())
        val state = CatalogImportEntity("api:" + hash, catalog.printings.map { it.id })
        writeCatalog(catalog, state)
        bundledPrintingIds = state.printingIds.toSet()
    }

    // A manual import clears the saved check for the app's catalog file.
    suspend fun importCatalog(catalog: CollectionCatalog) = catalogLoadLock.withLock {
        bundledPrintingIds = null
        writeCatalog(catalog, state = null)
    }

    // Save the cards and the import status together. If the write fails, Room rolls back both.
    @Transaction
    protected open suspend fun writeCatalog(catalog: CollectionCatalog, state: CatalogImportEntity?) {
        if (state != null && findCatalogImport(state.fingerprint) != null) return

        // Update rows in place so they keep their links to owned copies.
        upsertSets(catalog.sets)
        upsertCards(catalog.cards)
        upsertPrintings(catalog.printings)
        if (state == null) clearCatalogImport() else upsertCatalogImport(state)
    }

    // Read and write the count together so two taps cannot use the same old count.
    // No row means the user owns zero copies.
    @Transaction
    open suspend fun changeQuantity(printingId: String, delta: Int): Boolean {
        require(delta == -1 || delta in 1..999)
        val current = findQuantity(printingId) ?: 0
        // Use Long for the sum so adding one to the largest Int does not turn it negative.
        if (current.toLong() + delta > Int.MAX_VALUE) return false
        val quantity = (current.toLong() + delta).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        // At zero copies, remove the entry from Owned. The edition stays in the catalog.
        if (quantity == 0) {
            deleteOwned(printingId)
        } else {
            upsertOwned(OwnedPrintingEntity(printingId, quantity))
        }
        return quantity != current
    }

    @Upsert
    protected abstract suspend fun upsertSets(sets: List<CardSetEntity>)

    @Upsert
    protected abstract suspend fun upsertCards(cards: List<CardEntity>)

    @Upsert
    protected abstract suspend fun upsertPrintings(printings: List<CardPrintingEntity>)

    @Query("SELECT * FROM catalog_import WHERE id = 0 AND fingerprint = :fingerprint")
    protected abstract suspend fun findCatalogImport(fingerprint: String): CatalogImportEntity?

    @Upsert
    protected abstract suspend fun upsertCatalogImport(state: CatalogImportEntity)

    @Query("DELETE FROM catalog_import")
    protected abstract suspend fun clearCatalogImport()

    @Query("SELECT * FROM scan_session WHERE id = 0")
    abstract suspend fun session(): ScanSessionEntity?

    @androidx.room.Insert
    abstract suspend fun startSession(row: ScanSessionEntity)

    @Query("UPDATE scan_session SET payload = :payload WHERE token = :token")
    abstract suspend fun updateSession(token: String, payload: String): Int

    @Query("DELETE FROM scan_session WHERE token = :token")
    abstract suspend fun endSession(token: String): Int

    @Query("DELETE FROM unassigned")
    abstract suspend fun clearUnassigned()

    @Upsert
    abstract suspend fun putUnassigned(row: UnassignedEntity)

    @Query("SELECT * FROM unassigned ORDER BY cardId")
    abstract suspend fun unassigned(): List<UnassignedEntity>

    @Query("SELECT quantity FROM unassigned WHERE cardId = :cardId")
    abstract suspend fun unassignedCount(cardId: String): Int?

    @Query("SELECT cardId FROM card_printings WHERE id = :printingId")
    abstract suspend fun cardOf(printingId: String): String?

    @Query("DELETE FROM unassigned WHERE cardId = :cardId")
    protected abstract suspend fun removeUnassigned(cardId: String)

    // A null edition explicitly removes copies. Never decrement on a failed transfer.
    @Transaction
    open suspend fun assign(cardId: String, printingId: String?, amount: Int): Boolean {
        val current = unassignedCount(cardId) ?: return false
        if (amount !in 1..current) return false
        if (printingId != null) {
            if (cardOf(printingId) != cardId) return false
            val total = (findQuantity(printingId) ?: 0).toLong() + amount
            if (total > Int.MAX_VALUE) return false
            upsertOwned(OwnedPrintingEntity(printingId, total.toInt()))
        }
        if (amount == current) removeUnassigned(cardId)
        else putUnassigned(UnassignedEntity(cardId, current - amount))
        return true
    }

    // Undo a removal. The card may have no unassigned row by now.
    @Transaction
    open suspend fun restoreUnassigned(cardId: String, amount: Int): Boolean {
        val total = (unassignedCount(cardId) ?: 0).toLong() + amount
        if (amount < 1 || total > Int.MAX_VALUE) return false
        putUnassigned(UnassignedEntity(cardId, total.toInt()))
        return true
    }

    @Query("SELECT * FROM shopping_list ORDER BY cardId")
    abstract fun observeShopping(): Flow<List<ShoppingEntity>>

    @Query("SELECT * FROM shopping_list ORDER BY cardId")
    abstract suspend fun shopping(): List<ShoppingEntity>

    // Adding the same deck twice must not double the list.
    @Transaction
    open suspend fun raiseWanted(wanted: Map<String, Int>) {
        wanted.forEach { (cardId, count) ->
            if (count > (wantedCount(cardId) ?: 0)) putWanted(ShoppingEntity(cardId, count))
        }
    }

    @Transaction
    open suspend fun changeWanted(cardId: String, delta: Int) {
        val count = (wantedCount(cardId) ?: 0) + delta
        if (count > 0) putWanted(ShoppingEntity(cardId, count)) else removeWanted(cardId)
    }

    @Upsert
    abstract suspend fun putWanted(row: ShoppingEntity)

    @Query("DELETE FROM shopping_list WHERE cardId = :cardId")
    abstract suspend fun removeWanted(cardId: String)

    @Query("DELETE FROM shopping_list")
    abstract suspend fun clearWanted()

    @Query("SELECT wanted FROM shopping_list WHERE cardId = :cardId")
    protected abstract suspend fun wantedCount(cardId: String): Int?

    @Query("DELETE FROM owned_printings")
    abstract suspend fun clearOwned()

    @Upsert
    abstract suspend fun upsertOwned(printing: OwnedPrintingEntity)

    @Query("SELECT quantity FROM owned_printings WHERE printingId = :printingId")
    protected abstract suspend fun findQuantity(printingId: String): Int?

    @Query("DELETE FROM owned_printings WHERE printingId = :printingId")
    protected abstract suspend fun deleteOwned(printingId: String)
}
