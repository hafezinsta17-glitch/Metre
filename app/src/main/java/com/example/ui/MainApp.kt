package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Layers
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
import com.example.ui.screens.ConcreteFormworkScreen
import com.example.ui.screens.ImportAndInputsScreen
import com.example.ui.screens.ListoferScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.TakeoffViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(viewModel: TakeoffViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back from secondary tabs returns to Plan tab
    BackHandler(enabled = state.activeTab != AppTab.PLAN) {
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

    fun launchShareSheet() {
        val reportText = viewModel.buildShareReport()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "گزارش متره سازه - ${state.params.projectName}")
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری گزارش متره"))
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
                            Text(
                                text = when (state.activeTab) {
                                    AppTab.PLAN -> stringResource(R.string.app_name)
                                    AppTab.LISTOFER -> "لیستوفر میلگرد"
                                    AppTab.CONCRETE -> "بتن، سیمان و قالب"
                                    AppTab.PROJECTS -> "پروژه‌های ذخیره‌شده"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        actions = {
                            if (state.activeTab != AppTab.PROJECTS) {
                                IconButton(
                                    onClick = { viewModel.setShowSaveDialog(true) },
                                    modifier = Modifier.testTag("top_save_button"),
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = "ذخیره پروژه")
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
                    if (state.activeTab == AppTab.PROJECTS) {
                        FloatingActionButton(
                            onClick = { viewModel.startNewProject() },
                            modifier = Modifier.testTag("fab_new_project"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "پروژه جدید")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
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
                    if (useRail) {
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
                        Crossfade(targetState = state.activeTab, label = "tab_fade") { tab ->
                            when (tab) {
                                AppTab.PLAN -> ImportAndInputsScreen(
                                    state = state,
                                    onPickCadFile = {
                                        openCadLauncher.launch(arrayOf("*/*"))
                                    },
                                    onLoadSample = { viewModel.loadSamplePlan() },
                                    onUpdateParams = { viewModel.updateParams(it) },
                                    onCalculateClick = { viewModel.calculateAndOpenListofer() },
                                    onSaveClick = { viewModel.setShowSaveDialog(true) },
                                )
                                AppTab.LISTOFER -> ListoferScreen(
                                    state = state,
                                    onSelectCategory = { viewModel.selectCategory(it) },
                                    onSelectDiameter = { viewModel.selectDiameterFilter(it) },
                                    onShareReport = { launchShareSheet() },
                                )
                                AppTab.CONCRETE -> ConcreteFormworkScreen(
                                    state = state,
                                    onShareReport = { launchShareSheet() },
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

            if (state.showSaveDialog) {
                SaveProjectDialog(
                    initialName = state.params.projectName,
                    onDismiss = { viewModel.setShowSaveDialog(false) },
                    onConfirm = { name -> viewModel.saveCurrentProject(name) },
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.PLAN -> if (selected) Icons.Filled.Architecture else Icons.Outlined.Architecture
    AppTab.LISTOFER -> if (selected) Icons.Filled.FormatListNumbered else Icons.Outlined.FormatListNumbered
    AppTab.CONCRETE -> if (selected) Icons.Filled.Layers else Icons.Outlined.Layers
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
