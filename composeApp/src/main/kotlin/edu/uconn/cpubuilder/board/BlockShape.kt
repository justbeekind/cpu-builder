package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.core.components.ForwardingUnit
import edu.uconn.cpubuilder.core.components.HazardUnit
import edu.uconn.cpubuilder.core.components.PipelineRegister

data class Cell(val x: Int, val y: Int)

enum class Outline { RECT, PILL, OVAL, TRAPEZOID, GATE }

enum class Side { LEFT, RIGHT, TOP, BOTTOM }

/**
 * [dx],[dy] are cells from the block's top-left corner; the port sits on the bounding box edge named by [side].
 * [labelInside] puts the port's name inside the block; otherwise only TOP and BOTTOM ports are named, outside.
 */
data class PortAnchor(val port: String, val dx: Int, val dy: Int, val side: Side, val labelInside: Boolean = false)

data class BlockShape(
    val width: Int,
    val height: Int,
    val outline: Outline,
    val name: String,
    val label: String,
    val anchors: List<PortAnchor>,
    /** Draws [label] above the block and names no port on the board; the hover tooltip does that. */
    val labelAbove: Boolean = false,
    /** One plain sentence on what the block does, in the lectures' terms; empty for a block with no entry. */
    val description: String = "",
) {
    fun anchor(port: String): PortAnchor = anchors.first { it.port == port }
}

private fun left(port: String, dy: Int, inside: Boolean = false) = PortAnchor(port, 0, dy, Side.LEFT, inside)

private fun right(port: String, dx: Int, dy: Int, inside: Boolean = false) = PortAnchor(port, dx, dy, Side.RIGHT, inside)

private fun rights(width: Int, vararg ports: String, startDy: Int = 1, inside: Boolean = false) =
    ports.mapIndexed { i, port -> right(port, width, startDy + 2 * i, inside) }

/** What each component type does, by [edu.uconn.cpubuilder.core.circuit.Component.type]. */
private val descriptions = mapOf(
    "Pc" to "Holds the address of the current instruction; takes its input on each clock edge.",
    "Adder" to "Adds its two inputs.",
    "Mux" to "Passes input 1 when Select is 1, otherwise input 0.",
    "Mux4" to "Passes the input numbered by Select, 0 to 3.",
    "AndGate" to "Outputs 1 when both inputs are 1.",
    "OrGate" to "Outputs 1 when either input is 1.",
    "XorGate" to "Outputs 1 when its two inputs differ.",
    "RegisterFile" to "Reads two registers; on the clock edge writes Write data to Write register when RegWrite is 1.",
    "Alu" to "Combines A and B as ALU operation selects; Zero is 1 when the result is 0.",
    "AluControl" to "Turns ALUOp and Instruction[30,14-12] into the ALU operation.",
    "MainControl" to "Sets the control signals from the opcode, Instruction[6-0].",
    "MainControlExtended" to "Sets the control signals from the opcode, Instruction[6-0].",
    "ImmGen" to "Builds the 32-bit immediate from the instruction.",
    "InstructionMemory" to "Outputs the instruction at Read address, whole and split into its fields.",
    "InstructionMemoryExtended" to "Outputs the instruction at Read address, whole and split into its fields.",
    "DataMemory" to "Reads the word at Address when MemRead is 1; on the clock edge writes Write data there when MemWrite is 1.",
    "ForwardingUnit" to "Compares register numbers across stages and sets ForwardA, ForwardB and ForwardM to forward a result.",
    "HazardUnit" to "Detects a load-use hazard: sets Stall to 1 and PCWrite and IF/IDWrite to 0.",
)

private const val PIPELINE_REGISTER_DESCRIPTION = "Stores its inputs on each clock edge and passes them to the next stage."

