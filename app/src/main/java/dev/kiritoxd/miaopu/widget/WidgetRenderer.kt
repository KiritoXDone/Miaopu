package dev.kiritoxd.miaopu.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import dev.kiritoxd.miaopu.R
import dev.kiritoxd.miaopu.data.FastTimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.TimeZone
import kotlin.math.roundToInt

internal object WidgetRenderer {
    private val renderMutex = Mutex()
    fun ids(context: Context): List<Pair<Int, Boolean>> {
        val manager = AppWidgetManager.getInstance(context)
        return listOf(MatchWidgetProvider::class.java to false, ScheduleWidgetProvider::class.java to true)
            .flatMap { (provider, wide) ->
                manager.getAppWidgetIds(ComponentName(context, provider)).map { it to wide }
            }
    }

    suspend fun renderAll(context: Context): List<WidgetMatch> = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            val widgets = ids(context)
            if (widgets.isEmpty()) return@withLock emptyList()
            val now = System.currentTimeMillis()
            val state = WidgetScheduleStore(context).state(now)
            val refreshStatus = WidgetRefreshService.status(context)
            val manager = AppWidgetManager.getInstance(context)
            widgets.forEach { (id, wide) ->
                val options = manager.getAppWidgetOptions(id)
                val largeFont = context.resources.configuration.fontScale > 1.3f
                val views = responsiveWidgetViews(options, wide) { width, height ->
                    create(context, id, wide, state, now, height, largeFont, refreshStatus, width)
                }
                manager.updateAppWidget(id, views)
            }
            state.matches
        }
    }

    internal fun create(
        context: Context, id: Int, wide: Boolean, state: WidgetScheduleState, now: Long,
        height: Int = 180, largeFont: Boolean = false, refreshStatus: WidgetRefreshStatus = WidgetRefreshStatus.IDLE,
        width: Int = if (wide) 340 else 170,
    ): RemoteViews {
        val contentHeight = if (wide) height else minOf(width, height)
        val compact = contentHeight < 155 || largeFont
        val layout = when {
            wide && compact -> R.layout.widget_schedule_compact
            wide -> R.layout.widget_schedule
            compact -> R.layout.widget_match_compact
            else -> R.layout.widget_match
        }
        val views = RemoteViews(context.packageName, layout)
        if (!wide) {
            val density = context.resources.displayMetrics.density
            val horizontal = ((width - contentHeight) * density).roundToInt().coerceAtLeast(0)
            val vertical = ((height - contentHeight) * density).roundToInt().coerceAtLeast(0)
            views.setViewPadding(R.id.widget_host, horizontal / 2, vertical / 2,
                horizontal - horizontal / 2, vertical - vertical / 2)
        }
        val openSchedule = WidgetIntents.open(context, id)
        val featuredMatch = if (wide) null else state.matches.firstOrNull()
        val openDetails = featuredMatch?.let { WidgetIntents.open(context, id, it) } ?: openSchedule
        views.setOnClickPendingIntent(R.id.widget_root, openSchedule)
        views.setOnClickPendingIntent(R.id.widget_open, openDetails)
        views.setOnClickPendingIntent(R.id.widget_refresh, WidgetIntents.refresh(context, id))
        views.setViewVisibility(R.id.widget_open, if (largeFont) View.GONE else View.VISIBLE)
        val refreshing = refreshStatus == WidgetRefreshStatus.RUNNING
        views.setContentDescription(R.id.widget_refresh, if (refreshing) "正在刷新赛程" else "刷新赛程")
        val timeZone = TimeZone.getDefault()
        val logoStore = WidgetLogoStore(context)
        val updated = if (state.updatedAt > 0) {
            if (now - state.updatedAt > DAY) {
                FastTimeFormat.formatMMddHHmm(state.updatedAt, timeZone)
            } else {
                FastTimeFormat.formatHHmm(state.updatedAt, timeZone)
            }
        } else ""
        val network = context.getSystemService(ConnectivityManager::class.java)
        val online = network.getNetworkCapabilities(network.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val stale = state.failed || !online || state.updatedAt > 0 && now - state.updatedAt >= 30 * 60_000L
        val footer = widgetFooterText(refreshStatus, state.failed, online, stale, updated,
            sportLabel = featuredMatch?.sportLabel)
        views.setTextViewText(R.id.widget_footer, footer)
        views.setContentDescription(R.id.widget_footer, if (stale) "$footer，显示上次获取的赛程，更新时间 $updated" else footer)
        val empty = state.matches.isEmpty()
        views.setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_empty, when {
            !online && !state.hasFetched -> if (contentHeight < 135) "等待联网" else "等待网络连接"
            refreshing -> if (contentHeight < 135) "加载中" else "正在加载赛程"
            refreshStatus == WidgetRefreshStatus.WAITING -> "等待刷新赛程"
            refreshStatus == WidgetRefreshStatus.FAILED || state.failed -> if (contentHeight < 135) "获取失败" else "暂时无法获取赛程"
            !state.hasFetched -> if (contentHeight < 135) "加载中" else "正在加载赛程"
            else -> if (contentHeight < 135) "暂无比赛" else "近期暂无比赛"
        })
        views.setInt(R.id.widget_empty, "setMaxLines", 3)
        if (wide) {
            views.setTextViewText(R.id.widget_date, FastTimeFormat.formatMMddEnDash(now, timeZone))
            views.setViewVisibility(R.id.widget_date, if (largeFont) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_rows, if (empty) View.GONE else View.VISIBLE)
            views.removeAllViews(R.id.widget_rows)
            val rowCount = if (contentHeight < 130 || largeFont && contentHeight < 175) 1 else if (compact) 2 else 3
            if (!empty && WidgetScheduleLayout.hasTwoColumns(context, width, compact)) {
                val columns = RemoteViews(context.packageName, R.layout.widget_schedule_columns)
                fun bindColumn(rowsId: Int, emptyId: Int, matches: List<WidgetMatch>) {
                    columns.setViewVisibility(rowsId, if (matches.isEmpty()) View.GONE else View.VISIBLE)
                    columns.setViewVisibility(emptyId, if (matches.isEmpty()) View.VISIBLE else View.GONE)
                    columns.removeAllViews(rowsId)
                    matches.take(rowCount).forEach { match ->
                        columns.addView(rowsId, row(context, id, match, now, largeFont, logoStore))
                    }
                    if (matches.isNotEmpty()) repeat((rowCount - matches.size).coerceAtLeast(0)) {
                        // Keep opposing rows aligned when one section has fewer matches.
                        columns.addView(rowsId, RemoteViews(context.packageName, R.layout.widget_schedule_row).apply {
                            setViewVisibility(R.id.widget_row, View.INVISIBLE)
                        })
                    }
                }
                bindColumn(R.id.widget_history_rows, R.id.widget_history_empty, state.matches.filter(WidgetMatch::terminal))
                bindColumn(R.id.widget_recent_rows, R.id.widget_recent_empty, state.matches.filterNot(WidgetMatch::terminal))
                views.addView(R.id.widget_rows, columns)
            } else {
                state.matches.take(rowCount).forEach { match ->
                    views.addView(R.id.widget_rows, row(context, id, match, now, largeFont, logoStore))
                }
            }
        } else {
            if (compact) {
                views.setViewVisibility(R.id.widget_logo_container_0, if (contentHeight < 155) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_logo_container_1, if (contentHeight < 155) View.GONE else View.VISIBLE)
            }
            views.setViewVisibility(R.id.widget_match_content, if (empty) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_status, if (empty) View.INVISIBLE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_competition, if (empty || contentHeight < 155 || largeFont) View.GONE else View.VISIBLE)
            featuredMatch?.let { match ->
                views.setTextViewText(R.id.widget_status, if (match.live) "● ${match.status}" else if (match.terminal) match.status else FastTimeFormat.formatMMddHHmm(match.startsAt, timeZone))
                views.textColor(context, R.id.widget_status, if (match.live) R.color.widget_accent else R.color.widget_secondary)
                views.setTextViewText(R.id.widget_competition, match.competition.ifBlank { match.name })
                val score = match.scoreLabel()
                views.setTextViewText(R.id.widget_score, score)
                views.setTextViewTextSize(R.id.widget_score, TypedValue.COMPLEX_UNIT_SP, if (compact || score.length > 6) 18f else 24f)
                bindTeams(views, match, false, logoStore)
                views.setOnClickPendingIntent(R.id.widget_match_content, openDetails)
                views.setOnClickPendingIntent(R.id.widget_status, openDetails)
                views.setOnClickPendingIntent(R.id.widget_competition, openDetails)
                views.setContentDescription(R.id.widget_match_content, description(match, now, score))
            }
        }
        return views
    }

    private fun row(context: Context, id: Int, match: WidgetMatch, now: Long, largeFont: Boolean, logoStore: WidgetLogoStore): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_schedule_row)
        views.setTextViewText(R.id.widget_row_status, when {
            match.live -> if (largeFont) match.status else "● ${match.status}"
            match.terminal -> match.status
            else -> match.widgetTime(now)
        })
        views.textColor(context, R.id.widget_row_status, if (match.live) R.color.widget_accent else R.color.widget_text)
        views.setTextViewText(R.id.widget_row_sport, match.sportLabel)
        val score = match.scoreLabel()
        views.setTextViewText(R.id.widget_row_score, score)
        if (score.length > 6) views.setTextViewTextSize(R.id.widget_row_score, TypedValue.COMPLEX_UNIT_SP, 12f)
        bindTeams(views, match, true, logoStore)
        views.setContentDescription(R.id.widget_row, description(match, now, score))
        views.setOnClickPendingIntent(R.id.widget_row, WidgetIntents.open(context, id, match))
        return views
    }

    private fun WidgetMatch.widgetTime(now: Long): CharSequence {
        val time = clockLabel()
        val days = startDayOffset(now)
        val suffix = if (days > 0) "+$days" else if (days < 0) days.toString() else ""
        return SpannableString(time + suffix).apply {
            if (suffix.isNotEmpty()) {
                setSpan(SuperscriptSpan(), time.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(0.65f), time.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun bindTeams(views: RemoteViews, match: WidgetMatch, wide: Boolean, store: WidgetLogoStore) {
        val logos = if (wide) WIDE_LOGOS else COMPACT_LOGOS
        val names = if (wide) WIDE_NAMES else COMPACT_NAMES
        val fallbacks = if (wide) WIDE_FALLBACKS else COMPACT_FALLBACKS
        repeat(2) { index ->
            val team = match.teams.getOrNull(index)
            val name = team?.name?.takeIf(String::isNotBlank) ?: if (index == 0) match.name.ifBlank { "待定" } else "待定"
            val bitmap = store.cached(team?.logoUrl)
            views.setTextViewText(names[index], name)
            views.setTextViewText(fallbacks[index], name.take(1))
            views.setViewVisibility(fallbacks[index], if (bitmap == null) View.VISIBLE else View.GONE)
            views.setViewVisibility(logos[index], if (bitmap == null) View.GONE else View.VISIBLE)
            if (bitmap != null) views.setImageViewBitmap(logos[index], bitmap)
        }
    }

    private fun description(match: WidgetMatch, now: Long, score: String) =
        "${match.sportLabel}，${match.competition}，${match.dateTimeLabel(now)}，${match.teams.joinToString(" 对 ") { it.name }.ifBlank { match.name }}，${match.status}，$score，查看比赛详情"

    private fun RemoteViews.textColor(context: Context, viewId: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= 31) setColor(viewId, "setTextColor", color)
        else setTextColor(viewId, context.getColor(color))
    }

    private const val DAY = 24 * 60 * 60_000L
    private val WIDE_LOGOS = intArrayOf(R.id.widget_row_logo_0, R.id.widget_row_logo_1)
    private val COMPACT_LOGOS = intArrayOf(R.id.widget_logo_0, R.id.widget_logo_1)
    private val WIDE_NAMES = intArrayOf(R.id.widget_row_team_0, R.id.widget_row_team_1)
    private val COMPACT_NAMES = intArrayOf(R.id.widget_team_0, R.id.widget_team_1)
    private val WIDE_FALLBACKS = intArrayOf(R.id.widget_row_fallback_0, R.id.widget_row_fallback_1)
    private val COMPACT_FALLBACKS = intArrayOf(R.id.widget_fallback_0, R.id.widget_fallback_1)
}
