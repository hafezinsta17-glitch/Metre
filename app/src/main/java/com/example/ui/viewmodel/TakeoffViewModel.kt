package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.calculator.ConcreteCostMode
import com.example.data.calculator.CostEstimateSummary
import com.example.data.calculator.CostEstimator
import com.example.data.calculator.StructuralCalculator
import com.example.data.export.CostPdfReportGenerator
import com.example.data.export.PdfReportGenerator
import com.example.data.local.OfficeProfile
import com.example.data.local.OfficeProfileRepository
import com.example.data.local.ProjectEntity
import com.example.data.model.CadFileKind
import com.example.data.model.CadPlanData
import com.example.data.model.ElementCategory
import com.example.data.model.FoundationType
import com.example.data.model.SlabType
import com.example.data.model.StructuralParams
import com.example.data.model.TakeoffResult
import com.example.data.parser.CadPlanParser
import com.example.data.repository.MaterialPriceRepository
import com.example.data.repository.ProjectRepository
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppTab(val labelFa: String) {
    PLAN("ورود پلان"),
    LISTOFER("لیستوفر"),
    CONCRETE("بتن و قالب"),
    COST("هزینه"),
    PROJECTS("پروژه‌ها"),
}

data class TakeoffUiState(
    val activeTab: AppTab = AppTab.PLAN,
    val params: StructuralParams = StructuralParams(),
    val cadPlan: CadPlanData = CadPlanData(),
    val result: TakeoffResult = StructuralCalculator.calculate(StructuralParams()),
    val selectedCategory: ElementCategory = ElementCategory.ALL,
    val selectedDiameterFilter: Int? = null,
    val isParsingFile: Boolean = false,
    val projectSearchQuery: String = "",
    val editingProjectId: Int = 0,
    val showSaveDialog: Boolean = false,
    val showOfficeScreen: Boolean = false,
    val showAboutScreen: Boolean = false,
    val showExportDialog: Boolean = false,
    val exportCostReport: Boolean = false,
    val isExportingPdf: Boolean = false,
    val priceResetVersion: Int = 0,
)

