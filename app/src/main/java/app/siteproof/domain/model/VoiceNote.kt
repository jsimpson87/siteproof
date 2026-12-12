package app.siteproof.domain.model

import java.time.Instant

/** A recorded voice note on a job's timeline, as the app presents it (no database types). */
data class VoiceNote(
    /** The timeline entry's id; also identifies the recording. */
    val id: String,
    val jobId: String,
    /** Path of the audio file under the app's media folder. */
    val relativePath: String,
    /** Length of the recording; 0 if unknown. */
    val durationMs: Long,
    val capturedAt: Instant,
    /** Text of the recording, once on-device transcription exists (V-1). */
    val transcript: String? = null,
)

/** Thrown when an operation targets a voice note that does not exist (any more). */
class VoiceNoteNotFoundException(id: String) : NoSuchElementException("Voice note $id not found")

/** Thrown when a recording handed to the voice store is empty or has no length. */
class InvalidRecordingException(message: String) : IllegalArgumentException(message)
