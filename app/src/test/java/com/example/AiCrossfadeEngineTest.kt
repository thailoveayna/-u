package com.example

import com.example.ai.AiCrossfadeEngine
import com.example.ai.CrossfadeCurveStyle
import com.example.model.MoodCategory
import com.example.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiCrossfadeEngineTest {

    private val engine = AiCrossfadeEngine()

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String,
        durationSec: Int = 220,
        mood: MoodCategory = MoodCategory.ALL
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        thumbnailUrl = "",
        durationSec = durationSec,
        moodTag = mood
    )

    @Test
    fun geminiJsonPlanParsesAndClampsTempoAndOffsetsSafely() {
        val outTrack = sampleTrack("a", "Titanium (Remix)", "David Guetta", durationSec = 240)
        val inTrack = sampleTrack("b", "Levels (EDM Club Mix)", "Avicii", durationSec = 210)

        val json = """
            {
              "estimatedOutgoingBpm": 126,
              "estimatedIncomingBpm": 128,
              "crossfadeDurationMs": 6200,
              "outroTrimMs": 2000,
              "incomingEntryOffsetMs": 3200,
              "curveStyle": "DJ_TEMPO_GLIDE",
              "shortMixLabel": "Khớp nhịp DJ"
            }
        """.trimIndent()

        val plan = engine.parseGeminiPlanJson(json, outTrack, inTrack, fallbackDurationMs = 3000)
        assertNotNull(plan)
        assertEquals(6200L, plan!!.crossfadeDurationMs)
        assertEquals(8200L, plan.outroLeadMs)
        assertEquals(3200L, plan.incomingEntryOffsetMs)
        assertEquals(CrossfadeCurveStyle.DJ_TEMPO_GLIDE, plan.curveStyle)
        assertTrue(plan.incomingStartTempoRatio in 0.96f..1.04f)
        assertTrue(plan.transitionBadge.contains("126→128 BPM"))
        assertTrue(plan.isGeminiPlanned)
    }

    @Test
    fun heuristicPlannerSelectsDjGlideForEdmAndSilkyCurveForBallads() {
        val edmA = sampleTrack("e1", "Lạc Trôi (Vinahouse Remix)", "DJ A", durationSec = 240)
        val edmB = sampleTrack("e2", "Bên Trên Tầng Lầu (EDM Remix)", "DJ B", durationSec = 220)
        val edmPlan = engine.buildHeuristicPlan(edmA, edmB, fallbackDurationMs = 5000)
        assertEquals(CrossfadeCurveStyle.DJ_TEMPO_GLIDE, edmPlan.curveStyle)
        assertTrue(edmPlan.incomingEntryOffsetMs >= 1500L)

        val balA = sampleTrack("b1", "Tháng Tư Là Lời Nói Dối Của Em (Acoustic)", "Hà Anh Tuấn", durationSec = 300)
        val balB = sampleTrack("b2", "Xuân Thì (Piano Ballad)", "Hà Anh Tuấn", durationSec = 280)
        val balPlan = engine.buildHeuristicPlan(balA, balB, fallbackDurationMs = 5000)
        assertEquals(CrossfadeCurveStyle.SILKY_S_CURVE, balPlan.curveStyle)
        assertTrue(balPlan.crossfadeDurationMs in 4200L..6200L)
    }

    @Test
    fun curveGainsAndTempoGlideAreMonotonicAndConvergeCleanly() {
        for (style in CrossfadeCurveStyle.entries) {
            val (outStart, inStart) = AiCrossfadeEngine.computeCurveGains(style, 0f, 1.0f)
            val (outMid, inMid) = AiCrossfadeEngine.computeCurveGains(style, 0.5f, 1.0f)
            val (outEnd, inEnd) = AiCrossfadeEngine.computeCurveGains(style, 1f, 1.0f)

            assertEquals(1.0f, outStart, 0.01f)
            assertEquals(0.0f, inStart, 0.01f)
            assertTrue("Midpoint should keep audible energy for $style", outMid + inMid >= 0.95f)
            assertEquals(0.0f, outEnd, 0.01f)
            assertEquals(1.0f, inEnd, 0.01f)
        }

        val startSpeed = AiCrossfadeEngine.computeGlidedTempoSpeed(baseSpeed = 1.0f, startRatio = 1.03f, tRaw = 0f)
        val endSpeed = AiCrossfadeEngine.computeGlidedTempoSpeed(baseSpeed = 1.0f, startRatio = 1.03f, tRaw = 1f)
        assertEquals(1.03f, startSpeed, 0.002f)
        assertEquals(1.0f, endSpeed, 0.002f)
    }
}
