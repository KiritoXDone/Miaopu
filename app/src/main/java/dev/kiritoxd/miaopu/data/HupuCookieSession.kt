package dev.kiritoxd.miaopu.data

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HupuCookieSession(context: Context) {
    private val secureStore = SecureCookieStore(context.applicationContext)
    private val loadLock = Any()

    // Defer WebView Chromium initialization until login/logout actually touches CookieManager.
    private val cookieManager: CookieManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CookieManager.getInstance().apply { setAcceptCookie(true) }
    }

    @Volatile
    private var cacheLoaded: Boolean = false

    @Volatile
    private var cachedHeader: String = ""

    @Volatile
    private var cachedAuthenticated: Boolean = false

    @Volatile
    private var syncedToWebView: Boolean = false

    fun hasStoredSessionHint(): Boolean =
        if (cacheLoaded) cachedAuthenticated else secureStore.hasStoredCookie()

    fun preload() {
        ensureLoaded()
    }

    fun restore() {
        val stored = ensureLoaded()
        if (stored.isBlank() || syncedToWebView) return
        val manager = cookieManager
        splitCookieHeader(stored).forEach { cookie ->
            HupuUrls.cookieOrigins.forEach { origin -> manager.setCookie(origin, cookie) }
        }
        manager.flush()
        syncedToWebView = true
    }

    fun capture(): Boolean {
        val manager = cookieManager
        val merged = linkedMapOf<String, String>()
        HupuUrls.cookieOrigins.forEach { origin ->
            splitCookieHeader(manager.getCookie(origin).orEmpty()).forEach { cookie ->
                val name = cookie.substringBefore('=').trim()
                if (name.isNotBlank()) merged[name] = cookie
            }
        }
        if (merged.isEmpty()) return false
        val header = merged.values.joinToString("; ")
        val authenticated = isAuthenticated(header)
        if (authenticated) {
            secureStore.write(header)
            synchronized(loadLock) {
                cachedHeader = header
                cachedAuthenticated = true
                cacheLoaded = true
                syncedToWebView = true
            }
        }
        manager.flush()
        return authenticated
    }

    fun cookieHeader(): String = ensureLoaded()

    suspend fun cookieHeaderAsync(): String =
        if (cacheLoaded) cachedHeader else withContext(Dispatchers.IO) { ensureLoaded() }

    fun isAuthenticated(): Boolean {
        if (!cacheLoaded) ensureLoaded()
        return cachedAuthenticated
    }

    suspend fun isAuthenticatedAsync(): Boolean {
        if (!cacheLoaded) withContext(Dispatchers.IO) { ensureLoaded() }
        return cachedAuthenticated
    }

    fun clear(onCleared: () -> Unit = {}) {
        synchronized(loadLock) {
            cachedHeader = ""
            cachedAuthenticated = false
            cacheLoaded = true
            syncedToWebView = false
        }
        secureStore.clear()
        val manager = cookieManager
        manager.removeAllCookies {
            manager.flush()
            onCleared()
        }
    }

    private fun ensureLoaded(): String {
        if (cacheLoaded) return cachedHeader
        return synchronized(loadLock) {
            if (cacheLoaded) return@synchronized cachedHeader
            val stored = secureStore.read().orEmpty()
            val authenticated = isAuthenticated(stored)
            cachedHeader = stored
            cachedAuthenticated = authenticated
            cacheLoaded = true
            stored
        }
    }

    companion object {
        fun splitCookieHeader(header: String): List<String> {
            if (header.isBlank()) return emptyList()
            val result = ArrayList<String>()
            var start = 0
            val length = header.length
            while (start <= length) {
                val end = header.indexOf(';', start).let { if (it < 0) length else it }
                var s = start
                var e = end
                while (s < e && header[s].isWhitespace()) s++
                while (e > s && header[e - 1].isWhitespace()) e--
                if (s < e) {
                    val eq = header.indexOf('=', s)
                    if (eq > s && eq < e) {
                        var keyEnd = eq
                        while (keyEnd > s && header[keyEnd - 1].isWhitespace()) keyEnd--
                        if (keyEnd > s) result.add(header.substring(s, e))
                    }
                }
                start = end + 1
            }
            return result
        }

        fun isAuthenticated(header: String): Boolean {
            if (header.isBlank()) return false
            var start = 0
            val length = header.length
            while (start <= length) {
                val end = header.indexOf(';', start).let { if (it < 0) length else it }
                var s = start
                var e = end
                while (s < e && header[s].isWhitespace()) s++
                while (e > s && header[e - 1].isWhitespace()) e--
                if (s < e) {
                    val eq = header.indexOf('=', s)
                    if (eq > s && eq < e) {
                        var keyEnd = eq
                        while (keyEnd > s && header[keyEnd - 1].isWhitespace()) keyEnd--
                        if (keyEnd - s == 2 && header.regionMatches(s, "ua", 0, 2, ignoreCase = true)) {
                            var valStart = eq + 1
                            while (valStart < e && header[valStart].isWhitespace()) valStart++
                            if (valStart < e) return true
                        }
                    }
                }
                start = end + 1
            }
            return false
        }
    }
}
