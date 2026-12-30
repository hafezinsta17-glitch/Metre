package com.example.data.calculator

import com.example.data.local.OfficeProfile
import com.example.data.model.JoistInfillType
import com.example.data.model.StructuralParams
import com.example.data.model.TakeoffResult
import com.example.util.JalaliDateUtil
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong

enum class ConcreteCostMode(val titleFa: String) {
    RAW_MATERIALS("مصالح خام (سیمان، ماسه، شن)"),
    READY_MIX("بتن آماده + ملات"),
}

enum class CostLineCategory(val titleFa: String) {
    STEEL("فولاد و میلگرد"),
    CONCRETE("بتن، سیمان و مصالح سنگی"),
    FORMWORK("قالب‌بندی"),
    SLAB("سقف (تیرچه، بلوک/فوم)"),
    WALL("دیوارچینی و والپست"),
}

data class CostLineItem(
    val key: String,
    val titleFa: String,
    val category: CostLineCategory,
    val unitLabelFa: String,
    val quantity: Double,
    val quantityDisplay: String,
    val unitPriceRial: Long,
    val totalPriceRial: Long,
    val noteFa: String = "",
)

data class CostEstimateSummary(
    val mode: ConcreteCostMode,
    val items: List<CostLineItem>,
    val categorySubtotals: Map<CostLineCategory, Long>,
    val grandTotalRial: Long,
    val costPerM2Rial: Long,
    val pricedItemCount: Int,
)

object CostEstimator {

    const val KEY_CONCRETE_MODE = "__CONCRETE_COST_MODE__"

    const val KEY_REBAR = "rebar_kg"
    const val KEY_CEMENT_BAG = "cement_bag_50kg"
    const val KEY_SAND_M3 = "sand_m3"
    const val KEY_GRAVEL_M3 = "gravel_m3"
    const val KEY_READY_CONCRETE_M3 = "ready_concrete_m3"
    const val KEY_MORTAR_CEMENT_BAG = "mortar_cement_bag_50kg"
    const val KEY_MORTAR_SAND_M3 = "mortar_sand_m3"
    const val KEY_FORMWORK_M2 = "formwork_m2"
    const val KEY_JOIST_M = "joist_m"
    const val KEY_CEILING_BLOCK = "ceiling_block"
    const val KEY_CEILING_FOAM = "ceiling_foam_sheet"
    const val KEY_WALL_UNIT_PREFIX = "wall_unit_"
    const val KEY_WALLPOST_KG = "wallpost_kg"
    const val KEY_ANCHOR_BOLT = "anchor_bolt"
    const val KEY_COLUMN_CLIP = "column_clip"
    const val KEY_BED_JOINT_REBAR_M = "bed_joint_rebar_m"

    fun resolveConcreteMode(priceMap: Map<String, Long>): ConcreteCostMode {
        return if (priceMap[KEY_CONCRETE_MODE] == 1L) {
            ConcreteCostMode.READY_MIX
        } else {
            ConcreteCostMode.RAW_MATERIALS
        }
    }

