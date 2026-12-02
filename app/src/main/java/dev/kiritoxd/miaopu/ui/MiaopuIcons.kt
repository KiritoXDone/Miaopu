package dev.kiritoxd.miaopu.ui

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Date
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Starred
import top.yukonga.miuix.kmp.icon.symbol.Unstar
import top.yukonga.miuix.kmp.symbol.toImageVector

internal object MiaopuIcons {
    val CalendarDays by lazy { MiuixIcons.Symbol.Date.toImageVector() }
    val Check by lazy { MiuixIcons.Symbol.Ok.toImageVector() }
    val ChevronLeft by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }
    val ChevronRight by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }
    val CircleUserRound by lazy { MiuixIcons.Symbol.ContactsCircle.toImageVector() }
    val House by lazy { MiuixIcons.Symbol.HomeScreen.toImageVector() }
    val Plus by lazy { MiuixIcons.Symbol.Add.toImageVector() }
    val RefreshCw by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }
    val Search by lazy { MiuixIcons.Symbol.Search.toImageVector() }
    val Star by lazy { MiuixIcons.Symbol.Starred.toImageVector() }
    val StarFilled by lazy { MiuixIcons.Symbol.Unstar.toImageVector() }
    val X by lazy { MiuixIcons.Symbol.Close1.toImageVector() }
}
