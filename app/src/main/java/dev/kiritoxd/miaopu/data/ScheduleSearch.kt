package dev.kiritoxd.miaopu.data

private class SearchTerm(
    val value: String,
    val hasAsciiLetters: Boolean,
)

fun Schedule.searchSchedule(query: String, checkActive: () -> Unit = {}): Schedule {
    val terms = splitSearchTerms(query)
    if (terms.isEmpty()) return this

    val anchor = anchorMatchId
    var anchorRetained = false
    val filteredDays = ArrayList<ScheduleDay>(days.size)
    val remainingTerms = ArrayList<SearchTerm>(terms.size)

    for (day in days) {
        checkActive()
        remainingTerms.clear()
        for (term in terms) {
            if (!containsTerm(day.date, term) && !containsTerm(day.label, term)) {
                remainingTerms.add(term)
            }
        }
        val matched = if (remainingTerms.isEmpty()) {
            day.matches.also {
                for (match in it) {
                    checkActive()
                    if (anchor != null && match.id == anchor) anchorRetained = true
                }
            }
        } else {
            val out = ArrayList<MatchSummary>()
            for (match in day.matches) {
                checkActive()
                if (match.includesSearchTerms(remainingTerms)) {
                    out.add(match)
                    if (anchor != null && match.id == anchor) anchorRetained = true
                }
            }
            out
        }
        if (matched.isNotEmpty()) {
            filteredDays.add(if (matched === day.matches) day else day.copy(matches = matched))
        }
    }
    return copy(
        anchorMatchId = if (anchorRetained) anchor else null,
        days = filteredDays,
    )
}

private fun splitSearchTerms(query: String): List<SearchTerm> {
    val len = query.length
    var i = 0
    while (i < len && query[i].isWhitespace()) i++
    if (i == len) return emptyList()

    val terms = ArrayList<SearchTerm>(4)
    while (i < len) {
        val start = i
        var hasAsciiUpper = false
        var hasAsciiLetter = false
        while (i < len && !query[i].isWhitespace()) {
            val c = query[i]
            if (c in 'A'..'Z') {
                hasAsciiUpper = true
                hasAsciiLetter = true
            } else if (c in 'a'..'z') {
                hasAsciiLetter = true
            }
            i++
        }
        val raw = query.substring(start, i)
        val lowered = if (hasAsciiUpper) asciiLowercase(raw) else raw
        terms.add(SearchTerm(lowered, hasAsciiLetter))
        while (i < len && query[i].isWhitespace()) i++
    }
    return terms
}

private fun asciiLowercase(s: String): String {
    val chars = s.toCharArray()
    for (i in chars.indices) {
        val c = chars[i]
        if (c in 'A'..'Z') chars[i] = (c.code + 32).toChar()
    }
    return String(chars)
}

private fun containsTerm(haystack: String, term: SearchTerm): Boolean {
    val needle = term.value
    if (!term.hasAsciiLetters) {
        // Uses JVM/ART intrinsic String.indexOf directly when no ASCII case folding is needed.
        return haystack.indexOf(needle) >= 0
    }
    val nLen = needle.length
    val limit = haystack.length - nLen
    if (limit < 0) return false
    val firstLower = needle[0]
    val firstUpper = if (firstLower in 'a'..'z') (firstLower.code - 32).toChar() else firstLower
    var i = 0
    while (i <= limit) {
        val ch = haystack[i]
        if (ch == firstLower || ch == firstUpper) {
            var j = 1
            while (j < nLen) {
                var hc = haystack[i + j]
                if (hc in 'A'..'Z') hc = (hc.code + 32).toChar()
                if (hc != needle[j]) break
                j++
            }
            if (j == nLen) return true
        }
        i++
    }
    return false
}

private fun MatchSummary.includesSearchTerms(terms: List<SearchTerm>): Boolean {
    for (term in terms) {
        if (!matchesTerm(term)) return false
    }
    return true
}

private fun MatchSummary.matchesTerm(term: SearchTerm): Boolean {
    if (containsTerm(name, term)) return true
    if (containsTerm(introduction, term)) return true
    if (containsTerm(esport.title, term)) return true
    if (containsTerm(esport.shortTitle, term)) return true
    if (containsTerm(status, term)) return true
    for (team in teams) {
        if (containsTerm(team.name, term)) return true
        val description = team.description
        if (description != null && containsTerm(description, term)) return true
    }
    val player = featuredPlayer
    if (player != null && containsTerm(player.name, term)) return true
    return false
}
