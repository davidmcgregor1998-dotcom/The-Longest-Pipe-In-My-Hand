package com.longestpipe.tlp.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.provider.Settings

/**
 * Essential phone functions, reachable from the Apps chamber and the fallback
 * screen. These use the system's own handlers, so they keep working whatever
 * dialer, messaging or camera app is installed.
 */
enum class Essential(val label: String) {
    PHONE("PHONE"),
    MESSAGES("MESSAGES"),
    CAMERA("CAMERA"),
    SETTINGS("SETTINGS"),
    SYSTEM_LAUNCHER("CHOOSE HOME APP");

    fun intent(): Intent = when (this) {
        PHONE -> Intent(Intent.ACTION_DIAL)
        MESSAGES -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        // Opens the system "Default home app" picker: the clear way back to the stock launcher.
        SYSTEM_LAUNCHER -> Intent(Settings.ACTION_HOME_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(context: Context): Boolean {
        val primary = intent()
        return try {
            context.startActivity(primary); true
        } catch (e: ActivityNotFoundException) {
            if (this == SYSTEM_LAUNCHER) {
                // Some builds hide ACTION_HOME_SETTINGS; the default-apps screen is the next best.
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ); true
                } catch (e2: ActivityNotFoundException) {
                    false
                }
            } else {
                false
            }
        }
    }
}
