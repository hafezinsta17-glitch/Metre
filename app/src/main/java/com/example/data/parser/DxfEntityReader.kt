package com.example.data.parser

import com.example.data.model.CadColumnPoint
import com.example.data.model.CadLine
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal data class DxfPoint2D(val x: Double, val y: Double)

internal data class DxfRawDocument(
    val insUnits: Int,
    val entityCount: Int,
    val layers: List<String>,
    val lines: List<CadLine>,
    val columns: List<CadColumnPoint>,
    val rawColumnDims: List<Double>,
    val closedBoundaryPolygons: List<List<DxfPoint2D>>,
    val textLabels: List<String>,
)

/**
 * Low-level ASCII DXF reader with:
 * - UTF-8 (with BOM) and Windows-1256 (Persian ANSI AutoCAD) decoding.
 * - ModelSpace filtering (ignores PaperSpace code 67=1 & invisible code 60=1).
 * - Token-aware Persian/Arabic-normalized layer classification.
 * - Recursive BLOCK/INSERT expansion (base point, scale, rotation, nested blocks).
 * - Support for LINE, LWPOLYLINE (with bulge), POLYLINE/VERTEX, ARC, CIRCLE,
 *   SOLID/TRACE/3DFACE, HATCH boundary loops, INSERT, TEXT/MTEXT.
 * - Recovery of exploded 4-line rectangular columns on COLUMN layers.
 */
internal object DxfEntityReader {

    private const val MAX_EXPAND_DEPTH = 4
    private const val MAX_TOTAL_LINES = 60_000
    private const val MAX_TOTAL_COLUMNS = 4_000

    private data class DxfEntityRecord(
        val type: String,
        val pairs: List<Pair<Int, String>>,
        val polylineVertices: List<DxfPoint2D> = emptyList(),
    )

    private data class BlockDefinition(
        val name: String,
        val baseX: Double,
        val baseY: Double,
        val entities: List<DxfEntityRecord>,
    )

    private data class Transform2D(
        val tx: Double = 0.0,
        val ty: Double = 0.0,
        val sx: Double = 1.0,
        val sy: Double = 1.0,
        val rotRad: Double = 0.0,
        val baseX: Double = 0.0,
        val baseY: Double = 0.0,
    ) {
        fun apply(x: Double, y: Double): DxfPoint2D {
            val lx = (x - baseX) * sx
            val ly = (y - baseY) * sy
            if (rotRad == 0.0) {
                return DxfPoint2D(lx + tx, ly + ty)
            }
            val c = cos(rotRad)
            val s = sin(rotRad)
            return DxfPoint2D(
                lx * c - ly * s + tx,
                lx * s + ly * c + ty,
            )
        }

        fun compose(child: Transform2D): Transform2D {
            // Compose via explicit evaluation helper when nesting
            return child
        }
    }

    private val IGNORED_EXACT_TOKENS = setOf(
        "DIM", "DIMS", "DIMENSION", "DIMENSIONS", "TITLE", "TITLEBLOCK", "BORDER", "SHEET",
        "KADR", "KADRE", "CADRE", "CART", "CARTOUCHE", "LEGEND", "NOTE", "NOTES",
        "TABLE", "TAB", "ANNO", "ANNOT", "ANNOTATION", "TEXT", "TXT", "MTEXT",
        "DEFPOINTS", "VIEWPORT", "VPORT", "NORTH", "HATCH", "LEADER", "MLEADER",
        "STAMP", "LOGO", "SIGN", "SIGNATURE", "PLOT", "TAG", "LABEL", "SYMBOL",
        "FURN", "FURNITURE", "DOOR", "DOORS", "WINDOW", "WINDOWS", "WIN",
        "TREE", "TREES", "PLANT", "PLANTS", "CAR", "CARS", "ARROW", "ARROWS",
        "A0", "A1", "A2", "A3", "A4", "LAYOUT", "PRINT", "PAGE", "COVER",
        "DETAIL", "DETAILS", "DET", "SECTION", "SECTIONS", "SEC", "ELEV", "ELEVATION",
        "SCHED", "SCHEDULE", "REBAR", "BAR", "BARS", "STIR", "STIRRUP", "STIRRUPS",
        "LISTOFER", "FINISH", "TILE", "TILING", "HACHUR", "HASHOOR", "SANITARY",
        "TOILET", "WC", "KITCHEN", "CABINET", "BED", "SOFA", "ELEC", "MECH", "PLUMB",
        "HVAC", "DUCT", "PIPE", "SEWER", "LAMP", "SWITCH", "SOCKET",
        // Persian normalized tokens
        "کادر", "ابعاد", "اندازه", "جدول", "متن", "راهنما", "عنوان", "هاشور", "مقیاس",
        "توضیح", "توضیحات", "مبلمان", "درخت", "ماشین", "دیتیل", "جزئیات", "جزییات",
        "نما", "برش", "تیپ", "لیستوفر", "میلگرد", "خاموت", "پنجره", "درب", "در",
        "شماره", "کد", "نام", "برق", "مکانیک", "تاسیسات", "تاسیساتی", "لوله", "نازک",
        "سرامیک", "کاشی", "فرش", "پلاک", "مهر", "امضا", "شمال",
    )

    private val IGNORED_SUBSTRINGS = listOf(
        "DEFPOINTS", "TITLE", "VIEWPORT", "LEGEND", "BORDER", "HATCH", "ANNO",
        "FURN", "DIMENSION", "SCHEDULE", "LISTOFER", "DETAIL", "ELEVATION",
        "کادر", "جدول", "هاشور", "مبلمان", "توضیح", "لیستوفر", "دیتیل", "تاسیسات",
    )

