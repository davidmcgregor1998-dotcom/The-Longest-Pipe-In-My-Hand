package com.longestpipe.tlp.capture

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import com.longestpipe.tlp.Ui
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Voice memos, modelled on how Apple's Voice Memos works (not how it looks):
 * record with a live waveform; tap a recording to open its player; drag the
 * waveform to scrub; ±15 s; speed; rename (renames the file, so it arrives on the
 * PC with that name); trim to a new copy (original kept); share; delete to
 * Recently Deleted (30 days, restorable). Nothing records in the background.
 */
class RecordingsActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        PhoneAudioService.onChange = { phoneAudioChanged() }
        phoneAudioChanged()
    }

    // --- Recording what the phone plays (PhoneAudioService) ------------------------
    private var pendingPhone = false
    private var askedNote = false
    private val askProjection = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { res ->
        val data = res.data
        if (res.resultCode == RESULT_OK && data != null) {
            PhoneAudioService.start(this, res.resultCode, data)
            Toast.makeText(this, "RECORDING THE PHONE · GO PLAY SOMETHING", Toast.LENGTH_LONG).show()
        }
    }

    private fun startPhoneAudio() {
        if (Build.VERSION.SDK_INT < 29) { Toast.makeText(this, "NEEDS ANDROID 10 OR NEWER", Toast.LENGTH_SHORT).show(); return }
        if (!hasMic()) { pendingPhone = true; requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC); return }
        if (Build.VERSION.SDK_INT >= 33 && !askedNote && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askedNote = true; pendingPhone = true; requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTE); return
        }
        if (recorder != null) stopRecording()
        releasePlayer()
        askProjection.launch(getSystemService(android.media.projection.MediaProjectionManager::class.java).createScreenCaptureIntent())
    }

    private val phoneLevel = object : Runnable {
        override fun run() {
            if (!PhoneAudioService.running) return
            liveWave?.addLive(sqrt(PhoneAudioService.level))
            val s = (System.currentTimeMillis() - PhoneAudioService.startedAt) / 1000
            recTime?.text = "%s %02d:%02d".format(if (s % 2L == 0L) "◉" else "○", s / 60, s % 60)
            ui.postDelayed(this, 60)
        }
    }

    private fun phoneAudioChanged() {
        if (isDestroyed) return
        renderRecPanel()
        ui.removeCallbacks(phoneLevel)
        if (PhoneAudioService.running) { ui.post(phoneLevel); return }
        val r = PhoneAudioService.lastResult ?: return
        PhoneAudioService.lastResult = null
        if (r.file == null) {
            Toast.makeText(this, "PHONE RECORDING NOT SAVED", Toast.LENGTH_SHORT).show(); reload()
        } else {
            Toast.makeText(this, if (r.heard) "SAVED" else "SAVED · BUT SILENT: THAT APP DOESN'T ALLOW RECORDING", Toast.LENGTH_LONG).show()
            reload(expand = r.file)
        }
    }


    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val red = Color.parseColor("#FF5A4E")

    private lateinit var recPanel: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var deletedBox: LinearLayout

    private var files: List<File> = emptyList()
    private val durations = ConcurrentHashMap<String, Long>()
    private val metaViews = HashMap<String, TextView>()
    private var expanded: File? = null
    private var showDeleted = false

    // Playback (for the expanded recording)
    private var player: MediaPlayer? = null
    private var playerFile: File? = null
    private var speed = 1f
    private var scrubbing = false
    private var resumeAfterScrub = false
    private var wave: WaveformView? = null
    private var timeText: TextView? = null
    private var playBtn: TextView? = null
    private var trimming = false

    // Recording
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var recWhere: android.location.Location? = null
    private var recStartedAt = 0L
    private var liveWave: WaveformView? = null
    private var recTime: TextView? = null
    private var pendingRecord = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        val pad = Ui.dp(this, 12f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad); setBackgroundColor(Ui.BLACK) }
        col.addView(Ui.button(this, "← RETURN") { finish() })
        col.addView(Ui.text(this, "VOICE MEMOS", 22f).apply { setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 6f)) })
        recPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        deletedBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, Ui.dp(context, 16f), 0, 0) }
        listOf(recPanel, listBox, deletedBox).forEach(col::addView)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(col) })

        purgeDeleted()
        if (Whereabouts.allowed(this)) Whereabouts.now(this) { recWhere = it ?: recWhere } // warm up a fix for naming
        renderRecPanel()
        reload()
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_AUTO_RECORD, false)) {
            if (hasMic()) startRecording() else askMic()
        }
    }

    override fun onPause() {
        PhoneAudioService.onChange = null; ui.removeCallbacks(phoneLevel) // phone audio carries on, with its own notification
        if (recorder != null) stopRecording() // the microphone never records in the background
        player?.let { if (it.isPlaying) it.pause() }
        updatePlayButton()
        super.onPause()
        com.longestpipe.tlp.backup.AutoBackup.maybe(this) // a copy in Downloads that survives uninstalling
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        releasePlayer()
        io.shutdownNow()
        super.onDestroy()
    }

    // --- List ------------------------------------------------------------------

    private fun reload(expand: File? = expanded) {
        files = CaptureStorage.recordings(this)
        expanded = expand?.takeIf { e -> files.any { it.name == e.name } }?.let { e -> files.first { it.name == e.name } }
        renderList()
        renderDeleted()
        val missing = files.filter { !durations.containsKey(it.name) }
        if (missing.isNotEmpty()) io.execute {
            missing.forEach { f -> durations[f.name] = AudioTools.durationMs(f) }
            runOnUiThread { if (!isDestroyed) files.forEach { f -> metaViews[f.name]?.text = meta(f) } }
        }
    }

    private fun meta(f: File): String {
        val date = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.UK).format(Date(f.lastModified()))
        val d = durations[f.name]
        return if (d != null && d > 0) "$date · ${clock(d)}" else date
    }

    private fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    private fun renderList() {
        listBox.removeAllViews()
        metaViews.clear()
        wave = null; timeText = null; playBtn = null
        if (files.isEmpty()) {
            listBox.addView(Ui.text(this, "NO RECORDINGS YET", 10f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 16f), 0, 0) })
            return
        }
        files.forEach { f ->
            val stem = f.nameWithoutExtension
            val head = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(Ui.dp(context, 4f), Ui.dp(context, 10f), Ui.dp(context, 4f), Ui.dp(context, 10f))
                isClickable = true
                setOnClickListener {
                    if (recorder != null) return@setOnClickListener
                    trimming = false
                    expanded = if (expanded?.name == f.name) null else f
                    renderList()
                }
            }
            val isOpen = expanded?.name == f.name
            head.addView(Ui.text(this, RecordingNames.display(stem), 16f, if (isOpen) Ui.HIGHLIGHT else Ui.TEXT))
            val m = Ui.text(this, meta(f), 11f, Ui.DIM)
            metaViews[f.name] = m
            head.addView(m)
            listBox.addView(head)
            if (isOpen) listBox.addView(playerPanel(f))
            listBox.addView(View(this).apply { setBackgroundColor(Ui.LINE); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1) })
        }
    }

    // --- Player panel ------------------------------------------------------------

    private fun playerPanel(f: File): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, Ui.dp(context, 10f)) }
        val w = WaveformView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 72f))
            trimming = this@RecordingsActivity.trimming
            onSeek = { frac -> seekTo(f, frac) }
            onScrub = { starting ->
                scrubbing = starting
                val p = player
                if (starting) { resumeAfterScrub = p?.isPlaying == true; p?.pause() }
                else if (resumeAfterScrub) { startPlayback(f) }
                updatePlayButton()
            }
            onTrimChanged = { updateTime(f) }
        }
        wave = w
        box.addView(w)
        io.execute {
            val p = AudioTools.peaks(f, 400, cacheDir)
            runOnUiThread { if (wave === w && p != null) w.peaks = p }
        }
        if (playerFile?.name == f.name) player?.let { if (it.duration > 0) w.progress = it.currentPosition.toFloat() / it.duration }

        val t = Ui.text(this, "", 12f, Ui.DIM).apply { setPadding(0, Ui.dp(context, 4f), 0, 0) }
        timeText = t
        box.addView(t)
        updateTime(f)

        if (trimming) {
            box.addView(Ui.text(this, "DRAG THE TWO HANDLES. SAVES A NEW COPY; THE ORIGINAL STAYS.", 11f, Ui.HIGHLIGHT).apply { setPadding(0, Ui.dp(context, 6f), 0, 0) })
            box.addView(row(
                Btn("CANCEL") { trimming = false; renderList() },
                Btn("SAVE TRIMMED COPY") { saveTrim(f) },
            ))
            return box
        }

        val controls = row(
            Btn("⟲ 15") { skip(f, -15_000) },
            Btn("▶") { togglePlay(f) },
            Btn("15 ⟳") { skip(f, 15_000) },
            Btn(speedLabel()) { cycleSpeed(it) },
        )
        playBtn = controls.getChildAt(1) as TextView
        (controls.getChildAt(1) as TextView).textSize = 20f
        box.addView(controls)
        updatePlayButton()
        box.addView(row(
            Btn("RENAME") { rename(f) },
            Btn("TRIM") { pausePlayback(); trimming = true; renderList() },
            Btn("SHARE") { share(f) },
            Btn("INBOX") { pausePlayback(); com.longestpipe.tlp.inbox.Inbox.openWithFiles(this, listOf(f), "voice memo") },
            Btn("DELETE") { delete(f) },
        ))
        return box
    }

    private class Btn(val label: String, val action: (TextView) -> Unit)

    private fun row(vararg items: Btn): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { item ->
            lateinit var tv: TextView
            tv = Ui.button(this, item.label) { item.action(tv) }.apply {
                gravity = android.view.Gravity.CENTER
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            r.addView(tv)
        }
        return r
    }

    private fun updateTime(f: File) {
        val dur = durations[f.name] ?: player?.takeIf { playerFile?.name == f.name }?.duration?.toLong() ?: 0L
        val w = wave
        timeText?.text = if (trimming && w != null) {
            "KEEP ${clock((w.trimStart * dur).toLong())} – ${clock((w.trimEnd * dur).toLong())}  ·  ${clock(((w.trimEnd - w.trimStart) * dur).toLong())}"
        } else {
            val pos = if (playerFile?.name == f.name) player?.currentPosition?.toLong() ?: 0L else 0L
            "${clock(pos)} / ${clock(dur)}"
        }
    }

    private fun speedLabel() = when (speed) { 1f -> "1×"; 1.5f -> "1.5×"; else -> "2×" }

    private fun cycleSpeed(tv: TextView) {
        speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        tv.text = speedLabel()
        player?.let { if (it.isPlaying) applySpeed(it) }
    }

    private fun applySpeed(p: MediaPlayer) {
        try { p.playbackParams = p.playbackParams.setSpeed(speed) } catch (e: Exception) { Log.w(TAG, "speed", e) }
    }

    // --- Playback ----------------------------------------------------------------

    private fun ensurePlayer(f: File): MediaPlayer? {
        if (playerFile?.name == f.name && player != null) return player
        releasePlayer()
        return try {
            MediaPlayer().apply {
                setDataSource(f.absolutePath)
                prepare()
                setOnCompletionListener { wave?.progress = 1f; updatePlayButton(); updateTime(f) }
            }.also { player = it; playerFile = f; if (!durations.containsKey(f.name)) durations[f.name] = it.duration.toLong() }
        } catch (e: Exception) {
            Log.w(TAG, "player", e); Toast.makeText(this, "COULDN'T OPEN THIS RECORDING", Toast.LENGTH_SHORT).show(); null
        }
    }

    private fun togglePlay(f: File) {
        val p = ensurePlayer(f) ?: return
        if (p.isPlaying) pausePlayback() else startPlayback(f)
    }

    private fun startPlayback(f: File) {
        val p = ensurePlayer(f) ?: return
        if (p.duration > 0 && p.currentPosition >= p.duration - 50) p.seekTo(0)
        p.start()
        applySpeed(p)
        updatePlayButton()
        ui.removeCallbacks(tick); ui.post(tick)
    }

    private fun pausePlayback() {
        player?.let { if (it.isPlaying) it.pause() }
        updatePlayButton()
    }

    private fun seekTo(f: File, frac: Float) {
        val p = ensurePlayer(f) ?: return
        p.seekTo((frac * p.duration).toLong(), MediaPlayer.SEEK_CLOSEST)
        updateTime(f)
    }

    private fun skip(f: File, deltaMs: Int) {
        val p = ensurePlayer(f) ?: return
        val to = (p.currentPosition + deltaMs).coerceIn(0, p.duration)
        p.seekTo(to.toLong(), MediaPlayer.SEEK_CLOSEST)
        if (p.duration > 0) wave?.progress = to.toFloat() / p.duration
        updateTime(f)
    }

    private val tick = object : Runnable {
        override fun run() {
            val p = player ?: return
            val f = playerFile ?: return
            if (!scrubbing && expanded?.name == f.name && p.duration > 0) {
                wave?.progress = p.currentPosition.toFloat() / p.duration
                updateTime(f)
            }
            if (p.isPlaying) ui.postDelayed(this, 50)
        }
    }

    private fun updatePlayButton() {
        playBtn?.text = if (player?.isPlaying == true) "❚❚" else "▶"
    }

    private fun releasePlayer() {
        ui.removeCallbacks(tick)
        player?.run { try { stop() } catch (_: IllegalStateException) { }; release() }
        player = null; playerFile = null
    }

    // --- Rename / trim / share / delete ---------------------------------------------

    private fun rename(f: File) {
        pausePlayback()
        val stem = f.nameWithoutExtension
        val edit = EditText(this).apply {
            setText(if (RecordingNames.isUntitled(stem)) "" else stem)
            hint = RecordingNames.display(stem)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSelectAllOnFocus(true)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setTitle("Rename recording")
            .setView(edit)
            .setPositiveButton("Save") { _, _ ->
                val clean = RecordingNames.sanitize(edit.text.toString())
                if (clean == null) { Toast.makeText(this, "TYPE A NAME", Toast.LENGTH_SHORT).show(); return@setPositiveButton }
                if (clean == stem) return@setPositiveButton
                val taken = files.filter { it.name != f.name }.map { it.nameWithoutExtension }.toSet()
                val target = File(f.parentFile, RecordingNames.unique(clean, taken) + ".m4a")
                if (playerFile?.name == f.name) releasePlayer()
                durations.remove(f.name)?.let { durations[target.name] = it }
                if (f.renameTo(target)) reload(expand = target)
                else Toast.makeText(this, "COULDN'T RENAME", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
        edit.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    }

    private fun saveTrim(f: File) {
        val w = wave ?: return
        if (TrimRange.isWhole(w.trimStart, w.trimEnd)) { trimming = false; renderList(); return }
        val dur = durations[f.name] ?: AudioTools.durationMs(f)
        val range = TrimRange.toMicros(w.trimStart, w.trimEnd, dur) ?: run {
            Toast.makeText(this, "TOO SHORT TO TRIM", Toast.LENGTH_SHORT).show(); return
        }
        val base = RecordingNames.sanitize(RecordingNames.display(f.nameWithoutExtension) + " trimmed") ?: "Trimmed"
        val taken = files.map { it.nameWithoutExtension }.toSet()
        val dst = File(f.parentFile, RecordingNames.unique(base, taken) + ".m4a")
        Toast.makeText(this, "TRIMMING…", Toast.LENGTH_SHORT).show()
        io.execute {
            val ok = AudioTools.trim(f, dst, range.first, range.second)
            if (!ok) dst.delete()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                trimming = false
                if (ok) { Toast.makeText(this, "SAVED AS ${dst.nameWithoutExtension}", Toast.LENGTH_SHORT).show(); reload(expand = dst) }
                else { Toast.makeText(this, "COULDN'T TRIM THIS ONE", Toast.LENGTH_SHORT).show(); renderList() }
            }
        }
    }

    private fun share(f: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
            val send = Intent(Intent.ACTION_SEND).setType("audio/mp4")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TITLE, RecordingNames.display(f.nameWithoutExtension))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "Share recording"))
        } catch (e: Exception) {
            Log.w(TAG, "share", e); Toast.makeText(this, "COULDN'T SHARE", Toast.LENGTH_SHORT).show()
        }
    }

    private fun delete(f: File) {
        if (playerFile?.name == f.name) releasePlayer()
        val dir = CaptureStorage.deletedDir(this)
        val target = File(dir, RecordingNames.unique(f.nameWithoutExtension, dir.list()?.map { it.substringBeforeLast('.') }?.toSet().orEmpty()) + ".m4a")
        if (f.renameTo(target)) {
            target.setLastModified(System.currentTimeMillis()) // records when it was deleted
            expanded = null
            Toast.makeText(this, "MOVED TO RECENTLY DELETED", Toast.LENGTH_SHORT).show()
            reload()
        } else Toast.makeText(this, "COULDN'T DELETE", Toast.LENGTH_SHORT).show()
    }

    // --- Recently deleted ------------------------------------------------------------

    private fun deleted(): List<File> =
        CaptureStorage.deletedDir(this).listFiles { f -> f.isFile && f.name.endsWith(".m4a") }?.sortedByDescending { it.lastModified() }.orEmpty()

    private fun purgeDeleted() {
        val now = System.currentTimeMillis()
        deleted().filter { DeletedPolicy.expired(it.lastModified(), now) }.forEach { it.delete() }
    }

    private fun renderDeleted() {
        deletedBox.removeAllViews()
        val d = deleted()
        if (d.isEmpty()) return
        deletedBox.addView(Ui.button(this, "RECENTLY DELETED · ${d.size} " + if (showDeleted) "▾" else "▸") { showDeleted = !showDeleted; renderDeleted() }.apply {
            setTextColor(Ui.DIM); textSize = 12f
        })
        if (!showDeleted) return
        val now = System.currentTimeMillis()
        d.forEach { f ->
            deletedBox.addView(Ui.text(this, RecordingNames.display(f.nameWithoutExtension), 14f).apply { setPadding(Ui.dp(context, 4f), Ui.dp(context, 8f), 0, 0) })
            deletedBox.addView(Ui.text(this, "${DeletedPolicy.daysLeft(f.lastModified(), now)} days left", 11f, Ui.DIM).apply { setPadding(Ui.dp(context, 4f), 0, 0, 0) })
            deletedBox.addView(row(
                Btn("RESTORE") {
                    val dir = CaptureStorage.recordingsDir(this)
                    val back = File(dir, RecordingNames.unique(f.nameWithoutExtension, files.map { it.nameWithoutExtension }.toSet()) + ".m4a")
                    if (f.renameTo(back)) reload(expand = back) else Toast.makeText(this, "COULDN'T RESTORE", Toast.LENGTH_SHORT).show()
                },
                Btn("DELETE NOW") {
                    AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                        .setTitle("Delete for good?")
                        .setMessage("${RecordingNames.display(f.nameWithoutExtension)} can't be recovered after this.")
                        .setPositiveButton("Delete") { _, _ -> f.delete(); renderDeleted() }
                        .setNegativeButton("Cancel", null)
                        .show()
                },
            ))
        }
    }

    // --- Recording ------------------------------------------------------------------

    private fun renderRecPanel() {
        recPanel.removeAllViews()
        if (PhoneAudioService.running) {
            val lw = WaveformView(this).apply {
                live = true
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 64f))
            }
            liveWave = lw
            recPanel.addView(lw)
            recTime = Ui.text(this, "◉ 00:00", 28f, red).apply { setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 4f)) }
            recPanel.addView(recTime)
            recPanel.addView(Ui.text(this, "RECORDING WHAT THE PHONE PLAYS · leave and use any app; stop here or from the notification", 11f, Ui.DIM))
            recPanel.addView(Ui.button(this, "■ STOP AND SAVE") { PhoneAudioService.stop(this) }.apply { textSize = 18f })
        } else if (recorder != null) {
            val lw = WaveformView(this).apply {
                live = true
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 64f))
            }
            liveWave = lw
            recPanel.addView(lw)
            recTime = Ui.text(this, "● 00:00", 28f, red).apply { setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 4f)) }
            recPanel.addView(recTime)
            recPanel.addView(Ui.button(this, "■ STOP AND SAVE") { stopRecording() }.apply { textSize = 18f })
        } else {
            liveWave = null; recTime = null
            recPanel.addView(Ui.button(this, "● NEW RECORDING") { if (hasMic()) startRecording() else askMic() }.apply {
                setTextColor(red); textSize = 18f
            })
            recPanel.addView(Ui.button(this, "◉ RECORD WHAT THE PHONE PLAYS") { startPhoneAudio() }.apply {
                setTextColor(Ui.DIM); textSize = 14f
            })
        }
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askMic() {
        pendingRecord = true
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
    }

    @Deprecated("Simple single-permission flow")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (pendingPhone && (requestCode == REQ_MIC || requestCode == REQ_NOTE)) {
            pendingPhone = false
            // Notifications are optional (the recording still runs); the microphone permission is required by Android.
            if (requestCode == REQ_NOTE || grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startPhoneAudio()
            else Toast.makeText(this, "ANDROID NEEDS THE AUDIO PERMISSION TO RECORD THE PHONE", Toast.LENGTH_LONG).show()
            return
        }
        if (requestCode == REQ_PLACE) {
            val f = awaitingPlace; awaitingPlace = null
            if (f != null && Whereabouts.allowed(this)) Whereabouts.now(this) { l -> recWhere = l; nameByPlace(f) }
            return
        }
        if (requestCode != REQ_MIC || !pendingRecord) return
        pendingRecord = false
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                .setTitle("Microphone is off")
                .setMessage("Voice memos need the microphone; nothing else in the app uses it.")
                .setPositiveButton("Open app settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    @Suppress("DEPRECATION")
    private fun startRecording() {
        releasePlayer()
        trimming = false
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
            // where it was made, in the file's own location tag (a few bytes; Photos-style apps read it)
            (Whereabouts.recent(this) ?: recWhere)?.let { r.setLocation(it.latitude.toFloat(), it.longitude.toFloat()); recWhere = it }
            r.prepare()
            r.start()
        } catch (e: Exception) {
            Log.e(TAG, "record failed", e)
            r.release(); file.delete()
            Toast.makeText(this, "COULDN'T START RECORDING", Toast.LENGTH_SHORT).show()
            return
        }
        recorder = r; recFile = file; recStartedAt = SystemClock.elapsedRealtime()
        if (Whereabouts.allowed(this)) Whereabouts.now(this) { if (it != null) recWhere = it }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        expanded = null
        renderRecPanel(); renderList()
        ui.post(level)
    }

    private val level = object : Runnable {
        override fun run() {
            val r = recorder ?: return
            val amp = try { r.maxAmplitude } catch (_: Exception) { 0 }
            liveWave?.addLive(sqrt(amp / 32767f))
            val s = (SystemClock.elapsedRealtime() - recStartedAt) / 1000
            recTime?.text = "%s %02d:%02d".format(if (s % 2L == 0L) "●" else "○", s / 60, s % 60)
            ui.postDelayed(this, 60)
        }
    }

    private fun stopRecording() {
        val r = recorder ?: return
        recorder = null
        ui.removeCallbacks(level)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val f = recFile; recFile = null
        var saved = false
        try { r.stop(); saved = true } catch (_: RuntimeException) { f?.delete() } finally { r.release() }
        renderRecPanel()
        if (saved && f != null) {
            Toast.makeText(this, "SAVED", Toast.LENGTH_SHORT).show()
            reload(expand = f) // new recording opens ready to play, rename or trim
            nameByPlace(f)
        } else {
            Toast.makeText(this, "TOO SHORT · NOT SAVED", Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    // --- Named by where it was made (21 Dec) -----------------------------------------

    private var awaitingPlace: File? = null

    /** Renames a fresh, untitled recording after the street it was made on; leaves it alone otherwise. */
    private fun nameByPlace(f: File) {
        if (!Whereabouts.allowed(this)) {
            val prefs = getSharedPreferences("tlp.voice", MODE_PRIVATE)
            if (!prefs.getBoolean("askedPlace", false) && !isFinishing &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                prefs.edit().putBoolean("askedPlace", true).apply()
                awaitingPlace = f
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_PLACE)
            }
            return
        }
        val app = applicationContext
        val use = { l: android.location.Location? ->
            if (l != null) Whereabouts.place(app, l) { name -> name?.let { renameAfter(f, it) } }
        }
        (recWhere ?: Whereabouts.recent(app))?.let(use) ?: Whereabouts.now(app, use)
    }

    private fun renameAfter(f: File, place: String) {
        if (!f.isFile || !RecordingNames.isUntitled(f.nameWithoutExtension)) return // gone, or renamed by hand meanwhile
        val stem = RecordingNames.sanitize(place.replace("'", "").replace("\u2019", "").replace("&", "and")) ?: return // St Mary's → St Marys
        val taken = (f.parentFile?.list()?.map { it.substringBeforeLast('.') } ?: emptyList()).toSet()
        val target = File(f.parentFile, RecordingNames.unique(stem, taken) + ".m4a")
        if (playerFile?.name == f.name) releasePlayer()
        val when_ = f.lastModified()
        if (!f.renameTo(target)) return
        target.setLastModified(when_)
        durations.remove(f.name)?.let { durations[target.name] = it }
        if (!isDestroyed) reload(expand = if (expanded?.name == f.name) target else expanded)
    }

    companion object {
        private const val REQ_PLACE = 13
        private const val TAG = "TLP/VoiceMemos"
        private const val REQ_MIC = 11
        private const val REQ_NOTE = 12
        const val EXTRA_AUTO_RECORD = "autoRecord"

        fun intent(context: Context, autoRecord: Boolean) =
            Intent(context, RecordingsActivity::class.java).putExtra(EXTRA_AUTO_RECORD, autoRecord)
    }
}
