package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

enum class Stage(val label: String, val type: String) {
    IF_ID("IF/ID", "IfId"),
    ID_EX("ID/EX", "IdEx"),
    EX_MEM("EX/MEM", "ExMem"),
    MEM_WB("MEM/WB", "MemWb"),
}

data class Field(val name: String, val width: Int, val kind: SignalKind = SignalKind.DATA)

/** Field name to stored value. A field with no entry is undefined. */
data class FieldsState(val values: Map<String, Int>)

/**
 * The register between two pipeline stages. Each field has an input "<name> in" and an output
 * "<name>". Every field starts at 0, which is an empty slot.
 *
 * [hasWrite] adds a `Write` input: 0 holds the stored values (a stall). [hasFlush] adds a `Flush`
 * input: 1 stores zeros (a bubble). Flush wins over Write.
 */
data class PipelineRegister(
    val stage: Stage,
    val fields: List<Field>,
    val hasWrite: Boolean = false,
    val hasFlush: Boolean = false,
) : Component<FieldsState>() {
    override val type = stage.type
    override val inputs = fields.map { Port(inputName(it.name), it.width, it.kind) } +
        listOfNotNull(
            Port(WRITE, 1, SignalKind.CONTROL).takeIf { hasWrite },
            Port(FLUSH, 1, SignalKind.CONTROL).takeIf { hasFlush },
        )
    override val outputs = fields.map { Port(it.name, it.width, it.kind) }
    override val initialState = empty()

    private fun empty() = FieldsState(fields.associate { it.name to 0 })

    override fun dependencies(output: String) = emptySet<String>()

    override fun evaluate(output: String, inputs: Signals, state: FieldsState) = state.values[output]

    override fun clock(inputs: Signals, state: FieldsState): FieldsState = when {
        hasFlush && inputs[FLUSH]?.and(1) == 1 -> empty()
        hasWrite && inputs[WRITE]?.and(1) == 0 -> state
        else -> FieldsState(
            buildMap {
                for (field in fields) inputs[inputName(field.name)]?.let { put(field.name, it) }
            },
        )
    }

    companion object {
        const val WRITE = "Write"
        const val FLUSH = "Flush"

        fun inputName(field: String) = "$field in"

        private fun control(name: String, width: Int = 1) = Field(name, width, SignalKind.CONTROL)

        private val writeBack = listOf(control("RegWrite"), control("MemtoReg"))
        private val memory = listOf(control("Branch"), control("MemRead"), control("MemWrite"))
        private val execute = listOf(control("ALUOp", 2), control("ALUSrc"))
        private val destination = Field("Instruction[11-7]", 5)
        private val source1 = Field("Instruction[19-15]", 5)
        private val source2 = Field("Instruction[24-20]", 5)

        /** The contents listed in lecture 3.4, "Information saved into pipeline registers". */
        fun ifId(hasWrite: Boolean = false, hasFlush: Boolean = false) = PipelineRegister(
            Stage.IF_ID,
            listOf(
                Field("PC", 32),
                Field("Instruction[6-0]", 7),
                source1,
                source2,
                destination,
                Field("Instruction[31-0]", 32),
                Field("Instruction[30,14-12]", 4),
            ),
            hasWrite,
            hasFlush,
        )

        /**
         * [forwarding] adds what the forwarding unit of lecture 3.6 reads: rs1 and rs2 in ID/EX,
         * rs2 in EX/MEM, and MemRead in MEM/WB.
         */
        fun idEx(hasWrite: Boolean = false, hasFlush: Boolean = false, forwarding: Boolean = false) = PipelineRegister(
            Stage.ID_EX,
            writeBack + memory + execute + listOf(
                Field("PC", 32),
                Field("Read data 1", 32),
                Field("Read data 2", 32),
                Field("Imm", 32),
                Field("Instruction[30,14-12]", 4),
                destination,
            ) + (if (forwarding) listOf(source1, source2) else emptyList()),
            hasWrite,
            hasFlush,
        )

        fun exMem(hasWrite: Boolean = false, hasFlush: Boolean = false, forwarding: Boolean = false) = PipelineRegister(
            Stage.EX_MEM,
            writeBack + memory + listOf(
                Field("Branch target", 32),
                control("Zero"),
                Field("ALU result", 32),
                Field("Read data 2", 32),
                destination,
            ) + listOfNotNull(source2.takeIf { forwarding }),
            hasWrite,
            hasFlush,
        )

        fun memWb(hasWrite: Boolean = false, hasFlush: Boolean = false, forwarding: Boolean = false) = PipelineRegister(
            Stage.MEM_WB,
            writeBack + listOf(Field("Read data", 32), Field("ALU result", 32), destination) +
                listOfNotNull(control("MemRead").takeIf { forwarding }),
            hasWrite,
            hasFlush,
        )
    }
}
