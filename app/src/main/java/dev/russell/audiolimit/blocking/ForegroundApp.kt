package dev.russell.audiolimit.blocking

/**
 * Which app is in front, from window-state events. The notification shade, keyguard, volume and power
 * dialogs (all System UI) and the keyboard open over an app without replacing it, so they don't count:
 * a lock that starts while one of them is up must still cover the app underneath.
 */
object ForegroundApp {
    fun after(current: String?, eventPackage: String, keyboardPackage: String?): String? =
        if (eventPackage == SYSTEM_UI || eventPackage == keyboardPackage) current else eventPackage

    private const val SYSTEM_UI = "com.android.systemui"
}
