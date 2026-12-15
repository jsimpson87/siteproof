package app.siteproof.domain.model

import java.time.Instant

/** One stored photo. [relativePath] is resolved to a file by the photo repository. */
data class Photo(
    val id: String,
    val entryId: String,
    val relativePath: String,
    val widthPx: Int?,
    val heightPx: Int?,
    val createdAt: Instant,
)

enum class EntryKind { PHOTO, NOTE, VOICE, MEASUREMENT }

/** One item on a job's timeline. Photo entries hold the photos of one camera visit. */
data class TimelineEntry(
    val id: String,
    val kind: EntryKind,
    val caption: String?,
    val body: String?,
    val capturedAt: Instant,
    val photos: List<Photo>,
)

/** Result of saving one photo: the entry it joined (new or existing) and its id. */
data class SavedPhoto(val entryId: String, val photoId: String, val relativePath: String)

/** Thrown when an operation targets a photo that no longer exists. */
class PhotoNotFoundException(id: String) : NoSuchElementException("Photo $id not found")
