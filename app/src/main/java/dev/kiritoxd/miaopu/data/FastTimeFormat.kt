package dev.kiritoxd.miaopu.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Thread-safe, low-allocation date/time and number formatting helpers.
 * Uses pure integer arithmetic for HH:mm formatting and caches a per-thread [Calendar]
 * synchronized to [TimeZone.getDefault] without allocating [java.text.SimpleDateFormat].
 */
internal object FastTimeFormat {
    private val localCalendar = ThreadLocal.withInitial { Calendar.getInstance() }

    private fun calendarFor(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Calendar {
        val cal = localCalendar.get()!!
        if (cal.timeZone.id != timeZone.id || cal.timeZone.rawOffset != timeZone.rawOffset) {
            cal.timeZone = timeZone
        }
        cal.timeInMillis = timeMillis
        return cal
    }

    fun formatHHmm(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val offset = if (!timeZone.useDaylightTime()) {
            timeZone.rawOffset
        } else {
            timeZone.getOffset(timeMillis)
        }
        val localMinutes = Math.floorDiv(timeMillis + offset, 60_000L)
        val minuteOfDay = Math.floorMod(localMinutes, 1440L).toInt()
        val hour = minuteOfDay / 60
        val minute = minuteOfDay % 60
        return String(
            charArrayOf(
                ('0'.code + hour / 10).toChar(),
                ('0'.code + hour % 10).toChar(),
                ':',
                ('0'.code + minute / 10).toChar(),
                ('0'.code + minute % 10).toChar(),
            ),
        )
    }

    fun formatYyyyMmDd(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = calendarFor(timeMillis, timeZone)
        return formatYyyyMmDd(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun formatYyyyMmDd(year: Int, month: Int, day: Int): String {
        val chars = CharArray(10)
        val y = year.coerceIn(0, 9999)
        chars[0] = ('0'.code + (y / 1000) % 10).toChar()
        chars[1] = ('0'.code + (y / 100) % 10).toChar()
        chars[2] = ('0'.code + (y / 10) % 10).toChar()
        chars[3] = ('0'.code + y % 10).toChar()
        chars[4] = '-'
        chars[5] = ('0'.code + month / 10).toChar()
        chars[6] = ('0'.code + month % 10).toChar()
        chars[7] = '-'
        chars[8] = ('0'.code + day / 10).toChar()
        chars[9] = ('0'.code + day % 10).toChar()
        return String(chars)
    }

    fun formatMMddEnDash(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = calendarFor(timeMillis, timeZone)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String(
            charArrayOf(
                ('0'.code + month / 10).toChar(),
                ('0'.code + month % 10).toChar(),
                '–',
                ('0'.code + day / 10).toChar(),
                ('0'.code + day % 10).toChar(),
            ),
        )
    }

    fun formatMMddHHmm(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = calendarFor(timeMillis, timeZone)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return String(
            charArrayOf(
                ('0'.code + month / 10).toChar(),
                ('0'.code + month % 10).toChar(),
                '-',
                ('0'.code + day / 10).toChar(),
                ('0'.code + day % 10).toChar(),
                ' ',
                ('0'.code + hour / 10).toChar(),
                ('0'.code + hour % 10).toChar(),
                ':',
                ('0'.code + minute / 10).toChar(),
                ('0'.code + minute % 10).toChar(),
            ),
        )
    }

    fun isSameLocalDay(
        firstMillis: Long,
        secondMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        if (!timeZone.useDaylightTime()) {
            val offset = timeZone.rawOffset
            return Math.floorDiv(firstMillis + offset, 86_400_000L) ==
                Math.floorDiv(secondMillis + offset, 86_400_000L)
        }
        val cal = calendarFor(firstMillis, timeZone)
        val y1 = cal.get(Calendar.YEAR)
        val d1 = cal.get(Calendar.DAY_OF_YEAR)
        cal.timeInMillis = secondMillis
        return y1 == cal.get(Calendar.YEAR) && d1 == cal.get(Calendar.DAY_OF_YEAR)
    }

    /** Proleptic Gregorian epoch-day index for the local calendar date of [timeMillis]. */
    fun localEpochDay(timeMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        if (!timeZone.useDaylightTime()) {
            return Math.floorDiv(timeMillis + timeZone.rawOffset, 86_400_000L)
        }
        val cal = calendarFor(timeMillis, timeZone)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month + (if (month > 2) -3 else 9)
        val doy = (153 * m + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    fun dateKeysAround(
        nowMillis: Long,
        daysBefore: Int,
        daysAfter: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Set<String> {
        val cal = calendarFor(nowMillis, timeZone)
        cal.add(Calendar.DAY_OF_YEAR, -daysBefore)
        val count = daysBefore + daysAfter + 1
        val keys = LinkedHashSet<String>(count * 2)
        for (i in 0 until count) {
            if (i > 0) cal.add(Calendar.DAY_OF_YEAR, 1)
            keys.add(
                formatYyyyMmDd(
                    year = cal.get(Calendar.YEAR),
                    month = cal.get(Calendar.MONTH) + 1,
                    day = cal.get(Calendar.DAY_OF_MONTH),
                ),
            )
        }
        return keys
    }

    /** Fast 1-decimal formatter avoiding [java.util.Formatter] overhead. */
    fun formatOneDecimal(value: Double): String {
        if (!value.isFinite()) return value.toString()
        val tenths = (value * 10.0).roundToLong()
        val absTenths = abs(tenths)
        val whole = absTenths / 10L
        val frac = absTenths % 10L
        return if (tenths < 0L) "-$whole.$frac" else "$whole.$frac"
    }
}
