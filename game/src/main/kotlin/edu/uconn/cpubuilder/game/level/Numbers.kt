package edu.uconn.cpubuilder.game.level

private val decimal = Regex("[+-]?[0-9]+")
private val hexDigits = Regex("[0-9a-fA-F]{1,8}")
private val binaryDigits = Regex("[01]{1,32}")

/**
 * Parses a 32-bit value written as `0x` hex, `0b` binary or decimal; spaces and underscores are ignored.
 * Unsigned forms up to 0xFFFFFFFF are accepted. A bare number is decimal unless [bareIsHex].
 */
internal fun parseNumber(text: String, bareIsHex: Boolean = false): Int? {
    val clean = text.filterNot { it == '_' || it.isWhitespace() }
    return when {
        clean.startsWith("0x", ignoreCase = true) -> clean.substring(2).takeIf(hexDigits::matches)?.toLong(16)?.toInt()
        clean.startsWith("0b", ignoreCase = true) -> clean.substring(2).takeIf(binaryDigits::matches)?.toLong(2)?.toInt()
        bareIsHex -> clean.takeIf(hexDigits::matches)?.toLong(16)?.toInt()
        decimal.matches(clean) -> clean.toLongOrNull()?.takeIf { it in Int.MIN_VALUE.toLong()..UInt.MAX_VALUE.toLong() }?.toInt()
        else -> null
    }
}
