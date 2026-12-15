package app.siteproof.ui.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.backup.BackupCounts
import app.siteproof.data.backup.BackupException
import app.siteproof.data.backup.BackupManager
import app.siteproof.data.backup.BackupProblem
import app.siteproof.data.backup.ExportResult
import app.siteproof.data.backup.RestorePlan
import app.siteproof.data.db.dao.BackupTotals
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** Opens the documents the system file pickers return. Replaced in tests. */
interface BackupFiles {
    fun openOutput(uri: Uri): OutputStream
    fun openInput(uri: Uri): InputStream

    /** The file's size in bytes, if the storage app says. */
    fun size(uri: Uri): Long?

    /** Removes a half-written backup so it is never mistaken for a good one. */
    fun delete(uri: Uri)
}

class ContentResolverBackupFiles(private val resolver: ContentResolver) : BackupFiles {
    override fun openOutput(uri: Uri): OutputStream =
        resolver.openOutputStream(uri, "wt") ?: throw FileNotFoundException("No output for $uri")

    override fun openInput(uri: Uri): InputStream =
        resolver.openInputStream(uri) ?: throw FileNotFoundException("No input for $uri")

    override fun size(uri: Uri): Long? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    }.getOrNull()?.takeIf { it > 0 }

    override fun delete(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }
    }
}

/** What the screen is busy with; [progress] is 0..1, or null when unknown. */
sealed interface BackupTask {
    data object Idle : BackupTask
    data class BackingUp(val progress: Float?) : BackupTask
    data class Checking(val progress: Float?) : BackupTask
    /** The backup passed its checks; waiting for the user to confirm. */
    data class Confirm(val plan: RestorePlan, val uri: Uri) : BackupTask
    data class Restoring(val progress: Float?) : BackupTask
}

/** The outcome of the last backup or restore, shown until dismissed. */
sealed interface BackupNotice {
    data class BackedUp(val result: ExportResult) : BackupNotice
    data object BackupFailed : BackupNotice
    data class Restored(val added: BackupCounts) : BackupNotice
    data object NothingNew : BackupNotice
    /** [problem] is null for an unexpected failure. */
    data class RestoreFailed(val problem: BackupProblem?) : BackupNotice
}

data class BackupUiState(
    val totals: BackupTotals? = null,
    val lastBackupAt: Instant? = null,
    val task: BackupTask = BackupTask.Idle,
    val notice: BackupNotice? = null,
) {
    val busy: Boolean get() = task != BackupTask.Idle
}

class BackupViewModel(
    private val manager: BackupManager,
    private val files: BackupFiles,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(BackupUiState(lastBackupAt = manager.lastBackupAt.value))
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { manager.totals.collect { totals -> _state.update { it.copy(totals = totals) } } }
        viewModelScope.launch { manager.lastBackupAt.collect { at -> _state.update { it.copy(lastBackupAt = at) } } }
    }

    /** Suggested name for a new backup file, e.g. "Siteproof backup 2026-12-15.zip". */
    fun suggestedFileName(): String = "Siteproof backup ${LocalDate.now(clock)}.zip"

    fun backUpTo(uri: Uri) {
        if (_state.value.busy) return
        _state.update { it.copy(task = BackupTask.BackingUp(null), notice = null) }
        viewModelScope.launch {
            val notice = try {
                val output = withContext(Dispatchers.IO) { files.openOutput(uri) }
                val result = manager.export(output) { progress ->
                    _state.update { it.copy(task = BackupTask.BackingUp(progress.fraction)) }
                }
                BackupNotice.BackedUp(result)
            } catch (e: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { files.delete(uri) }
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.IO) { files.delete(uri) }
                BackupNotice.BackupFailed
            }
            _state.update { it.copy(task = BackupTask.Idle, notice = notice) }
        }
    }

    /** Checks the chosen file; asks for confirmation if it would add anything. */
    fun check(uri: Uri) {
        if (_state.value.busy) return
        _state.update { it.copy(task = BackupTask.Checking(null), notice = null) }
        viewModelScope.launch {
            try {
                val size = withContext(Dispatchers.IO) { files.size(uri) }
                val plan = manager.check({ files.openInput(uri) }, size) { progress ->
                    _state.update { it.copy(task = BackupTask.Checking(progress.fraction)) }
                }
                _state.update {
                    if (plan.addsNothing) {
                        it.copy(task = BackupTask.Idle, notice = BackupNotice.NothingNew)
                    } else {
                        it.copy(task = BackupTask.Confirm(plan, uri))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun cancelRestore() {
        _state.update { if (it.task is BackupTask.Confirm) it.copy(task = BackupTask.Idle) else it }
    }

    fun confirmRestore() {
        val confirm = _state.value.task as? BackupTask.Confirm ?: return
        _state.update { it.copy(task = BackupTask.Restoring(null)) }
        viewModelScope.launch {
            try {
                val size = withContext(Dispatchers.IO) { files.size(confirm.uri) }
                val added = manager.restore(confirm.plan, { files.openInput(confirm.uri) }, size) { progress ->
                    _state.update { it.copy(task = BackupTask.Restoring(progress.fraction)) }
                }
                _state.update { it.copy(task = BackupTask.Idle, notice = BackupNotice.Restored(added)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun fail(e: Exception) {
        val problem = (e as? BackupException)?.problem
        _state.update { it.copy(task = BackupTask.Idle, notice = BackupNotice.RestoreFailed(problem)) }
    }

    companion object {
        fun factory(manager: BackupManager, files: BackupFiles, clock: Clock): ViewModelProvider.Factory = viewModelFactory {
            initializer { BackupViewModel(manager, files, clock) }
        }
    }
}
