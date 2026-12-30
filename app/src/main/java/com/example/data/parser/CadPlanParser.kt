package com.example.data.parser

import com.example.data.model.CadColumnPoint
import com.example.data.model.CadFileKind
import com.example.data.model.CadLine
import com.example.data.model.CadPlanData
import com.example.data.model.StructuralParams
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Parses AutoCAD DWG (binary header, version, metadata & readable structural tokens)
 * and DXF (full ASCII entity geometry: LINE, LWPOLYLINE, CIRCLE, INSERT, TEXT, MTEXT).
 */
object CadPlanParser {

    private val DWG_VERSIONS = mapOf(
        "AC1012" to "AutoCAD R13",
        "AC1014" to "AutoCAD R14",
        "AC1015" to "AutoCAD 2000 / 2002",
        "AC1018" to "AutoCAD 2004 / 2006",
        "AC1021" to "AutoCAD 2007 / 2009",
        "AC1024" to "AutoCAD 2010 / 2012",
        "AC1027" to "AutoCAD 2013 / 2017",
        "AC1032" to "AutoCAD 2018 – 2025",
    )

    private val COLUMN_LAYER_KEYWORDS = listOf("COL", "STUN", "SOTOON", "COLUMN", "PILAR", "ستون", "C-")
    private val BEAM_LAYER_KEYWORDS = listOf("BEAM", "TIR", "TIE", "تیر", "B-", "FRAME")
    private val FOUND_LAYER_KEYWORDS = listOf("FOUND", "FOOT", "STRIP", "MAT", "فونداسیون", "پی")
    private val AXIS_LAYER_KEYWORDS = listOf("AXIS", "GRID", "AXE", "اکس", "آکس")

    fun parseStream(fileName: String, inputStream: InputStream, fileSizeHint: Long = 0L): CadPlanData {
        val maxBytes = 8 * 1024 * 1024 // 8 MB safety guard for mobile memory
        val bytes = inputStream.use { it.readBytes().let { raw -> if (raw.size > maxBytes) raw.copyOf(maxBytes) else raw } }
        val actualSize = if (fileSizeHint > 0L) fileSizeHint else bytes.size.toLong()
        val headAscii = if (bytes.size >= 6) String(bytes, 0, 6, Charsets.US_ASCII) else ""

        return when {
            headAscii.startsWith("AC10") -> parseDwgBinary(fileName, actualSize, headAscii, bytes)
            looksLikeDxf(bytes) -> parseDxfAscii(fileName, actualSize, bytes, isSample = false)
            fileName.lowercase(Locale.ROOT).endsWith(".dwg") -> {
                CadPlanData(
                    fileName = fileName,
                    fileSizeBytes = actualSize,
                    kind = CadFileKind.DWG_BINARY,
                    dwgVersionCode = headAscii.takeIf { it.isNotBlank() } ?: "نامشخص",
                    dwgVersionLabel = "فایل باینری غیر استاندارد یا فشرده",
                    statusMessage = "هدر استاندارد AutoCAD DWG (AC10xx) در ابتدای این فایل پیدا نشد. لطفاً ابعاد پلان و تعداد ستون‌ها را به‌صورت دستی بررسی و وارد کنید یا فایل را با فرمت DXF ذخیره نمایید.",
                    isWarning = true,
                )
            }
            else -> {
                CadPlanData(
                    fileName = fileName,
                    fileSizeBytes = actualSize,
                    kind = CadFileKind.NONE,
                    statusMessage = "فرمت فایل پشتیبانی نمی‌شود. لطفاً فایل با پسوند DWG یا DXF انتخاب کنید.",
                    isWarning = true,
                )
            }
        }
    }

    private fun looksLikeDxf(bytes: ByteArray): Boolean {
        val sampleLen = min(bytes.size, 4096)
        val text = String(bytes, 0, sampleLen, Charsets.ISO_8859_1)
        return text.contains("SECTION") && (text.contains("HEADER") || text.contains("ENTITIES") || text.contains("TABLES"))
    }

