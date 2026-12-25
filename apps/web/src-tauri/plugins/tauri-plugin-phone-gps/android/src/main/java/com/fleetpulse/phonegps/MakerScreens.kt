package com.fleetpulse.phonegps

/** A settings screen of a phone maker, by its action or by the name of its class. */
internal data class MakerScreen(val app: String, val activity: String? = null, val action: String? = null)

/**
 * These makers close the apps in the background, except the ones of their own list. Android has no standard for it:
 * the screen changes with the maker and the version, so the app tries them in this order.
 */
internal fun makerScreens(maker: String): List<MakerScreen> = when (maker.lowercase()) {
    "xiaomi" -> listOf(MakerScreen("com.miui.securitycenter", action = "miui.intent.action.OP_AUTO_START"))
    "samsung" -> listOf(MakerScreen("com.samsung.android.lool", action = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"))
    "huawei", "honor" -> listOf(
        MakerScreen("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        MakerScreen("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
    )
    "oppo", "realme", "oneplus" -> listOf(
        MakerScreen("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        MakerScreen("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        MakerScreen("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
    )
    "vivo" -> listOf(MakerScreen("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"))
    "tecno", "infinix", "itel" -> listOf(MakerScreen("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"))
    else -> emptyList()
}
