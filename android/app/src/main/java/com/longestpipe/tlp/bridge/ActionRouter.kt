package com.longestpipe.tlp.bridge

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.longestpipe.tlp.AppsActivity
import com.longestpipe.tlp.apps.AppCatalog
import com.longestpipe.tlp.apps.Essential
import com.longestpipe.tlp.apps.AppChoice
import com.longestpipe.tlp.apps.AppRole
import com.longestpipe.tlp.broadcast.BroadcastActivity
import com.longestpipe.tlp.capture.CaptureActivity
import com.longestpipe.tlp.inspiration.InspirationActivity

/**
 * Turns validated bridge actions into native behaviour.
 *
 * Live: openApp (list and launch), openEssential (camera/messages/calls),
 * capture (append-only notes, voice recording), inspiration (daily item),
 * broadcast (terminal with explicit start; nothing blocked),
 * openMusic (chosen player / saved recordings), openMusicService (allowlisted apps), assistant (chosen app handoff).
 * Mock: openArchive — acknowledged on screen, nothing connected.
 */
class ActionRouter(private val activity: Activity) {

    fun route(action: BridgeAction) {
        Log.i(TAG, "action ${action.javaClass.simpleName}")
        // The morning: only its own steps, Phone, Notes and Camera, whatever the page asks for.
        if (com.longestpipe.tlp.morning.Morning.active(activity) && !com.longestpipe.tlp.morning.MorningRules.permits(action)) {
            (activity as? com.longestpipe.tlp.MainActivity)?.pushMorning(); return
        }
        when (action) {
            is BridgeAction.MorningStep -> (activity as? com.longestpipe.tlp.MainActivity)?.morningStep(action.stage)
            BridgeAction.OpenAppList ->
                activity.startActivity(Intent(activity, AppsActivity::class.java))

            is BridgeAction.OpenApp ->
                if (!AppCatalog.launchPackage(activity, action.packageName)) {
                    note("NOT INSTALLED: ${action.packageName}")
                }

            is BridgeAction.Capture ->
                activity.startActivity(CaptureActivity.intent(activity, action.mode))

            is BridgeAction.OpenEssential -> {
                val essential = when (action.target) {
                    "camera" -> Essential.CAMERA
                    "messages" -> Essential.MESSAGES
                    "calls" -> Essential.PHONE
                    else -> null // unreachable: BridgeProtocol only accepts the three above
                }
                if (essential == null || !essential.open(activity)) note("UNAVAILABLE")
            }
            BridgeAction.OpenArchive -> mock("ARCHIVE")
            // Hands off to the chosen assistant app. Nothing is sent to it; no account access is claimed.
            BridgeAction.Assistant -> AppChoice.launch(activity, AppRole.ASSISTANT)
            is BridgeAction.Broadcast -> activity.startActivity(BroadcastActivity.intent(activity, action.minutes))
            BridgeAction.ImportAirs -> (activity as? com.longestpipe.tlp.MainActivity)?.importAirs()
            is BridgeAction.ExportAirMidi -> (activity as? com.longestpipe.tlp.MainActivity)?.exportAirMidi(action.file, action.title)
            is BridgeAction.OpenMusic ->
                if (action.target == "player") AppChoice.launch(activity, AppRole.MUSIC)
                else activity.startActivity(CaptureActivity.intent(activity, CaptureActivity.MODE_RECORDINGS))
            is BridgeAction.OpenMusicService ->
                com.longestpipe.tlp.apps.MusicService.byId(action.service)
                    ?.let { com.longestpipe.tlp.apps.MusicServices.open(activity, it) } ?: note("UNAVAILABLE")
            BridgeAction.OpenNotices -> activity.startActivity(Intent(activity, com.longestpipe.tlp.notices.NoticesActivity::class.java))
            is BridgeAction.OpenLove -> activity.startActivity(
                when (action.target) {
                    "breathe" -> Intent(activity, com.longestpipe.tlp.love.BreathActivity::class.java)
                    "move" -> com.longestpipe.tlp.love.GuidedActivity.intent(activity, com.longestpipe.tlp.love.Guided.MOVE)
                    "glow" -> com.longestpipe.tlp.love.GuidedActivity.intent(activity, com.longestpipe.tlp.love.Guided.GLOW)
                    "prayer" -> Intent(activity, com.longestpipe.tlp.love.PrayersActivity::class.java).putExtra(com.longestpipe.tlp.love.PrayersActivity.EXTRA_ONE, true)
                    else -> Intent(activity, com.longestpipe.tlp.love.PrayersActivity::class.java)
                }
            )
            BridgeAction.OpenInspiration -> activity.startActivity(Intent(activity, InspirationActivity::class.java))
        }
    }

    private fun mock(what: String) = note("$what / MOCK")

    private fun note(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val TAG = "TLP/Router"
    }
}
