package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.AluControlRow
import edu.uconn.cpubuilder.core.components.ControlRow
import edu.uconn.cpubuilder.core.components.MainControl

/** What the table editor draws. Cells from [inputColumns] on are the player's to fill in rows that are [TableRowView.editable]. */
data class TableView(val headers: List<String>, val rows: List<TableRowView>, val inputColumns: Int)

data class TableRowView(val label: String, val cells: List<String>, val editable: Boolean)

/**
 * A control block's truth table as the player edits it. [component] is the block with the player's rows in it;
 * the rows the level blanked are the only ones that change.
 */
sealed class ControlTable {
    abstract val component: Component<*>
    abstract val view: TableView

    /** The table with the cell advanced to its next value, or this table when that cell is not the player's to edit. */
    abstract fun cycle(row: Int, column: Int): ControlTable

    /** The same task with the player's rows as [saved] holds them; this table when [saved] does not fit it. */
    abstract fun withSaved(saved: List<String>): ControlTable

    /** One line per blank row, in the order the level lists them. [openTable] reads it back. */
    abstract fun saved(): List<String>
}

/**
 * The table for [original] (the block with every row correct) with the rows named by [blank] cleared, or the
 * player's rows from [saved] when they fit this level. Null when [original] is not a control block.
 */
fun openTable(original: Component<*>, blank: List<String>, saved: List<String>?): ControlTable? {
    val cleared = when (original) {
        is MainControl -> {
            val opcodes = blank.map { it.toInt(2) }
            val columns = if (original.extended) 9 else 7
            MainControlTable(original, opcodes, original.clearRows(opcodes), opcodes.flatMap { opcode -> (0 until columns).map { opcode to it } }.toSet())
        }
        is AluControl -> AluControlTable(original, blank, original.clearRows(blank))
        else -> return null
    }
    return saved?.let { cleared.restore(it) } ?: cleared
}

private val BLANK_ROW = ControlRow(null, null, null, null, null, null, null, null, null)

private fun MainControl.clearRows(opcodes: List<Int>) = copy(table = table.mapValues { (opcode, row) -> if (opcode in opcodes) BLANK_ROW else row })

private fun AluControl.clearRows(patterns: List<String>) =
    copy(table = table.map { if (it.pattern in patterns) it.copy(operation = null) else it })

private fun next(value: Int, max: Int): Int? = if (value == max) null else value + 1

private fun cellText(value: Int?, bits: Int): String = value?.toString(2)?.padStart(bits, '0') ?: "X"

/** A main-control cell: [row] is the opcode, [column] the signal. */
private typealias Cell = Pair<Int, Int>

private const val BLANK_MARK = "-"

private fun opcodeBits(opcode: Int) = opcode.toString(2).padStart(7, '0')

private val OPCODE_NAMES = mapOf(
    0b0110011 to "R-type", 0b0000011 to "lw", 0b0100011 to "sw", 0b1100011 to "beq",
    0b0010011 to "addi", 0b0110111 to "lui", 0b1101111 to "jal", 0b1100111 to "jalr",
)

private val MAIN_HEADERS = listOf("ALUSrc", "MemtoReg", "RegWrite", "MemRead", "MemWrite", "Branch", "ALUOp")
private const val MEM_TO_REG = 1
private const val ALU_OP = 6

private fun ControlRow.cells(count: Int): List<Int?> =
    listOf(aluSrc, memToReg, regWrite, memRead, memWrite, branch, aluOp, jump, jalr).take(count)

private fun rowOf(cells: List<Int?>) = ControlRow(
    cells[0], cells[1], cells[2], cells[3], cells[4], cells[5], cells[6], cells.getOrNull(7), cells.getOrNull(8),
)

