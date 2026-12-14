package com.longestpipe.tlp.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.Ui
import java.io.File

/**
 * Immediate capture from the home screen.
 *
 * NOTE: opens straight into typing. SAVE appends a dated entry; leaving with text
 * typed also appends it, so nothing is lost. Earlier notes are listed below and
 * are never overwritten.
 *
 * VOICE: asks for the microphone the first time, then starts recording at once
 * with a large red REC indicator and timer. STOP saves an .m4a. Leaving the
 * screen stops and saves; nothing ever records in the background.
 */
class CaptureActivity : ComponentActivity() {

    private lateinit var mode: String
    private lateinit var column: LinearLayout
    private lateinit var list: LinearLayout
    private val ui = Handler(Looper.getMainLooper())

    // Note
    private var editor: EditText? = null

    // Voice
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var startedAt = 0L
    private var status: TextView? = null
    private var mainButton: TextView? = null
    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_VOICE -> MODE_VOICE
            MODE_RECORDINGS -> MODE_RECORDINGS
            else -> MODE_NOTE
        }
        val pad = Ui.dp(this, 12f)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Ui.BLACK)
        }
        column.addView(Ui.button(this, "← RETURN") { finish() })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        when (mode) {
            MODE_VOICE -> buildVoice(autoStart = true)
            MODE_RECORDINGS -> buildVoice(autoStart = false) // listening only; never starts recording by itself
            else -> buildNote()
        }
        column.addView(list)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(column) })
    }

    // --- Note ------------------------------------------------------------------

    private fun buildNote() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        column.addView(Ui.text(this, "NOTE", 22f).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f)) })
        val e = EditText(this).apply {
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.DIM)
            hint = "write…"
            typeface = Ui.FACE
            textSize = 17f
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = Ui.outline()
            highlightColor = Ui.HIGHLIGHT
            val p = Ui.dp(context, 8f); setPadding(p, p, p, p)
        }
        editor = e
        column.addView(e)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Ui.button(this, "SAVE") { saveNote(clear = true) }.apply {
            setTextColor(Ui.HIGHLIGHT)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Ui.button(this, "DISCARD") { e.setText("") }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        column.addView(row)
        e.requestFocus()
        refreshNotes()
    }

    private fun saveNote(clear: Boolean): Boolean {
        val e = editor ?: return false
        val saved = try {
            CaptureStorage.notes(this).append(e.text.toString())
        } catch (ex: Exception) {
            Log.e(TAG, "note save failed", ex)
            Toast.makeText(this, "COULD NOT SAVE", Toast.LENGTH_LONG).show()
            return false
        }
        if (saved) {
            if (clear) e.setText("")
            Toast.makeText(this, "SAVED", Toast.LENGTH_SHORT).show()
            refreshNotes()
        }
        return saved
    }

    private fun refreshNotes() {
        list.removeAllViews()
        val entries = try { CaptureStorage.notes(this).entries() } catch (_: Exception) { emptyList() }
        list.addView(header(if (entries.isEmpty()) "NO NOTES YET" else "EARLIER · ${entries.size}"))
        entries.take(50).forEach { n ->
            list.addView(Ui.text(this, n.stamp, 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 10f), 0, 0) })
            list.addView(Ui.text(this, n.text, 15f))
        }
    }

    // --- Voice -----------------------------------------------------------------

    private fun buildVoice(autoStart: Boolean) {
        column.addView(Ui.text(this, if (autoStart) "VOICE" else "RECORDINGS", 22f).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f)) })
        status = Ui.text(this, "", 30f).apply { setPadding(0, Ui.dp(context, 12f), 0, Ui.dp(context, 12f)) }
        column.addView(status)
        mainButton = Ui.button(this, "") { toggleRecording() }.apply { textSize = 20f }
        column.addView(mainButton)
        refreshRecordings()
        if (!autoStart) {
            showIdle("TAP A RECORDING TO PLAY")
            mainButton?.text = "● NEW RECORDING"
            return
        }
        if (hasMic()) startRecording() else askMic()
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askMic() {
        showIdle("MICROPHONE NEEDED")
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
    }

    @Deprecated("Simple single-permission flow; ActivityResult API not needed here")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_MIC) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            status?.text = "MICROPHONE OFF"
            mainButton?.text = "OPEN APP SETTINGS"
            mainButton?.setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
        }
    }

    private fun toggleRecording() {
        if (recorder != null) stopRecording() else if (hasMic()) startRecording() else askMic()
    }

    @Suppress("DEPRECATION")
    private fun startRecording() {
        stopPlayback()
        val file = CaptureStorage.newRecording(this)
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioChannels(1)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            Log.e(TAG, "record failed", e)
            r.release()
            file.delete()
            showIdle("COULD NOT RECORD")
            return
        }
        recorder = r
        recordingFile = file
        startedAt = SystemClock.elapsedRealtime()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        mainButton?.text = "■ STOP AND SAVE"
        mainButton?.setTextColor(Ui.TEXT)
        ui.post(timer)
    }

    private val timer = object : Runnable {
        override fun run() {
            if (recorder == null) return
            val s = (SystemClock.elapsedRealtime() - startedAt) / 1000
            val blink = (s % 2L == 0L)
            status?.text = "%s REC  %02d:%02d".format(if (blink) "●" else "○", s / 60, s % 60)
            status?.setTextColor(REC_RED)
            ui.postDelayed(this, 250)
        }
    }

    private fun stopRecording() {
        val r = recorder ?: return
        recorder = null
        ui.removeCallbacks(timer)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val file = recordingFile
        recordingFile = null
        try {
            r.stop()
            showIdle("SAVED · ${file?.name}")
        } catch (e: RuntimeException) {
            // stop() throws if almost nothing was recorded; the file is unusable then.
            file?.delete()
            showIdle("TOO SHORT · NOT SAVED")
        } finally {
            r.release()
        }
        refreshRecordings()
    }

    private fun showIdle(message: String) {
        status?.text = message
        status?.setTextColor(Ui.TEXT)
        mainButton?.text = "● RECORD AGAIN"
        mainButton?.setTextColor(REC_RED)
        mainButton?.setOnClickListener { toggleRecording() }
    }

    private fun refreshRecordings() {
        list.removeAllViews()
        val files = CaptureStorage.recordings(this)
        list.addView(header(if (files.isEmpty()) "NO RECORDINGS YET" else "RECORDINGS · ${files.size} · TAP TO PLAY"))
        files.take(40).forEach { f ->
            list.addView(Ui.button(this, "${f.nameWithoutExtension.removePrefix("voice-")}  ·  ${duration(f)}") { play(f) })
        }
    }

    private fun duration(f: File): String = try {
        MediaMetadataRetriever().run {
            setDataSource(f.absolutePath)
            val ms = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            release()
            "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        }
    } catch (_: Exception) { "?" }

    private fun play(f: File) {
        if (recorder != null) return
        stopPlayback()
        player = MediaPlayer().apply {
            try {
                setDataSource(f.absolutePath)
                setOnCompletionListener { stopPlayback() }
                prepare()
                start()
                status?.text = "▶ ${f.nameWithoutExtension.removePrefix("voice-")}"
            } catch (e: Exception) {
                Log.e(TAG, "play failed", e); release(); player = null
            }
        }
    }

    private fun stopPlayback() {
        player?.run { try { stop() } catch (_: IllegalStateException) { }; release() }
        player = null
    }

    // --- Lifecycle -------------------------------------------------------------

    override fun onPause() {
        // Never record in the background, and never lose typed text.
        if (recorder != null) stopRecording()
        stopPlayback()
        if (mode == MODE_NOTE && !isChangingConfigurations) saveNote(clear = true)
        super.onPause()
    }

    private fun header(s: String) = Ui.text(this, s, 10f, Ui.DIM).apply {
        letterSpacing = 0.1f
        setPadding(0, Ui.dp(context, 18f), 0, Ui.dp(context, 4f))
    }

    companion object {
        private const val TAG = "TLP/Capture"
        const val EXTRA_MODE = "mode"
        const val MODE_NOTE = "note"
        const val MODE_VOICE = "voice"
        const val MODE_RECORDINGS = "recordings"
        private const val REQ_MIC = 11
        private val REC_RED = Color.parseColor("#FF5A4E")

        fun intent(context: Context, mode: String?): Intent =
            Intent(context, CaptureActivity::class.java).putExtra(
                EXTRA_MODE,
                when (mode) { MODE_VOICE -> MODE_VOICE; MODE_RECORDINGS -> MODE_RECORDINGS; else -> MODE_NOTE },
            )
    }
}
