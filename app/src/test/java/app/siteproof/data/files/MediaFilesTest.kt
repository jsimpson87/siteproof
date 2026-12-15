package app.siteproof.data.files

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val files by lazy { MediaFiles(temp.newFolder("media")) }

    @Test
    fun write_createsFoldersAndRecordsSizeAndSha256() {
        val bytes = "hello".toByteArray()
        val written = files.write("photos/job-1/a.jpg", bytes)
        assertEquals(5L, written.sizeBytes)
        // sha256("hello")
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", written.sha256)
        assertArrayEquals(bytes, files.fileFor("photos/job-1/a.jpg").readBytes())
    }

    @Test
    fun write_leavesNoTemporaryFileBehind() {
        files.write("photos/job-1/a.jpg", byteArrayOf(1, 2, 3))
        val names = files.root.walkTopDown().filter(File::isFile).map { it.name }.toList()
        assertEquals(listOf("a.jpg"), names)
    }

    @Test
    fun delete_removesFile_andMissingFileCountsAsGone() {
        files.write("photos/j/a.jpg", byteArrayOf(1))
        assertTrue(files.delete("photos/j/a.jpg"))
        assertFalse(files.fileFor("photos/j/a.jpg").exists())
        assertTrue(files.delete("photos/j/a.jpg"))
    }

    @Test
    fun unsafePaths_areRejected() {
        listOf("", "/etc/passwd", "../x.jpg", "photos/../../x", "photos//x", "photos\\x", "./x", "a/./b")
            .forEach { assertFalse(it, MediaFiles.isSafeRelativePath(it)) }
        assertTrue(MediaFiles.isSafeRelativePath("photos/job-1/a.jpg"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun fileFor_refusesTraversal() {
        files.fileFor("../outside.jpg")
    }
}
