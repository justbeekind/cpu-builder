package edu.uconn.cpubuilder.ui.dock

enum class AsmTokenKind { LABEL, MNEMONIC, COMMENT }

data class AsmToken(val start: Int, val end: Int, val kind: AsmTokenKind)

/** Finds the labels, mnemonics and comments of an assembly source; offsets are into [text]. Operands get no token. */
fun tokenizeAsm(text: String): List<AsmToken> {
    val tokens = mutableListOf<AsmToken>()
    var lineStart = 0
    for (line in text.split('\n')) {
        val comment = line.indexOf('#').let { if (it < 0) line.length else it }
        var at = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0 || it >= comment) comment else it }
        val colon = line.indexOf(':', at)
        if (at < comment && colon in at until comment && line.substring(at, colon).none { it.isWhitespace() }) {
            tokens += AsmToken(lineStart + at, lineStart + colon + 1, AsmTokenKind.LABEL)
            at = colon + 1
            while (at < comment && line[at].isWhitespace()) at++
        }
        if (at < comment) {
            var end = at
            while (end < comment && !line[end].isWhitespace()) end++
            tokens += AsmToken(lineStart + at, lineStart + end, AsmTokenKind.MNEMONIC)
        }
        if (comment < line.length) tokens += AsmToken(lineStart + comment, lineStart + line.length, AsmTokenKind.COMMENT)
        lineStart += line.length + 1
    }
    return tokens
}
