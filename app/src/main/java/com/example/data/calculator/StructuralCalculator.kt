package com.example.data.calculator

import com.example.data.local.OfficeProfile
import com.example.util.JalaliDateUtil
import com.example.data.model.ColumnStirrupLayout
import com.example.data.model.ConcreteItem
import com.example.data.model.DiameterSummary
import com.example.data.model.ElementCategory
import com.example.data.model.FormworkItem
import com.example.data.model.FoundationType
import com.example.data.model.JoistBlockSummary
import com.example.data.model.JoistDirection
import com.example.data.model.JoistInfillType
import com.example.data.model.ListoferItem
import com.example.data.model.RebarShapeType
import com.example.data.model.SlabType
import com.example.data.model.StructuralParams
import com.example.data.model.StructureSystemType
import com.example.data.model.TakeoffResult
import com.example.data.model.WallMasonrySummary
import com.example.data.model.WallPostSummary
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Structural engineering material takeoff & rebar Listofer calculator
 * based on Iranian National Building Code (مبحث ۹ مقررات ملی ساختمان) & ACI 318 practice.
 */
object StructuralCalculator {

    private fun unitWeightKgPerM(diameterMm: Int): Double = (diameterMm * diameterMm) / 162.0

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0

    fun calculate(params: StructuralParams): TakeoffResult {
        val floors = params.floors.coerceAtLeast(1)
        val colCount = params.columnCount.coerceAtLeast(1)
        val bM = params.columnWidthCm.coerceAtLeast(20.0) / 100.0
        val hM = params.columnDepthCm.coerceAtLeast(20.0) / 100.0
        val coverM = params.columnCoverCm.coerceIn(2.0, 7.5) / 100.0
        val slabThickM = params.slabThicknessCm.coerceIn(15.0, 60.0) / 100.0
        val floorHeightM = params.floorHeightM.coerceIn(2.4, 6.0)
        val clearHeightM = (floorHeightM - slabThickM).coerceAtLeast(1.8)
        val fHeightM = params.foundationHeightCm.coerceAtLeast(30.0) / 100.0
        val wasteMultiplier = 1.0 + (params.wastePercent.coerceIn(0.0, 20.0) / 100.0)
        val foundationType = params.foundationTypeEnum()
        val slabType = params.slabTypeEnum()
        val structureSystem = params.structureSystemEnum()
        val isMasonry = structureSystem == StructureSystemType.MASONRY

        // Effective vertical/horizontal section dimensions (tie-beams for masonry, RC columns/beams for concrete)
        val effColB = if (isMasonry) 0.25 else bM
        val effColH = if (isMasonry) 0.25 else hM

        val listofer = mutableListOf<ListoferItem>()

        // ============================================================
        // 1. COLUMNS / MASONRY VERTICAL TIES & STIRRUPS
        // ============================================================
        val dMain = if (isMasonry) 14 else params.mainBarDiameterMm
        val dStirrup = if (isMasonry) 8 else params.stirrupDiameterMm
        val nMainPerCol = if (isMasonry) 4 else params.mainBarsPerColumn.coerceAtLeast(4)
        val effLapFactor = params.lapSpliceFactor.coerceIn(30, 65)
        val lapLengthM = round2((effLapFactor * dMain) / 1000.0)

        // 1a. Foundation starter bars (ریشه انتظار ستون / کلاف قائم)
        val starterEmbedM = (fHeightM - 0.10).coerceAtLeast(0.35)
        val starterHookM = max(0.30, 12.0 * dMain / 1000.0)
        val starterUnitLen = round2(starterEmbedM + starterHookM + lapLengthM)
        val starterCount = colCount * nMainPerCol
        listofer.add(
            buildListoferItem(
                mark = if (isMasonry) "M-R1" else "C-R1",
                category = ElementCategory.COLUMN,
                desc = if (isMasonry) "ریشه انتظار کلاف قائم بنایی" else "ریشه انتظار ستون (داخل فونداسیون با خم ۹۰ درجه)",
                diameterMm = dMain,
                shape = RebarShapeType.L_HOOK,
                dimA = String.format(Locale.US, "%.2f m", starterEmbedM + lapLengthM),
                dimB = String.format(Locale.US, "%.2f m", starterHookM),
                hookLabel = "90°",
                count = starterCount,
                unitLengthM = starterUnitLen,
                spacingNote = "اورلپ ${effLapFactor}d = ${String.format(Locale.US, "%.2f", lapLengthM)} m",
            )
        )

        // 1b. Typical column / vertical tie-beam longitudinal bars across all floors
        val colMainUnitLen = round2(floorHeightM + lapLengthM)
        val colMainCount = colCount * nMainPerCol * floors
        listofer.add(
            buildListoferItem(
                mark = if (isMasonry) "M-V1" else "C-M1",
                category = ElementCategory.COLUMN,
                desc = if (isMasonry) "میلگرد طولی کلاف قائم ($floors طبقه × $colCount کلاف)" else "آرماتور طولی ستون ($floors طبقه × $colCount ستون)",
                diameterMm = dMain,
                shape = RebarShapeType.STRAIGHT,
                dimA = String.format(Locale.US, "%.2f m", floorHeightM),
                dimB = String.format(Locale.US, "+%.2f اورلپ", lapLengthM),
                count = colMainCount,
                unitLengthM = colMainUnitLen,
                spacingNote = "${nMainPerCol}Ø$dMain • اورلپ ${effLapFactor}d",
            )
        )

        // 1c. Column / tie-beam seismic stirrups (خاموت‌های لرزه‌ای ناحیه بحرانی و میانی)
        val s1Cm = if (isMasonry) 15.0 else params.stirrupCriticalSpacingCm.coerceIn(5.0, 20.0)
        val s2Cm = if (isMasonry) 20.0 else params.stirrupMiddleSpacingCm.coerceIn(8.0, 30.0)
        val criticalLengthM = round2(max(max(effColB, effColH), max(clearHeightM / 6.0, 0.50)).coerceAtMost(clearHeightM / 2.0))
        val middleLengthM = round2((clearHeightM - 2.0 * criticalLengthM).coerceAtLeast(0.0))

        val countBotCrit = ceil((criticalLengthM * 100.0) / s1Cm).toInt() + 1
        val countTopCrit = ceil((criticalLengthM * 100.0) / s1Cm).toInt() + 1
        val countMid = if (middleLengthM > 0.05) max(0, floor((middleLengthM * 100.0) / s2Cm).toInt() - 1) else 0
        val countJoint = max(2, ceil((slabThickM * 100.0) / max(s1Cm, 12.0)).toInt())
        val stirrupsPerColPerFloor = countBotCrit + countMid + countTopCrit + countJoint
        val totalStirrups = stirrupsPerColPerFloor * colCount * floors

        val coreWM = (effColB - 2.0 * coverM).coerceAtLeast(0.15)
        val coreHM = (effColH - 2.0 * coverM).coerceAtLeast(0.15)
        val hookLengthCm = round1(max(7.5, 6.0 * dStirrup / 10.0))
        val stirrupCutLengthM = round2(2.0 * (coreWM + coreHM) + 2.0 * (hookLengthCm / 100.0))

        listofer.add(
            buildListoferItem(
                mark = if (isMasonry) "M-VS1" else "C-S1",
                category = ElementCategory.COLUMN,
                desc = if (isMasonry) "خاموت کلاف قائم بنایی" else "خاموت بسته ستون (قلاب ۱۳۵ درجه لرزه‌ای)",
                diameterMm = dStirrup,
                shape = RebarShapeType.STIRRUP_135,
                dimA = String.format(Locale.US, "%.0f cm", coreWM * 100),
                dimB = String.format(Locale.US, "%.0f cm", coreHM * 100),
                hookLabel = "2×${hookLengthCm.roundToInt()}cm",
                count = totalStirrups,
                unitLengthM = stirrupCutLengthM,
                spacingNote = "بحرانی ${s1Cm.roundToInt()} / میانی ${s2Cm.roundToInt()} cm",
            )
        )

        // 1d. Optional internal crossties (سنجاقی / تنگ) for RC columns >= 6 bars
        val crosstiesPerColPerFloor = if (!isMasonry && params.includeCrossties && nMainPerCol >= 6) {
            val sets = if (nMainPerCol >= 12) 2 else 1
            stirrupsPerColPerFloor * sets
        } else 0
        val crosstiesTotalAllFloors = crosstiesPerColPerFloor * colCount * floors
        val crosstieCutLenM = if (crosstiesPerColPerFloor > 0) round2(coreWM + 2.0 * (hookLengthCm / 100.0)) else 0.0
        var crosstiesTotalWeightKg = 0.0
        if (crosstiesTotalAllFloors > 0) {
            val tieItem = buildListoferItem(
                mark = "C-T1",
                category = ElementCategory.COLUMN,
                desc = "سنجاقی / تنگ داخلی ستون",
                diameterMm = dStirrup,
                shape = RebarShapeType.CROSSTIE,
                dimA = String.format(Locale.US, "%.0f cm", coreWM * 100),
                hookLabel = "135°/90°",
                count = crosstiesTotalAllFloors,
                unitLengthM = crosstieCutLenM,
                spacingNote = "$crosstiesPerColPerFloor عدد در هر ستون/طبقه",
            )
            listofer.add(tieItem)
            crosstiesTotalWeightKg = tieItem.totalWeightKg
        }

        val stirrupLayout = ColumnStirrupLayout(
            clearHeightM = round2(clearHeightM),
            criticalLengthM = criticalLengthM,
            middleLengthM = middleLengthM,
            criticalSpacingCm = s1Cm,
            middleSpacingCm = s2Cm,
            countBottomCritical = countBotCrit,
            countMiddle = countMid,
            countTopCritical = countTopCrit,
            countJoint = countJoint,
            totalPerColumnPerFloor = stirrupsPerColPerFloor,
            totalAllColumnsAllFloors = totalStirrups,
            stirrupCutLengthM = stirrupCutLengthM,
            hookLengthCm = hookLengthCm,
            crosstiesPerColumnPerFloor = crosstiesPerColPerFloor,
            crosstiesTotalAllFloors = crosstiesTotalAllFloors,
            crosstieCutLengthM = crosstieCutLenM,
            crosstiesTotalWeightKg = round2(crosstiesTotalWeightKg),
            lapLengthM = lapLengthM,
            lapSpliceFactor = effLapFactor,
        )

        // ============================================================
        // 2. FOUNDATION CONCRETE, REBAR & FORMWORK (فونداسیون)
        // ============================================================
        val beamLenFloor = params.effectiveBeamLengthPerFloorM
        val stripWM = params.stripWidthCm.coerceAtLeast(60.0) / 100.0
        val isoM = params.isolatedSizeCm.coerceAtLeast(100.0) / 100.0
        val fBarD = params.foundationBarDiameterMm
        val fBarSpaceM = (params.foundationBarSpacingCm.coerceIn(10.0, 30.0)) / 100.0
        val fCoverM = 0.075

        val foundationConcreteM3: Double
        val leanConcreteM3: Double
        val foundationFormworkM2: Double
        val foundMainCount: Int
        val foundMainLenM: Double
        val foundDistCount: Int
        val foundDistLenM: Double

        when (foundationType) {
            FoundationType.STRIP -> {
                // Adjust overlap at intersections softly (90% effective intersection factor)
                val effectiveStripLen = beamLenFloor * 0.90
                foundationConcreteM3 = round2(effectiveStripLen * stripWM * fHeightM)
                leanConcreteM3 = if (params.includeLeanConcrete) round2(effectiveStripLen * (stripWM + 0.20) * 0.10) else 0.0
                foundationFormworkM2 = round2(effectiveStripLen * 2.0 * fHeightM)

                val barsTopBotPerStrip = max(4, ceil((stripWM - 2 * fCoverM) / fBarSpaceM).toInt() + 1) * 2
                val totalStripSpanRuns = (params.baysX + 1) + (params.baysY + 1)
                foundMainCount = barsTopBotPerStrip * totalStripSpanRuns
                foundMainLenM = round2((effectiveStripLen / totalStripSpanRuns) + 0.50)

                val stirrupRuns = ceil(effectiveStripLen / 0.20).toInt()
                foundDistCount = stirrupRuns
                foundDistLenM = round2(2.0 * ((stripWM - 2 * fCoverM) + (fHeightM - 2 * fCoverM)) + 0.25)
            }
            FoundationType.MAT -> {
                val matW = params.planWidthM + 1.0
                val matL = params.planLengthM + 1.0
                foundationConcreteM3 = round2(matW * matL * fHeightM)
                leanConcreteM3 = if (params.includeLeanConcrete) round2((matW + 0.20) * (matL + 0.20) * 0.10) else 0.0
                foundationFormworkM2 = round2(2.0 * (matW + matL) * fHeightM)

                // Top + bottom mesh both directions
                foundMainCount = (ceil(matW / fBarSpaceM).toInt() + 1) * 2
                foundMainLenM = round2(matL - 2 * fCoverM + 0.60)
                foundDistCount = (ceil(matL / fBarSpaceM).toInt() + 1) * 2
                foundDistLenM = round2(matW - 2 * fCoverM + 0.60)
            }
            FoundationType.ISOLATED -> {
                val padVol = colCount * isoM * isoM * fHeightM
                val tieBeamLen = (beamLenFloor * 0.72).coerceAtLeast(0.0)
                val tieBeamVol = tieBeamLen * 0.35 * 0.40
                foundationConcreteM3 = round2(padVol + tieBeamVol)
                leanConcreteM3 = if (params.includeLeanConcrete) {
                    round2(colCount * (isoM + 0.20) * (isoM + 0.20) * 0.10 + tieBeamLen * 0.55 * 0.10)
                } else 0.0
                foundationFormworkM2 = round2(colCount * 4.0 * isoM * fHeightM + tieBeamLen * 2.0 * 0.40)

                val barsPerDir = max(5, ceil((isoM - 2 * fCoverM) / fBarSpaceM).toInt() + 1)
                foundMainCount = colCount * barsPerDir * 2
                foundMainLenM = round2((isoM - 2 * fCoverM) + 2 * (fHeightM - 0.15))
                foundDistCount = ceil(tieBeamLen / 0.20).toInt()
                foundDistLenM = round2(2.0 * (0.27 + 0.32) + 0.18)
            }
        }

        listofer.add(
            buildListoferItem(
                mark = "F-M1",
                category = ElementCategory.FOUNDATION,
                desc = "آرماتور اصلی فونداسیون (${foundationType.titleFa})",
                diameterMm = fBarD,
                shape = RebarShapeType.U_BAR,
                dimA = String.format(Locale.US, "%.2f m", foundMainLenM - 0.4),
                dimB = "خم دو سر",
                count = foundMainCount,
                unitLengthM = foundMainLenM,
                spacingNote = "فاصله ${params.foundationBarSpacingCm.roundToInt()} cm",
            )
        )
        listofer.add(
            buildListoferItem(
                mark = "F-S1",
                category = ElementCategory.FOUNDATION,
                desc = if (foundationType == FoundationType.MAT) "شبکه عرضی فونداسیون گسترده" else "خاموت / تنگ پی و شناژ",
                diameterMm = if (foundationType == FoundationType.MAT) fBarD else params.foundationStirrupDiameterMm,
                shape = if (foundationType == FoundationType.MAT) RebarShapeType.U_BAR else RebarShapeType.STIRRUP_135,
                dimA = String.format(Locale.US, "%.2f m", foundDistLenM),
                count = foundDistCount,
                unitLengthM = foundDistLenM,
                spacingNote = if (foundationType == FoundationType.MAT) "دو شبکه بالا و پایین" else "فاصله ۲۰ cm",
            )
        )

        // ============================================================
        // 3. BEAMS (تیرها — آرماتور طولی و خاموت)
        // ============================================================
        val beamWM = params.beamWidthCm.coerceAtLeast(25.0) / 100.0
        val beamDM = params.beamDepthCm.coerceAtLeast(30.0) / 100.0
        val totalBeamLen = round2(beamLenFloor * floors)
        val beamMainD = params.beamMainBarDiameterMm
        val beamStirD = params.beamStirrupDiameterMm
        val beamStirSpaceM = (params.beamStirrupSpacingCm.coerceIn(8.0, 25.0)) / 100.0
        val beamBarsTotal = 8 // 3 top + 3 bottom + 2 extra support bars equivalent
        val beamMainLenUnit = round2(12.0.coerceAtMost(max(params.planWidthM, params.planLengthM) + 0.80))
        val beamRunsCount = max(1, ceil((totalBeamLen * beamBarsTotal) / beamMainLenUnit).toInt())

        listofer.add(
            buildListoferItem(
                mark = "B-M1",
                category = ElementCategory.BEAM,
                desc = "آرماتور طولی و تقویتی تیرها ($floors سقف)",
                diameterMm = beamMainD,
                shape = RebarShapeType.L_HOOK,
                dimA = String.format(Locale.US, "%.2f m", beamMainLenUnit - 0.35),
                dimB = "0.35 m",
                hookLabel = "90°",
                count = beamRunsCount,
                unitLengthM = beamMainLenUnit,
                spacingNote = "بالا و پایین + تقویتی",
            )
        )

        val beamStirCount = ceil(totalBeamLen / beamStirSpaceM).toInt()
        val beamCoreW = (beamWM - 0.08).coerceAtLeast(0.15)
        val beamCoreD = (beamDM - 0.08).coerceAtLeast(0.20)
        val beamStirLenM = round2(2.0 * (beamCoreW + beamCoreD) + 0.16)
        listofer.add(
            buildListoferItem(
                mark = "B-S1",
                category = ElementCategory.BEAM,
                desc = "خاموت تیرها در کل طبقات",
                diameterMm = beamStirD,
                shape = RebarShapeType.STIRRUP_135,
                dimA = String.format(Locale.US, "%.0f cm", beamCoreW * 100),
                dimB = String.format(Locale.US, "%.0f cm", beamCoreD * 100),
                hookLabel = "135°",
                count = beamStirCount,
                unitLengthM = beamStirLenM,
                spacingNote = "گام متوسط ${params.beamStirrupSpacingCm.roundToInt()} cm",
            )
        )

        // ============================================================
        // 4. SLAB / ROOF (سقف)
        // ============================================================
        val floorAreaM2 = if (params.customAreaPerFloorM2 > 1.0) {
            params.customAreaPerFloorM2
        } else {
            params.planWidthM * params.planLengthM
        }
        val totalBuiltAreaM2 = round2(floorAreaM2 * floors)
        val slabSteelTotalKg = round2(totalBuiltAreaM2 * slabType.rebarKgPerM2)
        val slabBarD = if (slabType.needsSoffitFormwork) 12 else 8
        val slabUnitWt = unitWeightKgPerM(slabBarD)
        val slabTotalLenM = round2(slabSteelTotalKg / slabUnitWt)
        val slabPieceLen = round2(params.planWidthM.coerceIn(3.0, 11.5))
        val slabPieces = max(1, ceil(slabTotalLenM / slabPieceLen).toInt())

        listofer.add(
            buildListoferItem(
                mark = "S-M1",
                category = ElementCategory.SLAB,
                desc = if (slabType.needsSoffitFormwork) "شبکه آرماتور سقف (${slabType.titleFa})" else "میلگرد حرارتی سقف تیرچه بلوک",
                diameterMm = slabBarD,
                shape = RebarShapeType.STRAIGHT,
                dimA = String.format(Locale.US, "%.2f m", slabPieceLen),
                count = slabPieces,
                unitLengthM = slabPieceLen,
                spacingNote = "${slabType.rebarKgPerM2} kg/m²",
            )
        )

        // 4b. Joist-Block / EPS Foam & Negative Support Reinforcement (تیرچه، بلوک/فوم و منفی اتکا)
        var joistBlockSummary: JoistBlockSummary? = null
        if (slabType == SlabType.JOIST_BLOCK) {
            val dir = params.joistDirectionEnum()
            val infillType = params.joistInfillTypeEnum()
            val spacingCm = params.joistSpacingCm.coerceIn(45.0, 65.0)
            val spacingM = spacingCm / 100.0
            val blockHeightCm = params.blockHeightCm.coerceIn(15.0, 35.0)
            val infillWidthCm = (spacingCm - 10.0).coerceAtLeast(35.0)
            val infillWidthM = infillWidthCm / 100.0
            val infillUnitLenCm = infillType.unitLengthCm
            val infillUnitLenM = infillUnitLenCm / 100.0

            val baysAlongSpan = if (dir == JoistDirection.SPAN_X) params.baysX.coerceAtLeast(1) else params.baysY.coerceAtLeast(1)
            val baysPerp = if (dir == JoistDirection.SPAN_X) params.baysY.coerceAtLeast(1) else params.baysX.coerceAtLeast(1)
            val totalSpanSideM = if (dir == JoistDirection.SPAN_X) params.planWidthM else params.planLengthM
            val totalPerpSideM = if (dir == JoistDirection.SPAN_X) params.planLengthM else params.planWidthM

            val avgSpanM = totalSpanSideM / baysAlongSpan
            val clearSpanM = (avgSpanM - beamWM).coerceAtLeast(1.2)
            // Standard joist bearing into support beam: 15 cm per side
            val joistUnitLenM = round2(clearSpanM + 0.30)
            val netPerpWidthM = (totalPerpSideM - (baysPerp + 1) * beamWM * 0.85).coerceAtLeast(1.0)
            val joistRows = max(1, floor(netPerpWidthM / spacingM).toInt())
            val joistsPerFloor = joistRows * baysAlongSpan
            val totalJoists = joistsPerFloor * floors
            val totalJoistLengthM = round2(totalJoists * joistUnitLenM)

            // Infill count (blocks or 2m EPS foam panels) along clear spans between joists
            val infillRunsPerSpan = max(1, joistRows)
            val infillCountPerRun = ceil(clearSpanM / infillUnitLenM).toInt()
            val rawInfillPerFloor = infillRunsPerSpan * baysAlongSpan * infillCountPerRun
            val infillWasteFactor = if (infillType == JoistInfillType.EPS_FOAM) 1.03 else 1.05
            val totalInfillWithWaste = ceil(rawInfillPerFloor * floors * infillWasteFactor).toInt()

            val foamDensity = params.foamDensityKgPerM3.coerceIn(10, 35)
            val singleFoamVolM3 = infillWidthM * infillUnitLenM * (blockHeightCm / 100.0)
            val foamTotalVolM3 = if (infillType == JoistInfillType.EPS_FOAM) round2(totalInfillWithWaste * singleFoamVolM3) else 0.0
            val foamSingleWeightKg = if (infillType == JoistInfillType.EPS_FOAM) round2(singleFoamVolM3 * foamDensity) else 0.0
            val foamTotalWeightKg = if (infillType == JoistInfillType.EPS_FOAM) round2(foamTotalVolM3 * foamDensity) else 0.0

            // Negative bending moment reinforcement (منفی اتکا) per joist support
            val negD = params.negativeBarDiameterMm.coerceIn(10, 16)
            val negBarsPerJoist = params.negativeBarsPerJoist.coerceIn(1, 2)
            val interiorSupportsLines = max(0, baysAlongSpan - 1)
            val exteriorSupportsLines = 2
            val interiorNegCount = interiorSupportsLines * joistRows * negBarsPerJoist * floors
            val exteriorNegCount = exteriorSupportsLines * joistRows * negBarsPerJoist * floors

            // Interior: 0.25*L each side + beam width | Exterior: 0.20*L + beam/2 + 25cm 90° bend
            val interiorNegLenM = round2((2.0 * 0.25 * avgSpanM) + beamWM)
            val exteriorNegLenM = round2((0.20 * avgSpanM) + (beamWM * 0.5) + 0.25)

            var negTotalWt = 0.0
            if (interiorNegCount > 0) {
                val itemInt = buildListoferItem(
                    mark = "S-N1",
                    category = ElementCategory.SLAB,
                    desc = "آرماتور منفی اتکا — تکیه‌گاه میانی سقف تیرچه بلوک",
                    diameterMm = negD,
                    shape = RebarShapeType.STRAIGHT,
                    dimA = String.format(Locale.US, "%.2f m", interiorNegLenM),
                    count = interiorNegCount,
                    unitLengthM = interiorNegLenM,
                    spacingNote = "$negBarsPerJoist شاخه در هر تیرچه (0.25L طرفین)",
                )
                listofer.add(itemInt)
                negTotalWt += itemInt.totalWeightKg
            }
            if (exteriorNegCount > 0) {
                val itemExt = buildListoferItem(
                    mark = "S-N2",
                    category = ElementCategory.SLAB,
                    desc = "آرماتور منفی اتکا — تکیه‌گاه کناری (با خم ۹۰ درجه)",
                    diameterMm = negD,
                    shape = RebarShapeType.L_HOOK,
                    dimA = String.format(Locale.US, "%.2f m", exteriorNegLenM - 0.25),
                    dimB = "0.25 m",
                    hookLabel = "90°",
                    count = exteriorNegCount,
                    unitLengthM = exteriorNegLenM,
                    spacingNote = "$negBarsPerJoist شاخه در هر تیرچه (لبه سقف)",
                )
                listofer.add(itemExt)
                negTotalWt += itemExt.totalWeightKg
            }

            joistBlockSummary = JoistBlockSummary(
                directionLabelFa = dir.titleFa,
                joistUnitLengthM = joistUnitLenM,
                joistCountPerFloor = joistsPerFloor,
                totalJoistCount = totalJoists,
                totalJoistLengthM = totalJoistLengthM,
                joistSpacingCm = spacingCm,
                infillType = infillType,
                blockHeightCm = blockHeightCm,
                infillWidthCm = infillWidthCm,
                infillUnitLengthCm = infillUnitLenCm,
                infillCountPerFloor = rawInfillPerFloor,
                totalInfillCount = totalInfillWithWaste,
                foamDensityKgPerM3 = foamDensity,
                foamTotalVolumeM3 = foamTotalVolM3,
                foamSingleWeightKg = foamSingleWeightKg,
                foamTotalWeightKg = foamTotalWeightKg,
                negativeBarDiameterMm = negD,
                negativeBarsPerJoist = negBarsPerJoist,
                interiorSupportCount = interiorNegCount,
                exteriorSupportCount = exteriorNegCount,
                interiorNegLengthM = interiorNegLenM,
                exteriorNegLengthM = exteriorNegLenM,
                totalNegativeCount = interiorNegCount + exteriorNegCount,
                totalNegativeWeightKg = round2(negTotalWt),
            )
        }

        // Optional Shear Wall steel
        if (params.includeShearWall && params.shearWallLengthPerFloorM > 0.0) {
            val wallLenTotal = params.shearWallLengthPerFloorM * floors
            val wallThickM = params.shearWallThicknessCm.coerceAtLeast(20.0) / 100.0
            val wallVol = wallLenTotal * wallThickM * clearHeightM
            val wallKg = round2(wallVol * 95.0)
            val wallLenM = round2(wallKg / unitWeightKgPerM(14))
            val pieceCount = max(1, ceil(wallLenM / floorHeightM).toInt())
            listofer.add(
                buildListoferItem(
                    mark = "W-M1",
                    category = ElementCategory.COLUMN,
                    desc = "شبکه دوطرفه دیوار برشی",
                    diameterMm = 14,
                    shape = RebarShapeType.STRAIGHT,
                    dimA = String.format(Locale.US, "%.2f m", floorHeightM),
                    count = pieceCount,
                    unitLengthM = floorHeightM,
                    spacingNote = "تقریبی 95 kg/m³",
                )
            )
        }

        // Summaries
        val diameterSummaries = listofer
            .groupBy { it.diameterMm }
            .toSortedMap()
            .map { (dia, items) ->
                val totalLen = round2(items.sumOf { it.totalLengthM })
                val totalWt = round2(items.sumOf { it.totalWeightKg })
                DiameterSummary(
                    diameterMm = dia,
                    totalLengthM = totalLen,
                    totalWeightKg = totalWt,
                    stockBars12m = ceil((totalLen * wasteMultiplier) / 12.0).toInt(),
                )
            }

        val totalRebarKg = round2(listofer.sumOf { it.totalWeightKg })
        val totalRebarWithWasteKg = round2(totalRebarKg * wasteMultiplier)
        val totalStockBars12m = diameterSummaries.sumOf { it.stockBars12m }
        val columnRebarKg = round2(listofer.filter { it.category == ElementCategory.COLUMN }.sumOf { it.totalWeightKg })

        // ============================================================
        // 5. WALL MASONRY (آجر / بلوک دیواری) & WALLPOST / ANCHOR BOLTS
        // ============================================================
        val wallUnit = params.wallUnitTypeEnum()
        val perimeterM = 2.0 * (params.planWidthM + params.planLengthM)
        val totalWallLengthPerFloorM = perimeterM * (1.0 + params.interiorWallRatio.coerceIn(0.0, 2.5))
        val grossWallAreaM2 = round2(totalWallLengthPerFloorM * clearHeightM * floors)
        val openingFactor = 1.0 - (params.wallOpeningPercent.coerceIn(0.0, 50.0) / 100.0)
        val netWallAreaM2 = round2(grossWallAreaM2 * openingFactor)
        val totalWallUnits = ceil(netWallAreaM2 * wallUnit.unitsPerM2 * wallUnit.wasteFactor).toInt()
        val unitsPerFloor = ceil(totalWallUnits.toDouble() / floors).toInt()
        val mortarVolM3 = round2(netWallAreaM2 * wallUnit.mortarM3PerM2)
        val mortarCementBags = round1((mortarVolM3 * 300.0) / 50.0) // 1:4 cement-sand mortar
        val mortarSandM3 = round2(mortarVolM3 * 1.15)

        val wallMasonrySummary = WallMasonrySummary(
            unitTitleFa = wallUnit.titleFa,
            unitLabelFa = wallUnit.unitLabelFa,
            grossAreaM2 = grossWallAreaM2,
            openingPercent = params.wallOpeningPercent,
            netAreaM2 = netWallAreaM2,
            totalUnits = totalWallUnits,
            unitsPerFloor = unitsPerFloor,
            mortarVolumeM3 = mortarVolM3,
            mortarCementBags50Kg = mortarCementBags,
            mortarSandM3 = mortarSandM3,
        )

        val wallPostSummary: WallPostSummary? = if (!isMasonry) {
            val profile = params.wallPostProfileEnum()
            val baySpanX = params.planWidthM / params.baysX.coerceAtLeast(1)
            val baySpanY = params.planLengthM / params.baysY.coerceAtLeast(1)
            val baysXCount = params.baysX.coerceAtLeast(1)
            val baysYCount = params.baysY.coerceAtLeast(1)
            // Standard 2800 Annex 6: vertical wallpost required if wall length > 4.0 m
            val vertPerFloorX = if (baySpanX > 4.0) (baysYCount + 1) * baysXCount else max(2, baysXCount)
            val vertPerFloorY = if (baySpanY > 4.0) (baysXCount + 1) * baysYCount else max(2, baysYCount)
            val verticalWallPosts = (vertPerFloorX + vertPerFloorY) * floors
            val horizontalTies = if (clearHeightM > 3.2) verticalWallPosts else (verticalWallPosts / 2).coerceAtLeast(2)
            val totalWpLenM = round2((verticalWallPosts * clearHeightM) + (horizontalTies * 3.0))
            val totalWpWeightKg = round2(totalWpLenM * profile.weightKgPerM)
            // Anchor bolts: 4 base + 2 top sliding bracket per vertical wallpost + 2 per horizontal clip
            val columnClipsPerFloor = colCount * ceil(clearHeightM / 0.60).toInt()
            val totalColumnClips = columnClipsPerFloor * floors
            val anchorBolts = (verticalWallPosts * 6) + (horizontalTies * 2) + (totalColumnClips * 2)
            val bedJointRebarLenM = round2((netWallAreaM2 / 0.50) * 1.1)

            WallPostSummary(
                profileTitle = profile.titleFa,
                verticalCount = verticalWallPosts,
                horizontalCount = horizontalTies,
                totalLengthM = totalWpLenM,
                totalWeightKg = totalWpWeightKg,
                anchorBoltCount = anchorBolts,
                boltDiameterMm = params.boltDiameterMm,
                columnClipCount = totalColumnClips,
                bedJointRebarLengthM = bedJointRebarLenM,
            )
        } else null

        // ============================================================
        // 6. CONCRETE & CEMENT VOLUMES (حجم بتن و تعداد کیسه سیمان)
        // ============================================================
        val cementGrade = params.cementGradeKgPerM3.coerceIn(250, 450)
        val columnsConcreteM3 = round2(colCount * effColB * effColH * clearHeightM * floors)
        val effBeamW = if (isMasonry) 0.25 else beamWM
        val effBeamD = if (isMasonry) 0.25 else (beamDM - 0.08).coerceAtLeast(0.20)
        val beamsConcreteM3 = round2(totalBeamLen * effBeamW * effBeamD)
        val slabsConcreteM3 = round2(totalBuiltAreaM2 * slabType.equivalentConcreteM)
        val shearWallConcreteM3 = if (!isMasonry && params.includeShearWall) {
            round2(params.shearWallLengthPerFloorM * (params.shearWallThicknessCm / 100.0) * clearHeightM * floors)
        } else 0.0

        val concreteItems = mutableListOf<ConcreteItem>()
        if (leanConcreteM3 > 0.0) {
            concreteItems.add(
                ConcreteItem(
                    titleFa = "بتن مگر (زیرسازی فونداسیون)",
                    volumeM3 = leanConcreteM3,
                    cementBags50Kg = round1((leanConcreteM3 * 150.0) / 50.0),
                    noteFa = "عیار ۱۵۰ • ضخامت ۱۰ سانتی‌متر",
                )
            )
        }
        concreteItems.add(
            ConcreteItem(
                titleFa = "فونداسیون (${foundationType.titleFa})",
                volumeM3 = foundationConcreteM3,
                cementBags50Kg = round1((foundationConcreteM3 * cementGrade) / 50.0),
                noteFa = "عیار $cementGrade • ارتفاع ${params.foundationHeightCm.roundToInt()} cm",
            )
        )
        concreteItems.add(
            ConcreteItem(
                titleFa = if (isMasonry) "کلاف‌های قائم بنایی ($colCount عدد × $floors طبقه)" else "ستون‌ها ($colCount عدد × $floors طبقه)",
                volumeM3 = columnsConcreteM3,
                cementBags50Kg = round1((columnsConcreteM3 * cementGrade) / 50.0),
                noteFa = "مقطع ${(effColB * 100).roundToInt()}×${(effColH * 100).roundToInt()} cm",
            )
        )
        concreteItems.add(
            ConcreteItem(
                titleFa = if (isMasonry) "کلاف‌های افقی بنایی" else "تیرهای سازه‌ای",
                volumeM3 = beamsConcreteM3,
                cementBags50Kg = round1((beamsConcreteM3 * cementGrade) / 50.0),
                noteFa = "طول کل ${totalBeamLen.roundToInt()} متر",
            )
        )
        concreteItems.add(
            ConcreteItem(
                titleFa = "سقف‌ها (${slabType.titleFa})",
                volumeM3 = slabsConcreteM3,
                cementBags50Kg = round1((slabsConcreteM3 * cementGrade) / 50.0),
                noteFa = "زیربنا ${totalBuiltAreaM2.roundToInt()} m²",
            )
        )
        if (shearWallConcreteM3 > 0.0) {
            concreteItems.add(
                ConcreteItem(
                    titleFa = "دیوار برشی",
                    volumeM3 = shearWallConcreteM3,
                    cementBags50Kg = round1((shearWallConcreteM3 * cementGrade) / 50.0),
                    noteFa = "ضخامت ${params.shearWallThicknessCm.roundToInt()} cm",
                )
            )
        }

        val totalStructuralConcreteM3 = round2(foundationConcreteM3 + columnsConcreteM3 + beamsConcreteM3 + slabsConcreteM3 + shearWallConcreteM3)
        val totalConcreteWithWaste = round2((totalStructuralConcreteM3 + leanConcreteM3) * 1.03)
        val totalCementBags = ceil(concreteItems.sumOf { it.cementBags50Kg } * 1.03).toInt()
        val sandM3 = round1(totalConcreteWithWaste * 0.48)
        val sandTon = round1(sandM3 * 1.55)
        val gravelM3 = round1(totalConcreteWithWaste * 0.78)
        val gravelTon = round1(gravelM3 * 1.50)
        val totalSandWithMortarM3 = round1(sandM3 + mortarSandM3)
        val totalSandWithMortarTon = round1(totalSandWithMortarM3 * 1.55)
        val totalCementWithMortarBags = totalCementBags + ceil(mortarCementBags).toInt()
        val waterLiters = round1(totalConcreteWithWaste * 175.0)

        // ============================================================
        // 7. FORMWORK AREAS (متراژ قالب‌بندی)
        // ============================================================
        val colFormworkM2 = round2(colCount * 2.0 * (effColB + effColH) * clearHeightM * floors)
        val beamFormworkM2 = round2(totalBeamLen * (2.0 * (if (isMasonry) 0.25 else beamDM) + effBeamW * 0.85))
        val slabFormworkM2 = if (slabType.needsSoffitFormwork) {
            round2(totalBuiltAreaM2 * 0.92)
        } else {
            round2(params.planLengthM * 0.30 * floors * 2.0) // edge fascia for joist block
        }
        val wallFormworkM2 = if (!isMasonry && params.includeShearWall) {
            round2(params.shearWallLengthPerFloorM * 2.0 * clearHeightM * floors)
        } else 0.0

        val formworkItems = mutableListOf(
            FormworkItem(
                titleFa = "قالب‌بندی فونداسیون",
                areaM2 = foundationFormworkM2,
                noteFa = "وجه جانبی پی ${foundationType.titleFa}",
            ),
            FormworkItem(
                titleFa = if (isMasonry) "قالب‌بندی کلاف‌های قائم" else "قالب‌بندی ستون‌ها",
                areaM2 = colFormworkM2,
                noteFa = "۴ وجه × ارتفاع آزاد",
            ),
            FormworkItem(
                titleFa = if (isMasonry) "قالب‌بندی کلاف‌های افقی" else "قالب‌بندی تیرها",
                areaM2 = beamFormworkM2,
                noteFa = "کف و دو وجه جانبی",
            ),
            FormworkItem(
                titleFa = if (slabType.needsSoffitFormwork) "قالب‌بندی زیر سقف" else "قالب‌بندی لبه و پوتر سقف",
                areaM2 = slabFormworkM2,
                noteFa = slabType.titleFa,
            ),
        )
        if (wallFormworkM2 > 0.0) {
            formworkItems.add(
                FormworkItem(
                    titleFa = "قالب‌بندی دیوار برشی",
                    areaM2 = wallFormworkM2,
                    noteFa = "دو طرف دیوار",
                )
            )
        }

        val totalFormworkM2 = round2(formworkItems.sumOf { it.areaM2 })

        return TakeoffResult(
            structureSystem = structureSystem,
            listoferItems = listofer,
            diameterSummaries = diameterSummaries,
            totalRebarKg = totalRebarKg,
            totalRebarWithWasteKg = totalRebarWithWasteKg,
            totalStockBars12m = totalStockBars12m,
            columnRebarKg = columnRebarKg,
            stirrupLayout = stirrupLayout,
            joistBlockSummary = joistBlockSummary,
            wallPostSummary = wallPostSummary,
            wallMasonrySummary = wallMasonrySummary,
            concreteItems = concreteItems,
            totalConcreteM3 = totalStructuralConcreteM3,
            leanConcreteM3 = leanConcreteM3,
            totalCementBags50Kg = totalCementBags,
            sandM3 = sandM3,
            sandTon = sandTon,
            gravelM3 = gravelM3,
            gravelTon = gravelTon,
            totalSandWithMortarM3 = totalSandWithMortarM3,
            totalSandWithMortarTon = totalSandWithMortarTon,
            totalCementWithMortarBags = totalCementWithMortarBags,
            waterLiters = waterLiters,
            formworkItems = formworkItems,
            totalFormworkM2 = totalFormworkM2,
            steelIndexKgPerM2 = if (totalBuiltAreaM2 > 0) round1(totalRebarWithWasteKg / totalBuiltAreaM2) else 0.0,
            concreteIndexM3PerM2 = if (totalBuiltAreaM2 > 0) round2(totalStructuralConcreteM3 / totalBuiltAreaM2) else 0.0,
            totalBuiltAreaM2 = totalBuiltAreaM2,
        )
    }

