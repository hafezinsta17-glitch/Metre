package com.example.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.calculator.CostEstimateSummary
import com.example.data.calculator.CostEstimator
import com.example.data.calculator.CostLineCategory
import com.example.data.local.OfficeProfile
import com.example.data.model.StructuralParams
import com.example.data.model.TakeoffResult
import com.example.util.JalaliDateUtil
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Generates an A4 Persian RTL Cost Estimation PDF report in Iranian Rial
 * including engineering office letterhead/logo, client name, Shamsi date,
 * itemized unit & total prices, category subtotals, grand total, and signature block.
 */
object CostPdfReportGenerator {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - 2 * MARGIN // 531 pt

    private val COLOR_NAVY = Color.parseColor("#0F172A")
    private val COLOR_PRIMARY = Color.parseColor("#1D4ED8")
    private val COLOR_PRIMARY_BG = Color.parseColor("#EFF6FF")
    private val COLOR_ORANGE = Color.parseColor("#C2410C")
    private val COLOR_ORANGE_BG = Color.parseColor("#FFF7ED")
    private val COLOR_TEAL = Color.parseColor("#0F766E")
    private val COLOR_TEAL_BG = Color.parseColor("#F0FDFA")
    private val COLOR_BORDER = Color.parseColor("#CBD5E1")
    private val COLOR_ROW_ALT = Color.parseColor("#F8FAFC")
    private val COLOR_TEXT = Color.parseColor("#0F172A")
    private val COLOR_MUTED = Color.parseColor("#475569")

    fun generateCostReportPdf(
        context: Context,
        params: StructuralParams,
        result: TakeoffResult,
        estimate: CostEstimateSummary,
        officeProfile: OfficeProfile,
        clientNameOverride: String,
    ): File {
        val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        pdfDir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }

        val safeBase = params.projectName
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .trim('_')
            .ifBlank { "MetrehSazeh" }
            .take(32)
        val outFile = File(pdfDir, "${safeBase}_Cost_${System.currentTimeMillis()}.pdf")

        val baseFont = ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
        val boldFont = Typeface.create(baseFont, Typeface.BOLD)
        val logoBitmap = loadLogoBitmap(officeProfile.logoPath)

        val dateStr = JalaliDateUtil.formatJalaliDate()
        val effectiveClient = clientNameOverride.trim().ifBlank { params.clientName.trim() }

