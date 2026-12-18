package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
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
import com.example.ui.theme.DisplayScaleConfig
import com.example.ui.theme.SilverErpTheme
import com.example.ui.theme.computeScaledDensity
import com.example.ui.viewmodel.SilverViewModel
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

    @Test
    fun `SAN-07 DisplayScaleConfig clamps, snaps, and computes scaled Density accurately`() {
        assertEquals(1.0f, DisplayScaleConfig.clampAndSnapFontScale(Float.NaN), 0.001f)
        assertEquals(0.80f, DisplayScaleConfig.clampAndSnapFontScale(0.2f), 0.001f)
        assertEquals(1.40f, DisplayScaleConfig.clampAndSnapFontScale(3.0f), 0.001f)
        assertEquals(1.15f, DisplayScaleConfig.clampAndSnapFontScale(1.14f), 0.001f)

        assertEquals(1.0f, DisplayScaleConfig.clampAndSnapUiScale(Float.POSITIVE_INFINITY), 0.001f)
        assertEquals(0.85f, DisplayScaleConfig.clampAndSnapUiScale(0.5f), 0.001f)
        assertEquals(1.20f, DisplayScaleConfig.clampAndSnapUiScale(2.0f), 0.001f)
        assertEquals(1.10f, DisplayScaleConfig.clampAndSnapUiScale(1.09f), 0.001f)

        val base = Density(density = 3.0f, fontScale = 1.0f)
        val defaultScaled = computeScaledDensity(screenWidthDp = 412, baseDensity = base)
        val zoomedScaled = computeScaledDensity(
            screenWidthDp = 412,
            baseDensity = base,
            fontScaleMultiplier = 1.25f,
            uiScaleMultiplier = 1.15f
        )

        assertEquals(defaultScaled.density * 1.15f, zoomedScaled.density, 0.001f)
        assertEquals(defaultScaled.fontScale * 1.25f, zoomedScaled.fontScale, 0.001f)
    }

    @Test
    fun `SAN-08 SettingsScreen font size and scaling presets update and reset via Compose UI`() {
        var fontScale = 1.0f
        var uiScale = 1.0f
        var resetCalled = false

        composeRule.setContent {
            SilverErpTheme {
                SettingsScreen(
                    currentUser = User("owner@shop.com", "Owner", "Admin"),
                    businessName = "Silver ERP",
                    currentLanguage = AppLanguage.ENGLISH,
                    currentThemeMode = AppThemeMode.LIGHT,
                    isDarkTheme = false,
                    fontScale = fontScale,
                    uiScale = uiScale,
                    onFontScaleChange = { fontScale = it },
                    onUiScaleChange = { uiScale = it },
                    onResetDisplaySettings = {
                        resetCalled = true
                        fontScale = 1.0f
                        uiScale = 1.0f
                    },
                    onToggleLanguage = {},
                    onSelectLanguage = {},
                    onToggleDarkMode = {},
                    onSelectThemeMode = {},
                    onLogout = {}
                )
            }
        }

        composeRule.onNodeWithText(EnglishStrings.displayScaleTitle).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("${EnglishStrings.scaleLarge} (115%)").performScrollTo().performClick()
        assertEquals(1.15f, fontScale, 0.001f)

        composeRule.onNodeWithText("${EnglishStrings.scaleComfortable} (110%)").performScrollTo().performClick()
        assertEquals(1.10f, uiScale, 0.001f)

        composeRule.onNodeWithText(EnglishStrings.resetToDefaultButton).performScrollTo().performClick()
        assertTrue(resetCalled)
        assertEquals(1.0f, fontScale, 0.001f)
        assertEquals(1.0f, uiScale, 0.001f)
    }

    @Test
    fun `SAN-09 SilverViewModel persists fontScale and uiScale in SharedPreferences`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("silver_erp_prefs", Context.MODE_PRIVATE).edit()
            .remove("font_scale")
            .remove("ui_scale")
            .apply()

        val vm1 = SilverViewModel(app)
        assertEquals(1.0f, vm1.fontScale.value, 0.001f)
        assertEquals(1.0f, vm1.uiScale.value, 0.001f)

        vm1.setFontScale(1.25f)
        vm1.setUiScale(1.15f)
        assertEquals(1.25f, vm1.fontScale.value, 0.001f)
        assertEquals(1.15f, vm1.uiScale.value, 0.001f)

        val vm2 = SilverViewModel(app)
        assertEquals(1.25f, vm2.fontScale.value, 0.001f)
        assertEquals(1.15f, vm2.uiScale.value, 0.001f)

        vm2.resetDisplayScaleSettings()
        assertEquals(1.0f, vm2.fontScale.value, 0.001f)
        assertEquals(1.0f, vm2.uiScale.value, 0.001f)
    }
}
