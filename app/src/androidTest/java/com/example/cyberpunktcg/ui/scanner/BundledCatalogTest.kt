package com.example.cyberpunktcg.ui.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cyberpunktcg.BuildConfig
import com.example.cyberpunktcg.data.local.collection.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BundledCatalogTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun bundledCatalogRoundTripsThroughCardAndPrintingIds() = runBlocking {
        val catalog = context.assets.open("collection/catalog.json").bufferedReader().use {
            parseCollectionCatalog(it.readText())
        }
        check(catalog.printings.isNotEmpty())
        val sets = catalog.sets.associateBy { it.id }
        val cards = catalog.cards.associateBy { it.id }
        val rows = catalog.printings.map { p ->
            CollectionPrinting(p, cards.getValue(p.cardId), sets.getValue(p.setId), null)
        }
        for (row in rows.distinctBy { it.card.id }) {
            val matches = matchScannerCards(row.card.id, rows)
            assertEquals(row.card.id, matches.first().card.id)
            assertEquals(rows.count { it.card.id == row.card.id }, matches.single().editions.size)
        }
        if (!BuildConfig.SAMPLE_CATALOG) {
            for (p in catalog.printings.distinctBy { it.imagePath }) {
                assertNotNull(originalUrl(p.imagePath))
                val bitmap = context.assets.open("collection/" + p.imagePath).use { BitmapFactory.decodeStream(it) }
                assertNotNull(bitmap)
                bitmap.recycle()
            }
            // Diagnostic sample, not a proxy for physical camera accuracy.
            val reader = ScannerTextRecognizer()
            val sample = rows.distinctBy { it.card.id }.take(160)
            val file = File.createTempFile("ocr-catalog", ".jpg", context.cacheDir)
            var found = 0
            var automatic = 0
            var wrong = 0
            try {
                for (row in sample) {
                    val bitmap = context.assets.open("collection/" + row.printing.imagePath)
                        .use { BitmapFactory.decodeStream(it) }
                    val large = Bitmap.createScaledBitmap(bitmap, bitmap.width * 4, bitmap.height * 4, true)
                    file.outputStream().use { large.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                    bitmap.recycle()
                    large.recycle()
                    val text = reader.recognize(file)
                    when (identifyScan(text, rows).cardId) {
                        row.card.id -> automatic++
                        null -> Unit
                        else -> wrong++
                    }
                    if (matchScannerCards(text, rows).any { it.card.id == row.card.id }) found++
                }
            } finally {
                file.delete()
            }
            Log.i("CatalogCheck", "OCR found $found of ${sample.size} in thumbnail sample. Stack recognized $automatic, incorrect $wrong")
        }
    }
}
