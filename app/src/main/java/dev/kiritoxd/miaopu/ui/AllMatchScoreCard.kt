package dev.kiritoxd.miaopu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kiritoxd.miaopu.data.Esport
import dev.kiritoxd.miaopu.data.matchdetail.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AllMatchScoreCard(scores: MatchAllScores, game: Esport) {
    if (!scores.hasScores) return
    val surfaceColor = MiuixTheme.colorScheme.surface
    val dark = remember(surfaceColor) { surfaceColor.luminance() < 0.5f }
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), cornerRadius = 18.dp,
        insideMargin = PaddingValues(12.dp)) {
        Text("全场评分", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        scores.teams.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                ScoreTeamHeading(pair.first(), false)
                pair.getOrNull(1)?.let { ScoreTeamHeading(it, true) }
            }
            repeat(pair.maxOf { it.players.size }) { index ->
                val left = pair.first().players.getOrNull(index)
                val right = pair.getOrNull(1)?.players?.getOrNull(index)
                // A shared glyph must not imply matching lanes when rosters are incomplete or uneven.
                val position = when {
                    left == null -> right?.position
                    right == null -> left.position
                    else -> left.position?.takeIf { it == right.position }
                }
                if (index > 0) Box(Modifier.fillMaxWidth().height(0.5.dp)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)))
                Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScorePlayer(left, false, dark, Modifier.weight(1f))
                    Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                        if (position != null) PlayerPositionIcon(position, game)
                        else Text("Ⅰ", fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    ScorePlayer(right, true, dark, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ScoreTeamHeading(team: ScoredTeam, right: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!right && team.logoUrl != null) AsyncImage(team.logoUrl, null, Modifier.size(22.dp))
        Text(team.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (right && team.logoUrl != null) AsyncImage(team.logoUrl, null, Modifier.size(22.dp))
    }
}

@Composable
private fun ScorePlayer(player: PlayerAllScore?, right: Boolean, dark: Boolean, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (right) ScoreBadge(player, dark)
        Text(player?.name.orEmpty(), Modifier.weight(1f), fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (right) TextAlign.End else TextAlign.Start)
        if (!right) ScoreBadge(player, dark)
    }
}

private val ScoreBadgeShape = RoundedCornerShape(6.dp)

@Composable
private fun ScoreBadge(player: PlayerAllScore?, dark: Boolean) {
    val hex = if (dark) player?.nightColor else player?.dayColor
    val color = parseHexColorOrNull(hex)
        ?: if ((player?.score?.toDoubleOrNull() ?: 0.0) >= 6.0) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary
    Box(Modifier.width(44.dp).background(color.copy(alpha = if (player == null) 0f else 0.1f), ScoreBadgeShape)
        .padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
        Text(player?.score.orEmpty(), color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun parseHexColorOrNull(hex: String?): Color? {
    if (hex == null || hex.length != 7 || hex[0] != '#') return null
    var rgb = 0
    for (i in 1..6) {
        val digit = when (val c = hex[i]) {
            in '0'..'9' -> c.code - '0'.code
            in 'a'..'f' -> c.code - 'a'.code + 10
            in 'A'..'F' -> c.code - 'A'.code + 10
            else -> return null
        }
        rgb = (rgb shl 4) or digit
    }
    return Color(rgb or -0x1000000)
}
