package edu.uconn.cpubuilder

import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UserDataTest {
    private val top = Preferences.userRoot().node("cpubuilder-test-${System.nanoTime()}")

    @AfterTest
    fun cleanUp() {
        if (Preferences.userRoot().nodeExists(top.absolutePath())) top.removeNode()
    }

    @Test
    fun `the save folder is deleted`() {
        val dir = Files.createTempDirectory("cpu-builder-user-data")
        Files.writeString(dir.resolve("save.json"), "{}")
        val removal = deleteUserData(dir, top.node("settings"))
        assertTrue(removal.saveRemoved)
        assertFalse(Files.exists(dir))
    }

    @Test
    fun `a settings node with a key is gone afterwards`() {
        val node = top.node("settings")
        node.putInt("uiScale", 150)
        val path = node.absolutePath()
        val removal = deleteUserData(Files.createTempDirectory("cpu-builder-user-data").resolve("none"), node)
        assertTrue(removal.settingsRemoved)
        assertFalse(Preferences.userRoot().nodeExists(path))
    }

    @Test
    fun `empty ancestors go and a non-empty one stays`() {
        val keep = top.node("keep")
        keep.put("k", "v")
        val b = keep.node("a").node("b")
        val keepPath = keep.absolutePath()
        val aPath = keepPath + "/a"
        assertTrue(deleteUserData(Files.createTempDirectory("cpu-builder-user-data").resolve("none"), b).complete)
        assertFalse(Preferences.userRoot().nodeExists(aPath))
        assertTrue(Preferences.userRoot().nodeExists(keepPath))
        assertEquals("v", Preferences.userRoot().node(keepPath).get("k", null))
    }

    @Test
    fun `nothing to delete still reports complete`() {
        val missing = Files.createTempDirectory("cpu-builder-user-data").resolve("none")
        assertTrue(deleteUserData(missing, top.node("never-written")).complete)
    }
}
