package dev.kiritoxd.miaopu.data.matchdetail

import androidx.compose.runtime.Immutable
import dev.kiritoxd.miaopu.data.AdapterResult
import dev.kiritoxd.miaopu.data.FastJsonReader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONException

@Immutable
internal data class MatchLiveScore(
    val matchId: String,
    val status: String,
    val statusText: String?,
    val homeTeamId: String?,
    val awayTeamId: String?,
    val homeScore: String?,
    val awayScore: String?,
    val currentMap: String?,
    val currentScore: String?,
    val pollMillis: Long,
)

internal fun parseMatchLiveScore(body: String, expectedMatchId: String): MatchLiveScore {
    val reader = FastJsonReader(body)
    var success = false
    var hasResult = false
    var matchId: String? = null
    var status: String? = null
    var statusShowText: String? = null
    var statusDesc: String? = null
    var homeTeamId: String? = null
    var awayTeamId: String? = null
    var homeScore: String? = null
    var awayScore: String? = null
    var currentPeriodDesc: String? = null
    var currentPeriodScoreDesc: String? = null
    var pollTime = 30_000L

    reader.readObject { key ->
        when (key) {
            "success" -> success = reader.nextBoolean(false)
            "result" -> {
                hasResult = reader.readObjectOrNull { rk ->
                    when (rk) {
                        "matchId" -> matchId = reader.nextTrimmedStringOrNull()
                        "matchStatus" -> status = reader.nextTrimmedStringOrNull()
                        "matchStatusShowText" -> statusShowText = reader.nextTrimmedStringOrNull()
                        "matchStatusDesc" -> statusDesc = reader.nextTrimmedStringOrNull()
                        "currentPeriodDesc" -> currentPeriodDesc = reader.nextTrimmedStringOrNull()
                        "currentPeriodScoreDesc" -> currentPeriodScoreDesc = reader.nextTrimmedStringOrNull()
                        "pollTime" -> pollTime = reader.nextLongOrNull() ?: 30_000L
                        "againstMatchBaseInfo" -> {
                            reader.readObjectOrNull { tk ->
                                when (tk) {
                                    "homeTeamId" -> homeTeamId = reader.nextTrimmedStringOrNull()
                                    "awayTeamId" -> awayTeamId = reader.nextTrimmedStringOrNull()
                                    "homeScore" -> homeScore = reader.nextTrimmedStringOrNull()
                                    "awayScore" -> awayScore = reader.nextTrimmedStringOrNull()
                                    else -> reader.skipValue()
                                }
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
            }
            else -> reader.skipValue()
        }
    }
    check(success) { "实时比分暂时不可用" }
    if (!hasResult) throw JSONException("No value for result")
    check(matchId == expectedMatchId) { "实时比分与当前比赛不匹配" }
    val resolvedStatus = status ?: error("实时比分缺少比赛状态")
    val playing = resolvedStatus == "INPROGRESS"
    return MatchLiveScore(
        matchId = expectedMatchId,
        status = resolvedStatus,
        statusText = statusShowText ?: statusDesc,
        homeTeamId = homeTeamId,
        awayTeamId = awayTeamId,
        homeScore = homeScore.takeUnless { resolvedStatus == "NOTSTARTED" },
        awayScore = awayScore.takeUnless { resolvedStatus == "NOTSTARTED" },
        currentMap = currentPeriodDesc.takeIf { playing },
        currentScore = currentPeriodScoreDesc?.removePrefix("当前比分")?.trim()
            ?.takeIf { playing && it.isNotBlank() },
        pollMillis = pollTime.coerceIn(5_000L, 60_000L),
    )
}

/** The page owns cancellation; a failed refresh hides stale live data and retries more slowly. */
internal suspend fun pollMatchLiveScore(
    load: suspend (polling: Boolean) -> AdapterResult<MatchLiveScore>,
    publish: (MatchLiveScore?) -> Unit,
    wait: suspend (Long) -> Unit = { delay(it) },
) {
    var polling = false
    while (true) {
        currentCoroutineContext().ensureActive()
        val score = load(polling).data
        currentCoroutineContext().ensureActive()
        publish(score)
        if (score?.status == "COMPLETED") return
        wait(score?.pollMillis ?: 15_000L)
        polling = true
    }
}
