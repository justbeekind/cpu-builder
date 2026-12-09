package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.core.isa.Registers
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

enum class LevelKind { WIRE, TABLE, PROGRAM, ENCODE }

enum class Compare { PC, REGISTERS, MEMORY }

enum class EncodeKind { TO_MACHINE, TO_ASSEMBLY, IMMEDIATE }

/** A 32-bit value written in JSON as a number in the signed range, or as a string such as "0x89ABCDEF", "-5" or "300". */
object FlexInt : KSerializer<Int> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("FlexInt", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)

    override fun deserialize(decoder: Decoder): Int {
        val primitive = (decoder as JsonDecoder).decodeJsonElement() as? JsonPrimitive
            ?: throw SerializationException("expected a number or a string")
        val value = if (primitive.isString) parseNumber(primitive.content) else primitive.content.toIntOrNull()
        return value ?: throw SerializationException("`${primitive.content}` is not a 32-bit number")
    }
}

@Serializable
data class PaletteEntry(val part: String, val count: Int)

@Serializable
data class PlacedPart(val id: String, val part: String, val x: Int, val y: Int, val locked: Boolean = false)

@Serializable
data class WireSpec(val from: String, val to: String)

@Serializable
data class LevelTest(
    val name: String,
    val program: String = "",
    val registers: Map<String, @Serializable(with = FlexInt::class) Int> = emptyMap(),
    val memory: Map<String, @Serializable(with = FlexInt::class) Int> = emptyMap(),
)

@Serializable
data class Limits(val maxCycles: Int = 2000, val maxParts: Int? = null)

@Serializable
data class TableTask(val block: String, val blank: List<String>)

@Serializable
data class ProgramTask(
    val starter: String = "",
    val solution: String,
    val allowed: List<String> = emptyList(),
    val checkRegisters: List<String> = emptyList(),
    val checkMemory: List<String> = emptyList(),
    val maxInstructions: Int? = null,
    val maxCycles: Int? = null,
)

@Serializable
data class EncodeTask(
    val kind: EncodeKind,
    val prompt: String,
    @Serializable(with = FlexInt::class) val address: Int = 0,
)

@Serializable
data class Level(
    val id: String,
    val era: Int,
    val title: String,
    val brief: String,
    val kind: LevelKind,
    val lecture: String = "",
    val hints: List<String> = emptyList(),
    val palette: List<PaletteEntry> = emptyList(),
    val preplaced: List<PlacedPart> = emptyList(),
    val wires: List<WireSpec> = emptyList(),
    val compare: List<Compare> = listOf(Compare.PC, Compare.REGISTERS, Compare.MEMORY),
    val tests: List<LevelTest> = emptyList(),
    val limits: Limits = Limits(),
    val table: TableTask? = null,
    val program: ProgramTask? = null,
    val encode: List<EncodeTask> = emptyList(),
)

internal val levelJson = Json { prettyPrint = true }

/** The test's starting machine state. The test's register names and memory addresses must already be valid. */
fun LevelTest.startState(): CpuState = CpuState.initial(
    registers = registers.entries.associate { (name, value) -> Registers.parse(name)!! to value },
    memory = Memory.ofWords(memory.entries.associate { (address, value) -> parseNumber(address)!! to value }),
)
