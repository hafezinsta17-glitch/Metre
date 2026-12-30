package com.example.data.model

import com.squareup.moshi.JsonClass

enum class FoundationType(val titleFa: String, val subtitleFa: String) {
    STRIP("نواری", "پی نواری دوطرفه زیر محور ستون‌ها"),
    MAT("گسترده", "دال یکپارچه بتنی زیر کل پلان"),
    ISOLATED("منفرد", "فونداسیون تک زیر هر ستون با شناژ رابط"),
}

enum class StructureSystemType(val titleFa: String, val subtitleFa: String) {
    CONCRETE("سازه بتنی", "قاب ستون و تیر بتنی + والپست و بولت"),
    MASONRY("مصالح بنایی", "دیوار باربر با کلاف افقی و عمودی"),
}

enum class WallPostProfile(val titleFa: String, val weightKgPerM: Double) {
    UNP80("UNP80", 8.64),
    UNP100("UNP100", 10.60),
    UNP120("UNP120", 13.40),
}

enum class WallUnitType(
    val titleFa: String,
    val unitsPerM2: Double,
    val mortarM3PerM2: Double,
    val wasteFactor: Double,
    val unitLabelFa: String,
) {
    CLAY_BLOCK_15("بلوک سفالی ۱۵ سانتی", 24.0, 0.025, 1.06, "عدد بلوک"),
    CLAY_BLOCK_20("بلوک سفالی ۲۰ سانتی", 20.0, 0.030, 1.06, "عدد بلوک"),
    CLAY_BRICK_10("آجر فشاری ۱۰ سانتی", 55.0, 0.032, 1.07, "عدد آجر"),
    CLAY_BRICK_20("آجر فشاری ۲۰ سانتی", 110.0, 0.060, 1.07, "عدد آجر"),
    CONCRETE_BLOCK_20("بلوک سیمانی ۲۰ سانتی", 12.5, 0.024, 1.05, "عدد بلوک"),
    HEBLEX_AAC("بلوک سبک هبلکس", 6.67, 0.008, 1.04, "عدد بلوک"),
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

data class CadBoundsOption(
    val key: String,
    val labelFa: String,
    val widthM: Double,
    val lengthM: Double,
    val areaM2: Double,
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
)

data class CadPlanCandidate(
    val id: Int,
    val titleFa: String,
    val widthM: Double,
    val lengthM: Double,
    val areaM2: Double,
    val columnCount: Int,
    val baysX: Int,
    val baysY: Int,
    val beamTotalLengthM: Double,
    val confidenceScore: Int,
    val sourceNoteFa: String,
    val selectedSourceKey: String,
    val boundsOptions: List<CadBoundsOption> = emptyList(),
    val lines: List<CadLine> = emptyList(),
    val columns: List<CadColumnPoint> = emptyList(),
    val minX: Double = 0.0,
    val maxX: Double = 0.0,
    val minY: Double = 0.0,
    val maxY: Double = 0.0,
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
    val detectedAreaM2: Double = 0.0,
    val detectedBaysX: Int = 0,
    val detectedBaysY: Int = 0,
    val areaSourceNote: String = "",
    val beamTotalLengthM: Double = 0.0,
    val lines: List<CadLine> = emptyList(),
    val columns: List<CadColumnPoint> = emptyList(),
    val statusMessage: String = "",
    val isWarning: Boolean = false,
    val confidenceScore: Int = 0,
    val confidenceLabel: String = "",
    val detectedLayerStats: String = "",
    val candidatePlans: List<CadPlanCandidate> = emptyList(),
    val selectedCandidateIndex: Int = 0,
    val detectionSources: List<CadBoundsOption> = emptyList(),
    val selectedSourceKey: String = "",
)

@JsonClass(generateAdapter = true)
data class StructuralParams(
    val projectName: String = "ساختمان مسکونی جدید",
    val clientName: String = "",
    // Structure System
    val structureSystem: String = StructureSystemType.CONCRETE.name,
    // Plan & General
    val planWidthM: Double = 10.0,
    val planLengthM: Double = 15.0,
    val customAreaPerFloorM2: Double = 0.0, // >0 overrides W*L for non-rectangular DXF polygons
    val baysX: Int = 3,
    val baysY: Int = 4,
    val floors: Int = 1,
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
    // Wall Masonry & Wallpost / Bolts
    val wallUnitType: String = WallUnitType.CLAY_BLOCK_20.name,
    val wallOpeningPercent: Double = 15.0,
    val interiorWallRatio: Double = 0.8,
    val wallPostProfile: String = WallPostProfile.UNP100.name,
    val boltDiameterMm: Int = 12,
) {
    fun structureSystemEnum(): StructureSystemType =
        runCatching { StructureSystemType.valueOf(structureSystem) }.getOrDefault(StructureSystemType.CONCRETE)

    fun wallUnitTypeEnum(): WallUnitType =
        runCatching { WallUnitType.valueOf(wallUnitType) }.getOrDefault(WallUnitType.CLAY_BLOCK_20)

    fun wallPostProfileEnum(): WallPostProfile =
        runCatching { WallPostProfile.valueOf(wallPostProfile) }.getOrDefault(WallPostProfile.UNP100)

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
    val crosstiesTotalAllFloors: Int = 0,
    val crosstieCutLengthM: Double = 0.0,
    val crosstiesTotalWeightKg: Double = 0.0,
    val lapLengthM: Double = 0.0,
    val lapSpliceFactor: Int = 45,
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

data class WallPostSummary(
    val profileTitle: String,
    val verticalCount: Int,
    val horizontalCount: Int,
    val totalLengthM: Double,
    val totalWeightKg: Double,
    val anchorBoltCount: Int,
    val boltDiameterMm: Int,
    val columnClipCount: Int,
    val bedJointRebarLengthM: Double,
)

data class WallMasonrySummary(
    val unitTitleFa: String,
    val unitLabelFa: String,
    val grossAreaM2: Double,
    val openingPercent: Double,
    val netAreaM2: Double,
    val totalUnits: Int,
    val unitsPerFloor: Int,
    val mortarVolumeM3: Double,
    val mortarCementBags50Kg: Double,
    val mortarSandM3: Double,
)

data class TakeoffResult(
    val structureSystem: StructureSystemType = StructureSystemType.CONCRETE,
    val listoferItems: List<ListoferItem>,
    val diameterSummaries: List<DiameterSummary>,
    val totalRebarKg: Double,
    val totalRebarWithWasteKg: Double,
    val totalStockBars12m: Int,
    val columnRebarKg: Double,
    val stirrupLayout: ColumnStirrupLayout,
    val joistBlockSummary: JoistBlockSummary? = null,
    val wallPostSummary: WallPostSummary? = null,
    val wallMasonrySummary: WallMasonrySummary? = null,
    val concreteItems: List<ConcreteItem>,
    val totalConcreteM3: Double,
    val leanConcreteM3: Double,
    val totalCementBags50Kg: Int,
    val sandM3: Double,
    val sandTon: Double = 0.0,
    val gravelM3: Double,
    val gravelTon: Double = 0.0,
    val totalSandWithMortarM3: Double = 0.0,
    val totalSandWithMortarTon: Double = 0.0,
    val totalCementWithMortarBags: Int = 0,
    val waterLiters: Double,
    val formworkItems: List<FormworkItem>,
    val totalFormworkM2: Double,
    val steelIndexKgPerM2: Double,
    val concreteIndexM3PerM2: Double,
    val totalBuiltAreaM2: Double,
)
