package com.example.data.model

import com.squareup.moshi.JsonClass

enum class FoundationType(val titleFa: String, val subtitleFa: String) {
    STRIP("نواری", "پی نواری دوطرفه زیر محور ستون‌ها"),
    MAT("گسترده", "دال یکپارچه بتنی زیر کل پلان"),
    ISOLATED("منفرد", "فونداسیون تک زیر هر ستون با شناژ رابط"),
}

enum class SlabType(val titleFa: String, val equivalentConcreteM: Double, val needsSoffitFormwork: Boolean, val rebarKgPerM2: Double) {
    JOIST_BLOCK("تیرچه بلوک", 0.12, false, 7.5),
    SOLID_SLAB("دال توپر بتنی", 0.18, true, 16.0),
    WAFFLE("وافل / یوبوت", 0.22, true, 14.5),
}

enum class JoistInfillType(val titleFa: String, val unitLengthCm: Double) {
    CLAY_BLOCK("بلوک سفالی / سیمانی", 20.0),
    EPS_FOAM("فوم (یونولیت سقفی)", 200.0),
}

enum class JoistDirection(val titleFa: String) {
    SPAN_X("جهت عرضی (X)"),
    SPAN_Y("جهت طولی (Y)"),
}

enum class CadFileKind {
    NONE,
    DWG_BINARY,
    DXF_PARSED,
    SAMPLE_DXF,
}

enum class RebarShapeType {
    STRAIGHT,
    L_HOOK,
    STIRRUP_135,
    CROSSTIE,
    U_BAR,
}

enum class ElementCategory(val titleFa: String) {
    ALL("همه"),
    COLUMN("ستون‌ها"),
    FOUNDATION("فونداسیون"),
    BEAM("تیرها"),
    SLAB("سقف"),
}

data class CadLine(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val layer: String,
    val kind: String = "LINE", // LINE, BEAM, FOUNDATION, AXIS
)

data class CadColumnPoint(
    val x: Double,
    val y: Double,
    val widthM: Double,
    val depthM: Double,
    val layer: String,
    val label: String = "",
)

