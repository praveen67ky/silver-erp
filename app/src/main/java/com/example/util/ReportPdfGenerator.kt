package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.Product
import com.example.data.model.StatementCalculator
import com.example.data.model.StatementRow
import com.example.data.model.TransactionType
import com.example.ui.localization.AppStrings
import com.example.ui.localization.EnglishStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 24f

    private const val MAX_THUMBS_PER_ROW = 3
    private const val THUMB_MAX_HEIGHT = 64f
    private const val THUMB_GAP = 5f
    private const val ROW_HEIGHT_WITH_IMAGES = 76f
    private const val ROW_HEIGHT_WITH_SHOP = 34f
    private const val ROW_HEIGHT_DEFAULT = 26f
    private const val PDF_PAGES_PER_CHUNK_TEXT_ONLY = 25
    private const val PDF_PAGES_PER_CHUNK_WITH_IMAGES = 15
    private const val PDF_PAGES_PER_CHUNK_PRODUCTS = 10
    private const val PDF_IMAGE_MAX_DIM = 2048
    private const val BITMAP_CACHE_MAX_BYTES = 48 * 1024 * 1024
    private const val MAX_IMAGE_BITMAP_HEIGHT = 16384f

    internal data class TableColumnLayout(
        val dateLeftX: Float,
        val typeLeftX: Float,
        val typeMaxWidth: Float,
        val weightRightX: Float,
        val weightWidth: Float,
        val touchRightX: Float,
        val touchWidth: Float,
        val pureRightX: Float,
        val pureWidth: Float,
        val balanceRightX: Float,
        val balanceWidth: Float,
        val photoLeftX: Float,
        val photoMaxWidth: Float,
        val gap: Float
    )

    suspend fun generateStatementPdf(
        context: Context,
        shopName: String,
        rows: List<StatementRow>,
        totalDelivery: Double,
        totalReturn: Double,
        currentHold: Double,
        strings: AppStrings = EnglishStrings,
        isAllShops: Boolean = shopName == strings.allShops,
        businessName: String = "Silver ERP"
    ): Uri = withContext(Dispatchers.IO) {
        val bitmapCache = createBitmapCache()
        try {
            val paints = createPaints()
            val showShopInRows = isAllShops
            val layout = computeColumnLayout(
                paints = paints,
                rows = rows,
                showShopName = showShopInRows,
                strings = strings,
                includePhotoColumn = true
            )
            val headerHeight = measureTableHeaderHeight(paints, layout, strings, includePhotoColumn = true)
            val rowHeights = computeRowHeights(rows, showShopInRows)
            val maxContentY = PAGE_HEIGHT - 40f
            val generatedOn = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())

            val pages = paginateRows(
                rowCount = rows.size,
                rowHeights = rowHeights,
                page1StartY = 142f + headerHeight,
                nextPageStartY = 40f + headerHeight,
                maxContentY = maxContentY
            )

            val totalPages = pages.size
            val hasAnyImages = rows.any { it.transaction.imageUri.isNotBlank() }
            val pagesPerChunk = if (hasAnyImages) PDF_PAGES_PER_CHUNK_WITH_IMAGES else PDF_PAGES_PER_CHUNK_TEXT_ONLY
            val outFile = createOutputFile(context, shopName, "pdf")
            writeChunkedPdf(context, totalPages, pagesPerChunk, outFile) { canvas, pageIndex ->
                val indexRange = pages[pageIndex]
                val pageBitmaps = loadRowBitmaps(
                    context = context,
                    rows = rows,
                    indices = indexRange,
                    maxDimension = PDF_IMAGE_MAX_DIM,
                    bitmapCache = bitmapCache
                )
                val pageNumber = pageIndex + 1

                var currentY = if (pageNumber == 1) {
                    val afterBanner = drawBannerAndSummary(
                        canvas = canvas,
                        paints = paints,
                        shopName = shopName,
                        totalDelivery = totalDelivery,
                        totalReturn = totalReturn,
                        currentHold = currentHold,
                        strings = strings,
                        businessName = businessName
                    )
                    drawTableHeader(canvas, paints, afterBanner, strings, layout, includePhotoColumn = true)
                } else {
                    drawTableHeader(canvas, paints, 40f, strings, layout, includePhotoColumn = true)
                }

                if (indexRange.isEmpty()) {
                    canvas.drawText(strings.noReportData, layout.dateLeftX, currentY + 12f, paints.cell)
                } else {
                    indexRange.forEachIndexed { localIdx, rowIdx ->
                        val rowHeight = rowHeights[rowIdx]
                        drawStatementRow(
                            canvas = canvas,
                            paints = paints,
                            row = rows[rowIdx],
                            bitmaps = pageBitmaps[rowIdx].orEmpty(),
                            rowTop = currentY,
                            rowHeight = rowHeight,
                            isAlternate = localIdx % 2 == 1,
                            showShopName = showShopInRows,
                            strings = strings,
                            layout = layout,
                            includePhotoColumn = true
                        )
                        currentY += rowHeight
                    }
                }

                drawFooter(canvas, paints, generatedOn, pageNumber, totalPages, PAGE_HEIGHT.toFloat(), strings)
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } finally {
            bitmapCache.evictAll()
        }
    }

    suspend fun generateStatementImage(
        context: Context,
        shopName: String,
        rows: List<StatementRow>,
        totalDelivery: Double,
        totalReturn: Double,
        currentHold: Double,
        strings: AppStrings = EnglishStrings,
        isAllShops: Boolean = shopName == strings.allShops,
        businessName: String = "Silver ERP"
    ): Uri = withContext(Dispatchers.IO) {
        val paints = createPaints()
        val showShopInRows = isAllShops
        val layout = computeColumnLayout(
            paints = paints,
            rows = rows,
            showShopName = showShopInRows,
            strings = strings,
            includePhotoColumn = false
        )
        val headerHeight = measureTableHeaderHeight(paints, layout, strings, includePhotoColumn = false)
        val rowHeights = computeRowHeights(rows, showShopInRows, includeImages = false)
        val generatedOn = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())

        val tableStartY = 142f + headerHeight
        val bodyHeight = if (rows.isEmpty()) 44f else rowHeights.sum()
        val logicalHeight = (tableStartY + bodyHeight + 36f).coerceAtLeast(360f)

        // Keep bitmap height within Skia limits (<= 16,384px) to avoid OOM/canvas failure on 1,000+ rows
        val scale = computeImageScale(logicalHeight)

        val bitmapWidth = (PAGE_WIDTH * scale).toInt().coerceAtLeast(1)
        val bitmapHeight = (logicalHeight * scale).toInt().coerceIn(1, MAX_IMAGE_BITMAP_HEIGHT.toInt())
        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)

        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.scale(scale, scale)

            val afterBanner = drawBannerAndSummary(
                canvas = canvas,
                paints = paints,
                shopName = shopName,
                totalDelivery = totalDelivery,
                totalReturn = totalReturn,
                currentHold = currentHold,
                strings = strings,
                businessName = businessName
            )
            var currentY = drawTableHeader(canvas, paints, afterBanner, strings, layout, includePhotoColumn = false)

            if (rows.isEmpty()) {
                canvas.drawText(strings.noReportData, layout.dateLeftX, currentY + 14f, paints.cell)
            } else {
                rows.forEachIndexed { idx, row ->
                    val rowHeight = rowHeights[idx]
                    drawStatementRow(
                        canvas = canvas,
                        paints = paints,
                        row = row,
                        bitmaps = emptyList(),
                        rowTop = currentY,
                        rowHeight = rowHeight,
                        isAlternate = idx % 2 == 1,
                        showShopName = showShopInRows,
                        strings = strings,
                        layout = layout,
                        includePhotoColumn = false
                    )
                    currentY += rowHeight
                }
            }

            drawFooter(canvas, paints, generatedOn, 1, 1, logicalHeight, strings)

            val outFile = createOutputFile(context, shopName, "png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } finally {
            bitmap.recycle()
        }
    }

    internal fun computeImageScale(logicalHeight: Float): Float {
        if (logicalHeight <= 0f) return 1f
        val preferredCap = 10000f
        return when {
            logicalHeight * 2f <= preferredCap -> 2f
            logicalHeight <= preferredCap -> preferredCap / logicalHeight
            logicalHeight <= MAX_IMAGE_BITMAP_HEIGHT -> 1f
            else -> MAX_IMAGE_BITMAP_HEIGHT / logicalHeight
        }
    }

    internal fun computeColumnLayout(
        rows: List<StatementRow>,
        showShopName: Boolean,
        strings: AppStrings,
        includePhotoColumn: Boolean
    ): TableColumnLayout {
        return computeColumnLayout(
            paints = createPaints(),
            rows = rows,
            showShopName = showShopName,
            strings = strings,
            includePhotoColumn = includePhotoColumn
        )
    }

    private fun computeColumnLayout(
        paints: ReportPaints,
        rows: List<StatementRow>,
        showShopName: Boolean,
        strings: AppStrings,
        includePhotoColumn: Boolean
    ): TableColumnLayout {
        val totalTableWidth = PAGE_WIDTH - (2 * MARGIN_X) // 547pt
        val maxThumbs = if (!includePhotoColumn) {
            0
        } else {
            rows.maxOfOrNull {
                ImageUtils.parseImageUris(it.transaction.imageUri).take(MAX_THUMBS_PER_ROW).size
            } ?: 0
        }

        val photoWidth = when {
            !includePhotoColumn -> 0f
            maxThumbs == 0 -> maxOf(paints.colHeader.measureText(strings.colPhoto) + 12f, 44f)
            maxThumbs == 1 -> 108f
            maxThumbs == 2 -> 146f
            else -> 174f
        }
        val availableTextWidth = totalTableWidth - photoWidth

        val dateW = maxOf(
            paints.colHeader.measureText(strings.colDate),
            rows.maxOfOrNull { paints.cell.measureText(it.transaction.date) } ?: 0f,
            46f
        )
        val maxTypeLabelW = rows.maxOfOrNull {
            paints.deliveryType.measureText(strings.transactionTypeDisplay(it.transaction.type))
        } ?: 0f
        val maxShopSubW = if (showShopName) {
            (rows.maxOfOrNull { paints.shopSub.measureText(it.transaction.shopName) } ?: 0f)
                .coerceAtMost(112f)
        } else {
            0f
        }
        var typeW = maxOf(
            paints.colHeader.measureText(strings.colType),
            maxTypeLabelW,
            maxShopSubW,
            38f
        )
        val weightW = maxOf(
            paints.colHeader.measureText(strings.colWeight),
            rows.maxOfOrNull { paints.cell.measureText("${it.transaction.weight}") } ?: 0f,
            34f
        )
        val touchW = maxOf(
            paints.colHeader.measureText(strings.colTouch),
            rows.maxOfOrNull {
                paints.cell.measureText(
                    StatementCalculator.formatTouch(it.transaction.touch, it.transaction.touchAdjustment)
                )
            } ?: 0f,
            34f
        )
        val pureW = maxOf(
            paints.colHeader.measureText(strings.colPure),
            rows.maxOfOrNull { paints.cell.measureText("${it.transaction.pureWeight}") } ?: 0f,
            34f
        )

        val balValueW = rows.maxOfOrNull { paints.balance.measureText("${it.runningBalance}") } ?: 0f
        val balHeaderSingleW = paints.colHeader.measureText(strings.colBalanceFull)
        val minRequiredGaps = 5f * 8f + 6f
        val nonBalCols = dateW + typeW + weightW + touchW + pureW

        val balW = if (nonBalCols + maxOf(balValueW, balHeaderSingleW) + minRequiredGaps <= availableTextWidth) {
            maxOf(balValueW, balHeaderSingleW, 42f)
        } else {
            val twoLineWidth = measureBalancedTwoLineWidth(paints.colHeader, strings.colBalanceFull)
            maxOf(balValueW, twoLineWidth, 42f)
        }

        // If a very long shop name caused tight spacing, trim only typeW slightly while keeping numeric columns intact
        val targetMinGapTotal = if (includePhotoColumn) 38f else 48f
        if (dateW + typeW + weightW + touchW + pureW + balW + targetMinGapTotal > availableTextWidth) {
            val maxAllowedTypeW = (availableTextWidth - (dateW + weightW + touchW + pureW + balW + targetMinGapTotal))
                .coerceAtLeast(maxOf(paints.colHeader.measureText(strings.colType), maxTypeLabelW, 38f))
            typeW = minOf(typeW, maxAllowedTypeW)
        }

        val sumCols = dateW + typeW + weightW + touchW + pureW + balW
        val totalSlack = (availableTextWidth - sumCols).coerceAtLeast(18f)
        // Distribute remaining horizontal space evenly before & after every column in the row
        val gapUnits = if (includePhotoColumn) 6.5f else 6.0f
        val gap = (totalSlack / gapUnits).coerceAtLeast(3f)
        val leftPad = (gap * 0.5f).coerceAtLeast(2f)
        val rightPad = (gap * if (includePhotoColumn) 1.0f else 0.5f).coerceAtLeast(2f)

        val dateLeftX = MARGIN_X + leftPad
        val typeLeftX = dateLeftX + dateW + gap
        val weightRightX = typeLeftX + typeW + gap + weightW
        val touchRightX = weightRightX + gap + touchW
        val pureRightX = touchRightX + gap + pureW
        val balanceRightX = pureRightX + gap + balW
        val photoLeftX = balanceRightX + rightPad
        val photoMaxWidth = ((PAGE_WIDTH - MARGIN_X) - photoLeftX).coerceAtLeast(0f)

        return TableColumnLayout(
            dateLeftX = dateLeftX,
            typeLeftX = typeLeftX,
            typeMaxWidth = (typeW + gap * 0.45f).coerceAtLeast(38f),
            weightRightX = weightRightX,
            weightWidth = weightW,
            touchRightX = touchRightX,
            touchWidth = touchW,
            pureRightX = pureRightX,
            pureWidth = pureW,
            balanceRightX = balanceRightX,
            balanceWidth = balW,
            photoLeftX = photoLeftX,
            photoMaxWidth = photoMaxWidth,
            gap = gap
        )
    }

    private fun measureBalancedTwoLineWidth(paint: TextPaint, text: String): Float {
        val trimmed = text.trim()
        val fullW = paint.measureText(trimmed)
        if (!trimmed.contains(' ')) return fullW
        var bestW = fullW
        for (i in trimmed.indices) {
            if (trimmed[i] == ' ') {
                val first = trimmed.substring(0, i).trim()
                val second = trimmed.substring(i + 1).trim()
                if (first.isNotEmpty() && second.isNotEmpty()) {
                    val w = maxOf(paint.measureText(first), paint.measureText(second))
                    if (w < bestW) bestW = w
                }
            }
        }
        return bestW + 4f
    }

    internal fun computeRowHeights(
        rows: List<StatementRow>,
        showShopInRows: Boolean,
        includeImages: Boolean = true
    ): List<Float> {
        return rows.map { row ->
            val hasImages = includeImages && ImageUtils.parseImageUris(row.transaction.imageUri).isNotEmpty()
            val hasShopSub = showShopInRows && row.transaction.shopName.isNotBlank()
            when {
                hasImages -> ROW_HEIGHT_WITH_IMAGES
                hasShopSub -> ROW_HEIGHT_WITH_SHOP
                else -> ROW_HEIGHT_DEFAULT
            }
        }
    }

    internal fun paginateRows(
        rowCount: Int,
        rowHeights: List<Float>,
        page1StartY: Float,
        nextPageStartY: Float,
        maxContentY: Float
    ): List<List<Int>> {
        if (rowCount == 0) return listOf(emptyList())

        val pages = mutableListOf<List<Int>>()
        var currentList = mutableListOf<Int>()
        var currentY = page1StartY

        for (idx in 0 until rowCount) {
            val h = rowHeights[idx]
            if (currentList.isNotEmpty() && currentY + h > maxContentY) {
                pages.add(currentList)
                currentList = mutableListOf()
                currentY = nextPageStartY
            }
            currentList.add(idx)
            currentY += h
        }
        if (currentList.isNotEmpty()) {
            pages.add(currentList)
        }
        return pages
    }

    suspend fun generateProductsPdf(
        context: Context,
        products: List<Product>,
        strings: AppStrings = EnglishStrings,
        businessName: String = "Silver ERP"
    ): Uri = withContext(Dispatchers.IO) {
        val bitmapCache = createBitmapCache()
        try {
            val paints = createPaints()
            val rowHeights = computeProductRowHeights(products)
            val maxContentY = PAGE_HEIGHT - 40f
            val generatedOn = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())

            val pages = paginateRows(
                rowCount = products.size,
                rowHeights = rowHeights,
                page1StartY = 148f,
                nextPageStartY = 48f,
                maxContentY = maxContentY
            )

            val totalPages = pages.size
            val outFile = createOutputFile(context, "Products_Catalog", "pdf")
            writeChunkedPdf(context, totalPages, PDF_PAGES_PER_CHUNK_PRODUCTS, outFile) { canvas, pageIndex ->
                val indexRange = pages[pageIndex]
                val pageBitmaps = loadProductBitmaps(
                    context = context,
                    products = products,
                    indices = indexRange,
                    maxDimension = PDF_IMAGE_MAX_DIM,
                    bitmapCache = bitmapCache
                )
                val pageNumber = pageIndex + 1

                var currentY = if (pageNumber == 1) {
                    val headerTitle = businessName.trim().ifBlank { "Silver ERP" }
                    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, paints.headerBg)
                    drawSingleLineText(canvas, headerTitle, paints.title, MARGIN_X, 32f, PAGE_WIDTH - (2 * MARGIN_X))
                    drawTextMultiline(
                        canvas,
                        strings.productsPdfTitle,
                        paints.subtitle,
                        MARGIN_X,
                        44f,
                        PAGE_WIDTH - (2 * MARGIN_X)
                    )

                    val summaryRect = RectF(MARGIN_X, 88f, PAGE_WIDTH - MARGIN_X, 122f)
                    canvas.drawRoundRect(summaryRect, 8f, 8f, paints.summaryBg)
                    canvas.drawText(strings.productsPdfTitle, MARGIN_X + 12f, 109f, paints.summaryLabel)
                    paints.summaryLabel.textAlign = Paint.Align.RIGHT
                    canvas.drawText(
                        strings.productsCountLabel(products.size),
                        PAGE_WIDTH - MARGIN_X - 12f,
                        109f,
                        paints.summaryLabel
                    )
                    paints.summaryLabel.textAlign = Paint.Align.LEFT

                    canvas.drawLine(MARGIN_X, 140f, PAGE_WIDTH - MARGIN_X, 140f, paints.headerLine)
                    148f
                } else {
                    canvas.drawLine(MARGIN_X, 40f, PAGE_WIDTH - MARGIN_X, 40f, paints.headerLine)
                    48f
                }

                if (indexRange.isEmpty()) {
                    canvas.drawText(strings.noProductsAdded, MARGIN_X + 8f, currentY + 18f, paints.cell)
                } else {
                    indexRange.forEachIndexed { localIdx, prodIdx ->
                        val rowHeight = rowHeights[prodIdx]
                        drawProductPdfRow(
                            canvas = canvas,
                            paints = paints,
                            index = prodIdx + 1,
                            product = products[prodIdx],
                            bitmap = pageBitmaps[prodIdx],
                            rowTop = currentY,
                            rowHeight = rowHeight,
                            isAlternate = localIdx % 2 == 1,
                            strings = strings
                        )
                        currentY += rowHeight
                    }
                }

                drawFooter(canvas, paints, generatedOn, pageNumber, totalPages, PAGE_HEIGHT.toFloat(), strings)
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        } finally {
            bitmapCache.evictAll()
        }
    }

    private fun createBitmapCache(): LruCache<String, Bitmap> {
        return object : LruCache<String, Bitmap>(BITMAP_CACHE_MAX_BYTES) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.allocationByteCount.coerceAtLeast(1)
            }
        }
    }

    private suspend fun writeChunkedPdf(
        context: Context,
        totalPages: Int,
        pagesPerChunk: Int,
        outFile: File,
        renderPage: suspend (canvas: Canvas, pageIndex: Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (totalPages <= pagesPerChunk) {
            val pdfDocument = PdfDocument()
            try {
                for (pageIndex in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    renderPage(page.canvas, pageIndex)
                    pdfDocument.finishPage(page)
                }
                FileOutputStream(outFile).use { fos ->
                    pdfDocument.writeTo(fos)
                }
            } finally {
                pdfDocument.close()
            }
            return@withContext
        }

        val tempDir = File(context.cacheDir, "pdf_chunks_${System.nanoTime()}").apply { mkdirs() }
        val chunkFiles = mutableListOf<File>()
        try {
            var chunkIndex = 0
            var chunkStart = 0
            while (chunkStart < totalPages) {
                coroutineContext.ensureActive()
                val chunkEnd = minOf(chunkStart + pagesPerChunk, totalPages)
                val chunkFile = File(tempDir, "chunk_${chunkIndex++}.pdf")
                val pdfDocument = PdfDocument()
                try {
                    for (pageIndex in chunkStart until chunkEnd) {
                        coroutineContext.ensureActive()
                        val localPageNumber = (pageIndex - chunkStart) + 1
                        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, localPageNumber).create()
                        val page = pdfDocument.startPage(pageInfo)
                        renderPage(page.canvas, pageIndex)
                        pdfDocument.finishPage(page)
                    }
                    FileOutputStream(chunkFile).use { fos ->
                        pdfDocument.writeTo(fos)
                    }
                } finally {
                    pdfDocument.close()
                }
                chunkFiles.add(chunkFile)
                chunkStart = chunkEnd
            }

            PdfChunkMerger.merge(chunkFiles, outFile)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    internal fun computeProductRowHeights(products: List<Product>): List<Float> {
        return products.map { product ->
            if (product.imageUri.isNotBlank()) 212f else 58f
        }
    }

    private suspend fun loadHighResBitmap(
        context: Context,
        uriStr: String,
        maxDimension: Int,
        bitmapCache: LruCache<String, Bitmap>
    ): Bitmap? {
        bitmapCache.get(uriStr)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val dataModel: Any = if (uriStr.startsWith("data:image/")) {
                val base64Data = uriStr.substringAfter("base64,")
                android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT)
            } else {
                uriStr
            }
            val request = ImageRequest.Builder(context)
                .data(dataModel)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .size(maxDimension, maxDimension)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .build()
            val result = context.imageLoader.execute(request)
            val decoded = (result as? SuccessResult)?.drawable?.let { drawable ->
                (drawable as? BitmapDrawable)?.bitmap
            }
            if (decoded != null && !decoded.isRecycled) {
                bitmapCache.put(uriStr, decoded)
            }
            decoded
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun loadProductBitmaps(
        context: Context,
        products: List<Product>,
        indices: List<Int>,
        maxDimension: Int,
        bitmapCache: LruCache<String, Bitmap>
    ): Map<Int, Bitmap> = coroutineScope {
        val rowToUri = mutableMapOf<Int, String>()
        val uniqueUris = linkedSetOf<String>()
        for (idx in indices) {
            val firstUri = ImageUtils.parseImageUris(products[idx].imageUri).firstOrNull()
                ?: products[idx].imageUri.trim().takeIf { it.isNotBlank() }
                ?: continue
            rowToUri[idx] = firstUri
            uniqueUris.add(firstUri)
        }
        if (uniqueUris.isEmpty()) return@coroutineScope emptyMap()

        val uriToBitmap = uniqueUris.map { uriStr ->
            async(Dispatchers.IO) {
                loadHighResBitmap(context, uriStr, maxDimension, bitmapCache)?.let { uriStr to it }
            }
        }.awaitAll().filterNotNull().toMap()

        buildMap {
            for ((idx, uriStr) in rowToUri) {
                uriToBitmap[uriStr]?.let { put(idx, it) }
            }
        }
    }

    private suspend fun loadRowBitmaps(
        context: Context,
        rows: List<StatementRow>,
        indices: List<Int>,
        maxDimension: Int,
        bitmapCache: LruCache<String, Bitmap>
    ): Map<Int, List<Bitmap>> = coroutineScope {
        val rowToUris = mutableMapOf<Int, List<String>>()
        val uniqueUris = linkedSetOf<String>()
        for (idx in indices) {
            val uris = ImageUtils.parseImageUris(rows[idx].transaction.imageUri).take(MAX_THUMBS_PER_ROW)
            if (uris.isNotEmpty()) {
                rowToUris[idx] = uris
                uniqueUris.addAll(uris)
            }
        }
        if (uniqueUris.isEmpty()) return@coroutineScope emptyMap()

        val uriToBitmap = uniqueUris.map { uriStr ->
            async(Dispatchers.IO) {
                loadHighResBitmap(context, uriStr, maxDimension, bitmapCache)?.let { uriStr to it }
            }
        }.awaitAll().filterNotNull().toMap()

        buildMap {
            for ((idx, uris) in rowToUris) {
                put(idx, uris.mapNotNull { uriToBitmap[it] })
            }
        }
    }

    private fun createOutputFile(context: Context, shopName: String, extension: String): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeShop = shopName.replace(Regex("[^a-zA-Z0-9\\u0B80-\\u0BFF]+"), "_").trim('_').ifBlank { "All_Shops" }
        val fileTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return File(reportsDir, "Silver_Statement_${safeShop}_$fileTimestamp.$extension")
    }

    private fun drawBannerAndSummary(
        canvas: Canvas,
        paints: ReportPaints,
        shopName: String,
        totalDelivery: Double,
        totalReturn: Double,
        currentHold: Double,
        strings: AppStrings,
        businessName: String = "Silver ERP"
    ): Float {
        val headerTitle = businessName.trim().ifBlank { "Silver ERP" }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, paints.headerBg)
        drawSingleLineText(canvas, headerTitle, paints.title, MARGIN_X, 32f, PAGE_WIDTH - (2 * MARGIN_X))
        drawTextMultiline(canvas, "${strings.pdfShopPrefix} $shopName", paints.subtitle, MARGIN_X, 44f, PAGE_WIDTH - (2 * MARGIN_X))

        val summaryRect = RectF(MARGIN_X, 88f, PAGE_WIDTH - MARGIN_X, 122f)
        canvas.drawRoundRect(summaryRect, 8f, 8f, paints.summaryBg)

        canvas.drawText("${strings.pdfDeliverySummary}: ${totalDelivery}g", MARGIN_X + 12f, 109f, paints.summaryLabel)
        canvas.drawText("${strings.pdfReturnSummary}: ${totalReturn}g", MARGIN_X + 175f, 109f, paints.summaryLabel)
        canvas.drawText("${strings.pdfHoldSummary}: ${currentHold}g", PAGE_WIDTH - MARGIN_X - 12f, 109f, paints.holdSummary)

        return 134f
    }

    private fun buildHeaderLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Float,
        align: Layout.Alignment
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.toInt().coerceAtLeast(16))
            .setAlignment(align)
            .setMaxLines(2)
            .build()
    }

    private fun measureTableHeaderHeight(
        paints: ReportPaints,
        layout: TableColumnLayout,
        strings: AppStrings,
        includePhotoColumn: Boolean
    ): Float {
        val balLayout = buildHeaderLayout(
            strings.colBalanceFull,
            paints.colHeader,
            layout.balanceWidth + layout.gap * 0.4f,
            Layout.Alignment.ALIGN_OPPOSITE
        )
        val weightLayout = buildHeaderLayout(strings.colWeight, paints.colHeader, layout.weightWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val touchLayout = buildHeaderLayout(strings.colTouch, paints.colHeader, layout.touchWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val pureLayout = buildHeaderLayout(strings.colPure, paints.colHeader, layout.pureWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val photoHeight = if (includePhotoColumn) {
            buildHeaderLayout(strings.colPhoto, paints.colHeader, layout.photoMaxWidth.coerceAtLeast(32f), Layout.Alignment.ALIGN_NORMAL).height
        } else {
            0
        }
        val maxContentH = maxOf(
            balLayout.height,
            weightLayout.height,
            touchLayout.height,
            pureLayout.height,
            photoHeight,
            12
        )
        return maxContentH.toFloat() + 8f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        paints: ReportPaints,
        topY: Float,
        strings: AppStrings,
        layout: TableColumnLayout,
        includePhotoColumn: Boolean = true
    ): Float {
        val dateLayout = buildHeaderLayout(strings.colDate, paints.colHeader, 80f, Layout.Alignment.ALIGN_NORMAL)
        val typeLayout = buildHeaderLayout(strings.colType, paints.colHeader, layout.typeMaxWidth, Layout.Alignment.ALIGN_NORMAL)
        val weightLayout = buildHeaderLayout(strings.colWeight, paints.colHeader, layout.weightWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val touchLayout = buildHeaderLayout(strings.colTouch, paints.colHeader, layout.touchWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val pureLayout = buildHeaderLayout(strings.colPure, paints.colHeader, layout.pureWidth + 8f, Layout.Alignment.ALIGN_OPPOSITE)
        val balLayoutWidth = (layout.balanceWidth + layout.gap * 0.45f).coerceAtLeast(42f)
        val balLayout = buildHeaderLayout(strings.colBalanceFull, paints.colHeader, balLayoutWidth, Layout.Alignment.ALIGN_OPPOSITE)
        val photoLayout = if (includePhotoColumn) {
            buildHeaderLayout(strings.colPhoto, paints.colHeader, layout.photoMaxWidth.coerceAtLeast(32f), Layout.Alignment.ALIGN_NORMAL)
        } else {
            null
        }

        val maxH = maxOf(
            dateLayout.height,
            typeLayout.height,
            weightLayout.height,
            touchLayout.height,
            pureLayout.height,
            balLayout.height,
            photoLayout?.height ?: 0
        ).toFloat()

        fun drawBottomAligned(sl: StaticLayout, leftX: Float) {
            canvas.save()
            canvas.translate(leftX, topY + (maxH - sl.height))
            sl.draw(canvas)
            canvas.restore()
        }

        drawBottomAligned(dateLayout, layout.dateLeftX)
        drawBottomAligned(typeLayout, layout.typeLeftX)
        drawBottomAligned(weightLayout, layout.weightRightX - weightLayout.width)
        drawBottomAligned(touchLayout, layout.touchRightX - touchLayout.width)
        drawBottomAligned(pureLayout, layout.pureRightX - pureLayout.width)
        drawBottomAligned(balLayout, layout.balanceRightX - balLayout.width)
        if (photoLayout != null) {
            drawBottomAligned(photoLayout, layout.photoLeftX)
        }

        val lineY = topY + maxH + 5f
        canvas.drawLine(MARGIN_X, lineY, PAGE_WIDTH - MARGIN_X, lineY, paints.headerLine)
        return lineY + 2f
    }

    private fun drawStatementRow(
        canvas: Canvas,
        paints: ReportPaints,
        row: StatementRow,
        bitmaps: List<Bitmap>,
        rowTop: Float,
        rowHeight: Float,
        isAlternate: Boolean,
        showShopName: Boolean,
        strings: AppStrings,
        layout: TableColumnLayout,
        includePhotoColumn: Boolean = true
    ) {
        val tx = row.transaction
        val rowBottom = rowTop + rowHeight
        if (isAlternate) {
            canvas.drawRect(MARGIN_X, rowTop, PAGE_WIDTH - MARGIN_X, rowBottom, paints.altRowBg)
        }

        val hasShopSub = showShopName && tx.shopName.isNotBlank()
        val textY = when {
            includePhotoColumn && rowHeight >= ROW_HEIGHT_WITH_IMAGES && hasShopSub -> rowTop + 34f
            includePhotoColumn && rowHeight >= ROW_HEIGHT_WITH_IMAGES -> rowTop + 41f
            hasShopSub -> rowTop + 14f
            else -> rowTop + 16f
        }

        canvas.drawText(tx.date, layout.dateLeftX, textY, paints.cell)

        val typeEnum = TransactionType.fromLabel(tx.type)
        val typePaint = if (typeEnum.isDeliveryType) paints.deliveryType else paints.returnType
        val displayType = strings.transactionTypeDisplay(tx.type)
        drawSingleLineText(canvas, displayType, typePaint, layout.typeLeftX, textY, layout.typeMaxWidth)

        paints.cell.textAlign = Paint.Align.RIGHT
        canvas.drawText("${tx.weight}", layout.weightRightX, textY, paints.cell)
        canvas.drawText(
            StatementCalculator.formatTouch(tx.touch, tx.touchAdjustment),
            layout.touchRightX,
            textY,
            paints.cell
        )
        canvas.drawText("${tx.pureWeight}", layout.pureRightX, textY, paints.cell)
        paints.cell.textAlign = Paint.Align.LEFT

        val activeBalancePaint = if (row.runningBalance < 0) paints.negativeBalance else paints.balance
        activeBalancePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("${row.runningBalance}", layout.balanceRightX, textY, activeBalancePaint)
        activeBalancePaint.textAlign = Paint.Align.LEFT

        if (hasShopSub) {
            drawSingleLineText(canvas, tx.shopName, paints.shopSub, layout.typeLeftX, textY + 11f, layout.typeMaxWidth)
        }

        if (includePhotoColumn) {
            if (bitmaps.isNotEmpty()) {
                val count = bitmaps.size.coerceAtMost(MAX_THUMBS_PER_ROW)
                val availablePhotoW = layout.photoMaxWidth.coerceAtLeast(36f)
                val maxSlotWidth = ((availablePhotoW - (count - 1) * THUMB_GAP) / count.toFloat())
                    .coerceIn(32f, 108f)
                var cursorX = layout.photoLeftX
                bitmaps.take(MAX_THUMBS_PER_ROW).forEach { bmp ->
                    val drawnWidth = drawFittedBitmap(
                        canvas = canvas,
                        bitmap = bmp,
                        left = cursorX,
                        rowTop = rowTop,
                        rowHeight = rowHeight,
                        maxWidth = maxSlotWidth,
                        bitmapPaint = paints.bitmap,
                        borderPaint = paints.thumbBorder
                    )
                    cursorX += drawnWidth + THUMB_GAP
                }
            } else {
                canvas.drawText("-", layout.photoLeftX + 12f, textY, paints.shopSub)
            }
        }

        canvas.drawLine(MARGIN_X, rowBottom, PAGE_WIDTH - MARGIN_X, rowBottom, paints.line)
    }

    private fun drawProductPdfRow(
        canvas: Canvas,
        paints: ReportPaints,
        index: Int,
        product: Product,
        bitmap: Bitmap?,
        rowTop: Float,
        rowHeight: Float,
        isAlternate: Boolean,
        strings: AppStrings
    ) {
        val rowBottom = rowTop + rowHeight
        if (isAlternate) {
            canvas.drawRect(MARGIN_X, rowTop, PAGE_WIDTH - MARGIN_X, rowBottom, paints.altRowBg)
        }

        val hasImageSlot = product.imageUri.isNotBlank()
        val contentLeft = MARGIN_X + 8f
        val contentRight = PAGE_WIDTH - MARGIN_X - 8f
        val contentWidth = contentRight - contentLeft

        val infoTopY = if (hasImageSlot) {
            val imageTop = rowTop + 10f
            val imageBoxHeight = 140f
            val imageBoxRect = RectF(contentLeft, imageTop, contentRight, imageTop + imageBoxHeight)

            if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                val scale = minOf(contentWidth / bitmap.width.toFloat(), imageBoxHeight / bitmap.height.toFloat())
                val destWidth = (bitmap.width * scale).coerceAtLeast(1f)
                val destHeight = (bitmap.height * scale).coerceAtLeast(1f)
                val left = contentLeft + (contentWidth - destWidth) / 2f
                val top = imageTop + (imageBoxHeight - destHeight) / 2f
                val dest = RectF(left, top, left + destWidth, top + destHeight)
                canvas.drawBitmap(bitmap, null, dest, paints.bitmap)
                canvas.drawRect(dest, paints.thumbBorder)
            } else {
                canvas.drawRect(imageBoxRect, paints.thumbBorder)
                canvas.drawText("-", imageBoxRect.centerX() - 2f, imageBoxRect.centerY() + 3f, paints.shopSub)
            }
            imageTop + imageBoxHeight + 10f
        } else {
            rowTop + 10f
        }

        val namePaint = TextPaint(paints.balance).apply { textSize = 11.5f }
        val categoryPaint = TextPaint(paints.deliveryType).apply { textSize = 9.5f }
        val weightPaint = TextPaint(paints.cell).apply { textSize = 10f }

        val titleText = "$index. ${product.productName}"
        val titleLayout = StaticLayout.Builder.obtain(
            titleText,
            0,
            titleText.length,
            namePaint,
            contentWidth.toInt().coerceAtLeast(40)
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()

        canvas.save()
        canvas.translate(contentLeft, infoTopY)
        titleLayout.draw(canvas)
        canvas.restore()

        val metaY = infoTopY + titleLayout.height + 14f
        val weightText = "${strings.defaultWeightLabel}: ${product.defaultWeight} g"
        val weightWidth = weightPaint.measureText(weightText)
        val catMaxWidth = (contentWidth - weightWidth - 16f).coerceAtLeast(80f)
        drawTextMultiline(
            canvas,
            "${strings.categoryLabel}: ${product.category}",
            categoryPaint,
            contentLeft,
            metaY - 9f,
            catMaxWidth
        )
        weightPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(weightText, contentRight, metaY, weightPaint)
        weightPaint.textAlign = Paint.Align.LEFT

        canvas.drawLine(MARGIN_X, rowBottom, PAGE_WIDTH - MARGIN_X, rowBottom, paints.line)
    }

    private fun drawFittedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        left: Float,
        rowTop: Float,
        rowHeight: Float,
        maxWidth: Float,
        bitmapPaint: Paint,
        borderPaint: Paint
    ): Float {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return 0f

        val scale = minOf(maxWidth / bitmap.width.toFloat(), THUMB_MAX_HEIGHT / bitmap.height.toFloat())
        val destWidth = (bitmap.width * scale).coerceAtLeast(1f)
        val destHeight = (bitmap.height * scale).coerceAtLeast(1f)
        val top = rowTop + (rowHeight - destHeight) / 2f
        val dest = RectF(left, top, left + destWidth, top + destHeight)

        // Draw full uncropped source bitmap so zooming the PDF retains maximum detail
        canvas.drawBitmap(bitmap, null, dest, bitmapPaint)
        canvas.drawRect(dest, borderPaint)
        return destWidth
    }

    private fun drawFooter(
        canvas: Canvas,
        paints: ReportPaints,
        generatedOn: String,
        pageNum: Int,
        totalPages: Int,
        pageHeight: Float,
        strings: AppStrings
    ) {
        paints.footer.textAlign = Paint.Align.LEFT
        canvas.drawText("${strings.pdfGeneratedPrefix} $generatedOn", MARGIN_X, pageHeight - 16f, paints.footer)
        paints.footer.textAlign = Paint.Align.RIGHT
        canvas.drawText(strings.pdfPageOf(pageNum, totalPages), PAGE_WIDTH - MARGIN_X, pageHeight - 16f, paints.footer)
        paints.footer.textAlign = Paint.Align.LEFT
    }

    private fun drawSingleLineText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        baselineY: Float,
        maxWidth: Float
    ) {
        if (text.isEmpty()) return
        val available = maxWidth.coerceAtLeast(10f)
        val ellipsized = TextUtils.ellipsize(text, paint, available, TextUtils.TruncateAt.END)
        canvas.drawText(ellipsized, 0, ellipsized.length, x, baselineY, paint)
    }

    private fun drawTextMultiline(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Float
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.toInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(1)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private class ReportPaints(
        val headerBg: Paint,
        val summaryBg: Paint,
        val altRowBg: Paint,
        val line: Paint,
        val headerLine: Paint,
        val thumbBorder: Paint,
        val bitmap: Paint,
        val title: TextPaint,
        val subtitle: TextPaint,
        val summaryLabel: TextPaint,
        val holdSummary: TextPaint,
        val colHeader: TextPaint,
        val cell: TextPaint,
        val deliveryType: TextPaint,
        val returnType: TextPaint,
        val balance: TextPaint,
        val negativeBalance: TextPaint,
        val shopSub: TextPaint,
        val footer: TextPaint
    )

    private fun createPaints(): ReportPaints {
        return ReportPaints(
            headerBg = Paint().apply {
                color = Color.parseColor("#16216A")
                style = Paint.Style.FILL
            },
            summaryBg = Paint().apply {
                color = Color.parseColor("#F1F5F9")
                style = Paint.Style.FILL
            },
            altRowBg = Paint().apply {
                color = Color.parseColor("#F8FAFC")
                style = Paint.Style.FILL
            },
            line = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            },
            headerLine = Paint().apply {
                color = Color.parseColor("#64748B")
                strokeWidth = 1.2f
            },
            thumbBorder = Paint().apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            },
            bitmap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                isFilterBitmap = true
                isDither = true
            },
            title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            subtitle = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                textSize = 11f
            },
            summaryLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            holdSummary = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EA580C")
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            },
            colHeader = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            cell = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 8.5f
            },
            deliveryType = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            returnType = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#047857")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            balance = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            negativeBalance = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#DC2626")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            },
            shopSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 7.5f
            },
            footer = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
            }
        )
    }
}
