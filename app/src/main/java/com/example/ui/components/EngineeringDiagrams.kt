package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CadColumnPoint
import com.example.data.model.CadLine
import com.example.data.model.ColumnStirrupLayout
import com.example.data.model.RebarShapeType
import com.example.data.model.StructuralParams
import com.example.ui.theme.BlueprintAxisCyan
import com.example.ui.theme.BlueprintBeamStroke
import com.example.ui.theme.BlueprintCanvasBg
import com.example.ui.theme.BlueprintColumnFill
import com.example.ui.theme.BlueprintFoundationStroke
import com.example.ui.theme.BlueprintGridMajor
import com.example.ui.theme.BlueprintGridMinor
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive zoomable & pannable architectural blueprint Canvas displaying either
 * parsed DXF entities or the parametric structural grid derived from manual inputs.
 */
@Composable
fun CadPlanPreviewCanvas(
    lines: List<CadLine>,
    columns: List<CadColumnPoint>,
    titleBadge: String,
    widthLabel: String,
    lengthLabel: String,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = BlueprintCanvasBg,
        border = BorderStroke(1.dp, BlueprintGridMajor),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A101C))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LtrMonoText(
                    text = titleBadge,
                    style = MonoLabelStyle,
                    color = BlueprintAxisCyan,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LtrMonoText(
                        text = "$widthLabel × $lengthLabel m",
                        style = MonoLabelStyle,
                        color = Color(0xFFCBD5E1),
                    )
                    IconButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CenterFocusStrong,
                            contentDescription = "بازنشانی بزرگ‌نمایی پلان",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(0.8f, 4.5f)
                            offset += pan
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Drafting paper grid
                    val minorStep = 24.dp.toPx()
                    val majorStep = minorStep * 4
                    var gx = 0f
                    while (gx < size.width) {
                        val isMajor = (gx % majorStep) < 1f
                        drawLine(
                            color = if (isMajor) BlueprintGridMajor else BlueprintGridMinor,
                            start = Offset(gx, 0f),
                            end = Offset(gx, size.height),
                            strokeWidth = if (isMajor) 1.2f else 0.6f,
                        )
                        gx += minorStep
                    }
                    var gy = 0f
                    while (gy < size.height) {
                        val isMajor = (gy % majorStep) < 1f
                        drawLine(
                            color = if (isMajor) BlueprintGridMajor else BlueprintGridMinor,
                            start = Offset(0f, gy),
                            end = Offset(size.width, gy),
                            strokeWidth = if (isMajor) 1.2f else 0.6f,
                        )
                        gy += minorStep
                    }

                    // Compute world bounds
                    val allX = mutableListOf<Double>()
                    val allY = mutableListOf<Double>()
                    lines.forEach { allX.add(it.x1); allX.add(it.x2); allY.add(it.y1); allY.add(it.y2) }
                    columns.forEach { allX.add(it.x); allY.add(it.y) }
                    if (allX.isEmpty() || allY.isEmpty()) return@Canvas

                    val minX = allX.minOrNull()!!
                    val maxX = allX.maxOrNull()!!
                    val minY = allY.minOrNull()!!
                    val maxY = allY.maxOrNull()!!
                    val spanX = max(1.0, maxX - minX)
                    val spanY = max(1.0, maxY - minY)

                    val pad = 28.dp.toPx()
                    val fitScale = min((size.width - 2 * pad) / spanX.toFloat(), (size.height - 2 * pad) / spanY.toFloat())
                    val effectiveScale = fitScale * scale
                    val centerX = (minX + maxX).toFloat() / 2f
                    val centerY = (minY + maxY).toFloat() / 2f

                    fun mapPt(wx: Double, wy: Double): Offset {
                        val px = size.width / 2f + (wx.toFloat() - centerX) * effectiveScale + offset.x
                        val py = size.height / 2f - (wy.toFloat() - centerY) * effectiveScale + offset.y
                        return Offset(px, py)
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                    // Draw foundations first
                    lines.filter { it.kind == "FOUNDATION" }.forEach { l ->
                        drawLine(
                            color = BlueprintFoundationStroke.copy(alpha = 0.25f),
                            start = mapPt(l.x1, l.y1),
                            end = mapPt(l.x2, l.y2),
                            strokeWidth = max(8f, 1.1f * effectiveScale * 0.6f),
                            cap = StrokeCap.Square,
                        )
                    }

                    // Draw axes
                    lines.filter { it.kind == "AXIS" }.forEach { l ->
                        drawLine(
                            color = BlueprintAxisCyan.copy(alpha = 0.45f),
                            start = mapPt(l.x1, l.y1),
                            end = mapPt(l.x2, l.y2),
                            strokeWidth = 1.4f,
                            pathEffect = dashEffect,
                        )
                    }

                    // Draw generic lines
                    lines.filter { it.kind == "LINE" }.forEach { l ->
                        drawLine(
                            color = Color(0xFF94A3B8).copy(alpha = 0.6f),
                            start = mapPt(l.x1, l.y1),
                            end = mapPt(l.x2, l.y2),
                            strokeWidth = 1.5f,
                        )
                    }

                    // Draw beams
                    lines.filter { it.kind == "BEAM" }.forEach { l ->
                        drawLine(
                            color = BlueprintBeamStroke,
                            start = mapPt(l.x1, l.y1),
                            end = mapPt(l.x2, l.y2),
                            strokeWidth = 3.2f,
                        )
                    }

                    // Draw columns
                    columns.forEach { c ->
                        val p = mapPt(c.x, c.y)
                        val wPx = max(9f, c.widthM.toFloat() * effectiveScale)
                        val hPx = max(9f, c.depthM.toFloat() * effectiveScale)
                        drawRect(
                            color = BlueprintColumnFill,
                            topLeft = Offset(p.x - wPx / 2f, p.y - hPx / 2f),
                            size = Size(wPx, hPx),
                        )
                        drawRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = Offset(p.x - wPx / 2f, p.y - hPx / 2f),
                            size = Size(wPx, hPx),
                            style = Stroke(width = 1.2f),
                        )
                    }
                }

                // Legend row overlaid bottom-left
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC0A101C))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(color = BlueprintColumnFill, label = "ستون")
                    LegendDot(color = BlueprintBeamStroke, label = "تیر")
                    LegendDot(color = BlueprintFoundationStroke, label = "پی")
                    LegendDot(color = BlueprintAxisCyan, label = "آکس")
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFE2E8F0),
        )
    }
}

