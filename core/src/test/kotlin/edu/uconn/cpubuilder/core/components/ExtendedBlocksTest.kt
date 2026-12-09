package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.cpu.Memory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GatesTest {
    private fun eval(gate: Combinational, a: Int?, b: Int?) =
        gate.evaluate("Out", listOfNotNull(a?.let { "A" to it }, b?.let { "B" to it }).toMap())

    private fun table(gate: Combinational) = listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1).map { (a, b) -> eval(gate, a, b) }

    @Test
    fun orTruthTable() = assertEquals(listOf(0, 1, 1, 1), table(OrGate()))

    @Test
    fun xorTruthTable() = assertEquals(listOf(0, 1, 1, 0), table(XorGate()))

    @Test
    fun undefinedInputsGiveUndefined() {
        assertNull(eval(XorGate(), null, 1))
        assertNull(eval(XorGate(), 1, null))
        assertNull(eval(OrGate(), null, 0))
        assertNull(eval(OrGate(), 0, null))
    }

    @Test
    fun portsAndTypes() {
        for ((gate, type) in listOf(OrGate() to "OrGate", XorGate() to "XorGate")) {
            assertEquals(type, gate.type)
            assertEquals(listOf(Port("A", 1, SignalKind.CONTROL), Port("B", 1, SignalKind.CONTROL)), gate.inputs)
            assertEquals(listOf(Port("Out", 1, SignalKind.CONTROL)), gate.outputs)
        }
    }
}


class Mux4Test {
    private val mux = Mux(inputs = 4)

    @Test
    fun selectsEachInput() {
        val data = mapOf("0" to 10, "1" to 11, "2" to 12, "3" to 13)
        for (select in 0..3) assertEquals(10 + select, mux.evaluate("Out", data + ("Select" to select)))
    }

    @Test
    fun onlyTheSelectedInputMustBeDefined() {
        assertEquals(12, mux.evaluate("Out", mapOf("2" to 12, "Select" to 2)))
        assertNull(mux.evaluate("Out", mapOf("0" to 1, "1" to 1, "3" to 1, "Select" to 2)))
        assertNull(mux.evaluate("Out", mapOf("0" to 1, "1" to 1, "2" to 1, "3" to 1)))
    }

    @Test
    fun ports() {
        assertEquals("Mux4", mux.type)
        assertEquals(listOf("0", "1", "2", "3", "Select"), mux.inputs.map { it.name })
        assertEquals(2, mux.inputs.last().width)
        assertEquals(SignalKind.CONTROL, mux.inputs.last().kind)
    }

    @Test
    fun twoInputMuxIsUnchanged() {
        val plain = Mux()
        assertEquals("Mux", plain.type)
        assertEquals(listOf(Port("0", 32), Port("1", 32), Port("Select", 1, SignalKind.CONTROL)), plain.inputs)
        assertEquals(Mux(32, 2), plain)
        assertEquals(5, plain.evaluate("Out", mapOf("0" to 4, "1" to 5, "Select" to 1)))
    }
}

class ExtendedAluTest {
    private val alu = Alu()

    @Test
    fun xor() {
        val inputs = mapOf("A" to 0x0F0F_1234, "B" to 0x00FF_00FF, "ALU operation" to 0b0011)
        assertEquals(0x0FF0_12CB, alu.evaluate("ALU result", inputs))
        assertEquals(0, alu.evaluate("Zero", inputs))
        assertEquals(1, alu.evaluate("Zero", inputs + ("B" to 0x0F0F_1234)))
    }
}

class ExtendedAluControlTest {
    private val control = AluControl(AluControl.EXTENDED_TABLE)

    private fun op(aluOp: Int, funct: Int, c: AluControl = control) =
        c.evaluate("ALU operation", mapOf("ALUOp" to aluOp, "Instruction[30,14-12]" to funct))

    @Test
    fun xorRow() = assertEquals(0b0011, op(0b10, 0b0100))

