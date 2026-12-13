package edu.uconn.cpubuilder.game.progress

import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.level.PlacedPart
import edu.uconn.cpubuilder.game.level.WireSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption

@Serializable
data class SavedBoard(val parts: List<PlacedPart>, val wires: List<WireSpec>)

@Serializable
data class LevelProgress(
    val completed: Boolean = false,
    val best: Score? = null,
    val board: SavedBoard? = null,
    val program: String? = null,
    val table: List<String>? = null,
)

@Serializable
data class SaveFile(val levels: Map<String, LevelProgress> = emptyMap())

private val saveJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

class SaveStore(private val file: Path = defaultPath()) {
    fun load(): SaveFile {
        val text = try {
            Files.readString(file)
        } catch (e: IOException) {
            return SaveFile()
        }
        return try {
            saveJson.decodeFromString<SaveFile>(text)
        } catch (e: SerializationException) {
            quarantine()
            SaveFile()
        } catch (e: IllegalArgumentException) {
            quarantine()
            SaveFile()
        }
    }

    /** Writes the save file; returns false, leaving any previous file as it was, when the disk refuses. */
    fun save(saveFile: SaveFile): Boolean {
        val temp = file.resolveSibling("${file.fileName}.tmp")
        return try {
            Files.createDirectories(file.toAbsolutePath().parent)
            Files.writeString(temp, saveJson.encodeToString(saveFile))
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: IOException) {
            try {
                Files.deleteIfExists(temp)
            } catch (_: IOException) {
            }
            false
        }
    }

    private fun quarantine() {
        try {
            Files.move(file, file.resolveSibling("${file.fileName}.bad"), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            return
        }
    }

    companion object {
        fun defaultPath(): Path = Path.of(System.getProperty("user.home"), ".cpu-builder", "save.json")

        /** Deletes the save folder and everything in it; returns false when something could not be removed. A missing folder counts as success. */
        fun deleteAll(dir: Path = defaultPath().parent): Boolean {
            return try {
                if (Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
                    Files.walk(dir).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::delete) }
                }
                true
            } catch (e: IOException) {
                false
            } catch (e: UncheckedIOException) {
                false
            }
        }
    }
}

private fun Score.isBetterThan(other: Score) =
    cycles < other.cycles || (cycles == other.cycles && parts < other.parts)

fun SaveFile.record(levelId: String, score: Score): SaveFile {
    val progress = levels[levelId] ?: LevelProgress()
    val best = progress.best?.takeUnless { score.isBetterThan(it) } ?: score
    return SaveFile(levels + (levelId to progress.copy(completed = true, best = best)))
}

/** Marks [levelId] completed without a score, for levels that have no circuit to run. */
fun SaveFile.complete(levelId: String): SaveFile {
    val progress = levels[levelId] ?: LevelProgress()
    return SaveFile(levels + (levelId to progress.copy(completed = true)))
}
