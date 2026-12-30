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
        assertEquals(6, result.detectedColumnCount)
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(10.0, result.planLengthM, 0.05)
        assertEquals(100.0, result.detectedAreaM2, 0.1)
    }

    @Test
    fun jalaliConversion_2026_12_30() {
        val j = JalaliDateUtil.toJalali(2026, 12, 30)
        assertEquals(1405, j.year)
        assertEquals(10, j.month)
        assertEquals(9, j.day)
    }
}
