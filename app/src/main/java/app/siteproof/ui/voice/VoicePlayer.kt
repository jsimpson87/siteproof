package app.siteproof.ui.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.runtime.staticCompositionLocalOf
import app.siteproof.data.files.MediaStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What is playing. [path] is null when nothing is loaded. */
data class PlaybackState(
    val path: String? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    /** A recording that could not be played (missing or damaged file). */
    val failedPath: String? = null,
)

/** Plays one voice note at a time. Behind an interface so tests use a fake. Main thread only. */
interface VoicePlayer {
    val state: StateFlow<PlaybackState>

    /** Plays [relativePath] from the start, or pauses/resumes it if it is the one loaded. */
    fun toggle(relativePath: String)

    /** Stops and unloads whatever is playing. */
    fun stop()
}

val LocalVoicePlayer = staticCompositionLocalOf<VoicePlayer?> { null }

class MediaPlayerVoicePlayer(context: Context, private val storage: MediaStorage) : VoicePlayer {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var ticker: Job? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Speech: other audio pauses while it plays, and a phone call or other app pauses it.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
        }
        .build()

    override fun toggle(relativePath: String) {
        val current = player
        if (current != null && _state.value.path == relativePath) {
            if (current.isPlaying) pause() else resume(current)
            return
        }
        stop()
        val file = runCatching { storage.resolve(relativePath) }.getOrNull()
        if (file == null || !file.isFile) {
            _state.value = PlaybackState(failedPath = relativePath)
            return
        }
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(attributes)
            mp.setDataSource(file.path)
            mp.prepare() // a local file: quick
        } catch (_: Exception) {
            mp.release()
            _state.value = PlaybackState(failedPath = relativePath)
            return
        }
        mp.setOnCompletionListener { stop() }
        mp.setOnErrorListener { _, _, _ ->
            stop()
            _state.value = PlaybackState(failedPath = relativePath)
            true
        }
        player = mp
        _state.value = PlaybackState(path = relativePath)
        resume(mp)
    }

    private fun resume(mp: MediaPlayer) {
        if (audio?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return // e.g. during a call
        mp.start()
        _state.update { it.copy(playing = true) }
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                _state.update { it.copy(positionMs = mp.currentPosition.toLong()) }
                delay(100)
            }
        }
    }

    private fun pause() {
        val mp = player ?: return
        if (mp.isPlaying) mp.pause()
        ticker?.cancel()
        _state.update { it.copy(playing = false, positionMs = mp.currentPosition.toLong()) }
        audio?.abandonAudioFocusRequest(focus)
    }

    override fun stop() {
        ticker?.cancel()
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        if (_state.value.path != null) _state.value = PlaybackState()
        audio?.abandonAudioFocusRequest(focus)
    }
}
