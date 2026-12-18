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
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    assertEquals("Silver ERP", appName)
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
    assertTrue(textReport.contains("softsolsalem@gmail.com | Tag Software Solutions Since 2021 | +91 9965450549"))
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

  @Test
  fun `test pdf chunk merger remaps objects and preserves stream bytes`() {
    val tempDir = java.nio.file.Files.createTempDirectory("pdf_merger_test").toFile()
    try {
      fun buildMinimalChunk(file: java.io.File, pageTexts: List<String>, binaryMarker: ByteArray) {
        val offsets = mutableMapOf<Int, Int>()
        val rawOut = java.io.ByteArrayOutputStream()
        fun appendAscii(s: String) {
          val b = s.toByteArray(Charsets.ISO_8859_1)
          rawOut.write(b)
        }
        appendAscii("%PDF-1.4\n")
        offsets[1] = rawOut.size()
        appendAscii("1 0 obj\n<</Producer (Skia/PDF 99 0 R)>>\nendobj\n")

        val pageIds = mutableListOf<Int>()
        var nextId = 2
        val fontId = nextId++
        offsets[fontId] = rawOut.size()
        appendAscii("$fontId 0 obj\n<</Type /Font /Subtype /Type1 /BaseFont /Helvetica>>\nendobj\n")

        pageTexts.forEachIndexed { idx, txt ->
          val contentId = nextId++
          val pageId = nextId++
          pageIds.add(pageId)
          val streamPrefix = "BT ($txt) Tj ET\n".toByteArray(Charsets.ISO_8859_1)
          val streamPayload = streamPrefix + binaryMarker

          offsets[contentId] = rawOut.size()
          appendAscii("$contentId 0 obj\n<</Length ${streamPayload.size}>> stream\n")
          rawOut.write(streamPayload)
          appendAscii("\nendstream\nendobj\n")

          offsets[pageId] = rawOut.size()
          appendAscii(
            "$pageId 0 obj\n<</Type /Page /Resources <</Font <</F1 $fontId 0 R>>>> /MediaBox [0 0 595 842] /Contents $contentId 0 R /StructParents $idx /Parent ${nextId + 1} 0 R>>\nendobj\n"
          )
        }

        val leafPagesId = nextId++
        offsets[leafPagesId] = rawOut.size()
        val rootPagesId = nextId++
        appendAscii("$leafPagesId 0 obj\n<</Type /Pages /Count ${pageIds.size} /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Parent $rootPagesId 0 R>>\nendobj\n")

        offsets[rootPagesId] = rawOut.size()
        appendAscii("$rootPagesId 0 obj\n<</Type /Pages /Count ${pageIds.size} /Kids [$leafPagesId 0 R]>>\nendobj\n")

        val catalogId = nextId++
        offsets[catalogId] = rawOut.size()
        appendAscii("$catalogId 0 obj\n<</Type /Catalog /Pages $rootPagesId 0 R>>\nendobj\n")

        val xrefPos = rawOut.size()
        appendAscii("xref\n0 $nextId\n0000000000 65535 f \n")
        for (id in 1 until nextId) {
          appendAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets.getValue(id)))
        }
        appendAscii("trailer\n<</Size $nextId\n/Root $catalogId 0 R\n/Info 1 0 R>>\nstartxref\n$xrefPos\n%%EOF\n")
        file.writeBytes(rawOut.toByteArray())
      }

      val chunk1 = java.io.File(tempDir, "chunk1.pdf")
      val chunk2 = java.io.File(tempDir, "chunk2.pdf")
      val merged = java.io.File(tempDir, "merged.pdf")
      val marker1 = byteArrayOf(0x00, 0xFF.toByte(), '5'.code.toByte(), ' '.code.toByte(), '0'.code.toByte(), ' '.code.toByte(), 'R'.code.toByte())
      val marker2 = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 'e'.code.toByte(), 'n'.code.toByte(), 'd'.code.toByte())

      buildMinimalChunk(chunk1, listOf("Page 1", "Page 2"), marker1)
      buildMinimalChunk(chunk2, listOf("Page 3"), marker2)

      com.example.util.PdfChunkMerger.merge(listOf(chunk1, chunk2), merged)
      assertTrue(merged.exists())

      val bytes = merged.readBytes()
      val text = String(bytes, Charsets.ISO_8859_1)
      assertTrue(text.startsWith("%PDF-1.4\n"))
      assertTrue(text.contains("/Type /Pages\n/Count 3\n/Kids ["))
      assertTrue(text.contains("/Type /Catalog\n/Pages 3 0 R"))
      assertTrue(!text.contains("/StructParents"))
      assertTrue(text.contains("BT (Page 1) Tj ET"))
      assertTrue(text.contains("BT (Page 2) Tj ET"))
      assertTrue(text.contains("BT (Page 3) Tj ET"))

      // Verify binary markers survived untouched inside streams
      val marker1Str = String(marker1, Charsets.ISO_8859_1)
      val marker2Str = String(marker2, Charsets.ISO_8859_1)
      assertTrue(text.contains(marker1Str))
      assertTrue(text.contains(marker2Str))

      // Verify every xref offset points directly to "<id> 0 obj"
      val startXrefPos = text.substringAfterLast("startxref").trim().lineSequence().first().trim().toInt()
      val xrefSection = text.substring(startXrefPos, text.indexOf("trailer", startXrefPos))
      val entryLines = xrefSection.lineSequence().drop(2).filter { it.endsWith("n ") || it.endsWith("n") }.toList()
      entryLines.forEachIndexed { idx, line ->
        val objId = idx + 1
        val off = line.trim().split(Regex("""\s+""")).first().toInt()
        assertTrue(
          "Offset $off for obj $objId did not point to '$objId 0 obj'",
          text.startsWith("$objId 0 obj", startIndex = off)
        )
      }
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun `test google drive account session persistence and disconnect clears state`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.backup.GoogleDriveBackupManager.disconnectAccount(context)

    val initial = com.example.data.backup.GoogleDriveBackupManager.getAccountState(context)
    assertFalse(initial.isConnected)
    assertEquals("", initial.userEmail)
    assertFalse(initial.hasActiveToken)

    val connected = com.example.data.backup.GoogleDriveBackupManager.connectAccount(
      context = context,
      email = "kky.silver@gmail.com",
      displayName = "KKY Silver",
      accessToken = "ya29.test_access_token"
    )
    assertTrue(connected)

    val activeState = com.example.data.backup.GoogleDriveBackupManager.getAccountState(context)
    assertTrue(activeState.isConnected)
    assertEquals("kky.silver@gmail.com", activeState.userEmail)
    assertEquals("KKY Silver", activeState.displayName)
    assertTrue(activeState.hasActiveToken)

    com.example.data.backup.GoogleDriveBackupManager.disconnectAccount(context)
    val afterDisconnect = com.example.data.backup.GoogleDriveBackupManager.getAccountState(context)
    assertFalse(afterDisconnect.isConnected)
    assertEquals("", afterDisconnect.userEmail)
    assertEquals("", afterDisconnect.displayName)
    assertFalse(afterDisconnect.hasActiveToken)
  }

  @Test
  fun `test google drive multipart payload and profile parsers`() {
    val metadata = org.json.JSONObject(com.example.data.backup.GoogleDriveBackupManager.buildDriveMetadataJson())
    assertEquals("silver_erp_auto_backup.json", metadata.getString("name"))
    assertEquals("application/json", metadata.getString("mimeType"))
    val parents = metadata.getJSONArray("parents")
    assertEquals(1, parents.length())
    assertEquals("appDataFolder", parents.getString(0))

    val imageMetadata = org.json.JSONObject(
      com.example.data.backup.GoogleDriveBackupManager.buildDriveMetadataJson("img_test.jpg", "image/jpeg")
    )
    assertEquals("img_test.jpg", imageMetadata.getString("name"))
    assertEquals("image/jpeg", imageMetadata.getString("mimeType"))
    assertEquals("appDataFolder", imageMetadata.getJSONArray("parents").getString(0))

    val multipart = com.example.data.backup.GoogleDriveBackupManager.buildMultipartUploadBody("{\"version\":1}")
    assertEquals("multipart", multipart.type.type)
    assertEquals("related", multipart.type.subtype)
    assertEquals(2, multipart.parts.size)

    val imageMultipart = com.example.data.backup.GoogleDriveBackupManager.buildMultipartBinaryUploadBody(
      byteArrayOf(1, 2, 3),
      "img_test.jpg",
      "image/jpeg"
    )
    assertEquals("multipart", imageMultipart.type.type)
    assertEquals("related", imageMultipart.type.subtype)
    assertEquals(2, imageMultipart.parts.size)

    val userInfoProfile = com.example.data.backup.GoogleDriveBackupManager.parseUserProfileJson(
      """{"sub":"123","name":"Thiyagu Silver","email":"thiyagu@gmail.com","email_verified":true}"""
    )
    assertNotNull(userInfoProfile)
    assertEquals("thiyagu@gmail.com", userInfoProfile!!.email)
    assertEquals("Thiyagu Silver", userInfoProfile.displayName)

    val driveAboutProfile = com.example.data.backup.GoogleDriveBackupManager.parseUserProfileJson(
      """{"user":{"displayName":"Owner Name","emailAddress":"owner@gmail.com"}}"""
    )
    assertNotNull(driveAboutProfile)
    assertEquals("owner@gmail.com", driveAboutProfile!!.email)
    assertEquals("Owner Name", driveAboutProfile.displayName)

    assertEquals(
      "file_abc123",
      com.example.data.backup.GoogleDriveBackupManager.parseDriveFileId("""{"files":[{"id":"file_abc123","name":"silver_erp_auto_backup.json"}]}""")
    )
    assertEquals(
      "Invalid Credentials",
      com.example.data.backup.GoogleDriveBackupManager.extractGoogleErrorMessage(
        """{"error":{"code":401,"message":"Invalid Credentials"}}""",
        401
      )
    )
  }

  @Test
  fun `test cloud backup v2 omits base64 images and restores external staged drive photos`() {
    kotlinx.coroutines.runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.AppDatabase::class.java
      ).allowMainThreadQueries().build()

      try {
        val shopDao = db.shopDao()
        val productDao = db.productDao()
        val transactionDao = db.transactionDao()

        val appImagesDir = java.io.File(context.filesDir, "app_images").apply { mkdirs() }
        val imgFile = java.io.File(appImagesDir, "img_cloud_test.jpg")
        imgFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        val imgUri = android.net.Uri.fromFile(imgFile).toString()

        shopDao.insertShop(
          com.example.data.model.Shop(
            id = 1L,
            shopName = "Kaveri Silver",
            ownerName = "Kaveri",
            phone = "9999999999",
            address = "Salem"
          )
        )
        productDao.insertProduct(
          com.example.data.model.Product(
            id = 10L,
            productName = "Payal",
            category = "Anklets",
            imageUri = imgUri
          )
        )
        transactionDao.insertTransaction(
          Transaction(
            id = 100L,
            date = "2026-12-16",
            shopId = 1L,
            shopName = "Kaveri Silver",
            type = TransactionType.DELIVERY.label,
            weight = 100.0,
            touch = 70.0,
            pureWeight = 70.0,
            imageUri = imgUri
          )
        )

        val cloudJsonStr = com.example.data.backup.DataBackupManager.buildBackupJsonString(
          context = context,
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao,
          includeImagesBase64 = false,
          driveImages = mapOf("img_cloud_test.jpg" to "drive_photo_id_1")
        )
        val parsed = org.json.JSONObject(cloudJsonStr)
        assertEquals(2, parsed.getInt("cloudBackupVersion"))
        assertEquals(0, parsed.getJSONObject("images").length())
        assertEquals("drive_photo_id_1", parsed.getJSONObject("driveImages").getString("img_cloud_test.jpg"))

        // Wipe local DB and app_images, then restore from staged external file
        com.example.data.backup.DataBackupManager.clearAllLocalImages(context)
        transactionDao.deleteAllTransactions()
        shopDao.deleteAllShops()
        productDao.deleteAllProducts()
        assertFalse(imgFile.exists())

        val stagingDir = java.io.File(context.filesDir, "test_staging_restore").apply { mkdirs() }
        val stagedImg = java.io.File(stagingDir, "img_cloud_test.jpg")
        stagedImg.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))

        val restoreResult = com.example.data.backup.DataBackupManager.performRestoreFromContent(
          context = context,
          jsonStr = cloudJsonStr,
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao,
          externalImageFiles = mapOf("img_cloud_test.jpg" to stagedImg)
        )
        assertTrue(restoreResult.success)
        assertEquals(1, restoreResult.restoredShops)
        assertEquals(1, restoreResult.restoredProducts)
        assertEquals(1, restoreResult.restoredTransactions)
        assertEquals(1, restoreResult.restoredImages)
        assertTrue(imgFile.exists())
        stagingDir.deleteRecursively()
      } finally {
        db.close()
        com.example.data.backup.DataBackupManager.clearAllLocalImages(context)
      }
    }
  }

  @Test
  fun `test switching google account isolates local workspace and wipes old shop data`() {
    kotlinx.coroutines.runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      com.example.data.backup.GoogleDriveBackupManager.disconnectAccount(context, clearOwnerClaim = true)
      val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.AppDatabase::class.java
      ).allowMainThreadQueries().build()

      try {
        val shopDao = db.shopDao()
        val productDao = db.productDao()
        val transactionDao = db.transactionDao()

        // Simulate Shop A active locally with an owner claim
        shopDao.insertShop(
          com.example.data.model.Shop(
            id = 1L,
            shopName = "Shop A Exclusive",
            ownerName = "Owner A",
            phone = "9000000001",
            address = "Street A"
          )
        )
        val appImagesDir = java.io.File(context.filesDir, "app_images").apply { mkdirs() }
        val shopAImage = java.io.File(appImagesDir, "shop_a_bill.jpg")
        shopAImage.writeBytes(byteArrayOf(1, 2, 3, 4))

        context.getSharedPreferences("google_drive_backup_prefs", Context.MODE_PRIVATE).edit()
          .putString("drive_local_owner_email", "shopa@gmail.com")
          .putString("drive_email", "shopa@gmail.com")
          .putBoolean("drive_connected", true)
          .apply()

        assertTrue(com.example.data.backup.GoogleDriveBackupManager.hasAssignedLocalOwner(context))

        // Switch to Shop B (connectAccount + prepareWorkspaceForAccountSwitch)
        com.example.data.backup.GoogleDriveBackupManager.connectAccount(
          context = context,
          email = "shopb@gmail.com",
          displayName = "Shop B",
          accessToken = "token_b"
        )
        com.example.data.backup.GoogleDriveBackupManager.prepareWorkspaceForAccountSwitch(
          context = context,
          prevOwner = "shopa@gmail.com",
          newEmail = "shopb@gmail.com",
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao
        )

        // Shop A's records and images must be completely wiped so Shop B never sees Shop A's data
        assertEquals(0, shopDao.getShopCount().first())
        assertFalse(shopAImage.exists())
        assertEquals(
          "shopb@gmail.com",
          com.example.data.backup.GoogleDriveBackupManager.getAccountState(context).userEmail
        )
        // Verify local owner is updated to Shop B so autoRestoreIfDatabaseEmpty won't restore Shop A
        assertTrue(com.example.data.backup.GoogleDriveBackupManager.hasAssignedLocalOwner(context))
        val restoreCheck = com.example.data.backup.DataBackupManager.autoRestoreIfDatabaseEmpty(
          context,
          shopDao,
          productDao,
          transactionDao
        )
        assertFalse(restoreCheck.success)
      } finally {
        db.close()
        com.example.data.backup.GoogleDriveBackupManager.disconnectAccount(context, clearOwnerClaim = true)
        com.example.data.backup.DataBackupManager.clearAllLocalImages(context)
        com.example.data.local.BusinessProfileManager.clearBusinessName(context)
      }
    }
  }

  @Test
  fun `test editable business name persists in backup, formats reports, and resets on account switch`() {
    kotlinx.coroutines.runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      com.example.data.local.BusinessProfileManager.clearBusinessName(context)
      assertEquals("Silver ERP", com.example.data.local.BusinessProfileManager.getBusinessName(context))

      val saved = com.example.data.local.BusinessProfileManager.setBusinessName(context, "  Praveen Silvers - Madurai  ")
      assertEquals("Praveen Silvers - Madurai", saved)
      assertEquals("Praveen Silvers - Madurai", com.example.data.local.BusinessProfileManager.getBusinessName(context))

      val textReport = StatementCalculator.formatReportText(
        shopName = "Shop A",
        rows = emptyList(),
        totalDelivery = 0.0,
        totalReturn = 0.0,
        currentHold = 0.0,
        strings = EnglishStrings,
        businessName = saved
      )
      assertTrue(textReport.startsWith("Praveen Silvers - Madurai\n"))

      val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.AppDatabase::class.java
      ).allowMainThreadQueries().build()

      try {
        val shopDao = db.shopDao()
        val productDao = db.productDao()
        val transactionDao = db.transactionDao()

        val backupJson = com.example.data.backup.DataBackupManager.buildBackupJsonString(
          context = context,
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao,
          includeImagesBase64 = false
        )
        val parsed = org.json.JSONObject(backupJson)
        assertEquals("Praveen Silvers - Madurai", parsed.getString("businessName"))

        // Switching accounts wipes businessName so another shop starts clean
        com.example.data.backup.GoogleDriveBackupManager.prepareWorkspaceForAccountSwitch(
          context = context,
          prevOwner = "praveen@gmail.com",
          newEmail = "other@gmail.com",
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao
        )
        assertEquals("Silver ERP", com.example.data.local.BusinessProfileManager.getBusinessName(context))

        // Restoring Praveen's backup restores Praveen's businessName
        val restoreResult = com.example.data.backup.DataBackupManager.performRestoreFromContent(
          context = context,
          jsonStr = backupJson,
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao
        )
        assertTrue(restoreResult.success)
        assertEquals("Praveen Silvers - Madurai", com.example.data.local.BusinessProfileManager.getBusinessName(context))

        // Clearing or blanking businessName falls back cleanly to neutral "Silver ERP"
        val fallback = com.example.data.local.BusinessProfileManager.setBusinessName(context, "   ")
        assertEquals("Silver ERP", fallback)
      } finally {
        db.close()
        com.example.data.local.BusinessProfileManager.clearBusinessName(context)
        com.example.data.backup.GoogleDriveBackupManager.disconnectAccount(context, clearOwnerClaim = true)
      }
    }
  }

  @Test
  fun `test repairMismatchedShopIds and backup restore resolves transaction shopId by shopName`() {
    kotlinx.coroutines.runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.AppDatabase::class.java
      ).allowMainThreadQueries().build()

      try {
        val shopDao = db.shopDao()
        val productDao = db.productDao()
        val transactionDao = db.transactionDao()

        shopDao.insertShop(
          com.example.data.model.Shop(
            id = 1798000000004L,
            shopName = "Annamalai Silver",
            ownerName = "Annamalai",
            phone = "9000010004",
            address = "Salem"
          )
        )
        transactionDao.insertTransaction(
          Transaction(
            id = 5001L,
            date = "2026-12-16",
            shopId = 1797362598997L, // Stale/mismatched ID not in shops table
            shopName = "annamalai silver ",
            type = TransactionType.DELIVERY.label,
            weight = 100.0,
            touch = 80.0,
            pureWeight = 80.0
          )
        )

        val repairedCount = transactionDao.repairMismatchedShopIds()
        assertEquals(1, repairedCount)
        assertEquals(1798000000004L, transactionDao.getTransactionById(5001L)?.shopId)

        // Also verify performRestoreFromContent resolves stale shopIds on JSON import
        val brokenJson = """
          {
            "version": 1,
            "shops": [
              {"id": 2001, "shopName": "Kaveri Jewellers", "ownerName": "Priya", "phone": "9000010001", "address": "Salem"}
            ],
            "products": [],
            "transactions": [
              {"id": 9001, "date": "2026-12-16", "shopId": 999999, "shopName": "Kaveri Jewellers", "type": "Delivery", "weight": 200.0, "touch": 75.0, "pureWeight": 150.0}
            ],
            "images": {}
          }
        """.trimIndent()

        val restoreResult = com.example.data.backup.DataBackupManager.performRestoreFromContent(
          context = context,
          jsonStr = brokenJson,
          shopDao = shopDao,
          productDao = productDao,
          transactionDao = transactionDao
        )
        assertTrue(restoreResult.success)
        assertEquals(2001L, transactionDao.getTransactionById(9001L)?.shopId)
      } finally {
        db.close()
      }
    }
  }

  @Test
  fun `test luxury product catalog renderer renders pages cleanly`() {
    val bitmap = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
    val productPhoto = android.graphics.Bitmap.createBitmap(400, 100, android.graphics.Bitmap.Config.ARGB_8888).apply {
      eraseColor(android.graphics.Color.LTGRAY)
    }
    try {
      val canvas = android.graphics.Canvas(bitmap)
      val bitmapPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
      val theme = com.example.util.LuxuryProductCatalogRenderer.createCatalogTheme(595f, 842f, bitmapPaint)

      // Page 1
      com.example.util.LuxuryProductCatalogRenderer.drawPageBackground(canvas, theme, "KKY Silvers")
      val page1StartY = com.example.util.LuxuryProductCatalogRenderer.drawPageHeader(
        canvas = canvas,
        theme = theme,
        pageNumber = 1,
        businessName = "Silver ERP",
        strings = EnglishStrings,
        productCount = 5
      )
      assertEquals(148f, page1StartY, 0.01f)

      val p1 = com.example.data.model.Product(
        id = 1L,
        productName = "Anklets",
        category = "Anklets",
        defaultWeight = 0.0,
        imageUri = "content://example/anklets.jpg"
      )
      val p2 = com.example.data.model.Product(
        id = 2L,
        productName = "Text Only Silver Chain With A Very Long Product Name To Test Wrapping",
        category = "Chains",
        defaultWeight = 125.5,
        imageUri = ""
      )
      com.example.util.LuxuryProductCatalogRenderer.drawProductCard(
        canvas = canvas,
        theme = theme,
        index = 1,
        product = p1,
        bitmap = productPhoto,
        rowTop = page1StartY,
        rowHeight = 212f,
        strings = EnglishStrings
      )
      com.example.util.LuxuryProductCatalogRenderer.drawProductCard(
        canvas = canvas,
        theme = theme,
        index = 2,
        product = p2,
        bitmap = null,
        rowTop = page1StartY + 212f,
        rowHeight = 58f,
        strings = EnglishStrings
      )
      com.example.util.LuxuryProductCatalogRenderer.drawCatalogFooter(
        canvas = canvas,
        theme = theme,
        generatedOn = "2026-12-18 06:00 PM",
        pageNum = 1,
        totalPages = 2,
        strings = EnglishStrings
      )

      // Verify royal navy theme palette (blue > red) and gold accent
      assertTrue(android.graphics.Color.blue(theme.navyBasePaint.color) > android.graphics.Color.red(theme.navyBasePaint.color))
      assertTrue(android.graphics.Color.red(theme.outerFramePaint.color) > android.graphics.Color.blue(theme.outerFramePaint.color))

      // Page 2
      com.example.util.LuxuryProductCatalogRenderer.drawPageBackground(canvas, theme)
      val page2StartY = com.example.util.LuxuryProductCatalogRenderer.drawPageHeader(
        canvas = canvas,
        theme = theme,
        pageNumber = 2,
        businessName = "Silver ERP",
        strings = TamilStrings,
        productCount = 5
      )
      assertEquals(48f, page2StartY, 0.01f)
      com.example.util.LuxuryProductCatalogRenderer.drawEmptyState(
        canvas = canvas,
        theme = theme,
        message = TamilStrings.noProductsAdded,
        topY = page2StartY
      )
    } finally {
      productPhoto.recycle()
      bitmap.recycle()
    }
  }
}
