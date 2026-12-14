package com.longestpipe.tlp.bridge

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.longestpipe.tlp.AppsActivity
import com.longestpipe.tlp.apps.AppCatalog

/**
 * Turns validated bridge actions into native behaviour.
 *
 * Live in this milestone: openApp (list and launch).
 * Mock: capture, openArchive, assistant, broadcast — acknowledged on screen,
 * nothing connected, nothing blocked, no permissions requested.
 */
class ActionRouter(private val activity: Activity) {

    fun route(action: BridgeAction) {
        Log.i(TAG, "action $action")
        when (action) {
            BridgeAction.OpenAppList ->
                activity.startActivity(Intent(activity, AppsActivity::class.java))

            is BridgeAction.OpenApp ->
                if (!AppCatalog.launchPackage(activity, action.packageName)) {
                    note("NOT INSTALLED: ${action.packageName}")
                }

            is BridgeAction.Capture -> mock(if (action.mode == "voice") "VOICE CAPTURE" else "CAPTURE")
            BridgeAction.OpenArchive -> mock("ARCHIVE")
            BridgeAction.Assistant -> mock("ASSISTANT")
            is BridgeAction.Broadcast -> mock("BROADCAST ${action.minutes} MIN — NOTHING BLOCKED")
        }
    }

    private fun mock(what: String) = note("$what / MOCK")

    private fun note(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    private companion object {
        const val TAG = "TLP/Router"
    }
}
