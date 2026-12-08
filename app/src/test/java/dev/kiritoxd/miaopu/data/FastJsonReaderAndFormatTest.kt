package dev.kiritoxd.miaopu.data

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class FastJsonReaderAndFormatTest {
    @Test
    fun `reader decodes escape sequences and unicode surrogate pairs`() {
        val reader = FastJsonReader("""{"text":"line1\nline2\t\"quoted\"\\\/ \u4f60\u597d \uD83D\uDE00"}""")
        var text: String? = null
        reader.readObject { key ->
            if (key == "text") text = reader.nextQuotedString() else reader.skipValue()
        }
        assertEquals("line1\nline2\t\"quoted\"\\/ 你好 😀", text)
    }

    @Test
    fun `reader skips arbitrarily nested objects and arrays cleanly`() {
        val json = """{"skip":{"a":[1,2,{"b":"x\"y","c":[true,false,null,-12.5e+3]}]},"keep":42}"""
        val reader = FastJsonReader(json)
        var keep: Int? = null
        reader.readObject { key ->
            if (key == "keep") keep = reader.nextIntOrNull() else reader.skipValue()
        }
        assertEquals(42, keep)
    }

    @Test(expected = JSONException::class)
    fun `reader throws JSONException on truncated json`() {
        val reader = FastJsonReader("""{"a":[1,2""")
        reader.readObject { reader.skipValue() }
    }

    @Test(expected = JSONException::class)
    fun `reader throws JSONException on invalid unicode escape`() {
        val reader = FastJsonReader("""{"a":"\u12ZZ"}""")
        reader.readObject { reader.nextQuotedString() }
    }

    @Test
    fun `cleanComment handles br tags html tags and empty brackets identically to regex`() {
        assertEquals("纯文本", HupuJsonParser.cleanComment("  纯文本  "))
        assertEquals("第一行\n第二行", HupuJsonParser.cleanComment("第一行<br/>第二行"))
        assertEquals("A\nB\nC", HupuJsonParser.cleanComment("A<BR>B<br   />C"))
        assertEquals("hello world", HupuJsonParser.cleanComment("<b>hello</b> <span class=\"x\">world</span>"))
        assertEquals("a<>b", HupuJsonParser.cleanComment("a<>b"))
        assertEquals("a<b", HupuJsonParser.cleanComment("a<b"))
    }

    @Test
    fun `fast time formatting matches timezone boundaries and one-decimal rounding`() {
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
        val utc = TimeZone.getTimeZone("UTC")
        // 2026-07-25 00:05 UTC == 2026-07-25 08:05 Asia/Shanghai
        val ts = 1784937900000L
        assertEquals("00:05", FastTimeFormat.formatHHmm(ts, utc))
        assertEquals("08:05", FastTimeFormat.formatHHmm(ts, shanghai))
        assertEquals("2026-07-25", FastTimeFormat.formatYyyyMmDd(ts, utc))
        assertEquals("07–25", FastTimeFormat.formatMMddEnDash(ts, utc))
        assertEquals("07-25 00:05", FastTimeFormat.formatMMddHHmm(ts, utc))

        assertEquals("9.9", FastTimeFormat.formatOneDecimal(9.9))
        assertEquals("10.0", FastTimeFormat.formatOneDecimal(10.0))
        assertEquals("0.0", FastTimeFormat.formatOneDecimal(0.0))
        assertEquals("6.3", FastTimeFormat.formatOneDecimal(6.26))
    }

    @Test
    fun `cookie header parser handles spaces edge cases and case-insensitive ua key`() {
        assertEquals(listOf("a=1", "b=2=3"), HupuCookieSession.splitCookieHeader(" ; a=1 ; =bad ; b=2=3 ; "))
        assertTrue(HupuCookieSession.isAuthenticated("foo=bar; UA=token123"))
        assertFalse(HupuCookieSession.isAuthenticated("foo=bar; ua=   ; other=1"))
        assertFalse(HupuCookieSession.isAuthenticated("notua=123"))
    }

    @Test
    fun `filterAndRetag filters matches retags esport and updates anchorMatchId`() {
        val m1 = MatchSummary(
            id = "m1", esport = Esport.NBA, name = "A", introduction = "NBA常规赛",
            status = "未开始", startTimeMillis = 1000L, startTimeLabel = "10:00",
            teams = emptyList(), scoreCountText = null, outBizType = null, outBizNo = null, featuredPlayer = null,
        )
        val m2 = m1.copy(id = "m2", introduction = "CBA常规赛")
        val schedule = Schedule("m2", listOf(ScheduleDay("2026-07-25", "7月25日", listOf(m1, m2))))

        val cbaOnly = schedule.filterAndRetag(Esport.CBA) { it.introduction.contains("CBA") }
        assertEquals("m2", cbaOnly.anchorMatchId)
        assertEquals(Esport.CBA, cbaOnly.days.single().matches.single().esport)

        val nbaOnly = schedule.filterAndRetag(Esport.NBA) { it.introduction.contains("NBA") }
        assertNull(nbaOnly.anchorMatchId)
        assertEquals(listOf("m1"), nbaOnly.days.single().matches.map { it.id })
    }
}
