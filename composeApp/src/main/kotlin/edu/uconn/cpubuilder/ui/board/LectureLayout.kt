package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.state.BoardEvent

private data class LecturePart(val key: String, val type: String, val origin: Cell)

private val lectureParts = listOf(
    LecturePart(SingleCycle.PC, "Pc", Cell(3, 15)),
    LecturePart(SingleCycle.FOUR, "Constant", Cell(3, 7)),
    LecturePart(SingleCycle.PC_ADD4, "Adder", Cell(9, 3)),
    LecturePart(SingleCycle.INSTRUCTION_MEMORY, "InstructionMemory", Cell(12, 16)),
    LecturePart(SingleCycle.CONTROL, "MainControl", Cell(25, 2)),
    LecturePart(SingleCycle.REGISTERS, "RegisterFile", Cell(25, 19)),
    LecturePart(SingleCycle.IMM_GEN, "ImmGen", Cell(26, 32)),
    LecturePart(SingleCycle.ALU_SRC_MUX, "Mux", Cell(37, 25)),
    LecturePart(SingleCycle.ALU_CONTROL, "AluControl", Cell(41, 33)),
    LecturePart(SingleCycle.ALU, "Alu", Cell(44, 21)),
    LecturePart(SingleCycle.BRANCH_ADD, "Adder", Cell(42, 3)),
    LecturePart(SingleCycle.BRANCH_AND, "AndGate", Cell(52, 5)),
    LecturePart(SingleCycle.PC_SRC_MUX, "Mux", Cell(62, 3)),
    LecturePart(SingleCycle.DATA_MEMORY, "DataMemory", Cell(56, 21)),
    LecturePart(SingleCycle.MEM_TO_REG_MUX, "Mux", Cell(67, 22)),
)

/** Events that build the single-cycle datapath from the lectures on an empty board. */
fun lectureDatapathEvents(): List<BoardEvent> {
    val counts = HashMap<String, Int>()
    val ids = lectureParts.associate { part ->
        val number = counts.merge(part.type, 1, Int::plus)!!
        part.key to "${part.type.replaceFirstChar { it.lowercase() }}$number"
    }
    fun resolve(ref: PortRef) = ref.copy(component = ids.getValue(ref.component))

    val places = lectureParts.map { BoardEvent.PlaceComponent(it.type, it.origin) }
    val connects = singleCycleDatapath().wires.map { wire: Wire ->
        BoardEvent.ConnectPorts(resolve(wire.from), resolve(wire.to))
    }
    return places + connects + BoardEvent.Select(null)
}