    private val STRUCTURAL_QUALIFIERS = setOf(
        "S", "ST", "STR", "STRUCT", "STRUCTURAL", "SAZE", "SAZEH", "RC", "CONC", "CONCRETE", "STEEL", "سازه",
    )

    private val COLUMN_TOKENS = setOf(
        "COL", "COLS", "COLUMN", "COLUMNS", "STUN", "SOTOON", "SOTUN", "PILAR", "PILLAR", "PIER",
        "C", "CL", "ستون", "ستونها", "ستونگذاری",
    )

    private val BOUNDARY_TOKENS = setOf(
        "SLAB", "BOUNDARY", "BOUND", "PERIMETER", "OUTLINE", "ROOF", "FOOTPRINT",
        "EXTERIOR", "EXTERNAL", "CONTOUR", "LIMIT", "BORDERLINE", "ZIRBANA",
        "سقف", "دال", "زیربنا", "مساحت", "محیط", "مرز", "محدوده", "بنا", "بام",
    )

    private val BEAM_TOKENS = setOf(
        "BEAM", "BEAMS", "TIR", "TIE", "TIEBEAM", "GIRDER", "GIR", "JOIST", "TIRCHE",
        "B", "BM", "تیر", "تیرها", "تیرریزی", "تیرچه", "کلاف", "شناژرابط",
    )

    private val FOUND_TOKENS = setOf(
        "FOUND", "FOUNDATION", "FOOT", "FOOTING", "STRIP", "MAT", "RAFT", "SHENAJ", "PEY", "FND",
        "فونداسیون", "شناژ", "پی", "شالوده",
    )

    private val AXIS_TOKENS = setOf(
        "AXIS", "AXES", "GRID", "GRIDS", "AXE", "AX", "آکس", "اکس", "محور", "محورها",
    )

    private val WALL_TOKENS = setOf(
        "WALL", "WALLS", "DIVAR", "MASONRY", "SHEAR", "SWALL", "PARTITION", "ARCH", "EXT",
        "دیوار", "دیوارها", "برشی", "معماری", "تیغه", "پیرامونی",
    )

    private val NON_BOUNDARY_FLOOR_MODIFIERS = setOf(
        "FINISH", "TILE", "TILING", "HATCH", "NUM", "NUMBER", "LEVEL", "ELEV", "TAG", "LABEL", "TEXT", "TXT",
    )

    private val BLOCK_COLUMN_PREFIXES = listOf("COL", "STUN", "SOTOON", "SOTUN", "PILAR", "PIER", "ستون")

