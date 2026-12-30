package com.example.data.parser

import com.example.data.model.CadBoundsOption
import com.example.data.model.CadColumnPoint
import com.example.data.model.CadFileKind
import com.example.data.model.CadLine
import com.example.data.model.CadPlanCandidate
import com.example.data.model.CadPlanData
import com.example.data.model.StructuralParams
import java.io.InputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Smart AutoCAD DWG/DXF blueprint analyzer.
 *
 * Key guarantees:
 * - Plan area is ALWAYS exact X × Y (never subtracting corners, notches, or inner voids).
 * - Column outer faces (center ± half width/depth) are preserved.
 * - Multi-signal scoring unit detection resists stale $INSUNITS headers (e.g. default mm/inch).
 * - Adaptive nearest-neighbor clustering isolates side-by-side floor plans without breaking wide spans.
 * - Rejects giant enclosing sheet/site frames and offers interactive plan & measurement-source chips.
 */
object CadPlanParser {

    private data class RectBounds(
        val minX: Double,
        val maxX: Double,
        val minY: Double,
        val maxY: Double,
    ) {
        val width: Double get() = max(0.0, maxX - minX)
        val height: Double get() = max(0.0, maxY - minY)
        val area: Double get() = width * height
        fun expand(margin: Double) = RectBounds(minX - margin, maxX + margin, minY - margin, maxY + margin)
        fun containsPoint(x: Double, y: Double) = x in minX..maxX && y in minY..maxY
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

    fun applyCandidatePlan(current: CadPlanData, candidateIndex: Int): CadPlanData {
        val candidate = current.candidatePlans.getOrNull(candidateIndex) ?: return current
        val chosenBounds = candidate.boundsOptions.firstOrNull { it.key == candidate.selectedSourceKey }
            ?: candidate.boundsOptions.firstOrNull()
        val w = chosenBounds?.widthM ?: candidate.widthM
        val l = chosenBounds?.lengthM ?: candidate.lengthM
        val area = round2(w * l)
        val note = chosenBounds?.labelFa ?: candidate.sourceNoteFa
        val isWarn = w > 120.0 || l > 120.0 || area < 9.0
        val msg = buildStatusMessage(
            isSample = false,
            planW = w,
            planL = l,
            exactAreaM2 = area,
            colCount = candidate.columnCount,
            candidateCount = current.candidatePlans.size,
            areaSourceNote = note,
            confidenceLabel = confidenceLabelOf(candidate.confidenceScore),
            isWarning = isWarn,
        )
        return current.copy(
            selectedCandidateIndex = candidateIndex,
            detectedColumnCount = candidate.columnCount,
            planWidthM = w,
            planLengthM = l,
            detectedAreaM2 = area,
            detectedBaysX = candidate.baysX,
            detectedBaysY = candidate.baysY,
            areaSourceNote = note,
            beamTotalLengthM = candidate.beamTotalLengthM,
            lines = candidate.lines,
            columns = candidate.columns,
            detectionSources = candidate.boundsOptions,
            selectedSourceKey = chosenBounds?.key ?: candidate.selectedSourceKey,
            confidenceScore = candidate.confidenceScore,
            confidenceLabel = confidenceLabelOf(candidate.confidenceScore),
            statusMessage = msg,
            isWarning = isWarn,
        )
    }

    fun applyBoundsOption(current: CadPlanData, optionKey: String): CadPlanData {
        val opt = current.detectionSources.firstOrNull { it.key == optionKey } ?: return current
        val exactArea = round2(opt.widthM * opt.lengthM)
        val isWarn = opt.widthM > 120.0 || opt.lengthM > 120.0 || exactArea < 9.0
        val updatedCandidates = current.candidatePlans.mapIndexed { idx, c ->
            if (idx == current.selectedCandidateIndex) {
                c.copy(
                    widthM = opt.widthM,
                    lengthM = opt.lengthM,
                    areaM2 = exactArea,
                    selectedSourceKey = opt.key,
                    sourceNoteFa = opt.labelFa,
                )
            } else c
        }
        val msg = buildStatusMessage(
            isSample = false,
            planW = opt.widthM,
            planL = opt.lengthM,
            exactAreaM2 = exactArea,
            colCount = current.detectedColumnCount,
            candidateCount = current.candidatePlans.size,
            areaSourceNote = opt.labelFa,
            confidenceLabel = current.confidenceLabel,
            isWarning = isWarn,
        )
        return current.copy(
            planWidthM = opt.widthM,
            planLengthM = opt.lengthM,
            detectedAreaM2 = exactArea,
            areaSourceNote = opt.labelFa,
            selectedSourceKey = opt.key,
            candidatePlans = updatedCandidates,
            statusMessage = msg,
            isWarning = isWarn,
        )
    }

    private fun looksLikeDxf(bytes: ByteArray): Boolean {
        val sampleLen = min(bytes.size, 8192)
        val text = String(bytes, 0, sampleLen, Charsets.ISO_8859_1)
        return text.contains("SECTION") && (
            text.contains("HEADER") || text.contains("ENTITIES") || text.contains("TABLES") || text.contains("BLOCKS")
            )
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

    private fun parseDxfAscii(
        fileName: String,
        fileSize: Long,
        bytes: ByteArray,
        isSample: Boolean,
        forcedScaleToMeters: Double? = null,
    ): CadPlanData {
        val doc = DxfEntityReader.read(bytes)

        // 1. Multi-signal scoring unit detection (or honor explicit user choice)
        val (scaleToMeters, unitLabel) = if (forcedScaleToMeters != null) {
            when {
                abs(forcedScaleToMeters - 1.0) < 1e-6 -> 1.0 to "متر (انتخاب دستی)"
                abs(forcedScaleToMeters - 0.01) < 1e-6 -> 0.01 to "سانتی‌متر (انتخاب دستی)"
                else -> 0.001 to "میلی‌متر (انتخاب دستی)"
            }
        } else {
            detectUnitByScoring(doc)
        }

        // 2. Scale geometry to meters
        val scaledLines = doc.lines.map {
            it.copy(
                x1 = it.x1 * scaleToMeters,
                y1 = it.y1 * scaleToMeters,
                x2 = it.x2 * scaleToMeters,
                y2 = it.y2 * scaleToMeters,
            )
        }

        // Reject absurdly huge boxes accidentally drawn on column layers (e.g. a 10m frame or 0.02m tick)
        val validScaledCols = doc.columns.mapNotNull { col ->
            val rawW = col.widthM * scaleToMeters
            val rawD = col.depthM * scaleToMeters
            val hasMeasuredSize = col.widthM > 0.0 && col.depthM > 0.0
            if (hasMeasuredSize && (max(rawW, rawD) > 2.4 || min(rawW, rawD) < 0.08)) {
                null
            } else {
                val w = if (hasMeasuredSize) rawW.coerceIn(0.15, 2.0) else 0.40
                val d = if (hasMeasuredSize) rawD.coerceIn(0.15, 2.0) else 0.40
                col.copy(
                    x = col.x * scaleToMeters,
                    y = col.y * scaleToMeters,
                    widthM = w,
                    depthM = d,
                    // Mark whether size was truly measured so dedup prefers it
                    label = if (hasMeasuredSize && col.label.isBlank()) "MEASURED" else col.label,
                )
            }
        }

        // 3. Smart deduplication: keep measured real column sizes over placeholder INSERT centers
        val allColumns = deduplicateColumns(validScaledCols, toleranceM = 0.25)

        val boundaryLines = scaledLines.filter { it.kind == "BOUNDARY" }
        val beamLines = scaledLines.filter { it.kind == "BEAM" }
        val foundLines = scaledLines.filter { it.kind == "FOUNDATION" }
        val wallLines = scaledLines.filter { it.kind == "WALL" }
        val axisLines = scaledLines.filter { it.kind == "AXIS" }
        val fallbackLines = scaledLines.filter { it.kind != "AXIS" && it.kind != "IGNORED" }

        val layerStats = buildString {
            val parts = mutableListOf<String>()
            if (allColumns.isNotEmpty()) parts.add("ستون: ${allColumns.size}")
            if (beamLines.isNotEmpty()) parts.add("تیر: ${beamLines.size}")
            if (boundaryLines.isNotEmpty()) parts.add("مرز/سقف: ${boundaryLines.size}")
            if (wallLines.isNotEmpty()) parts.add("دیوار: ${wallLines.size}")
            if (foundLines.isNotEmpty()) parts.add("فونداسیون: ${foundLines.size}")
            if (axisLines.isNotEmpty()) parts.add("محور: ${axisLines.size}")
            append(parts.joinToString(" | ").ifBlank { "خطوط عمومی: ${scaledLines.size}" })
        }

        // 4. Build candidate plans (multi-plan sheets split intelligently!)
        val candidates = buildPlanCandidates(
            allColumns = allColumns,
            scaledLines = scaledLines,
            boundaryLines = boundaryLines,
            beamLines = beamLines,
            foundLines = foundLines,
            wallLines = wallLines,
            axisLines = axisLines,
            fallbackLines = fallbackLines,
        )

        val primary = candidates.firstOrNull()
        val planW = primary?.widthM ?: 0.0
        val planL = primary?.lengthM ?: 0.0
        val exactAreaM2 = round2(planW * planL)
        val colCount = primary?.columnCount ?: 0
        val confidence = primary?.confidenceScore ?: 20
        val confLabel = confidenceLabelOf(confidence)
        val isWarning = !isSample && (planW > 120.0 || planL > 120.0 || exactAreaM2 < 9.0 || confidence < 50)

        val msg = buildStatusMessage(
            isSample = isSample,
            planW = planW,
            planL = planL,
            exactAreaM2 = exactAreaM2,
            colCount = colCount,
            candidateCount = candidates.size,
            areaSourceNote = primary?.sourceNoteFa ?: "محدوده خارجی پلان",
            confidenceLabel = confLabel,
            isWarning = isWarning,
        )

        return CadPlanData(
            fileName = fileName,
            fileSizeBytes = fileSize,
            kind = if (isSample) CadFileKind.SAMPLE_DXF else CadFileKind.DXF_PARSED,
            dwgVersionCode = "DXF",
            dwgVersionLabel = if (isSample) "پلان نمونه استاندارد (DXF)" else "AutoCAD ASCII DXF",
            detectedUnit = unitLabel,
            layers = doc.layers,
            detectedTokens = doc.textLabels,
            entityCount = doc.entityCount,
            detectedColumnCount = colCount,
            planWidthM = planW,
            planLengthM = planL,
            detectedAreaM2 = exactAreaM2,
            detectedBaysX = primary?.baysX ?: 0,
            detectedBaysY = primary?.baysY ?: 0,
            areaSourceNote = primary?.sourceNoteFa ?: "",
            beamTotalLengthM = primary?.beamTotalLengthM ?: 0.0,
            lines = primary?.lines ?: scaledLines,
            columns = primary?.columns ?: emptyList(),
            statusMessage = msg,
            isWarning = isWarning,
            confidenceScore = confidence,
            confidenceLabel = confLabel,
            detectedLayerStats = layerStats,
            candidatePlans = candidates,
            selectedCandidateIndex = 0,
            detectionSources = primary?.boundsOptions ?: emptyList(),
            selectedSourceKey = primary?.selectedSourceKey ?: "",
        )
    }

    private fun buildPlanCandidates(
        allColumns: List<CadColumnPoint>,
        scaledLines: List<CadLine>,
        boundaryLines: List<CadLine>,
        beamLines: List<CadLine>,
        foundLines: List<CadLine>,
        wallLines: List<CadLine>,
        axisLines: List<CadLine>,
        fallbackLines: List<CadLine>,
    ): List<CadPlanCandidate> {
        val structuralLines = beamLines + foundLines
        val rawCandidates = mutableListOf<CadPlanCandidate>()

        if (allColumns.size >= 2) {
            val colClusters = clusterColumnsAdaptive(allColumns)
            val usableClusters = colClusters.filter { it.size >= 2 }
                .ifEmpty { listOf(allColumns) }

            usableClusters.forEachIndexed { idx, cols ->
                val colBounds = columnsOuterBounds(cols)
                if (colBounds.width < 1.5 && colBounds.height < 1.5) return@forEachIndexed

                val options = mutableListOf<CadBoundsOption>()
                val colOpt = toBoundsOption("col_outer", "لبه خارجی ستون‌ها (${cols.size} ستون)", colBounds)
                options.add(colOpt)

                // Check tight SLAB/BOUNDARY wrapper around this column cluster (balconies/cantilevers up to 3.8m)
                val nearbyBoundary = linesInsideTightMargin(boundaryLines, colBounds, margin = 4.0)
                if (nearbyBoundary.size >= 3) {
                    val bb = linesBounds(nearbyBoundary)
                    if (isPlausibleEnvelopeAround(bb, colBounds)) {
                        val union = unionBounds(bb, colBounds)
                        if (abs(union.width - colBounds.width) >= 0.08 || abs(union.height - colBounds.height) >= 0.08) {
                            options.add(toBoundsOption("boundary_union", "مرز سقف/کنسول + ستون‌ها", union))
                        }
                    }
                }

                // Check structural beams/foundation tight around this column cluster
                val nearbyStruct = linesInsideTightMargin(structuralLines, colBounds, margin = 2.5)
                if (nearbyStruct.size >= 3) {
                    val sb = linesBounds(nearbyStruct)
                    if (isPlausibleEnvelopeAround(sb, colBounds)) {
                        val union = unionBounds(sb, colBounds)
                        if (abs(union.width - colBounds.width) >= 0.08 || abs(union.height - colBounds.height) >= 0.08) {
                            options.add(toBoundsOption("struct_union", "تیر/فونداسیون + ستون‌ها", union))
                        }
                    }
                }

                // Check exterior walls tight around this column cluster
                val nearbyWalls = linesInsideTightMargin(wallLines, colBounds, margin = 3.2)
                if (nearbyWalls.size >= 4) {
                    val wb = linesBounds(nearbyWalls)
                    if (isPlausibleEnvelopeAround(wb, colBounds)) {
                        val union = unionBounds(wb, colBounds)
                        if (abs(union.width - colBounds.width) >= 0.12 || abs(union.height - colBounds.height) >= 0.12) {
                            options.add(toBoundsOption("walls_union", "دیوارهای خارجی + ستون‌ها", union))
                        }
                    }
                }

                // Default choice: outer column faces unless a very tight slab/boundary matches cleanly
                val defaultOpt = options.firstOrNull { it.key == "col_outer" } ?: options.first()
                val activeBounds = RectBounds(defaultOpt.minX, defaultOpt.maxX, defaultOpt.minY, defaultOpt.maxY)

                val xClusters = clusterCoords(cols.map { it.x }, toleranceM = 0.45)
                val yClusters = clusterCoords(cols.map { it.y }, toleranceM = 0.45)
                val baysX = if (xClusters.size >= 2) xClusters.size - 1 else 0
                val baysY = if (yClusters.size >= 2) yClusters.size - 1 else 0

                val previewMargin = max(3.5, max(activeBounds.width, activeBounds.height) * 0.15)
                val previewLines = linesNearBounds(scaledLines, activeBounds, margin = previewMargin)
                val focusedBeams = linesNearBounds(beamLines, activeBounds, margin = 2.0)
                val beamLen = round2(deduplicatedLength(focusedBeams))

                val score = scoreColumnCandidate(
                    cols = cols,
                    baysX = baysX,
                    baysY = baysY,
                    bounds = activeBounds,
                    hasBoundary = nearbyBoundary.size >= 3,
                    hasBeams = focusedBeams.size >= 2,
                    hasWalls = nearbyWalls.size >= 4,
                    hasAxes = linesNearBounds(axisLines, activeBounds, margin = 3.0).size >= 2,
                )

                rawCandidates.add(
                    CadPlanCandidate(
                        id = idx,
                        titleFa = "پلان ${idx + 1}",
                        widthM = defaultOpt.widthM,
                        lengthM = defaultOpt.lengthM,
                        areaM2 = defaultOpt.areaM2,
                        columnCount = cols.size,
                        baysX = baysX,
                        baysY = baysY,
                        beamTotalLengthM = beamLen,
                        confidenceScore = score,
                        sourceNoteFa = defaultOpt.labelFa,
                        selectedSourceKey = defaultOpt.key,
                        boundsOptions = options,
                        lines = previewLines,
                        columns = cols,
                        minX = activeBounds.minX,
                        maxX = activeBounds.maxX,
                        minY = activeBounds.minY,
                        maxY = activeBounds.maxY,
                    )
                )
            }
        }

        // If no column candidates were found, fall back smartly to BOUNDARY -> BEAM/FOUND -> WALL -> AXIS GRID -> GENERAL LINES
        if (rawCandidates.isEmpty()) {
            val axisGridBounds = computeAxisIntersectionBounds(axisLines)

            val candidateGroups: List<Triple<String, String, List<CadLine>>> = when {
                boundaryLines.size >= 3 -> clusterLinesAdaptive(boundaryLines).mapIndexed { i, grp ->
                    Triple("boundary_only", "مرز/دال سقف ${if (i > 0) "(${i + 1})" else ""}".trim(), grp)
                }
                structuralLines.size >= 3 -> clusterLinesAdaptive(structuralLines).mapIndexed { i, grp ->
                    Triple("struct_only", "خطوط تیر/فونداسیون ${if (i > 0) "(${i + 1})" else ""}".trim(), grp)
                }
                wallLines.size >= 4 -> clusterLinesAdaptive(wallLines).mapIndexed { i, grp ->
                    Triple("walls_only", "دیوارهای معماری ${if (i > 0) "(${i + 1})" else ""}".trim(), grp)
                }
                fallbackLines.isNotEmpty() -> {
                    val cleaned = rejectEnclosingFrameLines(fallbackLines)
                    clusterLinesAdaptive(cleaned).mapIndexed { i, grp ->
                        Triple("all_lines", "محدوده خارجی پلان ${if (i > 0) "(${i + 1})" else ""}".trim(), grp)
                    }
                }
                else -> emptyList()
            }

            candidateGroups.forEachIndexed { idx, (key, label, grp) ->
                val b = linesBounds(grp)
                if (b.width < 1.5 || b.height < 1.5) return@forEachIndexed

                val options = mutableListOf<CadBoundsOption>()
                options.add(toBoundsOption(key, "$label (دقیق X×Y)", b))

                // Offer axis-grid intersection bounds if close to this plan
                if (axisGridBounds != null && boundsOverlapOrNear(axisGridBounds, b, 4.0)) {
                    val ab = axisGridBounds
                    if (ab.width >= 2.0 && ab.height >= 2.0 && (abs(ab.width - b.width) >= 0.1 || abs(ab.height - b.height) >= 0.1)) {
                        options.add(toBoundsOption("axis_grid", "تقاطع محورهای سازه‌ای", ab))
                    }
                }

                // Offer walls/structural overlay if present
                if (key != "walls_only" && wallLines.size >= 4) {
                    val nw = linesInsideTightMargin(wallLines, b, margin = 3.0)
                    if (nw.size >= 4) {
                        val wb = linesBounds(nw)
                        if (isPlausibleEnvelopeAround(wb, b) && (abs(wb.width - b.width) >= 0.1 || abs(wb.height - b.height) >= 0.1)) {
                            options.add(toBoundsOption("walls_only", "دیوارهای خارجی پلان", wb))
                        }
                    }
                }

                val defaultOpt = options.first()
                val previewLines = linesNearBounds(scaledLines, b, margin = 3.5).ifEmpty { grp }
                val focusedBeams = linesNearBounds(beamLines, b, margin = 2.0)
                val baysX = countAxisSpans(axisLines, b, horizontal = false)
                val baysY = countAxisSpans(axisLines, b, horizontal = true)
                val score = scoreLineCandidate(
                    key = key,
                    lineCount = grp.size,
                    bounds = b,
                    hasAxes = baysX > 0 && baysY > 0,
                )

                rawCandidates.add(
                    CadPlanCandidate(
                        id = idx,
                        titleFa = "پلان ${idx + 1}",
                        widthM = defaultOpt.widthM,
                        lengthM = defaultOpt.lengthM,
                        areaM2 = defaultOpt.areaM2,
                        columnCount = 0,
                        baysX = baysX,
                        baysY = baysY,
                        beamTotalLengthM = round2(deduplicatedLength(focusedBeams)),
                        confidenceScore = score,
                        sourceNoteFa = defaultOpt.labelFa,
                        selectedSourceKey = defaultOpt.key,
                        boundsOptions = options,
                        lines = previewLines,
                        columns = emptyList(),
                        minX = b.minX,
                        maxX = b.maxX,
                        minY = b.minY,
                        maxY = b.maxY,
                    )
                )
            }

            if (rawCandidates.isEmpty() && axisGridBounds != null) {
                val opt = toBoundsOption("axis_grid", "تقاطع محورهای سازه‌ای (دقیق X×Y)", axisGridBounds)
                rawCandidates.add(
                    CadPlanCandidate(
                        id = 0,
                        titleFa = "پلان 1",
                        widthM = opt.widthM,
                        lengthM = opt.lengthM,
                        areaM2 = opt.areaM2,
                        columnCount = 0,
                        baysX = countAxisSpans(axisLines, axisGridBounds, horizontal = false),
                        baysY = countAxisSpans(axisLines, axisGridBounds, horizontal = true),
                        beamTotalLengthM = 0.0,
                        confidenceScore = 62,
                        sourceNoteFa = opt.labelFa,
                        selectedSourceKey = opt.key,
                        boundsOptions = listOf(opt),
                        lines = linesNearBounds(scaledLines, axisGridBounds, margin = 4.0).ifEmpty { axisLines },
                        columns = emptyList(),
                        minX = axisGridBounds.minX,
                        maxX = axisGridBounds.maxX,
                        minY = axisGridBounds.minY,
                        maxY = axisGridBounds.maxY,
                    )
                )
            }
        }

        // Sort best-scoring structural plan first, re-index display titles cleanly
        return rawCandidates
            .sortedWith(compareByDescending<CadPlanCandidate> { it.confidenceScore }.thenByDescending { it.columnCount }.thenByDescending { it.areaM2 })
            .take(8)
            .mapIndexed { idx, c ->
                c.copy(
                    id = idx,
                    titleFa = "پلان ${idx + 1}",
                )
            }
    }

    /**
     * Multi-signal unit detector that scores candidate scales (m, cm, mm, and $INSUNITS if inch/foot)
     * against physical engineering priors: column size, nearest-neighbor bay spacing, structural
     * segment p90, and axis length p90. $INSUNITS acts as a tie-breaker rather than a blind override.
     */
    private fun detectUnitByScoring(doc: DxfRawDocument): Pair<Double, String> {
        val primaryLines = doc.lines.filter { it.kind != "AXIS" && it.kind != "IGNORED" }.ifEmpty { doc.lines }
        val segLengths = primaryLines
            .map { hypot(it.x2 - it.x1, it.y2 - it.y1) }
            .filter { it > 1e-4 }
            .sorted()
        val p90Seg = percentile(segLengths, 0.90)
        val p50Seg = percentile(segLengths, 0.50)

        val axisLengths = doc.lines
            .filter { it.kind == "AXIS" }
            .map { hypot(it.x2 - it.x1, it.y2 - it.y1) }
            .filter { it > 1e-4 }
            .sorted()
        val p90Axis = percentile(axisLengths, 0.90)

        val colDims = doc.rawColumnDims.filter { it > 1e-4 }.sorted()
        val medColDim = median(colDims)

        // Raw nearest-neighbor column spacing
        val colCenters = doc.columns.map { it.x to it.y }
        val nnDists = if (colCenters.size >= 2 && colCenters.size <= 600) {
            colCenters.mapIndexedNotNull { i, (xi, yi) ->
                var best = Double.POSITIVE_INFINITY
                for (j in colCenters.indices) {
                    if (i == j) continue
                    val d = hypot(xi - colCenters[j].first, yi - colCenters[j].second)
                    if (d > 1e-3 && d < best) best = d
                }
                if (best.isFinite()) best else null
            }.filter { it > (medColDim ?: 0.0) * 1.5 }.sorted()
        } else emptyList()
        val medNN = median(nnDists)

        val extent = rawExtent(primaryLines, doc.columns)
        val rawSpan = max(extent.width, extent.height)

        val headerScale: Pair<Double, String>? = when (doc.insUnits) {
            4 -> 0.001 to "میلی‌متر"
            5 -> 0.01 to "سانتی‌متر"
            6 -> 1.0 to "متر"
            1 -> 0.0254 to "اینچ"
            2 -> 0.3048 to "فوت"
            else -> null
        }

        val candidates = linkedMapOf(
            1.0 to "متر",
            0.01 to "سانتی‌متر",
            0.001 to "میلی‌متر",
        )
        if (headerScale != null && candidates.keys.none { abs(it - headerScale.first) < 1e-6 }) {
            candidates[headerScale.first] = headerScale.second
        }

        var bestScale = 1.0
        var bestLabel = "متر"
        var bestScore = Int.MIN_VALUE
        var bestReason = "خودکار"

        for ((scale, name) in candidates) {
            var score = 0
            val reasons = mutableListOf<String>()

            if (medColDim != null) {
                val c = medColDim * scale
                val colPts = when {
                    c in 0.25..0.75 -> 55
                    c in 0.18..1.20 -> 42
                    c in 0.12..1.80 -> 20
                    else -> -25
                }
                score += colPts
                if (colPts >= 40) reasons.add("ابعاد ستون")
            }

            if (medNN != null) {
                val nn = medNN * scale
                val nnPts = when {
                    nn in 2.6..8.5 -> 32
                    nn in 1.8..14.0 -> 22
                    nn in 1.0..20.0 -> 6
                    else -> -12
                }
                score += nnPts
                if (nnPts >= 22) reasons.add("فاصله ستون‌ها")
            }

            if (p90Seg != null) {
                val s90 = p90Seg * scale
                val sPts = when {
                    s90 in 3.0..18.0 -> 30
                    s90 in 1.8..32.0 -> 18
                    s90 in 0.9..55.0 -> 4
                    else -> -10
                }
                score += sPts
                if (sPts >= 18) reasons.add("طول دهانه‌ها")
            }

            if (p50Seg != null) {
                val s50 = p50Seg * scale
                if (s50 in 0.20..6.0) score += 8
            }

            if (p90Axis != null) {
                val ax = p90Axis * scale
                if (ax in 6.0..45.0) score += 16
                else if (ax in 3.5..90.0) score += 6
            }

            val scaledSpan = rawSpan * scale
            if (scaledSpan in 5.0..95.0) score += 12
            else if (scaledSpan in 2.5..220.0) score += 4
            else if (scaledSpan > 1500.0 || scaledSpan < 1.0) score -= 20

            val matchesHeader = headerScale != null && abs(scale - headerScale.first) < 1e-6
            if (matchesHeader) {
                // Header acts as a helpful tie-breaker without overriding clear geometry evidence
                score += 18
                reasons.add("هدر DXF")
            }

            if (score > bestScore) {
                bestScore = score
                bestScale = scale
                bestLabel = name
                bestReason = reasons.firstOrNull() ?: "هوشمند"
            }
        }

        return bestScale to "$bestLabel ($bestReason)"
    }

    private fun clusterColumnsAdaptive(cols: List<CadColumnPoint>): List<List<CadColumnPoint>> {
        if (cols.size <= 3) return listOf(cols)

        // Nearest-neighbor spacing tells us the building's typical bay width!
        val nnDists = cols.mapIndexedNotNull { i, c ->
            var best = Double.POSITIVE_INFINITY
            for (j in cols.indices) {
                if (i == j) continue
                val d = hypot(c.x - cols[j].x, c.y - cols[j].y)
                if (d > 0.5 && d < best) best = d
            }
            if (best.isFinite()) best else null
        }.sorted()

        val medianNN = median(nnDists) ?: 5.0
        val p75NN = percentile(nnDists, 0.75) ?: medianNN
        // Gap must stay larger than widest typical bay in one building, but smaller than gap between side-by-side floors
        val adaptiveGap = max(medianNN * 1.9, p75NN * 1.45).coerceIn(7.5, 16.0)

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
                        if (dist <= adaptiveGap) {
                            visited[next] = true
                            queue.add(next)
                        }
                    }
                }
            }
            clusters.add(group)
        }
        val substantial = clusters.filter { it.size >= 3 }
        return if (substantial.size >= 2) substantial else clusters
    }

    private fun clusterLinesAdaptive(lines: List<CadLine>): List<List<CadLine>> {
        if (lines.size <= 6) return listOf(lines)
        val gap = 6.5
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
                        val dist = hypot(cx - nx, cy - ny)
                        val nearEnd = hypot(lc.x1 - ln.x1, lc.y1 - ln.y1) <= 2.5 ||
                            hypot(lc.x2 - ln.x2, lc.y2 - ln.y2) <= 2.5 ||
                            hypot(lc.x1 - ln.x2, lc.y1 - ln.y2) <= 2.5 ||
                            hypot(lc.x2 - ln.x1, lc.y2 - ln.y1) <= 2.5
                        if (dist <= gap || nearEnd) {
                            visited[next] = true
                            queue.add(next)
                        }
                    }
                }
            }
            clusters.add(group)
        }
        // Filter tiny stray annotation/symbol fragments
        val meaningful = clusters.filter { grp ->
            val b = linesBounds(grp)
            grp.size >= 3 && b.width >= 2.0 && b.height >= 2.0
        }
        return meaningful.ifEmpty { clusters }
    }

    /** Removes giant outer border lines (e.g. a sheet frame drawn on layer 0) that are far larger than the real plan. */
    private fun rejectEnclosingFrameLines(lines: List<CadLine>): List<CadLine> {
        if (lines.size < 16) return lines
        val lens = lines.map { hypot(it.x2 - it.x1, it.y2 - it.y1) }.sorted()
        val p90 = percentile(lens, 0.90) ?: return lines
        val suspiciousLen = max(p90 * 3.5, 45.0)
        val filtered = lines.filter { hypot(it.x2 - it.x1, it.y2 - it.y1) <= suspiciousLen }
        return if (filtered.size >= lines.size * 0.6) filtered else lines
    }

    private fun computeAxisIntersectionBounds(axisLines: List<CadLine>): RectBounds? {
        if (axisLines.size < 4) return null
        val hYs = mutableListOf<Double>()
        val vXs = mutableListOf<Double>()
        for (l in axisLines) {
            val dx = abs(l.x2 - l.x1)
            val dy = abs(l.y2 - l.y1)
            val len = hypot(dx, dy)
            if (len < 2.0) continue
            if (dy <= len * 0.08) hYs.add((l.y1 + l.y2) / 2.0)
            else if (dx <= len * 0.08) vXs.add((l.x1 + l.x2) / 2.0)
        }
        val xs = clusterCoords(vXs, toleranceM = 0.40)
        val ys = clusterCoords(hYs, toleranceM = 0.40)
        if (xs.size < 2 || ys.size < 2) return null
        val b = RectBounds(xs.first(), xs.last(), ys.first(), ys.last())
        return if (b.width in 2.0..120.0 && b.height in 2.0..120.0) b else null
    }

    private fun countAxisSpans(axisLines: List<CadLine>, bounds: RectBounds, horizontal: Boolean): Int {
        val nearby = linesNearBounds(axisLines, bounds, margin = 4.0)
        val coords = mutableListOf<Double>()
        for (l in nearby) {
            val dx = abs(l.x2 - l.x1)
            val dy = abs(l.y2 - l.y1)
            val len = hypot(dx, dy)
            if (len < 2.0) continue
            if (horizontal && dy <= len * 0.08) coords.add((l.y1 + l.y2) / 2.0)
            else if (!horizontal && dx <= len * 0.08) coords.add((l.x1 + l.x2) / 2.0)
        }
        val clustered = clusterCoords(coords, toleranceM = 0.45)
        return if (clustered.size >= 2) clustered.size - 1 else 0
    }

    private fun scoreColumnCandidate(
        cols: List<CadColumnPoint>,
        baysX: Int,
        baysY: Int,
        bounds: RectBounds,
        hasBoundary: Boolean,
        hasBeams: Boolean,
        hasWalls: Boolean,
        hasAxes: Boolean,
    ): Int {
        var score = 40
        // Number of columns
        score += min(28, cols.size * 2)
        // Grid regularity bonus: in a real building, cols ≈ (baysX+1)*(baysY+1)
        if (baysX >= 1 && baysY >= 1) {
            val gridCap = (baysX + 1) * (baysY + 1)
            val fillRatio = cols.size.toDouble() / gridCap.toDouble()
            if (fillRatio in 0.55..1.15) score += 16
            else if (fillRatio in 0.35..1.3) score += 8
        }
        // Typical building area plausibility
        val area = bounds.area
        if (area in 25.0..2500.0) score += 10
        else if (area in 12.0..5000.0) score += 4
        else score -= 18
        // Reasonable aspect ratio
        val aspect = max(bounds.width, bounds.height) / max(0.5, min(bounds.width, bounds.height))
        if (aspect <= 4.5) score += 6
        else if (aspect > 8.0) score -= 12
        // Corroborating structural elements
        if (hasBoundary) score += 5
        if (hasBeams) score += 5
        if (hasWalls) score += 3
        if (hasAxes) score += 4
        return score.coerceIn(10, 99)
    }

    private fun scoreLineCandidate(
        key: String,
        lineCount: Int,
        bounds: RectBounds,
        hasAxes: Boolean,
    ): Int {
        var score = when (key) {
            "boundary_only" -> 58
            "struct_only" -> 54
            "walls_only" -> 48
            else -> 34
        }
        val area = bounds.area
        if (area in 25.0..2500.0) score += 12
        else if (area in 12.0..5000.0) score += 4
        else score -= 15
        if (lineCount in 4..600) score += 8
        if (hasAxes) score += 8
        return score.coerceIn(10, 88)
    }

    private fun confidenceLabelOf(score: Int): String = when {
        score >= 78 -> "بالا"
        score >= 52 -> "متوسط"
        else -> "نیازمند بررسی"
    }

    private fun columnsOuterBounds(cols: List<CadColumnPoint>): RectBounds = RectBounds(
        minX = cols.minOf { it.x - it.widthM / 2.0 },
        maxX = cols.maxOf { it.x + it.widthM / 2.0 },
        minY = cols.minOf { it.y - it.depthM / 2.0 },
        maxY = cols.maxOf { it.y + it.depthM / 2.0 },
    )

    private fun toBoundsOption(key: String, labelFa: String, b: RectBounds): CadBoundsOption {
        val w = round2(b.width)
        val l = round2(b.height)
        return CadBoundsOption(
            key = key,
            labelFa = labelFa,
            widthM = w,
            lengthM = l,
            areaM2 = round2(w * l),
            minX = b.minX,
            maxX = b.maxX,
            minY = b.minY,
            maxY = b.maxY,
        )
    }

    /** Returns true only if candidate envelope tightly wraps the core building (rejects giant site/title borders). */
    private fun isPlausibleEnvelopeAround(envelope: RectBounds, core: RectBounds): Boolean {
        val maxExtraW = max(8.0, core.width * 0.75)
        val maxExtraH = max(8.0, core.height * 0.75)
        return envelope.width >= 2.0 &&
            envelope.height >= 2.0 &&
            envelope.width <= core.width + maxExtraW &&
            envelope.height <= core.height + maxExtraH
    }

    private fun boundsOverlapOrNear(a: RectBounds, b: RectBounds, margin: Double): Boolean {
        val ae = a.expand(margin)
        return ae.minX <= b.maxX && ae.maxX >= b.minX && ae.minY <= b.maxY && ae.maxY >= b.minY
    }

    private fun linesInsideTightMargin(lines: List<CadLine>, bounds: RectBounds, margin: Double): List<CadLine> {
        val box = bounds.expand(margin)
        return lines.filter { box.containsPoint(it.x1, it.y1) && box.containsPoint(it.x2, it.y2) }
    }

    private fun linesNearBounds(lines: List<CadLine>, bounds: RectBounds, margin: Double): List<CadLine> {
        val box = bounds.expand(margin)
        return lines.filter { box.containsPoint(it.x1, it.y1) && box.containsPoint(it.x2, it.y2) }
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

    private fun unionBounds(a: RectBounds, b: RectBounds): RectBounds = RectBounds(
        minX = min(a.minX, b.minX),
        maxX = max(a.maxX, b.maxX),
        minY = min(a.minY, b.minY),
        maxY = max(a.maxY, b.maxY),
    )

    private fun deduplicateColumns(cols: List<CadColumnPoint>, toleranceM: Double): List<CadColumnPoint> {
        val result = mutableListOf<CadColumnPoint>()
        for (c in cols) {
            val existingIdx = result.indexOfFirst { hypot(it.x - c.x, it.y - c.y) <= toleranceM }
            if (existingIdx < 0) {
                result.add(c)
            } else {
                // Prefer a column with a truly measured box size over a default 0.40 placeholder
                val existing = result[existingIdx]
                val existingMeasured = existing.label == "MEASURED" || existing.label == "RECT"
                val newMeasured = c.label == "MEASURED" || c.label == "RECT"
                if (newMeasured && !existingMeasured) {
                    result[existingIdx] = c
                }
            }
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

    private fun buildStatusMessage(
        isSample: Boolean,
        planW: Double,
        planL: Double,
        exactAreaM2: Double,
        colCount: Int,
        candidateCount: Int,
        areaSourceNote: String,
        confidenceLabel: String,
        isWarning: Boolean,
    ): String {
        if (isSample) {
            return "پلان نمونه DXF (۱ طبقه، دهانه ۲×۳، ابعاد دقیق X×Y = 10.0×15.0 m، ستون‌ها: ۱۲ عدد) بارگذاری شد."
        }
        return buildString {
            append("ابعاد تشخیص‌داده‌شده: X=${String.format(Locale.US, "%.2f", planW)}m × Y=${String.format(Locale.US, "%.2f", planL)}m")
            append(" (مساحت دقیق ${String.format(Locale.US, "%.2f", exactAreaM2)} m²)")
            if (colCount > 0) append(" | $colCount ستون")
            append(" | اطمینان: $confidenceLabel.")
            if (candidateCount >= 2) append(" ($candidateCount پلان مجزا در فایل یافت شد — می‌توانید پلان مورد نظر را انتخاب کنید.)")
            append(" روش: $areaSourceNote.")
            if (isWarning) append(" لطفاً واحد یا مبنای اندازه‌گیری را با دکمه‌های پایین بررسی کنید.")
        }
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
        val xs12 = listOf(0.2, 5.0, 9.8) // outer edge 0..10m
        val ys12 = listOf(0.2, 5.0, 10.0, 14.8) // outer edge 0..15m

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
}