/** Schematic rebar bending shape diagram shown inside each Listofer item. */
@Composable
fun RebarShapeDiagramCanvas(
    shape: RebarShapeType,
    strokeColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(strokeColor.copy(alpha = 0.08f))
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val padX = w * 0.14f
            val padY = h * 0.18f
            val stroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

            when (shape) {
                RebarShapeType.STRAIGHT -> {
                    drawLine(
                        color = strokeColor,
                        start = Offset(padX, h / 2f),
                        end = Offset(w - padX, h / 2f),
                        strokeWidth = 3.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                RebarShapeType.L_HOOK -> {
                    val path = Path().apply {
                        moveTo(padX, padY)
                        lineTo(padX, h - padY)
                        lineTo(w - padX, h - padY)
                    }
                    drawPath(path, color = strokeColor, style = stroke)
                }
                RebarShapeType.STIRRUP_135 -> {
                    val rectW = w - 2 * padX
                    val rectH = h - 2 * padY
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(padX, padY),
                        size = Size(rectW, rectH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                    // 135° seismic hooks inside top-right corner
                    val hookLen = min(rectW, rectH) * 0.34f
                    drawLine(
                        color = strokeColor,
                        start = Offset(padX + rectW - 2f, padY + 2f),
                        end = Offset(padX + rectW - hookLen, padY + hookLen),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = strokeColor,
                        start = Offset(padX + rectW - 2f, padY + 8f),
                        end = Offset(padX + rectW - hookLen + 5f, padY + hookLen + 5f),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                RebarShapeType.CROSSTIE -> {
                    val path = Path().apply {
                        moveTo(padX + 6f, h * 0.25f)
                        lineTo(padX, h * 0.50f)
                        lineTo(w - padX, h * 0.50f)
                        lineTo(w - padX, h * 0.78f)
                    }
                    drawPath(path, color = strokeColor, style = stroke)
                }
                RebarShapeType.U_BAR -> {
                    val path = Path().apply {
                        moveTo(padX, padY)
                        lineTo(padX, h - padY)
                        lineTo(w - padX, h - padY)
                        lineTo(w - padX, padY)
                    }
                    drawPath(path, color = strokeColor, style = stroke)
                }
            }
        }
    }
}

/** Visual elevation of a column showing critical confinement zones (l₀, s₁) and middle zone (s₂). */
@Composable
fun ColumnStirrupElevationCanvas(
    layout: ColumnStirrupLayout,
    params: StructuralParams,
    modifier: Modifier = Modifier,
) {
    val concreteColor = MaterialTheme.colorScheme.surfaceVariant
    val borderColor = MaterialTheme.colorScheme.outline
    val critColor = MaterialTheme.colorScheme.secondary
    val midColor = MaterialTheme.colorScheme.primary
    val mainBarColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Elevation schematic
        Box(
            modifier = Modifier
                .width(120.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(BlueprintCanvasBg)
                .padding(8.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val slabH = 16.dp.toPx()
                val colW = size.width * 0.48f
                val colLeft = (size.width - colW) / 2f
                val colRight = colLeft + colW
                val topY = slabH
                val botY = size.height - slabH
                val clearH = botY - topY

                // Slabs
                drawRect(Color(0xFF334155), Offset(0f, 0f), Size(size.width, slabH))
                drawRect(Color(0xFF334155), Offset(0f, botY), Size(size.width, slabH))

                // Concrete column body
                drawRect(Color(0xFF1E293B), Offset(colLeft, topY), Size(colW, clearH))
                drawRect(
                    Color(0xFF64748B),
                    Offset(colLeft, topY),
                    Size(colW, clearH),
                    style = Stroke(width = 1.5f),
                )

                // Longitudinal bars
                val barPad = 7.dp.toPx()
                drawLine(Color(0xFFE2E8F0), Offset(colLeft + barPad, 0f), Offset(colLeft + barPad, size.height), strokeWidth = 2.6f)
                drawLine(Color(0xFFE2E8F0), Offset(colRight - barPad, 0f), Offset(colRight - barPad, size.height), strokeWidth = 2.6f)

                val critRatio = (layout.criticalLengthM / layout.clearHeightM.coerceAtLeast(1.0)).toFloat().coerceIn(0.18f, 0.42f)
                val critPx = clearH * critRatio

                // Highlight critical zones softly
                drawRect(critColor.copy(alpha = 0.16f), Offset(colLeft, topY), Size(colW, critPx))
                drawRect(critColor.copy(alpha = 0.16f), Offset(colLeft, botY - critPx), Size(colW, critPx))

                // Top joint stirrups
                for (k in 0 until layout.countJoint.coerceAtMost(3)) {
                    val y = 4.dp.toPx() + k * ((slabH - 8.dp.toPx()) / max(1, layout.countJoint.coerceAtMost(3) - 1))
                    drawLine(critColor.copy(alpha = 0.7f), Offset(colLeft + barPad, y), Offset(colRight - barPad, y), strokeWidth = 1.6f)
                }

                // Top critical stirrups
                val topDrawCount = layout.countTopCritical.coerceIn(3, 8)
                for (k in 0 until topDrawCount) {
                    val y = topY + 4f + k * ((critPx - 8f) / max(1, topDrawCount - 1))
                    drawLine(critColor, Offset(colLeft + barPad - 1f, y), Offset(colRight - barPad + 1f, y), strokeWidth = 2.4f)
                }

                // Bottom critical stirrups
                val botDrawCount = layout.countBottomCritical.coerceIn(3, 8)
                for (k in 0 until botDrawCount) {
                    val y = botY - 4f - k * ((critPx - 8f) / max(1, botDrawCount - 1))
                    drawLine(critColor, Offset(colLeft + barPad - 1f, y), Offset(colRight - barPad + 1f, y), strokeWidth = 2.4f)
                }

                // Middle zone stirrups
                val midStartY = topY + critPx
                val midEndY = botY - critPx
                val midDrawCount = layout.countMiddle.coerceIn(2, 6)
                val midStep = (midEndY - midStartY) / (midDrawCount + 1)
                for (k in 1..midDrawCount) {
                    val y = midStartY + k * midStep
                    drawLine(midColor, Offset(colLeft + barPad - 1f, y), Offset(colRight - barPad + 1f, y), strokeWidth = 2.0f)
                }
            }
        }

        // Cross-section + zone breakdown legend
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top-down cross section card
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(concreteColor),
                ) {
                    val pad = 8.dp.toPx()
                    val rw = size.width - 2 * pad
                    val rh = size.height - 2 * pad
                    drawRect(borderColor, Offset(pad, pad), Size(rw, rh), style = Stroke(width = 2f))
                    val stPad = pad + 7.dp.toPx()
                    val stW = rw - 14.dp.toPx()
                    val stH = rh - 14.dp.toPx()
                    drawRoundRect(
                        color = critColor,
                        topLeft = Offset(stPad, stPad),
                        size = Size(stW, stH),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                        style = Stroke(width = 2.2.dp.toPx()),
                    )
                    // Corner bars + side bars
                    val barOffsets = mutableListOf(
                        Offset(stPad + 3f, stPad + 3f),
                        Offset(stPad + stW - 3f, stPad + 3f),
                        Offset(stPad + 3f, stPad + stH - 3f),
                        Offset(stPad + stW - 3f, stPad + stH - 3f),
                    )
                    if (params.mainBarsPerColumn >= 6) {
                        barOffsets.add(Offset(stPad + stW / 2f, stPad + 3f))
                        barOffsets.add(Offset(stPad + stW / 2f, stPad + stH - 3f))
                        if (params.includeCrossties) {
                            drawLine(
                                color = critColor.copy(alpha = 0.85f),
                                start = Offset(stPad + stW / 2f, stPad + 3f),
                                end = Offset(stPad + stW / 2f, stPad + stH - 3f),
                                strokeWidth = 1.6.dp.toPx(),
                            )
                        }
                    }
                    if (params.mainBarsPerColumn >= 8) {
                        barOffsets.add(Offset(stPad + 3f, stPad + stH / 2f))
                        barOffsets.add(Offset(stPad + stW - 3f, stPad + stH / 2f))
                    }
                    barOffsets.forEach {
                        drawCircle(color = mainBarColor, radius = 3.2.dp.toPx(), center = it)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("مقطع عرضی ستون", style = MaterialTheme.typography.titleSmall)
                    LtrMonoText(
                        text = "${params.columnWidthCm.toInt()}×${params.columnDepthCm.toInt()} cm | ${params.mainBarsPerColumn}Ø${params.mainBarDiameterMm}",
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LtrMonoText(
                        text = "خاموت Ø${params.stirrupDiameterMm} (L=${String.format(Locale.US, "%.2f", layout.stirrupCutLengthM)}m)",
                        style = MonoLabelStyle,
                        color = critColor,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ZoneBadgeRow(
                    color = critColor,
                    label = "ناحیه بحرانی بالا و پایین (l₀=${String.format(Locale.US, "%.2f", layout.criticalLengthM)}m)",
                    detail = "${layout.countBottomCritical}+${layout.countTopCritical} عدد @ ${layout.criticalSpacingCm.toInt()}cm",
                )
                ZoneBadgeRow(
                    color = midColor,
                    label = "ناحیه میانی (${String.format(Locale.US, "%.2f", layout.middleLengthM)}m)",
                    detail = "${layout.countMiddle} عدد @ ${layout.middleSpacingCm.toInt()}cm",
                )
                ZoneBadgeRow(
                    color = Color(0xFF64748B),
                    label = "چشمه اتصال تیر و ستون",
                    detail = "${layout.countJoint} عدد",
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("جمع هر ستون / طبقه:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    LtrMonoText(
                        text = "${layout.totalPerColumnPerFloor} عدد",
                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                        color = critColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoneBadgeRow(color: Color, label: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        LtrMonoText(
            text = detail,
            style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}
