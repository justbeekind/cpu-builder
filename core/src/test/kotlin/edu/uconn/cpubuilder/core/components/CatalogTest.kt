package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CatalogTest {
    @Test
    fun hasTwelveParts() {
        assertEquals(12, Catalog.parts.size)
        assertEquals(12, Catalog.parts.map { it.type }.toSet().size)
    }

    @Test
    fun everyPartCreatesItsOwnType() {
        for (part in Catalog.parts) assertEquals(part.type, part.create().type)
    }

    @Test
    fun createFindsByTypeAndRejectsUnknown() {
        assertEquals("Mux", Catalog.create("Mux")?.type)
        assertNull(Catalog.create("Nope"))
    }
}