data class CadPlanData(
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val kind: CadFileKind = CadFileKind.NONE,
    val dwgVersionCode: String = "",
    val dwgVersionLabel: String = "",
    val detectedUnit: String = "متر (فرض پیش‌فرض)",
    val layers: List<String> = emptyList(),
    val detectedTokens: List<String> = emptyList(),
    val entityCount: Int = 0,
    val detectedColumnCount: Int = 0,
    val planWidthM: Double = 0.0,
    val planLengthM: Double = 0.0,
    val beamTotalLengthM: Double = 0.0,
    val lines: List<CadLine> = emptyList(),
    val columns: List<CadColumnPoint> = emptyList(),
    val statusMessage: String = "",
    val isWarning: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class StructuralParams(
    val projectName: String = "ساختمان مسکونی جدید",
    // Plan & General
    val planWidthM: Double = 10.0,
    val planLengthM: Double = 15.0,
    val baysX: Int = 3,
    val baysY: Int = 4,
    val floors: Int = 4,
    val floorHeightM: Double = 3.20,
    val slabThicknessCm: Double = 30.0,
    val wastePercent: Double = 5.0,
    // Columns & Stirrups
    val columnCount: Int = 12,
    val columnWidthCm: Double = 40.0,
    val columnDepthCm: Double = 40.0,
    val columnCoverCm: Double = 4.0,
    val mainBarDiameterMm: Int = 18,
    val mainBarsPerColumn: Int = 8,
    val stirrupDiameterMm: Int = 10,
    val stirrupCriticalSpacingCm: Double = 10.0,
    val stirrupMiddleSpacingCm: Double = 20.0,
    val includeCrossties: Boolean = true,
    val lapSpliceFactor: Int = 45, // 40d - 50d
    // Foundation
    val foundationType: String = FoundationType.STRIP.name,
    val foundationHeightCm: Double = 70.0,
    val stripWidthCm: Double = 120.0,
    val isolatedSizeCm: Double = 180.0,
    val foundationBarDiameterMm: Int = 16,
    val foundationStirrupDiameterMm: Int = 10,
    val foundationBarSpacingCm: Double = 15.0,
    val includeLeanConcrete: Boolean = true,
    // Beams & Slab
    val beamWidthCm: Double = 40.0,
    val beamDepthCm: Double = 45.0,
    val beamMainBarDiameterMm: Int = 18,
    val beamStirrupDiameterMm: Int = 8,
    val beamStirrupSpacingCm: Double = 15.0,
    val customBeamLengthPerFloorM: Double = 0.0, // 0 means auto from grid
    val slabType: String = SlabType.JOIST_BLOCK.name,
    // Joist-Block / EPS Foam & Negative Support Reinforcement (منفی اتکا)
    val joistInfillType: String = JoistInfillType.CLAY_BLOCK.name,
    val joistDirection: String = JoistDirection.SPAN_X.name,
    val joistSpacingCm: Double = 50.0, // 50 or 60 cm
    val blockHeightCm: Double = 25.0, // 20 or 25 cm
    val foamDensityKgPerM3: Int = 15, // 12, 15, 20, 25 kg/m³
    val negativeBarDiameterMm: Int = 12, // 10, 12, 14 mm
    val negativeBarsPerJoist: Int = 1, // 1 or 2 bars per joist support
    // Concrete & Cement
    val cementGradeKgPerM3: Int = 350, // 300, 350, 400
    val includeShearWall: Boolean = false,
    val shearWallLengthPerFloorM: Double = 6.0,
    val shearWallThicknessCm: Double = 25.0,
) {
    fun foundationTypeEnum(): FoundationType =
        runCatching { FoundationType.valueOf(foundationType) }.getOrDefault(FoundationType.STRIP)

    fun slabTypeEnum(): SlabType =
        runCatching { SlabType.valueOf(slabType) }.getOrDefault(SlabType.JOIST_BLOCK)

    fun joistInfillTypeEnum(): JoistInfillType =
        runCatching { JoistInfillType.valueOf(joistInfillType) }.getOrDefault(JoistInfillType.CLAY_BLOCK)

    fun joistDirectionEnum(): JoistDirection =
        runCatching { JoistDirection.valueOf(joistDirection) }.getOrDefault(JoistDirection.SPAN_X)

    val effectiveBeamLengthPerFloorM: Double
        get() = if (customBeamLengthPerFloorM > 0.0) {
            customBeamLengthPerFloorM
        } else {
            ((baysY + 1) * planWidthM) + ((baysX + 1) * planLengthM)
        }
}

data class ListoferItem(
    val mark: String,
    val category: ElementCategory,
    val descriptionFa: String,
    val diameterMm: Int,
    val shape: RebarShapeType,
    val dimALabel: String,
    val dimBLabel: String = "",
    val hookLabel: String = "",
    val count: Int,
    val unitLengthM: Double,
    val totalLengthM: Double,
    val unitWeightKgPerM: Double,
    val totalWeightKg: Double,
    val stockBars12m: Int,
    val spacingNoteFa: String = "",
)

data class DiameterSummary(
    val diameterMm: Int,
    val totalLengthM: Double,
    val totalWeightKg: Double,
    val stockBars12m: Int,
)

data class ColumnStirrupLayout(
    val clearHeightM: Double,
    val criticalLengthM: Double,
    val middleLengthM: Double,
    val criticalSpacingCm: Double,
    val middleSpacingCm: Double,
    val countBottomCritical: Int,
    val countMiddle: Int,
    val countTopCritical: Int,
    val countJoint: Int,
    val totalPerColumnPerFloor: Int,
    val totalAllColumnsAllFloors: Int,
    val stirrupCutLengthM: Double,
    val hookLengthCm: Double,
    val crosstiesPerColumnPerFloor: Int,
)

data class ConcreteItem(
    val titleFa: String,
    val volumeM3: Double,
    val cementBags50Kg: Double,
    val noteFa: String,
)

data class FormworkItem(
    val titleFa: String,
    val areaM2: Double,
    val noteFa: String,
)

data class JoistBlockSummary(
    val directionLabelFa: String,
    val joistUnitLengthM: Double,
    val joistCountPerFloor: Int,
    val totalJoistCount: Int,
    val totalJoistLengthM: Double,
    val joistSpacingCm: Double,
    val infillType: JoistInfillType,
    val blockHeightCm: Double,
    val infillWidthCm: Double,
    val infillUnitLengthCm: Double,
    val infillCountPerFloor: Int,
    val totalInfillCount: Int,
    val foamDensityKgPerM3: Int,
    val foamTotalVolumeM3: Double,
    val foamSingleWeightKg: Double,
    val foamTotalWeightKg: Double,
    val negativeBarDiameterMm: Int,
    val negativeBarsPerJoist: Int,
    val interiorSupportCount: Int,
    val exteriorSupportCount: Int,
    val interiorNegLengthM: Double,
    val exteriorNegLengthM: Double,
    val totalNegativeCount: Int,
    val totalNegativeWeightKg: Double,
)

data class TakeoffResult(
    val listoferItems: List<ListoferItem>,
    val diameterSummaries: List<DiameterSummary>,
    val totalRebarKg: Double,
    val totalRebarWithWasteKg: Double,
    val totalStockBars12m: Int,
    val columnRebarKg: Double,
    val stirrupLayout: ColumnStirrupLayout,
    val joistBlockSummary: JoistBlockSummary? = null,
    val concreteItems: List<ConcreteItem>,
    val totalConcreteM3: Double,
    val leanConcreteM3: Double,
    val totalCementBags50Kg: Int,
    val sandM3: Double,
    val gravelM3: Double,
    val waterLiters: Double,
    val formworkItems: List<FormworkItem>,
    val totalFormworkM2: Double,
    val steelIndexKgPerM2: Double,
    val concreteIndexM3PerM2: Double,
    val totalBuiltAreaM2: Double,
)
