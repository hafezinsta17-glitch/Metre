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
import com.example.data.local.OfficeProfile
import com.example.data.model.JoistInfillType
import com.example.data.model.StructuralParams
import com.example.data.model.TakeoffResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates print-ready multi-page A4 Persian RTL PDF reports using Android's PdfDocument
 * with embedded Vazirmatn font, engineering office letterhead/logo, client name,
 * KPI summary, masonry/wallpost/joist-block details, Listofer table, concrete & formwork.
 */
object PdfReportGenerator {

    private const val PAGE_W = 595 // A4 width in pt (72 dpi)
    private const val PAGE_H = 842 // A4 height in pt (72 dpi)
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - 2 * MARGIN

    // Palette matching drafting theme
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

    fun generateReportPdf(
        context: Context,
        params: StructuralParams,
        result: TakeoffResult,
        officeProfile: OfficeProfile,
        clientNameOverride: String,
        sourceFileName: String,
    ): File {
        val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        // Clean old temp PDFs older than 2 hours
        val cutoff = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        pdfDir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }

        val safeBase = params.projectName
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .trim('_')
            .ifBlank { "MetrehSazeh" }
            .take(32)
        val outFile = File(pdfDir, "${safeBase}_Report_${System.currentTimeMillis()}.pdf")

        val baseFont = ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
        val boldFont = Typeface.create(baseFont, Typeface.BOLD)
        val logoBitmap = loadLogoBitmap(officeProfile.logoPath)

