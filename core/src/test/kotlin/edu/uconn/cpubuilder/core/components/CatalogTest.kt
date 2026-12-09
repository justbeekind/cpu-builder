package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CatalogTest {
    @Test
    fun hasEighteenUniquelyNamedParts() {
        assertEquals(18, Catalog.parts.size)
        assertEquals(18, Catalog.parts.map { it.name }.toSet().size)
    }

    @Test
    fun everyPartCreatesAComponent() {
        for (part in Catalog.parts) assertNotNull(Catalog.create(part.name), part.name)
    }

    @Test
    fun plainPartsCreateTheirOwnType() {
        for (part in Catalog.parts.filter { it.name != "AluControlExtended" }) {
            assertEquals(part.name, part.create().type)
        }
        assertEquals("AluControl", Catalog.create("AluControlExtended")?.type)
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
}
