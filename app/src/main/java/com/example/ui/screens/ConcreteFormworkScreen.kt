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
                    }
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
