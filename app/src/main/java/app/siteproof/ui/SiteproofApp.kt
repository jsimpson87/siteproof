package app.siteproof.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.ui.backup.BackupRoute
import app.siteproof.ui.camera.CameraRoute
import app.siteproof.ui.deleted.RecentlyDeletedRoute
import app.siteproof.ui.components.LocalPhotoLoader
import app.siteproof.ui.editor.JobEditorRoute
import app.siteproof.ui.entry.EntryEditorRoute
import app.siteproof.ui.job.JobDetailRoute
import app.siteproof.ui.jobs.JobsRoute
import app.siteproof.ui.navigation.Route
import app.siteproof.ui.navigation.SiteproofNavHost
import app.siteproof.ui.navigation.rememberBackStack
import app.siteproof.ui.photo.PhotoViewerRoute
import app.siteproof.ui.voice.LocalVoicePlayer
import app.siteproof.ui.report.ReportRoute
import app.siteproof.ui.settings.BusinessProfileRoute
import app.siteproof.ui.settings.SettingsRoute
import app.siteproof.ui.voice.RecordRoute
import kotlinx.coroutines.launch

/**
 * Root composable: hosts navigation between Jobs, Job detail, the job editor,
 * the camera, the photo viewer, the note/measurement editor, the voice
 * recorder, the client report, Settings, the business profile, backup and
 * restore, and Recently deleted.
 * One app-level snackbar host so "moved to Recently deleted · Undo" survives
 * leaving the deleted job's screen.
 */
@Composable
fun SiteproofApp(container: AppContainer) {
    val backStack = rememberBackStack()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedMessage = stringResource(R.string.jobs_deleted_snackbar)
    val undoLabel = stringResource(R.string.action_undo)

    CompositionLocalProvider(
        LocalPhotoLoader provides container.photoLoader,
        LocalVoicePlayer provides container.voicePlayer,
    ) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            SiteproofNavHost(backStack) { route ->
                when (route) {
                    Route.Jobs -> JobsRoute(
                        container = container,
                        snackbarHostState = snackbarHostState,
                        onOpenJob = { backStack.push(Route.JobDetail(it)) },
                        onNewJob = { backStack.push(Route.JobEditor(null)) },
                        onSettings = { backStack.push(Route.Settings) },
                        onRecentlyDeleted = { backStack.push(Route.RecentlyDeleted) },
                    )
                    Route.Settings -> SettingsRoute(
                        container = container,
                        onBack = { backStack.pop() },
                        onBusinessProfile = { backStack.push(Route.BusinessProfile) },
                        onBackup = { backStack.push(Route.Backup) },
                        onRecentlyDeleted = { backStack.push(Route.RecentlyDeleted) },
                    )
                    Route.BusinessProfile -> BusinessProfileRoute(
                        container = container,
                        onClose = { backStack.pop() },
                    )
                    Route.RecentlyDeleted -> RecentlyDeletedRoute(
                        container = container,
                        onBack = { backStack.pop() },
                    )
                    Route.Backup -> BackupRoute(
                        container = container,
                        files = container.backupFiles,
                        onBack = { backStack.pop() },
                    )
                    is Route.JobDetail -> JobDetailRoute(
                        container = container,
                        jobId = route.jobId,
                        onBack = { backStack.pop() },
                        onEdit = { backStack.push(Route.JobEditor(it)) },
                        onTakePhoto = { backStack.push(Route.Camera(it)) },
                        onOpenPhoto = { jobId, photoId -> backStack.push(Route.Photo(jobId, photoId)) },
                        onAddEntry = { jobId, kind -> backStack.push(Route.Entry(jobId, kind, null)) },
                        onOpenEntry = { jobId, entry -> backStack.push(Route.Entry(jobId, entry.kind, entry.id)) },
                        onRecord = { backStack.push(Route.Record(it)) },
                        onReport = { backStack.push(Route.Report(it)) },
                        onDeleted = { id ->
                            backStack.pop()
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = deletedMessage,
                                    actionLabel = undoLabel,
                                    duration = SnackbarDuration.Long,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    runCatching { container.jobRepository.restore(id) }
                                }
                            }
                        },
                    )
                    is Route.JobEditor -> JobEditorRoute(
                        container = container,
                        jobId = route.jobId,
                        onClose = { backStack.pop() },
                        onSaved = { id ->
                            // New job: land on its detail screen. Edit: go back to it.
                            if (route.jobId == null) backStack.replaceTop(Route.JobDetail(id)) else backStack.pop()
                        },
                    )
                    is Route.Camera -> CameraRoute(
                        container = container,
                        jobId = route.jobId,
                        onClose = { backStack.pop() },
                    )
                    is Route.Record -> RecordRoute(
                        container = container,
                        jobId = route.jobId,
                        onClose = { backStack.pop() },
                    )
                    is Route.Report -> ReportRoute(
                        container = container,
                        jobId = route.jobId,
                        onBack = { backStack.pop() },
                    )
                    is Route.Entry -> EntryEditorRoute(
                        container = container,
                        jobId = route.jobId,
                        kind = route.kind,
                        entryId = route.entryId,
                        onClose = { backStack.pop() },
                    )
                    is Route.Photo -> PhotoViewerRoute(
                        container = container,
                        jobId = route.jobId,
                        photoId = route.photoId,
                        onBack = { backStack.pop() },
                    )
                }
            }
            // Only Jobs has its own Scaffold; this host covers snackbars shown elsewhere.
            if (backStack.entries.lastOrNull() != Route.Jobs) {
                SnackbarHost(
                    snackbarHostState,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
                )
            }
        }
    }
}
}