private val table: Map<String, BlockShape> = mapOf(
    "Pc" to BlockShape(
        3, 6, Outline.RECT, "PC", "PC",
        listOf(left("In", 3), right("Out", 3, 3), PortAnchor("Write", 1, 0, Side.TOP)),
    ),
    "Adder" to BlockShape(
        4, 6, Outline.TRAPEZOID, "Add", "Add",
        listOf(left("A", 1), left("B", 5), right("Sum", 4, 3)),
    ),
    "Constant" to BlockShape(2, 2, Outline.RECT, "Constant", "", listOf(right("Out", 2, 1))),
    "Mux" to BlockShape(
        2, 6, Outline.PILL, "Mux", "Mux",
        listOf(left("0", 1, inside = true), left("1", 5, inside = true), right("Out", 2, 3), PortAnchor("Select", 1, 0, Side.TOP)),
    ),
    "AndGate" to BlockShape(
        4, 4, Outline.GATE, "AND", "AND",
        listOf(left("A", 1), left("B", 3), right("Out", 4, 2)),
    ),
    "Mux4" to BlockShape(
        2, 10, Outline.PILL, "Mux (4 inputs)", "Mux",
        listOf(
            left("0", 1, inside = true),
            left("1", 3, inside = true),
            left("2", 5, inside = true),
            left("3", 7, inside = true),
            right("Out", 2, 5),
            PortAnchor("Select", 1, 0, Side.TOP),
        ),
    ),
    "OrGate" to BlockShape(
        4, 4, Outline.GATE, "OR", "OR",
        listOf(left("A", 1), left("B", 3), right("Out", 4, 2)),
    ),
    "XorGate" to BlockShape(
        4, 4, Outline.GATE, "XOR", "XOR",
        listOf(left("A", 1), left("B", 3), right("Out", 4, 2)),
    ),
    "RegisterFile" to BlockShape(
        8, 10, Outline.RECT, "Registers", "Registers",
        listOf(
            left("Read register 1", 1, inside = true),
            left("Read register 2", 3, inside = true),
            left("Write register", 5, inside = true),
            left("Write data", 7, inside = true),
            right("Read data 1", 8, 2, inside = true),
            right("Read data 2", 8, 6, inside = true),
            PortAnchor("RegWrite", 4, 0, Side.TOP),
        ),
    ),
    "Alu" to BlockShape(
        6, 9, Outline.TRAPEZOID, "ALU", "ALU",
        listOf(
            left("A", 2, inside = true),
            left("B", 7, inside = true),
            right("Zero", 6, 3, inside = true),
            right("ALU result", 6, 5, inside = true),
            PortAnchor("ALU operation", 3, 9, Side.BOTTOM),
        ),
    ),
    "AluControl" to BlockShape(
        8, 4, Outline.OVAL, "ALU control", "ALU control",
        listOf(left("ALUOp", 1), left("Instruction[30,14-12]", 3), right("ALU operation", 8, 2)),
    ),
    "MainControl" to BlockShape(
        9, 14, Outline.OVAL, "Control", "Control",
        listOf(left("Instruction[6-0]", 7)) +
            rights(9, "Branch", "MemRead", "MemtoReg", "ALUOp", "MemWrite", "ALUSrc", "RegWrite", inside = true),
    ),
    "MainControlExtended" to BlockShape(
        8, 18, Outline.OVAL, "Control (extended)", "Control",
        listOf(left("Instruction[6-0]", 9)) + rights(
            8, "Branch", "MemRead", "MemtoReg", "ALUOp", "MemWrite", "ALUSrc", "RegWrite", "Jump", "Jalr",
            inside = true,
        ),
    ),
    "ImmGen" to BlockShape(
        6, 4, Outline.OVAL, "Imm Gen", "Imm Gen",
        listOf(left("Instruction[31-0]", 2), right("Imm", 6, 2)),
    ),
    "InstructionMemory" to BlockShape(
        8, 14, Outline.RECT, "Instruction memory", "Instruction memory",
        listOf(left("Read address", 2, inside = true)) + rights(
            8,
            "Instruction[6-0]",
            "Instruction[19-15]",
            "Instruction[24-20]",
            "Instruction[11-7]",
            "Instruction[31-0]",
            "Instruction[30,14-12]",
            inside = true,
        ),
    ),
    "InstructionMemoryExtended" to BlockShape(
        8, 16, Outline.RECT, "Instruction memory (extended)", "Instruction memory",
        listOf(left("Read address", 2, inside = true)) + rights(
            8,
            "Instruction[6-0]",
            "Instruction[19-15]",
            "Instruction[24-20]",
            "Instruction[11-7]",
            "Instruction[31-0]",
            "Instruction[30,14-12]",
            "Instruction[12]",
            inside = true,
        ),
    ),
    "DataMemory" to BlockShape(
        8, 10, Outline.RECT, "Data memory", "Data memory",
        listOf(
            left("Address", 2, inside = true),
            left("Write data", 7, inside = true),
            right("Read data", 8, 3, inside = true),
            PortAnchor("MemWrite", 4, 0, Side.TOP),
            PortAnchor("MemRead", 4, 10, Side.BOTTOM),
        ),
    ),
    "ForwardingUnit" to BlockShape(
        12, 19, Outline.RECT, "Forwarding unit", "Forwarding unit",
        ForwardingUnit().inputs.mapIndexed { i, port -> left(port.name, 1 + 2 * i, inside = true) } +
            listOf(
                right("ForwardA", 12, 5, inside = true),
                right("ForwardB", 12, 9, inside = true),
                right("ForwardM", 12, 13, inside = true),
            ),
    ),
    "HazardUnit" to BlockShape(
        10, 11, Outline.RECT, "Hazard unit", "Hazard unit",
        HazardUnit().inputs.mapIndexed { i, port -> left(port.name, 1 + 2 * i, inside = true) } +
            listOf(
                right("PCWrite", 10, 3, inside = true),
                right("IF/IDWrite", 10, 5, inside = true),
                right("Stall", 10, 7, inside = true),
            ),
    ),
)