    @Test
    fun lectureRowsAreUnchanged() {
        assertEquals(AluControl.LECTURE_TABLE, AluControl.EXTENDED_TABLE.dropLast(1))
        for (aluOp in 0..3) {
            for (funct in 0..15) {
                if (aluOp == 0b10 && funct == 0b0100) continue
                assertEquals(op(aluOp, funct, AluControl()), op(aluOp, funct), "$aluOp $funct")
            }
        }
    }
}

class ExtendedMainControlTest {
    private val control = MainControl(MainControl.EXTENDED_TABLE, extended = true)
    private val names = listOf("Branch", "MemRead", "MemtoReg", "MemWrite", "ALUSrc", "RegWrite", "ALUOp", "Jump", "Jalr")

    private fun outputs(opcode: Int?, c: MainControl = control) =
        names.map { c.evaluate(it, if (opcode == null) emptyMap() else mapOf("Instruction[6-0]" to opcode)) }

    @Test
    fun everyRowOfTheTable() {
        //                                                   Br MR MtR MW ALUSrc RW ALUOp Jump Jalr
        assertEquals(listOf(0, 0, 0b00, 0, 0, 1, 0b10, 0, 0), outputs(0b0110011))
        assertEquals(listOf(0, 1, 0b01, 0, 1, 1, 0b00, 0, 0), outputs(0b0000011))
        assertEquals(listOf(0, 0, 0b00, 1, 1, 0, 0b00, 0, 0), outputs(0b0100011))
        assertEquals(listOf(1, 0, 0b00, 0, 0, 0, 0b01, 0, 0), outputs(0b1100011))
        assertEquals(listOf(0, 0, 0b00, 0, 1, 1, 0b00, 0, 0), outputs(0b0010011))
        assertEquals(listOf(0, 0, 0b11, 0, 0, 1, 0b00, 0, 0), outputs(0b0110111))
        assertEquals(listOf(0, 0, 0b10, 0, 0, 1, 0b00, 1, 0), outputs(0b1101111))
        assertEquals(listOf(0, 0, 0b10, 0, 1, 1, 0b00, 1, 1), outputs(0b1100111))
    }

    @Test
    fun unknownOpcodeAndUndefinedInputGiveUndefined() {
        assertEquals(List(9) { null }, outputs(0b0001111))
        assertEquals(List(9) { null }, outputs(null))
    }

    @Test
    fun portsAreOrderedAndWide() {
        assertEquals("MainControlExtended", control.type)
        assertEquals(listOf("Branch", "MemRead", "MemtoReg", "MemWrite", "ALUSrc", "RegWrite", "ALUOp", "Jump", "Jalr"), control.outputs.map { it.name })
        assertEquals(2, control.outputs.first { it.name == "MemtoReg" }.width)
        assertEquals(SignalKind.CONTROL, control.outputs.last().kind)
    }

    @Test
    fun lectureControlIsUnchanged() {
        val lecture = MainControl()
        assertEquals("MainControl", lecture.type)
        assertEquals(names.take(7), lecture.outputs.map { it.name })
        assertEquals(1, lecture.outputs.first { it.name == "MemtoReg" }.width)
        assertEquals(4, MainControl.LECTURE_TABLE.size)
    }
}

class ExtendedInstructionMemoryTest {
    private fun bit12(word: Int): Int? {
        val memory = InstructionMemory(extended = true)
        val state = MemoryState(Memory.ofWords(mapOf(0 to word)))
        return memory.evaluate("Instruction[12]", mapOf("Read address" to 0), state)
    }

    @Test
    fun bit12SeparatesBneFromBeq() {
        assertEquals(0, bit12(0x00208463))
        assertEquals(1, bit12(0x00209463))
    }

    @Test
    fun portsAndTypes() {
        val extended = InstructionMemory(extended = true)
        assertEquals("InstructionMemoryExtended", extended.type)
        assertEquals(Port("Instruction[12]", 1), extended.outputs.last())
        assertEquals(7, extended.outputs.size)
        val lecture = InstructionMemory()
        assertEquals("InstructionMemory", lecture.type)
        assertEquals(6, lecture.outputs.size)
    }
}
