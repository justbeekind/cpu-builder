package edu.uconn.cpubuilder.ui

import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LevelSelectLayoutTest {
    private val perEra = LevelLoader.loadAll().groupingBy { it.era }.eachCount()

    @Test
    fun `four cards fit on a line of a 1400 wide window`() {
        assertEquals(4, LevelSelectLayout.perLine(1400))
        assertEquals(1, LevelSelectLayout.perLine(300))
    }

    @Test
    fun `every card of every era sits inside the window width`() {
        for ((era, count) in perEra) {
            for (index in 0 until count) {
                val center = LevelSelectLayout.cardCenter(era, index, perEra)
                assertTrue(center.x + LevelSelectLayout.CARD_WIDTH / 2f <= 1400 - LevelSelectLayout.PAD, "era $era card $index")
            }
        }
    }

    @Test
    fun `the fifth card of an era starts a second line under the first`() {
        val first = LevelSelectLayout.cardCenter(3, 0, perEra)
        val fifth = LevelSelectLayout.cardCenter(3, 4, perEra)
        assertEquals(first.x, fifth.x)
        assertEquals(first.y + LevelSelectLayout.CARD_HEIGHT + LevelSelectLayout.CARD_GAP, fifth.y)
        assertEquals(LevelSelectLayout.cardCenter(3, 1, perEra).x, LevelSelectLayout.cardCenter(3, 5, perEra).x)
    }

    @Test
    fun `an era with two lines is taller and pushes the eras below it down`() {
        assertTrue(LevelSelectLayout.eraHeight(6, 1400) > LevelSelectLayout.eraHeight(4, 1400))
        assertEquals(
            LevelSelectLayout.cardCenter(4, 0, perEra).y - LevelSelectLayout.cardCenter(3, 0, perEra).y,
            LevelSelectLayout.eraHeight(6, 1400).toFloat(),
        )
    }
}
