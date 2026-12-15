package app.siteproof.ui.camera

import app.siteproof.data.photo.EncodedPhoto
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.SavedPhoto
import app.siteproof.domain.model.TimelineEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class CameraViewModelTest {

    private class FakePhotos : PhotoRepository {
        val calls = mutableListOf<Pair<String, String?>>()
        var failWith: Exception? = null
        private var n = 0

        override fun observeTimeline(jobId: String): Flow<List<TimelineEntry>> = emptyFlow()

        override suspend fun addPhoto(jobId: String, entryId: String?, photo: EncodedPhoto): SavedPhoto {
            calls += jobId to entryId
            failWith?.let { throw it }
            n++
            return SavedPhoto(entryId = entryId ?: "entry-1", photoId = "p$n", relativePath = "photos/$jobId/p$n.jpg")
        }

        override suspend fun deletePhoto(photoId: String) = Unit
        override fun fileFor(relativePath: String): File = File("/media", relativePath)
    }

    private val photo = EncodedPhoto(byteArrayOf(1), 3, 4)

    @Test
    fun shotsOfOneVisit_shareTheFirstShotsEntry() = runTest {
        val repo = FakePhotos()
        val vm = CameraViewModel("job", repo, this)
        vm.save(photo)
        vm.save(photo)
        vm.save(photo)
        advanceUntilIdle()

        assertEquals(listOf("job" to null, "job" to "entry-1", "job" to "entry-1"), repo.calls)
        val state = vm.state.value
        assertEquals(3, state.saved)
        assertEquals(0, state.pending)
        assertEquals(File("/media", "photos/job/p3.jpg"), state.lastPhoto)
        assertFalse(state.failed)
    }

    @Test
    fun saveFailure_isReported_andCleared() = runTest {
        val repo = FakePhotos().apply { failWith = IOException("disk full") }
        val vm = CameraViewModel("job", repo, this)
        vm.save(photo)
        advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        assertEquals(0, vm.state.value.saved)
        assertEquals(0, vm.state.value.pending)
        vm.errorShown()
        assertFalse(vm.state.value.failed)
    }

    @Test
    fun deletedJob_closesCamera() = runTest {
        val repo = FakePhotos().apply { failWith = JobNotFoundException("job") }
        val vm = CameraViewModel("job", repo, this)
        vm.save(photo)
        advanceUntilIdle()
        assertTrue(vm.state.value.jobGone)
    }
}
