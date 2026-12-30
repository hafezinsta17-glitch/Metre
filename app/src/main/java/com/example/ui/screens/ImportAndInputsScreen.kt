package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Foundation
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.CadFileKind
import com.example.data.model.FoundationType
import com.example.data.model.JoistDirection
import com.example.data.model.JoistInfillType
import com.example.data.model.SlabType
import com.example.data.model.StructuralParams
import com.example.data.model.StructureSystemType
import com.example.data.model.WallPostProfile
import com.example.data.model.WallUnitType
import com.example.data.parser.CadPlanParser
import com.example.ui.components.CadPlanPreviewCanvas
import com.example.ui.components.ChoiceChipScroller
import com.example.ui.components.CollapsibleSectionCard
import com.example.ui.components.DoubleStepperRow
import com.example.ui.components.IntStepperRow
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.BlueprintWarning
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.TakeoffUiState
import java.util.Locale

@Composable
fun ImportAndInputsScreen(
    state: TakeoffUiState,
    onPickCadFile: () -> Unit,
    onLoadSample: () -> Unit,
    onOverrideCadUnit: (Double) -> Unit,
    onSelectCadCandidate: (Int) -> Unit,
    onSelectCadBoundsOption: (String) -> Unit,
    onUpdateParams: ((StructuralParams) -> StructuralParams) -> Unit,
    onCalculateClick: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val params = state.params
    val cad = state.cadPlan

    var expandGeneral by remember { mutableStateOf(true) }
    var expandColumns by remember { mutableStateOf(true) }
    var expandFoundation by remember { mutableStateOf(false) }
    var expandBeamsSlab by remember { mutableStateOf(false) }
    var expandWall by remember { mutableStateOf(false) }

    val (previewLines, previewCols) = remember(cad, params) {
        if (cad.lines.isNotEmpty() || cad.columns.isNotEmpty()) {
            cad.lines to cad.columns
        } else {
            CadPlanParser.buildSchematicFromParams(params)
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_blueprint_hero)
    } else null

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Banner Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7.5f),
                    ) {
                        AsyncImage(
                            model = R.drawable.img_blueprint_hero,
                            contentDescription = "تصویر سازه بتنی و پلان مهندسی",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xE80B1220),
                                            Color(0xB80B1220),
                                            Color(0x330B1220),
                                        )
                                    )
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = "DWG / DXF • مبحث ۹",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFDBA74),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                text = "متره و برآورد سازه بتنی",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                            )
                            Text(
                                text = "لیستوفر ستون و خاموت، حجم بتن، سیمان و قالب‌بندی",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                            )
                        }
                    }
                }
            }

            // Import DWG / DXF Action Card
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Architecture,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("بارگذاری پلان سازه", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "پشتیبانی از هدر باینری DWG و استخراج کامل DXF",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (state.isParsingFile) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onPickCadFile,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("import_cad_button"),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("انتخاب DWG / DXF", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onLoadSample,
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("load_sample_button"),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("پلان نمونه", maxLines = 1)
                            }
                        }

                        // Parsed file status banner
                        AnimatedVisibility(visible = cad.fileName.isNotBlank()) {
                            val badgeColor = if (cad.isWarning) BlueprintWarning else MaterialTheme.colorScheme.tertiary
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = badgeColor.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (cad.isWarning) Icons.Filled.Info else Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        LtrMonoText(
                                            text = cad.fileName,
                                            style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (cad.fileSizeBytes > 0) {
                                            LtrMonoText(
                                                text = CadPlanParser.formatFileSize(cad.fileSizeBytes),
                                                style = MonoLabelStyle,
                                                color = badgeColor,
                                            )
                                        }
                                    }
                                    if (cad.statusMessage.isNotBlank()) {
                                        Text(
                                            text = cad.statusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (cad.kind == CadFileKind.DWG_BINARY && cad.dwgVersionCode.isNotBlank()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            LtrMonoText(
                                                text = "Header: ${cad.dwgVersionCode}",
                                                style = MonoLabelStyle,
                                                color = badgeColor,
                                            )
                                            if (cad.detectedTokens.isNotEmpty()) {
                                                LtrMonoText(
                                                    text = "Tokens: ${cad.detectedTokens.size}",
                                                    style = MonoLabelStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    } else if (cad.kind == CadFileKind.DXF_PARSED || cad.kind == CadFileKind.SAMPLE_DXF) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            LtrMonoText(
                                                text = "Cols: ${cad.detectedColumnCount}",
                                                style = MonoLabelStyle,
                                                color = badgeColor,
                                            )
                                            if (cad.detectedAreaM2 > 0.0) {
                                                LtrMonoText(
                                                    text = "${String.format(Locale.US, "%.2f", cad.planWidthM)}×${String.format(Locale.US, "%.2f", cad.planLengthM)} = ${String.format(Locale.US, "%.2f", cad.detectedAreaM2)} m²",
                                                    style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                                    color = badgeColor,
                                                )
                                            }
                                        }
                                        if (cad.detectedLayerStats.isNotBlank()) {
                                            Text(
                                                text = "لایه‌های شناسایی‌شده: ${cad.detectedLayerStats}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = buildString {
                                                append("واحد: ${cad.detectedUnit}")
                                                if (cad.confidenceLabel.isNotBlank()) {
                                                    append(" • دقت تشخیص: ${cad.confidenceLabel} (${cad.confidenceScore}٪)")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (cad.kind == CadFileKind.DXF_PARSED) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "تغییر واحد:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                listOf(
                                                    "متر" to 1.0,
                                                    "سانتی‌متر" to 0.01,
                                                    "میلی‌متر" to 0.001,
                                                ).forEach { (label, scale) ->
                                                    val selected = cad.detectedUnit.startsWith(label)
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (selected) badgeColor else MaterialTheme.colorScheme.surface,
                                                        border = BorderStroke(1.dp, badgeColor.copy(alpha = if (selected) 1f else 0.4f)),
                                                        onClick = { onOverrideCadUnit(scale) },
                                                        modifier = Modifier.testTag("dxf_unit_${scale}"),
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (cad.candidatePlans.size >= 2) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "انتخاب پلان (${cad.candidatePlans.size} پلان یافت شد):",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    cad.candidatePlans.forEachIndexed { idx, cand ->
                                                        val selected = idx == cad.selectedCandidateIndex
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = if (selected) badgeColor else MaterialTheme.colorScheme.surface,
                                                            border = BorderStroke(1.dp, badgeColor.copy(alpha = if (selected) 1f else 0.4f)),
                                                            onClick = { onSelectCadCandidate(idx) },
                                                            modifier = Modifier.testTag("dxf_candidate_$idx"),
                                                        ) {
                                                            Text(
                                                                text = "${cand.titleFa}: ${String.format(Locale.US, "%.1f×%.1f", cand.widthM, cand.lengthM)}" +
                                                                    if (cand.columnCount > 0) " (${cand.columnCount} ستون)" else "",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (cad.detectionSources.size >= 2) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "مبنای اندازه‌گیری (دقیق X×Y):",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    cad.detectionSources.forEach { opt ->
                                                        val selected = opt.key == cad.selectedSourceKey
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = if (selected) badgeColor else MaterialTheme.colorScheme.surface,
                                                            border = BorderStroke(1.dp, badgeColor.copy(alpha = if (selected) 1f else 0.4f)),
                                                            onClick = { onSelectCadBoundsOption(opt.key) },
                                                            modifier = Modifier.testTag("dxf_source_${opt.key}"),
                                                        ) {
                                                            Text(
                                                                text = "${opt.labelFa} (${String.format(Locale.US, "%.2f×%.2f", opt.widthM, opt.lengthM)})",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Blueprint Preview Canvas
            item {
                val badge = when (cad.kind) {
                    CadFileKind.DXF_PARSED -> "DXF IMPORTED PLAN"
                    CadFileKind.SAMPLE_DXF -> "SAMPLE DXF BLUEPRINT"
                    else -> "SCHEMATIC GRID (${params.baysX}×${params.baysY})"
                }
                CadPlanPreviewCanvas(
                    lines = previewLines,
                    columns = previewCols,
                    titleBadge = badge,
                    widthLabel = String.format(Locale.US, "%.1f", params.planWidthM),
                    lengthLabel = String.format(Locale.US, "%.1f", params.planLengthM),
                )
            }

            // Project Name + Quick Save Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = params.projectName,
                        onValueChange = { name -> onUpdateParams { it.copy(projectName = name) } },
                        label = { Text("نام پروژه") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("project_name_input"),
                        shape = MaterialTheme.shapes.medium,
                    )
                    OutlinedButton(
                        onClick = onSaveClick,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("save_project_quick_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "ذخیره پروژه", modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = params.clientName,
                    onValueChange = { client -> onUpdateParams { it.copy(clientName = client) } },
                    label = { Text("نام مشتری / کارفرما (جهت درج در گزارش PDF)") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("client_name_input"),
                    shape = MaterialTheme.shapes.medium,
                )
            }

            // 1. General & Floors
            item {
                CollapsibleSectionCard(
                    title = "مشخصات کلی، نوع سازه و طبقات",
                    subtitle = "${params.structureSystemEnum().titleFa} • ${params.floors} طبقه • ${params.planWidthM}×${params.planLengthM} متر",
                    icon = Icons.Filled.Apartment,
                    accentColor = MaterialTheme.colorScheme.primary,
                    expanded = expandGeneral,
                    onToggle = { expandGeneral = !expandGeneral },
                    testTag = "section_general",
                ) {
                    ChoiceChipScroller(
                        label = "نوع سازه",
                        options = StructureSystemType.entries,
                        selected = params.structureSystemEnum(),
                        accentColor = MaterialTheme.colorScheme.primary,
                        optionLabel = { it.titleFa },
                        onSelect = { s -> onUpdateParams { it.copy(structureSystem = s.name) } },
                    )
                    IntStepperRow(
                        label = "تعداد طبقات سازه",
                        value = params.floors,
                        unit = "طبقه",
                        minValue = 1,
                        maxValue = 30,
                        testTagPrefix = "floors",
                        onValueChange = { v -> onUpdateParams { it.copy(floors = v) } },
                    )
                    DoubleStepperRow(
                        label = "ارتفاع هر طبقه (کف تا کف)",
                        value = params.floorHeightM,
                        unit = "متر",
                        minValue = 2.6,
                        maxValue = 5.5,
                        step = 0.1,
                        testTagPrefix = "floor_height",
                        onValueChange = { v -> onUpdateParams { it.copy(floorHeightM = v) } },
                    )
                    DoubleStepperRow(
                        label = "عرض پلان (محور X)",
                        value = params.planWidthM,
                        unit = "متر",
                        minValue = 4.0,
                        maxValue = 60.0,
                        step = 0.1,
                        testTagPrefix = "plan_width",
                        onValueChange = { v -> onUpdateParams { it.copy(planWidthM = v, customAreaPerFloorM2 = 0.0, customBeamLengthPerFloorM = 0.0) } },
                    )
                    DoubleStepperRow(
                        label = "طول پلان (محور Y)",
                        value = params.planLengthM,
                        unit = "متر",
                        minValue = 4.0,
                        maxValue = 80.0,
                        step = 0.1,
                        testTagPrefix = "plan_length",
                        onValueChange = { v -> onUpdateParams { it.copy(planLengthM = v, customAreaPerFloorM2 = 0.0, customBeamLengthPerFloorM = 0.0) } },
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "مساحت هر طبقه (دقیق X × Y):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LtrMonoText(
                                text = "${String.format(Locale.US, "%.2f", params.planWidthM * params.planLengthM)} m²",
                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IntStepperRow(
                        label = "تعداد دهانه در عرض (X)",
                        value = params.baysX,
                        unit = "دهانه",
                        minValue = 1,
                        maxValue = 10,
                        testTagPrefix = "bays_x",
                        onValueChange = { v ->
                            onUpdateParams {
                                it.copy(
                                    baysX = v,
                                    columnCount = (v + 1) * (it.baysY + 1),
                                    customBeamLengthPerFloorM = 0.0,
                                )
                            }
                        },
                    )
                    IntStepperRow(
                        label = "تعداد دهانه در طول (Y)",
                        value = params.baysY,
                        unit = "دهانه",
                        minValue = 1,
                        maxValue = 12,
                        testTagPrefix = "bays_y",
                        onValueChange = { v ->
                            onUpdateParams {
                                it.copy(
                                    baysY = v,
                                    columnCount = (it.baysX + 1) * (v + 1),
                                    customBeamLengthPerFloorM = 0.0,
                                )
                            }
                        },
                    )
                    DoubleStepperRow(
                        label = "درصد پرت و همپوشانی میلگرد",
                        value = params.wastePercent,
                        unit = "درصد",
                        minValue = 0.0,
                        maxValue = 15.0,
                        step = 1.0,
                        decimals = 0,
                        testTagPrefix = "waste_pct",
                        onValueChange = { v -> onUpdateParams { it.copy(wastePercent = v) } },
                    )
                }
            }

            // 2. Columns & Stirrups
            item {
                CollapsibleSectionCard(
                    title = "ستون‌ها، آرماتور و خاموت",
                    subtitle = "${params.columnCount} ستون ${params.columnWidthCm.toInt()}×${params.columnDepthCm.toInt()} • ${params.mainBarsPerColumn}Ø${params.mainBarDiameterMm} • خاموت Ø${params.stirrupDiameterMm}",
                    icon = Icons.Filled.ViewColumn,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    expanded = expandColumns,
                    onToggle = { expandColumns = !expandColumns },
                    testTag = "section_columns",
                ) {
                    IntStepperRow(
                        label = "تعداد کل ستون‌ها در هر طبقه",
                        value = params.columnCount,
                        unit = "ستون",
                        minValue = 4,
                        maxValue = 80,
                        testTagPrefix = "col_count",
                        onValueChange = { v -> onUpdateParams { it.copy(columnCount = v) } },
                    )
                    DoubleStepperRow(
                        label = "عرض مقطع ستون (b)",
                        value = params.columnWidthCm,
                        unit = "cm",
                        minValue = 25.0,
                        maxValue = 120.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "col_width",
                        onValueChange = { v -> onUpdateParams { it.copy(columnWidthCm = v) } },
                    )
                    DoubleStepperRow(
                        label = "عمق مقطع ستون (h)",
                        value = params.columnDepthCm,
                        unit = "cm",
                        minValue = 25.0,
                        maxValue = 120.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "col_depth",
                        onValueChange = { v -> onUpdateParams { it.copy(columnDepthCm = v) } },
                    )
                    ChoiceChipScroller(
                        label = "قطر میلگرد طولی ستون",
                        options = listOf(14, 16, 18, 20, 22, 25, 28),
                        selected = params.mainBarDiameterMm,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        optionLabel = { "Ø$it" },
                        isMono = true,
                        onSelect = { d -> onUpdateParams { it.copy(mainBarDiameterMm = d) } },
                    )
                    ChoiceChipScroller(
                        label = "تعداد میلگرد طولی در هر ستون",
                        options = listOf(4, 6, 8, 10, 12, 16),
                        selected = params.mainBarsPerColumn,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        optionLabel = { "$it شاخه" },
                        onSelect = { n -> onUpdateParams { it.copy(mainBarsPerColumn = n) } },
                    )
                    ChoiceChipScroller(
                        label = "قطر خاموت ستون",
                        options = listOf(8, 10, 12),
                        selected = params.stirrupDiameterMm,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        optionLabel = { "Ø$it" },
                        isMono = true,
                        onSelect = { d -> onUpdateParams { it.copy(stirrupDiameterMm = d) } },
                    )
                    DoubleStepperRow(
                        label = "فاصله خاموت ناحیه بحرانی (s₁)",
                        value = params.stirrupCriticalSpacingCm,
                        unit = "cm",
                        minValue = 6.0,
                        maxValue = 15.0,
                        step = 1.0,
                        decimals = 0,
                        testTagPrefix = "stirrup_s1",
                        onValueChange = { v -> onUpdateParams { it.copy(stirrupCriticalSpacingCm = v) } },
                    )
                    DoubleStepperRow(
                        label = "فاصله خاموت ناحیه میانی (s₂)",
                        value = params.stirrupMiddleSpacingCm,
                        unit = "cm",
                        minValue = 10.0,
                        maxValue = 25.0,
                        step = 2.5,
                        decimals = 1,
                        testTagPrefix = "stirrup_s2",
                        onValueChange = { v -> onUpdateParams { it.copy(stirrupMiddleSpacingCm = v) } },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("محاسبه سنجاقی و تنگ داخلی", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "فعال برای ستون‌های دارای ۶ میلگرد به بالا",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = params.includeCrossties,
                            onCheckedChange = { c -> onUpdateParams { it.copy(includeCrossties = c) } },
                            modifier = Modifier.testTag("crossties_switch"),
                        )
                    }
                    IntStepperRow(
                        label = "ضریب اورلپ / همپوشانی (× قطر میلگرد)",
                        value = params.lapSpliceFactor,
                        unit = "× d",
                        minValue = 30,
                        maxValue = 65,
                        step = 5,
                        testTagPrefix = "lap_factor",
                        onValueChange = { v -> onUpdateParams { it.copy(lapSpliceFactor = v) } },
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "طول اورلپ محاسبه‌شده",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LtrMonoText(
                                text = "${params.lapSpliceFactor} × Ø${if (params.structureSystemEnum() == StructureSystemType.MASONRY) 14 else params.mainBarDiameterMm} = ${String.format(Locale.US, "%.2f", state.result.stirrupLayout.lapLengthM)} m",
                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }

            // 3. Foundation & Cement
            item {
                CollapsibleSectionCard(
                    title = "فونداسیون، بتن مگر و عیار سیمان",
                    subtitle = buildString {
                        append("پی ${params.foundationTypeEnum().titleFa}")
                        append(" • ارتفاع ${params.foundationHeightCm.toInt()} cm")
                        if (params.foundationTypeEnum() != FoundationType.MAT) {
                            append(" • خاموت Ø${params.foundationStirrupDiameterMm}")
                        }
                        append(" • عیار ${params.cementGradeKgPerM3}")
                    },
                    icon = Icons.Filled.Foundation,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    expanded = expandFoundation,
                    onToggle = { expandFoundation = !expandFoundation },
                    testTag = "section_foundation",
                ) {
                    ChoiceChipScroller(
                        label = "نوع فونداسیون",
                        options = FoundationType.entries,
                        selected = params.foundationTypeEnum(),
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        optionLabel = { it.titleFa },
                        onSelect = { t -> onUpdateParams { it.copy(foundationType = t.name) } },
                    )
                    DoubleStepperRow(
                        label = "ارتفاع / ضخامت فونداسیون",
                        value = params.foundationHeightCm,
                        unit = "cm",
                        minValue = 35.0,
                        maxValue = 150.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "found_height",
                        onValueChange = { v -> onUpdateParams { it.copy(foundationHeightCm = v) } },
                    )
                    if (params.foundationTypeEnum() == FoundationType.STRIP) {
                        DoubleStepperRow(
                            label = "عرض نوار فونداسیون",
                            value = params.stripWidthCm,
                            unit = "cm",
                            minValue = 70.0,
                            maxValue = 250.0,
                            step = 10.0,
                            decimals = 0,
                            testTagPrefix = "strip_width",
                            onValueChange = { v -> onUpdateParams { it.copy(stripWidthCm = v) } },
                        )
                    } else if (params.foundationTypeEnum() == FoundationType.ISOLATED) {
                        DoubleStepperRow(
                            label = "ابعاد پی منفرد (مربعی)",
                            value = params.isolatedSizeCm,
                            unit = "cm",
                            minValue = 100.0,
                            maxValue = 350.0,
                            step = 10.0,
                            decimals = 0,
                            testTagPrefix = "iso_size",
                            onValueChange = { v -> onUpdateParams { it.copy(isolatedSizeCm = v) } },
                        )
                    }
                    ChoiceChipScroller(
                        label = "قطر آرماتور اصلی فونداسیون",
                        options = listOf(14, 16, 18, 20, 22),
                        selected = params.foundationBarDiameterMm,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        optionLabel = { "Ø$it" },
                        isMono = true,
                        onSelect = { d -> onUpdateParams { it.copy(foundationBarDiameterMm = d) } },
                    )
                    if (params.foundationTypeEnum() != FoundationType.MAT) {
                        ChoiceChipScroller(
                            label = "قطر خاموت فونداسیون",
                            options = listOf(8, 10, 12),
                            selected = params.foundationStirrupDiameterMm,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            optionLabel = { "Ø$it" },
                            isMono = true,
                            onSelect = { d -> onUpdateParams { it.copy(foundationStirrupDiameterMm = d) } },
                        )
                    }
                    ChoiceChipScroller(
                        label = "عیار سیمان بتن سازه‌ای (kg/m³)",
                        options = listOf(300, 350, 400),
                        selected = params.cementGradeKgPerM3,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        optionLabel = { "$it kg/m³" },
                        isMono = true,
                        onSelect = { g -> onUpdateParams { it.copy(cementGradeKgPerM3 = g) } },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("محاسبه بتن مگر زیر پی (۱۰ سانتی‌متر)", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = params.includeLeanConcrete,
                            onCheckedChange = { c -> onUpdateParams { it.copy(includeLeanConcrete = c) } },
                        )
                    }
                }
            }

            // 4. Beams, Slabs & Shear Wall
            item {
                CollapsibleSectionCard(
                    title = "تیرها، سقف و دیوار برشی",
                    subtitle = buildString {
                        append("سقف ${params.slabTypeEnum().titleFa}")
                        if (params.slabTypeEnum() == SlabType.JOIST_BLOCK) {
                            append(" (${if (params.joistInfillTypeEnum() == JoistInfillType.EPS_FOAM) "فوم ${params.foamDensityKgPerM3}kg/m³" else "بلوک"})")
                        }
                        append(" • تیر ${params.beamWidthCm.toInt()}×${params.beamDepthCm.toInt()} cm")
                    },
                    icon = Icons.Filled.Layers,
                    accentColor = MaterialTheme.colorScheme.primary,
                    expanded = expandBeamsSlab,
                    onToggle = { expandBeamsSlab = !expandBeamsSlab },
                    testTag = "section_beams_slab",
                ) {
                    ChoiceChipScroller(
                        label = "سیستم سقف",
                        options = SlabType.entries,
                        selected = params.slabTypeEnum(),
                        accentColor = MaterialTheme.colorScheme.primary,
                        optionLabel = { it.titleFa },
                        onSelect = { s -> onUpdateParams { it.copy(slabType = s.name) } },
                    )
                    if (params.slabTypeEnum() == SlabType.JOIST_BLOCK) {
                        ChoiceChipScroller(
                            label = "نوع پرکننده سقف تیرچه",
                            options = JoistInfillType.entries,
                            selected = params.joistInfillTypeEnum(),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            optionLabel = { it.titleFa },
                            onSelect = { t -> onUpdateParams { it.copy(joistInfillType = t.name) } },
                        )
                        if (params.joistInfillTypeEnum() == JoistInfillType.EPS_FOAM) {
                            ChoiceChipScroller(
                                label = "دانسیته فوم / یونولیت (kg/m³)",
                                options = listOf(12, 15, 20, 25),
                                selected = params.foamDensityKgPerM3,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                optionLabel = { "$it kg/m³" },
                                isMono = true,
                                onSelect = { d -> onUpdateParams { it.copy(foamDensityKgPerM3 = d) } },
                            )
                        }
                        ChoiceChipScroller(
                            label = "جهت تیرچه‌ریزی",
                            options = JoistDirection.entries,
                            selected = params.joistDirectionEnum(),
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { it.titleFa },
                            onSelect = { d -> onUpdateParams { it.copy(joistDirection = d.name) } },
                        )
                        ChoiceChipScroller(
                            label = "فاصله محور تا محور تیرچه‌ها (آکس به آکس)",
                            options = listOf(50.0, 60.0),
                            selected = params.joistSpacingCm,
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { "${it.toInt()} cm" },
                            isMono = true,
                            onSelect = { s -> onUpdateParams { it.copy(joistSpacingCm = s) } },
                        )
                        ChoiceChipScroller(
                            label = "ارتفاع بلوک / ضخامت فوم",
                            options = listOf(20.0, 25.0),
                            selected = params.blockHeightCm,
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { "${it.toInt()} cm" },
                            isMono = true,
                            onSelect = { h -> onUpdateParams { it.copy(blockHeightCm = h) } },
                        )
                        ChoiceChipScroller(
                            label = "قطر آرماتور منفی اتکا",
                            options = listOf(10, 12, 14),
                            selected = params.negativeBarDiameterMm,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            optionLabel = { "Ø$it" },
                            isMono = true,
                            onSelect = { d -> onUpdateParams { it.copy(negativeBarDiameterMm = d) } },
                        )
                        ChoiceChipScroller(
                            label = "تعداد میلگرد منفی اتکا روی هر تیرچه",
                            options = listOf(1, 2),
                            selected = params.negativeBarsPerJoist,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            optionLabel = { "$it شاخه" },
                            onSelect = { n -> onUpdateParams { it.copy(negativeBarsPerJoist = n) } },
                        )
                    }
                    DoubleStepperRow(
                        label = "ضخامت کل سقف (برای ارتفاع آزاد ستون)",
                        value = params.slabThicknessCm,
                        unit = "cm",
                        minValue = 20.0,
                        maxValue = 50.0,
                        step = 2.0,
                        decimals = 0,
                        testTagPrefix = "slab_thick",
                        onValueChange = { v -> onUpdateParams { it.copy(slabThicknessCm = v) } },
                    )
                    DoubleStepperRow(
                        label = "عرض تیر",
                        value = params.beamWidthCm,
                        unit = "cm",
                        minValue = 25.0,
                        maxValue = 70.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "beam_w",
                        onValueChange = { v -> onUpdateParams { it.copy(beamWidthCm = v) } },
                    )
                    DoubleStepperRow(
                        label = "ارتفاع تیر",
                        value = params.beamDepthCm,
                        unit = "cm",
                        minValue = 30.0,
                        maxValue = 80.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "beam_d",
                        onValueChange = { v -> onUpdateParams { it.copy(beamDepthCm = v) } },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("دیوار برشی دارد؟", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = params.includeShearWall,
                            onCheckedChange = { c -> onUpdateParams { it.copy(includeShearWall = c) } },
                        )
                    }
                    if (params.includeShearWall) {
                        DoubleStepperRow(
                            label = "مجموع طول دیوار برشی در طبقه",
                            value = params.shearWallLengthPerFloorM,
                            unit = "متر",
                            minValue = 2.0,
                            maxValue = 40.0,
                            step = 1.0,
                            decimals = 0,
                            testTagPrefix = "wall_len",
                            onValueChange = { v -> onUpdateParams { it.copy(shearWallLengthPerFloorM = v) } },
                        )
                    }
                }
            }

            // 5. Wall Masonry, Wallpost & Anchor Bolts
            item {
                CollapsibleSectionCard(
                    title = if (params.structureSystemEnum() == StructureSystemType.CONCRETE) "دیوارچینی، والپست و انکربولت" else "دیوارچینی (آجر / بلوک)",
                    subtitle = buildString {
                        append(params.wallUnitTypeEnum().titleFa)
                        append(" • بازشو ${params.wallOpeningPercent.toInt()}%")
                        if (params.structureSystemEnum() == StructureSystemType.CONCRETE) {
                            append(" • والپست ${params.wallPostProfileEnum().titleFa}")
                        }
                    },
                    icon = Icons.Filled.GridView,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    expanded = expandWall,
                    onToggle = { expandWall = !expandWall },
                    testTag = "section_wall_masonry",
                ) {
                    ChoiceChipScroller(
                        label = "نوع آجر یا بلوک دیواری",
                        options = WallUnitType.entries,
                        selected = params.wallUnitTypeEnum(),
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        optionLabel = { it.titleFa },
                        onSelect = { w -> onUpdateParams { it.copy(wallUnitType = w.name) } },
                    )
                    DoubleStepperRow(
                        label = "درصد کسر بازشوها (در و پنجره)",
                        value = params.wallOpeningPercent,
                        unit = "درصد",
                        minValue = 0.0,
                        maxValue = 45.0,
                        step = 5.0,
                        decimals = 0,
                        testTagPrefix = "wall_opening",
                        onValueChange = { v -> onUpdateParams { it.copy(wallOpeningPercent = v) } },
                    )
                    DoubleStepperRow(
                        label = "ضریب دیوار داخلی (نسبت به پیرامون)",
                        value = params.interiorWallRatio,
                        unit = "برابر",
                        minValue = 0.0,
                        maxValue = 2.0,
                        step = 0.2,
                        decimals = 1,
                        testTagPrefix = "interior_wall_ratio",
                        onValueChange = { v -> onUpdateParams { it.copy(interiorWallRatio = v) } },
                    )
                    if (params.structureSystemEnum() == StructureSystemType.CONCRETE) {
                        ChoiceChipScroller(
                            label = "پروفیل والپست (وادار سازه بتنی)",
                            options = WallPostProfile.entries,
                            selected = params.wallPostProfileEnum(),
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { it.titleFa },
                            isMono = true,
                            onSelect = { p -> onUpdateParams { it.copy(wallPostProfile = p.name) } },
                        )
                        ChoiceChipScroller(
                            label = "قطر انکربولت / رول‌بولت",
                            options = listOf(10, 12, 16),
                            selected = params.boltDiameterMm,
                            accentColor = MaterialTheme.colorScheme.primary,
                            optionLabel = { "M$it" },
                            isMono = true,
                            onSelect = { d -> onUpdateParams { it.copy(boltDiameterMm = d) } },
                        )
                    }
                }
            }

            // Quick live preview strip
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("برآورد لحظه‌ای پروژه", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "خاموت ستون: ${state.result.stirrupLayout.totalPerColumnPerFloor} عدد در هر ستون/طبقه",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        LtrMonoText(
                            text = "${String.format(Locale.US, "%.1f", state.result.totalRebarWithWasteKg / 1000.0)} ton",
                            style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }

        // Sticky Bottom Calculate CTA
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Button(
                onClick = onCalculateClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .height(52.dp)
                    .testTag("calculate_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("محاسبه و نمایش لیستوفر کامل", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