data class MainControlTable(
    private val original: MainControl,
    private val blank: List<Int>,
    private val current: MainControl,
    /** Cells of the blank rows the player has not set yet. A cell set to don't-care holds null like a blank one but is not in here. */
    private val unset: Set<Cell>,
) : ControlTable() {
    private val columns = if (original.extended) 9 else 7

    override val component get() = current

    private fun bits(column: Int) = if (column == ALU_OP || (column == MEM_TO_REG && original.extended)) 2 else 1

    override val view = TableView(
        headers = MAIN_HEADERS + if (original.extended) listOf("Jump", "Jalr") else emptyList(),
        rows = current.table.map { (opcode, row) ->
            val name = if (opcode == 0b1100011 && original.extended) "beq/bne" else OPCODE_NAMES[opcode]
            TableRowView(
                listOfNotNull(name, opcodeBits(opcode)).joinToString(" "),
                row.cells(columns).mapIndexed { column, value -> if ((opcode to column) in unset) "" else cellText(value, bits(column)) },
                opcode in blank,
            )
        },
        inputColumns = 0,
    )

    override fun cycle(row: Int, column: Int): ControlTable {
        val opcode = current.table.keys.elementAtOrNull(row)?.takeIf { it in blank } ?: return this
        if (column !in 0 until columns) return this
        val cells = current.table.getValue(opcode).cells(columns).toMutableList()
        val cell = opcode to column
        val value = cells[column]
        val following = when {
            cell in unset -> 0
            value == null -> null
            else -> next(value, (1 shl bits(column)) - 1)
        }
        cells[column] = following
        val nowUnset = when {
            cell in unset -> unset - cell
            value == null -> unset + cell
            else -> unset
        }
        return copy(current = current.copy(table = current.table + (opcode to rowOf(cells))), unset = nowUnset)
    }

    override fun withSaved(saved: List<String>): MainControlTable = restore(saved) ?: this

    override fun saved() = blank.map { opcode ->
        opcodeBits(opcode) + ":" + current.table.getValue(opcode).cells(columns).withIndex().joinToString(",") { (column, value) ->
            if ((opcode to column) in unset) BLANK_MARK else value?.toString() ?: "X"
        }
    }

    fun restore(saved: List<String>): MainControlTable? {
        if (saved.size != blank.size) return null
        var table = current
        var unset = this.unset
        for ((opcode, line) in blank.zip(saved)) {
            val (key, values) = line.split(':').takeIf { it.size == 2 } ?: return null
            if (key != opcodeBits(opcode)) return null
            val texts = values.split(',')
            val cells = texts.map { if (it == "X" || it == BLANK_MARK) null else it.toIntOrNull() ?: return null }
            if (cells.size != columns) return null
            texts.forEachIndexed { column, text -> if (text == BLANK_MARK) unset += opcode to column else unset -= opcode to column }
            if (cells.withIndex().any { (column, value) -> value != null && value !in 0 until (1 shl bits(column)) }) return null
            table = table.copy(table = table.table + (opcode to rowOf(cells)))
        }
        return copy(current = table, unset = unset)
    }
}

data class AluControlTable(
    private val original: AluControl,
    private val blank: List<String>,
    private val current: AluControl,
) : ControlTable() {
    private val operations: List<Int?> = listOf<Int?>(null) + original.table.mapNotNull { it.operation }.distinct().sorted()

    override val component get() = current

    override val view = TableView(
        headers = listOf("ALUOp1", "ALUOp0", "I[30]", "I[14]", "I[13]", "I[12]", "ALU operation"),
        rows = current.table.map { row ->
            TableRowView("", row.pattern.map { it.toString() } + (row.operation?.let { cellText(it, 4) } ?: ""), row.pattern in blank)
        },
        inputColumns = 6,
    )

    override fun cycle(row: Int, column: Int): ControlTable {
        val entry = current.table.getOrNull(row)?.takeIf { it.pattern in blank && column == 6 } ?: return this
        val following = operations[(operations.indexOf(entry.operation) + 1) % operations.size]
        return copy(current = current.copy(table = current.table.mapIndexed { i, it -> if (i == row) AluControlRow(it.pattern, following) else it }))
    }

    override fun withSaved(saved: List<String>): AluControlTable = restore(saved) ?: this

    override fun saved() = blank.map { pattern ->
        pattern + ":" + (current.table.first { it.pattern == pattern }.operation?.let { cellText(it, 4) } ?: "X")
    }

    fun restore(saved: List<String>): AluControlTable? {
        if (saved.size != blank.size) return null
        var table = current
        for ((pattern, line) in blank.zip(saved)) {
            val (key, text) = line.split(':').takeIf { it.size == 2 } ?: return null
            if (key != pattern) return null
            val operation = if (text == "X") null else text.toIntOrNull(2)?.takeIf { cellText(it, 4) == text }
            if (operation !in operations) return null
            table = table.copy(table = table.table.map { if (it.pattern == pattern) it.copy(operation = operation) else it })
        }
        return copy(current = table)
    }
}

private fun ControlTable.restore(saved: List<String>): ControlTable? = when (this) {
    is MainControlTable -> restore(saved)
    is AluControlTable -> restore(saved)
}
