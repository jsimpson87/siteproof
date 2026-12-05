package app.siteproof.data.db.entity

// Stored in the database by constant NAME. Never rename or remove a constant
// without a migration that rewrites existing rows; adding new ones is safe.

enum class JobStatus { ACTIVE, COMPLETED, ARCHIVED }

enum class EntryType { PHOTO, NOTE, VOICE, MEASUREMENT }

enum class MediaKind { IMAGE, AUDIO }
