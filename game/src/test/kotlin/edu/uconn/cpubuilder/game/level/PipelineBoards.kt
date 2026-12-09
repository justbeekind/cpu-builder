package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Forwarding
import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.Test

/** Where each part of the plain pipeline sits on the board (the cells of `PipelineLayout.kt`) and its Catalog name. */
internal val pipelineBoard: Map<String, Triple<String, Int, Int>> = mapOf(
    SingleCycle.PC_SRC_MUX to Triple("Mux", 3, 10),
    SingleCycle.PC to Triple("Pc", 10, 10),
    SingleCycle.FOUR to Triple("Constant", 10, 2),
    SingleCycle.PC_ADD4 to Triple("Adder", 17, 2),
    SingleCycle.INSTRUCTION_MEMORY to Triple("InstructionMemory", 18, 10),
    Pipelined.IF_ID to Triple("IfId", 31, 10),
    SingleCycle.CONTROL to Triple("MainControl", 39, 2),
    SingleCycle.REGISTERS to Triple("RegisterFileWriteFirst", 39, 20),
    SingleCycle.IMM_GEN to Triple("ImmGen", 39, 34),
    Pipelined.ID_EX to Triple("IdEx", 52, 6),
    SingleCycle.BRANCH_ADD to Triple("Adder", 64, 3),
    SingleCycle.ALU_SRC_MUX to Triple("Mux", 60, 19),
    SingleCycle.ALU to Triple("Alu", 67, 16),
    SingleCycle.ALU_CONTROL to Triple("AluControl", 67, 29),
    Pipelined.EX_MEM to Triple("ExMem", 78, 6),
    SingleCycle.BRANCH_AND to Triple("AndGate", 86, 4),
    SingleCycle.DATA_MEMORY to Triple("DataMemory", 86, 14),
    Pipelined.MEM_WB to Triple("MemWb", 99, 10),
    SingleCycle.MEM_TO_REG_MUX to Triple("Mux", 107, 12),
)

/** The same for the pipeline with forwarding and hazard logic (the forwarding layout). */
internal val forwardingBoard: Map<String, Triple<String, Int, Int>> = mapOf(
    SingleCycle.PC_SRC_MUX to Triple("Mux", 2, 16),
    SingleCycle.PC to Triple("PcStall", 9, 16),
    SingleCycle.FOUR to Triple("Constant", 9, 8),
    SingleCycle.PC_ADD4 to Triple("Adder", 16, 6),
    SingleCycle.INSTRUCTION_MEMORY to Triple("InstructionMemory", 17, 16),
    Pipelined.IF_ID to Triple("IfIdStall", 29, 16),
    Forwarding.HAZARD_UNIT to Triple("HazardUnit", 37, 2),
    SingleCycle.CONTROL to Triple("MainControl", 37, 17),
    SingleCycle.REGISTERS to Triple("RegisterFileWriteFirst", 37, 35),
    SingleCycle.IMM_GEN to Triple("ImmGen", 37, 49),
    Forwarding.PC_WRITE_OR to Triple("OrGate", 51, 2),
    Forwarding.FLUSH_OR to Triple("OrGate", 51, 9),
    Pipelined.ID_EX to Triple("IdExForwarding", 51, 17),
    SingleCycle.BRANCH_ADD to Triple("Adder", 64, 1),
    Forwarding.FORWARD_A_MUX to Triple("Mux4", 58, 6),
    Forwarding.FORWARD_B_MUX to Triple("Mux4", 58, 20),
    SingleCycle.ALU_SRC_MUX to Triple("Mux", 64, 21),
    SingleCycle.ALU to Triple("Alu", 70, 12),
    SingleCycle.ALU_CONTROL to Triple("AluControl", 70, 25),
    Forwarding.FORWARDING_UNIT to Triple("ForwardingUnit", 58, 34),
    Pipelined.EX_MEM to Triple("ExMemForwarding", 81, 12),
    SingleCycle.BRANCH_AND to Triple("AndGate", 89, 4),
    Forwarding.FORWARD_M_MUX to Triple("Mux", 89, 26),
    SingleCycle.DATA_MEMORY to Triple("DataMemory", 94, 16),
    Pipelined.MEM_WB to Triple("MemWbForwarding", 107, 16),
    SingleCycle.MEM_TO_REG_MUX to Triple("Mux", 114, 16),
)

private fun withoutParts(circuit: Circuit, ids: Set<String>) = Circuit(
    circuit.components - ids,
    circuit.wires.filter { it.from.component !in ids && it.to.component !in ids },
)

private fun edited(circuit: Circuit, removed: Collection<Wire>, added: Collection<Wire>) =
    Circuit(circuit.components, circuit.wires - removed.toSet() + added)

/** The finished board of Era 4, and the starting board of each of its wiring levels. */
internal object EraFour {
    val solution: Circuit get() = pipelinedDatapath()

    val destinationRemoved = listOf(
        wire("ifId.Instruction[11-7]", "idEx.Instruction[11-7] in"),
        wire("idEx.Instruction[11-7]", "exMem.Instruction[11-7] in"),
        wire("exMem.Instruction[11-7]", "memWb.Instruction[11-7] in"),
        wire("memWb.Instruction[11-7]", "registers.Write register"),
    )
    val destinationAdded = listOf(wire("ifId.Instruction[11-7]", "registers.Write register"))
    val destinationStart: Circuit get() = edited(solution, destinationRemoved, destinationAdded)

    /** For each control signal: the wires that carry it through the pipeline registers, and the wire that skips them. */
    class Skip(val removed: List<Wire>, val added: Wire)