/** A tall thin bar like the lecture's: each field enters on the left and leaves on the right, one cell apart. */
private fun pipelineShape(register: PipelineRegister): BlockShape {
    val fields = register.fields.mapIndexed { i, field ->
        listOf(left(PipelineRegister.inputName(field.name), i + 1), right(field.name, 3, i + 1))
    }.flatten()
    val controls = listOfNotNull(
        PortAnchor(PipelineRegister.WRITE, 1, 0, Side.TOP).takeIf { register.hasWrite },
        PortAnchor(PipelineRegister.FLUSH, 2, 0, Side.TOP).takeIf { register.hasFlush },
    )
    return BlockShape(
        3, register.fields.size + 1, Outline.RECT, register.stage.label, register.stage.label,
        fields + controls, labelAbove = true, description = PIPELINE_REGISTER_DESCRIPTION,
    )
}

object Shapes {
    fun of(component: Component<*>): BlockShape {
        if (component is Constant) {
            return table.getValue("Constant").copy(
                name = "Constant ${component.value}", label = component.value.toString(), description = "Outputs the fixed value ${component.value}.",
            )
        }
        if (component is PipelineRegister) return pipelineShape(component)
        val shape = table[component.type] ?: return fallback(component)
        val ports = (component.inputs + component.outputs).map { it.name }.toSet()
        return shape.copy(anchors = shape.anchors.filter { it.port in ports }, description = descriptions[component.type].orEmpty())
    }

    private fun fallback(component: Component<*>): BlockShape {
        val inputs = component.inputs.mapIndexed { i, port -> left(port.name, 1 + 2 * i, inside = true) }
        val outputs = component.outputs.mapIndexed { i, port -> right(port.name, 8, 1 + 2 * i, inside = true) }
        val rows = maxOf(component.inputs.size, component.outputs.size, 1)
        return BlockShape(8, 2 * rows, Outline.RECT, component.type, component.type, inputs + outputs)
    }
}
