package app.siteproof.domain.model

/**
 * Picks address suggestions from addresses the user has typed before.
 * Pure function: no Android types, unit-tested.
 */
object AddressSuggestions {

    const val MAX_MATCHES = 5
    const val MAX_RECENT_WHEN_EMPTY = 3

    private val SEPARATORS = Regex("[\\s,]+")

    /**
     * [recent] is most-recent first. With a blank [query], returns the few most
     * recent addresses. Otherwise every word of the query must appear in the
     * address (any case); addresses starting with the query rank first, then
     * those where a word starts with the first query word, then the rest. An
     * address identical to the query is left out: there is nothing to pick.
     */
    fun match(recent: List<String>, query: String): List<String> {
        val unique = recent.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        val q = query.trim()
        if (q.isEmpty()) return unique.take(MAX_RECENT_WHEN_EMPTY)

        val words = q.lowercase().split(SEPARATORS).filter { it.isNotEmpty() }
        if (words.isEmpty()) return unique.take(MAX_RECENT_WHEN_EMPTY)

        return unique
            .filter { candidate ->
                val lower = candidate.lowercase()
                !lower.equals(q.lowercase()) && words.all { lower.contains(it) }
            }
            .sortedBy { candidate -> rank(candidate.lowercase(), q.lowercase(), words.first()) } // stable: keeps recency within a rank
            .take(MAX_MATCHES)
    }

    private fun rank(candidate: String, query: String, firstWord: String): Int = when {
        candidate.startsWith(query) -> 0
        candidate.split(SEPARATORS).any { it.startsWith(firstWord) } -> 1
        else -> 2
    }
}
