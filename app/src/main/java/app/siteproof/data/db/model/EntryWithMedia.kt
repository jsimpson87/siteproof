package app.siteproof.data.db.model

import androidx.room.Embedded
import androidx.room.Relation
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.MediaEntity

/** An entry and its files, loaded together by Room. */
data class EntryWithMedia(
    @Embedded val entry: EntryEntity,
    @Relation(parentColumn = "id", entityColumn = "entry_id")
    val media: List<MediaEntity>,
)
