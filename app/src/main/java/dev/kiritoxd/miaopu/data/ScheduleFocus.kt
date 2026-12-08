package dev.kiritoxd.miaopu.data

import java.util.TreeMap

private class DayAccumulator(
    var label: String,
    val matches: ArrayList<MatchSummary>,
    val seenIdentities: HashSet<String>,
)

/** Merges schedules by date and chronological match order while retaining each match's esport. */
fun mergeSchedules(schedules: Iterable<Schedule>): Schedule {
    val byDate = TreeMap<String, DayAccumulator>()
    for (schedule in schedules) {
        for (day in schedule.days) {
            var acc = byDate[day.date]
            if (acc == null) {
                val initialCapacity = day.matches.size.coerceAtLeast(4)
                acc = DayAccumulator(
                    label = day.label,
                    matches = ArrayList(initialCapacity),
                    seenIdentities = HashSet(initialCapacity * 2),
                )
                byDate[day.date] = acc
            } else if (acc.label.isBlank() && day.label.isNotBlank()) {
                acc.label = day.label
            }
            for (match in day.matches) {
                if (acc.seenIdentities.add(match.scheduleIdentity)) {
                    acc.matches.add(match)
                }
            }
        }
    }

    val days = ArrayList<ScheduleDay>(byDate.size)
    for ((date, acc) in byDate) {
        if (acc.matches.size > 1) {
            acc.matches.sortWith(matchTimeOrder)
        }
        days.add(
            ScheduleDay(
                date = date,
                label = acc.label.ifBlank { date },
                matches = acc.matches,
            ),
        )
    }

    return Schedule(anchorMatchId = null, days = days)
}

/**
 * Builds the home feed from the five-day local-date window centered on today.
 * Every match from two days ago through two days ahead is retained.
 */
fun Schedule.homeWindowAround(nowMillis: Long): Schedule {
    if (days.isEmpty()) return this

    val visibleDateKeys = FastTimeFormat.dateKeysAround(nowMillis, daysBefore = 2, daysAfter = 2)
    val visibleDays = ArrayList<ScheduleDay>(minOf(days.size, visibleDateKeys.size))
    for (day in days) {
        if (day.date in visibleDateKeys) visibleDays.add(day)
    }
    if (visibleDays.isEmpty()) return copy(anchorMatchId = null, days = emptyList())

    val visibleSchedule = copy(days = visibleDays)
    return copy(
        anchorMatchId = visibleSchedule.focusMatchId(nowMillis),
        days = visibleDays,
    )
}

/** Returns the list index two matches before the live or next match so recent context remains above it. */
fun Schedule.focusInitialItemIndex(nowMillis: Long, previousMatchCount: Int = 2): Int {
    if (days.isEmpty()) return 0

    val focusMatch = focusMatch(nowMillis) ?: return 0
    val retainedPreviousCount = previousMatchCount.coerceAtLeast(0)
    val previousMatchIndices = ArrayDeque<Int>(retainedPreviousCount + 1)
    var itemIndex = 0

    for (day in days) {
        itemIndex += 1 // Date header.
        for (match in day.matches) {
            if (match.id == focusMatch.id && match.esport == focusMatch.esport) {
                return if (retainedPreviousCount == 0) {
                    itemIndex
                } else {
                    previousMatchIndices.firstOrNull() ?: 0
                }
            }
            if (retainedPreviousCount > 0) {
                previousMatchIndices.addLast(itemIndex)
                if (previousMatchIndices.size > retainedPreviousCount) {
                    previousMatchIndices.removeFirst()
                }
            }
            itemIndex += 1
        }
    }

    return 0
}

/** Uses today's schedule day first, then the current/next match day when today has no entry. */
fun Schedule.fullScheduleInitialDayIndex(nowMillis: Long): Int {
    if (days.isEmpty()) return 0
    val todayKey = FastTimeFormat.formatYyyyMmDd(nowMillis)
    val todayIndex = days.indexOfFirst { it.date == todayKey }
    if (todayIndex >= 0) return todayIndex

    val focusId = focusMatchId(nowMillis)
    return days.indexOfFirst { day -> day.matches.any { it.id == focusId } }
        .takeIf { it >= 0 }
        ?: days.indexOfLast { it.date < todayKey }.takeIf { it >= 0 }
        ?: days.indexOfFirst { it.date > todayKey }.takeIf { it >= 0 }
        ?: 0
}

/** Selects the live, next, API-anchored, or latest match without trimming schedule days. */
fun Schedule.focusMatchId(nowMillis: Long): String? = focusMatch(nowMillis)?.id

private fun Schedule.focusMatch(nowMillis: Long): MatchSummary? {
    val anchor = anchorMatchId
    var bestLive: MatchSummary? = null
    var bestUpcoming: MatchSummary? = null
    var anchorMatch: MatchSummary? = null
    var bestNonTerminal: MatchSummary? = null
    var latestMatch: MatchSummary? = null

    for (day in days) {
        for (match in day.matches) {
            if (match.isLive) {
                if (bestLive == null || matchTimeOrder.compare(match, bestLive) < 0) {
                    bestLive = match
                }
            }
            val terminal = match.isTerminal
            if (!terminal) {
                if (match.startTimeMillis >= nowMillis) {
                    if (bestUpcoming == null || matchTimeOrder.compare(match, bestUpcoming) < 0) {
                        bestUpcoming = match
                    }
                }
                if (bestNonTerminal == null || matchTimeOrder.compare(match, bestNonTerminal) < 0) {
                    bestNonTerminal = match
                }
            }
            if (anchorMatch == null && anchor != null && match.id == anchor) {
                anchorMatch = match
            }
            if (latestMatch == null || matchTimeOrder.compare(match, latestMatch) > 0) {
                latestMatch = match
            }
        }
    }

    return bestLive ?: bestUpcoming ?: anchorMatch ?: bestNonTerminal ?: latestMatch
}

private val matchTimeOrder = Comparator<MatchSummary> { a, b ->
    val timeA = if (a.startTimeMillis > 0L) a.startTimeMillis else Long.MAX_VALUE
    val timeB = if (b.startTimeMillis > 0L) b.startTimeMillis else Long.MAX_VALUE
    var cmp = timeA.compareTo(timeB)
    if (cmp != 0) return@Comparator cmp
    cmp = a.esport.ordinal.compareTo(b.esport.ordinal)
    if (cmp != 0) return@Comparator cmp
    a.id.compareTo(b.id)
}

private val MatchSummary.scheduleIdentity: String
    get() = uniqueKey.takeIf { it.isNotBlank() && it != id }
        ?: "${esport.businessId}:$id"