        val doc = PdfDocument()
        var pageNum = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = COLOR_BORDER
            strokeWidth = 0.8f
        }

        fun startNewPage(isFirst: Boolean = false) {
            page?.let {
                drawFooter(it.canvas, baseFont, officeProfile, pageNum)
                doc.finishPage(it)
            }
            pageNum++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
            page = doc.startPage(info)
            canvas = page!!.canvas
            if (isFirst) {
                y = drawLetterhead(canvas!!, baseFont, boldFont, officeProfile, logoBitmap, dateStr, fillPaint, strokePaint)
            } else {
                fillPaint.color = COLOR_NAVY
                canvas!!.drawRect(0f, 0f, PAGE_W.toFloat(), 30f, fillPaint)
                drawRtlText(
                    canvas = canvas!!,
                    text = "گزارش برآورد هزینه مصالح  |  ${params.projectName}" +
                        if (effectiveClient.isNotBlank()) "  —  کارفرما: $effectiveClient" else "",
                    x = MARGIN,
                    y = 7f,
                    width = CONTENT_W,
                    size = 9.5f,
                    color = Color.WHITE,
                    typeface = boldFont,
                )
                y = 46f
            }
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_H - 48f) {
                startNewPage(isFirst = false)
            }
        }

        startNewPage(isFirst = true)

        // Title Banner
        val titleBox = RectF(MARGIN, y, MARGIN + CONTENT_W, y + 28f)
        fillPaint.color = COLOR_ORANGE_BG
        canvas!!.drawRoundRect(titleBox, 8f, 8f, fillPaint)
        strokePaint.color = COLOR_ORANGE
        canvas!!.drawRoundRect(titleBox, 8f, 8f, strokePaint)
        strokePaint.color = COLOR_BORDER
        drawCenteredText(
            canvas = canvas!!,
            text = "صورت برآورد ریالی مصالح ساختمانی  •  ${estimate.mode.titleFa}",
            x = MARGIN,
            y = y + 6f,
            width = CONTENT_W,
            size = 10.5f,
            color = COLOR_ORANGE,
            typeface = boldFont,
        )
        y += 38f

        // Project & Client Box
        val infoH = 54f
        val infoRect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + infoH)
        fillPaint.color = COLOR_ROW_ALT
        canvas!!.drawRoundRect(infoRect, 8f, 8f, fillPaint)
        canvas!!.drawRoundRect(infoRect, 8f, 8f, strokePaint)
        val halfW = (CONTENT_W - 24f) / 2f
        val rightX = MARGIN + 12f + halfW + 4f
        val leftX = MARGIN + 10f
        drawRtlText(canvas!!, "نام پروژه: ${params.projectName}", rightX, y + 8f, halfW, 9.2f, COLOR_NAVY, boldFont, maxLines = 1)
        drawRtlText(canvas!!, "نام مشتری / کارفرما: ${effectiveClient.ifBlank { "ثبت‌نشده" }}", leftX, y + 8f, halfW, 9.2f, COLOR_PRIMARY, boldFont, maxLines = 1)
        drawRtlText(
            canvas!!,
            "نوع سازه: ${result.structureSystem.titleFa}  |  طبقات: ${params.floors}",
            rightX,
            y + 30f,
            halfW,
            8.3f,
            COLOR_MUTED,
            baseFont,
            maxLines = 1,
        )
        drawRtlText(
            canvas!!,
            "زیربنا: ${String.format(Locale.US, "%.1f", result.totalBuiltAreaM2)} m²  |  پلان: ${params.planWidthM}×${params.planLengthM} m",
            leftX,
            y + 30f,
            halfW,
            8.3f,
            COLOR_MUTED,
            baseFont,
            maxLines = 1,
        )
        y += infoH + 14f

        // Grand Total Highlight Card
        val heroH = 58f
        val heroRect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + heroH)
        fillPaint.color = COLOR_NAVY
        canvas!!.drawRoundRect(heroRect, 10f, 10f, fillPaint)
        drawRtlText(
            canvas = canvas!!,
            text = "جمع کل برآورد مصالح:",
            x = MARGIN + CONTENT_W - 180f,
            y = y + 11f,
            width = 166f,
            size = 9f,
            color = Color.parseColor("#CBD5E1"),
            typeface = baseFont,
        )
        drawRtlText(
            canvas = canvas!!,
            text = CostEstimator.formatRial(estimate.grandTotalRial),
            x = MARGIN + CONTENT_W - 290f,
            y = y + 27f,
            width = 276f,
            size = 15f,
            color = Color.parseColor("#FDBA74"),
            typeface = boldFont,
        )
        drawRtlText(
            canvas = canvas!!,
            text = "هزینه هر مترمربع زیربنا:\n${CostEstimator.formatRial(estimate.costPerM2Rial)}",
            x = MARGIN + 14f,
            y = y + 12f,
            width = 200f,
            size = 9.5f,
            color = Color.WHITE,
            typeface = boldFont,
            align = Layout.Alignment.ALIGN_OPPOSITE,
            maxLines = 2,
        )
        y += heroH + 16f

        // Itemized Cost Table
        val colWidths = floatArrayOf(155f, 84f, 64f, 104f, 124f) // sum = 531
        val headers = listOf("شرح مصالح", "مقدار", "واحد", "قیمت واحد (ریال)", "مبلغ کل (ریال)")

        fun drawTableHeader() {
            fillPaint.color = COLOR_PRIMARY
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 24f, fillPaint)
            var cx = MARGIN + CONTENT_W
            for (i in headers.indices) {
                val cw = colWidths[i]
                cx -= cw
                drawCenteredText(canvas!!, headers[i], cx, y + 6f, cw, 8.3f, Color.WHITE, boldFont)
            }
            y += 24f
        }

        drawSectionHeading(canvas!!, y, "جدول تفکیکی قیمت مصالح ساختمانی", COLOR_PRIMARY, boldFont, fillPaint)
        y += 22f
        drawTableHeader()

        estimate.items.forEachIndexed { idx, item ->
            val rowH = 27f
            if (y + rowH > PAGE_H - 54f) {
                startNewPage(isFirst = false)
                drawTableHeader()
            }
            fillPaint.color = if (idx % 2 == 0) Color.WHITE else COLOR_ROW_ALT
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, strokePaint)

            val vals = listOf(
                item.titleFa,
                item.quantityDisplay,
                item.unitLabelFa,
                CostEstimator.formatInt(item.unitPriceRial),
                CostEstimator.formatInt(item.totalPriceRial),
            )
            var cx = MARGIN + CONTENT_W
            for (i in vals.indices) {
                val cw = colWidths[i]
                cx -= cw
                if (i == 0) {
                    drawRtlText(canvas!!, vals[i], cx + 4f, y + 5f, cw - 8f, 8f, COLOR_TEXT, baseFont, maxLines = 2)
                } else {
                    drawCenteredText(
                        canvas = canvas!!,
                        text = vals[i],
                        x = cx,
                        y = y + 7f,
                        width = cw,
                        size = 8.1f,
                        color = if (i == 4 && item.totalPriceRial > 0L) COLOR_ORANGE else COLOR_TEXT,
                        typeface = if (i == 4) boldFont else baseFont,
                    )
                }
            }
            y += rowH
        }

        // Total Row
        ensureSpace(26f)
        fillPaint.color = COLOR_ORANGE_BG
        canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 24f, fillPaint)
        canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 24f, strokePaint)
        drawRtlText(
            canvas = canvas!!,
            text = "جمع کل برآورد مصالح (ریال)",
            x = MARGIN + colWidths[4] + 8f,
            y = y + 5f,
            width = CONTENT_W - colWidths[4] - 16f,
            size = 9.2f,
            color = COLOR_NAVY,
            typeface = boldFont,
            maxLines = 1,
        )
        drawCenteredText(
            canvas = canvas!!,
            text = CostEstimator.formatInt(estimate.grandTotalRial),
            x = MARGIN,
            y = y + 5f,
            width = colWidths[4],
            size = 9.4f,
            color = COLOR_ORANGE,
            typeface = boldFont,
        )
        y += 38f

        // Category Subtotal Breakdown
        val nonZeroCats = CostLineCategory.entries.filter { (estimate.categorySubtotals[it] ?: 0L) > 0L }
        if (nonZeroCats.isNotEmpty()) {
            ensureSpace(36f + nonZeroCats.size * 20f)
            drawSectionHeading(canvas!!, y, "جمع‌بندی به تفکیک بخش‌های اجرایی", COLOR_TEAL, boldFont, fillPaint)
            y += 22f
            val boxH = nonZeroCats.size * 20f + 8f
            val catRect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + boxH)
            fillPaint.color = COLOR_TEAL_BG
            canvas!!.drawRoundRect(catRect, 8f, 8f, fillPaint)
            canvas!!.drawRoundRect(catRect, 8f, 8f, strokePaint)

            var ry = y + 5f
            nonZeroCats.forEach { cat ->
                val amount = estimate.categorySubtotals[cat] ?: 0L
                val pct = if (estimate.grandTotalRial > 0L) {
                    (amount * 100.0 / estimate.grandTotalRial.toDouble()).toInt()
                } else 0
                drawRtlText(
                    canvas = canvas!!,
                    text = "${cat.titleFa}  ($pct%)",
                    x = MARGIN + 220f,
                    y = ry + 3f,
                    width = CONTENT_W - 232f,
                    size = 8.6f,
                    color = COLOR_TEXT,
                    typeface = baseFont,
                    maxLines = 1,
                )
                drawRtlText(
                    canvas = canvas!!,
                    text = CostEstimator.formatRial(amount),
                    x = MARGIN + 12f,
                    y = ry + 3f,
                    width = 200f,
                    size = 8.6f,
                    color = COLOR_TEAL,
                    typeface = boldFont,
                    align = Layout.Alignment.ALIGN_OPPOSITE,
                    maxLines = 1,
                )
                ry += 20f
            }
            y += boxH + 22f
        }

        // Signature Block & Disclaimer
        ensureSpace(78f)
        val sigBox = RectF(MARGIN, y, MARGIN + 220f, y + 66f)
        fillPaint.color = COLOR_ROW_ALT
        canvas!!.drawRoundRect(sigBox, 8f, 8f, fillPaint)
        canvas!!.drawRoundRect(sigBox, 8f, 8f, strokePaint)
        drawRtlText(
            canvas = canvas!!,
            text = "مهر و امضای مهندس مسئول\n${officeProfile.engineerName.ifBlank { officeProfile.officeName.ifBlank { "دفتر فنی مهندسی" } }}" +
                if (officeProfile.licenseNumber.isNotBlank()) "\nپروانه: ${officeProfile.licenseNumber}" else "",
            x = MARGIN + 10f,
            y = y + 8f,
            width = 200f,
            size = 8.5f,
            color = COLOR_MUTED,
            typeface = boldFont,
            align = Layout.Alignment.ALIGN_CENTER,
        )
        drawRtlText(
            canvas = canvas!!,
            text = "توضیح: این برآورد بر اساس مقادیر محاسبه‌شده سازه و قیمت‌های واحد واردشده توسط کاربر (به ریال) در تاریخ $dateStr تهیه شده است. وزن میلگرد شامل طولی، خاموت، سنجاقی، اورلپ، منفی اتکا و پرت می‌باشد.",
            x = MARGIN + 236f,
            y = y + 12f,
            width = CONTENT_W - 236f,
            size = 8f,
            color = COLOR_MUTED,
            typeface = baseFont,
        )

        page?.let {
            drawFooter(it.canvas, baseFont, officeProfile, pageNum)
            doc.finishPage(it)
        }
        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
        logoBitmap?.recycle()
        return outFile
    }

    private fun drawLetterhead(
        canvas: Canvas,
        baseFont: Typeface,
        boldFont: Typeface,
        office: OfficeProfile,
        logo: Bitmap?,
        dateStr: String,
        fillPaint: Paint,
        strokePaint: Paint,
    ): Float {
        fillPaint.color = COLOR_NAVY
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 10f, fillPaint)

        val topY = 22f
        val boxH = 82f
        val card = RectF(MARGIN, topY, MARGIN + CONTENT_W, topY + boxH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(card, 10f, 10f, fillPaint)
        canvas.drawRoundRect(card, 10f, 10f, strokePaint)

        val logoSize = 62f
        val logoLeft = MARGIN + CONTENT_W - logoSize - 12f
        val logoTop = topY + (boxH - logoSize) / 2f
        val logoRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
        if (logo != null) {
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(logoRect, 8f, 8f, fillPaint)
            val pad = 3f
            val availW = (logoSize - 2 * pad).coerceAtLeast(1f)
            val availH = (logoSize - 2 * pad).coerceAtLeast(1f)
            val scale = minOf(availW / logo.width.coerceAtLeast(1), availH / logo.height.coerceAtLeast(1))
            val drawW = logo.width * scale
            val drawH = logo.height * scale
            val drawLeft = logoLeft + (logoSize - drawW) / 2f
            val drawTop = logoTop + (logoSize - drawH) / 2f
            canvas.drawBitmap(logo, null, RectF(drawLeft, drawTop, drawLeft + drawW, drawTop + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRoundRect(logoRect, 8f, 8f, strokePaint)
        } else {
            fillPaint.color = COLOR_PRIMARY_BG
            canvas.drawRoundRect(logoRect, 8f, 8f, fillPaint)
            canvas.drawRoundRect(logoRect, 8f, 8f, strokePaint)
            drawCenteredText(canvas, "متره سازه", logoLeft, logoTop + 24f, logoSize, 9f, COLOR_PRIMARY, boldFont)
        }

        val textW = CONTENT_W - logoSize - 135f
        val textX = logoLeft - textW - 12f
        drawRtlText(canvas, office.officeName.ifBlank { "گزارش برآورد هزینه مصالح" }, textX, topY + 12f, textW, 15f, COLOR_NAVY, boldFont, maxLines = 1)
        val subLine = buildString {
            if (office.engineerName.isNotBlank()) append("مهندس مسئول: ${office.engineerName}")
            if (office.licenseNumber.isNotBlank()) {
                if (isNotEmpty()) append("  •  ")
                append("شماره پروانه: ${office.licenseNumber}")
            }
        }.ifBlank { "برآورد ریالی مصالح ساختمانی بر اساس متره دقیق پروژه" }
        drawRtlText(canvas, subLine, textX, topY + 37f, textW, 9f, COLOR_PRIMARY, baseFont, maxLines = 1)

        val contactLine = listOf(office.phone, office.address, office.emailOrWebsite)
            .filter { it.isNotBlank() }
            .joinToString("  |  ")
        if (contactLine.isNotBlank()) {
            drawRtlText(canvas, contactLine, textX, topY + 55f, textW, 8f, COLOR_MUTED, baseFont, maxLines = 1)
        }

        val dateRect = RectF(MARGIN + 10f, topY + 20f, MARGIN + 102f, topY + 62f)
        fillPaint.color = COLOR_PRIMARY_BG
        canvas.drawRoundRect(dateRect, 8f, 8f, fillPaint)
        drawCenteredText(canvas, "تاریخ گزارش", MARGIN + 10f, topY + 27f, 92f, 7.5f, COLOR_MUTED, baseFont)
        drawCenteredText(canvas, dateStr, MARGIN + 10f, topY + 42f, 92f, 9.5f, COLOR_PRIMARY, boldFont)

        return topY + boxH + 12f
    }

    private fun drawSectionHeading(canvas: Canvas, y: Float, title: String, accent: Int, boldFont: Typeface, fillPaint: Paint) {
        fillPaint.color = accent
        canvas.drawRect(MARGIN + CONTENT_W - 4f, y + 2f, MARGIN + CONTENT_W, y + 18f, fillPaint)
        drawRtlText(canvas, title, MARGIN, y, CONTENT_W - 10f, 10.5f, COLOR_NAVY, boldFont, maxLines = 1)
    }

    private fun drawFooter(canvas: Canvas, baseFont: Typeface, office: OfficeProfile, pageNum: Int) {
        val fy = PAGE_H - 26f
        val linePaint = Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f }
        canvas.drawLine(MARGIN, fy - 4f, MARGIN + CONTENT_W, fy - 4f, linePaint)
        val label = office.officeName.ifBlank { "نرم‌افزار متره سازه" } +
            if (office.phone.isNotBlank()) "  •  ${office.phone}" else ""
        drawRtlText(canvas, label, MARGIN + 80f, fy, CONTENT_W - 80f, 7.5f, COLOR_MUTED, baseFont, maxLines = 1)
        drawRtlText(canvas, "صفحه $pageNum", MARGIN, fy, 70f, 7.5f, COLOR_MUTED, baseFont, align = Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        size: Float,
        color: Int,
        typeface: Typeface,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        maxLines: Int = 4,
    ) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            this.typeface = typeface
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt().coerceAtLeast(1))
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawCenteredText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        size: Float,
        color: Int,
        typeface: Typeface,
    ) {
        drawRtlText(canvas, text, x, y, width, size, color, typeface, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1)
    }

    private fun loadLogoBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            val maxDim = 256
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
}
