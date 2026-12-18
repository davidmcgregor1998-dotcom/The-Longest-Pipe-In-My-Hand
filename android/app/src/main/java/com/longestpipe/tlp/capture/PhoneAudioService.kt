package com.longestpipe.tlp.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Records what the phone is playing (YouTube, a synth, a browser…) into Voice Memos as an .m4a,
 * using Android's own playback capture. Only ever started by David from Voice Memos, after
 * Android's "start recording?" prompt; while it runs there is a notification with Stop. Apps
 * that forbid capture (some streaming apps) come through as silence. The microphone is not used.
 */
class PhoneAudioService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    @Volatile private var stopping = false
    private var projection: MediaProjection? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopping = true; return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data: Intent? = intent?.getParcelableExtra(EXTRA_DATA)
        if (code != Activity.RESULT_OK || data == null || Build.VERSION.SDK_INT < 29) { stopSelf(); return START_NOT_STICKY }

        // Android requires the visible notification before the projection is taken.
        val n = notification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTE_ID, n)

        val p = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) } catch (e: Exception) { Log.e(TAG, "projection", e); null }
        if (p == null) { finishUp(null, false); return START_NOT_STICKY }
        projection = p
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopping = true } // stopped from the system (e.g. the cast/record chip)
        }, Handler(Looper.getMainLooper()))

        val out = File(CaptureStorage.recordingsDir(this),
            "phone audio " + SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.UK).format(Date()) + ".m4a")
        running = true; startedAt = System.currentTimeMillis(); level = 0f; stopping = false
        onChange?.invoke()
        worker = Thread({ if (Build.VERSION.SDK_INT >= 29) record(p, out) }, "tlp-phone-audio").apply { start() }
        return START_NOT_STICKY
    }

    @android.annotation.SuppressLint("MissingPermission") // RECORD_AUDIO is checked by Voice Memos before starting
    @android.annotation.TargetApi(29)
    private fun record(p: MediaProjection, out: File) {
        var heard = false
        var saved = false
        var rec: AudioRecord? = null; var codec: MediaCodec? = null; var muxer: MediaMuxer? = null
        try {
            val cfg = AudioPlaybackCaptureConfiguration.Builder(p)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            rec = AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min * 2, 16384))
                .setAudioPlaybackCaptureConfig(cfg).build()

            val mf = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(mf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start()
            }
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            rec.startRecording()

            val info = MediaCodec.BufferInfo()
            val pcm = ByteArray(8192)
            var frames = 0L; var track = -1; var muxing = false; var sentEos = false; var done = false
            var peakWindow = 0
            while (!done) {
                if (!sentEos) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!; buf.clear()
                        val want = minOf(pcm.size, buf.remaining())
                        val n = if (stopping) 0 else rec.read(pcm, 0, want)
                        val pts = frames * 1_000_000L / RATE
                        if (stopping || n < 0) {
                            codec.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); sentEos = true
                        } else {
                            buf.put(pcm, 0, n)
                            codec.queueInputBuffer(i, 0, n, pts, 0)
                            frames += n / 4
                            // loudness for the live waveform, and whether anything came through at all
                            var peak = 0
                            var k = 0
                            while (k + 1 < n) { val s = (pcm[k].toInt() and 0xff) or (pcm[k + 1].toInt() shl 8); val a = abs(s.toShort().toInt()); if (a > peak) peak = a; k += 8 }
                            if (peak > 64) heard = true
                            peakWindow = maxOf(peakWindow, peak)
                            level = peakWindow / 32767f; peakWindow = (peakWindow * 0.6f).toInt()
                        }
                    }
                }
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, 0)
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true; continue }
                    if (o < 0) continue
                    val ob = codec.getOutputBuffer(o)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && muxing) { ob.position(info.offset); ob.limit(info.offset + info.size); muxer.writeSampleData(track, ob, info) }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { done = true; break }
                }
            }
            saved = muxing && frames > RATE / 2
        } catch (e: Exception) {
            Log.e(TAG, "phone audio", e)
        } finally {
            try { rec?.stop() } catch (_: Exception) { }
            rec?.release()
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            try { muxer?.stop() } catch (_: Exception) { saved = false }
            try { muxer?.release() } catch (_: Exception) { }
        }
        if (!saved) out.delete()
        Handler(Looper.getMainLooper()).post { finishUp(if (saved) out else null, heard) }
    }

    private fun finishUp(file: File?, heard: Boolean) {
        try { projection?.stop() } catch (_: Exception) { }
        projection = null
        running = false; level = 0f
        lastResult = if (file == null) Result(null, false) else Result(file, heard)
        onChange?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopping = true
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Recording phone audio", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while Voice Memos records what the phone is playing"
            })
        val stop = PendingIntent.getService(this, 1, Intent(this, PhoneAudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, RecordingsActivity.intent(this, false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Recording phone audio")
            .setContentText("Everything the phone plays goes into Voice Memos. Tap Stop to save.")
            .setOngoing(true).setUsesChronometer(true).setWhen(System.currentTimeMillis())
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "■ Stop and save", stop).build())
            .build()
    }

    data class Result(val file: File?, val heard: Boolean)

    companion object {
        private const val TAG = "TLP/PhoneAudio"
        private const val CHANNEL = "phone_audio"
        private const val NOTE_ID = 52
        private const val RATE = 44_100
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.longestpipe.tlp.PHONE_AUDIO_STOP"

        @Volatile var running = false; private set
        @Volatile var level = 0f; private set
        @Volatile var startedAt = 0L; private set
        @Volatile var lastResult: Result? = null
        /** Voice Memos listens while it's open (main thread). */
        var onChange: (() -> Unit)? = null

        fun start(c: Context, code: Int, data: Intent) {
            val i = Intent(c, PhoneAudioService::class.java).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }

        fun stop(c: Context) { if (running) c.startService(Intent(c, PhoneAudioService::class.java).setAction(ACTION_STOP)) }
    }
}
