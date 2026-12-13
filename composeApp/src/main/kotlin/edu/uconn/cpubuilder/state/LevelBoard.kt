package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.validate
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.PlacedPart
import edu.uconn.cpubuilder.game.level.WireSpec
import edu.uconn.cpubuilder.game.progress.SavedBoard

fun Level.paletteCounts(): Map<String, Int> = palette.associate { it.part to it.count }

private fun PlacedPart.toPlacement(): Placement? =
    Catalog.create(part)?.let { Placement(id, it, Cell(x, y), part, locked) }

/** The level's preplaced parts and wires, as a board. */
fun Level.toBoardLayout(): BoardLayout = BoardLayout(
    placements = preplaced.map { checkNotNull(it.toPlacement()) { "`${it.part}` is not a known part." } },
    wires = wires.map { Wire(PortRef.parse(it.from), PortRef.parse(it.to)) },
)

fun BoardState.toSavedBoard(): SavedBoard = SavedBoard(
    parts = placements.values.map { PlacedPart(it.id, it.part, it.origin.x, it.origin.y, it.locked) },
    wires = wires.map { WireSpec(it.from.toString(), it.to.toString()) },
)

/**
 * The saved board as a layout, or null when it no longer fits [level]: a locked preplaced part is missing
 * (it may sit at another cell), it uses a part the palette does not allow (or more of one than allowed), or it is not a valid board.
 */
fun SavedBoard.toBoardLayout(level: Level): BoardLayout? {
    val locked = level.preplaced.filter { it.locked }
    if (!locked.all { fixed -> parts.any { it.id == fixed.id && it.part == fixed.part && it.locked } }) return null
    val extra = parts.filter { saved -> locked.none { it.id == saved.id } }
    if (extra.any { it.locked }) return null
    val allowed = level.paletteCounts()
    if (extra.groupBy { it.part }.any { (part, placed) -> placed.size > (allowed[part] ?: 0) }) return null
    val placements = parts.map { it.toPlacement() ?: return null }
    val wires = try {
        wires.map { Wire(PortRef.parse(it.from), PortRef.parse(it.to)) }
    } catch (e: IllegalArgumentException) {
        return null
    }
    return BoardLayout(placements, wires).takeIf(::validate)
}
