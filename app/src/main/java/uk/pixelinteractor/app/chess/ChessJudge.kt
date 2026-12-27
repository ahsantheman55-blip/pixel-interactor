package uk.pixelinteractor.app.chess

object ChessJudge {
    fun oppositeCastling(game: PgnGame): Boolean {
        val whiteKing = game.moves.any { it.startsWith("O-O") && game.moves.indexOf(it) % 2 == 0 }
        // Bookkeeping from the move list: look at each side's castle.
        var white: String? = null
        var black: String? = null
        game.moves.forEachIndexed { index, move ->
            if (move.startsWith("O-O")) {
                if (index % 2 == 0) white = move.take(5) else black = move.take(5)
            }
        }
        return white != null && black != null && white != black
    }

    fun blackWon(game: PgnGame): Boolean = game.result.startsWith("0-1")

    fun longGame(game: PgnGame, minMoves: Int = 40): Boolean = game.moves.size >= minMoves

    fun rank(games: List<PgnGame>, wantBlackWin: Boolean, wantLong: Boolean, wantOpposite: Boolean): List<PgnGame> {
        return games.sortedByDescending { game ->
            var score = 0
            if (wantBlackWin && blackWon(game)) score += 5
            if (wantLong && longGame(game)) score += 3
            if (wantOpposite && oppositeCastling(game)) score += 4
            score += (game.moves.size / 20)
            score
        }
    }

    fun commentary(game: PgnGame, board: ChessBoard, pokerNotes: String): String {
        val material = board.materialScore()
        val tension = when {
            material >= 3 -> "White is ahead in material, so the tension is whether Black can complicate before the ending."
            material <= -3 -> "Black is ahead in material. The judgment is whether White still has initiative or only hope."
            else -> "Material is level. The interest is king safety, open lines, and who is asking the questions."
        }
        val quality = "Player quality is a judgment from the result, length, and how sharp the moves look, not a machine score."
        val poker = if (pokerNotes.contains("poker", true)) {
            " Your poker notes are in play: treat the position like a pot, count risk against reward, and do not chase a lost cause."
        } else ""
        val castle = if (oppositeCastling(game)) " The kings went to opposite sides, so both players accepted a race." else ""
        return "${game.white} against ${game.black}. ${game.opening.ifBlank { "Opening not named in the headers." }} $tension $quality$castle$poker ${board.describe()}"
    }

    fun judgeNovel(recorded: String, novel: String, boardAfterNovel: ChessBoard): String {
        val swing = boardAfterNovel.materialScore()
        return "The recorded move was $recorded. Your move $novel is legal bookkeeping if the board accepted it. Judgment: material balance is now $swing. A heavier engine or Grok can refine this, but Watson is judging the change, not only listing it."
    }
}
