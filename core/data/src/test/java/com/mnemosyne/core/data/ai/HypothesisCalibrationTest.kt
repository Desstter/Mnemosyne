package com.mnemosyne.core.data.ai

import com.mnemosyne.core.domain.model.CausalDirection
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HypothesisCalibrationTest {

    private fun hypothesis(
        confidence: Float,
        support: Int = 0,
        contradiction: Int = 0,
        status: HypothesisStatus = HypothesisStatus.OPEN,
    ) = Hypothesis(
        id = "hyp-1",
        statement = "Los días con más pantalla duermes menos.",
        rationale = "",
        confidence = confidence,
        status = status,
        createdAt = 0,
        updatedAt = 0,
        driverMetricKey = "screen_time_minutes",
        outcomeMetricKey = "sleep_hours",
        lagDays = 0,
        direction = CausalDirection.OUTCOME_DECREASES,
        supportCount = support,
        contradictionCount = contradiction,
    )

    @Test
    fun `thumbs up raises confidence and support`() {
        val before = hypothesis(confidence = 0.5f)
        val after = HypothesisCalibration.applyUserFeedback(before, positive = true, now = 100L)

        assertTrue("confidence should rise", after.confidence > before.confidence)
        assertEquals(1, after.supportCount)
        assertEquals(0, after.contradictionCount)
        assertEquals(100L, after.updatedAt)
    }

    @Test
    fun `thumbs down lowers confidence and contradiction`() {
        val before = hypothesis(confidence = 0.5f)
        val after = HypothesisCalibration.applyUserFeedback(before, positive = false, now = 100L)

        assertTrue("confidence should drop", after.confidence < before.confidence)
        assertEquals(0, after.supportCount)
        assertEquals(1, after.contradictionCount)
    }

    @Test
    fun `repeated support promotes to SUPPORTED once both gates pass`() {
        var h = hypothesis(confidence = 0.8f, support = 2)
        // One more positive thumb crosses both the confidence and the count gate.
        h = HypothesisCalibration.applyUserFeedback(h, positive = true, now = 1L)
        assertEquals(HypothesisStatus.SUPPORTED, h.status)
    }

    @Test
    fun `confidence stays within bounds under repeated negative feedback`() {
        var h = hypothesis(confidence = 0.5f)
        repeat(20) { h = HypothesisCalibration.applyUserFeedback(h, positive = false, now = it.toLong()) }
        assertTrue(h.confidence >= HypothesisCalibration.CONFIDENCE_FLOOR.toFloat())
        assertTrue(h.confidence < 0.5f)
    }
}
