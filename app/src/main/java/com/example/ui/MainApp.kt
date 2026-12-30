package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.export.PdfPrintHelper
import com.example.ui.screens.AboutDeveloperScreen
import com.example.ui.screens.ConcreteFormworkScreen
import com.example.ui.screens.CostEstimateScreen
import com.example.ui.screens.ImportAndInputsScreen
import com.example.ui.screens.ListoferScreen
import com.example.ui.screens.OfficeProfileScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.TakeoffViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(viewModel: TakeoffViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val officeProfile by viewModel.officeProfile.collectAsStateWithLifecycle()
    val costEstimate by viewModel.costEstimate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back from secondary tabs returns to Plan tab
    val isOverlayOpen = state.showOfficeScreen || state.showAboutScreen
    BackHandler(enabled = !isOverlayOpen && state.activeTab != AppTab.PLAN) {
        viewModel.selectTab(AppTab.PLAN)
    }

    // Zero-permission SAF document picker for DWG / DXF files
    val openCadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCadUri(context, uri)
        }
    }

    fun launchTextShareSheet() {
        val reportText = viewModel.buildShareReport()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "گزارش متره سازه - ${state.params.projectName}")
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری گزارش متنی"))
    }

    fun launchPdfShareSheet(pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "گزارش PDF متره سازه - ${state.params.projectName}",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "اشتراک‌گذاری گزارش PDF"))
    }

    fun launchPdfPrint(pdfFile: File) {
        val jobTitle = if (state.exportCostReport) {
            "چاپ برآورد هزینه - ${state.params.projectName}"
        } else {
            "چاپ متره سازه - ${state.params.projectName}"
        }
        PdfPrintHelper.printPdfFile(context, pdfFile, jobTitle)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            val logoFile = remember(officeProfile.logoPath) {
                                officeProfile.logoPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (!isOverlayOpen && logoFile != null) {
                                    AsyncImage(
                                        model = logoFile,
                                        contentDescription = "لوگوی دفتر فنی",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                }
                                Text(
                                    text = when {
                                        state.showOfficeScreen -> "دفتر فنی مهندسی"
                                        state.showAboutScreen -> "درباره توسعه‌دهنده"
                                        else -> when (state.activeTab) {
                                            AppTab.PLAN -> officeProfile.officeName.ifBlank { stringResource(R.string.app_name) }
                                            AppTab.LISTOFER -> "لیستوفر میلگرد"
                                            AppTab.CONCRETE -> "بتن و قالب"
                                            AppTab.COST -> "برآورد هزینه"
                                            AppTab.PROJECTS -> "پروژه‌ها"
                                        }
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            if (!isOverlayOpen) {
                                IconButton(
                                    onClick = { viewModel.setShowOfficeScreen(true) },
                                    modifier = Modifier.testTag("top_office_button"),
                                ) {
                                    Icon(Icons.Filled.Business, contentDescription = "تنظیمات دفتر فنی مهندسی")
                                }
                                if (state.activeTab != AppTab.PROJECTS) {
                                    IconButton(
                                        onClick = {
                                            viewModel.setShowExportDialog(
                                                show = true,
                                                isCostReport = state.activeTab == AppTab.COST,
                                            )
                                        },
                                        modifier = Modifier.testTag("top_pdf_button"),
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "خروجی PDF گزارش")
                                    }
                                    IconButton(
                                        onClick = { viewModel.setShowSaveDialog(true) },
                                        modifier = Modifier.testTag("top_save_button"),
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = "ذخیره پروژه")
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.setShowAboutScreen(true) },
                                    modifier = Modifier.testTag("top_about_button"),
                                ) {
                                    Icon(Icons.Outlined.Info, contentDescription = "درباره توسعه‌دهنده")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                    )
                },
                floatingActionButton = {
                    if (!isOverlayOpen && state.activeTab == AppTab.PROJECTS) {
                        FloatingActionButton(
                            onClick = { viewModel.startNewProject() },
                            modifier = Modifier.testTag("fab_new_project"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "پروژه جدید")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail && !isOverlayOpen) {
                        NavigationBar {
                            AppTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.labelFa,
                                        )
                                    },
                                    label = { Text(tab.labelFa, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail && !isOverlayOpen) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            AppTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.labelFa,
                                        )
                                    },
                                    label = { Text(tab.labelFa) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            state.showOfficeScreen -> OfficeProfileScreen(
                                initialProfile = officeProfile,
                                onSave = { viewModel.saveOfficeProfile(it) },
                                onPickLogoUri = { viewModel.importOfficeLogo(it) },
                                onRemoveLogo = { viewModel.removeOfficeLogo() },
                                onBack = { viewModel.setShowOfficeScreen(false) },
                            )
                            state.showAboutScreen -> AboutDeveloperScreen(
                                onBack = { viewModel.setShowAboutScreen(false) },
                            )
                            else -> Crossfade(targetState = state.activeTab, label = "tab_fade") { tab ->
                                when (tab) {
                                    AppTab.PLAN -> ImportAndInputsScreen(
                                        state = state,
                                        onPickCadFile = {
                                            openCadLauncher.launch(arrayOf("*/*"))
                                        },
                                        onLoadSample = { viewModel.loadSamplePlan() },
                                        onOverrideCadUnit = { scale -> viewModel.overrideCadUnit(scale) },
                                        onSelectCadCandidate = { idx -> viewModel.selectCadCandidate(idx) },
                                        onSelectCadBoundsOption = { key -> viewModel.selectCadBoundsOption(key) },
                                        onUpdateParams = { viewModel.updateParams(it) },
                                        onCalculateClick = { viewModel.calculateAndOpenListofer() },
                                        onSaveClick = { viewModel.setShowSaveDialog(true) },
                                    )
                                    AppTab.LISTOFER -> ListoferScreen(
                                        state = state,
                                        onSelectCategory = { viewModel.selectCategory(it) },
                                        onSelectDiameter = { viewModel.selectDiameterFilter(it) },
                                        onShareReport = { viewModel.setShowExportDialog(true, isCostReport = false) },
                                    )
                                    AppTab.CONCRETE -> ConcreteFormworkScreen(
                                        state = state,
                                        onShareReport = { viewModel.setShowExportDialog(true, isCostReport = false) },
                                    )
                                    AppTab.COST -> CostEstimateScreen(
                                        projectName = state.params.projectName,
                                        builtAreaM2 = state.result.totalBuiltAreaM2,
                                        estimate = costEstimate,
                                        priceResetVersion = state.priceResetVersion,
                                        onPriceChange = { key, price -> viewModel.updateMaterialPrice(key, price) },
                                        onConcreteModeChange = { viewModel.setConcreteCostMode(it) },
                                        onClearAllPrices = { viewModel.clearAllMaterialPrices() },
                                        onExportPdf = { viewModel.setShowExportDialog(true, isCostReport = true) },
                                    )
                                    AppTab.PROJECTS -> ProjectsScreen(
                                        projects = savedProjects,
                                        searchQuery = state.projectSearchQuery,
                                        onSearchChange = { viewModel.updateSearchQuery(it) },
                                        onOpenProject = { viewModel.loadProject(it) },
                                        onDeleteProject = { viewModel.deleteProject(it) },
                                        onStartNew = { viewModel.startNewProject() },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.showSaveDialog) {
                SaveProjectDialog(
                    initialName = state.params.projectName,
                    onDismiss = { viewModel.setShowSaveDialog(false) },
                    onConfirm = { name -> viewModel.saveCurrentProject(name) },
                )
            }

            if (state.showExportDialog) {
                ExportPdfDialog(
                    dialogTitle = if (state.exportCostReport) "خروجی PDF برآورد هزینه" else "خروجی PDF و اشتراک‌گذاری",
                    initialProjectName = state.params.projectName,
                    initialClientName = state.params.clientName,
                    officeName = officeProfile.officeName,
                    hasLogo = officeProfile.logoPath.isNotBlank() && File(officeProfile.logoPath).exists(),
                    isExporting = state.isExportingPdf,
                    onOpenOfficeSettings = {
                        viewModel.setShowExportDialog(false)
                        viewModel.setShowOfficeScreen(true)
                    },
                    onDismiss = { if (!state.isExportingPdf) viewModel.setShowExportDialog(false) },
                    onExportPdf = { projectName, clientName ->
                        viewModel.exportPdf(
                            context = context,
                            projectName = projectName,
                            clientName = clientName,
                            onPdfReady = { pdfFile -> launchPdfShareSheet(pdfFile) },
                        )
                    },
                    onPrintPdf = { projectName, clientName ->
                        viewModel.exportPdf(
                            context = context,
                            projectName = projectName,
                            clientName = clientName,
                            onPdfReady = { pdfFile -> launchPdfPrint(pdfFile) },
                        )
                    },
                    onShareText = { projectName, clientName ->
                        viewModel.updateParams { it.copy(projectName = projectName, clientName = clientName) }
                        viewModel.setShowExportDialog(false)
                        launchTextShareSheet()
                    },
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.PLAN -> if (selected) Icons.Filled.Architecture else Icons.Outlined.Architecture
    AppTab.LISTOFER -> if (selected) Icons.Filled.FormatListNumbered else Icons.Outlined.FormatListNumbered
    AppTab.CONCRETE -> if (selected) Icons.Filled.Layers else Icons.Outlined.Layers
    AppTab.COST -> if (selected) Icons.Filled.Payments else Icons.Outlined.Payments
    AppTab.PROJECTS -> if (selected) Icons.Filled.FolderOpen else Icons.Outlined.FolderOpen
}

@Composable
private fun SaveProjectDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ذخیره پروژه") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("نام پروژه") },
                singleLine = true,
                modifier = Modifier.testTag("save_dialog_name_input"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                modifier = Modifier.testTag("save_dialog_confirm"),
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}

@Composable
private fun ExportPdfDialog(
    dialogTitle: String = "خروجی PDF و اشتراک‌گذاری",
    initialProjectName: String,
    initialClientName: String,
    officeName: String,
    hasLogo: Boolean,
    isExporting: Boolean,
    onOpenOfficeSettings: () -> Unit,
    onDismiss: () -> Unit,
    onExportPdf: (projectName: String, clientName: String) -> Unit,
    onPrintPdf: (projectName: String, clientName: String) -> Unit,
    onShareText: (projectName: String, clientName: String) -> Unit,
) {
    var projectName by remember(initialProjectName) { mutableStateOf(initialProjectName) }
    var clientName by remember(initialClientName) { mutableStateOf(initialClientName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("نام پروژه") },
                    singleLine = true,
                    enabled = !isExporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_project_name_input"),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = clientName,
                    onValueChange = { clientName = it },
                    label = { Text("نام مشتری / کارفرما") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    enabled = !isExporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_client_name_input"),
                    shape = MaterialTheme.shapes.medium,
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (officeName.isNotBlank()) "سربرگ دفتر فنی: $officeName" else "سربرگ دفتر فنی تنظیم نشده است",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (hasLogo) "لوگوی دفتر فنی و مشخصات تماس در بالای گزارش PDF درج می‌شود."
                            else "برای درج نام، شماره پروانه و لوگو در سربرگ PDF، مشخصات دفتر فنی را تکمیل کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (officeName.isBlank() || !hasLogo) {
                            TextButton(
                                onClick = onOpenOfficeSettings,
                                enabled = !isExporting,
                                modifier = Modifier.testTag("export_open_office_button"),
                            ) {
                                Icon(Icons.Filled.Business, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تنظیم مشخصات دفتر فنی و لوگو")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { onPrintPdf(projectName, clientName) },
                    enabled = !isExporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_print_pdf_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("چاپ مستقیم گزارش PDF")
                }

                OutlinedButton(
                    onClick = { onShareText(projectName, clientName) },
                    enabled = !isExporting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_share_text_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اشتراک‌گذاری به صورت متن")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExportPdf(projectName, clientName) },
                enabled = !isExporting,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("export_generate_pdf_button"),
                shape = MaterialTheme.shapes.medium,
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("در حال ساخت PDF...")
                } else {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ساخت و اشتراک‌گذاری PDF")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting,
                modifier = Modifier.testTag("export_cancel_button"),
            ) {
                Text("انصراف")
            }
        },
    )
}
