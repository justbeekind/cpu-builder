package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.SignalKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PipelineRegisterTest {
    private val fields = listOf(Field("PC", 32), Field("RegWrite", 1, SignalKind.CONTROL))
    private val plain = PipelineRegister(Stage.IF_ID, fields)
    private val stalling = PipelineRegister(Stage.IF_ID, fields, hasWrite = true, hasFlush = true)

    @Test
    fun portsComeFromTheFields() {
        assertEquals(listOf("PC in", "RegWrite in"), plain.inputs.map { it.name })
        assertEquals(listOf("PC", "RegWrite"), plain.outputs.map { it.name })
        assertEquals(listOf(32, 1), plain.outputs.map { it.width })
        assertEquals(SignalKind.CONTROL, plain.inputs[1].kind)
        assertEquals(listOf("PC in", "RegWrite in", "Write", "Flush"), stalling.inputs.map { it.name })
        assertEquals("IfId", plain.type)
        assertEquals(setOf("IfId", "IdEx", "ExMem", "MemWb"), Stage.entries.map { it.type }.toSet())
    }

    @Test
    fun startsAsAnEmptySlotAndOutputsDependOnNoInput() {
        assertEquals(0, plain.evaluate("PC", emptyMap(), plain.initialState))
        assertEquals(0, plain.evaluate("RegWrite", emptyMap(), plain.initialState))
        assertTrue(plain.dependencies("PC").isEmpty())
    }

    @Test
    fun latchesItsInputsOnTheClockEdge() {
        val next = plain.clock(mapOf("PC in" to 8, "RegWrite in" to 1), plain.initialState)
        assertEquals(8, plain.evaluate("PC", emptyMap(), next))
        assertEquals(1, plain.evaluate("RegWrite", emptyMap(), next))
        assertEquals(0, plain.evaluate("PC", emptyMap(), plain.initialState))
    }

    @Test
    fun anUndefinedInputMakesThatFieldUndefined() {
        val next = plain.clock(mapOf("RegWrite in" to 1), plain.initialState)
        assertNull(plain.evaluate("PC", emptyMap(), next))
        assertEquals(1, plain.evaluate("RegWrite", emptyMap(), next))
    }

    @Test
    fun writeZeroHoldsAndFlushStoresZeros() {
        val loaded = stalling.clock(mapOf("PC in" to 8, "RegWrite in" to 1, "Write" to 1, "Flush" to 0), stalling.initialState)
        assertEquals(FieldsState(mapOf("PC" to 8, "RegWrite" to 1)), loaded)

        val held = stalling.clock(mapOf("PC in" to 12, "RegWrite in" to 0, "Write" to 0, "Flush" to 0), loaded)
        assertEquals(loaded, held)

        val flushed = stalling.clock(mapOf("PC in" to 12, "RegWrite in" to 1, "Write" to 0, "Flush" to 1), loaded)
        assertEquals(stalling.initialState, flushed)
    }

    @Test
    fun unconnectedWriteAndFlushMeanLatchNormally() {
        val next = stalling.clock(mapOf("PC in" to 8, "RegWrite in" to 1), stalling.initialState)
        assertEquals(FieldsState(mapOf("PC" to 8, "RegWrite" to 1)), next)
    }

    @Test
    fun lectureRegistersCarryTheListedFields() {
        fun names(register: PipelineRegister) = register.fields.map { it.name }.toSet()
        assertEquals(
            setOf("PC", "Instruction[6-0]", "Instruction[19-15]", "Instruction[24-20]", "Instruction[11-7]", "Instruction[31-0]", "Instruction[30,14-12]"),
            names(PipelineRegister.ifId()),
        )
        assertEquals(
            setOf("RegWrite", "MemtoReg", "Branch", "MemRead", "MemWrite", "ALUOp", "ALUSrc", "PC", "Read data 1", "Read data 2", "Imm", "Instruction[30,14-12]", "Instruction[11-7]"),
            names(PipelineRegister.idEx()),
        )
        assertEquals(
            setOf("RegWrite", "MemtoReg", "Branch", "MemRead", "MemWrite", "Branch target", "Zero", "ALU result", "Read data 2", "Instruction[11-7]"),
            names(PipelineRegister.exMem()),
        )
        assertEquals(
            setOf("RegWrite", "MemtoReg", "Read data", "ALU result", "Instruction[11-7]"),
            names(PipelineRegister.memWb()),
        )
        assertEquals(2, PipelineRegister.idEx().fields.single { it.name == "ALUOp" }.width)
    }
}
