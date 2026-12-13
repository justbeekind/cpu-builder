package edu.uconn.cpubuilder.ui.scale

import kotlin.test.Test
import kotlin.test.assertEquals

class UiScaleTest {
    @Test
    fun `a step is offered only when the usable screen holds 960 x 540 dp at that scale`() {
        assertEquals(listOf(100, 125, 150), allowedScales(1920, 1040))
        assertEquals(listOf(100, 125, 150, 200), allowedScales(1920, 1080))
        assertEquals(listOf(100, 125, 150, 200), allowedScales(2560, 1400))
        assertEquals(listOf(100, 125), allowedScales(1366, 728))
        assertEquals(listOf(100), allowedScales(800, 400))
    }

    @Test
    fun `the window minimum is 960 x 540 at the scale`() {
        assertEquals(960 to 540, minimumWindowSize(100))
        assertEquals(1440 to 810, minimumWindowSize(150))
        assertEquals(1920 to 1080, minimumWindowSize(200))
    }

    @Test
    fun `a window smaller than the new minimum grows but stays on the screen`() {
        assertEquals(1440 to 810, grownWindowSize(1000, 700, 150, 1920, 1040))
        assertEquals(1500 to 900, grownWindowSize(1500, 900, 150, 1920, 1040))
        assertEquals(1920 to 1040, grownWindowSize(2000, 1200, 150, 1920, 1040))
        assertEquals(1200 to 675, grownWindowSize(1000, 600, 125, 1920, 1040))
    }

    @Test
    fun `the environment overrides the stored value, which is clamped to what is allowed`() {
        val allowed = listOf(100, 125, 150)
        assertEquals(125, resolveScale("125", 150, allowed))
        assertEquals(150, resolveScale(null, 150, allowed))
        assertEquals(150, resolveScale(null, 200, allowed))
        assertEquals(100, resolveScale("nonsense", null, allowed))
        assertEquals(100, resolveScale("130", null, allowed))
        assertEquals(150, resolveScale(" 150 ", 100, allowed))
    }

    @Test
    fun `the state loads, cycles through the allowed values and stores each change`() {
        val preference = MemoryScalePreference(125)
        val scale = UiScaleState(preference, null, listOf(100, 125, 150))
        assertEquals(125, scale.percent)
        scale.cycle()
        assertEquals(150, scale.percent)
        assertEquals(150, preference.load())
        scale.cycle()
        assertEquals(100, scale.percent)
        assertEquals(100, preference.load())
    }

    @Test
    fun `the environment value is used for the run but only stored once the player changes it`() {
        val preference = MemoryScalePreference(100)
        val scale = UiScaleState(preference, "150", SCALE_STEPS)
        assertEquals(150, scale.percent)
        assertEquals(100, preference.load())
        scale.down()
        assertEquals(125, scale.percent)
        assertEquals(125, preference.load())
    }

    @Test
    fun `up and down stop at the ends and refuse steps that are not allowed`() {
        val scale = UiScaleState(MemoryScalePreference(), null, listOf(100, 125, 150))
        scale.down()
        assertEquals(100, scale.percent)
        scale.up()
        scale.up()
        scale.up()
        assertEquals(150, scale.percent)
        scale.set(200)
        assertEquals(150, scale.percent)
    }

    @Test
    fun `the preferences store keeps the value between instances and ignores junk`() {
        val node = java.util.prefs.Preferences.userRoot().node("edu/uconn/cpubuilder-test-${System.nanoTime()}")
        try {
            assertEquals(null, PrefsScalePreference(node).load())
            PrefsScalePreference(node).store(150)
            assertEquals(150, PrefsScalePreference(node).load())
            node.putInt("uiScale", 137)
            assertEquals(null, PrefsScalePreference(node).load())
        } finally {
            node.removeNode()
        }
    }
}
