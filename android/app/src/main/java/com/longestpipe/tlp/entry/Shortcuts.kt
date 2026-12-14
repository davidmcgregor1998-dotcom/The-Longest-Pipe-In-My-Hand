package com.longestpipe.tlp.entry

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.longestpipe.tlp.capture.CaptureActivity
import com.longestpipe.tlp.capture.RecordingsActivity

/**
 * Entry points the system can launch directly: the Jelly Star's programmable key
 * ("open app" / shortcut settings), app-icon shortcuts and the Quick Settings tile.
 * Nothing here intercepts keys; Android asks for the normal unlock first if the
 * phone is locked. Each opens in its own task, so Back returns to whatever was open.
 */
class VoiceMemoShortcut : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(RecordingsActivity.intent(this, autoRecord = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

class NoteShortcut : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(CaptureActivity.intent(this, CaptureActivity.MODE_NOTE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

/** Quick Settings tile: new note from anywhere (pull down the shade, tap). */
class NoteTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
    }

    override fun onClick() {
        val open = Intent(this, NoteShortcut::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val go = {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(open)
            }
        }
        if (isLocked) unlockAndRun { go() } else go()
    }
}
