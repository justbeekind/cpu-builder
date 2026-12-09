package edu.uconn.cpubuilder.core.isa

enum class Op(
    val mnemonic: String,
    val format: Format,
    val opcode: Int,
    val funct3: Int = 0,
    val funct7: Int = 0,
) {
    ADD("add", Format.R, 0x33, 0, 0x00),
    SUB("sub", Format.R, 0x33, 0, 0x20),
    SLL("sll", Format.R, 0x33, 1, 0x00),
    SLT("slt", Format.R, 0x33, 2, 0x00),
    SLTU("sltu", Format.R, 0x33, 3, 0x00),
    XOR("xor", Format.R, 0x33, 4, 0x00),
    SRL("srl", Format.R, 0x33, 5, 0x00),
    SRA("sra", Format.R, 0x33, 5, 0x20),
    OR("or", Format.R, 0x33, 6, 0x00),
    AND("and", Format.R, 0x33, 7, 0x00),

    ADDI("addi", Format.I, 0x13, 0),
    SLTI("slti", Format.I, 0x13, 2),
    SLTIU("sltiu", Format.I, 0x13, 3),
    XORI("xori", Format.I, 0x13, 4),
    ORI("ori", Format.I, 0x13, 6),
    ANDI("andi", Format.I, 0x13, 7),
    SLLI("slli", Format.I, 0x13, 1, 0x00),
    SRLI("srli", Format.I, 0x13, 5, 0x00),
    SRAI("srai", Format.I, 0x13, 5, 0x20),

    LB("lb", Format.I, 0x03, 0),
    LH("lh", Format.I, 0x03, 1),
    LW("lw", Format.I, 0x03, 2),
    LBU("lbu", Format.I, 0x03, 4),
    LHU("lhu", Format.I, 0x03, 5),

    JALR("jalr", Format.I, 0x67, 0),

    SB("sb", Format.S, 0x23, 0),
    SH("sh", Format.S, 0x23, 1),
    SW("sw", Format.S, 0x23, 2),

    BEQ("beq", Format.SB, 0x63, 0),
    BNE("bne", Format.SB, 0x63, 1),
    BLT("blt", Format.SB, 0x63, 4),
    BGE("bge", Format.SB, 0x63, 5),
    BLTU("bltu", Format.SB, 0x63, 6),
    BGEU("bgeu", Format.SB, 0x63, 7),

    LUI("lui", Format.U, 0x37),
    AUIPC("auipc", Format.U, 0x17),

    JAL("jal", Format.UJ, 0x6F);

    val isShiftImmediate: Boolean get() = this == SLLI || this == SRLI || this == SRAI
    val isLoad: Boolean get() = this == LB || this == LH || this == LW || this == LBU || this == LHU

    companion object {
        private val byMnemonic = entries.associateBy { it.mnemonic }

        fun fromMnemonic(name: String): Op? = byMnemonic[name.lowercase()]
    }
}