    val controlSkips: Map<String, Skip> = mapOf(
        "RegWrite" to Skip(
            listOf(
                wire("control.RegWrite", "idEx.RegWrite in"),
                wire("idEx.RegWrite", "exMem.RegWrite in"),
                wire("exMem.RegWrite", "memWb.RegWrite in"),
                wire("memWb.RegWrite", "registers.RegWrite"),
            ),
            wire("control.RegWrite", "registers.RegWrite"),
        ),
        "MemtoReg" to Skip(
            listOf(
                wire("control.MemtoReg", "idEx.MemtoReg in"),
                wire("idEx.MemtoReg", "exMem.MemtoReg in"),
                wire("exMem.MemtoReg", "memWb.MemtoReg in"),
                wire("memWb.MemtoReg", "memToRegMux.Select"),
            ),
            wire("control.MemtoReg", "memToRegMux.Select"),
        ),
        "MemRead" to Skip(
            listOf(
                wire("control.MemRead", "idEx.MemRead in"),
                wire("idEx.MemRead", "exMem.MemRead in"),
                wire("exMem.MemRead", "dataMemory.MemRead"),
            ),
            wire("control.MemRead", "dataMemory.MemRead"),
        ),
        "MemWrite" to Skip(
            listOf(
                wire("control.MemWrite", "idEx.MemWrite in"),
                wire("idEx.MemWrite", "exMem.MemWrite in"),
                wire("exMem.MemWrite", "dataMemory.MemWrite"),
            ),
            wire("control.MemWrite", "dataMemory.MemWrite"),
        ),
        "Branch" to Skip(
            listOf(
                wire("control.Branch", "idEx.Branch in"),
                wire("idEx.Branch", "exMem.Branch in"),
                wire("exMem.Branch", "branchAnd.A"),
            ),
            wire("control.Branch", "branchAnd.A"),
        ),
    )

    fun controlStart(signals: Collection<String> = controlSkips.keys): Circuit =
        controlSkips.filterKeys { it in signals }.values
            .fold(solution) { board, skip -> edited(board, skip.removed, listOf(skip.added)) }
}

/** The finished board of Era 5 and 6 (the forwarding pipeline), and the starting board of each wiring level. */
internal object EraFive {
    val solution: Circuit get() = forwardingDatapath()

    val aluPlainWires = listOf(
        wire("idEx.Read data 1", "alu.A"),
        wire("idEx.Read data 2", "aluSrcMux.0"),
        wire("idEx.Read data 2", "exMem.Read data 2 in"),
    )

    val forwardToAluStart: Circuit
        get() {
            val board = withoutParts(solution, setOf(Forwarding.FORWARD_A_MUX, Forwarding.FORWARD_B_MUX))
            return Circuit(board.components, board.wires + aluPlainWires)
        }

    val hazardRemoved = listOf(
        wire("idEx.MemRead", "hazardUnit.ID/EX.MemRead"),
        wire("idEx.Instruction[11-7]", "hazardUnit.ID/EX.rd"),
        wire("ifId.Instruction[19-15]", "hazardUnit.IF/ID.rs1"),
        wire("ifId.Instruction[24-20]", "hazardUnit.IF/ID.rs2"),
        wire("control.MemWrite", "hazardUnit.MemWrite"),
        wire("hazardUnit.PCWrite", "pcWriteOr.A"),
        wire("hazardUnit.IF/IDWrite", "ifId.Write"),
        wire("hazardUnit.Stall", "flushOr.A"),
    )

    val loadUseStart: Circuit get() = edited(solution, hazardRemoved, emptyList())

    val storeDataPlainWire = wire("exMem.Read data 2", "dataMemory.Write data")

    val loadThenStoreStart: Circuit
        get() {
            val board = withoutParts(solution, setOf(Forwarding.FORWARD_M_MUX))
            return Circuit(board.components, board.wires + storeDataPlainWire)
        }

    val flushStartAdded = listOf(wire("hazardUnit.Stall", "idEx.Flush"), wire("hazardUnit.PCWrite", "pc.Write"))

    val flushStart: Circuit
        get() {
            val board = withoutParts(solution, setOf(Forwarding.FLUSH_OR, Forwarding.PC_WRITE_OR))
            val noFlush = board.wires.filter { it !in setOf(wire("branchAnd.Out", "ifId.Flush"), wire("branchAnd.Out", "exMem.Flush")) }
            return Circuit(board.components, noFlush + flushStartAdded)
        }
}

/** Writes each level's `preplaced` and `wires` to build/authoring so the level files can be assembled from them. */
class PipelineBoardsAuthoring {
    @Test
    fun `write the era four to six boards`() {
        val dir = File("build/authoring").apply { mkdirs() }
        val boards = mapOf(
            "4-1-destination-register" to (EraFour.destinationStart to pipelineBoard),
            "4-2-control-signals" to (EraFour.controlStart() to pipelineBoard),
            "4-3-insert-nops" to (EraFour.solution to pipelineBoard),
            "5-1-forward-to-alu" to (EraFive.forwardToAluStart to forwardingBoard),
            "5-2-load-use-stall" to (EraFive.loadUseStart to forwardingBoard),
            "5-3-load-then-store" to (EraFive.loadThenStoreStart to forwardingBoard),
            "5-4-reorder-code" to (EraFive.solution to forwardingBoard),
            "6-1-flush" to (EraFive.flushStart to forwardingBoard),
        )
        for ((id, entry) in boards) {
            val (circuit, board) = entry
            dir.resolve("$id.json").writeText(levelJson.encodeToString(JsonObject.serializer(), preplacedJson(circuit, board)))
        }
    }
}
