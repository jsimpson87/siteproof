package app.siteproof.ui.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException

/** Stands in for MediaRecorder: writes a few bytes and reports whatever length the test sets. */
class FakeVoiceRecorder : VoiceRecorder {
    var elapsed = 0L
    var failStart = false
    var failStop = false
    var released = false
        private set
    var startedTarget: File? = null
        private set
    private var recording = false

    override fun start(target: File) {
        if (failStart) throw IllegalStateException("Microphone busy")
        target.writeBytes(ByteArray(1024) { it.toByte() })
        startedTarget = target
        recording = true
    }

    override fun elapsedMs(): Long = elapsed

    override fun level(): Float = 0.5f

    override fun stop(): Long {
        check(recording)
        recording = false
        if (failStop) throw IOException("stop failed")
        return elapsed
    }

    override fun release() {
        recording = false
        released = true
    }
}

/** Stands in for MediaPlayer: toggles playing for the last path and records what it was asked. */
class FakeVoicePlayer : VoicePlayer {
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state

    override fun toggle(relativePath: String) {
        val s = _state.value
        _state.value = if (s.path == relativePath) s.copy(playing = !s.playing) else PlaybackState(path = relativePath, playing = true)
    }

    override fun stop() {
        _state.value = PlaybackState()
    }

    fun fail(relativePath: String) {
        _state.value = PlaybackState(failedPath = relativePath)
    }
}
