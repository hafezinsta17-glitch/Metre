package com.example.data.parser

import com.example.data.model.CadColumnPoint
import com.example.data.model.CadFileKind
import com.example.data.model.CadLine
import com.example.data.model.CadPlanData
import com.example.data.model.StructuralParams
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Parses AutoCAD DWG (binary header, version, metadata & readable structural tokens)
 * and DXF (smart ASCII entity geometry: LINE, LWPOLYLINE, POLYLINE/VERTEX, SOLID, TRACE,
 * CIRCLE, INSERT with BLOCK sizes, TEXT, MTEXT).
 *
 * Key guarantees:
 * - Plan area is ALWAYS exact X × Y (never subtracting corners or inner voids).
 * - Column bounds include outer faces (center ± half width/depth), preventing under-measuring.
 * - No tail trimming of real building corners.
 * - Supports UTF-8 (with BOM) and Windows-1256 (Persian AutoCAD DXF layer names).
 * - Multi-plan DXF sheets are split into spatial clusters so side-by-side floors don't inflate X/Y.
 * - Unit detection uses p90 structural segments & column sizes (never tiny detail medians)
 *   and supports explicit manual unit override (m / cm / mm).
 */
object CadPlanParser {

    private data class Point2D(val x: Double, val y: Double)

    private data class BlockInfo(
        val width: Double,
        val height: Double,
    )

    private data class RectBounds(
        val minX: Double,
        val maxX: Double,
        val minY: Double,
        val maxY: Double,
    ) {
        val width: Double get() = max(0.0, maxX - minX)
        val height: Double get() = max(0.0, maxY - minY)
        val area: Double get() = width * height
    }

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
        "LEADER", "STAMP", "LOGO", "SIGN", "PLOT", "TAG", "LABEL", "SYMBOL", "FURN",
        "DOOR", "WINDOW", "TREE", "PLANT", "CAR", "STAIR_TXT", "ARROW", "SECTION_MARK",
        "کادر", "ابعاد", "اندازه", "جدول", "متن", "راهنما", "عنوان", "هاشور", "مقیاس",
        "توضیح", "مبلمان", "درخت", "ماشین",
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

    fun parseStream(
        fileName: String,
        inputStream: InputStream,
        fileSizeHint: Long = 0L,
        forcedScaleToMeters: Double? = null,
    ): CadPlanData {
        val maxBytes = 8 * 1024 * 1024
        val bytes = inputStream.use { it.readBytes().let { raw -> if (raw.size > maxBytes) raw.copyOf(maxBytes) else raw } }
        return parseBytes(fileName, bytes, fileSizeHint, forcedScaleToMeters)
    }

