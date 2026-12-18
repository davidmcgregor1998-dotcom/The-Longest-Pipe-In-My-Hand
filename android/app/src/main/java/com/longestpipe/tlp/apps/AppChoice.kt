package com.longestpipe.tlp.apps

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process

/**
 * One installed app chosen by David for a role (music player, assistant, broadcast).
 * Chosen from the real installed list; never guessed. A remembered choice that's
 * been uninstalled is reported as unavailable, not silently replaced.
 */
enum class AppRole(val key: String, val title: String, val suggested: String?) {
    MUSIC("music", "Which app is your music player?", null),
    ASSISTANT("assistant", "Which app is your assistant?", "com.openai.chatgpt"),
    BROADCAST("app", "Which app is your broadcast?", null),
}

object AppChoice {
    private fun prefs(c: Context, role: AppRole) =
        c.getSharedPreferences(if (role == AppRole.BROADCAST) "tlp.broadcast" else "tlp.choice.${role.key}", Context.MODE_PRIVATE)

    fun component(c: Context, role: AppRole): ComponentName? =
        prefs(c, role).getString("app", null)?.let(ComponentName::unflattenFromString)

    fun label(c: Context, role: AppRole): String? = prefs(c, role).getString("appLabel", null)

    fun installed(c: Context, cn: ComponentName) = try {
        c.packageManager.getActivityInfo(cn, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    fun set(c: Context, role: AppRole, e: AppEntry) {
        prefs(c, role).edit().putString("app", e.component.flattenToString()).putString("appLabel", e.label).apply()
    }

    /** Launches the chosen app; asks first if none is chosen; explains if it's gone. */
    fun launch(a: Activity, role: AppRole) {
        val cn = component(a, role)
        when {
            cn == null -> choose(a, role) { launch(a, role) }
            !installed(a, cn) -> unavailable(a, role)
            else -> if (!AppCatalog.launch(a, AppEntry(label(a, role) ?: "", cn, Process.myUserHandle()))) unavailable(a, role)
        }
    }

    private fun unavailable(a: Activity, role: AppRole) {
        AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle("${label(a, role) ?: "That app"} isn't available")
            .setMessage("It may have been uninstalled or disabled. Choose another app, or install it and try again.")
            .setPositiveButton("Choose app") { _, _ -> choose(a, role) { launch(a, role) } }
            .setNegativeButton("Close", null)
            .show()
    }

    /** Lists installed apps (main profile); the role's suggestion, if installed, comes first. */
    fun choose(a: Activity, role: AppRole, then: (() -> Unit)? = null) {
        val me = Process.myUserHandle()
        val apps = AppCatalog.load(a).filter { it.user == me }
            .sortedBy { if (role.suggested != null && it.component.packageName == role.suggested) 0 else 1 }
        if (apps.isEmpty()) return
        AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle(role.title)
            .setItems(apps.map { it.label }.toTypedArray()) { _, i ->
                set(a, role, apps[i])
                then?.invoke()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
