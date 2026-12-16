package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.LocalImageStorage
import com.example.data.model.Product
import com.example.data.model.PureWeightCalculator
import com.example.data.model.Shop
import com.example.data.model.StatementCalculator
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.ShopDialog
import com.example.ui.components.TransactionDialog
import com.example.ui.localization.EnglishStrings
import com.example.ui.localization.TamilStrings
import com.example.ui.theme.SilverErpTheme
import com.example.util.ReportPdfGenerator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * Regression & Chaos ("Break the App") Test Suite (REG-01 .. REG-07)
 * Tests 10,000-row scale, SQLi/XSS/Unicode fuzzing, Locale/NaN/negative math boundaries,
 * corrupt JSON restore safety, broken image paths, Compose validation, and concurrency.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class RegressionAndChaosTestSuite {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `REG-01 10000-transaction stress test for Room, StatementCalculator, and ReportPdfGenerator`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val shops = (1..10).map { idx ->
                Shop(id = idx.toLong(), shopName = "Stress Shop $idx", ownerName = "Owner $idx", phone = "900000000$idx", address = "Salem")
            }
            shops.forEach { db.shopDao().insertShop(it) }

            val txs = (1..10_000).map { idx ->
                val shopIdx = ((idx - 1) % 10) + 1
                val isDelivery = idx % 2 == 1
                Transaction(
                    id = idx.toLong(),
                    date = "2026-12-${String.format(Locale.US, "%02d", (idx % 28) + 1)}",
                    shopId = shopIdx.toLong(),
                    shopName = "Stress Shop $shopIdx",
                    type = if (isDelivery) TransactionType.DELIVERY.label else TransactionType.RETURN_KACHA.label,
                    weight = 100.0 + (idx % 50),
                    touch = 70.0,
                    pureWeight = (100.0 + (idx % 50)) * 0.70,
                    createdAt = idx.toLong()
                )
            }
            txs.forEach { db.transactionDao().insertTransaction(it) }

            val allTxs = db.transactionDao().getAllTransactions().first()
            assertEquals(10_000, allTxs.size)

            val rows = StatementCalculator.buildStatementRows(allTxs)
            assertEquals(10_000, rows.size)

            val heights = ReportPdfGenerator.computeRowHeights(rows, showShopInRows = true, includeImages = false)
            val pages = ReportPdfGenerator.paginateRows(rows.size, heights, page1StartY = 164f, nextPageStartY = 62f, maxContentY = 802f)
            assertTrue("Expected multi-page pagination for 10k rows", pages.size > 300)

            // Verify PNG image scale caps below Skia 16,384px limit for 10,000 rows
            val logicalHeight = 164f + heights.sum() + 36f
            val scale = ReportPdfGenerator.computeImageScale(logicalHeight)
            assertTrue("Scaled height must stay <= 16384px", logicalHeight * scale <= 16384.5f)
        } finally {
            db.close()
        }
    }

    @Test
    fun `REG-02 adversarial SQLi, XSS, emoji, Tamil, and 500-char string fuzzing`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val nastyName = "💎 '; DROP TABLE shops; -- <script>alert(1)</script> ஸ்ரீ லக்ஷ்மி " + "A".repeat(400)
            val nastyShop = Shop(
                id = 1L,
                shopName = nastyName,
                ownerName = "Robert'); DROP TABLE transactions;--",
                phone = "+91-999-000-1111 ext 99",
                address = "Line1\nLine2\t\"Quoted\" \\ Backslash",
                gstNumber = "33AAAAA0000A1Z5",
                notes = "🔥💯\u0000NullByteTest"
            )
            db.shopDao().insertShop(nastyShop)
            db.productDao().insertProduct(Product(id = 1L, productName = nastyName, category = "Anklets", defaultWeight = 0.0))
            db.transactionDao().insertTransaction(
                Transaction(
                    id = 1L, date = "2026-12-16", shopId = 1L, shopName = nastyName,
                    type = TransactionType.DELIVERY.label, weight = 123.45, touch = 99.9,
                    pureWeight = 123.3, remarks = nastyName
                )
            )

            // Backup & restore JSON roundtrip must survive nasty characters intact
            val json = DataBackupManager.buildBackupJsonString(
                context, db.shopDao(), db.productDao(), db.transactionDao(), includeImagesBase64 = false
            )
            val restore = DataBackupManager.performRestoreFromContent(
                context, json, db.shopDao(), db.productDao(), db.transactionDao()
            )
            assertTrue(restore.success)
            assertEquals(nastyName, db.shopDao().getShopById(1L)?.shopName)

            // Layout and text formatter must not crash on huge/emoji strings
            val rows = StatementCalculator.buildStatementRows(db.transactionDao().getAllTransactions().first())
            val layout = ReportPdfGenerator.computeColumnLayout(rows, showShopName = true, strings = TamilStrings, includePhotoColumn = true)
            assertTrue(layout.typeMaxWidth > 0f)
            val reportText = StatementCalculator.formatReportText(nastyName, rows, 123.3, 0.0, 123.3, TamilStrings, nastyName)
            assertTrue(reportText.contains(nastyName))
        } finally {
            db.close()
        }
    }

    @Test
    fun `REG-03 PureWeightCalculator boundary, NaN, Infinity, negative touch, and non-US Locale torture test`() {
        val originalLocale = Locale.getDefault()
        try {
            // Non-US Locale where DecimalFormat uses ',' instead of '.'
            Locale.setDefault(Locale.FRANCE)
            val frResult = PureWeightCalculator.calculate(6369.0, 76.0, 0.0)
            assertEquals(4840.4, frResult, 0.1)

            // Zero & negative inputs
            assertEquals(0.0, PureWeightCalculator.calculate(0.0, 76.0, 0.0), 0.001)
            assertEquals(0.0, PureWeightCalculator.calculate(-100.0, 76.0, 0.0), 0.001)
            assertEquals(0.0, PureWeightCalculator.calculate(100.0, 0.0, 10.0), 0.001)
            assertEquals(0.0, PureWeightCalculator.calculate(100.0, -50.0, 0.0), 0.001)

            // Negative effective touch (touch + adjustment <= 0) must never produce negative pure weight!
            val negEff = PureWeightCalculator.calculate(1000.0, 50.0, -80.0)
            assertTrue("Pure weight must not be negative when touchAdjustment pulls effective touch <= 0, got $negEff", negEff >= 0.0)

            // NaN and Infinity must not leak NaN/Infinity out of calculator
            val nanRes = PureWeightCalculator.calculate(Double.NaN, 76.0, 0.0)
            assertFalse("NaN input must not return NaN", nanRes.isNaN())
            val infRes = PureWeightCalculator.calculate(Double.POSITIVE_INFINITY, 76.0, 0.0)
            assertTrue("Infinity input must not return Infinity", infRes.isFinite())
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `REG-04 corrupt, truncated, and malformed JSON backup never wipes existing Room data`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.shopDao().insertShop(Shop(id = 1L, shopName = "Protected Shop", ownerName = "Owner", phone = "9999999999", address = "Salem"))

            val badPayloads = listOf(
                "",
                "not json at all {{{",
                "{}",
                """{"shops":[{"shopName":"Missing ID"}]}""",
                """{"shops":[{"id":"not_a_number","shopName":"Bad ID"}],"products":[],"transactions":[]}""",
                """{"shops":[],"products":[],"transactions":[{"id":1,"date":"2026-12-16","shopId":1,"shopName":"X","type":"Delivery"}]}"""
            )

            for (payload in badPayloads) {
                val res = DataBackupManager.performRestoreFromContent(
                    context, payload, db.shopDao(), db.productDao(), db.transactionDao()
                )
                assertFalse("Corrupt payload should fail safely: $payload", res.success)
                assertEquals("Existing shop must NEVER be wiped by corrupt JSON", 1, db.shopDao().getShopCount().first())
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `REG-05 broken, missing, and path-traversal image URIs do not crash storage or backup`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val badUris = listOf(
            "",
            "   ",
            "file:///does/not/exist/../../etc/passwd",
            "/nonexistent/path/bill.jpg",
            "content://com.fake.provider/missing/123",
            "data:image/png;base64,NOT_VALID_BASE64!!!"
        )

        for (uri in badUris) {
            val saved = LocalImageStorage.saveImageLocally(context, uri)
            assertEquals(uri.trim(), saved)
            assertFalse(LocalImageStorage.deleteImage(context, uri))
        }

        // Empty or corrupt local file in cache
        val corruptFile = File(context.cacheDir, "corrupt_test.jpg").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02))
        }
        try {
            val savedCorrupt = LocalImageStorage.saveImageLocally(context, corruptFile.absolutePath)
            assertEquals(corruptFile.absolutePath, savedCorrupt)
        } finally {
            corruptFile.delete()
        }
    }

    @Test
    fun `REG-06 Compose dialogs disable Save on invalid or empty inputs`() {
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                SilverErpTheme {
                    ShopDialog(onDismiss = {}, onSave = { _, _, _, _, _, _ -> })
                }
            }
            composeRule.mainClock.advanceTimeBy(100)
            composeRule.onNodeWithText(EnglishStrings.saveShop).assertIsNotEnabled()

            // Even whitespace-only required fields must keep Save disabled
            composeRule.onNodeWithText(EnglishStrings.shopNameRequired).performTextInput("   ")
            composeRule.onNodeWithText(EnglishStrings.ownerNameRequired).performTextInput("   ")
            composeRule.onNodeWithText(EnglishStrings.phoneRequired).performTextInput("   ")
            composeRule.mainClock.advanceTimeBy(100)
            composeRule.onNodeWithText(EnglishStrings.saveShop).assertIsNotEnabled()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `REG-06b TransactionDialog disables Save on non-numeric or zero weight and touch`() {
        val shop = Shop(id = 1L, shopName = "Test Shop", ownerName = "Owner", phone = "9999999999", address = "Salem")
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.setContent {
                SilverErpTheme {
                    TransactionDialog(
                        shops = listOf(shop),
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
            composeRule.mainClock.advanceTimeBy(100)
            composeRule.onNodeWithText(EnglishStrings.saveTransaction).assertIsNotEnabled()

            // Non-numeric / Infinity / 0 inputs must keep Save disabled
            composeRule.onNodeWithText(EnglishStrings.weightFieldLabel).performTextInput("Infinity")
            composeRule.onNodeWithText(EnglishStrings.touchFieldLabel).performTextInput("75")
            composeRule.mainClock.advanceTimeBy(100)
            composeRule.onNodeWithText(EnglishStrings.saveTransaction).assertIsNotEnabled()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `REG-07 concurrent coroutine transaction inserts maintain data integrity`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.shopDao().insertShop(Shop(id = 1L, shopName = "Concurrent Shop", ownerName = "Owner", phone = "9999999999", address = "Salem"))
            val jobs = (1..50).map { idx ->
                async {
                    db.transactionDao().insertTransaction(
                        Transaction(
                            id = idx.toLong(),
                            date = "2026-12-16",
                            shopId = 1L,
                            shopName = "Concurrent Shop",
                            type = TransactionType.DELIVERY.label,
                            weight = 100.0,
                            touch = 80.0,
                            pureWeight = 80.0,
                            createdAt = idx.toLong()
                        )
                    )
                }
            }
            jobs.awaitAll()
            val all = db.transactionDao().getAllTransactions().first()
            assertEquals(50, all.size)
            assertEquals(4000.0, all.sumOf { it.pureWeight }, 0.01)
        } finally {
            db.close()
        }
    }
}
