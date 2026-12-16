package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Test

class RetroCurveTest {
    @Test
    fun masterChangesOutputWithoutMovingTheHandles() {
        val dim = RetroCurve(master = 1, left = 20, middle = null, right = 80)
        val bright = dim.copy(master = 100)

        assertEquals(0.5f, dim.shapeAt(0.5f), 0.0001f)
        assertEquals(bright.shapeAt(0.5f), dim.shapeAt(0.5f), 0.0001f)
        assertEquals(0.005f, dim.outputAt(0.5f), 0.0001f)
        assertEquals(0.5f, bright.outputAt(0.5f), 0.0001f)
    }

    @Test
    fun liftingTheMidpointChangesBothSegmentsWithoutMovingTheEdges() {
        val curve = RetroCurve(master = 30, left = 20, middle = null, right = 80)
            .withHandle(1, 90)

        assertEquals(0.20f, curve.shapeAt(0f), 0.0001f)
        assertEquals(0.55f, curve.shapeAt(0.25f), 0.0001f)
        assertEquals(0.90f, curve.shapeAt(0.5f), 0.0001f)
        assertEquals(0.85f, curve.shapeAt(0.75f), 0.0001f)
        assertEquals(0.80f, curve.shapeAt(1f), 0.0001f)
    }
}
