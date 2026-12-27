package uk.pixelinteractor.app.chess

/**
 * Chessboard diagrams come from website text, such as a FEN string.
 * This does not read a photograph.
 */
object ChessDiagram {
    private val fen = Regex("""\b([rnbqkpRNBQKP1-8]{1,8}/){7}[rnbqkpRNBQKP1-8]{1,8}\s+[wb]\b""")

    fun findFen(text: String): String? = fen.find(text)?.value

    fun walk(fenText: String, commentary: Boolean): String {
        val board = fenText.substringBefore(" ")
        val ranks = board.split("/")
        if (ranks.size != 8) return "I found a chess diagram marker, but the ranks were incomplete."
        val spoken = ranks.mapIndexed { index, rank ->
            "Rank ${8 - index}: ${expand(rank)}."
        }
        val side = if (fenText.endsWith(" b") || fenText.contains(" b ")) "Black to move." else "White to move."
        val extra = if (commentary) " This is a walk through the website diagram, not a photograph." else ""
        return "Chessboard from the website. $side ${spoken.joinToString(" ")}$extra"
    }

    private fun expand(rank: String): String {
        val bits = mutableListOf<String>()
        var file = 0
        for (ch in rank) {
            if (ch.isDigit()) {
                file += ch - '0'
            } else {
                bits += "${pieceName(ch)} on ${'a' + file}"
                file++
            }
        }
        return if (bits.isEmpty()) "empty" else bits.joinToString(", ")
    }

    private fun pieceName(ch: Char): String {
        val colour = if (ch.isUpperCase()) "white" else "black"
        val name = when (ch.lowercaseChar()) {
            'k' -> "king"
            'q' -> "queen"
            'r' -> "rook"
            'b' -> "bishop"
            'n' -> "knight"
            else -> "pawn"
        }
        return "$colour $name"
    }
}
