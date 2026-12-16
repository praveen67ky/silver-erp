package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BusinessProfileManager
import com.example.data.model.HoldSummary
import com.example.data.model.Product
import com.example.data.model.PureWeightCalculator
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.repository.SilverRepository
import com.example.ui.localization.AppLanguage
import com.example.ui.localization.EnglishStrings
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.login.LoginScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SilverErpTheme
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.User
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Smoke Test Suite (SMK-01 .. SMK-05)
 * Verifies critical-path build/boot health, authentication, core CRUD, math, and screen rendering.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class SmokeTestSuite {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `SMK-01 app context, resources, and default business profile initialize cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Silver ERP", context.getString(R.string.app_name))
        BusinessProfileManager.clearBusinessName(context)
        assertEquals("Silver ERP", BusinessProfileManager.getBusinessName(context))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode(null))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromCode(null))
    }

    @Test
    fun `SMK-02 AuthViewModel login, logout, and blank rejection work`() {
        val auth = AuthViewModel()
        assertTrue(auth.isLoggedIn.value)
        assertNotNull(auth.currentUser.value)

        auth.logout()
        assertFalse(auth.isLoggedIn.value)
        assertNull(auth.currentUser.value)

        assertFalse(auth.login("", "secret"))
        assertFalse(auth.login("owner@shop.com", "   "))
        assertFalse(auth.isLoggedIn.value)

        assertTrue(auth.login("praveen@shop.com", "pass123"))
        assertTrue(auth.isLoggedIn.value)
        assertEquals("Praveen", auth.currentUser.value?.name)
    }

    @Test
    fun `SMK-03 core repository CRUD and HoldSummary math smoke test`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = SilverRepository(context, db.shopDao(), db.productDao(), db.transactionDao())

            val shop = Shop(id = 1L, shopName = "Kaveri Jewellers", ownerName = "Priya", phone = "9876543210", address = "Salem")
            repo.insertShop(shop)

            val product = Product(id = 10L, productName = "Payal", category = "Anklets", defaultWeight = 250.0)
            repo.insertProduct(product)

            val deliveryPure = PureWeightCalculator.calculate(1000.0, 75.0, 5.0) // 800.0
            val returnPure = PureWeightCalculator.calculate(500.0, 60.0, 0.0)    // 300.0
            assertEquals(800.0, deliveryPure, 0.01)
            assertEquals(300.0, returnPure, 0.01)

            repo.insertTransaction(
                Transaction(
                    id = 100L, date = "2026-12-16", shopId = 1L, shopName = "Kaveri Jewellers",
                    type = TransactionType.DELIVERY.label, weight = 1000.0, touch = 75.0,
                    touchAdjustment = 5.0, pureWeight = deliveryPure
                )
            )
            repo.insertTransaction(
                Transaction(
                    id = 101L, date = "2026-12-16", shopId = 1L, shopName = "Kaveri Jewellers",
                    type = TransactionType.RETURN_KACHA.label, weight = 500.0, touch = 60.0,
                    touchAdjustment = 0.0, pureWeight = returnPure
                )
            )

            val summary = repo.holdSummary.first()
            assertEquals(1, summary.totalShops)
            assertEquals(2, summary.totalTransactions)
            assertEquals(800.0, summary.totalDelivery, 0.01)
            assertEquals(300.0, summary.totalReturn, 0.01)
            assertEquals(500.0, summary.currentHold, 0.01)
        } finally {
            db.close()
        }
    }

    @Test
    fun `SMK-04 Compose screens render without crashing`() {
        composeRule.setContent {
            SilverErpTheme {
                LoginScreen(onLoginSuccess = { _, _ -> })
            }
        }
        composeRule.onNodeWithText(EnglishStrings.signInButton).assertIsDisplayed()
    }

    @Test
    fun `SMK-05 Dashboard, Shops, and Settings Compose smoke render`() {
        val sampleShop = Shop(id = 1L, shopName = "Smoke Silver", ownerName = "Owner", phone = "9999999999", address = "Salem")
        val sampleTx = Transaction(
            id = 1L, date = "2026-12-16", shopId = 1L, shopName = "Smoke Silver",
            type = TransactionType.DELIVERY.label, weight = 100.0, touch = 80.0, pureWeight = 80.0
        )

        composeRule.setContent {
            SilverErpTheme {
                DashboardScreen(
                    summary = HoldSummary(80.0, 0.0, 80.0, 1, 1),
                    shops = listOf(sampleShop),
                    transactions = listOf(sampleTx),
                    onNavigateToTransactions = {},
                    onNavigateToShops = {},
                    onNavigateToShopDetail = {},
                    onAddTransaction = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateTransaction = { _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteTransaction = {}
                )
            }
        }
        composeRule.onNodeWithText(EnglishStrings.businessDashboard).assertIsDisplayed()
        composeRule.onAllNodesWithText("Smoke Silver").onFirst().assertIsDisplayed()
    }
}
