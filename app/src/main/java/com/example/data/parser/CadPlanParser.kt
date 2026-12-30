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
 * and DXF (smart ASCII entity geometry: LINE, LWPOLYLINE, POLYLINE/VERTEX, CIRCLE, INSERT, TEXT, MTEXT)
 * with intelligent unit detection, layer filtering, column deduplication, Shoelace polygon area,
 * outlier rejection, and bay grid clustering.
 */
object CadPlanParser {

    private data class Point2D(val x: Double, val y: Double)

    private data class ClosedPolygon(
        val points: List<Point2D>,
        val layer: String,
        val kind: String,
        val rawArea: Double,
        val minX: Double,
        val maxX: Double,
        val minY: Double,
        val maxY: Double,
    )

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

    private val IGNORED_LAYER_KEYWORDS = listOf(
        "DIM", "DIMENSION", "TITLE", "BORDER", "SHEET", "CART", "LEGEND", "NOTE",
        "TABLE", "ANNO", "TEXT", "TXT", "DEFPOINTS", "VIEWPORT", "NORTH", "HATCH",
        "LEADER", "STAMP", "LOGO", "SIGN", "PLOT", "TAG", "LABEL", "SYMBOL",
        "کادر", "ابعاد", "اندازه", "جدول", "متن", "راهنما", "عنوان", "هاشور", "مقیاس", "توضیح",
    )
    private val BOUNDARY_LAYER_KEYWORDS = listOf(
        "SLAB", "BOUNDARY", "PERIMETER", "OUTLINE", "FLOOR", "AREA", "ROOF",
        "FOOTPRINT", "EXTERIOR", "EXTERNAL", "PLOTLINE", "SITE",
        "سقف", "دال", "زیربنا", "مساحت", "محیط", "مرز", "محدوده", "بنا",
    )
    private val COLUMN_LAYER_KEYWORDS = listOf(
        "COL", "STUN", "SOTOON", "COLUMN", "PILAR", "PIER", "ستون", "S_C", "C-", "C_",
    )
    private val BEAM_LAYER_KEYWORDS = listOf(
        "BEAM", "TIR", "TIE", "GIRDER", "تیر", "S_B", "B-", "B_", "STR_FRAME",
    )
    private val FOUND_LAYER_KEYWORDS = listOf(
        "FOUND", "FOOT", "STRIP", "MAT", "SHENAJ", "شناژ", "فونداسیون", "پی",
    )
    private val WALL_LAYER_KEYWORDS = listOf(
        "WALL", "DIVAR", "MASONRY", "ARCH", "دیوار", "معماری",
    )
    private val AXIS_LAYER_KEYWORDS = listOf(
        "AXIS", "GRID", "AXE", "آکس", "اکس", "محور",
    )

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

