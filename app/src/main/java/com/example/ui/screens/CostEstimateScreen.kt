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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.calculator.ConcreteCostMode
import com.example.data.calculator.CostEstimateSummary
import com.example.data.calculator.CostEstimator
import com.example.data.calculator.CostLineCategory
import com.example.data.calculator.CostLineItem
import com.example.ui.components.ChoiceChipScroller
import com.example.ui.components.HorizontalMetricBar
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import java.util.Locale

@Composable
fun CostEstimateScreen(
    projectName: String,
    builtAreaM2: Double,
    estimate: CostEstimateSummary,
    priceResetVersion: Int,
    onPriceChange: (materialKey: String, unitPriceRial: Long) -> Unit,
    onConcreteModeChange: (ConcreteCostMode) -> Unit,
    onClearAllPrices: () -> Unit,
    onExportPdf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Grand total hero summary card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF0F172A), Color(0xFF1E3A5F))
                                )
                            )
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Payments,
                                contentDescription = null,
                                tint = Color(0xFFFDBA74),
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "برآورد هزینه کل مصالح ($projectName)",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "مبلغ کل (ریال)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                            )
                            LtrMonoText(
                                text = CostEstimator.formatRial(estimate.grandTotalRial),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFFDBA74),
                                modifier = Modifier.testTag("cost_grand_total"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "هزینه هر مترمربع (${String.format(Locale.US, "%.1f", builtAreaM2)} m²)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1,
                                    )
                                    LtrMonoText(
                                        text = CostEstimator.formatRial(estimate.costPerM2Rial),
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "اقلام قیمت‌گذاری‌شده",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFCBD5E1),
                                    )
                                    LtrMonoText(
                                        text = "${estimate.pricedItemCount}/${estimate.items.size}",
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF5EEAD4),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onExportPdf,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cost_export_pdf_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("خروجی PDF برآورد هزینه و اشتراک‌گذاری")
                        }
                    }
                }
            }

            // Database sync hint + Concrete costing mode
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
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "تمام قیمت‌های واحد (به ریال) به‌صورت خودکار در دیتابیس دستگاه ذخیره و به‌روزرسانی می‌شوند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        ChoiceChipScroller(
                            label = "روش محاسبه هزینه بتن",
                            options = ConcreteCostMode.entries,
                            selected = estimate.mode,
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { it.titleFa },
                            onSelect = onConcreteModeChange,
                        )
                    }
                }
            }

            // Category Breakdown Bars (only if total > 0)
            if (estimate.grandTotalRial > 0L) {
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
                                Icon(
                                    imageVector = Icons.Filled.Calculate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "سهم تفکیکی بخش‌ها از هزینه کل",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            CostLineCategory.entries.forEach { cat ->
                                val subtotal = estimate.categorySubtotals[cat] ?: 0L
                                if (subtotal > 0L) {
                                    val fraction = subtotal.toFloat() / estimate.grandTotalRial.toFloat()
                                    val percent = (fraction * 100f).toInt()
                                    HorizontalMetricBar(
                                        label = "${cat.titleFa} ($percent%)",
                                        valueText = CostEstimator.formatRial(subtotal),
                                        fraction = fraction,
                                        color = categoryAccentColor(cat),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section header + clear button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "ورود قیمت واحد مصالح (ریال)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("cost_clear_prices_button"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("پاک‌سازی")
                    }
                }
            }

            // Itemized material price input cards
            items(
                items = estimate.items,
                key = { it.key },
            ) { item ->
                MaterialPriceCard(
                    item = item,
                    resetVersion = priceResetVersion,
                    onPriceChange = { newPrice -> onPriceChange(item.key, newPrice) },
                )
            }

            // Clarifying note about rebar inclusion
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "وزن میلگرد مصرفی شامل میلگردهای طولی، خاموت، سنجاقی، اورلپ، منفی اتکا و درصد پرت است تا از محاسبه مضاعف جلوگیری شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("پاک‌سازی قیمت‌های ذخیره‌شده") },
            text = { Text("آیا مطمئن هستید که می‌خواهید تمام قیمت‌های واحد مصالح ذخیره‌شده در دیتابیس برنامه صفر شوند؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAllPrices()
                    },
                    modifier = Modifier.testTag("cost_clear_confirm"),
                ) {
                    Text("بله، پاک شود", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("انصراف")
                }
            },
        )
    }
}

@Composable
private fun MaterialPriceCard(
    item: CostLineItem,
    resetVersion: Int,
    onPriceChange: (Long) -> Unit,
) {
    val accent = categoryAccentColor(item.category)
    var rawDigits by remember(item.key, resetVersion) {
        mutableStateOf(if (item.unitPriceRial > 0L) item.unitPriceRial.toString() else "")
    }

    // Populate initial Room emission once if field is empty
    LaunchedEffect(item.unitPriceRial, resetVersion) {
        if (rawDigits.isEmpty() && item.unitPriceRial > 0L) {
            rawDigits = item.unitPriceRial.toString()
        }
    }

    val thousandsTransform = remember { ThousandsSeparatorTransformation() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cost_item_${item.key}"),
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.titleFa,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (item.noteFa.isNotBlank()) {
                        Text(
                            text = item.noteFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.12f),
                ) {
                    LtrMonoText(
                        text = item.quantityDisplay,
                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            OutlinedTextField(
                value = rawDigits,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() }.take(13)
                    rawDigits = filtered
                    val parsed = filtered.toLongOrNull() ?: 0L
                    onPriceChange(parsed)
                },
                label = { Text("قیمت هر ${item.unitLabelFa} (ریال)") },
                placeholder = { Text("مثال: 650,000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = thousandsTransform,
                suffix = { Text("ریال", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cost_input_${item.key}"),
                shape = MaterialTheme.shapes.medium,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "جمع این ردیف:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LtrMonoText(
                    text = CostEstimator.formatRial(item.totalPriceRial),
                    style = MonoMetricStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = if (item.totalPriceRial > 0L) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun categoryAccentColor(category: CostLineCategory): Color {
    return when (category) {
        CostLineCategory.STEEL -> MaterialTheme.colorScheme.secondary
        CostLineCategory.CONCRETE -> MaterialTheme.colorScheme.tertiary
        CostLineCategory.FORMWORK -> MaterialTheme.colorScheme.primary
        CostLineCategory.SLAB -> Color(0xFF7C3AED)
        CostLineCategory.WALL -> Color(0xFFB45309)
    }
}

/**
 * Formats plain numeric digits with comma separators (e.g. 650000 -> 650,000)
 * while maintaining accurate cursor offset mapping.
 */
private class ThousandsSeparatorTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val sb = StringBuilder()
        val rawToTrans = IntArray(raw.length + 1)
        val transToRawList = mutableListOf<Int>()
        for (i in raw.indices) {
            rawToTrans[i] = sb.length
            val remaining = raw.length - i
            if (i > 0 && remaining % 3 == 0) {
                sb.append(',')
                transToRawList.add(i)
            }
            sb.append(raw[i])
            transToRawList.add(i)
        }
        rawToTrans[raw.length] = sb.length
        transToRawList.add(raw.length)
        val transformed = sb.toString()

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return rawToTrans[offset.coerceIn(0, raw.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToRawList[offset.coerceIn(0, transformed.length)]
            }
        }
        return TransformedText(AnnotatedString(transformed), mapping)
    }
}
