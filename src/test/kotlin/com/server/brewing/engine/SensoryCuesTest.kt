package com.server.brewing.engine

import com.server.brewing.engine.SensoryCues
import org.bukkit.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SensoryCuesTest {

    @Test
    fun splashPitchProgressesByIngredientCount() {
        assertEquals(1.1f, SensoryCues.splashPitch(0), 0.001f)
        assertEquals(1.25f, SensoryCues.splashPitch(1), 0.001f)
        assertEquals(1.55f, SensoryCues.splashPitch(3), 0.001f)
    }

    @Test
    fun smokeDueReturnsTrueOnlyOnThirtiethTick() {
        assertFalse(SensoryCues.smokeDue(0))
        assertFalse(SensoryCues.smokeDue(10))
        assertTrue(SensoryCues.smokeDue(30))
        assertFalse(SensoryCues.smokeDue(45))
        assertTrue(SensoryCues.smokeDue(60))
    }

    @Test
    fun artisanPulseDueReturnsTrueOnTwentiethTick() {
        assertFalse(SensoryCues.artisanPulseDue(10))
        assertTrue(SensoryCues.artisanPulseDue(20))
        assertFalse(SensoryCues.artisanPulseDue(30))
        assertTrue(SensoryCues.artisanPulseDue(40))
    }

    @Test
    fun rawPitchIsConstant() {
        assertEquals(0.6f, SensoryCues.pitchFor(QualityTier.RAW, 0.0))
        assertEquals(0.6f, SensoryCues.pitchFor(QualityTier.RAW, 0.5))
        assertEquals(0.6f, SensoryCues.pitchFor(QualityTier.RAW, 1.0))
    }

    @Test
    fun burntPitchIsConstant() {
        assertEquals(0.5f, SensoryCues.pitchFor(QualityTier.BURNT, 0.0))
        assertEquals(0.5f, SensoryCues.pitchFor(QualityTier.BURNT, 0.5))
        assertEquals(0.5f, SensoryCues.pitchFor(QualityTier.BURNT, 1.0))
    }

    @Test
    fun artisanPitchIsConstant() {
        assertEquals(1.6f, SensoryCues.pitchFor(QualityTier.ARTISAN, 0.0))
        assertEquals(1.6f, SensoryCues.pitchFor(QualityTier.ARTISAN, 0.5))
        assertEquals(1.6f, SensoryCues.pitchFor(QualityTier.ARTISAN, 1.0))
    }

    @Test
    fun weakPitchInterpolatesFromLowToHigh() {
        assertEquals(0.9f, SensoryCues.pitchFor(QualityTier.WEAK, 0.0))
        assertEquals(1.15f, SensoryCues.pitchFor(QualityTier.WEAK, 0.5))
        assertEquals(1.4f, SensoryCues.pitchFor(QualityTier.WEAK, 1.0))
    }

    @Test
    fun bandProgressIsZeroWhenToEqualsFrom() {
        assertEquals(0.0, SensoryCues.bandProgress(5.0, 5.0, 5.0))
        assertEquals(0.0, SensoryCues.bandProgress(3.0, 10.0, 10.0))
    }

    @Test
    fun bandProgressIsZeroWhenToLessThanFrom() {
        assertEquals(0.0, SensoryCues.bandProgress(5.0, 10.0, 5.0))
    }

    @Test
    fun bandProgressClampsToZeroWhenEffBelowFrom() {
        assertEquals(0.0, SensoryCues.bandProgress(0.0, 10.0, 20.0))
    }

    @Test
    fun bandProgressClampsToOneWhenEffAboveTo() {
        assertEquals(1.0, SensoryCues.bandProgress(30.0, 10.0, 20.0))
    }

    @Test
    fun bandProgressCalculatesCorrectlyWithinRange() {
        assertEquals(0.0, SensoryCues.bandProgress(10.0, 10.0, 20.0))
        assertEquals(0.5, SensoryCues.bandProgress(15.0, 10.0, 20.0))
        assertEquals(1.0, SensoryCues.bandProgress(20.0, 10.0, 20.0))
    }

    @Test
    fun warningCueReturnsFalseWhenWindowIsZero() {
        assertFalse(SensoryCues.warningCue(60.0, 60.0, 0.0))
    }

    @Test
    fun warningCueReturnsFalseWhenWindowIsNegative() {
        assertFalse(SensoryCues.warningCue(60.0, 60.0, -5.0))
    }

    @Test
    fun warningCueReturnsTrueInsideLastFifteenPercent() {
        // Window is 15 seconds, last 15% = 12.75 to 15
        assertTrue(SensoryCues.warningCue(73.0, 60.0, 15.0))
        assertTrue(SensoryCues.warningCue(74.0, 60.0, 15.0))
        assertTrue(SensoryCues.warningCue(75.0, 60.0, 15.0))
    }

    @Test
    fun warningCueReturnsFalseBeforeStartOfDay() {
        // Window is 15, warning starts at 60 + 15 * 0.85 = 72.75
        assertFalse(SensoryCues.warningCue(72.0, 60.0, 15.0))
        assertFalse(SensoryCues.warningCue(72.5, 60.0, 15.0))
    }

    @Test
    fun rawProgressIsTwoFilledTwoEmpty() {
        assertEquals("▰▰▱▱▱", SensoryCues.progressBar(QualityTier.RAW))
    }

    @Test
    fun weakProgressIsFourFilledOneEmpty() {
        assertEquals("▰▰▰▰▱", SensoryCues.progressBar(QualityTier.WEAK))
    }

    @Test
    fun artisanProgressIsFiveFilledWithStars() {
        assertEquals("✦ ▰▰▰▰▰ ✦", SensoryCues.progressBar(QualityTier.ARTISAN))
    }

    @Test
    fun burntProgressIsFiveEmpty() {
        assertEquals("▱▱▱▱▱", SensoryCues.progressBar(QualityTier.BURNT))
    }

    @Test
    fun progressBarsContainNoDigits() {
        for (tier in QualityTier.values()) {
            val bar = SensoryCues.progressBar(tier)
            assertTrue(bar.none { it.isDigit() }, "Progress bar for $tier contains digits: $bar")
        }
    }

    @Test
    fun artisanSurfaceColorReturnsExactRecipeColor() {
        val recipeColor = Color.fromRGB(224, 163, 60)
        val result = SensoryCues.surfaceColor(QualityTier.ARTISAN, recipeColor, emptyList())

        assertEquals(recipeColor, result)
    }

    @Test
    fun burntSurfaceColorReturnsMurkyBrown() {
        val expected = Color.fromRGB(74, 59, 44)
        val result = SensoryCues.surfaceColor(QualityTier.BURNT, Color.fromRGB(255, 0, 0), emptyList())

        assertEquals(expected, result)
    }

    @Test
    fun rawSurfaceColorBlendsHalfTowardWhite() {
        val recipeColor = Color.fromRGB(224, 163, 60)
        // 50% blend toward white (255, 255, 255)
        // Formula: from + (to - from) * 0.5, rounded
        // R: 224 + (255 - 224) * 0.5 = 224 + 15.5 = 239.5 -> rounds to 240
        // G: 163 + (255 - 163) * 0.5 = 163 + 46 = 209
        // B: 60 + (255 - 60) * 0.5 = 60 + 97.5 = 157.5 -> rounds to 158
        val result = SensoryCues.surfaceColor(QualityTier.RAW, recipeColor, emptyList())

        assertEquals(240, result.red)
        assertEquals(209, result.green)
        assertEquals(158, result.blue)
    }

    @Test
    fun weakSurfaceColorBlendsHalfTowardWhite() {
        val recipeColor = Color.fromRGB(100, 150, 200)
        val result = SensoryCues.surfaceColor(QualityTier.WEAK, recipeColor, emptyList())

        // R: 100 + (255 - 100) * 0.5 = 100 + 77.5 = 177.5 -> rounds to 178
        // G: 150 + (255 - 150) * 0.5 = 150 + 52.5 = 202.5 -> rounds to 203
        // B: 200 + (255 - 200) * 0.5 = 200 + 27.5 = 227.5 -> rounds to 228
        assertEquals(178, result.red)
        assertEquals(203, result.green)
        assertEquals(228, result.blue)
    }

    @Test
    fun nullTierAveragesCandidateColors() {
        val color1 = Color.fromRGB(100, 200, 50)
        val color2 = Color.fromRGB(200, 100, 150)
        val candidates = listOf(color1, color2)

        val result = SensoryCues.surfaceColor(null, null, candidates)

        // Average: R: (100+200)/2 = 150, G: (200+100)/2 = 150, B: (50+150)/2 = 100
        assertEquals(150, result.red)
        assertEquals(150, result.green)
        assertEquals(100, result.blue)
    }

    @Test
    fun nullTierReturnsWhiteWhenNoCandidates() {
        val result = SensoryCues.surfaceColor(null, null, emptyList())

        assertEquals(Color.WHITE, result)
    }

    @Test
    fun infusingSessionAveragesCandidateColors() {
        // infusing session has tier == null
        val color1 = Color.fromRGB(0, 100, 200)
        val color2 = Color.fromRGB(200, 100, 0)
        val candidates = listOf(color1, color2)

        val result = SensoryCues.surfaceColor(null, null, candidates)

        assertEquals(100, result.red)
        assertEquals(100, result.green)
        assertEquals(100, result.blue)
    }
}