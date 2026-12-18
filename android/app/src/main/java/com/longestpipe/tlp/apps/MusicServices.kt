package com.longestpipe.tlp.apps

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri

/**
 * Listening chamber (issue #22). A fixed allowlist: the page can only name one of these ids;
 * the package, launch intent and website all come from here, never from the web.
 */
enum class MusicService(val id: String, val label: String, val packageName: String, val website: String) {
    SPOTIFY("spotify", "Spotify", "com.spotify.music", "https://open.spotify.com/"),
    BANDCAMP("bandcamp", "Bandcamp", "com.bandcamp.android", "https://bandcamp.com/"),
    NTS("nts", "NTS", "com.ntslive.ntsradio", "https://www.nts.live/"),
    SOUNDCLOUD("soundcloud", "SoundCloud", "com.soundcloud.android", "https://soundcloud.com/");

    companion object {
        val IDS: Set<String> = entries.map { it.id }.toSet()
        fun byId(id: String): MusicService? = entries.firstOrNull { it.id == id }
    }
}

object MusicServices {
    /** Opens the installed app; if it's missing, asks before going anywhere else. Never opens a different service. */
    fun open(activity: Activity, service: MusicService) {
        val launch = activity.packageManager.getLaunchIntentForPackage(service.packageName)
        if (launch != null) {
            try {
                activity.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
            } catch (_: ActivityNotFoundException) { /* fall through to the choice */ }
        }
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${service.label} isn't installed")
            .setMessage("Open ${Uri.parse(service.website).host} in the browser, or get the app?")
            .setPositiveButton("Website") { _, _ -> view(activity, Uri.parse(service.website)) }
            .setNeutralButton("Get the app") { _, _ ->
                if (!view(activity, Uri.parse("market://details?id=${service.packageName}"))) {
                    view(activity, Uri.parse("https://play.google.com/store/apps/details?id=${service.packageName}"))
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun view(activity: Activity, uri: Uri): Boolean = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false }
}
