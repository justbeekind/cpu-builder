package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals
import edu.uconn.cpubuilder.board.variantLabel
import edu.uconn.cpubuilder.core.components.Adder
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.Mux
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.core.components.ForwardingUnit
import edu.uconn.cpubuilder.core.components.HazardUnit
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.PipelineRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeBlock : Combinational() {
    override val type = "Fake"
    override val inputs = listOf(Port("a", 8), Port("b", 8), Port("c", 8))
    override val outputs = listOf(Port("x", 8))
    override fun evaluate(output: String, inputs: Signals): Int? = null
}

class ShapesTest {
    @Test
    fun everyPartAnchorsExactlyItsPorts() {
        for (part in Catalog.parts) {
            val component = part.create()
            val shape = Shapes.of(component)
            val ports = (component.inputs + component.outputs).map { it.name }
            assertEquals(ports.sorted(), shape.anchors.map { it.port }.sorted(), part.name)
        }
    }

    @Test
    fun anchorsLieOnTheirEdgeAndNeverShareAPoint() {
        for (part in Catalog.parts) {
            val shape = Shapes.of(part.create())
            for (a in shape.anchors) {
                when (a.side) {
                    Side.LEFT -> assertEquals(0, a.dx, "${part.name} ${a.port}")
                    Side.RIGHT -> assertEquals(shape.width, a.dx, "${part.name} ${a.port}")
                    Side.TOP -> assertEquals(0, a.dy, "${part.name} ${a.port}")
                    Side.BOTTOM -> assertEquals(shape.height, a.dy, "${part.name} ${a.port}")
                }
                assertTrue(a.dx in 0..shape.width && a.dy in 0..shape.height)
            }
            assertEquals(shape.anchors.size, shape.anchors.map { it.dx to it.dy }.toSet().size, part.name)
        }
    }

    @Test
    fun tableSizes() {
        fun size(type: String) = Shapes.of(Catalog.create(type)!!).let { it.width to it.height }
        assertEquals(8 to 10, size("RegisterFile"))
        assertEquals(6 to 9, size("Alu"))
        assertEquals(2 to 6, size("Mux"))
        assertEquals(6 to 4, size("ImmGen"))
        assertEquals(8 to 4, size("AluControl"))
        assertEquals(8 to 4, size("AluControlExtended"))
        assertEquals(9 to 14, size("MainControl"))
        assertEquals(8 to 18, size("MainControlExtended"))
        assertEquals(8 to 14, size("InstructionMemory"))
        assertEquals(8 to 16, size("InstructionMemoryExtended"))
    }

    @Test
    fun constantLabelIsItsValue() {
        assertEquals("4", Shapes.of(Constant(4)).label)
        assertEquals("12", Shapes.of(Constant(12)).label)
    }

    @Test
    fun fallbackAnchorsEveryPort() {
        val shape = Shapes.of(FakeBlock())
        assertEquals(Outline.RECT, shape.outline)
        assertEquals(8, shape.width)
        assertEquals(6, shape.height)
        assertEquals("Fake", shape.label)
        assertEquals("Fake", shape.name)
        assertEquals(PortAnchor("a", 0, 1, Side.LEFT, labelInside = true), shape.anchor("a"))
        assertEquals(PortAnchor("c", 0, 5, Side.LEFT, labelInside = true), shape.anchor("c"))
        assertEquals(PortAnchor("x", 8, 1, Side.RIGHT, labelInside = true), shape.anchor("x"))
    }

    @Test
    fun everyPartHasANameAndTheKnownOnesMatch() {
        val names = Catalog.parts.associate { it.name to Shapes.of(it.create()).name }
        assertTrue(names.values.all { it.isNotEmpty() })
        assertEquals(
            mapOf(
                "Pc" to "PC", "Adder" to "Add", "Constant" to "Constant 4", "Mux" to "Mux",
                "Mux4" to "Mux (4 inputs)", "AndGate" to "AND", "OrGate" to "OR", "XorGate" to "XOR",
                "RegisterFile" to "Registers", "Alu" to "ALU", "AluControl" to "ALU control",
                "AluControlExtended" to "ALU control", "MainControl" to "Control",
                "MainControlExtended" to "Control (extended)", "ImmGen" to "Imm Gen",
                "InstructionMemory" to "Instruction memory",
                "InstructionMemoryExtended" to "Instruction memory (extended)", "DataMemory" to "Data memory",
                "IfId" to "IF/ID", "IdEx" to "ID/EX", "ExMem" to "EX/MEM", "MemWb" to "MEM/WB",
                "IfIdStall" to "IF/ID", "IdExForwarding" to "ID/EX", "ExMemForwarding" to "EX/MEM",
                "MemWbForwarding" to "MEM/WB", "PcStall" to "PC", "RegisterFileWriteFirst" to "Registers",
                "ForwardingUnit" to "Forwarding unit", "HazardUnit" to "Hazard unit",
            ),
            names,
        )
        assertEquals("Constant 12", Shapes.of(Constant(12)).name)
        assertEquals("AND", Shapes.of(Catalog.create("AndGate")!!).label)
    }

