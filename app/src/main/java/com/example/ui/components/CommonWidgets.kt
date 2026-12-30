package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun LtrMonoText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MonoMetricStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = 1,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CollapsibleSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = if (expanded) 2.dp else 0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "بستن بخش" else "باز کردن بخش",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(spring(dampingRatio = 0.8f)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun IntStepperRow(
    label: String,
    value: Int,
    unit: String,
    minValue: Int,
    maxValue: Int,
    step: Int = 1,
    testTagPrefix: String,
    onValueChange: (Int) -> Unit,
) {
    var showEditDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { showEditDialog = true }
                .padding(vertical = 8.dp, horizontal = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onValueChange((value - step).coerceAtLeast(minValue)) },
                    enabled = value > minValue,
                    modifier = Modifier.testTag("${testTagPrefix}_dec"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "کاهش $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { showEditDialog = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("${testTagPrefix}_value_edit"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        LtrMonoText(
                            text = value.toString(),
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "ورود دستی $label",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    if (unit.isNotBlank()) {
                        Text(
                            text = unit,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { onValueChange((value + step).coerceAtMost(maxValue)) },
                    enabled = value < maxValue,
                    modifier = Modifier.testTag("${testTagPrefix}_inc"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "افزایش $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (showEditDialog) {
        ManualNumberInputDialog(
            label = label,
            unit = unit,
            initialText = value.toString(),
            rangeHint = "محدوده مجاز: $minValue تا $maxValue${if (unit.isNotBlank()) " $unit" else ""}",
            allowDecimal = false,
            testTagPrefix = testTagPrefix,
            onDismiss = { showEditDialog = false },
            onParseAndValidate = { normalized ->
                val parsed = normalized.toIntOrNull()
                    ?: return@ManualNumberInputDialog "لطفاً یک عدد صحیح معتبر وارد کنید"
                onValueChange(parsed.coerceIn(minValue, maxValue))
                showEditDialog = false
                null
            },
        )
    }
}

@Composable
fun DoubleStepperRow(
    label: String,
    value: Double,
    unit: String,
    minValue: Double,
    maxValue: Double,
    step: Double,
    decimals: Int = 1,
    testTagPrefix: String,
    onValueChange: (Double) -> Unit,
) {
    var showEditDialog by remember { mutableStateOf(false) }

    val formatted = if (decimals == 0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.${decimals}f", value)
    }
    val minFmt = if (decimals == 0) String.format(Locale.US, "%.0f", minValue) else String.format(Locale.US, "%.${decimals}f", minValue)
    val maxFmt = if (decimals == 0) String.format(Locale.US, "%.0f", maxValue) else String.format(Locale.US, "%.${decimals}f", maxValue)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { showEditDialog = true }
                .padding(vertical = 8.dp, horizontal = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val next = ((value - step) * 100.0).roundToInt() / 100.0
                        onValueChange(next.coerceAtLeast(minValue))
                    },
                    enabled = value > minValue + 0.001,
                    modifier = Modifier.testTag("${testTagPrefix}_dec"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "کاهش $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .minimumInteractiveComponentSize()
                        .clickable { showEditDialog = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("${testTagPrefix}_value_edit"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        LtrMonoText(
                            text = formatted,
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "ورود دستی $label",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        val next = ((value + step) * 100.0).roundToInt() / 100.0
                        onValueChange(next.coerceAtMost(maxValue))
                    },
                    enabled = value < maxValue - 0.001,
                    modifier = Modifier.testTag("${testTagPrefix}_inc"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "افزایش $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (showEditDialog) {
        ManualNumberInputDialog(
            label = label,
            unit = unit,
            initialText = formatted,
            rangeHint = "محدوده مجاز: $minFmt تا $maxFmt${if (unit.isNotBlank()) " $unit" else ""}",
            allowDecimal = true,
            testTagPrefix = testTagPrefix,
            onDismiss = { showEditDialog = false },
            onParseAndValidate = { normalized ->
                val parsed = normalized.toDoubleOrNull()
                    ?: return@ManualNumberInputDialog "لطفاً یک عدد معتبر وارد کنید"
                val clamped = parsed.coerceIn(minValue, maxValue)
                val factor = 10.0.pow(decimals.coerceAtLeast(2))
                val rounded = (clamped * factor).roundToInt() / factor
                onValueChange(rounded.coerceIn(minValue, maxValue))
                showEditDialog = false
                null
            },
        )
    }
}

@Composable
private fun ManualNumberInputDialog(
    label: String,
    unit: String,
    initialText: String,
    rangeHint: String,
    allowDecimal: Boolean,
    testTagPrefix: String,
    onDismiss: () -> Unit,
    onParseAndValidate: (normalized: String) -> String?,
) {
    var fieldValue by remember(initialText) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length),
            )
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun submit() {
        val normalized = normalizeNumericInput(fieldValue.text)
        errorText = onParseAndValidate(normalized)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        fieldValue = next
                        errorText = null
                    },
                    label = {
                        Text(if (unit.isNotBlank()) "مقدار جدید ($unit)" else "مقدار جدید")
                    },
                    isError = errorText != null,
                    supportingText = {
                        Text(errorText ?: rangeHint)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("${testTagPrefix}_manual_input"),
                    shape = MaterialTheme.shapes.medium,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = ::submit,
                modifier = Modifier.testTag("${testTagPrefix}_manual_confirm"),
            ) {
                Text("تأیید")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}

private fun normalizeNumericInput(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw.trim()) {
        when (ch) {
            in '۰'..'۹' -> sb.append((ch - '۰' + '0'.code).toChar())
            in '٠'..'٩' -> sb.append((ch - '٠' + '0'.code).toChar())
            '٫', '/', ',', '،' -> sb.append('.')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

@Composable
fun <T> ChoiceChipScroller(
    label: String,
    options: List<T>,
    selected: T,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    optionLabel: (T) -> String,
    isMono: Boolean = false,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onSelect(option) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        if (isMono) {
                            LtrMonoText(
                                text = optionLabel(option),
                                style = MonoLabelStyle.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Text(
                                text = optionLabel(option),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KpiTile(
    title: String,
    value: String,
    unit: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LtrMonoText(
                    text = value,
                    style = MonoMetricStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                    color = accentColor,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
fun HorizontalMetricBar(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(8.dp))
            LtrMonoText(
                text = valueText,
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = color,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color),
            )
        }
    }
}