    fun read(bytes: ByteArray): DxfRawDocument {
        val text = decodeDxfText(bytes)
        val rawLines = text.lineSequence().map { it.trim() }.toList()
        val pairs = ArrayList<Pair<Int, String>>(rawLines.size / 2)

        var idx = 0
        while (idx + 1 < rawLines.size) {
            val code = rawLines[idx].toIntOrNull()
            if (code != null) {
                pairs.add(code to rawLines[idx + 1])
                idx += 2
            } else {
                idx += 1
            }
        }

        // Split top-level sections
        val insUnits = readInsUnits(pairs)
        val blocks = readBlocks(pairs)
        val modelEntities = readSectionEntities(pairs, "ENTITIES")

        val allLines = mutableListOf<CadLine>()
        val rawColumns = mutableListOf<CadColumnPoint>()
        val rawColumnDims = mutableListOf<Double>()
        val closedBoundaryPolygons = mutableListOf<List<DxfPoint2D>>()
        val layers = LinkedHashSet<String>()
        val textLabels = mutableListOf<String>()
        val columnLayerLines = mutableListOf<CadLine>()

        fun recordColumnBox(minX: Double, maxX: Double, minY: Double, maxY: Double, layer: String, label: String = "") {
            if (rawColumns.size >= MAX_TOTAL_COLUMNS) return
            val w = max(0.0, maxX - minX)
            val h = max(0.0, maxY - minY)
            if (w <= 0.0 || h <= 0.0) return
            val aspect = max(w, h) / min(w, h)
            // Reject obviously degenerate lines or huge non-column frames on a column layer
            if (aspect > 6.5) return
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

        fun recordPolyline(
            pts: List<DxfPoint2D>,
            isClosedFlag: Boolean,
            layer: String,
            kind: String,
            treatAsColumn: Boolean,
        ) {
            if (pts.size < 2 || kind == "IGNORED") return
            val maxCoordSpan = max(
                pts.maxOf { it.x } - pts.minOf { it.x },
                pts.maxOf { it.y } - pts.minOf { it.y },
            )
            val tol = max(1e-3, maxCoordSpan * 1e-3)
            val isGeomClosed = pts.size >= 4 && hypot(pts.first().x - pts.last().x, pts.first().y - pts.last().y) <= tol
            val isClosed = isClosedFlag || isGeomClosed
            val cleanPts = if (isGeomClosed) pts.dropLast(1) else pts
            if (cleanPts.size < 2) return

            if (allLines.size < MAX_TOTAL_LINES) {
                for (k in 0 until cleanPts.size - 1) {
                    val ln = CadLine(cleanPts[k].x, cleanPts[k].y, cleanPts[k + 1].x, cleanPts[k + 1].y, layer, kind)
                    allLines.add(ln)
                    if (kind == "COLUMN") columnLayerLines.add(ln)
                }
                if (isClosed && cleanPts.size >= 3) {
                    val ln = CadLine(cleanPts.last().x, cleanPts.last().y, cleanPts.first().x, cleanPts.first().y, layer, kind)
                    allLines.add(ln)
                    if (kind == "COLUMN") columnLayerLines.add(ln)
                }
            }

            if (isClosed && cleanPts.size >= 3) {
                if (treatAsColumn || kind == "COLUMN") {
                    recordColumnBox(
                        minX = cleanPts.minOf { it.x },
                        maxX = cleanPts.maxOf { it.x },
                        minY = cleanPts.minOf { it.y },
                        maxY = cleanPts.maxOf { it.y },
                        layer = layer,
                    )
                } else if (kind == "BOUNDARY") {
                    closedBoundaryPolygons.add(cleanPts)
                }
            }
        }

        fun transformPoint(stack: List<Transform2D>, x: Double, y: Double): DxfPoint2D {
            var p = DxfPoint2D(x, y)
            for (idxT in stack.lastIndex downTo 0) {
                p = stack[idxT].apply(p.x, p.y)
            }
            return p
        }

        fun approximateScale(stack: List<Transform2D>): Pair<Double, Double> {
            var sx = 1.0
            var sy = 1.0
            for (t in stack) {
                sx *= abs(t.sx)
                sy *= abs(t.sy)
            }
            return sx to sy
        }

        fun totalRotationRad(stack: List<Transform2D>): Double = stack.sumOf { it.rotRad }

        fun processEntity(
            entity: DxfEntityRecord,
            inheritedLayer: String?,
            transforms: List<Transform2D>,
            depth: Int,
            insideColumnBlock: Boolean,
        ) {
            if (depth > MAX_EXPAND_DEPTH) return
            if (allLines.size >= MAX_TOTAL_LINES && rawColumns.size >= MAX_TOTAL_COLUMNS) return

            // Skip PaperSpace entities (67 == 1) and invisible entities (60 == 1) at top level
            val paperSpaceFlag = entity.pairs.firstOrNull { it.first == 67 }?.second?.toIntOrNull() ?: 0
            if (depth == 0 && paperSpaceFlag == 1) return
            val invisibleFlag = entity.pairs.firstOrNull { it.first == 60 }?.second?.toIntOrNull() ?: 0
            if (invisibleFlag == 1) return

            val rawLayer = entity.pairs.firstOrNull { it.first == 8 }?.second ?: "0"
            // AutoCAD layer "0" inside a block inherits the INSERT's layer
            val effectiveLayer = if (rawLayer == "0" && !inheritedLayer.isNullOrBlank()) inheritedLayer else rawLayer
            layers.add(effectiveLayer)
            val lineKind = classifyLayer(effectiveLayer)

            when (entity.type) {
                "LINE" -> {
                    if (lineKind == "IGNORED" && !insideColumnBlock) return
                    val x1 = entity.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: return
                    val y1 = entity.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: return
                    val x2 = entity.pairs.firstOrNull { it.first == 11 }?.second?.toDoubleOrNull() ?: return
                    val y2 = entity.pairs.firstOrNull { it.first == 21 }?.second?.toDoubleOrNull() ?: return
                    val p1 = transformPoint(transforms, x1, y1)
                    val p2 = transformPoint(transforms, x2, y2)
                    val kind = if (insideColumnBlock) "COLUMN" else lineKind
                    val ln = CadLine(p1.x, p1.y, p2.x, p2.y, effectiveLayer, kind)
                    if (allLines.size < MAX_TOTAL_LINES) allLines.add(ln)
                    if (kind == "COLUMN") columnLayerLines.add(ln)
                }

                "LWPOLYLINE" -> {
                    if (lineKind == "IGNORED" && !insideColumnBlock) return
                    val pts = extractLwPolylinePoints(entity.pairs)
                    val isClosed = ((entity.pairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
                    val transformed = pts.map { transformPoint(transforms, it.x, it.y) }
                    val kind = if (insideColumnBlock) "COLUMN" else lineKind
                    recordPolyline(transformed, isClosed, effectiveLayer, kind, insideColumnBlock)
                }

                "POLYLINE" -> {
                    if (lineKind == "IGNORED" && !insideColumnBlock) return
                    val isClosed = ((entity.pairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
                    val transformed = entity.polylineVertices.map { transformPoint(transforms, it.x, it.y) }
                    val kind = if (insideColumnBlock) "COLUMN" else lineKind
                    recordPolyline(transformed, isClosed, effectiveLayer, kind, insideColumnBlock)
                }

                "SOLID", "TRACE", "3DFACE" -> {
                    if (lineKind == "IGNORED" && !insideColumnBlock) return
                    val rawPts = extractCornerPoints(entity.pairs)
                    if (rawPts.size < 3) return
                    val tPts = rawPts.map { transformPoint(transforms, it.x, it.y) }
                    if (lineKind == "COLUMN" || insideColumnBlock) {
                        recordColumnBox(
                            tPts.minOf { it.x }, tPts.maxOf { it.x },
                            tPts.minOf { it.y }, tPts.maxOf { it.y },
                            effectiveLayer,
                        )
                    }
                }

                "CIRCLE" -> {
                    if (lineKind == "IGNORED" && !insideColumnBlock) return
                    val cx = entity.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: return
                    val cy = entity.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: return
                    val r = entity.pairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull() ?: return
                    if (r <= 0.0) return
                    val (sx, sy) = approximateScale(transforms)
                    val center = transformPoint(transforms, cx, cy)
                    val rx = r * sx
                    val ry = r * sy
                    if (lineKind == "COLUMN" || insideColumnBlock) {
                        recordColumnBox(center.x - rx, center.x + rx, center.y - ry, center.y + ry, effectiveLayer)
                    }
                }

                "ARC" -> {
                    if (lineKind == "IGNORED" || lineKind == "AXIS") return
                    val cx = entity.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: return
                    val cy = entity.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: return
                    val r = entity.pairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull() ?: return
                    val aStart = entity.pairs.firstOrNull { it.first == 50 }?.second?.toDoubleOrNull() ?: return
                    val aEnd = entity.pairs.firstOrNull { it.first == 51 }?.second?.toDoubleOrNull() ?: return
                    if (r <= 0.0 || allLines.size >= MAX_TOTAL_LINES) return
                    val pts = sampleArcPoints(cx, cy, r, aStart, aEnd).map { transformPoint(transforms, it.x, it.y) }
                    for (k in 0 until pts.size - 1) {
                        allLines.add(CadLine(pts[k].x, pts[k].y, pts[k + 1].x, pts[k + 1].y, effectiveLayer, lineKind))
                    }
                }

                "HATCH" -> {
                    if (lineKind != "COLUMN" && lineKind != "BOUNDARY" && !insideColumnBlock) return
                    val loops = extractHatchLoops(entity.pairs)
                    for (loop in loops) {
                        if (loop.size < 3) continue
                        val tPts = loop.map { transformPoint(transforms, it.x, it.y) }
                        if (lineKind == "COLUMN" || insideColumnBlock) {
                            recordColumnBox(
                                tPts.minOf { it.x }, tPts.maxOf { it.x },
                                tPts.minOf { it.y }, tPts.maxOf { it.y },
                                effectiveLayer,
                            )
                        } else if (lineKind == "BOUNDARY") {
                            closedBoundaryPolygons.add(tPts)
                            if (allLines.size < MAX_TOTAL_LINES) {
                                for (k in tPts.indices) {
                                    val a = tPts[k]
                                    val b = tPts[(k + 1) % tPts.size]
                                    allLines.add(CadLine(a.x, a.y, b.x, b.y, effectiveLayer, lineKind))
                                }
                            }
                        }
                    }
                }

                "INSERT" -> {
                    val blockNameRaw = entity.pairs.firstOrNull { it.first == 2 }?.second.orEmpty()
                    val blockKey = blockNameRaw.uppercase(Locale.ROOT)
                    if (blockKey.startsWith("*D") || blockKey.startsWith("*X") || blockKey.startsWith("*PAPER")) {
                        // Dimension / hatch anonymous blocks are not floor geometry
                        return
                    }
                    if (lineKind == "IGNORED" && !isColumnBlockName(blockKey)) return

                    val tx = entity.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: return
                    val ty = entity.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: return
                    val sx = entity.pairs.firstOrNull { it.first == 41 }?.second?.toDoubleOrNull()?.takeIf { abs(it) > 1e-6 } ?: 1.0
                    val sy = entity.pairs.firstOrNull { it.first == 42 }?.second?.toDoubleOrNull()?.takeIf { abs(it) > 1e-6 } ?: 1.0
                    val rotDeg = entity.pairs.firstOrNull { it.first == 50 }?.second?.toDoubleOrNull() ?: 0.0
                    val isColInsert = lineKind == "COLUMN" || isColumnBlockName(blockKey)

                    val blockDef = blocks[blockKey]
                    if (isColInsert) {
                        if (blockDef != null) {
                            val localBounds = computeBlockGeometryBounds(blockDef, blocks, 0)
                            if (localBounds != null) {
                                val nextTransforms = transforms + Transform2D(
                                    tx = tx,
                                    ty = ty,
                                    sx = sx,
                                    sy = sy,
                                    rotRad = rotDeg * PI / 180.0,
                                    baseX = blockDef.baseX,
                                    baseY = blockDef.baseY,
                                )
                                val corners = listOf(
                                    transformPoint(nextTransforms, localBounds.minX, localBounds.minY),
                                    transformPoint(nextTransforms, localBounds.maxX, localBounds.minY),
                                    transformPoint(nextTransforms, localBounds.maxX, localBounds.maxY),
                                    transformPoint(nextTransforms, localBounds.minX, localBounds.maxY),
                                )
                                recordColumnBox(
                                    corners.minOf { it.x }, corners.maxOf { it.x },
                                    corners.minOf { it.y }, corners.maxOf { it.y },
                                    effectiveLayer,
                                    blockKey,
                                )
                                return
                            }
                        }
                        // Unknown block definition: keep center point with 0 size (fallback sized later)
                        if (rawColumns.size < MAX_TOTAL_COLUMNS) {
                            val center = transformPoint(transforms, tx, ty)
                            rawColumns.add(CadColumnPoint(center.x, center.y, 0.0, 0.0, effectiveLayer, blockKey))
                        }
                        return
                    }

                    // Non-column INSERT: expand entire structural/floor block recursively!
                    if (blockDef != null && depth < MAX_EXPAND_DEPTH) {
                        // Support MINSERT array counts (70=cols, 71=rows, 44=colSpacing, 45=rowSpacing)
                        val colsCount = (entity.pairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 1).coerceIn(1, 20)
                        val rowsCount = (entity.pairs.firstOrNull { it.first == 71 }?.second?.toIntOrNull() ?: 1).coerceIn(1, 20)
                        val colStep = entity.pairs.firstOrNull { it.first == 44 }?.second?.toDoubleOrNull() ?: 0.0
                        val rowStep = entity.pairs.firstOrNull { it.first == 45 }?.second?.toDoubleOrNull() ?: 0.0
                        val baseRot = rotDeg * PI / 180.0
                        val cosR = cos(baseRot)
                        val sinR = sin(baseRot)

                        for (r in 0 until rowsCount) {
                            for (c in 0 until colsCount) {
                                val ox = c * colStep
                                val oy = r * rowStep
                                val itx = tx + (ox * cosR - oy * sinR)
                                val ity = ty + (ox * sinR + oy * cosR)
                                val nextTransforms = transforms + Transform2D(
                                    tx = itx,
                                    ty = ity,
                                    sx = sx,
                                    sy = sy,
                                    rotRad = baseRot,
                                    baseX = blockDef.baseX,
                                    baseY = blockDef.baseY,
                                )
                                for (child in blockDef.entities) {
                                    processEntity(child, effectiveLayer, nextTransforms, depth + 1, false)
                                }
                            }
                        }
                    }
                }

                "TEXT", "MTEXT" -> {
                    val rawStr = entity.pairs.firstOrNull { it.first == 1 }?.second ?: return
                    val clean = cleanMText(rawStr)
                    if (clean.isNotBlank() && textLabels.size < 24) {
                        textLabels.add(clean.take(22))
                    }
                }
            }
            @Suppress("UNUSED_VARIABLE")
            val _unusedRot = totalRotationRad(transforms)
        }

        for (entity in modelEntities) {
            processEntity(entity, null, emptyList(), 0, false)
        }

        // Recover exploded 4-line rectangular columns on COLUMN layers if few/no polyline columns were found
        if (columnLayerLines.size >= 4) {
            val recovered = recoverExplodedColumnRectangles(columnLayerLines)
            for (rect in recovered) {
                val (minX, maxX, minY, maxY, layer) = rect
                val cx = (minX + maxX) / 2.0
                val cy = (minY + maxY) / 2.0
                val w = maxX - minX
                val h = maxY - minY
                val tol = max(w, h) * 0.45
                val alreadyExists = rawColumns.any { hypot(it.x - cx, it.y - cy) <= tol }
                if (!alreadyExists) {
                    recordColumnBox(minX, maxX, minY, maxY, layer, "RECT")
                }
            }
        }

        return DxfRawDocument(
            insUnits = insUnits,
            entityCount = modelEntities.size,
            layers = layers.toList(),
            lines = allLines,
            columns = rawColumns,
            rawColumnDims = rawColumnDims,
            closedBoundaryPolygons = closedBoundaryPolygons,
            textLabels = textLabels,
        )
    }

    private data class Rect5(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double, val layer: String)

    private fun recoverExplodedColumnRectangles(colLines: List<CadLine>): List<Rect5> {
        if (colLines.size < 4 || colLines.size > 4000) return emptyList()
        // Quantize endpoints relative to median segment length so cm/mm/m drawings all snap cleanly
        val lens = colLines.map { hypot(it.x2 - it.x1, it.y2 - it.y1) }.filter { it > 1e-4 }.sorted()
        if (lens.isEmpty()) return emptyList()
        val medLen = lens[lens.size / 2]
        val snapTol = max(1e-3, medLen * 0.08)

        fun keyOf(x: Double, y: Double): Pair<Long, Long> {
            return (Math.round(x / snapTol)) to (Math.round(y / snapTol))
        }

        val adjacency = HashMap<Pair<Long, Long>, MutableList<Int>>()
        val endpoints = ArrayList<Pair<Pair<Long, Long>, Pair<Long, Long>>>(colLines.size)
        for ((idx, ln) in colLines.withIndex()) {
            val k1 = keyOf(ln.x1, ln.y1)
            val k2 = keyOf(ln.x2, ln.y2)
            endpoints.add(k1 to k2)
            if (k1 != k2) {
                adjacency.getOrPut(k1) { mutableListOf() }.add(idx)
                adjacency.getOrPut(k2) { mutableListOf() }.add(idx)
            }
        }

        val visited = BooleanArray(colLines.size)
        val found = mutableListOf<Rect5>()
        for (start in colLines.indices) {
            if (visited[start]) continue
            val compLines = mutableListOf<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(start)
            visited[start] = true
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                compLines.add(curr)
                val (a, b) = endpoints[curr]
                adjacency[a]?.forEach { nxt ->
                    if (!visited[nxt]) {
                        visited[nxt] = true
                        queue.add(nxt)
                    }
                }
                adjacency[b]?.forEach { nxt ->
                    if (!visited[nxt]) {
                        visited[nxt] = true
                        queue.add(nxt)
                    }
                }
            }
            if (compLines.size == 4) {
                val degree = HashMap<Pair<Long, Long>, Int>()
                var minX = Double.POSITIVE_INFINITY
                var maxX = Double.NEGATIVE_INFINITY
                var minY = Double.POSITIVE_INFINITY
                var maxY = Double.NEGATIVE_INFINITY
                for (li in compLines) {
                    val (a, b) = endpoints[li]
                    degree[a] = (degree[a] ?: 0) + 1
                    degree[b] = (degree[b] ?: 0) + 1
                    val l = colLines[li]
                    minX = min(minX, min(l.x1, l.x2))
                    maxX = max(maxX, max(l.x1, l.x2))
                    minY = min(minY, min(l.y1, l.y2))
                    maxY = max(maxY, max(l.y1, l.y2))
                }
                if (degree.size == 4 && degree.values.all { it == 2 }) {
                    val w = maxX - minX
                    val h = maxY - minY
                    if (w > 0.0 && h > 0.0 && max(w, h) / min(w, h) <= 6.0) {
                        found.add(Rect5(minX, maxX, minY, maxY, colLines[compLines.first()].layer))
                    }
                }
            }
        }
        return found
    }

    private data class LocalBox(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double)

    private fun computeBlockGeometryBounds(
        block: BlockDefinition,
        allBlocks: Map<String, BlockDefinition>,
        depth: Int,
    ): LocalBox? {
        if (depth > 3) return null
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY

        fun include(x: Double, y: Double) {
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }

        for (e in block.entities) {
            val inv = e.pairs.firstOrNull { it.first == 60 }?.second?.toIntOrNull() ?: 0
            if (inv == 1) continue
            when (e.type) {
                "LINE" -> {
                    val x1 = e.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull()
                    val y1 = e.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull()
                    val x2 = e.pairs.firstOrNull { it.first == 11 }?.second?.toDoubleOrNull()
                    val y2 = e.pairs.firstOrNull { it.first == 21 }?.second?.toDoubleOrNull()
                    if (x1 != null && y1 != null) include(x1, y1)
                    if (x2 != null && y2 != null) include(x2, y2)
                }
                "LWPOLYLINE" -> extractLwPolylinePoints(e.pairs).forEach { include(it.x, it.y) }
                "POLYLINE" -> e.polylineVertices.forEach { include(it.x, it.y) }
                "SOLID", "TRACE", "3DFACE" -> extractCornerPoints(e.pairs).forEach { include(it.x, it.y) }
                "CIRCLE" -> {
                    val cx = e.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull()
                    val cy = e.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull()
                    val r = e.pairs.firstOrNull { it.first == 40 }?.second?.toDoubleOrNull()
                    if (cx != null && cy != null && r != null && r > 0.0) {
                        include(cx - r, cy - r)
                        include(cx + r, cy + r)
                    }
                }
                "HATCH" -> extractHatchLoops(e.pairs).flatten().forEach { include(it.x, it.y) }
                "INSERT" -> {
                    val bName = e.pairs.firstOrNull { it.first == 2 }?.second.orEmpty().uppercase(Locale.ROOT)
                    val child = allBlocks[bName] ?: continue
                    val cb = computeBlockGeometryBounds(child, allBlocks, depth + 1) ?: continue
                    val tx = e.pairs.firstOrNull { it.first == 10 }?.second?.toDoubleOrNull() ?: 0.0
                    val ty = e.pairs.firstOrNull { it.first == 20 }?.second?.toDoubleOrNull() ?: 0.0
                    val sx = e.pairs.firstOrNull { it.first == 41 }?.second?.toDoubleOrNull() ?: 1.0
                    val sy = e.pairs.firstOrNull { it.first == 42 }?.second?.toDoubleOrNull() ?: 1.0
                    val rot = (e.pairs.firstOrNull { it.first == 50 }?.second?.toDoubleOrNull() ?: 0.0) * PI / 180.0
                    val tf = Transform2D(tx, ty, sx, sy, rot, child.baseX, child.baseY)
                    listOf(
                        tf.apply(cb.minX, cb.minY),
                        tf.apply(cb.maxX, cb.minY),
                        tf.apply(cb.maxX, cb.maxY),
                        tf.apply(cb.minX, cb.maxY),
                    ).forEach { include(it.x, it.y) }
                }
            }
        }
        return if (minX.isFinite() && maxX > minX && maxY > minY) {
            LocalBox(minX, maxX, minY, maxY)
        } else null
    }

    private fun readInsUnits(pairs: List<Pair<Int, String>>): Int {
        var insUnits = 0
        var inHeader = false
        var waitingInsUnits = false
        for ((code, value) in pairs) {
            if (code == 2 && value.equals("HEADER", ignoreCase = true)) {
                inHeader = true
            } else if (code == 0 && value.equals("ENDSEC", ignoreCase = true) && inHeader) {
                break
            }
            if (inHeader) {
                if (code == 9 && value == "\$INSUNITS") waitingInsUnits = true
                else if (waitingInsUnits && code == 70) {
                    insUnits = value.toIntOrNull() ?: 0
                    waitingInsUnits = false
                }
            }
        }
        return insUnits
    }

    private fun readBlocks(pairs: List<Pair<Int, String>>): Map<String, BlockDefinition> {
        val result = mutableMapOf<String, BlockDefinition>()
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
                var baseX = 0.0
                var baseY = 0.0
                i++
                while (i < pairs.size && pairs[i].first != 0) {
                    when (pairs[i].first) {
                        2 -> if (blockName.isBlank()) blockName = pairs[i].second.uppercase(Locale.ROOT)
                        10 -> baseX = pairs[i].second.toDoubleOrNull() ?: 0.0
                        20 -> baseY = pairs[i].second.toDoubleOrNull() ?: 0.0
                    }
                    i++
                }
                val entities = mutableListOf<DxfEntityRecord>()
                while (i < pairs.size) {
                    if (pairs[i].first == 0) {
                        val entType = pairs[i].second.uppercase(Locale.ROOT)
                        if (entType == "ENDBLK") {
                            i++
                            while (i < pairs.size && pairs[i].first != 0) i++
                            break
                        }
                        val (rec, nextIdx) = consumeEntityRecord(pairs, i)
                        entities.add(rec)
                        i = nextIdx
                    } else {
                        i++
                    }
                }
                if (blockName.isNotBlank() && !blockName.startsWith("*D") && !blockName.startsWith("*PAPER")) {
                    result[blockName] = BlockDefinition(blockName, baseX, baseY, entities)
                }
            } else {
                i++
            }
        }
        return result
    }

    private fun readSectionEntities(pairs: List<Pair<Int, String>>, sectionName: String): List<DxfEntityRecord> {
        val entities = mutableListOf<DxfEntityRecord>()
        var inSec = false
        var i = 0
        while (i < pairs.size) {
            val (c, v) = pairs[i]
            if (c == 2 && v.equals(sectionName, ignoreCase = true)) {
                inSec = true
                i++
                continue
            }
            if (inSec && c == 0 && v.equals("ENDSEC", ignoreCase = true)) break
            if (!inSec) {
                i++
                continue
            }
            if (c == 0) {
                val (rec, nextIdx) = consumeEntityRecord(pairs, i)
                entities.add(rec)
                i = nextIdx
            } else {
                i++
            }
        }
        return entities
    }

    private fun consumeEntityRecord(pairs: List<Pair<Int, String>>, startIdx: Int): Pair<DxfEntityRecord, Int> {
        val type = pairs[startIdx].second.uppercase(Locale.ROOT)
        val ePairs = mutableListOf<Pair<Int, String>>()
        var i = startIdx + 1
        while (i < pairs.size && pairs[i].first != 0) {
            ePairs.add(pairs[i])
            i++
        }
        val verts = mutableListOf<DxfPoint2D>()
        if (type == "POLYLINE") {
            while (i < pairs.size) {
                if (pairs[i].first == 0) {
                    val subType = pairs[i].second.uppercase(Locale.ROOT)
                    if (subType == "VERTEX") {
                        var j = i + 1
                        var vx: Double? = null
                        var vy: Double? = null
                        while (j < pairs.size && pairs[j].first != 0) {
                            when (pairs[j].first) {
                                10 -> vx = pairs[j].second.toDoubleOrNull()
                                20 -> vy = pairs[j].second.toDoubleOrNull()
                            }
                            j++
                        }
                        if (vx != null && vy != null) verts.add(DxfPoint2D(vx, vy))
                        i = j
                    } else if (subType == "SEQEND") {
                        i++
                        while (i < pairs.size && pairs[i].first != 0) i++
                        break
                    } else {
                        break
                    }
                } else {
                    i++
                }
            }
        }
        return DxfEntityRecord(type, ePairs, verts) to i
    }

    private fun extractLwPolylinePoints(entityPairs: List<Pair<Int, String>>): List<DxfPoint2D> {
        val rawVerts = mutableListOf<Triple<Double, Double, Double>>() // x, y, bulge
        var pendingX: Double? = null
        var pendingY: Double? = null
        var pendingBulge = 0.0

        fun flush() {
            val x = pendingX
            val y = pendingY
            if (x != null && y != null) {
                rawVerts.add(Triple(x, y, pendingBulge))
                pendingX = null
                pendingY = null
                pendingBulge = 0.0
            }
        }

        for ((c, v) in entityPairs) {
            when (c) {
                10 -> {
                    flush()
                    pendingX = v.toDoubleOrNull()
                }
                20 -> pendingY = v.toDoubleOrNull()
                42 -> pendingBulge = v.toDoubleOrNull() ?: 0.0
            }
        }
        flush()

        if (rawVerts.size < 2) return rawVerts.map { DxfPoint2D(it.first, it.second) }

        val isClosed = ((entityPairs.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) == 1
        val out = mutableListOf<DxfPoint2D>()
        val segCount = if (isClosed) rawVerts.size else rawVerts.size - 1
        for (idx in 0 until segCount) {
            val (x1, y1, bulge) = rawVerts[idx]
            val (x2, y2, _) = rawVerts[(idx + 1) % rawVerts.size]
            out.add(DxfPoint2D(x1, y1))
            if (abs(bulge) > 0.02) {
                out.addAll(sampleBulgeArcMidpoints(x1, y1, x2, y2, bulge))
            }
        }
        if (!isClosed) {
            val last = rawVerts.last()
            out.add(DxfPoint2D(last.first, last.second))
        }
        return out
    }

    private fun sampleBulgeArcMidpoints(x1: Double, y1: Double, x2: Double, y2: Double, bulge: Double): List<DxfPoint2D> {
        val dx = x2 - x1
        val dy = y2 - y1
        val chord = hypot(dx, dy)
        if (chord < 1e-6) return emptyList()
        val theta = 4.0 * kotlin.math.atan(bulge)
        val sinHalf = sin(abs(theta) / 2.0)
        if (sinHalf < 1e-5) return emptyList()
        val radius = chord / (2.0 * sinHalf)
        val midX = (x1 + x2) / 2.0
        val midY = (y1 + y2) / 2.0
        val h = radius * cos(theta / 2.0) * (if (bulge >= 0) 1.0 else -1.0)
        val nx = -dy / chord
        val ny = dx / chord
        val cx = midX + nx * h
        val cy = midY + ny * h
        val a1 = atan2(y1 - cy, x1 - cx)
        val steps = 6
        return (1 until steps).map { s ->
            val a = a1 + theta * (s.toDouble() / steps.toDouble())
            DxfPoint2D(cx + radius * cos(a), cy + radius * sin(a))
        }
    }

    private fun sampleArcPoints(cx: Double, cy: Double, r: Double, startDeg: Double, endDeg: Double): List<DxfPoint2D> {
        var sweep = endDeg - startDeg
        if (sweep <= 0.0) sweep += 360.0
        val steps = max(4, (sweep / 22.5).toInt().coerceAtMost(16))
        return (0..steps).map { s ->
            val rad = (startDeg + sweep * s / steps) * PI / 180.0
            DxfPoint2D(cx + r * cos(rad), cy + r * sin(rad))
        }
    }

    private fun extractCornerPoints(entityPairs: List<Pair<Int, String>>): List<DxfPoint2D> {
        val xs = HashMap<Int, Double>()
        val ys = HashMap<Int, Double>()
        for ((c, v) in entityPairs) {
            when (c) {
                10, 11, 12, 13 -> v.toDoubleOrNull()?.let { xs[c - 10] = it }
                20, 21, 22, 23 -> v.toDoubleOrNull()?.let { ys[c - 20] = it }
            }
        }
        return (0..3).mapNotNull { idx ->
            val x = xs[idx]
            val y = ys[idx]
            if (x != null && y != null) DxfPoint2D(x, y) else null
        }
    }

    private fun extractHatchLoops(entityPairs: List<Pair<Int, String>>): List<List<DxfPoint2D>> {
        val loops = mutableListOf<List<DxfPoint2D>>()
        var i = 0
        while (i < entityPairs.size) {
            val (c, v) = entityPairs[i]
            if (c == 92) {
                val pathType = v.toIntOrNull() ?: 0
                val isPolyline = (pathType and 2) != 0
                val pts = mutableListOf<DxfPoint2D>()
                var pendingX: Double? = null
                i++
                if (isPolyline) {
                    var vertexCount = 0
                    while (i < entityPairs.size && entityPairs[i].first != 92 && entityPairs[i].first != 75) {
                        val (pc, pv) = entityPairs[i]
                        when (pc) {
                            93 -> vertexCount = pv.toIntOrNull() ?: 0
                            10 -> pendingX = pv.toDoubleOrNull()
                            20 -> {
                                val y = pv.toDoubleOrNull()
                                val x = pendingX
                                if (x != null && y != null) {
                                    pts.add(DxfPoint2D(x, y))
                                    pendingX = null
                                }
                                if (vertexCount > 0 && pts.size >= vertexCount) {
                                    i++
                                    break
                                }
                            }
                            97 -> break
                        }
                        i++
                    }
                } else {
                    while (i < entityPairs.size && entityPairs[i].first != 92 && entityPairs[i].first != 75 && entityPairs[i].first != 97) {
                        val (pc, pv) = entityPairs[i]
                        when (pc) {
                            10, 11 -> pendingX = pv.toDoubleOrNull()
                            20, 21 -> {
                                val y = pv.toDoubleOrNull()
                                val x = pendingX
                                if (x != null && y != null) {
                                    pts.add(DxfPoint2D(x, y))
                                    pendingX = null
                                }
                            }
                        }
                        i++
                    }
                }
                if (pts.size >= 3) loops.add(pts)
            } else {
                i++
            }
        }
        return loops
    }

    private fun isColumnBlockName(blockKey: String): Boolean {
        val norm = normalizeLayer(blockKey)
        val tokens = tokenize(norm)
        if (tokens.any { it in COLUMN_TOKENS }) return true
        return BLOCK_COLUMN_PREFIXES.any { norm.startsWith(it) } ||
            Regex("^C\\d{1,3}$").matches(norm)
    }

    internal fun classifyLayer(layer: String): String {
        val norm = normalizeLayer(layer)
        val tokens = tokenize(norm)
        val isStructural = tokens.any { it in STRUCTURAL_QUALIFIERS }

        if (tokens.any { it in IGNORED_EXACT_TOKENS }) {
            // Allow structural frame/column exceptions only if explicitly not detail/dim/text
            val hardIgnored = setOf("DIM", "DIMS", "DIMENSION", "TEXT", "TXT", "MTEXT", "TITLE", "BORDER", "SHEET", "KADR", "TABLE", "LEGEND", "HATCH", "DEFPOINTS", "VIEWPORT", "FURN", "FURNITURE", "DOOR", "WINDOW", "WIN", "DETAIL", "DET", "SECTION", "SEC", "ELEV", "ELEVATION", "SCHEDULE", "SCHED", "REBAR", "LISTOFER", "کادر", "ابعاد", "جدول", "متن", "هاشور", "دیتیل", "جزئیات", "نما", "برش")
            if (tokens.any { it in hardIgnored } || !isStructural) {
                return "IGNORED"
            }
        }
        if (IGNORED_SUBSTRINGS.any { norm.contains(it) }) return "IGNORED"
        if ("FRAME" in tokens && !isStructural) return "IGNORED"

        // Column check (strict tokens or prefix like COL1, C1, STUN1 — never matches "ARC-WALL"!)
        val hasColToken = tokens.any { it in COLUMN_TOKENS } ||
            tokens.any { Regex("^(COL|STUN|SOTOON|SOTUN)\\d*$").matches(it) } ||
            tokens.any { Regex("^C\\d{1,2}$").matches(it) }
        if (hasColToken) return "COLUMN"

        // Boundary check (avoid FLOOR_FINISH etc.)
        val hasFloor = ("FLOOR" in tokens || "طبقه" in tokens) && tokens.none { it in NON_BOUNDARY_FLOOR_MODIFIERS }
        if (tokens.any { it in BOUNDARY_TOKENS } || hasFloor) return "BOUNDARY"

        // Beam check
        val hasBeamToken = tokens.any { it in BEAM_TOKENS } ||
            tokens.any { Regex("^(BEAM|TIR|BM)\\d*$").matches(it) } ||
            tokens.any { Regex("^B\\d{1,2}$").matches(it) }
        if (hasBeamToken) return "BEAM"

        // Foundation check
        if (tokens.any { it in FOUND_TOKENS }) return "FOUNDATION"

        // Axis/grid check
        if (tokens.any { it in AXIS_TOKENS }) return "AXIS"

        // Wall check
        if (tokens.any { it in WALL_TOKENS }) return "WALL"

        return "LINE"
    }

    private fun normalizeLayer(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.uppercase(Locale.ROOT)) {
            when (ch) {
                'ي', 'ى', 'ئ' -> sb.append('ی')
                'ك' -> sb.append('ک')
                'ة' -> sb.append('ه')
                'أ', 'إ', 'آ' -> sb.append('ا')
                '\u200C', '\u200F', '\u200E' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun tokenize(normalized: String): Set<String> {
        return normalized
            .split(Regex("[\\s_\\-./\\\\:|(),\\[\\]]+"))
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun cleanMText(raw: String): String {
        return raw
            .replace(Regex("\\\\[A-Za-z][^;]*;"), "")
            .replace("\\P", " ")
            .replace("{", "")
            .replace("}", "")
            .trim()
    }

    private fun decodeDxfText(bytes: ByteArray): String {
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        if (hasUtf8Bom) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            runCatching { String(bytes, Charset.forName("windows-1256")) }
                .getOrElse { String(bytes, Charsets.ISO_8859_1) }
        }
    }
}
