package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.Test

internal fun wire(from: String, to: String) = Wire(PortRef.parse(from), PortRef.parse(to))

/** The finished board of each Era 1 level, built from the lecture datapath. */
internal object EraOne {
    private val fetchIds = listOf(SingleCycle.PC, SingleCycle.FOUR, SingleCycle.PC_ADD4, SingleCycle.INSTRUCTION_MEMORY)
    private val rTypeIds = fetchIds + listOf(SingleCycle.CONTROL, SingleCycle.ALU_CONTROL)
    private val branchIds = setOf(SingleCycle.BRANCH_ADD, SingleCycle.BRANCH_AND, SingleCycle.PC_SRC_MUX)

    private val fetchWires = listOf(
        wire("pc.Out", "instructionMemory.Read address"),
        wire("pc.Out", "pcAdd4.A"),
        wire("four.Out", "pcAdd4.B"),
        wire("pcAdd4.Sum", "pc.In"),
    )

    val rTypeStartWires = fetchWires + listOf(
        wire("instructionMemory.Instruction[6-0]", "control.Instruction[6-0]"),
        wire("control.ALUOp", "aluControl.ALUOp"),
        wire("instructionMemory.Instruction[30,14-12]", "aluControl.Instruction[30,14-12]"),
    )

    val rTypeAddedWires = listOf(
        wire("instructionMemory.Instruction[19-15]", "registers.Read register 1"),
        wire("instructionMemory.Instruction[24-20]", "registers.Read register 2"),
        wire("instructionMemory.Instruction[11-7]", "registers.Write register"),
        wire("registers.Read data 1", "alu.A"),
        wire("registers.Read data 2", "alu.B"),
        wire("aluControl.ALU operation", "alu.ALU operation"),
        wire("alu.ALU result", "registers.Write data"),
        wire("control.RegWrite", "registers.RegWrite"),
    )

    val loadStoreRerouted = listOf(wire("registers.Read data 2", "alu.B"), wire("alu.ALU result", "registers.Write data"))

    private fun lecture() = singleCycleDatapath()

    private fun board(ids: List<String>, wires: List<Wire>): Circuit {
        val lecture = lecture()
        return Circuit(lecture.components.filterKeys { it in ids }, wires)
    }

    val rTypeStart: Circuit get() = board(rTypeIds, rTypeStartWires)

    val rType: Circuit
        get() = board(rTypeIds + listOf(SingleCycle.REGISTERS, SingleCycle.ALU), rTypeStartWires + rTypeAddedWires)

    val loadStore: Circuit
        get() {
            val lecture = lecture()
            val wires = lecture.wires.filter { w -> w.from.component !in branchIds && w.to.component !in branchIds } +
                wire("pcAdd4.Sum", "pc.In")
            return Circuit(lecture.components.filterKeys { it !in branchIds }, wires)
        }

    val branch: Circuit get() = lecture()
}

/** Writes each level's `preplaced` and `wires` to build/authoring so the level files can be assembled from them. */
class EraBoardsAuthoring {
    @Test
    fun `write the era one and era two boards`() {
        val dir = File("build/authoring").apply { mkdirs() }
        val boards = mapOf(
            "1-2-r-type" to EraOne.rTypeStart,
            "1-3-load-store" to EraOne.rType,
            "1-4-branch" to EraOne.loadStore,
            "2-1-alu-control" to EraOne.branch,
        )
        for ((id, circuit) in boards) {
            dir.resolve("$id.json").writeText(levelJson.encodeToString(JsonObject.serializer(), preplacedJson(circuit, lectureBoard)))
        }
    }
}
