package dev.kiritoxd.miaopu.widget

import dev.kiritoxd.miaopu.data.EsportCatalog
import dev.kiritoxd.miaopu.data.FastTimeFormat
import dev.kiritoxd.miaopu.data.MatchSummary
import dev.kiritoxd.miaopu.data.Team
import dev.kiritoxd.miaopu.data.isLiveStatus
import dev.kiritoxd.miaopu.data.isTerminalStatus
import kotlinx.serialization.Serializable
import java.util.TimeZone

@Serializable
internal data class WidgetTeam(val name: String, val logoUrl: String?, val score: String?)

/** Only public schedule data is persisted; no account or comment data. */
@Serializable
internal data class WidgetMatch(
    val id: String,
    val businessId: String,
    val name: String,
    val competition: String,
    val status: String,
    val statusCode: String?,
    val startsAt: Long,
    val timeLabel: String,
    val teams: List<WidgetTeam>,
    val outBizType: String?,
    val outBizNo: String?,
    val uniqueKey: String,
) {
    val identity: String get() = uniqueKey.takeIf { it.isNotBlank() && it != id } ?: "$businessId:$id"
    val sportLabel: String get() = EsportCatalog.byBusinessId(businessId)?.shortTitle.orEmpty()
    val live: Boolean get() = isLiveStatus(statusCode, status)
    val terminal: Boolean get() = isTerminalStatus(statusCode, status)
    val hasRatings: Boolean get() = !outBizType.isNullOrBlank() && !outBizNo.isNullOrBlank()

    fun toModel() = MatchSummary(
        id = id,
        esport = requireNotNull(EsportCatalog.byBusinessId(businessId)),
        name = name,
        introduction = competition,
        status = status,
        statusCode = statusCode,
        startTimeMillis = startsAt,
        startTimeLabel = timeLabel,
        teams = teams.map { Team("", it.name, it.logoUrl, it.score, false) },
        outBizType = outBizType,
        outBizNo = outBizNo,
        uniqueKey = uniqueKey,
        scoreCountText = null,
        featuredPlayer = null,
    )
}

internal fun MatchSummary.toWidgetMatch() = WidgetMatch(
    id, esport.businessId, name, introduction, status, statusCode, startTimeMillis,
    startTimeLabel, teams.take(2).map { WidgetTeam(it.name, it.logoUrl, it.score) },
    outBizType, outBizNo, uniqueKey,
)

private val StartsAtAsc = Comparator<WidgetMatch> { a, b -> a.startsAt.compareTo(b.startsAt) }
private val StartsAtDesc = Comparator<WidgetMatch> { a, b -> b.startsAt.compareTo(a.startsAt) }

private const val HOUR_MILLIS = 60 * 60 * 1000L

/** Live first, then upcoming, then recent results. Old seasons never fill an empty card. */
internal fun selectWidgetMatches(matches: List<WidgetMatch>, now: Long, limit: Int = 3): List<WidgetMatch> {
    val maxResults = limit.coerceAtLeast(0)
    if (maxResults == 0 || matches.isEmpty()) return emptyList()

    val minStart = now - 48 * HOUR_MILLIS
    val maxStart = now + 7 * 24 * HOUR_MILLIS
    val minLiveStart = now - 12 * HOUR_MILLIS
    val seen = HashSet<String>(matches.size * 2)
    val live = ArrayList<WidgetMatch>()
    val next = ArrayList<WidgetMatch>()
    val recent = ArrayList<WidgetMatch>()

    for (match in matches) {
        val startsAt = match.startsAt
        if (startsAt < minStart || startsAt > maxStart) continue
        if (EsportCatalog.byBusinessId(match.businessId) == null) continue
        val isLive = match.live
        if (isLive && startsAt < minLiveStart) continue
        if (!seen.add(match.identity)) continue

        if (isLive) {
            live.add(match)
        } else if (match.terminal) {
            if (startsAt <= now) recent.add(match)
        } else if (startsAt >= now) {
            next.add(match)
        }
    }

    if (live.size > 1) live.sortWith(StartsAtAsc)
    if (next.size > 1) next.sortWith(StartsAtAsc)
    if (recent.size > 1) recent.sortWith(StartsAtDesc)

    val result = ArrayList<WidgetMatch>(minOf(maxResults, live.size + next.size + recent.size))
    for (m in live) {
        if (result.size >= maxResults) return result
        result.add(m)
    }
    for (m in next) {
        if (result.size >= maxResults) return result
        result.add(m)
    }
    for (m in recent) {
        if (result.size >= maxResults) return result
        result.add(m)
    }
    return result
}

