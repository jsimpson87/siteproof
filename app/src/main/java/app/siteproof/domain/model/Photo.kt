package app.siteproof.domain.model

import java.time.Instant

/** A photo on a job's timeline, as the app presents it (no database types). */
data class Photo(
    /** The timeline entry's id; also identifies the photo. */
    val id: String,
    val jobId: String,
    /** Path of the image under the app's media folder. */
    val relativePath: String,
    val capturedAt: Instant,
    /** Size as displayed (camera rotation already applied); null if unknown. */
    val widthPx: Int?,
    val heightPx: Int?,
    val caption: String?,
)

/** Thrown when an operation targets a photo that does not exist (any more). */
class PhotoNotFoundException(id: String) : NoSuchElementException("Photo $id not found")

/** Thrown when a file handed to the photo store is not a readable image. */
class InvalidPhotoException(message: String) : IllegalArgumentException(message)
