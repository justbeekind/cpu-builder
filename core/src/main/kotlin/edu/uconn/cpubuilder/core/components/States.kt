package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.cpu.Memory

data class WordState(val value: Int?)

data class RegistersState(val values: List<Int>)

data class MemoryState(val memory: Memory)
