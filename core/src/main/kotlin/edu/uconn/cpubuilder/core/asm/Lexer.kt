package edu.uconn.cpubuilder.core.asm

internal class AsmException(override val message: String) : Exception(message)

internal enum class TokenKind { WORD, COMMA, LPAREN, RPAREN, COLON }

internal data class Token(val kind: TokenKind, val text: String, val start: Int)

private fun isCharLiteralAt(line: String, i: Int) =
    line[i] == '\'' && i + 2 < line.length && line[i + 2] == '\''

internal fun tokenize(line: String): List<Token> {
    val tokens = mutableListOf<Token>()
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '#' -> break
            c.isWhitespace() -> i++
            c == ',' -> tokens += Token(TokenKind.COMMA, ",", i++)
            c == '(' -> tokens += Token(TokenKind.LPAREN, "(", i++)
            c == ')' -> tokens += Token(TokenKind.RPAREN, ")", i++)
            c == ':' -> tokens += Token(TokenKind.COLON, ":", i++)
            else -> {
                val start = i
                if (isCharLiteralAt(line, i)) {
                    i += 3
                } else {
                    while (i < line.length && line[i] !in " \t,():#") i++
                }
                tokens += Token(TokenKind.WORD, line.substring(start, i), start)
            }
        }
    }
    return tokens
}