/** Keep both sections before applying a display limit, so upcoming matches cannot crowd out history. */
internal fun selectWidgetScheduleMatches(
    matches: List<WidgetMatch>, now: Long, sectionLimit: Int = 3,
): List<WidgetMatch> {
    val limit = sectionLimit.coerceAtLeast(0)
    if (limit == 0 || matches.isEmpty()) return emptyList()

    val minStart = now - 48 * HOUR_MILLIS
    val maxStart = now + 7 * 24 * HOUR_MILLIS
    val minLiveStart = now - 12 * HOUR_MILLIS
    val seen = HashSet<String>(matches.size * 2)
    val live = ArrayList<WidgetMatch>()
    val next = ArrayList<WidgetMatch>()
    val recent = ArrayList<WidgetMatch>()

    for (match in matches) {
        val startsAt = match.startsAt
        if (startsAt < minStart || startsAt > maxStart) continue
        if (EsportCatalog.byBusinessId(match.businessId) == null) continue
        val isLive = match.live
        if (isLive && startsAt < minLiveStart) continue
        if (!seen.add(match.identity)) continue

        if (isLive) {
            live.add(match)
        } else if (match.terminal) {
            if (startsAt <= now) recent.add(match)
        } else if (startsAt >= now) {
            next.add(match)
        }
    }

    if (live.size > 1) live.sortWith(StartsAtAsc)
    if (next.size > 1) next.sortWith(StartsAtAsc)
    if (recent.size > 1) recent.sortWith(StartsAtDesc)

    val nonTerminalCount = minOf(limit, live.size + next.size)
    val terminalCount = minOf(limit, recent.size)
    val result = ArrayList<WidgetMatch>(nonTerminalCount + terminalCount)
    var addedActive = 0
    for (m in live) {
        if (addedActive >= limit) break
        result.add(m)
        addedActive++
    }
    for (m in next) {
        if (addedActive >= limit) break
        result.add(m)
        addedActive++
    }
    for (i in 0 until terminalCount) {
        result.add(recent[i])
    }
    return result
}

internal fun WidgetMatch.scoreLabel(): String = when {
    !live && !terminal -> "VS"
    teams.size == 2 -> "${teams[0].score?.takeIf(String::isNotBlank) ?: "—"} : ${teams[1].score?.takeIf(String::isNotBlank) ?: "—"}"
    else -> status.ifBlank { "暂无比分" }
}

internal fun WidgetMatch.dateTimeLabel(now: Long): String {
    if (startsAt <= 0L) return timeLabel.ifBlank { "时间待定" }
    val tz = TimeZone.getDefault()
    return if (FastTimeFormat.isSameLocalDay(startsAt, now, tz)) {
        FastTimeFormat.formatHHmm(startsAt, tz)
    } else {
        FastTimeFormat.formatMMddHHmm(startsAt, tz)
    }
}

/** Calendar days in the device timezone, including DST and month/year boundaries. */
internal fun WidgetMatch.startDayOffset(now: Long): Int {
    if (startsAt <= 0L) return 0
    val tz = TimeZone.getDefault()
    return (FastTimeFormat.localEpochDay(startsAt, tz) - FastTimeFormat.localEpochDay(now, tz)).toInt()
}

internal fun WidgetMatch.clockLabel(): String = if (startsAt > 0L) {
    FastTimeFormat.formatHHmm(startsAt)
} else {
    timeLabel.ifBlank { "待定" }
}
