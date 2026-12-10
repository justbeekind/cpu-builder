package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.ui.levels.REFERENCE_BIT_RANGES
import edu.uconn.cpubuilder.ui.levels.REFERENCE_FORMATS
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class EncodeTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-encode").resolve("save.json"))

    private fun open(): SessionHolder {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        return SessionHolder(encodeLevel(), board, RunStateHolder(board.state, scope, initialSource = ""), store, scope, Dispatchers.Unconfined)
    }

    @Test
    fun `answers start empty and unchecked`() {
        val state = open().state.value
        assertEquals(listOf("", "", ""), state.answers)
        assertEquals(listOf(null, null, null), state.answerMarks)
        assertFalse(state.encodeSolved)
    }

    @Test
    fun `checking marks the answer and editing clears the mark`() {
        val session = open()
        session.send(SessionEvent.EditAnswer(0, "0x003100B3"))
        session.send(SessionEvent.CheckAnswer(0))
        session.send(SessionEvent.EditAnswer(1, "sub x1, x2, x3"))
        session.send(SessionEvent.CheckAnswer(1))
        assertEquals(listOf(true, false, null), session.state.value.answerMarks)
        session.send(SessionEvent.EditAnswer(0, "0x003100B"))
        assertEquals(listOf(null, false, null), session.state.value.answerMarks)
        assertEquals("0x003100B", session.state.value.answers[0])
        session.send(SessionEvent.EditAnswer(7, "ignored"))
        session.send(SessionEvent.CheckAnswer(7))
        assertEquals(3, session.state.value.answers.size)
    }

    @Test
    fun `answering every task correctly completes the level and saves it`() {
        val session = open()
        assertTrue(store.load().levels.isEmpty())
        for ((i, text) in listOf("0x003100B3", "add x1, x2, x3", "8").withIndex()) {
            session.send(SessionEvent.EditAnswer(i, text))
            session.send(SessionEvent.CheckAnswer(i))
            if (i < 2) assertFalse(session.state.value.encodeSolved)
        }
        runBlocking { session.awaitSaved() }
        assertTrue(session.state.value.encodeSolved)
        assertTrue(session.state.value.completed)
        assertNull(session.state.value.result)
        val saved = store.load().levels.getValue("test-encode")
        assertTrue(saved.completed)
        assertNull(saved.best)
        assertNull(saved.board)
    }

    @Test
    fun `a completed encode level stays completed in the file after leaving`() {
        val session = open()
        for ((i, text) in listOf("0x003100B3", "add x1, x2, x3", "8").withIndex()) {
            session.send(SessionEvent.EditAnswer(i, text))
            session.send(SessionEvent.CheckAnswer(i))
        }
        session.send(SessionEvent.Leave)
        runBlocking { session.awaitSaved() }
        assertTrue(store.load().levels.getValue("test-encode").completed)
    }

    @Test
    fun `a wrong answer leaves the level open`() {
        val session = open()
        session.send(SessionEvent.EditAnswer(0, "0x003100B3"))
        session.send(SessionEvent.CheckAnswer(0))
        session.send(SessionEvent.CheckAnswer(1))
        assertEquals(listOf(true, false, null), session.state.value.answerMarks)
        assertFalse(session.state.value.completed)
        assertTrue(store.load().levels.isEmpty())
    }

    @Test
    fun `the breakdown splits a word into its six fields`() {
        val fields = fieldBreakdown("0x003100B3")!!
        assertEquals(
            listOf("funct7" to "0000000", "rs2" to "00011", "rs1" to "00010", "funct3" to "000", "rd" to "00001", "opcode" to "0110011"),
            fields.parts,
        )
        assertEquals(fields, fieldBreakdown("003100b3"))
        assertEquals(fields, fieldBreakdown("0b0000_0000_0011_0001_0000_0000_1011_0011"))
        assertEquals(fields, fieldBreakdown(" 0x0031 00B3 "))
        assertEquals("1111111", fieldBreakdown("0xFFFFFFFF")!!.funct7)
        assertEquals("0000000", fieldBreakdown("0")!!.opcode)
    }

    @Test
    fun `the breakdown is null until the text is a number`() {
        assertNull(fieldBreakdown(""))
        assertNull(fieldBreakdown("0x"))
        assertNull(fieldBreakdown("add x1, x2, x3"))
        assertNull(fieldBreakdown("0x123456789"))
        assertNull(fieldBreakdown("0b102"))
    }

    @Test
    fun `tasks are asked in plain words`() {
        assertEquals(Ask("Write the machine code for:", "add x1, x2, x3"), ask(EncodeTask(EncodeKind.TO_MACHINE, "add x1, x2, x3")))
        assertEquals(Ask("Write the assembly for:", "0x003100B3"), ask(EncodeTask(EncodeKind.TO_ASSEMBLY, "0x003100B3")))
        assertEquals(
            Ask("What immediate does the processor build from:", "0x00208463  at address 0x400"),
            ask(EncodeTask(EncodeKind.IMMEDIATE, "0x00208463", address = 0x400)),
        )
    }

    @Test
    fun `every reference format covers all 32 bits`() {
        assertEquals(listOf("R", "I", "S", "SB", "U", "UJ"), REFERENCE_FORMATS.map { it.name })
        assertTrue(REFERENCE_FORMATS.all { format -> format.fields.sumOf { it.second } == 32 })
        assertEquals(32, REFERENCE_BIT_RANGES.sumOf { it.second })
    }
}
