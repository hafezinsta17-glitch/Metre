package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ElementCategory
import com.example.data.model.ListoferItem
import com.example.ui.components.HorizontalMetricBar
import com.example.ui.components.KpiTile
import com.example.ui.components.LtrMonoText
import com.example.ui.components.RebarShapeDiagramCanvas
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.viewmodel.TakeoffUiState
import java.util.Locale

@Composable
fun ListoferScreen(
    state: TakeoffUiState,
    onSelectCategory: (ElementCategory) -> Unit,
    onSelectDiameter: (Int?) -> Unit,
    onShareReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val result = state.result
    val filteredItems = remember(result.listoferItems, state.selectedCategory, state.selectedDiameterFilter) {
        result.listoferItems.filter { item ->
            val catOk = state.selectedCategory == ElementCategory.ALL || item.category == state.selectedCategory
            val diaOk = state.selectedDiameterFilter == null || item.diameterMm == state.selectedDiameterFilter
            catOk && diaOk
        }
    }

    val maxDiaWeight = remember(result.diameterSummaries) {
        result.diameterSummaries.maxOfOrNull { it.totalWeightKg }?.coerceAtLeast(1.0) ?: 1.0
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
            // Rebar Hero Summary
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
                                    colors = listOf(Color(0xFF9A3412), Color(0xFFC2410C), Color(0xFFEA580C))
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
                                        "کل میلگرد مورد نیاز (با ${state.params.wastePercent.toInt()}% پرت)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFFFEDD5),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        LtrMonoText(
                                            text = String.format(Locale.US, "%,.0f", result.totalRebarWithWasteKg),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                        )
                                        Text(
                                            "کیلوگرم",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color(0xFFFED7AA),
                                            modifier = Modifier.padding(bottom = 5.dp),
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onShareReport,
                                    modifier = Modifier.testTag("share_listofer_button"),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "اشتراک‌گذاری لیستوفر", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("خروجی")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HeroMiniPill(
                                    label = "شاخه ۱۲ متری",
                                    value = "${result.totalStockBars12m}",
                                    modifier = Modifier.weight(1f),
                                )
                                HeroMiniPill(
                                    label = "شاخص مصرف",
                                    value = "${result.steelIndexKgPerM2} kg/m²",
                                    modifier = Modifier.weight(1f),
                                )
                                HeroMiniPill(
                                    label = "کل خاموت ستون",
                                    value = "${result.stirrupLayout.totalAllColumnsAllFloors}",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // KPI row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiTile(
                        title = "آرماتور ستون‌ها",
                        value = String.format(Locale.US, "%,.0f", result.columnRebarKg),
                        unit = "kg",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        icon = Icons.Filled.Scale,
                        modifier = Modifier.weight(1f),
                    )
                    KpiTile(
                        title = "طول برش هر خاموت",
                        value = String.format(Locale.US, "%.2f", result.stirrupLayout.stirrupCutLengthM),
                        unit = "m",
                        accentColor = MaterialTheme.colorScheme.primary,
                        icon = Icons.Filled.Straighten,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Diameter breakdown chart card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("خلاصه خرید بر اساس سایز میلگرد", style = MaterialTheme.typography.titleMedium)
                        }
                        result.diameterSummaries.forEach { summary ->
                            val isSelected = state.selectedDiameterFilter == summary.diameterMm
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectDiameter(summary.diameterMm) }
                                    .padding(vertical = 4.dp, horizontal = 6.dp),
                            ) {
                                HorizontalMetricBar(
                                    label = "سایز Ø${summary.diameterMm} (${summary.stockBars12m} شاخه ۱۲ متری)",
                                    valueText = "${String.format(Locale.US, "%,.0f", summary.totalWeightKg)} kg",
                                    fraction = (summary.totalWeightKg / maxDiaWeight).toFloat(),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        if (state.selectedDiameterFilter != null) {
                            Text(
                                "فیلتر سایز Ø${state.selectedDiameterFilter} فعال است — برای حذف دوباره لمس کنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ElementCategory.entries.forEach { cat ->
                        val selected = state.selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onSelectCategory(cat) }
                                .testTag("filter_cat_${cat.name.lowercase(Locale.US)}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = cat.titleFa,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // Listofer Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(Icons.Filled.FormatListNumbered, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("جدول لیستوفر و شکل خم میلگردها", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Text("${filteredItems.size} ردیف", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            items(filteredItems, key = { it.mark }) { item ->
                ListoferRowCard(item = item)
            }
        }
    }
}

@Composable
private fun HeroMiniPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.16f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                color = Color(0xFFFFEDD5),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ListoferRowCard(item: ListoferItem) {
    val accent = when (item.category) {
        ElementCategory.COLUMN -> MaterialTheme.colorScheme.secondary
        ElementCategory.FOUNDATION -> MaterialTheme.colorScheme.tertiary
        ElementCategory.BEAM -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF4F46E5)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("listofer_item_${item.mark}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RebarShapeDiagramCanvas(
                    shape = item.shape,
                    strokeColor = accent,
                    modifier = Modifier.size(width = 76.dp, height = 56.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent.copy(alpha = 0.14f),
                        ) {
                            LtrMonoText(
                                text = item.mark,
                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        LtrMonoText(
                            text = "Ø${item.diameterMm}",
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (item.hookLabel.isNotBlank()) {
                            LtrMonoText(
                                text = item.hookLabel,
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = item.descriptionFa,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (item.spacingNoteFa.isNotBlank()) {
                        Text(
                            text = item.spacingNoteFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Metrics strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ListoferMetricCell("تعداد", "${item.count}")
                    ListoferMetricCell("طول واحد", "${item.unitLengthM} m")
                    ListoferMetricCell("طول کل", "${String.format(Locale.US, "%,.0f", item.totalLengthM)} m")
                    ListoferMetricCell("وزن کل", "${String.format(Locale.US, "%,.0f", item.totalWeightKg)} kg", highlight = accent)
                }
            }
        }
    }
}

@Composable
private fun ListoferMetricCell(
    label: String,
    value: String,
    highlight: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LtrMonoText(
            text = value,
            style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
            color = highlight,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