    private fun parseDwgBinary(fileName: String, fileSize: Long, magic: String, bytes: ByteArray): CadPlanData {
        val versionLabel = DWG_VERSIONS[magic] ?: "AutoCAD ($magic)"
        val extractedTokens = extractReadableStructuralTokens(bytes)
        val columnTokens = extractedTokens.filter { Regex("^C\\d{1,3}$", RegexOption.IGNORE_CASE).matches(it) }

        return CadPlanData(
            fileName = fileName,
            fileSizeBytes = fileSize,
            kind = CadFileKind.DWG_BINARY,
            dwgVersionCode = magic,
            dwgVersionLabel = versionLabel,
            detectedUnit = "نیازمند تأیید کاربر",
            detectedTokens = extractedTokens,
            detectedColumnCount = columnTokens.size,
            statusMessage = "فایل DWG نسخه $versionLabel ($magic) با موفقیت خوانده شد. به دلیل ساختار باینری اختصاصی Autodesk DWG، برای محاسبه دقیق و بدون خطا لطفاً ابعاد پلان، تعداد ستون‌ها و آرماتور را در بخش پایین تأیید کنید — یا نقشه را در AutoCAD با فرمت ASCII DXF ذخیره و وارد کنید تا هندسه و لایه‌ها کاملاً خودکار استخراج شوند.",
            isWarning = true,
        )
    }

