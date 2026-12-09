package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/**
 * The load-use hazard detection unit of lecture 3.6. It looks at the instruction in ID and the load
 * in EX. On a hazard `Stall` is 1 and `PCWrite` and `IF/IDWrite` are 0, so IF and ID repeat while a
 * bubble goes into EX.
 */
class HazardUnit : Combinational() {
    override val type = "HazardUnit"
    override val inputs = listOf(
        Port(ID_EX_MEM_READ, 1, SignalKind.CONTROL),
        Port(ID_EX_RD, 5),
        Port(IF_ID_RS1, 5),
        Port(IF_ID_RS2, 5),
        Port(MEM_WRITE, 1, SignalKind.CONTROL),
    )
    override val outputs = listOf(
        Port("PCWrite", 1, SignalKind.CONTROL),
        Port("IF/IDWrite", 1, SignalKind.CONTROL),
        Port("Stall", 1, SignalKind.CONTROL),
    )

    override fun evaluate(output: String, inputs: Signals): Int? {
        val stall = stall(inputs) ?: return null
        return if (output == "Stall") stall else 1 - stall
    }

    private fun stall(inputs: Signals): Int? {
        val loadInEx = inputs[ID_EX_MEM_READ]?.and(1) ?: return null
        if (loadInEx == 0) return 0
        val loaded = inputs[ID_EX_RD] ?: return null
        if (loaded == 0) return 0
        val rs1 = inputs[IF_ID_RS1] ?: return null
        val rs2 = inputs[IF_ID_RS2] ?: return null
        // A store's rs2 is only needed in MEM, where it can be forwarded from MEM/WB.
        val storeInId = inputs[MEM_WRITE]?.and(1) ?: return null
        return if (rs1 == loaded || (rs2 == loaded && storeInId == 0)) 1 else 0
    }

    companion object {
        const val ID_EX_MEM_READ = "ID/EX.MemRead"
        const val ID_EX_RD = "ID/EX.rd"
        const val IF_ID_RS1 = "IF/ID.rs1"
        const val IF_ID_RS2 = "IF/ID.rs2"
        const val MEM_WRITE = "MemWrite"
    }
}
