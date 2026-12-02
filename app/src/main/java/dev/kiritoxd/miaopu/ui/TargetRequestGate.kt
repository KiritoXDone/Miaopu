package dev.kiritoxd.miaopu.ui

/** Keeps late completions from an older target from mutating the active screen state. */
internal class TargetRequestGate {
    private var activeToken: Any? = null

    fun begin(): Any = Any().also { activeToken = it }

    fun isCurrent(token: Any): Boolean = activeToken === token

    fun complete(token: Any): Boolean {
        if (!isCurrent(token)) return false
        activeToken = null
        return true
    }

    fun invalidate() {
        activeToken = null
    }
}