class TakeoffViewModel(
    private val repository: ProjectRepository,
    private val officeProfileRepository: OfficeProfileRepository,
    private val materialPriceRepository: MaterialPriceRepository,
) : ViewModel() {

    private val moshi: Moshi = Moshi.Builder().build()
    private val paramsAdapter = moshi.adapter(StructuralParams::class.java)

    private val _uiState = MutableStateFlow(TakeoffUiState())
    val uiState: StateFlow<TakeoffUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val officeProfile: StateFlow<OfficeProfile> = officeProfileRepository.officeProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OfficeProfile())

    val materialPrices: StateFlow<Map<String, Long>> = materialPriceRepository.priceMapFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val costEstimate: StateFlow<CostEstimateSummary> = combine(_uiState, materialPrices) { state, prices ->
        CostEstimator.calculate(state.params, state.result, prices)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CostEstimator.calculate(
            StructuralParams(),
            StructuralCalculator.calculate(StructuralParams()),
            emptyMap(),
        ),
    )

    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent = _toastEvent.asSharedFlow()

    private var lastCadBytes: ByteArray? = null
    private var lastCadFileName: String = ""

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateParams(transform: (StructuralParams) -> StructuralParams) {
        _uiState.update { state ->
            val updated = transform(state.params)
            state.copy(
                params = updated,
                result = StructuralCalculator.calculate(updated),
            )
        }
    }

    fun calculateAndOpenListofer() {
        _uiState.update { state ->
            state.copy(
                result = StructuralCalculator.calculate(state.params),
                activeTab = AppTab.LISTOFER,
            )
        }
    }

    fun selectCategory(category: ElementCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun selectDiameterFilter(diameterMm: Int?) {
        _uiState.update { state ->
            state.copy(selectedDiameterFilter = if (state.selectedDiameterFilter == diameterMm) null else diameterMm)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(projectSearchQuery = query) }
    }

    fun setShowSaveDialog(show: Boolean) {
        _uiState.update { it.copy(showSaveDialog = show) }
    }

    fun setShowOfficeScreen(show: Boolean) {
        _uiState.update { it.copy(showOfficeScreen = show, showAboutScreen = if (show) false else it.showAboutScreen) }
    }

    fun setShowAboutScreen(show: Boolean) {
        _uiState.update { it.copy(showAboutScreen = show, showOfficeScreen = if (show) false else it.showOfficeScreen) }
    }

    fun setShowExportDialog(show: Boolean, isCostReport: Boolean = false) {
        _uiState.update { it.copy(showExportDialog = show, exportCostReport = if (show) isCostReport else it.exportCostReport) }
    }

    fun updateMaterialPrice(materialKey: String, unitPriceRial: Long) {
        viewModelScope.launch {
            materialPriceRepository.setPrice(materialKey, unitPriceRial)
        }
    }

    fun setConcreteCostMode(mode: ConcreteCostMode) {
        viewModelScope.launch {
            materialPriceRepository.setPrice(
                CostEstimator.KEY_CONCRETE_MODE,
                if (mode == ConcreteCostMode.READY_MIX) 1L else 0L,
            )
        }
    }

    fun clearAllMaterialPrices() {
        viewModelScope.launch {
            materialPriceRepository.clearAll()
            _uiState.update { it.copy(priceResetVersion = it.priceResetVersion + 1) }
            _toastEvent.emit("تمام قیمت‌های ذخیره‌شده پاک‌سازی شدند")
        }
    }

    fun exportPdf(
        context: Context,
        projectName: String,
        clientName: String,
        onPdfReady: (File) -> Unit,
    ) {
        val currentState = _uiState.value
        if (currentState.isExportingPdf) return
        val cleanProject = projectName.trim().ifBlank { currentState.params.projectName.ifBlank { "پروژه جدید" } }
        val cleanClient = clientName.trim()
        val updatedParams = currentState.params.copy(
            projectName = cleanProject,
            clientName = cleanClient,
        )
        val updatedResult = StructuralCalculator.calculate(updatedParams)
        val profile = officeProfile.value
        val prices = materialPrices.value
        val isCost = currentState.exportCostReport

        _uiState.update {
            it.copy(
                params = updatedParams,
                result = updatedResult,
                isExportingPdf = true,
            )
        }

        viewModelScope.launch {
            try {
                val appContext = context.applicationContext
                val pdfFile = withContext(Dispatchers.IO) {
                    if (isCost) {
                        val estimate = CostEstimator.calculate(updatedParams, updatedResult, prices)
                        CostPdfReportGenerator.generateCostReportPdf(
                            context = appContext,
                            params = updatedParams,
                            result = updatedResult,
                            estimate = estimate,
                            officeProfile = profile,
                            clientNameOverride = cleanClient,
                        )
                    } else {
                        PdfReportGenerator.generateReportPdf(
                            context = appContext,
                            params = updatedParams,
                            result = updatedResult,
                            officeProfile = profile,
                            clientNameOverride = cleanClient,
                            sourceFileName = currentState.cadPlan.fileName,
                        )
                    }
                }
                _uiState.update { it.copy(isExportingPdf = false, showExportDialog = false) }
                onPdfReady(pdfFile)
            } catch (e: Exception) {
                _uiState.update { it.copy(isExportingPdf = false) }
                _toastEvent.emit("خطا در ساخت فایل PDF: ${e.localizedMessage ?: "نامشخص"}")
            }
        }
    }

    fun saveOfficeProfile(profile: OfficeProfile) {
        viewModelScope.launch {
            officeProfileRepository.saveProfile(profile.copy(logoPath = officeProfile.value.logoPath))
            _toastEvent.emit("مشخصات دفتر فنی ذخیره شد")
            _uiState.update { it.copy(showOfficeScreen = false) }
        }
    }

    fun importOfficeLogo(uri: Uri) {
        viewModelScope.launch {
            val savedPath = officeProfileRepository.importLogoFromUri(uri)
            if (savedPath != null) {
                officeProfileRepository.saveProfile(officeProfile.value.copy(logoPath = savedPath))
                _toastEvent.emit("لوگوی دفتر فنی با موفقیت ثبت شد")
            } else {
                _toastEvent.emit("خطا در بارگذاری تصویر لوگو")
            }
        }
    }

    fun removeOfficeLogo() {
        viewModelScope.launch {
            val current = officeProfile.value
            officeProfileRepository.deleteLogoFile(current.logoPath)
            officeProfileRepository.saveProfile(current.copy(logoPath = ""))
            _toastEvent.emit("لوگوی دفتر فنی حذف شد")
        }
    }

    fun importCadUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isParsingFile = true) }
            try {
                val (fileName, sizeHint, rawBytes) = withContext(Dispatchers.IO) {
                    val (name, sz) = queryFileMeta(context, uri)
                    val maxBytes = 8 * 1024 * 1024
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().let { raw -> if (raw.size > maxBytes) raw.copyOf(maxBytes) else raw }
                    } ?: ByteArray(0)
                    Triple(name, sz, bytes)
                }
                if (rawBytes.isNotEmpty()) {
                    lastCadBytes = rawBytes
                    lastCadFileName = fileName
                }
                val parsed = withContext(Dispatchers.IO) {
                    if (rawBytes.isNotEmpty()) {
                        CadPlanParser.parseBytes(fileName, rawBytes, sizeHint)
                    } else {
                        CadPlanData(
                            fileName = fileName,
                            statusMessage = "امکان باز کردن فایل انتخاب‌شده وجود نداشت.",
                            isWarning = true,
                        )
                    }
                }

                _uiState.update { state ->
                    val nextParams = applyParsedDefaults(state.params, parsed)
                    state.copy(
                        cadPlan = parsed,
                        params = nextParams,
                        result = StructuralCalculator.calculate(nextParams),
                        isParsingFile = false,
                    )
                }
                _toastEvent.emit(
                    if (parsed.kind == CadFileKind.DXF_PARSED) "فایل DXF با ابعاد دقیق ${parsed.planWidthM}×${parsed.planLengthM} متر تحلیل شد"
                    else if (parsed.kind == CadFileKind.DWG_BINARY) "هدر فایل DWG خوانده شد؛ لطفاً ابعاد را تأیید کنید"
                    else "بررسی فایل انجام شد"
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isParsingFile = false,
                        cadPlan = CadPlanData(
                            fileName = "خطا در فایل",
                            statusMessage = "خطا در خواندن فایل: ${e.localizedMessage ?: "نامشخص"}",
                            isWarning = true,
                        ),
                    )
                }
            }
        }
    }

    fun loadSamplePlan() {
        viewModelScope.launch {
            val sample = withContext(Dispatchers.Default) { CadPlanParser.buildSampleDxf() }
            _uiState.update { state ->
                val updatedParams = state.params.copy(
                    projectName = "ساختمان نمونه ۱۰×۱۵",
                    planWidthM = 10.0,
                    planLengthM = 15.0,
                    customAreaPerFloorM2 = 0.0,
                    baysX = 2,
                    baysY = 3,
                    floors = 1,
                    columnCount = sample.detectedColumnCount.coerceAtLeast(12),
                    customBeamLengthPerFloorM = sample.beamTotalLengthM,
                    foundationType = FoundationType.STRIP.name,
                    slabType = SlabType.JOIST_BLOCK.name,
                )
                state.copy(
                    cadPlan = sample,
                    params = updatedParams,
                    result = StructuralCalculator.calculate(updatedParams),
                    editingProjectId = 0,
                )
            }
            _toastEvent.emit("پلان نمونه DXF بارگذاری شد")
        }
    }

    fun saveCurrentProject(customName: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val cleanName = customName.trim().ifBlank { state.params.projectName.ifBlank { "پروژه جدید" } }
            val updatedParams = state.params.copy(projectName = cleanName)
            val result = StructuralCalculator.calculate(updatedParams)
            val json = paramsAdapter.toJson(updatedParams)
            val entity = ProjectEntity(
                id = state.editingProjectId,
                name = cleanName,
                sourceFileName = state.cadPlan.fileName,
                floors = updatedParams.floors,
                columnCount = updatedParams.columnCount,
                totalRebarKg = result.totalRebarWithWasteKg,
                totalConcreteM3 = result.totalConcreteM3,
                totalFormworkM2 = result.totalFormworkM2,
                paramsJson = json,
                updatedAt = System.currentTimeMillis(),
            )
            val newId = repository.saveProject(entity).toInt()
            _uiState.update {
                it.copy(
                    params = updatedParams,
                    result = result,
                    editingProjectId = if (state.editingProjectId == 0) newId else state.editingProjectId,
                    showSaveDialog = false,
                )
            }
            _toastEvent.emit("پروژه «$cleanName» ذخیره شد")
        }
    }

    fun loadProject(project: ProjectEntity) {
        val parsed = runCatching { paramsAdapter.fromJson(project.paramsJson) }.getOrNull() ?: return
        _uiState.update {
            it.copy(
                params = parsed,
                result = StructuralCalculator.calculate(parsed),
                cadPlan = CadPlanData(
                    fileName = project.sourceFileName,
                    statusMessage = if (project.sourceFileName.isNotBlank()) "بارگذاری‌شده از تاریخچه: ${project.sourceFileName}" else "",
                ),
                editingProjectId = project.id,
                activeTab = AppTab.PLAN,
            )
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            repository.deleteProject(project.id)
            _toastEvent.emit("پروژه حذف شد")
        }
    }

    fun overrideCadUnit(scaleToMeters: Double) {
        val bytes = lastCadBytes ?: return
        val fileName = lastCadFileName.ifBlank { _uiState.value.cadPlan.fileName }
        viewModelScope.launch {
            _uiState.update { it.copy(isParsingFile = true) }
            val parsed = withContext(Dispatchers.IO) {
                CadPlanParser.parseBytes(
                    fileName = fileName,
                    bytes = bytes,
                    fileSizeHint = bytes.size.toLong(),
                    forcedScaleToMeters = scaleToMeters,
                )
            }
            _uiState.update { state ->
                val nextParams = applyParsedDefaults(state.params, parsed)
                state.copy(
                    cadPlan = parsed,
                    params = nextParams,
                    result = StructuralCalculator.calculate(nextParams),
                    isParsingFile = false,
                )
            }
            _toastEvent.emit("ابعاد پلان بر اساس واحد انتخابی به‌روزرسانی شد")
        }
    }

    fun selectCadCandidate(candidateIndex: Int) {
        val currentCad = _uiState.value.cadPlan
        val updatedCad = CadPlanParser.applyCandidatePlan(currentCad, candidateIndex)
        if (updatedCad == currentCad) return
        _uiState.update { state ->
            val nextParams = applyParsedDefaults(state.params, updatedCad)
            state.copy(
                cadPlan = updatedCad,
                params = nextParams,
                result = StructuralCalculator.calculate(nextParams),
            )
        }
    }

    fun selectCadBoundsOption(optionKey: String) {
        val currentCad = _uiState.value.cadPlan
        val updatedCad = CadPlanParser.applyBoundsOption(currentCad, optionKey)
        if (updatedCad == currentCad) return
        _uiState.update { state ->
            val nextParams = applyParsedDefaults(state.params, updatedCad)
            state.copy(
                cadPlan = updatedCad,
                params = nextParams,
                result = StructuralCalculator.calculate(nextParams),
            )
        }
    }

    fun startNewProject() {
        lastCadBytes = null
        lastCadFileName = ""
        val fresh = StructuralParams()
        _uiState.update {
            it.copy(
                params = fresh,
                cadPlan = CadPlanData(),
                result = StructuralCalculator.calculate(fresh),
                editingProjectId = 0,
                activeTab = AppTab.PLAN,
            )
        }
    }

    fun buildShareReport(): String {
        val state = _uiState.value
        return if (state.exportCostReport) {
            val estimate = CostEstimator.calculate(state.params, state.result, materialPrices.value)
            CostEstimator.formatShareCostReport(
                params = state.params,
                result = state.result,
                estimate = estimate,
                officeProfile = officeProfile.value,
            )
        } else {
            StructuralCalculator.formatShareReport(
                params = state.params,
                result = state.result,
                fileName = state.cadPlan.fileName,
                officeProfile = officeProfile.value,
            )
        }
    }

    private fun applyParsedDefaults(current: StructuralParams, parsed: CadPlanData): StructuralParams {
        return if (parsed.kind == CadFileKind.DXF_PARSED) {
            val nextW = if (parsed.planWidthM > 1.0) parsed.planWidthM else current.planWidthM
            val nextL = if (parsed.planLengthM > 1.0) parsed.planLengthM else current.planLengthM
            current.copy(
                projectName = parsed.fileName.substringBeforeLast(".").ifBlank { current.projectName },
                planWidthM = nextW,
                planLengthM = nextL,
                customAreaPerFloorM2 = 0.0, // Always exact X * Y
                baysX = if (parsed.detectedBaysX in 1..10) parsed.detectedBaysX else current.baysX,
                baysY = if (parsed.detectedBaysY in 1..12) parsed.detectedBaysY else current.baysY,
                columnCount = if (parsed.detectedColumnCount > 0) parsed.detectedColumnCount else current.columnCount,
                customBeamLengthPerFloorM = if (parsed.beamTotalLengthM > 2.0) parsed.beamTotalLengthM else 0.0,
            )
        } else if (parsed.kind == CadFileKind.DWG_BINARY) {
            current.copy(
                projectName = parsed.fileName.substringBeforeLast(".").ifBlank { current.projectName },
                columnCount = if (parsed.detectedColumnCount >= 4) parsed.detectedColumnCount else current.columnCount,
            )
        } else {
            current
        }
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = "plan.dwg"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    class Factory(
        private val repository: ProjectRepository,
        private val officeProfileRepository: OfficeProfileRepository,
        private val materialPriceRepository: MaterialPriceRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TakeoffViewModel(repository, officeProfileRepository, materialPriceRepository) as T
        }
    }
}