    private fun buildListoferItem(
        mark: String,
        category: ElementCategory,
        desc: String,
        diameterMm: Int,
        shape: RebarShapeType,
        dimA: String,
        dimB: String = "",
        hookLabel: String = "",
        count: Int,
        unitLengthM: Double,
        spacingNote: String = "",
    ): ListoferItem {
        val uWt = unitWeightKgPerM(diameterMm)
        val totalLen = round2(count * unitLengthM)
        val totalWt = round2(totalLen * uWt)
        val stockBars = max(1, ceil(totalLen / 12.0).toInt())
        return ListoferItem(
            mark = mark,
            category = category,
            descriptionFa = desc,
            diameterMm = diameterMm,
            shape = shape,
            dimALabel = dimA,
            dimBLabel = dimB,
            hookLabel = hookLabel,
            count = count,
            unitLengthM = unitLengthM,
            totalLengthM = totalLen,
            unitWeightKgPerM = round2(uWt),
            totalWeightKg = totalWt,
            stockBars12m = stockBars,
            spacingNoteFa = spacingNote,
        )
    }

    fun formatShareReport(
        params: StructuralParams,
        result: TakeoffResult,
        fileName: String,
        officeProfile: OfficeProfile? = null,
    ): String {
        val sb = StringBuilder()
        if (officeProfile != null && officeProfile.isConfigured) {
            if (officeProfile.officeName.isNotBlank()) sb.appendLine("دفتر فنی مهندسی: ${officeProfile.officeName}")
            if (officeProfile.engineerName.isNotBlank()) sb.appendLine("مهندس مسئول: ${officeProfile.engineerName}")
            if (officeProfile.licenseNumber.isNotBlank()) sb.appendLine("شماره پروانه: ${officeProfile.licenseNumber}")
            if (officeProfile.phone.isNotBlank()) sb.appendLine("تماس: ${officeProfile.phone}")
            if (officeProfile.address.isNotBlank()) sb.appendLine("آدرس: ${officeProfile.address}")
            if (officeProfile.emailOrWebsite.isNotBlank()) sb.appendLine(officeProfile.emailOrWebsite)
            sb.appendLine("════════════════════════════════")
        }
        sb.appendLine("گزارش متره سازه و لیستوفر میلگرد")
        sb.appendLine("تاریخ گزارش: ${JalaliDateUtil.formatJalaliDate()}")
        sb.appendLine("پروژه: ${params.projectName}")
        if (params.clientName.isNotBlank()) sb.appendLine("نام مشتری / کارفرما: ${params.clientName}")
        if (fileName.isNotBlank()) sb.appendLine("فایل پلان: $fileName")
        sb.appendLine("نوع سازه: ${result.structureSystem.titleFa}")
        sb.appendLine("ابعاد پلان: ${params.planWidthM} × ${params.planLengthM} متر | طبقات: ${params.floors} | زیربنا: ${result.totalBuiltAreaM2} m²")
        sb.appendLine("────────────────────────────────")
        sb.appendLine("خلاصه مصالح:")
        sb.appendLine("• کل میلگرد (با پرت ${params.wastePercent}%): ${result.totalRebarWithWasteKg} kg (${result.totalStockBars12m} شاخه ۱۲ متری)")
        sb.appendLine("• شاخص میلگرد: ${result.steelIndexKgPerM2} kg/m²")
        sb.appendLine("• حجم کل بتن سازه‌ای: ${result.totalConcreteM3} m³ (+ بتن مگر: ${result.leanConcreteM3} m³)")
        sb.appendLine("• سیمان بتن: ${result.totalCementBags50Kg} کیسه | جمع با ملات دیوارچینی: ${result.totalCementWithMortarBags} کیسه")
        sb.appendLine("• ماسه بتن: ${result.sandM3} m³ (${result.sandTon} تن) | جمع با ملات: ${result.totalSandWithMortarM3} m³ (${result.totalSandWithMortarTon} تن)")
        sb.appendLine("• شن بتن: ${result.gravelM3} m³ (${result.gravelTon} تن)")
        sb.appendLine("• متراژ کل قالب‌بندی: ${result.totalFormworkM2} m²")
        sb.appendLine("────────────────────────────────")
        sb.appendLine("جزئیات خاموت و سنجاقی (در هر ستون/کلاف):")
        sb.appendLine("• اورلپ میلگرد: ${result.stirrupLayout.lapSpliceFactor}d = ${result.stirrupLayout.lapLengthM} m")
        sb.appendLine("• طول ناحیه بحرانی (l₀): ${result.stirrupLayout.criticalLengthM} m با فاصله ${result.stirrupLayout.criticalSpacingCm} cm")
        sb.appendLine("• کل خاموت پروژه: ${result.stirrupLayout.totalAllColumnsAllFloors} عدد (طول برش: ${result.stirrupLayout.stirrupCutLengthM} m)")
        if (result.stirrupLayout.crosstiesTotalAllFloors > 0) {
            sb.appendLine("• سنجاقی ستون‌ها: ${result.stirrupLayout.crosstiesTotalAllFloors} عدد (${result.stirrupLayout.crosstiesTotalWeightKg} kg)")
        }
        result.wallPostSummary?.let { wp ->
            sb.appendLine("────────────────────────────────")
            sb.appendLine("والپست و انکربولت (سازه بتنی):")
            sb.appendLine("• پروفیل ${wp.profileTitle}: قائم ${wp.verticalCount} + افقی ${wp.horizontalCount} | طول کل ${wp.totalLengthM} m | وزن ${wp.totalWeightKg} kg")
            sb.appendLine("• انکربولت M${wp.boltDiameterMm}: ${wp.anchorBoltCount} عدد | بست/ناودانی منقطع: ${wp.columnClipCount} عدد | میلگرد بستر: ${wp.bedJointRebarLengthM} m")
        }
        result.wallMasonrySummary?.let { wm ->
            sb.appendLine("────────────────────────────────")
            sb.appendLine("دیوارچینی (${wm.unitTitleFa}):")
            sb.appendLine("• متراژ خالص دیوار: ${wm.netAreaM2} m² | تعداد: ${wm.totalUnits} ${wm.unitLabelFa}")
            sb.appendLine("• ملات دیوارچینی: ${wm.mortarVolumeM3} m³ (سیمان ${wm.mortarCementBags50Kg} کیسه | ماسه ${wm.mortarSandM3} m³)")
        }
        result.joistBlockSummary?.let { jb ->
            sb.appendLine("────────────────────────────────")
            sb.appendLine("تیرچه، پرکننده سقف و منفی اتکا:")
            sb.appendLine("• تیرچه: ${jb.totalJoistCount} عدد (${jb.joistCountPerFloor} در طبقه) | متراژ کل: ${jb.totalJoistLengthM} متر طول (هر عدد ${jb.joistUnitLengthM} m)")
            if (jb.infillType == JoistInfillType.EPS_FOAM) {
                sb.appendLine("• فوم (یونولیت سقفی): ${jb.totalInfillCount} ورق ۲ متری | دانسیته ${jb.foamDensityKgPerM3} kg/m³ | حجم ${jb.foamTotalVolumeM3} m³ | وزن کل ${jb.foamTotalWeightKg} kg")
            } else {
                sb.appendLine("• بلوک سقفی: ${jb.totalInfillCount} عدد (${jb.infillWidthCm.toInt()}×${jb.infillUnitLengthCm.toInt()}×${jb.blockHeightCm.toInt()} cm)")
            }
            sb.appendLine("• منفی اتکا (Ø${jb.negativeBarDiameterMm}): ${jb.totalNegativeCount} شاخه | وزن کل: ${jb.totalNegativeWeightKg} kg")
        }
        sb.appendLine("────────────────────────────────")
        sb.appendLine("جدول لیستوفر:")
        sb.appendLine("Mark | Dia | Count | UnitLen(m) | TotalLen(m) | Weight(kg) | Bars12m")
        result.listoferItems.forEach {
            sb.appendLine("${it.mark} | Ø${it.diameterMm} | ${it.count} | ${it.unitLengthM} | ${it.totalLengthM} | ${it.totalWeightKg} | ${it.stockBars12m}")
        }
        return sb.toString()
    }
}
