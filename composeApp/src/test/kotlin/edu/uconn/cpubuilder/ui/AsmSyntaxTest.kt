package edu.uconn.cpubuilder.ui

import edu.uconn.cpubuilder.ui.dock.AsmToken
import edu.uconn.cpubuilder.ui.dock.AsmTokenKind.COMMENT
import edu.uconn.cpubuilder.ui.dock.AsmTokenKind.LABEL
import edu.uconn.cpubuilder.ui.dock.AsmTokenKind.MNEMONIC
import edu.uconn.cpubuilder.ui.dock.tokenizeAsm
import kotlin.test.Test
import kotlin.test.assertEquals

class AsmSyntaxTest {
    private fun words(text: String) = tokenizeAsm(text).map { text.substring(it.start, it.end) to it.kind }

    @Test
    fun `label mnemonic and trailing comment`() {
        assertEquals(
            listOf("loop:" to LABEL, "beq" to MNEMONIC, "# while" to COMMENT),
            words("loop: beq s0, s2, exit # while"),
        )
    }

    @Test
    fun `whole line comment and blank lines`() {
        assertEquals(listOf("# hi" to COMMENT), words("\n  # hi\n\n"))
    }

    @Test
    fun `label alone and indented mnemonic`() {
        assertEquals(listOf("exit:" to LABEL, "sw" to MNEMONIC), words("exit:\n    sw s1, 0(x0)"))
    }

    @Test
    fun `a colon inside a comment is not a label`() {
        assertEquals(listOf("add" to MNEMONIC, "# a: b" to COMMENT), words("add t0, t0, t0 # a: b"))
    }

    @Test
    fun `offsets point into the whole text`() {
        assertEquals(AsmToken(6, 9, MNEMONIC), tokenizeAsm("# one\nadd t0").last())
    }
}