    private fun classifyLayer(layer: String): String {
        val upper = layer.uppercase(Locale.ROOT)
        // Check ignored annotations/title blocks first (including bare FRAME unless explicitly structural)
        val isExplicitStructural = upper.contains("STR") || upper.startsWith("S_") || upper.startsWith("S-")
        if (IGNORED_LAYER_KEYWORDS.any { upper.contains(it) }) return "IGNORED"
        if (upper.contains("FRAME") && !isExplicitStructural) return "IGNORED"

        return when {
            COLUMN_LAYER_KEYWORDS.any { upper.contains(it) } -> "COLUMN"
            BOUNDARY_LAYER_KEYWORDS.any { upper.contains(it) } -> "BOUNDARY"
            BEAM_LAYER_KEYWORDS.any { upper.contains(it) } -> "BEAM"
            FOUND_LAYER_KEYWORDS.any { upper.contains(it) } -> "FOUNDATION"
            AXIS_LAYER_KEYWORDS.any { upper.contains(it) } -> "AXIS"
            WALL_LAYER_KEYWORDS.any { upper.contains(it) } -> "WALL"
            else -> "LINE"
        }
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

        // 1. Read INSUNITS from HEADER section (0 = unitless/unset)
        var insUnits = 0
        var inHeader = false
        var waitingInsUnits = false
        for ((code, value) in pairs) {
            if (code == 2 && value == "HEADER") inHeader = true
            else if (code == 0 && value == "ENDSEC" && inHeader) break
            if (inHeader) {
                if (code == 9 && value == "\$INSUNITS") waitingInsUnits = true
                else if (waitingInsUnits && code == 70) {
                    insUnits = value.toIntOrNull() ?: 0
                    waitingInsUnits = false
                }
            }
        }

        // 2. Parse ENTITIES section (supports LINE, LWPOLYLINE, POLYLINE/VERTEX/SEQEND, CIRCLE, INSERT, TEXT/MTEXT)
        val allLines = mutableListOf<CadLine>()
        val rawColumns = mutableListOf<CadColumnPoint>()
        val rawColumnDims = mutableListOf<Double>()
        val closedPolygons = mutableListOf<ClosedPolygon>()
        val layers = LinkedHashSet<String>()
        val textLabels = mutableListOf<String>()
        var entityCount = 0

        var inEntities = false
        var i = 0

        fun recordPolyline(pts: List<Point2D>, isClosedFlag: Boolean, layer: String, kind: String) {
            if (pts.size < 2) return
            // Detect geometric closure even if DXF flag 70 omitted
            val tol = 1e-2
            val isGeomClosed = pts.size >= 4 && hypot(pts.first().x - pts.last().x, pts.first().y - pts.last().y) <= tol
            val isClosed = isClosedFlag || isGeomClosed
            val cleanPts = if (isGeomClosed) pts.dropLast(1) else pts
            if (cleanPts.size < 2) return

            if (kind != "IGNORED") {
                for (k in 0 until cleanPts.size - 1) {
                    allLines.add(CadLine(cleanPts[k].x, cleanPts[k].y, cleanPts[k + 1].x, cleanPts[k + 1].y, layer, kind))
                }
                if (isClosed && cleanPts.size >= 3) {
                    allLines.add(CadLine(cleanPts.last().x, cleanPts.last().y, cleanPts.first().x, cleanPts.first().y, layer, kind))
                }
            }

            if (isClosed && cleanPts.size >= 3 && kind != "IGNORED") {
                val minX = cleanPts.minOf { it.x }
                val maxX = cleanPts.maxOf { it.x }
                val minY = cleanPts.minOf { it.y }
                val maxY = cleanPts.maxOf { it.y }
                val area = polygonArea(cleanPts)
                if (kind == "COLUMN") {
                    val w = max(0.0, maxX - minX)
                    val h = max(0.0, maxY - minY)
                    if (w > 0.0 && h > 0.0) {
                        rawColumnDims.add(max(w, h))
                        rawColumns.add(
                            CadColumnPoint(
                                x = (minX + maxX) / 2.0,
                                y = (minY + maxY) / 2.0,
                                widthM = w,
                                depthM = h,
                                layer = layer,
                            )
                        )
                    }
                } else {
                    closedPolygons.add(ClosedPolygon(cleanPts, layer, kind, area, minX, maxX, minY, maxY))
                }
            }
        }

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
                val lineKind = classifyLayer(layer)

                when (entityType) {
                    "LINE" -> {
                        if (lineKind == "IGNORED") continue
                        val x1 = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val y1 = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val x2 = entityPairs.firstOrNull { it.first == 11 }?.second?.toDoubleOrNull() ?: continue
                        val y2 = entityPairs.firstOrNull { it.first == 21 }?.second?.toDoubleOrNull() ?: continue
                        allLines.add(CadLine(x1, y1, x2, y2, layer, lineKind))
                    }
                    "LWPOLYLINE" -> {
                        val pts = mutableListOf<Point2D>()
                        var pendingX: Double? = null
                        var isClosed = false
                        for ((ec, ev) in entityPairs) {
                            when (ec) {
                                10 -> pendingX = ev.toDoubleOrNull()
                                20 -> {
                                    val yVal = ev.toDoubleOrNull()
                                    val xVal = pendingX
                                    if (xVal != null && yVal != null) {
                                        pts.add(Point2D(xVal, yVal))
                                        pendingX = null
                                    }
                                }
                                70 -> if ((ev.toIntOrNull() ?: 0) and 1 == 1) isClosed = true
                            }
                        }
                        recordPolyline(pts, isClosed, layer, lineKind)
                    }
                    "POLYLINE" -> {
                        // Classic R12/ETABS/SAFE POLYLINE followed by VERTEX ... SEQEND
                        val isClosed = ((entityPairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
                        val pts = mutableListOf<Point2D>()
                        while (i < pairs.size) {
                            if (pairs[i].first == 0) {
                                val subType = pairs[i].second.uppercase(Locale.ROOT)
                                val subPairs = mutableListOf<Pair<Int, String>>()
                                var k = i + 1
                                while (k < pairs.size && pairs[k].first != 0) {
                                    subPairs.add(pairs[k])
                                    k++
                                }
                                i = k
                                if (subType == "VERTEX") {
                                    val vx = subPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull()
                                    val vy = subPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull()
                                    if (vx != null && vy != null) pts.add(Point2D(vx, vy))
                                } else if (subType == "SEQEND") {
                                    break
                                } else {
                                    // Unexpected end of polyline; step back so outer loop handles it
                                    i -= (subPairs.size + 1)
                                    break
                                }
                            } else {
                                i++
                            }
                        }
                        recordPolyline(pts, isClosed, layer, lineKind)
                    }
                    "CIRCLE" -> {
                        val cx = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val cy = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val r = entityPairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull() ?: continue
                        if (lineKind == "COLUMN" && r > 0.0) {
                            rawColumnDims.add(r * 2.0)
                            rawColumns.add(CadColumnPoint(cx, cy, r * 2, r * 2, layer))
                        }
                    }
                    "INSERT" -> {
                        val x = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val y = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val blockName = entityPairs.firstOrNull { it.first == 2 }?.second.orEmpty().uppercase(Locale.ROOT)
                        if (lineKind == "COLUMN" || COLUMN_LAYER_KEYWORDS.any { blockName.contains(it) }) {
                            rawColumns.add(CadColumnPoint(x, y, 0.0, 0.0, layer, blockName))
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

        // 3. Smart Multi-Signal Unit Detection (prevents 11m in cm = 1100 being treated as mm!)
        val structuralLines = allLines.filter { it.kind != "AXIS" && it.kind != "IGNORED" }
        val referenceLines = structuralLines.ifEmpty { allLines }
        val segLengths = referenceLines
            .map { hypot(it.x2 - it.x1, it.y2 - it.y1) }
            .filter { it > 0.001 }
        val medianColRaw = median(rawColumnDims)
        val medianSegRaw = median(segLengths)

        val rawSpan = computeTrimmedSpan(referenceLines, rawColumns)
        val (scaleToMeters, unitLabel) = detectUnitSmart(
            insUnits = insUnits,
            medianColRaw = medianColRaw,
            medianSegRaw = medianSegRaw,
            rawSpan = rawSpan,
        )

        // 4. Scale geometry to meters
        val scaledLines = allLines.map {
            it.copy(
                x1 = it.x1 * scaleToMeters,
                y1 = it.y1 * scaleToMeters,
                x2 = it.x2 * scaleToMeters,
                y2 = it.y2 * scaleToMeters,
            )
        }
        val scaledRawCols = rawColumns.map {
            val w = if (it.widthM > 0.0) (it.widthM * scaleToMeters).coerceIn(0.20, 1.80) else 0.40
            val d = if (it.depthM > 0.0) (it.depthM * scaleToMeters).coerceIn(0.20, 1.80) else 0.40
            it.copy(x = it.x * scaleToMeters, y = it.y * scaleToMeters, widthM = w, depthM = d)
        }

        // 5. Deduplicate overlapping columns (e.g., polyline + insert at same center)
        val columns = deduplicateColumns(scaledRawCols, toleranceM = 0.35)

        // 6. Scale closed polygons and determine building footprint & TRUE area
        val scaledPolygons = closedPolygons.map { poly ->
            ClosedPolygon(
                points = poly.points.map { Point2D(it.x * scaleToMeters, it.y * scaleToMeters) },
                layer = poly.layer,
                kind = poly.kind,
                rawArea = poly.rawArea * scaleToMeters * scaleToMeters,
                minX = poly.minX * scaleToMeters,
                maxX = poly.maxX * scaleToMeters,
                minY = poly.minY * scaleToMeters,
                maxY = poly.maxY * scaleToMeters,
            )
        }

        val colEnvelope = if (columns.size >= 2) {
            val cMinX = columns.minOf { it.x }
            val cMaxX = columns.maxOf { it.x }
            val cMinY = columns.minOf { it.y }
            val cMaxY = columns.maxOf { it.y }
            val w = cMaxX - cMinX
            val h = cMaxY - cMinY
            if (w >= 2.0 && h >= 2.0) Triple(w, h, w * h) else null
        } else null

        val boundaryCandidate = scaledPolygons
            .filter { it.kind == "BOUNDARY" && it.rawArea in 10.0..50_000.0 }
            .filter { poly ->
                // Guard against giant sheet borders accidentally placed on a slab/boundary layer
                colEnvelope == null || poly.rawArea <= colEnvelope.third * 2.5
            }
            .maxByOrNull { it.rawArea }

        val structuralPolyCandidate = scaledPolygons
            .filter { (it.kind == "SLAB" || it.kind == "FOUNDATION" || it.kind == "BEAM" || it.kind == "WALL") && it.rawArea in 10.0..50_000.0 }
            .filter { poly ->
                colEnvelope == null || poly.rawArea <= colEnvelope.third * 2.2
            }
            .maxByOrNull { it.rawArea }

        val finalWidthRaw: Double
        val finalLengthRaw: Double
        val finalAreaM2: Double
        val areaSourceNote: String
        var isWarning = false

        when {
            boundaryCandidate != null -> {
                val bw = boundaryCandidate.maxX - boundaryCandidate.minX
                val bh = boundaryCandidate.maxY - boundaryCandidate.minY
                finalWidthRaw = bw
                finalLengthRaw = bh
                finalAreaM2 = boundaryCandidate.rawArea
                areaSourceNote = "پلی‌لاین بسته لایه ${boundaryCandidate.layer} (مساحت دقیق چندضلعی)"
            }
            colEnvelope != null -> {
                finalWidthRaw = colEnvelope.first
                finalLengthRaw = colEnvelope.second
                finalAreaM2 = colEnvelope.third
                areaSourceNote = "محدوده آکس ستون‌ها (${columns.size} ستون، بدون خطاهای کادر و آکس)"
            }
            structuralPolyCandidate != null -> {
                val pw = structuralPolyCandidate.maxX - structuralPolyCandidate.minX
                val ph = structuralPolyCandidate.maxY - structuralPolyCandidate.minY
                finalWidthRaw = pw
                finalLengthRaw = ph
                finalAreaM2 = structuralPolyCandidate.rawArea
                areaSourceNote = "پلی‌لاین بسته لایه ${structuralPolyCandidate.layer}"
            }
            else -> {
                val filtered = scaledLines.filter { it.kind in setOf("BEAM", "FOUNDATION", "WALL", "LINE") }
                val fallback = computeTrimmedBbox(filtered.ifEmpty { scaledLines })
                finalWidthRaw = fallback.first
                finalLengthRaw = fallback.second
                finalAreaM2 = fallback.first * fallback.second
                areaSourceNote = "محدوده خطوط سازه‌ای (با حذف کادر، ابعاد و نقاط پرت)"
                if (finalAreaM2 > 2000.0 || finalAreaM2 < 10.0) {
                    isWarning = true
                }
            }
        }

        // 7. Cluster columns along X & Y to detect bay counts automatically
        val xClusters = clusterCoords(columns.map { it.x }, toleranceM = 0.45)
        val yClusters = clusterCoords(columns.map { it.y }, toleranceM = 0.45)
        val rawBaysX = if (xClusters.size >= 2) xClusters.size - 1 else 0
        val rawBaysY = if (yClusters.size >= 2) yClusters.size - 1 else 0
        val swapped = finalWidthRaw > finalLengthRaw && finalLengthRaw > 0.0
        val planW = round2(min(finalWidthRaw, finalLengthRaw).takeIf { it > 0.0 } ?: max(finalWidthRaw, finalLengthRaw))
        val planL = round2(max(finalWidthRaw, finalLengthRaw))
        val detectedBaysX = if (swapped) rawBaysY else rawBaysX
        val detectedBaysY = if (swapped) rawBaysX else rawBaysY

        // 8. Deduplicate beam segments when summing beam total length
        val beamLengthM = deduplicatedLength(scaledLines.filter { it.kind == "BEAM" })

        val previewLines = filterPreviewLines(scaledLines, columns)
        val roundedArea = round2(finalAreaM2)

        val msg = if (isSample) {
            "پلان نمونه DXF (۱ طبقه، دهانه ۲×۳ به ابعاد ۱۰×۱۵ متر، زیربنای ۱۵۰ m² با ۱۲ ستون) جهت تست محاسبات بارگذاری شد."
        } else {
            buildString {
                append("فایل DXF با $entityCount موجودیت، ${columns.size} ستون و مساحت برآوردی ${String.format(Locale.US, "%.1f", roundedArea)} m² تحلیل شد.")
                if (areaSourceNote.isNotBlank()) append(" روش محاسبه: $areaSourceNote.")
                if (isWarning) append(" لطفاً ابعاد و مساحت را بررسی و در صورت نیاز اصلاح کنید.")
            }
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
            detectedColumnCount = columns.size,
            planWidthM = planW,
            planLengthM = planL,
            detectedAreaM2 = roundedArea,
            detectedBaysX = detectedBaysX,
            detectedBaysY = detectedBaysY,
            areaSourceNote = areaSourceNote,
            beamTotalLengthM = round2(beamLengthM),
            lines = previewLines,
            columns = columns,
            statusMessage = msg,
            isWarning = isWarning,
        )
    }

    private fun detectUnitSmart(
        insUnits: Int,
        medianColRaw: Double?,
        medianSegRaw: Double?,
        rawSpan: Double,
    ): Pair<Double, String> {
        val inferred: Pair<Double, String>? = when {
            medianColRaw != null && medianColRaw in 0.15..2.0 -> 1.0 to "متر (تشخیص هوشمند از ابعاد ستون)"
            medianColRaw != null && medianColRaw in 15.0..200.0 -> 0.01 to "سانتی‌متر (تشخیص هوشمند از ابعاد ستون)"
            medianColRaw != null && medianColRaw in 150.0..2000.0 -> 0.001 to "میلی‌متر (تشخیص هوشمند از ابعاد ستون)"
            medianSegRaw != null && medianSegRaw in 1.5..18.0 -> 1.0 to "متر (تشخیص هوشمند از طول دهانه‌ها)"
            medianSegRaw != null && medianSegRaw in 150.0..1800.0 -> 0.01 to "سانتی‌متر (تشخیص هوشمند از طول دهانه‌ها)"
            medianSegRaw != null && medianSegRaw in 1500.0..18000.0 -> 0.001 to "میلی‌متر (تشخیص هوشمند از طول دهانه‌ها)"
            else -> null
        }

        val headerScale: Pair<Double, String>? = when (insUnits) {
            4 -> 0.001 to "میلی‌متر (هدر DXF)"
            5 -> 0.01 to "سانتی‌متر (هدر DXF)"
            6 -> 1.0 to "متر (هدر DXF)"
            1 -> 0.0254 to "اینچ (هدر DXF)"
            2 -> 0.3048 to "فوت (هدر DXF)"
            else -> null
        }

        if (headerScale != null) {
            val scaledSpan = rawSpan * headerScale.first
            // Trust DXF header if resulting plan span is physically reasonable (2m..250m)
            if (scaledSpan in 2.0..250.0 || inferred == null) {
                return headerScale
            }
            // Otherwise header unit likely contradicts actual drawing coordinates
            return inferred.first to "${inferred.second} — اصلاح هدر"
        }

        if (inferred != null) return inferred

        return when {
            rawSpan > 2500.0 -> 0.001 to "میلی‌متر (تشخیص خودکار)"
            rawSpan > 90.0 -> 0.01 to "سانتی‌متر (تشخیص خودکار)"
            else -> 1.0 to "متر (تشخیص خودکار)"
        }
    }

    private fun polygonArea(pts: List<Point2D>): Double {
        if (pts.size < 3) return 0.0
        var sum = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += (a.x * b.y) - (b.x * a.y)
        }
        return abs(sum) / 2.0
    }

    private fun deduplicateColumns(cols: List<CadColumnPoint>, toleranceM: Double): List<CadColumnPoint> {
        val result = mutableListOf<CadColumnPoint>()
        for (c in cols) {
            val dup = result.any { hypot(it.x - c.x, it.y - c.y) <= toleranceM }
            if (!dup) result.add(c)
        }
        return result
    }

    private fun clusterCoords(coords: List<Double>, toleranceM: Double): List<Double> {
        if (coords.isEmpty()) return emptyList()
        val sorted = coords.sorted()
        val clusters = mutableListOf(sorted.first())
        for (v in sorted.drop(1)) {
            if (v - clusters.last() > toleranceM) {
                clusters.add(v)
            }
        }
        return clusters
    }

    private fun deduplicatedLength(lines: List<CadLine>): Double {
        val seen = mutableListOf<CadLine>()
        var sum = 0.0
        for (l in lines) {
            val len = hypot(l.x2 - l.x1, l.y2 - l.y1)
            if (len < 0.25) continue
            val isDup = seen.any { s ->
                (hypot(s.x1 - l.x1, s.y1 - l.y1) < 0.15 && hypot(s.x2 - l.x2, s.y2 - l.y2) < 0.15) ||
                    (hypot(s.x1 - l.x2, s.y1 - l.y2) < 0.15 && hypot(s.x2 - l.x1, s.y2 - l.y1) < 0.15)
            }
            if (!isDup) {
                seen.add(l)
                sum += len
            }
        }
        return sum
    }

    private fun computeTrimmedSpan(lines: List<CadLine>, cols: List<CadColumnPoint>): Double {
        val (w, h) = computeTrimmedBboxRaw(lines, cols)
        return max(w, h)
    }

    private fun computeTrimmedBbox(lines: List<CadLine>): Pair<Double, Double> {
        return computeTrimmedBboxRaw(lines, emptyList())
    }

    private fun computeTrimmedBboxRaw(lines: List<CadLine>, cols: List<CadColumnPoint>): Pair<Double, Double> {
        val xs = ArrayList<Double>(lines.size * 2 + cols.size)
        val ys = ArrayList<Double>(lines.size * 2 + cols.size)
        lines.forEach { xs.add(it.x1); xs.add(it.x2); ys.add(it.y1); ys.add(it.y2) }
        cols.forEach { xs.add(it.x); ys.add(it.y) }
        if (xs.isEmpty() || ys.isEmpty()) return 0.0 to 0.0
        xs.sort()
        ys.sort()
        // Trim extreme 2% tails when there are enough coordinates to avoid stray far-away entities
        val trim = if (xs.size >= 24) (xs.size * 0.02).toInt() else 0
        val minX = xs[trim]
        val maxX = xs[xs.size - 1 - trim]
        val minY = ys[trim]
        val maxY = ys[ys.size - 1 - trim]
        return max(0.0, maxX - minX) to max(0.0, maxY - minY)
    }

    private fun filterPreviewLines(lines: List<CadLine>, cols: List<CadColumnPoint>): List<CadLine> {
        if (cols.size < 2) return lines
        val pad = 4.0
        val minX = cols.minOf { it.x } - pad
        val maxX = cols.maxOf { it.x } + pad
        val minY = cols.minOf { it.y } - pad
        val maxY = cols.maxOf { it.y } + pad
        return lines.filter { l ->
            l.x1 in minX..maxX && l.y1 in minY..maxY && l.x2 in minX..maxX && l.y2 in minY..maxY
        }.ifEmpty { lines }
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    /** Generates a real ASCII DXF sample blueprint so users can test full geometry parsing immediately. */
    fun buildSampleDxf(): CadPlanData {
        // 2x3 bays = 10x15m (150 m²), 12 columns (C1..C12)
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

        // Overhanging axis lines (-0.8 .. 15.8) — smart parser ignores them for area!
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