        val dateStr = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date())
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
            y = MARGIN
            if (isFirst) {
                y = drawLetterhead(canvas!!, baseFont, boldFont, officeProfile, logoBitmap, dateStr, fillPaint, strokePaint)
            } else {
                // Compact continuation header
                val c = canvas!!
                fillPaint.color = COLOR_NAVY
                c.drawRect(0f, 0f, PAGE_W.toFloat(), 30f, fillPaint)
                drawRtlText(
                    canvas = c,
                    text = "${officeProfile.officeName.ifBlank { "متره سازه" }}  |  ${params.projectName}" +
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

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_H - 46f) {
                startNewPage(isFirst = false)
            }
        }

        // Start Page 1
        startNewPage(isFirst = true)

        // Project & Client Information Box
        y = drawProjectInfoBox(
            canvas = canvas!!,
            y = y,
            baseFont = baseFont,
            boldFont = boldFont,
            params = params,
            result = result,
            clientName = effectiveClient,
            sourceFileName = sourceFileName,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
        )
        y += 14f

        // KPI Summary Row (4 cards)
        ensureSpace(72f)
        y = drawKpiRow(canvas!!, y, baseFont, boldFont, params, result, fillPaint, strokePaint)
        y += 16f

        // Aggregates & Cement Card
        ensureSpace(120f)
        y = drawKeyValueSection(
            canvas = canvas!!,
            y = y,
            title = "خلاصه شن، ماسه و سیمان کل پروژه",
            accentColor = COLOR_TEAL,
            bgColor = COLOR_TEAL_BG,
            rows = listOf(
                "ماسه بتن" to "${result.sandM3} m³  (${result.sandTon} تن)",
                "ماسه ملات دیوارچینی" to "${result.wallMasonrySummary?.mortarSandM3 ?: 0.0} m³",
                "جمع کل ماسه پروژه" to "${result.totalSandWithMortarM3} m³  (${result.totalSandWithMortarTon} تن)",
                "شن بادامی / نخودی بتن" to "${result.gravelM3} m³  (${result.gravelTon} تن)",
                "سیمان بتن (کیسه ۵۰ کیلویی)" to "${result.totalCementBags50Kg} کیسه",
                "جمع کل سیمان با ملات دیوار" to "${result.totalCementWithMortarBags} کیسه",
            ),
            baseFont = baseFont,
            boldFont = boldFont,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
        )
        y += 12f

        // Column Stirrups, Crossties & Overlap
        val st = result.stirrupLayout
        ensureSpace(115f)
        y = drawKeyValueSection(
            canvas = canvas!!,
            y = y,
            title = if (params.structureSystemEnum().name == "MASONRY") "کلاف قائم، خاموت و اورلپ" else "خاموت، سنجاقی و اورلپ ستون‌ها",
            accentColor = COLOR_ORANGE,
            bgColor = COLOR_ORANGE_BG,
            rows = listOf(
                "طول ناحیه بحرانی (l₀)" to "${st.criticalLengthM} m  |  گام ${st.criticalSpacingCm.toInt()} / ${st.middleSpacingCm.toInt()} cm",
                "تعداد خاموت هر ستون / طبقه" to "پایین ${st.countBottomCritical} + میانی ${st.countMiddle} + بالا ${st.countTopCritical} + چشمه ${st.countJoint} = ${st.totalPerColumnPerFloor} عدد",
                "کل خاموت پروژه" to "${st.totalAllColumnsAllFloors} عدد  (طول برش: ${st.stirrupCutLengthM} m)",
                "سنجاقی / تنگ داخلی کل پروژه" to if (st.crosstiesTotalAllFloors > 0) "${st.crosstiesTotalAllFloors} عدد (${st.crosstiesTotalWeightKg} kg)" else "۰ عدد",
                "طول اورلپ (${st.lapSpliceFactor}d)" to "${st.lapLengthM} m",
            ),
            baseFont = baseFont,
            boldFont = boldFont,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
        )
        y += 12f

        // Joist, Block/EPS Foam & Negative Support
        result.joistBlockSummary?.let { jb ->
            val rows = mutableListOf(
                "تیرچه سقفی (${jb.directionLabelFa})" to "${jb.totalJoistCount} عدد (${jb.joistCountPerFloor} در طبقه)  |  متراژ کل: ${jb.totalJoistLengthM} m",
                "طول هر تیرچه" to "${jb.joistUnitLengthM} m  |  آکس به آکس ${jb.joistSpacingCm.toInt()} cm",
            )
            if (jb.infillType == JoistInfillType.EPS_FOAM) {
                rows.add("فوم / یونولیت سقفی" to "${jb.totalInfillCount} ورق ۲ متری (دانسیته ${jb.foamDensityKgPerM3} kg/m³)")
                rows.add("حجم و وزن کل فوم" to "${jb.foamTotalVolumeM3} m³  |  ${jb.foamTotalWeightKg} kg")
            } else {
                rows.add("بلوک سقفی" to "${jb.totalInfillCount} عدد (${jb.infillWidthCm.toInt()}×${jb.infillUnitLengthCm.toInt()}×${jb.blockHeightCm.toInt()} cm)")
            }
            rows.add("منفی اتکا (Ø${jb.negativeBarDiameterMm})" to "${jb.totalNegativeCount} شاخه  |  وزن: ${jb.totalNegativeWeightKg} kg")

            ensureSpace(125f)
            y = drawKeyValueSection(
                canvas = canvas!!,
                y = y,
                title = "تیرچه، ${if (jb.infillType == JoistInfillType.EPS_FOAM) "فوم (یونولیت)" else "بلوک"} و منفی اتکا",
                accentColor = COLOR_PRIMARY,
                bgColor = COLOR_PRIMARY_BG,
                rows = rows,
                baseFont = baseFont,
                boldFont = boldFont,
                fillPaint = fillPaint,
                strokePaint = strokePaint,
            )
            y += 12f
        }

        // Wallpost & Bolts (Concrete structure)
        result.wallPostSummary?.let { wp ->
            ensureSpace(105f)
            y = drawKeyValueSection(
                canvas = canvas!!,
                y = y,
                title = "والپست و انکربولت (پروفیل ${wp.profileTitle})",
                accentColor = COLOR_PRIMARY,
                bgColor = COLOR_PRIMARY_BG,
                rows = listOf(
                    "تعداد وادار قائم / افقی" to "${wp.verticalCount} قائم / ${wp.horizontalCount} افقی",
                    "متراژ و وزن کل پروفیل" to "${wp.totalLengthM} m  |  ${wp.totalWeightKg} kg",
                    "تعداد انکربولت (M${wp.boltDiameterMm})" to "${wp.anchorBoltCount} عدد",
                    "بست ستون / میلگرد بستر" to "${wp.columnClipCount} عدد  |  ${wp.bedJointRebarLengthM} m",
                ),
                baseFont = baseFont,
                boldFont = boldFont,
                fillPaint = fillPaint,
                strokePaint = strokePaint,
            )
            y += 12f
        }

        // Wall Masonry (Bricks/Blocks)
        result.wallMasonrySummary?.let { wm ->
            ensureSpace(95f)
            y = drawKeyValueSection(
                canvas = canvas!!,
                y = y,
                title = "دیوارچینی — ${wm.unitTitleFa}",
                accentColor = COLOR_ORANGE,
                bgColor = COLOR_ORANGE_BG,
                rows = listOf(
                    "متراژ خالص دیوار (کسر ${wm.openingPercent.toInt()}%)" to "${wm.netAreaM2} m² (ناخالص ${wm.grossAreaM2} m²)",
                    "تعداد کل (با پرت)" to "${String.format(Locale.US, "%,d", wm.totalUnits)} ${wm.unitLabelFa}",
                    "ملات ماسه سیمان" to "${wm.mortarVolumeM3} m³ (سیمان ${wm.mortarCementBags50Kg.toInt()} کیسه | ماسه ${wm.mortarSandM3} m³)",
                ),
                baseFont = baseFont,
                boldFont = boldFont,
                fillPaint = fillPaint,
                strokePaint = strokePaint,
            )
            y += 14f
        }

        // ============================================================
        // LISTOFER TABLE (Starts on Page 2 cleanly or continues if room)
        // ============================================================
        if (y > PAGE_H * 0.55f) startNewPage(isFirst = false)

        drawSectionHeading(canvas!!, y, "جدول کامل لیستوفر میلگردها", COLOR_ORANGE, boldFont, fillPaint)
        y += 26f

        val colWidths = floatArrayOf(46f, 165f, 38f, 44f, 52f, 58f, 66f, 62f) // sum = 531 pt == CONTENT_W
        val headers = listOf("علامت", "شرح عضو", "سایز", "تعداد", "طول واحد", "طول کل", "وزن (kg)", "شاخه ۱۲m")

        fun drawListoferHeader() {
            fillPaint.color = COLOR_NAVY
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 22f, fillPaint)
            var cx = MARGIN + CONTENT_W
            for (i in headers.indices) {
                val cw = colWidths[i]
                cx -= cw
                drawCenteredText(canvas!!, headers[i], cx, y + 5f, cw, 8.3f, Color.WHITE, boldFont)
            }
            y += 22f
        }

        drawListoferHeader()
        result.listoferItems.forEachIndexed { idx, item ->
            val rowH = 26f
            if (y + rowH > PAGE_H - 50f) {
                startNewPage(isFirst = false)
                drawListoferHeader()
            }
            fillPaint.color = if (idx % 2 == 0) Color.WHITE else COLOR_ROW_ALT
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, strokePaint)

            val vals = listOf(
                item.mark,
                item.descriptionFa,
                "Ø${item.diameterMm}",
                "${item.count}",
                "${item.unitLengthM}m",
                String.format(Locale.US, "%,.0f", item.totalLengthM),
                String.format(Locale.US, "%,.1f", item.totalWeightKg),
                "${item.stockBars12m}",
            )
            var cx = MARGIN + CONTENT_W
            for (i in vals.indices) {
                val cw = colWidths[i]
                cx -= cw
                if (i == 1) {
                    drawRtlText(canvas!!, vals[i], cx + 3f, y + 5f, cw - 6f, 7.6f, COLOR_TEXT, baseFont, maxLines = 2)
                } else {
                    drawCenteredText(canvas!!, vals[i], cx, y + 7f, cw, 8f, if (i == 0) COLOR_ORANGE else COLOR_TEXT, if (i == 0 || i == 6) boldFont else baseFont)
                }
            }
            y += rowH
        }
        y += 16f

        // Diameter Summary Table
        ensureSpace(40f + result.diameterSummaries.size * 22f)
        drawSectionHeading(canvas!!, y, "خلاصه خرید میلگرد بر اساس سایز (با لحاظ پرت)", COLOR_PRIMARY, boldFont, fillPaint)
        y += 24f
        val dWidths = floatArrayOf(120f, 137f, 137f, 137f)
        val dHeaders = listOf("سایز میلگرد", "طول کل (m)", "وزن خالص (kg)", "تعداد شاخه ۱۲ متری")
        fillPaint.color = COLOR_PRIMARY
        canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 20f, fillPaint)
        var dcx = MARGIN + CONTENT_W
        for (i in dHeaders.indices) {
            dcx -= dWidths[i]
            drawCenteredText(canvas!!, dHeaders[i], dcx, y + 4f, dWidths[i], 8.5f, Color.WHITE, boldFont)
        }
        y += 20f
        result.diameterSummaries.forEachIndexed { idx, s ->
            fillPaint.color = if (idx % 2 == 0) Color.WHITE else COLOR_ROW_ALT
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 20f, fillPaint)
            canvas!!.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 20f, strokePaint)
            val dVals = listOf(
                "Ø${s.diameterMm}",
                String.format(Locale.US, "%,.1f m", s.totalLengthM),
                String.format(Locale.US, "%,.1f kg", s.totalWeightKg),
                "${s.stockBars12m} شاخه",
            )
            dcx = MARGIN + CONTENT_W
            for (i in dVals.indices) {
                dcx -= dWidths[i]
                drawCenteredText(canvas!!, dVals[i], dcx, y + 4f, dWidths[i], 8.5f, COLOR_TEXT, if (i == 0 || i == 3) boldFont else baseFont)
            }
            y += 20f
        }
        y += 16f

        // Concrete Breakdown
        ensureSpace(40f + result.concreteItems.size * 22f)
        drawSectionHeading(canvas!!, y, "تفکیک حجم بتن و قالب‌بندی", COLOR_TEAL, boldFont, fillPaint)
        y += 24f
        val cRows = result.concreteItems.map {
            it.titleFa to "${String.format(Locale.US, "%.2f", it.volumeM3)} m³  |  ${it.cementBags50Kg.toInt()} کیسه سیمان"
        } + result.formworkItems.map {
            it.titleFa to "${String.format(Locale.US, "%.1f", it.areaM2)} m² قالب"
        }
        y = drawKeyValueSection(
            canvas = canvas!!,
            y = y,
            title = "جمع کل بتن: ${result.totalConcreteM3} m³ (بتن مگر ${result.leanConcreteM3} m³)  •  جمع قالب: ${result.totalFormworkM2} m²",
            accentColor = COLOR_TEAL,
            bgColor = COLOR_TEAL_BG,
            rows = cRows,
            baseFont = baseFont,
            boldFont = boldFont,
            fillPaint = fillPaint,
            strokePaint = strokePaint,
        )
        y += 24f

        // Engineer Signature Block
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
            text = "توضیح: مقادیر محاسبه‌شده بر اساس پارامترهای واردشده در نرم‌افزار و ضوابط مبحث ۹ و پیوست ششم استاندارد ۲۸۰۰ می‌باشد.",
            x = MARGIN + 236f,
            y = y + 18f,
            width = CONTENT_W - 236f,
            size = 8f,
            color = COLOR_MUTED,
            typeface = baseFont,
        )

        // Finish last page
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
        // Top navy banner strip
        fillPaint.color = COLOR_NAVY
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 10f, fillPaint)

        val topY = 22f
        val boxH = 82f
        val card = RectF(MARGIN, topY, MARGIN + CONTENT_W, topY + boxH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(card, 10f, 10f, fillPaint)
        canvas.drawRoundRect(card, 10f, 10f, strokePaint)

        // Logo slot on the right side (RTL visual lead!)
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
        drawRtlText(
            canvas = canvas,
            text = office.officeName.ifBlank { "گزارش متره سازه و لیستوفر" },
            x = textX,
            y = topY + 12f,
            width = textW,
            size = 15f,
            color = COLOR_NAVY,
            typeface = boldFont,
            maxLines = 1,
        )
        val subLine = buildString {
            if (office.engineerName.isNotBlank()) append("مهندس مسئول: ${office.engineerName}")
            if (office.licenseNumber.isNotBlank()) {
                if (isNotEmpty()) append("  •  ")
                append("شماره پروانه: ${office.licenseNumber}")
            }
        }.ifBlank { "گزارش برآورد مصالح، لیستوفر میلگرد، بتن و قالب‌بندی" }

        drawRtlText(canvas, subLine, textX, topY + 37f, textW, 9f, COLOR_PRIMARY, baseFont, maxLines = 1)

        val contactLine = listOf(office.phone, office.address, office.emailOrWebsite)
            .filter { it.isNotBlank() }
            .joinToString("  |  ")
        if (contactLine.isNotBlank()) {
            drawRtlText(canvas, contactLine, textX, topY + 55f, textW, 8f, COLOR_MUTED, baseFont, maxLines = 1)
        }

        // Date badge on far left
        val dateRect = RectF(MARGIN + 10f, topY + 20f, MARGIN + 102f, topY + 62f)
        fillPaint.color = COLOR_PRIMARY_BG
        canvas.drawRoundRect(dateRect, 8f, 8f, fillPaint)
        drawCenteredText(canvas, "تاریخ گزارش", MARGIN + 10f, topY + 27f, 92f, 7.5f, COLOR_MUTED, baseFont)
        drawCenteredText(canvas, dateStr, MARGIN + 10f, topY + 42f, 92f, 9.5f, COLOR_PRIMARY, boldFont)

        return topY + boxH + 12f
    }

    private fun drawProjectInfoBox(
        canvas: Canvas,
        y: Float,
        baseFont: Typeface,
        boldFont: Typeface,
        params: StructuralParams,
        result: TakeoffResult,
        clientName: String,
        sourceFileName: String,
        fillPaint: Paint,
        strokePaint: Paint,
    ): Float {
        val h = 62f
        val rect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + h)
        fillPaint.color = COLOR_ROW_ALT
        canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
        canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

        val halfW = (CONTENT_W - 24f) / 2f
        val rightX = MARGIN + 12f + halfW + 4f
        val leftX = MARGIN + 10f

        drawRtlText(canvas, "نام پروژه: ${params.projectName}", rightX, y + 9f, halfW, 9.5f, COLOR_NAVY, boldFont, maxLines = 1)
        drawRtlText(canvas, "نام مشتری / کارفرما: ${clientName.ifBlank { "ثبت‌نشده" }}", leftX, y + 9f, halfW, 9.5f, COLOR_PRIMARY, boldFont, maxLines = 1)
        drawRtlText(
            canvas,
            "نوع سازه: ${result.structureSystem.titleFa}  |  طبقات: ${params.floors}  |  زیربنا: ${result.totalBuiltAreaM2} m²",
            rightX,
            y + 34f,
            halfW,
            8.5f,
            COLOR_MUTED,
            baseFont,
            maxLines = 1,
        )
        drawRtlText(
            canvas,
            "پلان: ${params.planWidthM}×${params.planLengthM} m" + if (sourceFileName.isNotBlank()) "  ($sourceFileName)" else "",
            leftX,
            y + 34f,
            halfW,
            8.5f,
            COLOR_MUTED,
            baseFont,
            maxLines = 1,
        )
        return y + h
    }

    private fun drawKpiRow(
        canvas: Canvas,
        y: Float,
        baseFont: Typeface,
        boldFont: Typeface,
        params: StructuralParams,
        result: TakeoffResult,
        fillPaint: Paint,
        strokePaint: Paint,
    ): Float {
        val gap = 8f
        val cardW = (CONTENT_W - 3 * gap) / 4f
        val cardH = 60f
        val items = listOf(
            Triple("کل میلگرد (با ${params.wastePercent.toInt()}% پرت)", "${String.format(Locale.US, "%,.0f", result.totalRebarWithWasteKg)} kg", "${result.totalStockBars12m} شاخه ۱۲m" to COLOR_ORANGE),
            Triple("حجم کل بتن", "${String.format(Locale.US, "%.1f", result.totalConcreteM3 + result.leanConcreteM3)} m³", "${result.totalCementBags50Kg} کیسه سیمان" to COLOR_TEAL),
            Triple("متراژ قالب‌بندی", "${String.format(Locale.US, "%.1f", result.totalFormworkM2)} m²", "قالب کل سازه" to COLOR_PRIMARY),
            Triple("شاخص مصرف میلگرد", "${result.steelIndexKgPerM2}", "kg / m²" to COLOR_NAVY),
        )
        items.forEachIndexed { idx, (title, value, subPair) ->
            val left = MARGIN + CONTENT_W - (idx + 1) * cardW - idx * gap
            val rect = RectF(left, y, left + cardW, y + cardH)
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
            canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
            // Top accent line
            fillPaint.color = subPair.second
            canvas.drawRect(left + 6f, y, left + cardW - 6f, y + 3f, fillPaint)
            drawCenteredText(canvas, title, left + 4f, y + 9f, cardW - 8f, 7.2f, COLOR_MUTED, baseFont)
            drawCenteredText(canvas, value, left + 4f, y + 25f, cardW - 8f, 11.5f, subPair.second, boldFont)
            drawCenteredText(canvas, subPair.first, left + 4f, y + 43f, cardW - 8f, 7.2f, COLOR_MUTED, baseFont)
        }
        return y + cardH
    }

    private fun drawSectionHeading(
        canvas: Canvas,
        y: Float,
        title: String,
        accent: Int,
        boldFont: Typeface,
        fillPaint: Paint,
    ) {
        fillPaint.color = accent
        canvas.drawRect(MARGIN + CONTENT_W - 4f, y + 2f, MARGIN + CONTENT_W, y + 18f, fillPaint)
        drawRtlText(canvas, title, MARGIN, y, CONTENT_W - 10f, 11f, COLOR_NAVY, boldFont, maxLines = 1)
    }

    private fun drawKeyValueSection(
        canvas: Canvas,
        y: Float,
        title: String,
        accentColor: Int,
        bgColor: Int,
        rows: List<Pair<String, String>>,
        baseFont: Typeface,
        boldFont: Typeface,
        fillPaint: Paint,
        strokePaint: Paint,
    ): Float {
        val headerH = 22f
        val rowH = 19f
        val totalH = headerH + rows.size * rowH + 6f
        val rect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + totalH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
        canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

        // Header tint
        fillPaint.color = bgColor
        canvas.drawRoundRect(RectF(MARGIN + 1f, y + 1f, MARGIN + CONTENT_W - 1f, y + headerH), 7f, 7f, fillPaint)
        drawRtlText(canvas, title, MARGIN + 10f, y + 4f, CONTENT_W - 20f, 9.2f, accentColor, boldFont, maxLines = 1)

        var ry = y + headerH + 3f
        rows.forEachIndexed { idx, (label, value) ->
            if (idx > 0) {
                strokePaint.color = Color.parseColor("#E2E8F0")
                canvas.drawLine(MARGIN + 10f, ry, MARGIN + CONTENT_W - 10f, ry, strokePaint)
                strokePaint.color = COLOR_BORDER
            }
            val labelW = CONTENT_W * 0.48f
            val valW = CONTENT_W * 0.48f
            drawRtlText(canvas, label, MARGIN + CONTENT_W - 10f - labelW, ry + 3f, labelW, 8.2f, COLOR_MUTED, baseFont, maxLines = 1)
            drawRtlText(canvas, value, MARGIN + 10f, ry + 3f, valW, 8.3f, COLOR_TEXT, boldFont, align = Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
            ry += rowH
        }
        return y + totalH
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