    @Test
    fun partsListNamesAreDistinct() {
        val shown = Catalog.parts.map { it.displayName ?: Shapes.of(it.create()).name }
        assertEquals(Catalog.parts.size, shown.toSet().size)
    }

    @Test
    fun extendedShapes() {
        fun shape(name: String) = Shapes.of(Catalog.create(name)!!)
        assertEquals(Triple(4, 4, Outline.GATE), shape("OrGate").let { Triple(it.width, it.height, it.outline) })
        assertEquals("XOR", shape("XorGate").label)
        val mux = shape("Mux4")
        assertEquals(Triple(2, 10, Outline.PILL), Triple(mux.width, mux.height, mux.outline))
        assertEquals(PortAnchor("2", 0, 5, Side.LEFT, labelInside = true), mux.anchor("2"))
        assertEquals(PortAnchor("Out", 2, 5, Side.RIGHT), mux.anchor("Out"))
        assertEquals(PortAnchor("Select", 1, 0, Side.TOP), mux.anchor("Select"))
        val control = shape("MainControlExtended")
        assertEquals(8 to 18, control.width to control.height)
        assertEquals(PortAnchor("Jalr", 8, 17, Side.RIGHT, labelInside = true), control.anchor("Jalr"))
        assertEquals(PortAnchor("ALUOp", 8, 7, Side.RIGHT, labelInside = true), control.anchor("ALUOp"))
        val memory = shape("InstructionMemoryExtended")
        assertEquals(8 to 16, memory.width to memory.height)
        assertEquals(PortAnchor("Instruction[12]", 8, 13, Side.RIGHT, labelInside = true), memory.anchor("Instruction[12]"))
    }

    @Test
    fun portLabelsInsideFollowTheDrawingRule() {
        fun inside(type: String) = Shapes.of(Catalog.create(type)!!).anchors.filter { it.labelInside }.map { it.port }.toSet()
        assertEquals(emptySet(), inside("Pc"))
        assertEquals(emptySet(), inside("Constant"))
        assertEquals(emptySet(), inside("Adder"))
        assertEquals(setOf("0", "1"), inside("Mux"))
        assertEquals(setOf("A", "B", "Zero", "ALU result"), inside("Alu"))
        assertEquals(
            setOf("Branch", "MemRead", "MemtoReg", "ALUOp", "MemWrite", "ALUSrc", "RegWrite"),
            inside("MainControl"),
        )
        assertEquals(
            setOf("Read register 1", "Read register 2", "Write register", "Write data", "Read data 1", "Read data 2"),
            inside("RegisterFile"),
        )
        assertEquals(setOf("Address", "Write data", "Read data"), inside("DataMemory"))
    }

    @Test
    fun pipelineRegistersAreThinBarsGeneratedFromTheirPorts() {
        val register = PipelineRegister.ifId(hasWrite = true, hasFlush = true)
        val shape = Shapes.of(register)
        assertEquals(Triple(3, 8, Outline.RECT), Triple(shape.width, shape.height, shape.outline))
        assertEquals("IF/ID", shape.name)
        assertEquals("IF/ID", shape.label)
        assertTrue(shape.labelAbove)
        assertEquals(PortAnchor("PC in", 0, 1, Side.LEFT), shape.anchor("PC in"))
        assertEquals(PortAnchor("PC", 3, 1, Side.RIGHT), shape.anchor("PC"))
        assertEquals(PortAnchor("Instruction[30,14-12] in", 0, 7, Side.LEFT), shape.anchor("Instruction[30,14-12] in"))
        assertEquals(PortAnchor("Write", 1, 0, Side.TOP), shape.anchor("Write"))
        assertEquals(PortAnchor("Flush", 2, 0, Side.TOP), shape.anchor("Flush"))
        assertTrue(shape.anchors.none { it.labelInside })
    }

