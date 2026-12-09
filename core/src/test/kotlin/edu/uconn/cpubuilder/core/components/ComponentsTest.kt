package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind.CONTROL
import edu.uconn.cpubuilder.core.circuit.SignalKind.DATA
import kotlin.test.Test
import kotlin.test.assertEquals

class PortsTest {
    private fun check(component: Component<*>, inputs: List<Port>, outputs: List<Port>) {
        assertEquals(inputs, component.inputs, component.type)
        assertEquals(outputs, component.outputs, component.type)
    }

    private fun c(name: String, width: Int) = Port(name, width, CONTROL)

    @Test
    fun portsMatchTheLectureDiagram() {
        check(Pc(), listOf(Port("In", 32)), listOf(Port("Out", 32)))
        check(Adder(), listOf(Port("A", 32), Port("B", 32)), listOf(Port("Sum", 32)))
        check(Constant(4), emptyList(), listOf(Port("Out", 32)))
        check(Constant(1, 5), emptyList(), listOf(Port("Out", 5)))
        check(Mux(), listOf(Port("0", 32), Port("1", 32), c("Select", 1)), listOf(Port("Out", 32)))
        check(Mux(5), listOf(Port("0", 5), Port("1", 5), c("Select", 1)), listOf(Port("Out", 5)))
        check(AndGate(), listOf(c("A", 1), c("B", 1)), listOf(c("Out", 1)))
        check(
            RegisterFile(),
            listOf(
                Port("Read register 1", 5), Port("Read register 2", 5), Port("Write register", 5),
                Port("Write data", 32), c("RegWrite", 1),
            ),
            listOf(Port("Read data 1", 32), Port("Read data 2", 32)),
        )
        check(
            Alu(),
            listOf(Port("A", 32), Port("B", 32), c("ALU operation", 4)),
            listOf(Port("ALU result", 32), c("Zero", 1)),
        )
        check(
            AluControl(),
            listOf(c("ALUOp", 2), Port("Instruction[30,14-12]", 4)),
            listOf(c("ALU operation", 4)),
        )
        check(
            MainControl(),
            listOf(Port("Instruction[6-0]", 7)),
            listOf(
                c("Branch", 1), c("MemRead", 1), c("MemtoReg", 1), c("MemWrite", 1),
                c("ALUSrc", 1), c("RegWrite", 1), c("ALUOp", 2),
            ),
        )
        check(ImmGen(), listOf(Port("Instruction[31-0]", 32)), listOf(Port("Imm", 32)))
        check(
            InstructionMemory(),
            listOf(Port("Read address", 32)),
            listOf(
                Port("Instruction[31-0]", 32), Port("Instruction[6-0]", 7), Port("Instruction[19-15]", 5),
                Port("Instruction[24-20]", 5), Port("Instruction[11-7]", 5), Port("Instruction[30,14-12]", 4),
            ),
        )
        check(
            DataMemory(),
            listOf(Port("Address", 32), Port("Write data", 32), c("MemRead", 1), c("MemWrite", 1)),
            listOf(Port("Read data", 32)),
        )
    }

    @Test
    fun typesAreClassNames() {
        assertEquals(
            listOf("Pc", "Adder", "Constant", "Mux", "AndGate", "RegisterFile", "Alu", "AluControl",
                "MainControl", "ImmGen", "InstructionMemory", "DataMemory"),
            listOf(Pc(), Adder(), Constant(0), Mux(), AndGate(), RegisterFile(), Alu(), AluControl(),
                MainControl(), ImmGen(), InstructionMemory(), DataMemory()).map { it.type },
        )
        assertEquals(DATA, Pc().inputs[0].kind)
    }
}
