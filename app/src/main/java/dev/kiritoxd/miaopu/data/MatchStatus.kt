package dev.kiritoxd.miaopu.data

internal fun isLiveStatus(statusCode: String?, status: String): Boolean = when (statusCode) {
    "LIVE", "ONGOING", "PROCESSING", "INPROGRESS" -> true
    else -> status.contains("进行") || status.contains("直播")
}

internal fun isTerminalStatus(statusCode: String?, status: String): Boolean = when (statusCode) {
    "COMPLETED", "CANCELLED" -> true
    else -> status.contains("结束") || status.contains("完赛") || status.contains("取消")
}

internal val MatchSummary.isLive: Boolean
    get() = isLiveStatus(statusCode, status)

internal val MatchSummary.isTerminal: Boolean
    get() = isTerminalStatus(statusCode, status)
