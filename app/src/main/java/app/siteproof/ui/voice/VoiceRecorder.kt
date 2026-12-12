package app.siteproof.ui.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import kotlin.math.sqrt

/** Records one voice note. Behind an interface so tests use a fake. Called on the main thread. */
interface VoiceRecorder {
    /** Starts recording to [target]. @throws Exception if the microphone can't be used. */
    fun start(target: File)

    /** Time recorded so far. */
    fun elapsedMs(): Long

    /** Loudness since the last call, 0 (silence) to 1. */
    fun level(): Float

    /**
     * Stops and finishes the file. Returns the recording's length.
     * @throws Exception if nothing usable was recorded.
     */
    fun stop(): Long

    /** Stops without keeping anything. Safe to call at any time, more than once. */
    fun release()
}

/** AAC in MPEG-4 (.m4a), mono, 44.1 kHz, 64 kbit/s: clear speech at about 0.5 MB a minute. */
class MediaRecorderVoiceRecorder(private val context: Context) : VoiceRecorder {
    private var recorder: MediaRecorder? = null
    private var startedAt = 0L

    override fun start(target: File) {
        check(recorder == null) { "Already recording" }
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(64_000)
            r.setOutputFile(target.path)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            throw e
        }
        recorder = r
        startedAt = SystemClock.elapsedRealtime()
    }

    override fun elapsedMs(): Long = if (recorder == null) 0L else SystemClock.elapsedRealtime() - startedAt

    override fun level(): Float {
        val amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        // Square root so quiet speech still shows; amplitude is 0..32767.
        return sqrt((amplitude / 32_767f).coerceIn(0f, 1f))
    }

    override fun stop(): Long {
        val r = recorder ?: error("Not recording")
        val length = elapsedMs()
        recorder = null
        try {
            r.stop() // throws if no audio was captured (e.g. stopped at once)
        } finally {
            r.release()
        }
        return length
    }

    override fun release() {
        recorder?.let { r ->
            runCatching { r.stop() }
            r.release()
        }
        recorder = null
    }
}

fun hasMicrophonePermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