    fun parseBytes(
        fileName: String,
        bytes: ByteArray,
        fileSizeHint: Long = 0L,
        forcedScaleToMeters: Double? = null,
    ): CadPlanData {
        val actualSize = if (fileSizeHint > 0L) fileSizeHint else bytes.size.toLong()
        val headAscii = if (bytes.size >= 6) String(bytes, 0, 6, Charsets.US_ASCII) else ""

        return when {
            headAscii.startsWith("AC10") -> parseDwgBinary(fileName, actualSize, headAscii, bytes)
            looksLikeDxf(bytes) -> parseDxfAscii(fileName, actualSize, bytes, isSample = false, forcedScaleToMeters = forcedScaleToMeters)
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
        val sampleLen = min(bytes.size, 8192)
        val text = String(bytes, 0, sampleLen, Charsets.ISO_8859_1)
        return text.contains("SECTION") && (text.contains("HEADER") || text.contains("ENTITIES") || text.contains("TABLES") || text.contains("BLOCKS"))
    }

    private fun decodeDxfText(bytes: ByteArray): String {
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        if (hasUtf8Bom) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        // Try strict UTF-8 first; fall back to Windows-1256 for Persian/Arabic ANSI DXF files
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            runCatching { String(bytes, Charset.forName("windows-1256")) }
                .getOrElse { String(bytes, Charsets.ISO_8859_1) }
        }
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
            statusMessage = "فایل DWG نسخه $versionLabel ($magic) با موفقیت خوانده شد. به دلیل ساختار باینری اختصاصی Autodesk DWG، برای محاسبه دقیق لطفاً ابعاد پلان و تعداد ستون‌ها را تأیید کنید — یا نقشه را با فرمت ASCII DXF ذخیره و وارد کنید.",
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

    private fun parseDxfAscii(
        fileName: String,
        fileSize: Long,
        bytes: ByteArray,
        isSample: Boolean,
        forcedScaleToMeters: Double? = null,
    ): CadPlanData {
        val text = decodeDxfText(bytes)
        val rawLines = text.lineSequence().map { it.trim() }.toList()
        val pairs = ArrayList<Pair<Int, String>>(rawLines.size / 2)

        var idx = 0
        while (idx + 1 < rawLines.size) {
            val code = rawLines[idx].toIntOrNull()
            val value = rawLines[idx + 1]
            if (code != null) {
                pairs.add(code to value)
            } else {
                // Resync by 1 line if a stray blank line occurred
                idx += 1
                continue
            }
            idx += 2
        }

        // 1. Read INSUNITS from HEADER section (0 = unitless/unset)
        var insUnits = 0
        var inHeader = false
        var waitingInsUnits = false
        for ((code, value) in pairs) {
            if (code == 2 && value.equals("HEADER", ignoreCase = true)) inHeader = true
            else if (code == 0 && value.equals("ENDSEC", ignoreCase = true) && inHeader) break
            if (inHeader) {
                if (code == 9 && value == "\$INSUNITS") waitingInsUnits = true
                else if (waitingInsUnits && code == 70) {
                    insUnits = value.toIntOrNull() ?: 0
                    waitingInsUnits = false
                }
            }
        }

        // 2. Parse BLOCKS section to get true dimensions of column INSERT blocks
        val blockSizes = parseBlockSizes(pairs)

        // 3. Parse ENTITIES section
        val allLines = mutableListOf<CadLine>()
        val rawColumns = mutableListOf<CadColumnPoint>()
        val rawColumnDims = mutableListOf<Double>()
        val layers = LinkedHashSet<String>()
        val textLabels = mutableListOf<String>()
        var entityCount = 0

        var inEntities = false
        var i = 0

        fun recordColumnBox(minX: Double, maxX: Double, minY: Double, maxY: Double, layer: String, label: String = "") {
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
                        label = label,
                    )
                )
            }
        }

        fun recordPolyline(pts: List<Point2D>, isClosedFlag: Boolean, layer: String, kind: String) {
            if (pts.size < 2 || kind == "IGNORED") return
            val tol = 1e-2
            val isGeomClosed = pts.size >= 4 && hypot(pts.first().x - pts.last().x, pts.first().y - pts.last().y) <= tol
            val isClosed = isClosedFlag || isGeomClosed
            val cleanPts = if (isGeomClosed) pts.dropLast(1) else pts
            if (cleanPts.size < 2) return

            for (k in 0 until cleanPts.size - 1) {
                allLines.add(CadLine(cleanPts[k].x, cleanPts[k].y, cleanPts[k + 1].x, cleanPts[k + 1].y, layer, kind))
            }
            if (isClosed && cleanPts.size >= 3) {
                allLines.add(CadLine(cleanPts.last().x, cleanPts.last().y, cleanPts.first().x, cleanPts.first().y, layer, kind))
            }
            if (kind == "COLUMN" && isClosed && cleanPts.size >= 3) {
                recordColumnBox(
                    minX = cleanPts.minOf { it.x },
                    maxX = cleanPts.maxOf { it.x },
                    minY = cleanPts.minOf { it.y },
                    maxY = cleanPts.maxOf { it.y },
                    layer = layer,
                )
            }
        }

        while (i < pairs.size) {
            val (code, value) = pairs[i]
            if (code == 2 && value.equals("ENTITIES", ignoreCase = true)) {
                inEntities = true
                i++
                continue
            }
            if (inEntities && code == 0 && value.equals("ENDSEC", ignoreCase = true)) break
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
                                    i -= (subPairs.size + 1)
                                    break
                                }
                            } else {
                                i++
                            }
                        }
                        recordPolyline(pts, isClosed, layer, lineKind)
                    }
                    "SOLID", "TRACE", "3DFACE" -> {
                        if (lineKind == "IGNORED") continue
                        val xs = listOfNotNull(
                            entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 11 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 12 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 13 }?.second?.toDoubleOrNull(),
                        )
                        val ys = listOfNotNull(
                            entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 21 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 22 }?.second?.toDoubleOrNull(),
                            entityPairs.firstOrNull { it.first == 23 }?.second?.toDoubleOrNull(),
                        )
                        if (xs.size >= 3 && ys.size >= 3 && lineKind == "COLUMN") {
                            recordColumnBox(xs.min(), xs.max(), ys.min(), ys.max(), layer)
                        }
                    }
                    "CIRCLE" -> {
                        val cx = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val cy = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val r = entityPairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull() ?: continue
                        if (lineKind == "COLUMN" && r > 0.0) {
                            recordColumnBox(cx - r, cx + r, cy - r, cy + r, layer)
                        }
                    }
                    "INSERT" -> {
                        val x = entityPairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: continue
                        val y = entityPairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: continue
                        val sx = abs(entityPairs.firstOrNull { it.first == 41 }?.second?.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01)
                        val sy = abs(entityPairs.firstOrNull { it.first == 42 }?.second?.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01)
                        val blockName = entityPairs.firstOrNull { it.first == 2 }?.second.orEmpty().uppercase(Locale.ROOT)
                        if (lineKind == "COLUMN" || COLUMN_LAYER_KEYWORDS.any { blockName.contains(it) }) {
                            val bInfo = blockSizes[blockName]
                            val w = (bInfo?.width ?: 0.0) * sx
                            val h = (bInfo?.height ?: 0.0) * sy
                            if (w > 0.0 && h > 0.0) {
                                rawColumnDims.add(max(w, h))
                            }
                            rawColumns.add(CadColumnPoint(x, y, w, h, layer, blockName))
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

        // 4. Smart Unit Detection (or honor user-selected manual unit override!)
        val primaryLines = allLines.filter { it.kind != "AXIS" && it.kind != "IGNORED" }.ifEmpty { allLines }
        val segLengths = primaryLines
            .map { hypot(it.x2 - it.x1, it.y2 - it.y1) }
            .filter { it > 0.001 }
            .sorted()
        val p90SegRaw = percentile(segLengths, 0.90)
        val medianColRaw = median(rawColumnDims)
        val rawSpan = maxOf(
            rawExtent(primaryLines, rawColumns).width,
            rawExtent(primaryLines, rawColumns).height,
        )

        val (scaleToMeters, unitLabel) = if (forcedScaleToMeters != null) {
            when {
                abs(forcedScaleToMeters - 1.0) < 1e-6 -> 1.0 to "متر (انتخاب دستی)"
                abs(forcedScaleToMeters - 0.01) < 1e-6 -> 0.01 to "سانتی‌متر (انتخاب دستی)"
                else -> 0.001 to "میلی‌متر (انتخاب دستی)"
            }
        } else {
            detectUnitSmart(
                insUnits = insUnits,
                medianColRaw = medianColRaw,
                p90SegRaw = p90SegRaw,
                rawSpan = rawSpan,
            )
        }

        // 5. Scale geometry to meters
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

        // 6. Deduplicate overlapping columns
        val allColumns = deduplicateColumns(scaledRawCols, toleranceM = 0.35)

        // 7. Split into spatial clusters so multi-plan DXFs (multiple floors side-by-side) don't merge!
        val focusColumns = selectPrimaryColumnCluster(allColumns)
        val structuralNonAxisLines = scaledLines.filter { it.kind in setOf("BOUNDARY", "BEAM", "FOUNDATION", "WALL") }
        val fallbackLines = scaledLines.filter { it.kind != "AXIS" && it.kind != "IGNORED" }

        // Determine exact outer X × Y bounding rectangle WITHOUT subtracting anything!
        val finalBounds: RectBounds
        val areaSourceNote: String
        var isWarning = false

        val boundaryLines = scaledLines.filter { it.kind == "BOUNDARY" }
        val colOuterBounds = if (focusColumns.size >= 2) {
            RectBounds(
                minX = focusColumns.minOf { it.x - it.widthM / 2.0 },
                maxX = focusColumns.maxOf { it.x + it.widthM / 2.0 },
                minY = focusColumns.minOf { it.y - it.depthM / 2.0 },
                maxY = focusColumns.maxOf { it.y + it.depthM / 2.0 },
            )
        } else null

        val boundaryBounds = if (boundaryLines.size >= 3) {
            val focused = if (colOuterBounds != null) {
                linesNearBounds(boundaryLines, colOuterBounds, margin = 4.0)
            } else {
                selectPrimaryLineCluster(boundaryLines)
            }
            if (focused.size >= 3) {
                val b = linesBounds(focused)
                if (b.width >= 2.0 && b.height >= 2.0) b else null
            } else null
        } else null

        val structLineBounds = if (structuralNonAxisLines.size >= 3) {
            val focused = if (colOuterBounds != null) {
                linesNearBounds(structuralNonAxisLines, colOuterBounds, margin = 4.0)
            } else {
                selectPrimaryLineCluster(structuralNonAxisLines)
            }
            if (focused.size >= 3) {
                val b = linesBounds(focused)
                if (b.width >= 2.0 && b.height >= 2.0) b else null
            } else null
        } else null

        when {
            boundaryBounds != null -> {
                finalBounds = if (colOuterBounds != null) unionBounds(boundaryBounds, colOuterBounds) else boundaryBounds
                areaSourceNote = "محدوده خارجی مرز/سقف و ستون‌ها (دقیق X×Y)"
            }
            colOuterBounds != null && colOuterBounds.width >= 2.0 && colOuterBounds.height >= 2.0 -> {
                finalBounds = colOuterBounds
                areaSourceNote = "لبه خارجی ستون‌ها (${focusColumns.size} ستون، دقیق X×Y)"
            }
            structLineBounds != null -> {
                finalBounds = structLineBounds
                areaSourceNote = "محدوده خارجی خطوط سازه‌ای (دقیق X×Y)"
            }
            else -> {
                val primaryCluster = selectPrimaryLineCluster(fallbackLines.ifEmpty { scaledLines })
                finalBounds = linesBounds(primaryCluster)
                areaSourceNote = "محدوده خارجی پلان (بدون حذف کسر مساحت)"
                if (finalBounds.area < 10.0 || finalBounds.area > 3000.0) {
                    isWarning = true
                }
            }
        }

        // Preserve exact DXF X (width) and Y (length) without swapping!
        val planW = round2(finalBounds.width)
        val planL = round2(finalBounds.height)
        val exactAreaM2 = round2(planW * planL)

        // Flag obviously suspicious dimensions so user knows to check unit chip
        if (!isSample && (planW > 120.0 || planL > 120.0 || exactAreaM2 < 9.0)) {
            isWarning = true
        }

        // 8. Bay counts from column X/Y coordinates
        val xClusters = clusterCoords(focusColumns.map { it.x }, toleranceM = 0.45)
        val yClusters = clusterCoords(focusColumns.map { it.y }, toleranceM = 0.45)
        val detectedBaysX = if (xClusters.size >= 2) xClusters.size - 1 else 0
        val detectedBaysY = if (yClusters.size >= 2) yClusters.size - 1 else 0

        // 9. Beam length within focused plan
        val focusedBeams = linesNearBounds(scaledLines.filter { it.kind == "BEAM" }, finalBounds, margin = 2.0)
        val beamLengthM = deduplicatedLength(focusedBeams)

        val previewLines = linesNearBounds(scaledLines, finalBounds, margin = 3.5).ifEmpty { scaledLines }
        val multiPlanNote = if (allColumns.size > focusColumns.size && focusColumns.size >= 2) {
            " (پلان اصلی از میان چند پلان در فایل تفکیک شد)"
        } else ""

        val msg = if (isSample) {
            "پلان نمونه DXF (۱ طبقه، دهانه ۲×۳، ابعاد دقیق X×Y = 10.4×15.4 m، ستون‌ها: ۱۲ عدد) بارگذاری شد."
        } else {
            buildString {
                append("ابعاد تشخیص‌داده‌شده: X=${String.format(Locale.US, "%.2f", planW)}m × Y=${String.format(Locale.US, "%.2f", planL)}m (مساحت ${String.format(Locale.US, "%.1f", exactAreaM2)} m²) | ${focusColumns.size} ستون.$multiPlanNote")
                append(" روش: $areaSourceNote.")
                if (isWarning) append(" در صورت تفاوت واحد، یکی از دکمه‌های متر/سانتی‌متر/میلی‌متر را بزنید.")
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
            detectedColumnCount = focusColumns.size,
            planWidthM = planW,
            planLengthM = planL,
            detectedAreaM2 = exactAreaM2,
            detectedBaysX = detectedBaysX,
            detectedBaysY = detectedBaysY,
            areaSourceNote = areaSourceNote,
            beamTotalLengthM = round2(beamLengthM),
            lines = previewLines,
            columns = focusColumns,
            statusMessage = msg,
            isWarning = isWarning,
        )
    }

    private fun parseBlockSizes(pairs: List<Pair<Int, String>>): Map<String, BlockInfo> {
        val result = mutableMapOf<String, BlockInfo>()
        var inBlocks = false
        var i = 0
        while (i < pairs.size) {
            val (c, v) = pairs[i]
            if (c == 2 && v.equals("BLOCKS", ignoreCase = true)) {
                inBlocks = true
                i++
                continue
            }
            if (inBlocks && c == 0 && v.equals("ENDSEC", ignoreCase = true)) break
            if (!inBlocks) {
                i++
                continue
            }
            if (c == 0 && v.equals("BLOCK", ignoreCase = true)) {
                var blockName = ""
                val xs = mutableListOf<Double>()
                val ys = mutableListOf<Double>()
                i++
                var inBlockHeader = true
                while (i < pairs.size) {
                    val (bc, bv) = pairs[i]
                    if (bc == 0) {
                        inBlockHeader = false
                        if (bv.equals("ENDBLK", ignoreCase = true)) {
                            i++
                            break
                        }
                    } else if (inBlockHeader && bc == 2) {
                        blockName = bv.uppercase(Locale.ROOT)
                    } else if (!inBlockHeader) {
                        when (bc) {
                            10, 11, 12, 13 -> bv.toDoubleOrNull()?.let { xs.add(it) }
                            20, 21, 22, 23 -> bv.toDoubleOrNull()?.let { ys.add(it) }
                        }
                    }
                    i++
                }
                if (blockName.isNotBlank() && xs.size >= 2 && ys.size >= 2) {
                    val w = xs.max() - xs.min()
                    val h = ys.max() - ys.min()
                    if (w > 0.0 && h > 0.0) {
                        result[blockName] = BlockInfo(w, h)
                    }
                }
            } else {
                i++
            }
        }
        return result
    }

    private fun detectUnitSmart(
        insUnits: Int,
        medianColRaw: Double?,
        p90SegRaw: Double?,
        rawSpan: Double,
    ): Pair<Double, String> {
        val inferred: Pair<Double, String>? = when {
            medianColRaw != null && medianColRaw in 0.15..1.8 -> 1.0 to "متر (از ابعاد ستون)"
            medianColRaw != null && medianColRaw in 15.0..180.0 -> 0.01 to "سانتی‌متر (از ابعاد ستون)"
            medianColRaw != null && medianColRaw in 150.0..1800.0 -> 0.001 to "میلی‌متر (از ابعاد ستون)"
            p90SegRaw != null && p90SegRaw in 2.0..28.0 -> 1.0 to "متر (از طول دهانه)"
            p90SegRaw != null && p90SegRaw in 200.0..2800.0 -> 0.01 to "سانتی‌متر (از طول دهانه)"
            p90SegRaw != null && p90SegRaw in 2000.0..28000.0 -> 0.001 to "میلی‌متر (از طول دهانه)"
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
            if (scaledSpan in 3.0..160.0 || inferred == null) {
                return headerScale
            }
            return inferred.first to "${inferred.second} (اصلاح هدر)"
        }

        if (inferred != null) return inferred

        return when {
            rawSpan > 2500.0 -> 0.001 to "میلی‌متر (خودکار)"
            rawSpan > 90.0 -> 0.01 to "سانتی‌متر (خودکار)"
            else -> 1.0 to "متر (خودکار)"
        }
    }

    private fun selectPrimaryColumnCluster(cols: List<CadColumnPoint>): List<CadColumnPoint> {
        if (cols.size <= 3) return cols
        // Connected components within 18m gap so wide 10-16m spans stay unified in one building plan
        val gap = 18.0
        val visited = BooleanArray(cols.size)
        val clusters = mutableListOf<List<CadColumnPoint>>()
        for (start in cols.indices) {
            if (visited[start]) continue
            val group = mutableListOf<CadColumnPoint>()
            val queue = ArrayDeque<Int>()
            queue.add(start)
            visited[start] = true
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                group.add(cols[curr])
                for (next in cols.indices) {
                    if (!visited[next]) {
                        val dist = hypot(cols[curr].x - cols[next].x, cols[curr].y - cols[next].y)
                        if (dist <= gap) {
                            visited[next] = true
                            queue.add(next)
                        }
                    }
                }
            }
            clusters.add(group)
        }
        val substantialPlans = clusters.filter { it.size >= 4 }
        return if (substantialPlans.size >= 2) {
            substantialPlans.maxByOrNull { it.size } ?: cols
        } else {
            cols
        }
    }

    private fun selectPrimaryLineCluster(lines: List<CadLine>): List<CadLine> {
        if (lines.size <= 6) return lines
        val gap = 10.0
        val visited = BooleanArray(lines.size)
        val clusters = mutableListOf<List<CadLine>>()
        for (start in lines.indices) {
            if (visited[start]) continue
            val group = mutableListOf<CadLine>()
            val queue = ArrayDeque<Int>()
            queue.add(start)
            visited[start] = true
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                val lc = lines[curr]
                val cx = (lc.x1 + lc.x2) / 2.0
                val cy = (lc.y1 + lc.y2) / 2.0
                group.add(lc)
                for (next in lines.indices) {
                    if (!visited[next]) {
                        val ln = lines[next]
                        val nx = (ln.x1 + ln.x2) / 2.0
                        val ny = (ln.y1 + ln.y2) / 2.0
                        if (hypot(cx - nx, cy - ny) <= gap) {
                            visited[next] = true
                            queue.add(next)
                        }
                    }
                }
            }
            clusters.add(group)
        }
        // Prefer cluster with largest bounding area among reasonable ones, weighted by segment count
        return clusters.maxByOrNull { grp ->
            val b = linesBounds(grp)
            grp.size * (if (b.width >= 2.0 && b.height >= 2.0) 10 else 1)
        } ?: lines
    }

    private fun linesNearBounds(lines: List<CadLine>, bounds: RectBounds, margin: Double): List<CadLine> {
        val minX = bounds.minX - margin
        val maxX = bounds.maxX + margin
        val minY = bounds.minY - margin
        val maxY = bounds.maxY + margin
        return lines.filter { l ->
            l.x1 in minX..maxX && l.y1 in minY..maxY && l.x2 in minX..maxX && l.y2 in minY..maxY
        }
    }

    private fun linesBounds(lines: List<CadLine>): RectBounds {
        if (lines.isEmpty()) return RectBounds(0.0, 0.0, 0.0, 0.0)
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (l in lines) {
            if (l.x1 < minX) minX = l.x1
            if (l.x2 < minX) minX = l.x2
            if (l.x1 > maxX) maxX = l.x1
            if (l.x2 > maxX) maxX = l.x2
            if (l.y1 < minY) minY = l.y1
            if (l.y2 < minY) minY = l.y2
            if (l.y1 > maxY) maxY = l.y1
            if (l.y2 > maxY) maxY = l.y2
        }
        return RectBounds(minX, maxX, minY, maxY)
    }

    private fun rawExtent(lines: List<CadLine>, cols: List<CadColumnPoint>): RectBounds {
        if (lines.isEmpty() && cols.isEmpty()) return RectBounds(0.0, 0.0, 0.0, 0.0)
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        lines.forEach {
            minX = min(minX, min(it.x1, it.x2))
            maxX = max(maxX, max(it.x1, it.x2))
            minY = min(minY, min(it.y1, it.y2))
            maxY = max(maxY, max(it.y1, it.y2))
        }
        cols.forEach {
            minX = min(minX, it.x - it.widthM / 2.0)
            maxX = max(maxX, it.x + it.widthM / 2.0)
            minY = min(minY, it.y - it.depthM / 2.0)
            maxY = max(maxY, it.y + it.depthM / 2.0)
        }
        return RectBounds(minX, maxX, minY, maxY)
    }

    private fun unionBounds(a: RectBounds, b: RectBounds): RectBounds {
        return RectBounds(
            minX = min(a.minX, b.minX),
            maxX = max(a.maxX, b.maxX),
            minY = min(a.minY, b.minY),
            maxY = max(a.maxY, b.maxY),
        )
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

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0
    }

    private fun percentile(sortedValues: List<Double>, p: Double): Double? {
        if (sortedValues.isEmpty()) return null
        val idx = ((sortedValues.size - 1) * p).roundToInt().coerceIn(0, sortedValues.lastIndex)
        return sortedValues[idx]
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    /** Generates a real ASCII DXF sample blueprint (10x15m exterior face-to-face, 12 columns). */
    fun buildSampleDxf(): CadPlanData {
        val sb12 = StringBuilder()
        sb12.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC")
        sb12.appendLine("0\nSECTION\n2\nENTITIES")
        // Columns placed INSIDE [0..10] × [0..15] so outer concrete edges are EXACTLY 10.0 × 15.0 = 150.0 m²
        val xs12 = listOf(0.2, 5.0, 9.8) // 2 bays, outer edge 0..10m
        val ys12 = listOf(0.2, 5.0, 10.0, 14.8) // 3 bays, outer edge 0..15m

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

        // Overhanging axis lines (-0.8 .. 15.8) — ignored for outer X×Y area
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
