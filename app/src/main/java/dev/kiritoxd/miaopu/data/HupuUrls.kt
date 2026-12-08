package dev.kiritoxd.miaopu.data

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object HupuUrls {
    const val SCHEDULE_BASE = "https://match-api.hupu.com"
    const val SCORE_BASE = "https://games.mobileapi.hupu.com/1/8.2.99"
    const val COMMENT_LIGHT_BASE = "https://games.mobileapi.hupu.com/9/8.0.99"
    const val DETAIL_BASE = "https://offline-download.hupu.com/online/prod/310016/detail.html"
    private const val PASSPORT_BASE = "https://passport.hupu.com/v2/login"

    val cookieOrigins = listOf(
        "https://hupu.com",
        "https://passport.hupu.com",
        "https://offline-download.hupu.com",
        "https://games.mobileapi.hupu.com",
        "https://match-api.hupu.com",
        "https://bbs.mobileapi.hupu.com",
    )

    fun detailUrl(outBizType: String, outBizNo: String): String =
        "$DETAIL_BASE?outBizType=${encode(outBizType)}&outBizNo=${encode(outBizNo)}&isCheckInfo=1"

    fun loginUrl(returnUrl: String = DETAIL_BASE): String {
        val encoded = encode(returnUrl)
        return "$PASSPORT_BASE?phone=1&jumpurl=$encoded&from=$encoded#/"
    }

    /** Legacy NBA logos use HTTP even though this image CDN supports HTTPS. */
    fun imageUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        // Fast path: over 95% of URLs are already HTTPS or non-legacy hosts.
        if (url.length < LEGACY_HTTP_HOST_END ||
            !url.regionMatches(0, LEGACY_HTTP_PREFIX, 0, LEGACY_HTTP_PREFIX.length, ignoreCase = true)
        ) {
            return url
        }
        if (url.length > LEGACY_HTTP_HOST_END) {
            val next = url[LEGACY_HTTP_HOST_END]
            if (next != '/' && next != '?' && next != '#') return url
        }
        // Reject whitespace or control characters that URI(url) would reject.
        for (index in LEGACY_HTTP_HOST_END until url.length) {
            if (url[index] <= ' ') return url
        }
        return "https${url.substring(4)}"
    }

    private const val LEGACY_HTTP_PREFIX = "http://i11.hoopchina.com.cn"
    private const val LEGACY_HTTP_HOST_END = LEGACY_HTTP_PREFIX.length

    fun isTrustedWebUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host == "hupu.com" ||
            host.endsWith(".hupu.com") ||
            host == "hoopchina.com.cn" ||
            host.endsWith(".hoopchina.com.cn")
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString())
}
