package app.siteproof.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import app.siteproof.data.db.dao.BackupDao
import app.siteproof.data.db.dao.ClientDao
import app.siteproof.data.db.dao.EntryDao
import app.siteproof.data.db.dao.JobDao
import app.siteproof.data.db.entity.ClientEntity
import app.siteproof.data.db.entity.EntryEntity
import app.siteproof.data.db.entity.JobEntity
import app.siteproof.data.db.entity.MediaEntity
import app.siteproof.data.db.entity.ReportEntity

/**
 * The single local database.
 *
 * Schema rules (see ARCHITECTURE.md):
 * - Every schema change bumps [version], adds a [Migration] to [MIGRATIONS] and
 *   commits the exported JSON in app/schemas.
 * - Destructive fallback is never enabled: a missing migration must fail in
 *   testing, not silently wipe a user's jobs.
 */
@Database(
    entities = [
        ClientEntity::class,
        JobEntity::class,
        EntryEntity::class,
        MediaEntity::class,
        ReportEntity::class,
    ],
    version = SiteproofDatabase.VERSION,
    exportSchema = true,
)
abstract class SiteproofDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun jobDao(): JobDao
    abstract fun entryDao(): EntryDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val FILE_NAME = "siteproof.db"

        /** Schema version. Bump with a migration and a newly exported schema. */
        const val VERSION = 1

        /** All migrations, in order. Empty while the schema is at version 1. */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context): SiteproofDatabase =
            Room.databaseBuilder(context, SiteproofDatabase::class.java, FILE_NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
