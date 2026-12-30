package com.example

import com.example.data.parser.CadPlanParser
import com.example.util.JalaliDateUtil
import org.junit.Assert.assertEquals
import org.junit.Test

class CadPlanParserTest {

    @Test
    fun sampleDxf_outerColumnFaces_exact10x15_150m2() {
        val sample = CadPlanParser.buildSampleDxf()
        assertEquals(12, sample.detectedColumnCount)
        assertEquals(10.0, sample.planWidthM, 0.05)
        assertEquals(15.0, sample.planLengthM, 0.05)
        assertEquals(150.0, sample.detectedAreaM2, 0.1)
        assertEquals(2, sample.detectedBaysX)
        assertEquals(3, sample.detectedBaysY)
    }

    @Test
    fun dxfInCentimeters_outerFacesAndDeduplication() {
        // Exterior columns sit inside [0..1100] x [0..1200] cm => exact 11.0 x 12.0 = 132 m²
        val dxf = """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}INSUNITS
            70
            0
            0
            ENDSEC
            0
            SECTION
            2
            ENTITIES
            0
            LWPOLYLINE
            8
            TITLE_FRAME
            70
            1
            10
            -1000
            20
            -1000
            10
            3000
            20
            -1000
            10
            3000
            20
            3000
            10
            -1000
            20
            3000
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            0
            20
            0
            10
            40
            20
            0
            10
            40
            20
            40
            10
            0
            20
            40
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            1060
            20
            0
            10
            1100
            20
            0
            10
            1100
            20
            40
            10
            1060
            20
            40
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            0
            20
            1160
            10
            40
            20
            1160
            10
            40
            20
            1200
            10
            0
            20
            1200
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            1060
            20
            1160
            10
            1100
            20
            1160
            10
            1100
            20
            1200
            10
            1060
            20
            1200
            0
            INSERT
            8
            S_COLUMN
            2
            COL_40
            10
            20
            20
            20
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("cm_plan.dxf", dxf.byteInputStream())
        assertEquals(4, result.detectedColumnCount)
        assertEquals(11.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(132.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfLShapedBoundary_keepsExactXY_noSubtraction() {
        val dxf = """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}INSUNITS
            70
            6
            0
            ENDSEC
            0
            SECTION
            2
            ENTITIES
            0
            LWPOLYLINE
            8
            SLAB_BOUNDARY
            70
            1
            10
            0
            20
            0
            10
            10
            20
            0
            10
            10
            20
            5
            10
            6
            20
            5
            10
            6
            20
            12
            10
            0
            20
            12
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("l_shape.dxf", dxf.byteInputStream())
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(120.0, result.detectedAreaM2, 0.1)
    }

    @Test
    fun dxfMultiPlanSheet_isolatesPrimaryPlan() {
        // Two separate 10x10 plans separated by 25m gap; main plan has 6 columns, secondary has 4
        val sb = StringBuilder()
        sb.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC\n0\nSECTION\n2\nENTITIES")
        fun col(x: Double, y: Double) {
            sb.appendLine("0\nLWPOLYLINE\n8\nS_COL\n70\n1\n10\n${x - 0.2}\n20\n${y - 0.2}\n10\n${x + 0.2}\n20\n${y - 0.2}\n10\n${x + 0.2}\n20\n${y + 0.2}\n10\n${x - 0.2}\n20\n${y + 0.2}")
        }
        // Main plan [0.2..9.8] x [0.2..9.8] => outer [0..10] x [0..10] = 100 m²
        listOf(0.2, 5.0, 9.8).forEach { x -> listOf(0.2, 9.8).forEach { y -> col(x, y) } }
        // Secondary plan far right at x = 35..45
        listOf(35.2, 44.8).forEach { x -> listOf(0.2, 9.8).forEach { y -> col(x, y) } }
        sb.appendLine("0\nENDSEC\n0\nEOF")

        val result = CadPlanParser.parseStream("multi.dxf", sb.toString().byteInputStream())
        assertEquals(2, result.candidatePlans.size)
        assertEquals(6, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(10.0, result.planLengthM, 0.05)
        assertEquals(100.0, result.detectedAreaM2, 0.1)
    }

    @Test
    fun dxfStaleInsUnitsHeader_stillDetectsCentimetersFromColumns() {
        // Real drawing in cm (1000 x 1500 cm = 10 x 15 m, 40x40 cm columns), but AutoCAD template mistakenly says $INSUNITS = 4 (mm)
        val sb = StringBuilder()
        sb.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n4\n0\nENDSEC\n0\nSECTION\n2\nENTITIES")
        val xs = listOf(20.0, 500.0, 980.0)
        val ys = listOf(20.0, 500.0, 1000.0, 1480.0)
        for (y in ys) {
            for (x in xs) {
                sb.appendLine(
                    "0\nLWPOLYLINE\n8\nS_COL\n70\n1\n" +
                        "10\n${x - 20}\n20\n${y - 20}\n10\n${x + 20}\n20\n${y - 20}\n" +
                        "10\n${x + 20}\n20\n${y + 20}\n10\n${x - 20}\n20\n${y + 20}"
                )
            }
        }
        sb.appendLine("0\nENDSEC\n0\nEOF")

        val result = CadPlanParser.parseStream("stale_units.dxf", sb.toString().byteInputStream())
        assertEquals(12, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(15.0, result.planLengthM, 0.05)
        assertEquals(150.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfExplodedFourLineColumns_recoversColumnsAndExactBounds() {
        val sb = StringBuilder()
        sb.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC\n0\nSECTION\n2\nENTITIES")
        fun explodedCol(cx: Double, cy: Double, hw: Double = 0.2, hd: Double = 0.2) {
            sb.appendLine("0\nLINE\n8\nS_COLUMN\n10\n${cx - hw}\n20\n${cy - hd}\n11\n${cx + hw}\n21\n${cy - hd}")
            sb.appendLine("0\nLINE\n8\nS_COLUMN\n10\n${cx + hw}\n20\n${cy - hd}\n11\n${cx + hw}\n21\n${cy + hd}")
            sb.appendLine("0\nLINE\n8\nS_COLUMN\n10\n${cx + hw}\n20\n${cy + hd}\n11\n${cx - hw}\n21\n${cy + hd}")
            sb.appendLine("0\nLINE\n8\nS_COLUMN\n10\n${cx - hw}\n20\n${cy + hd}\n11\n${cx - hw}\n21\n${cy - hd}")
        }
        listOf(0.2, 4.0, 7.8).forEach { x -> listOf(0.2, 5.0, 9.8).forEach { y -> explodedCol(x, y) } }
        sb.appendLine("0\nENDSEC\n0\nEOF")

        val result = CadPlanParser.parseStream("exploded.dxf", sb.toString().byteInputStream())
        assertEquals(9, result.detectedColumnCount)
        assertEquals(8.0, result.planWidthM, 0.05)
        assertEquals(10.0, result.planLengthM, 0.05)
        assertEquals(80.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfRotatedColumnInsertAndNestedFloorBlock_expandsAccurately() {
        // Column block is 0.40 x 0.80 m, rotated 90 deg => becomes 0.80 x 0.40 m!
        // Placed inside a FLOOR_BLOCK shifted by (10, 20)
        val dxf = """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}INSUNITS
            70
            6
            0
            ENDSEC
            0
            SECTION
            2
            BLOCKS
            0
            BLOCK
            2
            COL_RECT
            10
            0.0
            20
            0.0
            0
            LWPOLYLINE
            8
            0
            70
            1
            10
            -0.2
            20
            -0.4
            10
            0.2
            20
            -0.4
            10
            0.2
            20
            0.4
            10
            -0.2
            20
            0.4
            0
            ENDBLK
            0
            BLOCK
            2
            FLOOR_BLK
            10
            0.0
            20
            0.0
            0
            INSERT
            8
            S_COLUMN
            2
            COL_RECT
            10
            0.4
            20
            0.2
            50
            90
            0
            INSERT
            8
            S_COLUMN
            2
            COL_RECT
            10
            9.6
            20
            0.2
            50
            90
            0
            INSERT
            8
            S_COLUMN
            2
            COL_RECT
            10
            0.4
            20
            11.8
            50
            90
            0
            INSERT
            8
            S_COLUMN
            2
            COL_RECT
            10
            9.6
            20
            11.8
            50
            90
            0
            ENDBLK
            0
            ENDSEC
            0
            SECTION
            2
            ENTITIES
            0
            INSERT
            8
            STR_PLAN
            2
            FLOOR_BLK
            10
            10.0
            20
            20.0
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("nested_block.dxf", dxf.byteInputStream())
        assertEquals(4, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(120.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfSideBySidePlansWithTightGap_separatesIntoTwoCandidates() {
        // Two 10x12 plans with 4m bays separated by only 11m gap (old gap=18m wrongly merged them!)
        val sb = StringBuilder()
        sb.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC\n0\nSECTION\n2\nENTITIES")
        fun col(x: Double, y: Double) {
            sb.appendLine("0\nLWPOLYLINE\n8\nS_COL\n70\n1\n10\n${x - 0.2}\n20\n${y - 0.2}\n10\n${x + 0.2}\n20\n${y - 0.2}\n10\n${x + 0.2}\n20\n${y + 0.2}\n10\n${x - 0.2}\n20\n${y + 0.2}")
        }
        // Plan A (12 cols): 0..10 x 0..12
        listOf(0.2, 5.0, 9.8).forEach { x -> listOf(0.2, 4.0, 8.0, 11.8).forEach { y -> col(x, y) } }
        // Plan B (9 cols): 21..29 x 0..8 (11m gap from Plan A)
        listOf(21.2, 25.0, 28.8).forEach { x -> listOf(0.2, 4.0, 7.8).forEach { y -> col(x, y) } }
        sb.appendLine("0\nENDSEC\n0\nEOF")

        val result = CadPlanParser.parseStream("tight_multi.dxf", sb.toString().byteInputStream())
        assertEquals(2, result.candidatePlans.size)
        assertEquals(12, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)

        val switched = CadPlanParser.applyCandidatePlan(result, 1)
        assertEquals(9, switched.detectedColumnCount)
        assertEquals(8.0, switched.planWidthM, 0.05)
        assertEquals(8.0, switched.planLengthM, 0.05)
    }

    @Test
    fun dxfArcWallAndPersianLayerNames_noFalseColumns() {
        val dxf = """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}INSUNITS
            70
            6
            0
            ENDSEC
            0
            SECTION
            2
            ENTITIES
            0
            LWPOLYLINE
            8
            ARC-WALL
            70
            1
            10
            0
            20
            0
            10
            10
            20
            0
            10
            10
            20
            12
            10
            0
            20
            12
            0
            LWPOLYLINE
            8
            کادر_نقشه
            70
            1
            10
            -20
            20
            -20
            10
            40
            20
            -20
            10
            40
            20
            40
            10
            -20
            20
            40
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("persian_layers.dxf", dxf.byteInputStream())
        assertEquals(0, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(120.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfWithCantileverBoundary_offersBothColumnAndBoundaryOptions() {
        val sb = StringBuilder()
        sb.appendLine("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n6\n0\nENDSEC\n0\nSECTION\n2\nENTITIES")
        // Columns inside [0..10] x [0..12]
        listOf(0.2, 5.0, 9.8).forEach { x ->
            listOf(0.2, 6.0, 11.8).forEach { y ->
                sb.appendLine(
                    "0\nLWPOLYLINE\n8\nS_COL\n70\n1\n" +
                        "10\n${x - 0.2}\n20\n${y - 0.2}\n10\n${x + 0.2}\n20\n${y - 0.2}\n" +
                        "10\n${x + 0.2}\n20\n${y + 0.2}\n10\n${x - 0.2}\n20\n${y + 0.2}"
                )
            }
        }
        // Slab cantilever extending 1.5m on +Y (0..10 x 0..13.5)
        sb.appendLine("0\nLWPOLYLINE\n8\nSLAB_OUTLINE\n70\n1\n10\n0\n20\n0\n10\n10\n20\n0\n10\n10\n20\n13.5\n10\n0\n20\n13.5")
        sb.appendLine("0\nENDSEC\n0\nEOF")

        val result = CadPlanParser.parseStream("cantilever.dxf", sb.toString().byteInputStream())
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(true, result.detectionSources.any { it.key == "boundary_union" })

        val withCantilever = CadPlanParser.applyBoundsOption(result, "boundary_union")
        assertEquals(10.0, withCantilever.planWidthM, 0.05)
        assertEquals(13.5, withCantilever.planLengthM, 0.05)
        assertEquals(135.0, withCantilever.detectedAreaM2, 0.2)
    }

    @Test
    fun dxfPaperSpaceBorderIgnored_keepsModelSpacePlan() {
        val dxf = """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}INSUNITS
            70
            6
            0
            ENDSEC
            0
            SECTION
            2
            ENTITIES
            0
            LWPOLYLINE
            8
            0
            67
            1
            70
            1
            10
            0
            20
            0
            10
            420
            20
            0
            10
            420
            20
            297
            10
            0
            20
            297
            0
            LWPOLYLINE
            8
            SLAB_BOUNDARY
            70
            1
            10
            0
            20
            0
            10
            9
            20
            0
            10
            9
            20
            14
            10
            0
            20
            14
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("paperspace.dxf", dxf.byteInputStream())
        assertEquals(9.0, result.planWidthM, 0.05)
        assertEquals(14.0, result.planLengthM, 0.05)
        assertEquals(126.0, result.detectedAreaM2, 0.2)
    }

    @Test
    fun jalaliConversion_2026_12_30() {
        val j = JalaliDateUtil.toJalali(2026, 12, 30)
        assertEquals(1405, j.year)
        assertEquals(10, j.month)
        assertEquals(9, j.day)
    }
}
