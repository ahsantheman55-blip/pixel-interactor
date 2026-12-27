package uk.pixelinteractor.app.music

import uk.pixelinteractor.app.store.MusicTaste

object MusicRecommender {
    data class Piece(val title: String, val composer: String, val mood: String, val era: String)

    private val starter = listOf(
        Piece("Clair de Lune", "Debussy", "calm", "impressionist"),
        Piece("Gymnopedie No. 1", "Satie", "calm", "modern"),
        Piece("Air on the G String", "Bach", "calm", "baroque"),
        Piece("Brandenburg Concerto No. 3", "Bach", "bright", "baroque"),
        Piece("Eine kleine Nachtmusik", "Mozart", "bright", "classical"),
        Piece("Piano Sonata in C, K. 545", "Mozart", "light", "classical"),
        Piece("Moonlight Sonata, first movement", "Beethoven", "solemn", "classical"),
        Piece("Symphony No. 6, Pastoral", "Beethoven", "calm", "classical"),
        Piece("Nocturne in E flat, Op. 9 No. 2", "Chopin", "romantic", "romantic"),
        Piece("Raindrop Prelude", "Chopin", "romantic", "romantic"),
        Piece("The Swan", "Saint-Saens", "calm", "romantic"),
        Piece("Morning Mood", "Grieg", "bright", "romantic"),
        Piece("Canon in D", "Pachelbel", "calm", "baroque"),
        Piece("Spring, The Four Seasons", "Vivaldi", "bright", "baroque"),
        Piece("New World Symphony, Largo", "Dvorak", "solemn", "romantic"),
        Piece("Pavane pour une infante defunte", "Ravel", "calm", "impressionist"),
        Piece("Salut d'Amour", "Elgar", "romantic", "romantic"),
        Piece("Nimrod", "Elgar", "solemn", "romantic"),
        Piece("The Lark Ascending", "Vaughan Williams", "calm", "modern"),
        Piece("Jesu, Joy of Man's Desiring", "Bach", "calm", "baroque")
    )

    fun recommend(request: String, taste: MusicTaste, count: Int = 5): List<Piece> {
        val words = request.lowercase()
        return starter.sortedByDescending { piece ->
            var score = 1
            if (words.contains(piece.mood)) score += 4
            if (words.contains(piece.era)) score += 3
            if (words.contains(piece.composer.lowercase())) score += 5
            taste.likes.forEach { like ->
                if (piece.mood.contains(like) || piece.composer.lowercase().contains(like) || piece.era.contains(like) || like.contains(piece.mood)) score += 3
            }
            taste.dislikes.forEach { dislike ->
                if (piece.mood.contains(dislike) || piece.composer.lowercase().contains(dislike) || dislike.contains(piece.mood)) score -= 6
            }
            score
        }.filter { piece ->
            taste.dislikes.none { dislike -> piece.composer.lowercase() == dislike || piece.mood == dislike }
        }.take(count.coerceIn(3, 7))
    }

    fun teachLike(taste: MusicTaste, phrase: String): MusicTaste {
        val token = phrase.lowercase().trim()
        if (token.isBlank()) return taste
        return taste.copy(likes = (taste.likes + token).distinct(), dislikes = taste.dislikes.filter { it != token })
    }

    fun teachDislike(taste: MusicTaste, phrase: String): MusicTaste {
        val token = phrase.lowercase().trim()
        if (token.isBlank()) return taste
        return taste.copy(dislikes = (taste.dislikes + token).distinct(), likes = taste.likes.filter { it != token })
    }

    fun spoken(pieces: List<Piece>): String {
        if (pieces.isEmpty()) return "I have no starter piece that fits yet. Tell me a mood or a composer you like."
        return pieces.mapIndexed { index, piece ->
            "${index + 1}. ${piece.title} by ${piece.composer}, ${piece.mood}, ${piece.era}."
        }.joinToString(" ")
    }
}
