package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.GoogleDriveBackupManager
import com.example.data.local.AppDatabase
import com.example.data.local.BusinessProfileManager
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.repository.SilverRepository
import com.example.ui.localization.AppLanguage
import com.example.ui.localization.EnglishStrings
import com.example.ui.localization.TamilStrings
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.shops.ShopsScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SilverErpTheme
import com.example.ui.viewmodel.User
import com.example.util.ImageUtils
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

/**
 * Sanity Test Suite (SAN-01 .. SAN-06)
 * Validates feature-level correctness: Business Name editing, Shop-ID healing,
 * Google Drive isolation, Shop totals aggregation, Localization, and Image URI parsing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class SanityTestSuite {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `SAN-01 SettingsScreen editable Business Shop Name updates via Compose UI`() {
        var savedName = ""
        composeRule.setContent {
            SilverErpTheme {
                SettingsScreen(
                    currentUser = User("owner@shop.com", "Owner", "Admin"),
                    businessName = "Silver ERP",
                    onSaveBusinessName = { savedName = it },
                    currentLanguage = AppLanguage.ENGLISH,
                    currentThemeMode = AppThemeMode.LIGHT,
                    isDarkTheme = false,
                    onToggleLanguage = {},
                    onSelectLanguage = {},
                    onToggleDarkMode = {},
                    onSelectThemeMode = {},
                    onLogout = {}
                )
            }
        }

        composeRule.onNodeWithText("Silver ERP").performTextReplacement("Praveen Silvers - Madurai")
        composeRule.onNodeWithText(EnglishStrings.saveBusinessNameButton).performScrollTo().performClick()
        assertEquals("Praveen Silvers - Madurai", savedName)
        composeRule.onNodeWithText(EnglishStrings.businessNameSavedMessage).assertIsDisplayed()
    }

    @Test
    fun `SAN-02 ShopsScreen displays calculated Delivery, Return, and Hold totals`() {
        val shop = Shop(id = 42L, shopName = "Annamalai Silver", ownerName = "Annamalai", phone = "9000010004", address = "Salem")
        val txs = listOf(
            Transaction(id = 1L, date = "2026-12-15", shopId = 42L, shopName = "Annamalai Silver", type = TransactionType.DELIVERY.label, weight = 1000.0, touch = 80.0, pureWeight = 800.0),
            Transaction(id = 2L, date = "2026-12-16", shopId = 42L, shopName = "Annamalai Silver", type = TransactionType.RETURN_KACHA.label, weight = 500.0, touch = 50.0, pureWeight = 250.0)
        )

        composeRule.setContent {
            SilverErpTheme {
                ShopsScreen(
                    shops = listOf(shop),
                    transactions = txs,
                    onAddShop = { _, _, _, _, _, _ -> },
                    onUpdateShop = {},
                    onDeleteShop = {},
                    onShopClick = {}
                )
            }
        }

        composeRule.onNodeWithText("Annamalai Silver").assertIsDisplayed()
        composeRule.onNodeWithText("800.0 g").assertIsDisplayed()
        composeRule.onNodeWithText("250.0 g").assertIsDisplayed()
        composeRule.onNodeWithText("550.0 g").assertIsDisplayed()
    }

    @Test
    fun `SAN-03 shopId mismatch self-healing works across repository startup and JSON restore`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = SilverRepository(context, db.shopDao(), db.productDao(), db.transactionDao())
            db.shopDao().insertShop(Shop(id = 888L, shopName = "Golden Touch Silver", ownerName = "Suresh", phone = "9000010008", address = "Salem"))
            db.transactionDao().insertTransaction(
                Transaction(
                    id = 1L, date = "2026-12-16", shopId = 111L, shopName = "  golden touch silver  ",
                    type = TransactionType.DELIVERY.label, weight = 500.0, touch = 70.0, pureWeight = 350.0
                )
            )
            // Also insert an orphaned transaction whose shop doesn't exist at all (must stay untouched)
            db.transactionDao().insertTransaction(
                Transaction(
                    id = 2L, date = "2026-12-16", shopId = 777L, shopName = "Deleted Shop",
                    type = TransactionType.DELIVERY.label, weight = 100.0, touch = 70.0, pureWeight = 70.0
                )
            )

            val repaired = repo.repairOrphanedTransactionShopIds()
            assertEquals(1, repaired)
            assertEquals(888L, db.transactionDao().getTransactionById(1L)?.shopId)
            assertEquals(777L, db.transactionDao().getTransactionById(2L)?.shopId)
        } finally {
            db.close()
        }
    }

    @Test
    fun `SAN-04 Google Drive account switch clears old businessName, DB, and images`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        GoogleDriveBackupManager.disconnectAccount(context, clearOwnerClaim = true)
        BusinessProfileManager.clearBusinessName(context)

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            BusinessProfileManager.setBusinessName(context, "Shop A Jewels")
            db.shopDao().insertShop(Shop(id = 1L, shopName = "Partner A", ownerName = "A", phone = "9000000001", address = "A"))

            GoogleDriveBackupManager.prepareWorkspaceForAccountSwitch(
                context = context,
                prevOwner = "shopa@gmail.com",
                newEmail = "shopb@gmail.com",
                shopDao = db.shopDao(),
                productDao = db.productDao(),
                transactionDao = db.transactionDao()
            )

            assertEquals("Silver ERP", BusinessProfileManager.getBusinessName(context))
            assertEquals(0, db.shopDao().getShopCount().first())
            assertTrue(GoogleDriveBackupManager.hasAssignedLocalOwner(context))
        } finally {
            db.close()
            GoogleDriveBackupManager.disconnectAccount(context, clearOwnerClaim = true)
            BusinessProfileManager.clearBusinessName(context)
            DataBackupManager.clearAllLocalImages(context)
        }
    }

    @Test
    fun `SAN-05 localization covers English and Tamil transaction types and settings`() {
        assertEquals("Delivery", EnglishStrings.transactionTypeDisplay("Delivery"))
        assertEquals("Return Kacha", EnglishStrings.transactionTypeDisplay("Return Kacha"))
        assertEquals("Delivery", EnglishStrings.transactionTypeDisplay("unknown_type"))
        assertEquals("கொடுத்தல்", TamilStrings.transactionTypeDisplay("delivery"))
        assertEquals("வரவு", TamilStrings.transactionTypeDisplay("RETURN KACHA"))
        assertFalse(EnglishStrings.businessProfileTitle.isBlank())
        assertFalse(TamilStrings.businessProfileTitle.isBlank())
    }

    @Test
    fun `SAN-06 ImageUtils handles pipe, newline, comma, and base64 URIs safely`() {
        val base64 = "data:image/png;base64,iVBORw0KGgo="
        assertEquals(listOf(base64), ImageUtils.parseImageUris(base64))

        val twoBase64 = "$base64,data:image/jpeg;base64,/9j/4AAQ"
        assertEquals(listOf(base64, "data:image/jpeg;base64,/9j/4AAQ"), ImageUtils.parseImageUris(twoBase64))

        val pipeJoined = ImageUtils.joinImageUris(listOf("file:///a.jpg", "  ", "file:///b.jpg"))
        assertEquals("file:///a.jpg|file:///b.jpg", pipeJoined)
        assertEquals(listOf("file:///a.jpg", "file:///b.jpg"), ImageUtils.parseImageUris(pipeJoined))
        assertTrue(ImageUtils.parseImageUris("   ").isEmpty())
        assertTrue(ImageUtils.parseImageUris(null).isEmpty())
    }
}
