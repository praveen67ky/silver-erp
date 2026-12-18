package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.data.model.Product
import com.example.ui.localization.AppStrings

/**
 * Renders the luxury Royal Navy & Antique Gold product catalog PDF pages.
 */
internal object LuxuryProductCatalogRenderer {

    private const val MARGIN_X = 26f
    private const val HEADER_BANNER_HEIGHT = 74f
    private const val IMAGE_FRAME_TOP_OFFSET = 12f
    private const val IMAGE_FRAME_HEIGHT = 128f
    private const val DOUBLE_BORDER_INSET = 3.5f

    internal class CatalogTheme(
        val pageWidth: Float,
        val pageHeight: Float,
        val bitmapPaint: Paint
    ) {
        val centerX: Float = pageWidth / 2f
        val cardLeft: Float = MARGIN_X
        val cardRight: Float = pageWidth - MARGIN_X
        val cardWidth: Float = (cardRight - cardLeft).coerceAtLeast(100f)

        val navyBasePaint = Paint().apply {
            color = Color.parseColor("#081B38")
            style = Paint.Style.FILL
        }

        val velvetGlowTopLeftPaint = Paint().apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                pageWidth * 0.34f,
                pageHeight * 0.25f,
                pageWidth * 0.75f,
                intArrayOf(
                    Color.argb(180, 23, 55, 102),
                    Color.argb(75, 14, 37, 74),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val velvetGlowBottomRightPaint = Paint().apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                pageWidth * 0.76f,
                pageHeight * 0.70f,
                pageWidth * 0.68f,
                intArrayOf(
                    Color.argb(155, 20, 48, 92),
                    Color.argb(60, 12, 32, 66),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val velvetDrapeFoldPaint = Paint().apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                0f,
                pageWidth,
                pageHeight * 0.85f,
                intArrayOf(
                    Color.argb(55, 3, 10, 22),
                    Color.argb(25, 29, 64, 114),
                    Color.argb(65, 4, 12, 26),
                    Color.argb(22, 26, 58, 105),
                    Color.argb(55, 3, 10, 22)
                ),
                floatArrayOf(0f, 0.26f, 0.50f, 0.74f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val vignettePaint = Paint().apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                centerX,
                pageHeight * 0.5f,
                pageHeight * 0.68f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    Color.argb(120, 3, 9, 20)
                ),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val bannerBgPaint = Paint().apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                0f,
                pageWidth,
                HEADER_BANNER_HEIGHT,
                intArrayOf(
                    Color.parseColor("#0A1A36"),
                    Color.parseColor("#112850"),
                    Color.parseColor("#0A1B38")
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val goldMetallicLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            shader = LinearGradient(
                cardLeft,
                0f,
                cardRight,
                0f,
                intArrayOf(
                    Color.parseColor("#9A742A"),
                    Color.parseColor("#EED38A"),
                    Color.parseColor("#C79E46"),
                    Color.parseColor("#F3DB95"),
                    Color.parseColor("#9A742A")
                ),
                floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val bannerBottomTrimPaint = Paint().apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f,
                0f,
                pageWidth,
                0f,
                intArrayOf(
                    Color.parseColor("#7D5C22"),
                    Color.parseColor("#DFBD6B"),
                    Color.parseColor("#F5DF99"),
                    Color.parseColor("#C59D45"),
                    Color.parseColor("#7D5C22")
                ),
                floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val summaryBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 10, 26, 54)
            style = Paint.Style.FILL
        }

        val cornerDamaskStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 178, 146, 82)
            style = Paint.Style.STROKE
            strokeWidth = 1.3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val cornerDamaskThinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(68, 178, 146, 82)
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val cornerDamaskFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 172, 140, 76)
            style = Paint.Style.FILL
        }

