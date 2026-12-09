package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.components.Extended
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.extendedDatapath
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

/** Where each part of the extended datapath sits on the board (the same cells as `ExtendedLayout.kt`) and its Catalog name. */
internal val extendedBoard: Map<String, Triple<String, Int, Int>> = mapOf(
    SingleCycle.PC to Triple("Pc", 3, 15),
    SingleCycle.FOUR to Triple("Constant", 3, 7),
    SingleCycle.PC_ADD4 to Triple("Adder", 9, 3),
    SingleCycle.INSTRUCTION_MEMORY to Triple("InstructionMemoryExtended", 12, 16),
    SingleCycle.CONTROL to Triple("MainControlExtended", 25, 1),
    SingleCycle.REGISTERS to Triple("RegisterFile", 25, 21),
    SingleCycle.IMM_GEN to Triple("ImmGen", 26, 33),
    SingleCycle.ALU_SRC_MUX to Triple("Mux", 37, 25),
    SingleCycle.ALU_CONTROL to Triple("AluControlExtended", 41, 33),
    SingleCycle.ALU to Triple("Alu", 44, 21),
    SingleCycle.BRANCH_ADD to Triple("Adder", 42, 3),
    SingleCycle.BRANCH_AND to Triple("AndGate", 58, 12),
    SingleCycle.PC_SRC_MUX to Triple("Mux", 66, 3),
    SingleCycle.DATA_MEMORY to Triple("DataMemory", 56, 21),
    SingleCycle.MEM_TO_REG_MUX to Triple("Mux4", 68, 21),
    Extended.TARGET_MUX to Triple("Mux", 48, 3),
    Extended.BRANCH_XOR to Triple("XorGate", 52, 15),
    Extended.JUMP_OR to Triple("OrGate", 64, 11),
)

/**
 * Prints the `preplaced` and `wires` members of a level file for [circuit], every part locked, so a level that
 * starts from a finished datapath can paste them instead of writing them by hand.
 */
internal fun preplacedJson(circuit: Circuit, board: Map<String, Triple<String, Int, Int>> = extendedBoard): JsonObject {
    val parts = circuit.components.keys.map { id ->
        val (part, x, y) = board.getValue(id)
        PlacedPart(id, part, x, y, locked = true)
    }
    val wires = circuit.wires.map { WireSpec(it.from.toString(), it.to.toString()) }
    return JsonObject(
        mapOf(
            "preplaced" to levelJson.encodeToJsonElement(ListSerializer(PlacedPart.serializer()), parts),
            "wires" to levelJson.encodeToJsonElement(ListSerializer(WireSpec.serializer()), wires),
        ),
    )
}

internal fun extendedPreplacedJson(): JsonObject = preplacedJson(extendedDatapath())

/** Where each part of the lecture datapath sits on the board (the same cells as `LectureLayout.kt`) and its Catalog name. */
internal val lectureBoard: Map<String, Triple<String, Int, Int>> = mapOf(
    SingleCycle.PC to Triple("Pc", 3, 15),
    SingleCycle.FOUR to Triple("Constant", 3, 7),
    SingleCycle.PC_ADD4 to Triple("Adder", 9, 3),
    SingleCycle.INSTRUCTION_MEMORY to Triple("InstructionMemory", 12, 16),
    SingleCycle.CONTROL to Triple("MainControl", 25, 2),
    SingleCycle.REGISTERS to Triple("RegisterFile", 25, 19),
    SingleCycle.IMM_GEN to Triple("ImmGen", 26, 32),
    SingleCycle.ALU_SRC_MUX to Triple("Mux", 37, 25),
    SingleCycle.ALU_CONTROL to Triple("AluControl", 41, 33),
    SingleCycle.ALU to Triple("Alu", 44, 21),
    SingleCycle.BRANCH_ADD to Triple("Adder", 42, 3),
    SingleCycle.BRANCH_AND to Triple("AndGate", 52, 5),
    SingleCycle.PC_SRC_MUX to Triple("Mux", 62, 3),
    SingleCycle.DATA_MEMORY to Triple("DataMemory", 56, 21),
    SingleCycle.MEM_TO_REG_MUX to Triple("Mux", 67, 22),
)
