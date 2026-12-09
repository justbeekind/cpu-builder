package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CatalogTest {
    @Test
    fun hasThirtyUniquelyNamedParts() {
        assertEquals(30, Catalog.parts.size)
        assertEquals(30, Catalog.parts.map { it.name }.toSet().size)
    }

    @Test
    fun everyPartCreatesAComponent() {
        for (part in Catalog.parts) assertNotNull(Catalog.create(part.name), part.name)
    }

    @Test
    fun plainPartsCreateTheirOwnType() {
        val variants = mapOf(
            "AluControlExtended" to "AluControl",
            "IfIdStall" to "IfId",
            "IdExForwarding" to "IdEx",
            "ExMemForwarding" to "ExMem",
            "MemWbForwarding" to "MemWb",
            "PcStall" to "Pc",
            "RegisterFileWriteFirst" to "RegisterFile",
        )
        for (part in Catalog.parts) {
            assertEquals(variants[part.name] ?: part.name, part.create().type, part.name)
        }
    }

    @Test
    fun createFindsByNameAndRejectsUnknown() {
        assertEquals("Mux", Catalog.create("Mux")?.type)
        assertEquals("Mux4", Catalog.create("Mux4")?.type)
        assertNull(Catalog.create("Nope"))
    }

    @Test
    fun extendedAluControlHasTheXorRow() {
        assertEquals(AluControl(AluControl.EXTENDED_TABLE), Catalog.create("AluControlExtended"))
    }

    @Test
    fun pipelineVariantsConfigureTheirComponents() {
        assertEquals(PipelineRegister.ifId(hasWrite = true, hasFlush = true), Catalog.create("IfIdStall"))
        assertEquals(PipelineRegister.idEx(hasFlush = true, forwarding = true), Catalog.create("IdExForwarding"))
        assertEquals(Pc(hasWrite = true), Catalog.create("PcStall"))
        assertEquals(RegisterFile(writeFirst = true), Catalog.create("RegisterFileWriteFirst"))
        assertEquals(PipelineRegister.memWb(), Catalog.create("MemWb"))
    }
}