        val dividerGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5B362")
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
            strokeCap = Paint.Cap.ROUND
        }

        val outerFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C8A250")
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }

        val innerFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E1C276")
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
        }

        val frameMatPaint = Paint().apply {
            color = Color.parseColor("#1D283A")
            style = Paint.Style.FILL
        }

        val frameMaskPaint = Paint().apply {
            color = Color.parseColor("#0B2040")
            style = Paint.Style.FILL
        }

        val frameOrnamentStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DEC074")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val frameOrnamentFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6C97E")
            style = Paint.Style.FILL
        }

        val rowSeparatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
            shader = LinearGradient(
                cardLeft,
                0f,
                cardRight,
                0f,
                intArrayOf(
                    Color.argb(70, 165, 130, 62),
                    Color.argb(210, 224, 192, 114),
                    Color.argb(70, 165, 130, 62)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val textOnlyCardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 16, 36, 70)
            style = Paint.Style.FILL
        }

        val textOnlyCardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 197, 160, 78)
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }

        val bannerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EED38D")
            textSize = 19f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        val bannerSubtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE2EC")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }

        val summaryLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E8EDF5")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val productNameLargePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ECD28B")
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }

        val productNameCompactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ECD28B")
            textSize = 13f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }

        val productMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5DBE6")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val placeholderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 213, 179, 98)
            textSize = 12f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 196, 204, 218)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val footerTagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 224, 198, 134)
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        val watermarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(22, 243, 222, 154)
            textSize = 34f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    fun createCatalogTheme(
        pageWidth: Float,
        pageHeight: Float,
        bitmapPaint: Paint
    ): CatalogTheme = CatalogTheme(pageWidth, pageHeight, bitmapPaint)

    fun drawPageBackground(
        canvas: Canvas,
        theme: CatalogTheme,
        watermarkText: String = ReportPdfGenerator.DEFAULT_WATERMARK_TEXT
    ) {
        // Deep royal navy velvet base with satin fold shading
        canvas.drawRect(0f, 0f, theme.pageWidth, theme.pageHeight, theme.navyBasePaint)
        canvas.drawRect(0f, 0f, theme.pageWidth, theme.pageHeight, theme.velvetGlowTopLeftPaint)
        canvas.drawRect(0f, 0f, theme.pageWidth, theme.pageHeight, theme.velvetGlowBottomRightPaint)
        canvas.drawRect(0f, 0f, theme.pageWidth, theme.pageHeight, theme.velvetDrapeFoldPaint)
        canvas.drawRect(0f, 0f, theme.pageWidth, theme.pageHeight, theme.vignettePaint)

        // Symmetrical antique gold corner & side damask flourishes
        drawCornerDamask(canvas, theme, mirrorRight = false, topY = 0f)
        drawCornerDamask(canvas, theme, mirrorRight = true, topY = 0f)
        drawCornerDamask(canvas, theme, mirrorRight = false, topY = theme.pageHeight, flipY = true)
        drawCornerDamask(canvas, theme, mirrorRight = true, topY = theme.pageHeight, flipY = true)

        // Diagonal light transparent brand watermark from Settings business name
        ReportPdfGenerator.drawDiagonalWatermark(
            canvas = canvas,
            paint = theme.watermarkPaint,
            width = theme.pageWidth,
            height = theme.pageHeight,
            text = watermarkText
        )
    }

    fun drawPageHeader(
        canvas: Canvas,
        theme: CatalogTheme,
        pageNumber: Int,
        businessName: String,
        strings: AppStrings,
        productCount: Int
    ): Float {
        return if (pageNumber == 1) {
            // Top royal navy banner with double gold border & corner filigree
            canvas.drawRect(0f, 0f, theme.pageWidth, HEADER_BANNER_HEIGHT, theme.bannerBgPaint)
            val bannerOuter = RectF(10f, 8f, theme.pageWidth - 10f, HEADER_BANNER_HEIGHT - 6f)
            val bannerInner = RectF(
                bannerOuter.left + 3f,
                bannerOuter.top + 3f,
                bannerOuter.right - 3f,
                bannerOuter.bottom - 3f
            )
            canvas.drawRect(bannerOuter, theme.outerFramePaint)
            canvas.drawRect(bannerInner, theme.innerFramePaint)
            drawFrameCornerFlourish(canvas, theme, bannerOuter.left, bannerOuter.top, flipX = false, flipY = false)
            drawFrameCornerFlourish(canvas, theme, bannerOuter.right, bannerOuter.top, flipX = true, flipY = false)
            drawFrameCornerFlourish(canvas, theme, bannerOuter.left, bannerOuter.bottom, flipX = false, flipY = true)
            drawFrameCornerFlourish(canvas, theme, bannerOuter.right, bannerOuter.bottom, flipX = true, flipY = true)

            // Metallic gold bottom trim under the banner
            canvas.drawRect(0f, HEADER_BANNER_HEIGHT - 2.2f, theme.pageWidth, HEADER_BANNER_HEIGHT, theme.bannerBottomTrimPaint)

            val headerTitle = businessName.trim().ifBlank { "Silver ERP" }
            val textMaxW = (theme.pageWidth - 64f).coerceAtLeast(160f)
            val ellipsizedTitle = TextUtils.ellipsize(
                headerTitle,
                theme.bannerTitlePaint,
                textMaxW,
                TextUtils.TruncateAt.END
            )
            canvas.drawText(
                ellipsizedTitle,
                0,
                ellipsizedTitle.length,
                MARGIN_X + 6f,
                34f,
                theme.bannerTitlePaint
            )

            val ellipsizedSubtitle = TextUtils.ellipsize(
                strings.productsPdfTitle,
                theme.bannerSubtitlePaint,
                textMaxW,
                TextUtils.TruncateAt.END
            )
            canvas.drawText(
                ellipsizedSubtitle,
                0,
                ellipsizedSubtitle.length,
                MARGIN_X + 6f,
                54f,
                theme.bannerSubtitlePaint
            )

            // Beveled / notched double-gold summary bar ("Silver Products Catalog" | "X Products")
            val summaryOuter = RectF(theme.cardLeft, 88f, theme.cardRight, 122f)
            val summaryInner = RectF(
                summaryOuter.left + 3f,
                summaryOuter.top + 3f,
                summaryOuter.right - 3f,
                summaryOuter.bottom - 3f
            )
            val outerOctagon = createChamferedRectPath(summaryOuter, chamfer = 6f)
            val innerOctagon = createChamferedRectPath(summaryInner, chamfer = 4.5f)
            canvas.drawPath(outerOctagon, theme.summaryBgPaint)
            canvas.drawPath(outerOctagon, theme.outerFramePaint)
            canvas.drawPath(innerOctagon, theme.innerFramePaint)

            val countText = strings.productsCountLabel(productCount)
            val countWidth = theme.summaryLabelPaint.measureText(countText)
            val labelMaxW = (theme.cardWidth - countWidth - 40f).coerceAtLeast(80f)
            val ellipsizedLabel = TextUtils.ellipsize(
                strings.productsPdfTitle,
                theme.summaryLabelPaint,
                labelMaxW,
                TextUtils.TruncateAt.END
            )
            theme.summaryLabelPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(
                ellipsizedLabel,
                0,
                ellipsizedLabel.length,
                summaryOuter.left + 14f,
                109f,
                theme.summaryLabelPaint
            )
            theme.summaryLabelPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(countText, summaryOuter.right - 14f, 109f, theme.summaryLabelPaint)
            theme.summaryLabelPaint.textAlign = Paint.Align.LEFT

            // Metallic gold divider line below summary bar
            canvas.drawLine(theme.cardLeft, 136f, theme.cardRight, 136f, theme.goldMetallicLinePaint)
            148f
        } else {
            drawTopOrnamentalDivider(
                canvas = canvas,
                theme = theme,
                y = 28f,
                lineLeft = theme.cardLeft + 56f,
                lineRight = theme.cardRight - 56f
            )
            48f
        }
    }

    fun drawEmptyState(
        canvas: Canvas,
        theme: CatalogTheme,
        message: String,
        topY: Float
    ) {
        val centerPaint = TextPaint(theme.bannerSubtitlePaint).apply {
            textAlign = Paint.Align.CENTER
            textSize = 12f
        }
        canvas.drawText(message, theme.centerX, topY + 32f, centerPaint)
    }

    fun drawProductCard(
        canvas: Canvas,
        theme: CatalogTheme,
        index: Int,
        product: Product,
        bitmap: Bitmap?,
        rowTop: Float,
        rowHeight: Float,
        strings: AppStrings
    ) {
        if (product.imageUri.isBlank()) {
            drawTextOnlyProductCard(canvas, theme, index, product, rowTop, rowHeight, strings)
            return
        }

        val frameTop = rowTop + IMAGE_FRAME_TOP_OFFSET
        val frameBottom = frameTop + IMAGE_FRAME_HEIGHT
        val outerRect = RectF(theme.cardLeft, frameTop, theme.cardRight, frameBottom)
        val innerRect = RectF(
            outerRect.left + DOUBLE_BORDER_INSET,
            outerRect.top + DOUBLE_BORDER_INSET,
            outerRect.right - DOUBLE_BORDER_INSET,
            outerRect.bottom - DOUBLE_BORDER_INSET
        )
        val photoBoxRect = RectF(
            innerRect.left + 1.5f,
            innerRect.top + 1.5f,
            innerRect.right - 1.5f,
            innerRect.bottom - 1.5f
        )

        // Dark slate velvet backdrop inside the frame
        canvas.drawRect(photoBoxRect, theme.frameMatPaint)

        // Draw full uncropped product photo fitted cleanly inside the frame
        if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            val scale = minOf(
                photoBoxRect.width() / bitmap.width.toFloat(),
                photoBoxRect.height() / bitmap.height.toFloat()
            )
            val destWidth = (bitmap.width * scale).coerceAtLeast(1f)
            val destHeight = (bitmap.height * scale).coerceAtLeast(1f)
            val left = photoBoxRect.left + (photoBoxRect.width() - destWidth) / 2f
            val top = photoBoxRect.top + (photoBoxRect.height() - destHeight) / 2f
            val dest = RectF(left, top, left + destWidth, top + destHeight)

            canvas.save()
            canvas.clipRect(photoBoxRect)
            canvas.drawBitmap(bitmap, null, dest, theme.bitmapPaint)
            canvas.restore()
        } else {
            canvas.drawText("—", photoBoxRect.centerX(), photoBoxRect.centerY() + 4f, theme.placeholderPaint)
        }

        // Double gold frame lines
        canvas.drawRect(outerRect, theme.outerFramePaint)
        canvas.drawRect(innerRect, theme.innerFramePaint)

        // Four corner filigree curls
        drawFrameCornerFlourish(canvas, theme, outerRect.left, outerRect.top, flipX = false, flipY = false)
        drawFrameCornerFlourish(canvas, theme, outerRect.right, outerRect.top, flipX = true, flipY = false)
        drawFrameCornerFlourish(canvas, theme, outerRect.left, outerRect.bottom, flipX = false, flipY = true)
        drawFrameCornerFlourish(canvas, theme, outerRect.right, outerRect.bottom, flipX = true, flipY = true)

        // Top-center and bottom-center ornate crests
        drawFrameCenterCrest(canvas, theme, theme.centerX, outerRect.top + 1.5f, flipY = false)
        drawFrameCenterCrest(canvas, theme, theme.centerX, outerRect.bottom - 1.5f, flipY = true)

        // Product name in champagne gold serif
        val titleText = "$index. ${product.productName}"
        val singleLineWidth = theme.productNameLargePaint.measureText(titleText)
        val metaBaselineY: Float

        if (singleLineWidth <= theme.cardWidth) {
            val titleTop = frameBottom + 8f
            val layout = StaticLayout.Builder.obtain(
                titleText,
                0,
                titleText.length,
                theme.productNameLargePaint,
                theme.cardWidth.toInt().coerceAtLeast(40)
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(theme.cardLeft, titleTop)
            layout.draw(canvas)
            canvas.restore()
            metaBaselineY = frameBottom + 42f
        } else {
            val titleTop = frameBottom + 6f
            val layout = StaticLayout.Builder.obtain(
                titleText,
                0,
                titleText.length,
                theme.productNameCompactPaint,
                theme.cardWidth.toInt().coerceAtLeast(40)
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            canvas.save()
            canvas.translate(theme.cardLeft, titleTop)
            layout.draw(canvas)
            canvas.restore()
            metaBaselineY = (titleTop + layout.height + 14f).coerceAtMost(rowTop + rowHeight - 10f)
        }

        // Metadata row: Category on the left, Default Weight on the right
        val weightText = "${strings.defaultWeightLabel}: ${product.defaultWeight} g"
        val weightWidth = theme.productMetaPaint.measureText(weightText)
        val categoryMaxWidth = (theme.cardWidth - weightWidth - 18f).coerceAtLeast(80f)
        val categoryText = "${strings.categoryLabel}: ${product.category}"
        val ellipsizedCategory = TextUtils.ellipsize(
            categoryText,
            theme.productMetaPaint,
            categoryMaxWidth,
            TextUtils.TruncateAt.END
        )

        theme.productMetaPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            ellipsizedCategory,
            0,
            ellipsizedCategory.length,
            theme.cardLeft,
            metaBaselineY,
            theme.productMetaPaint
        )

        theme.productMetaPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(weightText, theme.cardRight, metaBaselineY, theme.productMetaPaint)
        theme.productMetaPaint.textAlign = Paint.Align.LEFT

        // Subtle gold separator line at bottom of product block
        val separatorY = rowTop + rowHeight - 3f
        canvas.drawLine(theme.cardLeft, separatorY, theme.cardRight, separatorY, theme.rowSeparatorPaint)
    }

    private fun drawTextOnlyProductCard(
        canvas: Canvas,
        theme: CatalogTheme,
        index: Int,
        product: Product,
        rowTop: Float,
        rowHeight: Float,
        strings: AppStrings
    ) {
        val cardRect = RectF(theme.cardLeft, rowTop + 4f, theme.cardRight, rowTop + rowHeight - 4f)
        canvas.drawRoundRect(cardRect, 4f, 4f, theme.textOnlyCardBgPaint)
        canvas.drawRoundRect(cardRect, 4f, 4f, theme.textOnlyCardBorderPaint)

        val padX = 12f
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerWidth = (innerRight - innerLeft).coerceAtLeast(60f)

        val titleText = "$index. ${product.productName}"
        val ellipsizedTitle = TextUtils.ellipsize(
            titleText,
            theme.productNameCompactPaint,
            innerWidth,
            TextUtils.TruncateAt.END
        )
        canvas.drawText(
            ellipsizedTitle,
            0,
            ellipsizedTitle.length,
            innerLeft,
            rowTop + 23f,
            theme.productNameCompactPaint
        )

        val weightText = "${strings.defaultWeightLabel}: ${product.defaultWeight} g"
        val weightWidth = theme.productMetaPaint.measureText(weightText)
        val catMaxWidth = (innerWidth - weightWidth - 16f).coerceAtLeast(60f)
        val catText = "${strings.categoryLabel}: ${product.category}"
        val ellipsizedCat = TextUtils.ellipsize(
            catText,
            theme.productMetaPaint,
            catMaxWidth,
            TextUtils.TruncateAt.END
        )

        theme.productMetaPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            ellipsizedCat,
            0,
            ellipsizedCat.length,
            innerLeft,
            rowTop + 42f,
            theme.productMetaPaint
        )
        theme.productMetaPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(weightText, innerRight, rowTop + 42f, theme.productMetaPaint)
        theme.productMetaPaint.textAlign = Paint.Align.LEFT
    }

    fun drawCatalogFooter(
        canvas: Canvas,
        theme: CatalogTheme,
        generatedOn: String,
        pageNum: Int,
        totalPages: Int,
        strings: AppStrings
    ) {
        val metaY = theme.pageHeight - 21f
        val tagY = theme.pageHeight - 9f
        theme.footerPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("${strings.pdfGeneratedPrefix} $generatedOn", theme.cardLeft, metaY, theme.footerPaint)
        theme.footerPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(strings.pdfPageOf(pageNum, totalPages), theme.cardRight, metaY, theme.footerPaint)
        theme.footerPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(ReportPdfGenerator.REPORT_COPYRIGHT_TAG, theme.centerX, tagY, theme.footerTagPaint)
    }

    private fun createChamferedRectPath(rect: RectF, chamfer: Float): Path {
        val c = chamfer.coerceAtMost(minOf(rect.width(), rect.height()) / 3f)
        return Path().apply {
            moveTo(rect.left + c, rect.top)
            lineTo(rect.right - c, rect.top)
            lineTo(rect.right, rect.top + c)
            lineTo(rect.right, rect.bottom - c)
            lineTo(rect.right - c, rect.bottom)
            lineTo(rect.left + c, rect.bottom)
            lineTo(rect.left, rect.bottom - c)
            lineTo(rect.left, rect.top + c)
            close()
        }
    }

    private fun drawTopOrnamentalDivider(
        canvas: Canvas,
        theme: CatalogTheme,
        y: Float,
        lineLeft: Float,
        lineRight: Float
    ) {
        val centerX = theme.centerX
        val gapHalf = 38f
        if (centerX - gapHalf > lineLeft) {
            canvas.drawLine(lineLeft, y, centerX - gapHalf, y, theme.dividerGoldPaint)
        }
        if (lineRight > centerX + gapHalf) {
            canvas.drawLine(centerX + gapHalf, y, lineRight, y, theme.dividerGoldPaint)
        }
        drawScrollCrest(canvas, theme, centerX, y, scale = 1.1f, flipY = false)
    }

    private fun drawFrameCenterCrest(
        canvas: Canvas,
        theme: CatalogTheme,
        centerX: Float,
        centerY: Float,
        flipY: Boolean
    ) {
        val maskRect = RectF(centerX - 30f, centerY - 5f, centerX + 30f, centerY + 5f)
        canvas.drawRect(maskRect, theme.frameMaskPaint)

        canvas.drawCircle(centerX - 24f, centerY, 1.35f, theme.frameOrnamentFillPaint)
        canvas.drawCircle(centerX + 24f, centerY, 1.35f, theme.frameOrnamentFillPaint)

        drawScrollCrest(canvas, theme, centerX, centerY, scale = 0.85f, flipY = flipY)
    }

    private fun drawScrollCrest(
        canvas: Canvas,
        theme: CatalogTheme,
        centerX: Float,
        centerY: Float,
        scale: Float,
        flipY: Boolean
    ) {
        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.scale(scale, if (flipY) -scale else scale)

        val finial = Path().apply {
            moveTo(0f, -9f)
            cubicTo(2.4f, -4.5f, 3.6f, -2f, 0f, 2.2f)
            cubicTo(-3.6f, -2f, -2.4f, -4.5f, 0f, -9f)
            close()
        }
        canvas.drawPath(finial, theme.frameOrnamentFillPaint)

        val drop = Path().apply {
            moveTo(0f, 3.2f)
            cubicTo(1.8f, 4.8f, 1.4f, 6.8f, 0f, 7.6f)
            cubicTo(-1.4f, 6.8f, -1.8f, 4.8f, 0f, 3.2f)
            close()
        }
        canvas.drawPath(drop, theme.frameOrnamentFillPaint)

        for (dir in intArrayOf(-1, 1)) {
            canvas.save()
            canvas.scale(dir.toFloat(), 1f)

            val mainScroll = Path().apply {
                moveTo(2.2f, 0f)
                cubicTo(6f, -5.5f, 12f, -5.5f, 14.5f, -1f)
                cubicTo(16.5f, 2.5f, 12.5f, 5.2f, 9.5f, 3.4f)
                cubicTo(7.4f, 2.1f, 8.8f, -0.5f, 11.2f, 0.2f)
            }
            canvas.drawPath(mainScroll, theme.frameOrnamentStrokePaint)

            val outerTendril = Path().apply {
                moveTo(14.5f, -0.8f)
                cubicTo(18f, -3.5f, 22f, -2.2f, 22.8f, 0.8f)
                cubicTo(23.4f, 3.2f, 20.5f, 4.2f, 18.8f, 2.5f)
            }
            canvas.drawPath(outerTendril, theme.frameOrnamentStrokePaint)

            val lowerHook = Path().apply {
                moveTo(3f, 2.2f)
                cubicTo(5.5f, 5.2f, 8.8f, 5.4f, 9.6f, 3.4f)
            }
            canvas.drawPath(lowerHook, theme.frameOrnamentStrokePaint)

            canvas.restore()
        }

        canvas.restore()
    }

    private fun drawFrameCornerFlourish(
        canvas: Canvas,
        theme: CatalogTheme,
        cornerX: Float,
        cornerY: Float,
        flipX: Boolean,
        flipY: Boolean
    ) {
        canvas.save()
        canvas.translate(cornerX, cornerY)
        canvas.scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)

        canvas.drawRect(-2f, -2f, 8f, 8f, theme.frameMaskPaint)

        val cornerPath = Path().apply {
            moveTo(0f, 12f)
            lineTo(0f, 2.5f)
            cubicTo(0f, -2.5f, -4.5f, -3.5f, -4.5f, 0.5f)
            cubicTo(-4.5f, 3.6f, -0.5f, 4.2f, 2.2f, 2.2f)

            moveTo(12f, 0f)
            lineTo(2.5f, 0f)
            cubicTo(-2.5f, 0f, -3.5f, -4.5f, 0.5f, -4.5f)
            cubicTo(3.6f, -4.5f, 4.2f, -0.5f, 2.2f, 2.2f)

            moveTo(3.5f, 3.5f)
            cubicTo(7.5f, 4.5f, 10f, 7.5f, 7.8f, 9.6f)
            cubicTo(6.2f, 11f, 4.5f, 9.2f, 6.0f, 7.8f)

            moveTo(10f, -0.2f)
            cubicTo(14f, -3.2f, 18.5f, -2.0f, 17.5f, 0.8f)
            moveTo(-0.2f, 10f)
            cubicTo(-3.2f, 14f, -2.0f, 18.5f, 0.8f, 17.5f)
        }
        canvas.drawPath(cornerPath, theme.frameOrnamentStrokePaint)
        canvas.drawCircle(3.5f, 3.5f, 1.3f, theme.frameOrnamentFillPaint)

        canvas.restore()
    }

    private fun drawCornerDamask(
        canvas: Canvas,
        theme: CatalogTheme,
        mirrorRight: Boolean,
        topY: Float,
        flipY: Boolean = false
    ) {
        canvas.save()
        canvas.translate(if (mirrorRight) theme.pageWidth else 0f, topY)
        canvas.scale(if (mirrorRight) -1f else 1f, if (flipY) -1f else 1f)

        val mainBranches = Path().apply {
            moveTo(0f, 0f)
            cubicTo(22f, 16f, 48f, 36f, 76f, 66f)
            cubicTo(88f, 78f, 78f, 96f, 62f, 88f)
            cubicTo(50f, 82f, 54f, 66f, 66f, 70f)

            moveTo(10f, 6f)
            cubicTo(42f, 8f, 74f, 14f, 104f, 30f)
            cubicTo(116f, 36f, 112f, 50f, 98f, 44f)
            cubicTo(88f, 40f, 92f, 28f, 102f, 32f)

            moveTo(6f, 10f)
            cubicTo(8f, 42f, 14f, 74f, 30f, 104f)
            cubicTo(36f, 116f, 50f, 112f, 44f, 98f)
            cubicTo(40f, 88f, 28f, 92f, 32f, 102f)
        }
        canvas.drawPath(mainBranches, theme.cornerDamaskStrokePaint)

        val secondaryCurls = Path().apply {
            moveTo(32f, 24f)
            cubicTo(48f, 18f, 64f, 22f, 72f, 34f)
            cubicTo(78f, 43f, 68f, 52f, 60f, 46f)

            moveTo(24f, 32f)
            cubicTo(18f, 48f, 22f, 64f, 34f, 72f)
            cubicTo(43f, 78f, 52f, 68f, 46f, 60f)

            moveTo(58f, 12f)
            cubicTo(74f, 4f, 94f, 6f, 108f, 16f)

            moveTo(12f, 58f)
            cubicTo(4f, 74f, 6f, 94f, 16f, 108f)
        }
        canvas.drawPath(secondaryCurls, theme.cornerDamaskThinPaint)

        drawLeafPetal(canvas, theme.cornerDamaskFillPaint, 44f, 28f, angleDeg = 38f, scale = 1.1f)
        drawLeafPetal(canvas, theme.cornerDamaskFillPaint, 82f, 22f, angleDeg = 18f, scale = 0.95f)
        drawLeafPetal(canvas, theme.cornerDamaskFillPaint, 22f, 82f, angleDeg = 72f, scale = 0.95f)
        drawLeafPetal(canvas, theme.cornerDamaskFillPaint, 56f, 56f, angleDeg = 45f, scale = 1.15f)
        drawLeafPetal(canvas, theme.cornerDamaskFillPaint, 20f, 14f, angleDeg = 35f, scale = 0.85f)

        canvas.restore()
    }

    private fun drawLeafPetal(
        canvas: Canvas,
        paint: Paint,
        cx: Float,
        cy: Float,
        angleDeg: Float,
        scale: Float
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        canvas.scale(scale, scale)
        val leaf = Path().apply {
            moveTo(-7f, 0f)
            cubicTo(-2f, -4.5f, 4f, -3.5f, 9f, 0f)
            cubicTo(4f, 3.5f, -2f, 4.5f, -7f, 0f)
            close()
        }
        canvas.drawPath(leaf, paint)
        canvas.restore()
    }
}