    @Test
    fun pipelineBarHeightFollowsTheFieldList() {
        fun height(register: PipelineRegister) = Shapes.of(register).height
        assertEquals(14, height(PipelineRegister.idEx()))
        assertEquals(16, height(PipelineRegister.idEx(forwarding = true)))
        assertEquals(11, height(PipelineRegister.exMem()))
        assertEquals(12, height(PipelineRegister.exMem(forwarding = true)))
        assertEquals(6, height(PipelineRegister.memWb()))
        assertEquals(7, height(PipelineRegister.memWb(forwarding = true)))
        assertEquals(listOf("MEM/WB"), listOf(Shapes.of(PipelineRegister.memWb()).label))
    }

    @Test
    fun theWriteInputIsDroppedFromThePcWhenTheComponentHasNone() {
        assertEquals(setOf("In", "Out"), Shapes.of(Pc()).anchors.map { it.port }.toSet())
        assertEquals(PortAnchor("Write", 1, 0, Side.TOP), Shapes.of(Pc(hasWrite = true)).anchor("Write"))
        assertEquals(Shapes.of(Pc()).width to Shapes.of(Pc()).height, Shapes.of(Pc(hasWrite = true)).width to Shapes.of(Pc(hasWrite = true)).height)
    }

    @Test
    fun forwardingAndHazardUnitShapes() {
        val forwarding = Shapes.of(ForwardingUnit())
        assertEquals(12 to 19, forwarding.width to forwarding.height)
        assertEquals("Forwarding unit", forwarding.label)
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15, 17), ForwardingUnit().inputs.map { forwarding.anchor(it.name).dy })
        assertEquals(PortAnchor("ForwardA", 12, 5, Side.RIGHT, labelInside = true), forwarding.anchor("ForwardA"))
        assertEquals(PortAnchor("ForwardM", 12, 13, Side.RIGHT, labelInside = true), forwarding.anchor("ForwardM"))
        val hazard = Shapes.of(HazardUnit())
        assertEquals(10 to 11, hazard.width to hazard.height)
        assertEquals("Hazard unit", hazard.name)
        assertEquals(listOf(1, 3, 5, 7, 9), HazardUnit().inputs.map { hazard.anchor(it.name).dy })
        assertEquals(PortAnchor("PCWrite", 10, 3, Side.RIGHT, labelInside = true), hazard.anchor("PCWrite"))
        assertEquals(PortAnchor("IF/IDWrite", 10, 5, Side.RIGHT, labelInside = true), hazard.anchor("IF/IDWrite"))
        assertEquals(PortAnchor("Stall", 10, 7, Side.RIGHT, labelInside = true), hazard.anchor("Stall"))
    }

    @Test
    fun onlyBlocksWithCloseOutputsAreCrowded() {
        assertTrue(hasCrowdedOutputs(PipelineRegister.ifId()))
        assertTrue(hasCrowdedOutputs(PipelineRegister.memWb(forwarding = true)))
        for (part in Catalog.parts.filter { it.create() !is PipelineRegister }) {
            assertFalse(hasCrowdedOutputs(part.create()), part.name)
        }
    }

    @Test
    fun everyPartDescribesWhatItDoesInOneSentence() {
        for (part in Catalog.parts) {
            val description = Shapes.of(part.create()).description
            assertTrue(description.isNotBlank() && description.endsWith("."), "${part.name}: '$description'")
            assertFalse(description.contains("\n"), part.name)
        }
        assertEquals("Adds its two inputs.", Shapes.of(Adder()).description)
        assertEquals("Passes input 1 when Select is 1, otherwise input 0.", Shapes.of(Mux()).description)
        assertEquals("Holds the address of the current instruction; takes its input on each clock edge.", Shapes.of(Pc()).description)
        assertEquals("Outputs the fixed value 4.", Shapes.of(Constant(4)).description)
        assertTrue(Shapes.of(PipelineRegister.idEx()).description.startsWith("Stores its inputs"))
    }

    @Test
    fun variantLinesNameWhatTheExtendedPartsAdd() {
        val shown = Catalog.parts
        fun label(name: String) = variantLabel(shown.first { it.name == name }, shown)
        assertEquals("extended (addi, lui, jal, jalr)", label("MainControlExtended"))
        assertEquals("extended (bne)", label("InstructionMemoryExtended"))
        assertEquals("extended (xor)", label("AluControlExtended"))
        assertEquals("with Write", label("PcStall"))
        assertEquals("write first", label("RegisterFileWriteFirst"))
    }
}
