package edu.uconn.cpubuilder.core.isa

object Registers {
    private val abiNames = listOf(
        "zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2",
        "s0", "s1", "a0", "a1", "a2", "a3", "a4", "a5",
        "a6", "a7", "s2", "s3", "s4", "s5", "s6", "s7",
        "s8", "s9", "s10", "s11", "t3", "t4", "t5", "t6",
    )

    private val byName: Map<String, Int> =
        abiNames.withIndex().associate { (i, n) -> n to i } +
            (0..31).associate { "x$it" to it } +
            ("fp" to 8)

    fun parse(name: String): Int? = byName[name.lowercase()]

    fun abiName(number: Int): String = abiNames[number]
}
