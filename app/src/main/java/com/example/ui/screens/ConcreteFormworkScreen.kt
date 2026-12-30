package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.JoistBlockSummary
import com.example.data.model.JoistInfillType
import com.example.data.model.WallMasonrySummary
import com.example.data.model.WallPostSummary
import com.example.ui.components.ColumnStirrupElevationCanvas
import com.example.ui.components.HorizontalMetricBar
import com.example.ui.components.KpiTile
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.TakeoffUiState
import java.util.Locale

@Composable
fun ConcreteFormworkScreen(
    state: TakeoffUiState,
    onShareReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val result = state.result
    val maxConcreteVol = remember(result.concreteItems) {
        result.concreteItems.maxOfOrNull { it.volumeM3 }?.coerceAtLeast(1.0) ?: 1.0
    }
    val maxFormworkArea = remember(result.formworkItems) {
        result.formworkItems.maxOfOrNull { it.areaM2 }?.coerceAtLeast(1.0) ?: 1.0
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Concrete Summary Card
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF134E4A), Color(0xFF0F766E), Color(0xFF0D9488))
                                )
                            )
                            .padding(20.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        "حجم کل بتن سازه‌ای (+ بتن مگر)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFCCFBF1),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        LtrMonoText(
                                            text = String.format(Locale.US, "%,.1f", result.totalConcreteM3 + result.leanConcreteM3),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                        )
                                        Text(
                                            "مترمکعب",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color(0xFF99F6E4),
                                            modifier = Modifier.padding(bottom = 5.dp),
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onShareReport,
                                    modifier = Modifier.testTag("share_concrete_button"),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "اشتراک‌گذاری گزارش بتن", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("گزارش")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MiniTealMetric("سیمان ۵۰kg", "${result.totalCementBags50Kg} کیسه", Modifier.weight(1f))
                                MiniTealMetric("ماسه", "${result.sandM3} m³", Modifier.weight(1f))
                                MiniTealMetric("شن", "${result.gravelM3} m³", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Formwork & Water KPIs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiTile(
                        title = "کل متراژ قالب‌بندی",
                        value = String.format(Locale.US, "%,.1f", result.totalFormworkM2),
                        unit = "m²",
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Filled.CropSquare,
                        modifier = Modifier.weight(1f),
                    )
                    KpiTile(
                        title = "آب اختلاط تقریبی",
                        value = String.format(Locale.US, "%,.0f", result.waterLiters),
                        unit = "L",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        icon = Icons.Filled.WaterDrop,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Column Stirrup Visual Elevation Diagram Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.ViewColumn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Column {
                                Text("نقشه چیدمان و فاصله خاموت ستون", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "کل خاموت پروژه: ${result.stirrupLayout.totalAllColumnsAllFloors} عدد (${state.params.columnCount} ستون × ${state.params.floors} طبقه)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        ColumnStirrupElevationCanvas(
                            layout = result.stirrupLayout,
                            params = state.params,
                        )

                        // Crosstie (سنجاقی) & Lap Splice (اورلپ) summary strip
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "سنجاقی / تنگ داخلی کل پروژه",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val tieText = if (result.stirrupLayout.crosstiesTotalAllFloors > 0) {
                                        "${result.stirrupLayout.crosstiesTotalAllFloors} عدد (${String.format(Locale.US, "%.1f", result.stirrupLayout.crosstiesTotalWeightKg)} kg)"
                                    } else {
                                        "۰ عدد (ستون ۴ میلگرده / بنایی)"
                                    }
                                    Text(
                                        tieText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "طول اورلپ (${result.stirrupLayout.lapSpliceFactor}d)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    LtrMonoText(
                                        text = "${String.format(Locale.US, "%.2f", result.stirrupLayout.lapLengthM)} m",
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Wallpost & Anchor Bolts Card (سازه بتنی)
            result.wallPostSummary?.let { wp ->
                item {
                    WallPostBreakdownCard(summary = wp)
                }
            }

            // Wall Masonry Card (آجر / بلوک دیواری)
            result.wallMasonrySummary?.let { wm ->
                item {
                    WallMasonryBreakdownCard(summary = wm)
                }
            }

            // Detailed Sand, Gravel & Cement Card (شن و ماسه)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("aggregates_summary_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("مصالح سنگی (شن، ماسه و سیمان کل)", style = MaterialTheme.typography.titleMedium)
                        SummaryHighlightBlock(
                            title = "برآورد حجم و وزن تقریبی",
                            accent = MaterialTheme.colorScheme.tertiary,
                            rows = listOf(
                                "ماسه بتن" to "${result.sandM3} m³ / ${result.sandTon} تن",
                                "ماسه ملات دیوارچینی" to "${result.wallMasonrySummary?.mortarSandM3 ?: 0.0} m³",
                                "جمع کل ماسه پروژه" to "${result.totalSandWithMortarM3} m³ / ${result.totalSandWithMortarTon} تن",
                                "شن بادامی / نخودی بتن" to "${result.gravelM3} m³ / ${result.gravelTon} تن",
                                "سیمان بتن (کیسه ۵۰kg)" to "${result.totalCementBags50Kg} کیسه",
                                "جمع کل سیمان با ملات دیوار" to "${result.totalCementWithMortarBags} کیسه",
                            ),
                        )
                    }
                }
            }

            // Joist, Block/EPS Foam & Negative Support Reinforcement (منفی اتکا)
            result.joistBlockSummary?.let { jb ->
                item {
                    JoistBlockBreakdownCard(summary = jb, floors = state.params.floors)
                }
            }

            // Concrete volume breakdown
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text("تفکیک حجم بتن و سیمان", style = MaterialTheme.typography.titleMedium)
                        }

                        result.concreteItems.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                HorizontalMetricBar(
                                    label = item.titleFa,
                                    valueText = "${String.format(Locale.US, "%.2f", item.volumeM3)} m³ • ${item.cementBags50Kg.toInt()} کیسه",
                                    fraction = (item.volumeM3 / maxConcreteVol).toFloat(),
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                                Text(
                                    text = item.noteFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Formwork area breakdown
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("تفکیک متراژ قالب‌بندی", style = MaterialTheme.typography.titleMedium)
                        }

                        result.formworkItems.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                HorizontalMetricBar(
                                    label = item.titleFa,
                                    valueText = "${String.format(Locale.US, "%.1f", item.areaM2)} m²",
                                    fraction = (item.areaM2 / maxFormworkArea).toFloat(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = item.noteFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTealMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LtrMonoText(
                text = value,
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCCFBF1),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun JoistBlockBreakdownCard(
    summary: JoistBlockSummary,
    floors: Int,
) {
    val isFoam = summary.infillType == JoistInfillType.EPS_FOAM
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("joist_block_summary_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("متره تیرچه، ${if (isFoam) "فوم (یونولیت)" else "بلوک"} و منفی اتکا", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${summary.directionLabelFa} • آکس ${summary.joistSpacingCm.toInt()} cm • کل $floors سقف",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Joists row
            SummaryHighlightBlock(
                title = "تیرچه‌های سقفی",
                accent = MaterialTheme.colorScheme.primary,
                rows = listOf(
                    "تعداد در هر طبقه / کل طبقات" to "${summary.joistCountPerFloor} / ${summary.totalJoistCount} عدد",
                    "طول هر تیرچه (با ۱۵cm نشیمن)" to "${String.format(Locale.US, "%.2f", summary.joistUnitLengthM)} m",
                    "متراژ کل تیرچه‌ریزی" to "${String.format(Locale.US, "%,.1f", summary.totalJoistLengthM)} m",
                ),
            )

            // Block or EPS Foam row
            if (isFoam) {
                SummaryHighlightBlock(
                    title = "فوم (یونولیت سقفی) و دانسیته",
                    accent = MaterialTheme.colorScheme.tertiary,
                    rows = listOf(
                        "ابعاد هر ورق فوم" to "${summary.infillWidthCm.toInt()}×${summary.infillUnitLengthCm.toInt()}×${summary.blockHeightCm.toInt()} cm",
                        "تعداد کل (با ۳% پرت)" to "${summary.totalInfillCount} ورق ۲ متری",
                        "دانسیته انتخابی" to "${summary.foamDensityKgPerM3} kg/m³",
                        "حجم کل فوم" to "${String.format(Locale.US, "%.2f", summary.foamTotalVolumeM3)} m³",
                        "وزن هر ورق / وزن کل فوم" to "${String.format(Locale.US, "%.2f", summary.foamSingleWeightKg)} / ${String.format(Locale.US, "%.1f", summary.foamTotalWeightKg)} kg",
                    ),
                )
            } else {
                SummaryHighlightBlock(
                    title = "بلوک سقفی (سفالی / سیمانی)",
                    accent = MaterialTheme.colorScheme.tertiary,
                    rows = listOf(
                        "ابعاد هر بلوک" to "${summary.infillWidthCm.toInt()}×${summary.infillUnitLengthCm.toInt()}×${summary.blockHeightCm.toInt()} cm",
                        "تعداد در هر طبقه" to "${summary.infillCountPerFloor} عدد",
                        "تعداد کل (با ۵% پرت)" to "${String.format(Locale.US, "%,d", summary.totalInfillCount)} عدد",
                    ),
                )
            }

            // Negative support reinforcement (منفی اتکا)
            SummaryHighlightBlock(
                title = "آرماتور منفی اتکا (Ø${summary.negativeBarDiameterMm})",
                accent = MaterialTheme.colorScheme.secondary,
                rows = listOf(
                    "تکیه‌گاه میانی (S-N1)" to "${summary.interiorSupportCount} عدد × ${String.format(Locale.US, "%.2f", summary.interiorNegLengthM)} m",
                    "تکیه‌گاه کناری (S-N2)" to "${summary.exteriorSupportCount} عدد × ${String.format(Locale.US, "%.2f", summary.exteriorNegLengthM)} m",
                    "جمع تعداد / وزن کل منفی اتکا" to "${summary.totalNegativeCount} شاخه | ${String.format(Locale.US, "%,.1f", summary.totalNegativeWeightKg)} kg",
                ),
            )
        }
    }
}

@Composable
private fun SummaryHighlightBlock(
    title: String,
    accent: Color,
    rows: List<Pair<String, String>>,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    val isPureAscii = value.all { it.code < 128 || it == '×' || it == 'Ø' || it == '³' || it == '²' }
                    if (isPureAscii) {
                        LtrMonoText(
                            text = value,
                            style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallPostBreakdownCard(summary: WallPostSummary) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallpost_summary_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("والپست و انکربولت (سازه بتنی)", style = MaterialTheme.typography.titleMedium)
            SummaryHighlightBlock(
                title = "پروفیل ${summary.profileTitle} — پیوست ششم ۲۸۰۰",
                accent = MaterialTheme.colorScheme.primary,
                rows = listOf(
                    "تعداد وادار قائم / افقی" to "${summary.verticalCount} / ${summary.horizontalCount} عدد",
                    "متراژ کل پروفیل" to "${String.format(Locale.US, "%.1f", summary.totalLengthM)} m",
                    "وزن کل والپست" to "${String.format(Locale.US, "%,.1f", summary.totalWeightKg)} kg",
                    "انکربولت / رول‌بولت (M${summary.boltDiameterMm})" to "${summary.anchorBoltCount} عدد",
                    "بست و ناودانی منقطع ستون" to "${summary.columnClipCount} عدد",
                    "میلگرد بستر تقریبی" to "${String.format(Locale.US, "%,.0f", summary.bedJointRebarLengthM)} m",
                ),
            )
        }
    }
}

@Composable
private fun WallMasonryBreakdownCard(summary: WallMasonrySummary) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wall_masonry_summary_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("دیوارچینی (${summary.unitTitleFa})", style = MaterialTheme.typography.titleMedium)
            SummaryHighlightBlock(
                title = "آجر / بلوک دیواری و ملات",
                accent = MaterialTheme.colorScheme.secondary,
                rows = listOf(
                    "متراژ ناخالص / خالص (کسر ${summary.openingPercent.toInt()}%)" to "${String.format(Locale.US, "%.1f", summary.grossAreaM2)} / ${String.format(Locale.US, "%.1f", summary.netAreaM2)} m²",
                    "تعداد در هر طبقه" to "${String.format(Locale.US, "%,d", summary.unitsPerFloor)} ${summary.unitLabelFa}",
                    "تعداد کل (با پرت)" to "${String.format(Locale.US, "%,d", summary.totalUnits)} ${summary.unitLabelFa}",
                    "حجم ملات ماسه سیمان" to "${String.format(Locale.US, "%.2f", summary.mortarVolumeM3)} m³",
                    "سیمان ملات / ماسه ملات" to "${summary.mortarCementBags50Kg.toInt()} کیسه | ${summary.mortarSandM3} m³",
                ),
            )
        }
    }
}
