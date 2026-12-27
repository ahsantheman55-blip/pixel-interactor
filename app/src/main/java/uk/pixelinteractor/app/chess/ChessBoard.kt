package uk.pixelinteractor.app.chess

class ChessBoard {
    private val squares = Array(64) { '.' }
    var whiteToMove: Boolean = true
        private set
    private val history = mutableListOf<String>()

    init {
        reset()
    }

    fun reset() {
        val start = "rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR"
        for (i in 0 until 64) squares[i] = start[i]
        whiteToMove = true
        history.clear()
    }

    fun snapshot(): String = squares.joinToString("") + if (whiteToMove) " w" else " b"

    fun restore(snap: String) {
        val body = snap.substringBefore(" ")
        for (i in 0 until 64) squares[i] = body.getOrElse(i) { '.' }
        whiteToMove = snap.endsWith(" w")
    }

    fun applySan(san: String): Boolean {
        val clean = san.replace("+", "").replace("#", "").replace("!", "").replace("?", "").trim()
        if (clean == "O-O" || clean == "0-0") return castle(kingSide = true)
        if (clean == "O-O-O" || clean == "0-0-0") return castle(kingSide = false)
        val dest = Regex("[a-h][1-8]").findAll(clean).lastOrNull()?.value ?: return false
        val to = square(dest)
        val pieceChar = when {
            clean.startsWith("K") -> if (whiteToMove) 'K' else 'k'
            clean.startsWith("Q") -> if (whiteToMove) 'Q' else 'q'
            clean.startsWith("R") -> if (whiteToMove) 'R' else 'r'
            clean.startsWith("B") -> if (whiteToMove) 'B' else 'b'
            clean.startsWith("N") -> if (whiteToMove) 'N' else 'n'
            else -> if (whiteToMove) 'P' else 'p'
        }
        val from = findFrom(pieceChar, to, clean) ?: return false
        squares[to] = if (clean.contains("=")) {
            val promo = clean.substringAfter("=").firstOrNull() ?: 'Q'
            if (whiteToMove) promo.uppercaseChar() else promo.lowercaseChar()
        } else squares[from]
        squares[from] = '.'
        history += clean
        whiteToMove = !whiteToMove
        return true
    }

    fun describe(): String {
        val white = squares.count { it.isUpperCase() }
        val black = squares.count { it.isLowerCase() }
        val wk = squares.indexOf('K')
        val bk = squares.indexOf('k')
        return "Material count: White $white, Black $black. White king on ${name(wk)}, Black king on ${name(bk)}. ${if (whiteToMove) "White" else "Black"} to move."
    }

    fun materialScore(): Int {
        val value = mapOf('P' to 1, 'N' to 3, 'B' to 3, 'R' to 5, 'Q' to 9, 'K' to 0)
        return squares.sumOf { piece ->
            val v = value[piece.uppercaseChar()] ?: 0
            when {
                piece.isUpperCase() -> v
                piece.isLowerCase() -> -v
                else -> 0
            }
        }
    }

    private fun castle(kingSide: Boolean): Boolean {
        val rank = if (whiteToMove) 7 else 0
        val kingFrom = rank * 8 + 4
        val kingTo = rank * 8 + if (kingSide) 6 else 2
        val rookFrom = rank * 8 + if (kingSide) 7 else 0
        val rookTo = rank * 8 + if (kingSide) 5 else 3
        val king = if (whiteToMove) 'K' else 'k'
        val rook = if (whiteToMove) 'R' else 'r'
        if (squares[kingFrom] != king || squares[rookFrom] != rook) return false
        squares[kingTo] = king
        squares[kingFrom] = '.'
        squares[rookTo] = rook
        squares[rookFrom] = '.'
        history += if (kingSide) "O-O" else "O-O-O"
        whiteToMove = !whiteToMove
        return true
    }

    private fun findFrom(piece: Char, to: Int, san: String): Int? {
        val fileHint = san.dropLastWhile { !it.isDigit() }.firstOrNull { it in 'a'..'h' && san.indexOf(it) < san.length - 2 }
        val candidates = squares.indices.filter { squares[it] == piece && canReach(piece, it, to) }
        if (fileHint != null && fileHint in 'a'..'h') {
            candidates.firstOrNull { it % 8 == fileHint - 'a' }?.let { return it }
        }
        return candidates.firstOrNull()
    }

    private fun canReach(piece: Char, from: Int, to: Int): Boolean {
        val df = (to % 8) - (from % 8)
        val dr = (to / 8) - (from / 8)
        return when (piece.uppercaseChar()) {
            'N' -> (kotlin.math.abs(df) == 1 && kotlin.math.abs(dr) == 2) || (kotlin.math.abs(df) == 2 && kotlin.math.abs(dr) == 1)
            'K' -> kotlin.math.abs(df) <= 1 && kotlin.math.abs(dr) <= 1
            'P' -> {
                val dir = if (piece.isUpperCase()) -1 else 1
                (df == 0 && dr == dir && squares[to] == '.') ||
                    (df == 0 && dr == 2 * dir && squares[to] == '.') ||
                    (kotlin.math.abs(df) == 1 && dr == dir)
            }
            'B' -> kotlin.math.abs(df) == kotlin.math.abs(dr)
            'R' -> df == 0 || dr == 0
            'Q' -> df == 0 || dr == 0 || kotlin.math.abs(df) == kotlin.math.abs(dr)
            else -> false
        }
    }

    private fun square(name: String): Int {
        val file = name[0] - 'a'
        val rank = 8 - (name[1] - '0')
        return rank * 8 + file
    }

    private fun name(index: Int): String {
        if (index !in 0..63) return "unknown"
        return "${'a' + index % 8}${8 - index / 8}"
    }
}
