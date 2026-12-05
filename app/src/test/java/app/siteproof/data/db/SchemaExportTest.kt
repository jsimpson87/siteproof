package app.siteproof.data.db

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Guards the migration process: the exported schema for the current database
 * version must exist (it is committed and used to write and test migrations).
 */
@RunWith(RobolectricTestRunner::class)
class SchemaExportTest {

    @Test
    fun exportedSchema_existsForCurrentVersion() {
        val version = SiteproofDatabase::class.java
            .getAnnotation(androidx.room.Database::class.java)!!
            .version
        val file = File("schemas/app.siteproof.data.db.SiteproofDatabase/$version.json")

        assertTrue("Missing exported schema ${file.path}; build the app and commit it.", file.exists())
        val json = JSONObject(file.readText())
        assertEquals(version, json.getJSONObject("database").getInt("version"))
    }

    @Test
    fun everyOlderSchemaVersion_isStillCommitted() {
        val version = SiteproofDatabase::class.java
            .getAnnotation(androidx.room.Database::class.java)!!
            .version
        val dir = File("schemas/app.siteproof.data.db.SiteproofDatabase")
        val missing = (1..version).filterNot { File(dir, "$it.json").exists() }
        assertTrue("Schema history has gaps: $missing", missing.isEmpty())
        assertEquals(version - 1, SiteproofDatabase.MIGRATIONS.size)
    }
}
