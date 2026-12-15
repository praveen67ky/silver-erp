package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.PureWeightCalculator
import com.example.data.model.StatementCalculator
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.localization.AppLanguage
import com.example.ui.localization.EnglishStrings
import com.example.ui.localization.TamilStrings
import com.example.ui.theme.AppThemeMode
import com.example.util.ReportPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("KKY", appName)
  }

  @Test
  fun `test pure weight calculation formula`() {
    // Spec Example: 6369 weight @ 76.00 touch = 4840.4 pure weight
    val pure1 = PureWeightCalculator.calculate(6369.0, 76.00, 0.0)
    assertEquals(4840.4, pure1, 0.1)

    // Spec Example: 3616 weight @ 67.02 touch = 2423.4 pure weight
    val pure2 = PureWeightCalculator.calculate(3616.0, 67.02, 0.0)
    assertEquals(2423.4, pure2, 0.1)

    // Spec Example: 1415 weight @ 65.59 touch = 928.1 pure weight
    val pure3 = PureWeightCalculator.calculate(1415.0, 65.59, 0.0)
    assertEquals(928.1, pure3, 0.1)
  }

  @Test
  fun `test statement running balance calculation`() {
    val txs = listOf(
      Transaction(
        id = 3,
        date = "2026-07-25",
        shopId = 1,
        shopName = "Shop A",
        type = TransactionType.RETURN_KACHA.label,
        weight = 5000.0,
        touch = 70.0,
        pureWeight = 3500.0,
        createdAt = 300L
      ),
      Transaction(
        id = 1,
        date = "2026-07-23",
        shopId = 1,
        shopName = "Shop A",
        type = TransactionType.DELIVERY.label,
        weight = 6369.0,
        touch = 65.0,
        touchAdjustment = 11.0,
        pureWeight = 4840.4,
        createdAt = 100L
      ),
      Transaction(
        id = 2,
        date = "2026-07-23",
        shopId = 1,
        shopName = "Shop A",
        type = TransactionType.RETURN_KACHA.label,
        weight = 3616.0,
        touch = 67.02,
        pureWeight = 2423.4,
        createdAt = 200L
      )
    )

    val rows = StatementCalculator.buildStatementRows(txs)
    assertEquals(3, rows.size)
    assertEquals(4840.4, rows[0].runningBalance, 0.01)
    assertEquals(2417.0, rows[1].runningBalance, 0.01)
    assertEquals(-1083.0, rows[2].runningBalance, 0.01)

    val textReport = StatementCalculator.formatReportText("Shop A", rows, 4840.4, 5923.4, -1083.0)
    assertTrue(textReport.contains("Balance(g)"))
    assertTrue(textReport.contains("-1083.0"))
  }

  @Test
  fun `test tamil language localization and report formatting`() {
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode(null))
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
    assertEquals(AppLanguage.TAMIL, AppLanguage.fromCode("ta"))

    assertEquals("Delivery", EnglishStrings.transactionTypeDisplay(TransactionType.DELIVERY.label))
    assertEquals("Return Kacha", EnglishStrings.transactionTypeDisplay(TransactionType.RETURN_KACHA.label))
    assertEquals("கொடுத்தல்", TamilStrings.transactionTypeDisplay(TransactionType.DELIVERY.label))
    assertEquals("வரவு", TamilStrings.transactionTypeDisplay(TransactionType.RETURN_KACHA.label))
    assertEquals("தற்போதய கடை இருப்பு", TamilStrings.colBalanceShort)
    assertEquals("தற்போதய கடை இருப்பு", TamilStrings.colBalanceFull)
    assertEquals("தற்போதய கடை இருப்பு", TamilStrings.currentHold)
    assertTrue(TamilStrings.formulaCardHold.startsWith("தற்போதய கடை இருப்பு"))

    val rows = StatementCalculator.buildStatementRows(
      listOf(
        Transaction(
          id = 1,
          date = "2026-07-23",
          shopId = 1,
          shopName = "ராஜா ஜூவல்லர்ஸ்",
          type = TransactionType.DELIVERY.label,
          weight = 1000.0,
          touch = 65.0,
          pureWeight = 650.0,
          createdAt = 100L
        )
      )
    )
    val tamilReport = StatementCalculator.formatReportText(
      shopName = TamilStrings.allShops,
      rows = rows,
      totalDelivery = 650.0,
      totalReturn = 0.0,
      currentHold = 650.0,
      strings = TamilStrings
    )
    assertTrue(tamilReport.contains("அனைத்து கடைகள்"))
    assertTrue(tamilReport.contains("கொடுத்தல்"))
    assertTrue(tamilReport.contains("தற்போதய கடை இருப்பு"))
  }

  @Test
  fun `test variable height pdf pagination`() {
    val heights = listOf(76f, 76f, 26f, 76f, 76f)
    val pages = ReportPdfGenerator.paginateRows(
      rowCount = heights.size,
      rowHeights = heights,
      page1StartY = 164f,
      nextPageStartY = 62f,
      maxContentY = 350f
    )
    // Page 1 available: 350 - 164 = 186 -> fits 76 + 76 + 26 = 178
    // Page 2 fits remaining 76 + 76 = 152
    assertEquals(2, pages.size)
    assertEquals(listOf(0, 1, 2), pages[0])
    assertEquals(listOf(3, 4), pages[1])

    val rows = listOf(
      com.example.data.model.StatementRow(
        Transaction(id = 1, date = "2026-07-23", shopId = 1, shopName = "Shop A", type = TransactionType.DELIVERY.label, weight = 100.0, touch = 70.0, pureWeight = 70.0, imageUri = "https://example.com/bill.jpg"),
        runningBalance = 70.0
      ),
      com.example.data.model.StatementRow(
        Transaction(id = 2, date = "2026-07-24", shopId = 1, shopName = "Shop A", type = TransactionType.DELIVERY.label, weight = 100.0, touch = 70.0, pureWeight = 70.0, imageUri = ""),
        runningBalance = 140.0
      )
    )
    assertEquals(listOf(76f, 34f), ReportPdfGenerator.computeRowHeights(rows, showShopInRows = true, includeImages = true))
    assertEquals(listOf(76f, 26f), ReportPdfGenerator.computeRowHeights(rows, showShopInRows = false, includeImages = true))
    assertEquals(listOf(34f, 34f), ReportPdfGenerator.computeRowHeights(rows, showShopInRows = true, includeImages = false))
    assertEquals(listOf(26f, 26f), ReportPdfGenerator.computeRowHeights(rows, showShopInRows = false, includeImages = false))
  }

  @Test
  fun `test auto fit report column layout has balanced non overlapping spacing`() {
    val rows = listOf(
      com.example.data.model.StatementRow(
        Transaction(
          id = 1,
          date = "2026-07-23",
          shopId = 1,
          shopName = "ராஜா ஜூவல்லர்ஸ்",
          type = TransactionType.DELIVERY.label,
          weight = 6369.0,
          touch = 65.0,
          touchAdjustment = 11.0,
          pureWeight = 4840.4,
          imageUri = "https://example.com/1.jpg|https://example.com/2.jpg"
        ),
        runningBalance = 4840.4
      )
    )

    val pdfLayout = ReportPdfGenerator.computeColumnLayout(
      rows = rows,
      showShopName = true,
      strings = TamilStrings,
      includePhotoColumn = true
    )
    assertTrue(pdfLayout.gap >= 3f)
    assertTrue(pdfLayout.typeLeftX > pdfLayout.dateLeftX)
    assertTrue(pdfLayout.weightRightX - pdfLayout.weightWidth > pdfLayout.typeLeftX)
    assertTrue(pdfLayout.touchRightX - pdfLayout.touchWidth > pdfLayout.weightRightX)
    assertTrue(pdfLayout.pureRightX - pdfLayout.pureWidth > pdfLayout.touchRightX)
    assertTrue(pdfLayout.balanceRightX - pdfLayout.balanceWidth > pdfLayout.pureRightX)
    assertTrue(pdfLayout.photoLeftX > pdfLayout.balanceRightX)

    val imageLayout = ReportPdfGenerator.computeColumnLayout(
      rows = rows,
      showShopName = true,
      strings = TamilStrings,
      includePhotoColumn = false
    )
    assertTrue(imageLayout.gap > pdfLayout.gap)
    assertTrue(imageLayout.balanceRightX < 571f)
  }

  @Test
  fun `test theme mode persistence mapping and dark mode strings`() {
    assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromCode(null))
    assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromCode("system"))
    assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromCode("light"))
    assertEquals(AppThemeMode.DARK, AppThemeMode.fromCode("dark"))
    assertEquals("Appearance & Theme", EnglishStrings.themeTitle)
    assertTrue(TamilStrings.darkModeTitle.contains("Dark Mode"))
  }

  @Test
  fun `test product pdf row heights and pagination`() {
    val products = listOf(
      com.example.data.model.Product(id = 1, productName = "Payal", category = "Anklets", defaultWeight = 250.0, imageUri = "https://example.com/payal.jpg"),
      com.example.data.model.Product(id = 2, productName = "Chains", category = "Chains", defaultWeight = 100.0, imageUri = ""),
      com.example.data.model.Product(id = 3, productName = "Rings", category = "Rings", defaultWeight = 50.0, imageUri = "data:image/png;base64,iVBORw0KGgo=")
    )
    val heights = ReportPdfGenerator.computeProductRowHeights(products)
    assertEquals(listOf(212f, 58f, 212f), heights)

    val pages = ReportPdfGenerator.paginateRows(
      rowCount = heights.size,
      rowHeights = heights,
      page1StartY = 148f,
      nextPageStartY = 48f,
      maxContentY = 420f
    )
    // Page 1 available: 420 - 148 = 272 -> fits 212 + 58 = 270
    // Page 2 fits remaining 212
    assertEquals(2, pages.size)
    assertEquals(listOf(0, 1), pages[0])
    assertEquals(listOf(2), pages[1])
  }

  @Test
  fun `test all shops 1000 transactions layout and pagination`() {
    val shopNames = listOf(
      "Sri Lakshmi Silver", "Kaveri Jewellers", "Muthu Silver Works", "Vijay Jewellery",
      "Annamalai Silver", "Sakthi Metals", "Om Silver Palace", "Meena Jewellers",
      "Golden Touch Silver", "Royal Silver Mart"
    )
    val txs = (1..1000).map { i ->
      val shopIdx = i % shopNames.size
      val isDelivery = i % 2 == 0
      Transaction(
        id = 1797362600000L + i,
        date = "2026-%02d-%02d".format((i % 12) + 1, (i % 28) + 1),
        shopId = 1797362598449L + shopIdx,
        shopName = shopNames[shopIdx],
        type = if (isDelivery) TransactionType.DELIVERY.label else TransactionType.RETURN_KACHA.label,
        weight = 1000.0 + i,
        touch = 70.0,
        touchAdjustment = if (i % 3 == 0) 2.0 else 0.0,
        pureWeight = (1000.0 + i) * 0.70,
        remarks = "",
        imageUri = "",
        createdAt = 1797362600000L + i
      )
    }
    val rows = StatementCalculator.buildStatementRows(txs)
    val layout = ReportPdfGenerator.computeColumnLayout(
      rows = rows,
      showShopName = true,
      strings = EnglishStrings,
      includePhotoColumn = true
    )
    assertTrue(layout.gap >= 3f)
    val heights = ReportPdfGenerator.computeRowHeights(rows, showShopInRows = true, includeImages = true)
    assertEquals(1000, heights.size)
    val pages = ReportPdfGenerator.paginateRows(
      rowCount = rows.size,
      rowHeights = heights,
      page1StartY = 160f,
      nextPageStartY = 58f,
      maxContentY = 802f
    )
    assertTrue(pages.size > 40)
    assertEquals(1000, pages.sumOf { it.size })

    val logicalHeight = 160f + heights.sum() + 36f
    val scale = ReportPdfGenerator.computeImageScale(logicalHeight)
    val scaledHeight = (logicalHeight * scale).toInt()
    assertTrue("Scaled image height $scaledHeight must stay <= 16384", scaledHeight <= 16384)
  }
}
