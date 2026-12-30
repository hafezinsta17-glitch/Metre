package com.example

import com.example.data.parser.CadPlanParser
import com.example.util.JalaliDateUtil
import org.junit.Assert.assertEquals
import org.junit.Test

class CadPlanParserTest {

    @Test
    fun sampleDxf_ignoresAxisOverhangs_exact150m2() {
        val sample = CadPlanParser.buildSampleDxf()
        assertEquals(12, sample.detectedColumnCount)
        assertEquals(10.0, sample.planWidthM, 0.05)
        assertEquals(15.0, sample.planLengthM, 0.05)
        assertEquals(150.0, sample.detectedAreaM2, 0.1)
        assertEquals(2, sample.detectedBaysX)
        assertEquals(3, sample.detectedBaysY)
    }

    @Test
    fun dxfInCentimeters_11m_unitless_detectedAsCmNotMm() {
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
            -20
            20
            -20
            10
            20
            20
            -20
            10
            20
            20
            20
            10
            -20
            20
            20
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            1080
            20
            -20
            10
            1120
            20
            -20
            10
            1120
            20
            20
            10
            1080
            20
            20
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            -20
            20
            1180
            10
            20
            20
            1180
            10
            20
            20
            1220
            10
            -20
            20
            1220
            0
            LWPOLYLINE
            8
            S_COLUMN
            70
            1
            10
            1080
            20
            1180
            10
            1120
            20
            1180
            10
            1120
            20
            1220
            10
            1080
            20
            1220
            0
            INSERT
            8
            S_COLUMN
            2
            COL_40
            10
            0
            20
            0
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("cm_plan.dxf", dxf.byteInputStream())
        assertEquals(4, result.detectedColumnCount) // duplicate INSERT at (0,0) deduplicated!
        assertEquals(11.0, result.planWidthM, 0.05)
        assertEquals(12.0, result.planLengthM, 0.05)
        assertEquals(132.0, result.detectedAreaM2, 0.5)
    }

    @Test
    fun dxfLShapedBoundary_computesExactShoelaceArea() {
        // L-shape: 10x10 square (100) minus 4x5 corner (20) = 80 m2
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
            10
            10
            0
            20
            10
            0
            ENDSEC
            0
            EOF
        """.trimIndent()

        val result = CadPlanParser.parseStream("l_shape.dxf", dxf.byteInputStream())
        assertEquals(10.0, result.planWidthM, 0.05)
        assertEquals(10.0, result.planLengthM, 0.05)
        assertEquals(80.0, result.detectedAreaM2, 0.1)
    }

    @Test
    fun jalaliConversion_2026_12_30() {
        val j = JalaliDateUtil.toJalali(2026, 12, 30)
        assertEquals(1405, j.year)
        assertEquals(10, j.month)
        assertEquals(9, j.day)
    }
}
