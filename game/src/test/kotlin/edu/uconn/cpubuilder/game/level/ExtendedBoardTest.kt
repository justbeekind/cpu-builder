package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.components.extendedDatapath
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class ExtendedBoardTest {
    @Test
    fun `extended board json lists every part and wire of the datapath`() {
        val json = extendedPreplacedJson()
        File("build/authoring").apply { mkdirs() }.resolve("extended-board.json")
            .writeText(levelJson.encodeToString(JsonObject.serializer(), json))
        assertEquals(18, (json.getValue("preplaced") as JsonArray).size)
        assertEquals(42, (json.getValue("wires") as JsonArray).size)
        assertEquals(extendedDatapath().wires.size, 42)
    }

    @Test
    fun `the bundled sum-array level is the extended datapath`() {
        val level = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }
        val expected = extendedDatapath()
        val actual = level.circuit()
        assertEquals(expected.wires.toSet(), actual.wires.toSet())
        assertEquals(expected.components.keys, actual.components.keys)
        for ((id, component) in expected.components) {
            assertEquals(component.inputs, actual.components.getValue(id).inputs, id)
            assertEquals(component.outputs, actual.components.getValue(id).outputs, id)
        }
        assertEquals(true, level.preplaced.all { it.locked })
    }
}
