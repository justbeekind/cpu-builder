package edu.uconn.cpubuilder.core.asm

internal sealed interface Operand {
    data class Plain(val text: String) : Operand
    data class Mem(val offset: String?, val base: String) : Operand
}

internal data class Statement(
    val line: Int,
    val labels: List<String>,
    val mnemonic: String?,
    val operands: List<Operand>,
    val source: String,
)

private val identifier = Regex("[A-Za-z_][A-Za-z0-9_]*")

internal fun isIdentifier(text: String) = identifier.matches(text)

internal fun parseLine(lineNumber: Int, text: String): Statement {
    val tokens = tokenize(text)
    val labels = mutableListOf<String>()
    var i = 0
    while (i + 1 < tokens.size && tokens[i].kind == TokenKind.WORD && tokens[i + 1].kind == TokenKind.COLON) {
        val name = tokens[i].text
        if (!isIdentifier(name)) throw AsmException("invalid label `$name`")
        labels += name
        i += 2
    }
    if (i == tokens.size) return Statement(lineNumber, labels, null, emptyList(), "")

    val head = tokens[i]
    if (head.kind != TokenKind.WORD) throw AsmException("expected an instruction, not `${head.text}`")
    val end = tokens.last().let { it.start + it.text.length }
    val source = text.substring(head.start, end).trim()
    return Statement(lineNumber, labels, head.text, parseOperands(tokens.subList(i + 1, tokens.size)), source)
}

private fun parseOperands(tokens: List<Token>): List<Operand> {
    if (tokens.isEmpty()) return emptyList()
    val groups = mutableListOf<MutableList<Token>>(mutableListOf())
    for (t in tokens) {
        if (t.kind == TokenKind.COMMA) groups += mutableListOf<Token>() else groups.last() += t
    }
    return groups.map(::parseOperand)
}

private fun parseOperand(group: List<Token>): Operand {
    val kinds = group.map { it.kind }
    return when (kinds) {
        listOf(TokenKind.WORD) -> Operand.Plain(group[0].text)
        listOf(TokenKind.WORD, TokenKind.LPAREN, TokenKind.WORD, TokenKind.RPAREN) ->
            Operand.Mem(group[0].text, group[2].text)
        listOf(TokenKind.LPAREN, TokenKind.WORD, TokenKind.RPAREN) -> Operand.Mem(null, group[1].text)
        emptyList<TokenKind>() -> throw AsmException("missing operand")
        else -> throw AsmException("malformed operand `${group.joinToString("") { it.text }}`")
    }
}
