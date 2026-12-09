package edu.uconn.cpubuilder

import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.game.level.LevelTest
import edu.uconn.cpubuilder.game.level.PlacedPart
import edu.uconn.cpubuilder.game.level.TableTask
import edu.uconn.cpubuilder.game.level.WireSpec

val MAIN_BLANK = listOf("0110011", "0000011", "0100011", "1100011")
val ALU_BLANK = listOf("1X0000", "1X1000", "1X0111", "1X0110")

/** The seven lecture instructions in one test, with registers and memory set so every result differs. */
private val sevenInstructions = LevelTest(
    name = "seven lecture instructions",
    program = """
        add t0, t1, t2
        sub t3, t4, t5
        and s1, s2, s3
        or a0, a1, a2
        lw s4, 0(s5)
        sw t0, 4(s5)
        beq t1, t1, skip
        add a4, t1, t2
        skip: or a5, t1, t2
    """.trimIndent(),
    registers = mapOf("t1" to 12, "t2" to 10, "t4" to 0xF0, "t5" to 0x3C, "s2" to 0xFF, "s3" to 0x0F, "a1" to 0xF0F0, "a2" to 0x0FF0, "s5" to 0x100),
    memory = mapOf("0x100" to 0x1234),
)

/** A TABLE level on the finished lecture datapath, every block locked; [block] is `control` or `aluControl`. */
fun tableLevel(block: String, blank: List<String>) = Level(
    id = "test-table-$block",
    era = 1,
    title = if (block == "control") "Main control" else "ALU control",
    brief = "Fill in the blank rows of the truth table.",
    kind = LevelKind.TABLE,
    lecture = "3.2",
    hints = listOf("Look at the lecture slide."),
    preplaced = lectureDatapathLayout().placements.map { PlacedPart(it.id, it.part, it.origin.x, it.origin.y, locked = true) },
    wires = lectureDatapathLayout().wires.map { WireSpec(it.from.toString(), it.to.toString()) },
    tests = listOf(sevenInstructions),
    table = TableTask(block, blank),
)

fun encodeLevel() = Level(
    id = "test-encode",
    era = 1,
    title = "Encode by hand",
    brief = "Turn instructions into machine words and back.",
    kind = LevelKind.ENCODE,
    lecture = "3.1",
    hints = listOf("rs2 comes before rs1 in the assembly, after it in the word."),
    encode = listOf(
        EncodeTask(EncodeKind.TO_MACHINE, "add x1, x2, x3"),
        EncodeTask(EncodeKind.TO_ASSEMBLY, "0x003100B3"),
        EncodeTask(EncodeKind.IMMEDIATE, "0x00208463", address = 0x400),
    ),
)
