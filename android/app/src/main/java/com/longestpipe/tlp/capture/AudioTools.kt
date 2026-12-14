package com.longestpipe.tlp.capture

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decoding for the waveform, lossless trimming, durations. Blocking: call off the main thread. */
object AudioTools {
    private const val TAG = "TLP/Audio"

    fun durationMs(f: File): Long = try {
        MediaMetadataRetriever().run {
            try {
                setDataSource(f.absolutePath)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally { release() }
        }
    } catch (_: Exception) { 0L }

    /** Waveform peaks (0..1), cached in [cacheDir] per file name, size and date. */
    fun peaks(f: File, buckets: Int, cacheDir: File): FloatArray? {
        val dir = File(cacheDir, "waves").apply { mkdirs() }
        val cache = File(dir, "${(f.name + f.length() + f.lastModified() + buckets).hashCode()}.bin")
        if (cache.isFile) try {
            DataInputStream(cache.inputStream().buffered()).use { s -> return FloatArray(s.readInt()) { s.readFloat() } }
        } catch (_: Exception) { cache.delete() }
        val p = decodePeaks(f, buckets) ?: return null
        try {
            DataOutputStream(cache.outputStream().buffered()).use { s -> s.writeInt(p.size); p.forEach(s::writeFloat) }
        } catch (_: Exception) { }
        return p
    }

    private fun audioTrack(ex: MediaExtractor): Int? =
        (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }

    private fun decodePeaks(f: File, buckets: Int): FloatArray? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            ex.setDataSource(f.absolutePath)
            val t = audioTrack(ex) ?: return null
            ex.selectTrack(t)
            val fmt = ex.getTrackFormat(t)
            var channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(fmt, null, null, 0)
            c.start()
            val acc = PeakAccumulator(buckets)
            val info = MediaCodec.BufferInfo()
            var shorts = ShortArray(8192)
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = c.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED ->
                        channels = c.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    o >= 0 -> {
                        if (info.size > 0) {
                            val out = c.getOutputBuffer(o)!!
                            out.position(info.offset); out.limit(info.offset + info.size)
                            val sb = out.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val count = sb.remaining()
                            if (shorts.size < count) shorts = ShortArray(count)
                            sb.get(shorts, 0, count)
                            acc.add(shorts, count, channels.coerceAtLeast(1))
                        }
                        c.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            acc.result()
        } catch (e: Exception) {
            Log.w(TAG, "waveform decode failed", e); null
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            ex.release()
        }
    }

    /**
     * Copies the audio between [startUs] and [endUs] into [dst] without re-encoding
     * (AAC frames are copied as they are, so there's no quality loss). The source is untouched.
     */
    fun trim(src: File, dst: File, startUs: Long, endUs: Long): Boolean {
        val ex = MediaExtractor()
        var mux: MediaMuxer? = null
        var started = false
        return try {
            ex.setDataSource(src.absolutePath)
            val t = audioTrack(ex) ?: return false
            ex.selectTrack(t)
            val fmt = ex.getTrackFormat(t)
            val m = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mux = m
            val out = m.addTrack(fmt)
            m.start(); started = true
            ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val size = if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 256 * 1024
            val buf = ByteBuffer.allocate(maxOf(size, 64 * 1024))
            val info = MediaCodec.BufferInfo()
            var first = -1L
            var wrote = 0
            while (true) {
                val n = ex.readSampleData(buf, 0)
                if (n < 0) break
                val time = ex.sampleTime
                if (time > endUs) break
                if (time >= startUs) {
                    if (first < 0) first = time
                    val key = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    info.set(0, n, time - first, key)
                    m.writeSampleData(out, buf, info)
                    wrote++
                }
                ex.advance()
            }
            wrote > 0
        } catch (e: Exception) {
            Log.w(TAG, "trim failed", e); false
        } finally {
            try { if (started) mux?.stop() } catch (_: Exception) { }
            try { mux?.release() } catch (_: Exception) { }
            ex.release()
        }
    }
}
