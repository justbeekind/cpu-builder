package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.components.Constant

data class Cell(val x: Int, val y: Int)

enum class Outline { RECT, PILL, OVAL, TRAPEZOID, GATE }

enum class Side { LEFT, RIGHT, TOP, BOTTOM }

/** [dx],[dy] are cells from the block's top-left corner; the port sits on the bounding box edge named by [side]. */
data class PortAnchor(val port: String, val dx: Int, val dy: Int, val side: Side)

data class BlockShape(
    val width: Int,
    val height: Int,
    val outline: Outline,
    val label: String,
    val anchors: List<PortAnchor>,
) {
    fun anchor(port: String): PortAnchor = anchors.first { it.port == port }
}

private fun left(port: String, dy: Int) = PortAnchor(port, 0, dy, Side.LEFT)

private fun right(port: String, dx: Int, dy: Int) = PortAnchor(port, dx, dy, Side.RIGHT)

private fun rights(width: Int, vararg ports: String, startDy: Int = 1) =
    ports.mapIndexed { i, port -> right(port, width, startDy + 2 * i) }

private val table: Map<String, BlockShape> = mapOf(
    "Pc" to BlockShape(3, 6, Outline.RECT, "PC", listOf(left("In", 3), right("Out", 3, 3))),
    "Adder" to BlockShape(
        4, 6, Outline.TRAPEZOID, "Add",
        listOf(left("A", 1), left("B", 5), right("Sum", 4, 3)),
    ),
    "Constant" to BlockShape(2, 2, Outline.RECT, "", listOf(right("Out", 2, 1))),
    "Mux" to BlockShape(
        2, 6, Outline.PILL, "Mux",
        listOf(left("0", 1), left("1", 5), right("Out", 2, 3), PortAnchor("Select", 1, 0, Side.TOP)),
    ),
    "AndGate" to BlockShape(
        4, 4, Outline.GATE, "",
        listOf(left("A", 1), left("B", 3), right("Out", 4, 2)),
    ),
    "RegisterFile" to BlockShape(
        8, 10, Outline.RECT, "Registers",
        listOf(
            left("Read register 1", 1),
            left("Read register 2", 3),
            left("Write register", 5),
            left("Write data", 7),
            right("Read data 1", 8, 2),
            right("Read data 2", 8, 6),
            PortAnchor("RegWrite", 4, 0, Side.TOP),
        ),
    ),
    "Alu" to BlockShape(
        6, 9, Outline.TRAPEZOID, "ALU",
        listOf(
            left("A", 2),
            left("B", 7),
            right("Zero", 6, 3),
            right("ALU result", 6, 5),
            PortAnchor("ALU operation", 3, 9, Side.BOTTOM),
        ),
    ),
    "AluControl" to BlockShape(
        5, 4, Outline.OVAL, "ALU control",
        listOf(left("ALUOp", 1), left("Instruction[30,14-12]", 3), right("ALU operation", 5, 2)),
    ),
    "MainControl" to BlockShape(
        5, 14, Outline.OVAL, "Control",
        listOf(left("Instruction[6-0]", 7)) +
            rights(5, "Branch", "MemRead", "MemtoReg", "ALUOp", "MemWrite", "ALUSrc", "RegWrite"),
    ),
    "ImmGen" to BlockShape(4, 4, Outline.OVAL, "Imm Gen", listOf(left("Instruction[31-0]", 2), right("Imm", 4, 2))),
    "InstructionMemory" to BlockShape(
        8, 12, Outline.RECT, "Instruction memory",
        listOf(left("Read address", 1)) + rights(
            8,
            "Instruction[6-0]",
            "Instruction[19-15]",
            "Instruction[24-20]",
            "Instruction[11-7]",
            "Instruction[31-0]",
            "Instruction[30,14-12]",
        ),
    ),
    "DataMemory" to BlockShape(
        8, 10, Outline.RECT, "Data memory",
        listOf(
            left("Address", 2),
            left("Write data", 7),
            right("Read data", 8, 3),
            PortAnchor("MemWrite", 4, 0, Side.TOP),
            PortAnchor("MemRead", 4, 10, Side.BOTTOM),
        ),
    ),
)

object Shapes {
    fun of(component: Component<*>): BlockShape {
        if (component is Constant) return table.getValue("Constant").copy(label = component.value.toString())
        return table[component.type] ?: fallback(component)
    }

    private fun fallback(component: Component<*>): BlockShape {
        val inputs = component.inputs.mapIndexed { i, port -> left(port.name, 1 + 2 * i) }
        val outputs = component.outputs.mapIndexed { i, port -> right(port.name, 8, 1 + 2 * i) }
        val rows = maxOf(component.inputs.size, component.outputs.size, 1)
        return BlockShape(8, 2 * rows, Outline.RECT, component.type, inputs + outputs)
    }
}