    fun calculate(
        params: StructuralParams,
        result: TakeoffResult,
        priceMap: Map<String, Long>,
    ): CostEstimateSummary {
        val mode = resolveConcreteMode(priceMap)
        val items = mutableListOf<CostLineItem>()

        fun addItem(
            key: String,
            titleFa: String,
            category: CostLineCategory,
            unitLabelFa: String,
            quantity: Double,
            qtyFormat: String,
            noteFa: String = "",
        ) {
            if (quantity <= 0.0) return
            val unitPrice = (priceMap[key] ?: 0L).coerceAtLeast(0L)
            val total = (quantity * unitPrice.toDouble()).roundToLong()
            items.add(
                CostLineItem(
                    key = key,
                    titleFa = titleFa,
                    category = category,
                    unitLabelFa = unitLabelFa,
                    quantity = quantity,
                    quantityDisplay = qtyFormat,
                    unitPriceRial = unitPrice,
                    totalPriceRial = total,
                    noteFa = noteFa,
                )
            )
        }

        // 1. Rebar (includes longitudinal, stirrups, crossties, overlap, negative bars + waste)
        addItem(
            key = KEY_REBAR,
            titleFa = "میلگرد مصرفی (با ${params.wastePercent.toInt()}% پرت)",
            category = CostLineCategory.STEEL,
            unitLabelFa = "کیلوگرم",
            quantity = result.totalRebarWithWasteKg,
            qtyFormat = "${formatDecimal(result.totalRebarWithWasteKg, 1)} kg",
            noteFa = "${result.totalStockBars12m} شاخه ۱۲ متری (شامل طولی، خاموت، سنجاقی، اورلپ و منفی اتکا)",
        )

        // 2. Concrete & Cement / Aggregates based on mode
        val wm = result.wallMasonrySummary
        if (mode == ConcreteCostMode.RAW_MATERIALS) {
            addItem(
                key = KEY_CEMENT_BAG,
                titleFa = "سیمان (کیسه ۵۰ کیلویی)",
                category = CostLineCategory.CONCRETE,
                unitLabelFa = "کیسه",
                quantity = result.totalCementWithMortarBags.toDouble(),
                qtyFormat = "${formatInt(result.totalCementWithMortarBags.toLong())} کیسه",
                noteFa = "بتن سازه‌ای + مگر + ملات دیوارچینی",
            )
            addItem(
                key = KEY_SAND_M3,
                titleFa = "ماسه شسته",
                category = CostLineCategory.CONCRETE,
                unitLabelFa = "مترمکعب",
                quantity = result.totalSandWithMortarM3,
                qtyFormat = "${formatDecimal(result.totalSandWithMortarM3, 1)} m³",
                noteFa = "معادل ${formatDecimal(result.totalSandWithMortarTon, 1)} تن (شامل ملات)",
            )
            addItem(
                key = KEY_GRAVEL_M3,
                titleFa = "شن بادامی / نخودی",
                category = CostLineCategory.CONCRETE,
                unitLabelFa = "مترمکعب",
                quantity = result.gravelM3,
                qtyFormat = "${formatDecimal(result.gravelM3, 1)} m³",
                noteFa = "معادل ${formatDecimal(result.gravelTon, 1)} تن",
            )
        } else {
            val totalConcreteAll = result.totalConcreteM3 + result.leanConcreteM3
            addItem(
                key = KEY_READY_CONCRETE_M3,
                titleFa = "بتن آماده (سازه‌ای و مگر)",
                category = CostLineCategory.CONCRETE,
                unitLabelFa = "مترمکعب",
                quantity = totalConcreteAll,
                qtyFormat = "${formatDecimal(totalConcreteAll, 2)} m³",
                noteFa = "سازه‌ای ${formatDecimal(result.totalConcreteM3, 1)} + مگر ${formatDecimal(result.leanConcreteM3, 1)}",
            )
            if (wm != null && wm.mortarCementBags50Kg > 0.0) {
                val bags = ceil(wm.mortarCementBags50Kg).toInt()
                addItem(
                    key = KEY_MORTAR_CEMENT_BAG,
                    titleFa = "سیمان ملات دیوارچینی",
                    category = CostLineCategory.CONCRETE,
                    unitLabelFa = "کیسه",
                    quantity = bags.toDouble(),
                    qtyFormat = "${formatInt(bags.toLong())} کیسه",
                    noteFa = "ملات ۱:۴ دیوار",
                )
            }
            if (wm != null && wm.mortarSandM3 > 0.0) {
                addItem(
                    key = KEY_MORTAR_SAND_M3,
                    titleFa = "ماسه ملات دیوارچینی",
                    category = CostLineCategory.CONCRETE,
                    unitLabelFa = "مترمکعب",
                    quantity = wm.mortarSandM3,
                    qtyFormat = "${formatDecimal(wm.mortarSandM3, 2)} m³",
                )
            }
        }

        // 3. Formwork
        addItem(
            key = KEY_FORMWORK_M2,
            titleFa = "قالب‌بندی",
            category = CostLineCategory.FORMWORK,
            unitLabelFa = "مترمربع",
            quantity = result.totalFormworkM2,
            qtyFormat = "${formatDecimal(result.totalFormworkM2, 1)} m²",
            noteFa = "فونداسیون، ستون، تیر و سقف",
        )

        // 4. Joist / Block / EPS Foam
        result.joistBlockSummary?.let { jb ->
            addItem(
                key = KEY_JOIST_M,
                titleFa = "تیرچه سقفی",
                category = CostLineCategory.SLAB,
                unitLabelFa = "متر طول",
                quantity = jb.totalJoistLengthM,
                qtyFormat = "${formatDecimal(jb.totalJoistLengthM, 1)} m",
                noteFa = "${jb.totalJoistCount} عدد تیرچه (${jb.joistUnitLengthM} m)",
            )
            if (jb.infillType == JoistInfillType.EPS_FOAM) {
                addItem(
                    key = KEY_CEILING_FOAM,
                    titleFa = "فوم / یونولیت سقفی (دانسیته ${jb.foamDensityKgPerM3})",
                    category = CostLineCategory.SLAB,
                    unitLabelFa = "ورق ۲ متری",
                    quantity = jb.totalInfillCount.toDouble(),
                    qtyFormat = "${formatInt(jb.totalInfillCount.toLong())} ورق",
                    noteFa = "حجم ${formatDecimal(jb.foamTotalVolumeM3, 2)} m³ • وزن ${formatDecimal(jb.foamTotalWeightKg, 1)} kg",
                )
            } else {
                addItem(
                    key = KEY_CEILING_BLOCK,
                    titleFa = "بلوک سقفی",
                    category = CostLineCategory.SLAB,
                    unitLabelFa = "عدد",
                    quantity = jb.totalInfillCount.toDouble(),
                    qtyFormat = "${formatInt(jb.totalInfillCount.toLong())} عدد",
                    noteFa = "${jb.infillWidthCm.toInt()}×${jb.infillUnitLengthCm.toInt()}×${jb.blockHeightCm.toInt()} cm",
                )
            }
        }

        // 5. Wall masonry units
        if (wm != null) {
            val wallKey = "$KEY_WALL_UNIT_PREFIX${params.wallUnitType.lowercase(Locale.US)}"
            addItem(
                key = wallKey,
                titleFa = wm.unitTitleFa,
                category = CostLineCategory.WALL,
                unitLabelFa = wm.unitLabelFa,
                quantity = wm.totalUnits.toDouble(),
                qtyFormat = "${formatInt(wm.totalUnits.toLong())} ${wm.unitLabelFa}",
                noteFa = "متراژ خالص دیوار: ${formatDecimal(wm.netAreaM2, 1)} m²",
            )
        }

        // 6. Wallpost & anchor bolts (Concrete structures)
        result.wallPostSummary?.let { wp ->
            addItem(
                key = KEY_WALLPOST_KG,
                titleFa = "پروفیل والپست (${wp.profileTitle})",
                category = CostLineCategory.WALL,
                unitLabelFa = "کیلوگرم",
                quantity = wp.totalWeightKg,
                qtyFormat = "${formatDecimal(wp.totalWeightKg, 1)} kg",
                noteFa = "طول کل ${formatDecimal(wp.totalLengthM, 1)} m (قائم ${wp.verticalCount} + افقی ${wp.horizontalCount})",
            )
            addItem(
                key = KEY_ANCHOR_BOLT,
                titleFa = "انکربولت (M${wp.boltDiameterMm})",
                category = CostLineCategory.WALL,
                unitLabelFa = "عدد",
                quantity = wp.anchorBoltCount.toDouble(),
                qtyFormat = "${formatInt(wp.anchorBoltCount.toLong())} عدد",
            )
            addItem(
                key = KEY_COLUMN_CLIP,
                titleFa = "بست / ناودانی منقطع ستون",
                category = CostLineCategory.WALL,
                unitLabelFa = "عدد",
                quantity = wp.columnClipCount.toDouble(),
                qtyFormat = "${formatInt(wp.columnClipCount.toLong())} عدد",
            )
            addItem(
                key = KEY_BED_JOINT_REBAR_M,
                titleFa = "میلگرد بستر دیوار",
                category = CostLineCategory.WALL,
                unitLabelFa = "متر طول",
                quantity = wp.bedJointRebarLengthM,
                qtyFormat = "${formatDecimal(wp.bedJointRebarLengthM, 1)} m",
            )
        }

        val grandTotal = items.sumOf { it.totalPriceRial }
        val categorySubtotals = items
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.totalPriceRial } }
        val costPerM2 = if (result.totalBuiltAreaM2 > 0.0) {
            (grandTotal.toDouble() / result.totalBuiltAreaM2).roundToLong()
        } else 0L

        return CostEstimateSummary(
            mode = mode,
            items = items,
            categorySubtotals = categorySubtotals,
            grandTotalRial = grandTotal,
            costPerM2Rial = costPerM2,
            pricedItemCount = items.count { it.unitPriceRial > 0L },
        )
    }

    fun formatRial(amount: Long): String {
        return "${formatInt(amount)} ریال"
    }

    fun formatInt(value: Long): String {
        return String.format(Locale.US, "%,d", value)
    }

    private fun formatDecimal(value: Double, decimals: Int): String {
        return String.format(Locale.US, "%,.${decimals}f", value)
    }

    fun formatShareCostReport(
        params: StructuralParams,
        result: TakeoffResult,
        estimate: CostEstimateSummary,
        officeProfile: OfficeProfile? = null,
    ): String {
        val sb = StringBuilder()
        if (officeProfile != null && officeProfile.isConfigured) {
            if (officeProfile.officeName.isNotBlank()) sb.appendLine("دفتر فنی مهندسی: ${officeProfile.officeName}")
            if (officeProfile.engineerName.isNotBlank()) sb.appendLine("مهندس مسئول: ${officeProfile.engineerName}")
            if (officeProfile.licenseNumber.isNotBlank()) sb.appendLine("شماره پروانه: ${officeProfile.licenseNumber}")
            if (officeProfile.phone.isNotBlank()) sb.appendLine("تماس: ${officeProfile.phone}")
            sb.appendLine("════════════════════════════════")
        }
        sb.appendLine("گزارش برآورد هزینه مصالح ساختمانی")
        sb.appendLine("تاریخ گزارش: ${JalaliDateUtil.formatJalaliDate()}")
        sb.appendLine("پروژه: ${params.projectName}")
        if (params.clientName.isNotBlank()) sb.appendLine("نام مشتری / کارفرما: ${params.clientName}")
        sb.appendLine("روش برآورد بتن: ${estimate.mode.titleFa}")
        sb.appendLine("زیربنا: ${formatDecimal(result.totalBuiltAreaM2, 1)} m² | طبقات: ${params.floors}")
        sb.appendLine("────────────────────────────────")
        estimate.items.forEach { item ->
            sb.appendLine("• ${item.titleFa}: ${item.quantityDisplay} × ${formatInt(item.unitPriceRial)} = ${formatRial(item.totalPriceRial)}")
        }
        sb.appendLine("────────────────────────────────")
        sb.appendLine("جمع کل برآورد مصالح: ${formatRial(estimate.grandTotalRial)}")
        sb.appendLine("هزینه تقریبی هر مترمربع زیربنا: ${formatRial(estimate.costPerM2Rial)}")
        return sb.toString()
    }
}
