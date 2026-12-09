package edu.uconn.cpubuilder.core.isa

data class Instruction(
    val op: Op,
    val rd: Int = 0,
    val rs1: Int = 0,
    val rs2: Int = 0,
    val imm: Int = 0,
)