    private fun extractReadableStructuralTokens(bytes: ByteArray): List<String> {
        val scanLimit = min(bytes.size, 512 * 1024)
        val sb = StringBuilder()
        val found = LinkedHashSet<String>()
        val tokenRegex = Regex("(C\\d{1,2}|B\\d{1,2}|F\\d{1,2}|COL\\w*|BEAM\\w*|SLAB\\w*|FOUND\\w*|GRID\\w*|AXIS\\w*|STR\\w*|STIRRUP|Ø\\d{1,2})", RegexOption.IGNORE_CASE)

        for (i in 0 until scanLimit) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 32..126) {
                sb.append(b.toChar())
            } else {
                if (sb.length in 2..28) {
                    val word = sb.toString().trim()
                    if (tokenRegex.containsMatchIn(word)) {
                        found.add(word.take(24))
                    }
                }
                sb.clear()
                if (found.size >= 18) break
            }
        }
        return found.toList()
    }

    private fun parseDxfAscii(fileName: String, fileSize: Long, bytes: ByteArray, isSample: Boolean): CadPlanData {
        val text = String(bytes, Charset.forName("UTF-8"))
        val rawLines = text.lineSequence().map { it.trim() }.toList()
        val pairs = ArrayList<Pair<Int, String>>(rawLines.size / 2)

        var idx = 0
        while (idx + 1 < rawLines.size) {
            val code = rawLines[idx].toIntOrNull()
            val value = rawLines[idx + 1]
            if (code != null) {
                pairs.add(code to value)
            }
            idx += 2
        }

        // Read INSUNITS from HEADER section
        var insUnits = 6 // Default meters if absent
        var inHeader = false
        var waitingInsUnits = false
        for ((code, value) in pairs) {
            if (code == 2 && value == "HEADER") inHeader = true
            else if (code == 0 && value == "ENDSEC" && inHeader) break
            if (inHeader) {
                if (code == 9 && value == "\$INSUNITS") waitingInsUnits = true
                else if (waitingInsUnits && code == 70) {
                    insUnits = value.toIntOrNull() ?: 6
                    waitingInsUnits = false
                }
            }
        }

        // Parse ENTITIES section
        val lines = mutableListOf<CadLine>()
        val columns = mutableListOf<CadColumnPoint>()
        val layers = LinkedHashSet<String>()
        val textLabels = mutableListOf<String>()
        var entityCount = 0

        var inEntities = false
        var i = 0
        while (i < pairs.size) {
            val (code, value) = pairs[i]
            if (code == 2 && value == "ENTITIES") {
                inEntities = true
                i++
                continue
            }
            if (inEntities && code == 0 && value == "ENDSEC") break
            if (!inEntities) {
                i++
                continue
            }
            if (code == 0) {
                val entityType = value.uppercase(Locale.ROOT)
                val entityPairs = mutableListOf<Pair<Int, String>>()
                var j = i + 1
                while (j < pairs.size && pairs[j].first != 0) {
                    entityPairs.add(pairs[j])
                    j++
                }
                i = j
                entityCount++

                val layer = entityPairs.firstOrNull { it.first == 8 }?.second ?: "0"
                layers.add(layer)
                val layerUpper = layer.uppercase(Locale.ROOT)

                val lineKind = when {
                    COLUMN_LAYER_KEYWORDS.any { layerUpper.contains(it) } -> "COLUMN"
                    BEAM_LAYER_KEYWORDS.any { layerUpper.contains(it) } -> "BEAM"
                    FOUND_LAYER_KEYWORDS.any { layerUpper.contains(it) } -> "FOUNDATION"
                    AXIS_LAYER_KEYWORDS.any { layerUpper.contains(it) } -> "AXIS"
                    else -> "LINE"
                }

                when (entityType) {
                    "LINE" -> {
                        val x1 = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val y1 = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val x2 = entityPairs.firstOrNull { it.first == 11 }?.second?.toDoubleOrNull() ?: continue
                        val y2 = entityPairs.firstOrNull { it.first == 21 }?.second?.toDoubleOrNull() ?: continue
                        lines.add(CadLine(x1, y1, x2, y2, layer, lineKind))
                    }
                    "LWPOLYLINE" -> {
                        val xs = mutableListOf<Double>()
                        val ys = mutableListOf<Double>()
                        var isClosed = false
                        for ((ec, ev) in entityPairs) {
                            when (ec) {
                                10 -> ev.toDoubleOrNull()?.let { xs.add(it) }
                                20 -> ev.toDoubleOrNull()?.let { ys.add(it) }
                                70 -> if ((ev.toIntOrNull() ?: 0) and 1 == 1) isClosed = true
                            }
                        }
                        val n = min(xs.size, ys.size)
                        if (n >= 2) {
                            for (k in 0 until n - 1) {
                                lines.add(CadLine(xs[k], ys[k], xs[k + 1], ys[k + 1], layer, lineKind))
                            }
                            if (isClosed && n >= 3) {
                                lines.add(CadLine(xs[n - 1], ys[n - 1], xs[0], ys[0], layer, lineKind))
                            }
                            if (lineKind == "COLUMN" && isClosed && n >= 3) {
                                val minX = xs.minOrNull() ?: 0.0
                                val maxX = xs.maxOrNull() ?: 0.0
                                val minY = ys.minOrNull() ?: 0.0
                                val maxY = ys.maxOrNull() ?: 0.0
                                columns.add(
                                    CadColumnPoint(
                                        x = (minX + maxX) / 2.0,
                                        y = (minY + maxY) / 2.0,
                                        widthM = max(0.05, maxX - minX),
                                        depthM = max(0.05, maxY - minY),
                                        layer = layer,
                                    )
                                )
                            }
                        }
                    }
                    "CIRCLE" -> {
                        val cx = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val cy = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val r = entityPairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull() ?: 0.2
                        if (lineKind == "COLUMN") {
                            columns.add(CadColumnPoint(cx, cy, r * 2, r * 2, layer))
                        }
                    }
                    "INSERT" -> {
                        val x = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val y = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val blockName = entityPairs.firstOrNull { it.first == 2 }?.second.orEmpty().uppercase(Locale.ROOT)
                        if (lineKind == "COLUMN" || COLUMN_LAYER_KEYWORDS.any { blockName.contains(it) }) {
                            columns.add(CadColumnPoint(x, y, 0.4, 0.4, layer, blockName))
                        }
                    }
                    "TEXT", "MTEXT" -> {
                        val str = entityPairs.firstOrNull { it.first == 1 }?.second?.trim()
                        if (!str.isNullOrBlank() && textLabels.size < 20) {
                            textLabels.add(str.take(20))
                        }
                    }
                }
            } else {
                i++
            }
        }

        // Bounding box & automatic unit scaling
        val allX = mutableListOf<Double>()
        val allY = mutableListOf<Double>()
        lines.forEach {
            allX.add(it.x1); allX.add(it.x2)
            allY.add(it.y1); allY.add(it.y2)
        }
        columns.forEach {
            allX.add(it.x); allY.add(it.y)
        }

        val rawW = if (allX.isNotEmpty()) (allX.maxOrNull()!! - allX.minOrNull()!!) else 0.0
        val rawH = if (allY.isNotEmpty()) (allY.maxOrNull()!! - allY.minOrNull()!!) else 0.0
        val maxSpan = max(rawW, rawH)

        val (scaleToMeters, unitLabel) = when {
            insUnits == 4 -> 0.001 to "میلی‌متر (تبدیل‌شده به متر)"
            insUnits == 5 -> 0.01 to "سانتی‌متر (تبدیل‌شده به متر)"
            insUnits == 6 -> 1.0 to "متر"
            insUnits == 1 -> 0.0254 to "اینچ (تبدیل‌شده به متر)"
            insUnits == 2 -> 0.3048 to "فوت (تبدیل‌شده به متر)"
            maxSpan > 1000.0 -> 0.001 to "میلی‌متر (تشخیص خودکار)"
            maxSpan > 80.0 -> 0.01 to "سانتی‌متر (تشخیص خودکار)"
            else -> 1.0 to "متر (تشخیص خودکار)"
        }

        val scaledLines = lines.map {
            it.copy(
                x1 = it.x1 * scaleToMeters,
                y1 = it.y1 * scaleToMeters,
                x2 = it.x2 * scaleToMeters,
                y2 = it.y2 * scaleToMeters,
            )
        }
        val scaledCols = columns.map {
            it.copy(
                x = it.x * scaleToMeters,
                y = it.y * scaleToMeters,
                widthM = (it.widthM * scaleToMeters).coerceIn(0.20, 1.50),
                depthM = (it.depthM * scaleToMeters).coerceIn(0.20, 1.50),
            )
        }

        val beamLengthM = scaledLines
            .filter { it.kind == "BEAM" }
            .sumOf { hypot(it.x2 - it.x1, it.y2 - it.y1) }

        val planW = (rawW * scaleToMeters).let { (it * 100).roundToInt() / 100.0 }
        val planL = (rawH * scaleToMeters).let { (it * 100).roundToInt() / 100.0 }

        val msg = if (isSample) {
            "پلان نمونه DXF (۴ طبقه، دهانه ۲×۳ به ابعاد ۱۰×۱۵ متر با ۱۲ ستون) جهت تست محاسبات بارگذاری شد."
        } else {
            "فایل DXF با $entityCount موجودیت، ${layers.size} لایه و ${scaledCols.size} ستون با موفقیت تحلیل شد."
        }

        return CadPlanData(
            fileName = fileName,
            fileSizeBytes = fileSize,
            kind = if (isSample) CadFileKind.SAMPLE_DXF else CadFileKind.DXF_PARSED,
            dwgVersionCode = "DXF",
            dwgVersionLabel = if (isSample) "پلان نمونه استاندارد (DXF)" else "AutoCAD ASCII DXF",
            detectedUnit = unitLabel,
            layers = layers.toList(),
            detectedTokens = textLabels,
            entityCount = entityCount,
            detectedColumnCount = scaledCols.size,
            planWidthM = min(planW, planL).takeIf { it > 0 } ?: max(planW, planL),
            planLengthM = max(planW, planL),
            beamTotalLengthM = (beamLengthM * 100).roundToInt() / 100.0,
            lines = scaledLines,
            columns = scaledCols,
            statusMessage = msg,
            isWarning = false,
        )
    }

    /** Generates a real ASCII DXF sample blueprint so users can test full geometry parsing immediately. */
    fun buildSampleDxf(): CadPlanData {
        // 2x3 bays = 10x15m, 12 columns (C1..C12)
        val sb12 = StringBuilder()
        sb12.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC")
        sb12.appendLine("0\nSECTION\n2\nENTITIES")
        val xs12 = listOf(0.0, 5.0, 10.0) // 2 bays = 10m
        val ys12 = listOf(0.0, 5.0, 10.0, 15.0) // 3 bays = 15m

        fun appendLine(layer: String, x1: Double, y1: Double, x2: Double, y2: Double) {
            sb12.appendLine("0\nLINE\n8\n$layer\n10\n$x1\n20\n$y1\n11\n$x2\n21\n$y2")
        }
        fun appendCol(cx: Double, cy: Double, label: String) {
            val hw = 0.20
            sb12.appendLine(
                "0\nLWPOLYLINE\n8\nS_COLUMN\n70\n1\n" +
                    "10\n${cx - hw}\n20\n${cy - hw}\n" +
                    "10\n${cx + hw}\n20\n${cy - hw}\n" +
                    "10\n${cx + hw}\n20\n${cy + hw}\n" +
                    "10\n${cx - hw}\n20\n${cy + hw}"
            )
            sb12.appendLine("0\nTEXT\n8\nS_TEXT\n1\n$label")
        }

        xs12.forEach { x -> appendLine("GRID_AXIS", x, -0.8, x, 15.8) }
        ys12.forEach { y -> appendLine("GRID_AXIS", -0.8, y, 10.8, y) }
        xs12.forEach { x ->
            appendLine("S_BEAM", x, ys12.first(), x, ys12.last())
            appendLine("S_FOUNDATION", x, ys12.first(), x, ys12.last())
        }
        ys12.forEach { y ->
            appendLine("S_BEAM", xs12.first(), y, xs12.last(), y)
            appendLine("S_FOUNDATION", xs12.first(), y, xs12.last(), y)
        }
        var cIdx = 1
        for (y in ys12) {
            for (x in xs12) {
                appendCol(x, y, "C$cIdx")
                cIdx++
            }
        }
        sb12.appendLine("0\nENDSEC\n0\nEOF")

        val bytes = sb12.toString().toByteArray(Charsets.UTF_8)
        return parseDxfAscii(
            fileName = "Sample_Structure_10x15.dxf",
            fileSize = bytes.size.toLong(),
            bytes = bytes,
            isSample = true,
        )
    }

    /** Generates schematic geometry directly from manual structural params when no DXF is loaded. */
    fun buildSchematicFromParams(params: StructuralParams): Pair<List<CadLine>, List<CadColumnPoint>> {
        val bx = params.baysX.coerceIn(1, 8)
        val by = params.baysY.coerceIn(1, 10)
        val w = params.planWidthM.coerceAtLeast(2.0)
        val l = params.planLengthM.coerceAtLeast(2.0)
        val dx = w / bx
        val dy = l / by
        val cw = (params.columnWidthCm / 100.0).coerceIn(0.25, 1.2)
        val cd = (params.columnDepthCm / 100.0).coerceIn(0.25, 1.2)

        val lines = mutableListOf<CadLine>()
        val cols = mutableListOf<CadColumnPoint>()

        for (i in 0..bx) {
            val x = i * dx
            lines.add(CadLine(x, -0.5, x, l + 0.5, "AXIS", "AXIS"))
            lines.add(CadLine(x, 0.0, x, l, "BEAM", "BEAM"))
            if (params.foundationTypeEnum().name != "MAT") {
                lines.add(CadLine(x, 0.0, x, l, "FOUND", "FOUNDATION"))
            }
        }
        for (j in 0..by) {
            val y = j * dy
            lines.add(CadLine(-0.5, y, w + 0.5, y, "AXIS", "AXIS"))
            lines.add(CadLine(0.0, y, w, y, "BEAM", "BEAM"))
            if (params.foundationTypeEnum().name != "MAT") {
                lines.add(CadLine(0.0, y, w, y, "FOUND", "FOUNDATION"))
            }
        }

        // Mat perimeter
        if (params.foundationTypeEnum().name == "MAT") {
            val pad = 0.5
            lines.add(CadLine(-pad, -pad, w + pad, -pad, "FOUND", "FOUNDATION"))
            lines.add(CadLine(w + pad, -pad, w + pad, l + pad, "FOUND", "FOUNDATION"))
            lines.add(CadLine(w + pad, l + pad, -pad, l + pad, "FOUND", "FOUNDATION"))
            lines.add(CadLine(-pad, l + pad, -pad, -pad, "FOUND", "FOUNDATION"))
        }

        var idx = 1
        for (j in 0..by) {
            for (i in 0..bx) {
                cols.add(CadColumnPoint(i * dx, j * dy, cw, cd, "COLUMN", "C$idx"))
                idx++
            }
        }
        return lines to cols
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    @Suppress("unused")
    fun safeByteStream(bytes: ByteArray): InputStream = ByteArrayInputStream(bytes)

    @Suppress("unused")
    fun normalizeAngleDeg(dx: Double, dy: Double): Double = abs(Math.toDegrees(kotlin.math.atan2(dy, dx)))
}
