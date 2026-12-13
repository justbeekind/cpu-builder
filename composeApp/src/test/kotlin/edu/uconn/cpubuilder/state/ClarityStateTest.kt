package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.level.Limits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClarityStateTest {
    private fun placement(id: String, part: String, x: Int, y: Int) = Placement(id, checkNotNull(Catalog.create(part)), Cell(x, y))

    @Test
    fun `blocks that share a name get where they sit and the rest keep their plain name`() {
        val placements = listOf(
            placement("a", "Adder", 0, 0), placement("b", "Adder", 60, 60), placement("m", "Mux", 30, 30), placement("c", "Adder", 0, 60),
        ).associateBy { it.id }
        val names = boardNames(placements)
        assertEquals("Add (top left)", names.name("a"))
        assertEquals("Add (bottom right)", names.name("b"))
        assertEquals("Add (bottom left)", names.name("c"))
        assertEquals("Mux", names.name("m"))
    }

    @Test
    fun `two blocks in the same part of the board are numbered`() {
        val placements = listOf(placement("a", "Adder", 0, 0), placement("b", "Adder", 2, 0), placement("far", "Mux", 60, 60)).associateBy { it.id }
        val names = boardNames(placements)
        assertEquals("Add (top left, 1)", names.name("a"))
        assertEquals("Add (top left, 2)", names.name("b"))
    }

    @Test
    fun `a loop names its blocks and marks the wires that close it`() {
        val wires = listOf(
            Wire(PortRef("a", "Sum"), PortRef("b", "A")),
            Wire(PortRef("b", "Sum"), PortRef("a", "A")),
            Wire(PortRef("a", "Sum"), PortRef("c", "A")),
        )
        val names = boardNames(listOf(placement("a", "Adder", 0, 0), placement("b", "Adder", 60, 60), placement("c", "Alu", 30, 0)).associateBy { it.id })
        val problem = wiringProblem(CircuitError.CombinationalLoop(listOf(PortRef("a", "Sum"), PortRef("b", "Sum"))), wires, names)
        assertEquals(listOf("a", "b"), problem.blocks)
        assertEquals(wires.take(2).toSet(), problem.wires)
        assertTrue("Add (top left) → Add (bottom right) → Add (top left)" in problem.text)
        assertTrue(problem.text.endsWith("Remove a wire in the loop or add a register."))
    }

    @Test
    fun `a width mismatch says both widths and what to do`() {
        val wire = Wire(PortRef("a", "Sum"), PortRef("m", "Select"))
        val problem = wiringProblem(CircuitError.WidthMismatch(wire, 32, 1), listOf(wire), ComponentNames.Raw)
        assertEquals("a.Sum is 32 bits wide but m.Select takes 1 bit. Remove this wire or connect it to an input that is 32 bits wide.", problem.text)
        assertEquals(setOf(wire), problem.wires)
    }

    private fun level(program: edu.uconn.cpubuilder.game.level.ProgramTask?, limits: Limits = Limits()): Level =
        LevelLoader.loadAll().first { it.id == "3-4-sum-array" }.copy(program = program, limits = limits)

    @Test
    fun `limits list only what the level sets and count live`() {
        val base = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }.program!!
        assertEquals(
            listOf(LimitLine("Allowed", base.allowed.joinToString(", "))),
            limitLines(level(base.copy(maxInstructions = null, maxCycles = null)), 5, 18),
        )
        val limited = limitLines(level(base.copy(maxInstructions = 7, maxCycles = 100), Limits(maxParts = 20)), 8, 18)
        assertEquals(
            listOf(LimitLine("Instructions", "8 / 7", over = true), LimitLine("Cycles", "at most 100"), LimitLine("Parts", "18 / 20")),
            limited.drop(1),
        )
        assertEquals(emptyList(), limitLines(level(null), 0, 0))
    }

    private fun explain(kind: EncodeKind, prompt: String, answer: String, address: Int = 0) = explain(EncodeTask(kind, prompt, address), answer)

    @Test
    fun `a machine word names the first field that differs and a right one has nothing to say`() {
        assertNull(explain(EncodeKind.TO_MACHINE, "add x1, x2, x3", "0x003100B3"))
        assertEquals(EncodeFeedback("funct3 does not match.", "funct3"), explain(EncodeKind.TO_MACHINE, "add x1, x2, x3", "0x003110B3"))
        assertEquals("opcode", explain(EncodeKind.TO_MACHINE, "add x1, x2, x3", "0x003100B2")?.field)
        assertEquals("funct7", explain(EncodeKind.TO_MACHINE, "add x1, x2, x3", "0x403100B3")?.field)
        assertTrue(explain(EncodeKind.TO_MACHINE, "add x1, x2, x3", "hello")!!.message.startsWith("Enter the word as hex"))
    }

    @Test
    fun `an assembly answer names the first wrong part or the assembler's error`() {
        fun part(answer: String) = explain(EncodeKind.TO_ASSEMBLY, "0x003100B3", answer)?.message
        assertNull(part("add x1, x2, x3"))
        assertEquals("The mnemonic does not match.", part("sub x1, x2, x3"))
        assertEquals("The rd does not match.", part("add x5, x2, x3"))
        assertEquals("The rs1 does not match.", part("add x1, x5, x3"))
        assertEquals("The rs2 does not match.", part("add x1, x2, x5"))
        assertTrue(part("add x1, x2, x32")!!.startsWith("Does not assemble:"))
        assertEquals("Enter one instruction.", part(""))
        assertEquals("The immediate does not match.", explain(EncodeKind.TO_ASSEMBLY, "0x02010113", "addi x2, x2, 7")?.message)
    }

    @Test
    fun `a branch answer with a label of its own choosing is judged by its other parts`() {
        val word = "0x00208463"
        assertNull(explain(EncodeKind.TO_ASSEMBLY, word, "beq x1, x2, anywhere", 0x400))
        assertEquals("The rs2 does not match.", explain(EncodeKind.TO_ASSEMBLY, word, "beq x1, x3, anywhere", 0x400)?.message)
    }

    @Test
    fun `an immediate answer says what to enter or that it is not the one`() {
        assertNull(explain(EncodeKind.IMMEDIATE, "0x00208463", "8", 0x400))
        assertEquals("Enter a decimal number or 0x hex.", explain(EncodeKind.IMMEDIATE, "0x00208463", "eight", 0x400)?.message)
        assertTrue(explain(EncodeKind.IMMEDIATE, "0x00208463", "9", 0x400)!!.message.startsWith("That is not the immediate"))
    }
}
