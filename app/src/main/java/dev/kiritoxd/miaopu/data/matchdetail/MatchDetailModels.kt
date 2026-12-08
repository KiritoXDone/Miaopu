package dev.kiritoxd.miaopu.data.matchdetail

import androidx.compose.runtime.Immutable

/** Public match statistics preserve the provider's labels and display values. */
@Immutable
data class MatchStats(val maps: List<StatsMap>, val defaultMapId: String?, val teams: List<StatsTeam>)
@Immutable
data class StatsMap(val id: String, val name: String)
@Immutable
data class StatsCell(val text: String, val imageUrl: String? = null)
@Immutable
data class StatsTeam(
    val name: String,
    val logoUrl: String?,
    val score: String?,
    val columns: List<String>,
    val players: List<List<StatsCell>>,
)
@Immutable
data class MatchAllScores(val teams: List<ScoredTeam>) {
    val hasScores: Boolean = run {
        for (team in teams) {
            for (player in team.players) {
                val score = player.score.toDoubleOrNull()
                if (score != null && score.isFinite() && score > 0.0 && score <= 10.0) return@run true
            }
        }
        false
    }
}
@Immutable
data class ScoredTeam(val name: String, val logoUrl: String?, val players: List<PlayerAllScore>)
@Immutable
data class PlayerAllScore(
    val name: String,
    val score: String,
    val dayColor: String?,
    val nightColor: String?,
    val position: PlayerPosition? = null,
    val isSubstitute: Boolean = false,
)

/** LOL and KOG use these lane codes in the public player-score response. */
enum class PlayerPosition { TOP, JUN, MID, BOT, SUP }
