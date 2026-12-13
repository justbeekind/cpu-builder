package edu.uconn.cpubuilder

import edu.uconn.cpubuilder.game.progress.SaveStore
import java.nio.file.Path
import java.util.logging.Level
import java.util.logging.Logger
import java.util.prefs.BackingStoreException
import java.util.prefs.Preferences

/** Start the app with this argument to delete the save folder and the stored settings, then exit without opening a window. */
const val DELETE_USER_DATA_FLAG = "--delete-user-data"

/** The `java.util.prefs` user node that holds the UI scale and motion settings. */
const val PREFS_NODE_PATH = "edu/uconn/cpubuilder"

/** What [deleteUserData] managed to remove. */
data class UserDataRemoval(val saveRemoved: Boolean, val settingsRemoved: Boolean) {
    val complete: Boolean get() = saveRemoved && settingsRemoved
}

fun deleteUserData(
    saveDir: Path = SaveStore.defaultPath().parent,
    settings: Preferences = Preferences.userRoot().node(PREFS_NODE_PATH),
): UserDataRemoval = UserDataRemoval(SaveStore.deleteAll(saveDir), removeSettings(settings))

/** Removes [node], then each ancestor left empty, so no stray parent node stays behind; the root is never removed. */
private fun removeSettings(node: Preferences): Boolean {
    val log = Logger.getLogger("java.util.prefs")
    val previous = log.level
    // The JDK warns "Prefs file removed in background" for every node it deletes here; that is expected.
    log.level = Level.SEVERE
    return try {
        var parent = node.parent()
        node.removeNode()
        while (parent != null && parent.parent() != null && parent.keys().isEmpty() && parent.childrenNames().isEmpty()) {
            val next = parent.parent()
            parent.removeNode()
            parent = next
        }
        parent?.flush()
        true
    } catch (e: BackingStoreException) {
        false
    } finally {
        log.level = previous
    }
}
