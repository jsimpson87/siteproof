package app.siteproof.ui.voice

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.ui.camera.openAppSettings
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.LiveDot
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.format.DurationLabels
import app.siteproof.ui.theme.SiteproofTheme

/** Always dark, like the camera: a focused, distraction-free moment. */
private val RecordBackground = Color(0xFF0F1215)
private val RecordChrome = Color(0xFF232931)
private val RecordText = Color(0xFFF3F1ED)
private val RecordMuted = Color(0xFF9EA6AF)

@Composable
fun RecordRoute(container: AppContainer, jobId: String, onClose: () -> Unit) {
    val viewModel: RecordViewModel = viewModel(
        factory = RecordViewModel.factory(
            jobId = jobId,
            recorder = { container.voiceRecorderFactory(container.appContext) },
            voice = container.voiceRepository,
            recordDir = container.recordDir,
            clock = container.clock,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Re-checked on resume: the user may come back from settings with access turned on.
    var permitted by remember { mutableStateOf(hasMicrophonePermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permitted = hasMicrophonePermission(context) }
    // Android cuts the microphone off for apps in the background, so leaving the app saves what was said.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.save() }
    LaunchedEffect(permitted) { if (permitted) viewModel.start() }
    // Stopping any playback first: recording and playing at once would record the speaker.
    val player = LocalVoicePlayer.current
    LaunchedEffect(Unit) { player?.stop() }

    RecordScreen(
        state = state,
        permitted = permitted,
        onStop = { viewModel.save() },
        onDiscard = viewModel::discard,
        onClose = onClose,
        onOpenSettings = { openAppSettings(context) },
    )
}

@Composable
fun RecordScreen(
    state: RecordUiState,
    permitted: Boolean,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarIcons(light = true)
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val recording = state.status == RecordStatus.RECORDING
    val cancel = { if (recording) confirmDiscard = true else onDiscard() }
    BackHandler { cancel() }

    // Closes once finished, unless a problem needs to be read first.
    LaunchedEffect(state.status, state.problem, state.stoppedAtLimit) {
        if (state.status == RecordStatus.FINISHED && state.problem == null && !state.stoppedAtLimit) onClose()
    }

    Column(
        modifier
            .fillMaxSize()
            .background(RecordBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            CircleIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.voice_cancel),
                onClick = cancel,
                containerColor = RecordChrome,
                contentColor = RecordText,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                !permitted -> Message(
                    title = stringResource(R.string.voice_permission_title),
                    body = stringResource(R.string.voice_permission_body),
                    action = stringResource(R.string.camera_open_settings),
                    onAction = onOpenSettings,
                )
                state.status == RecordStatus.UNAVAILABLE -> Message(
                    title = stringResource(R.string.voice_record),
                    body = stringResource(R.string.voice_unavailable),
                )
                else -> Recording(state)
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(bottom = 32.dp, top = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (permitted && state.status != RecordStatus.UNAVAILABLE) StopButton(state, onStop)
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.voice_discard_title)) },
            text = { Text(stringResource(R.string.voice_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard()
                }) { Text(stringResource(R.string.voice_discard_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.voice_keep_recording)) }
            },
        )
    }
    val finishedMessage = when {
        state.status != RecordStatus.FINISHED -> null
        state.problem == RecordProblem.SAVE_FAILED -> stringResource(R.string.voice_save_failed)
        state.problem == RecordProblem.JOB_GONE -> stringResource(R.string.voice_job_gone)
        state.stoppedAtLimit -> pluralStringResource(R.plurals.voice_limit_reached, LIMIT_MINUTES, LIMIT_MINUTES)
        else -> null
    }
    if (finishedMessage != null) {
        AlertDialog(
            onDismissRequest = onClose,
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(finishedMessage) },
        )
    }
}

private val LIMIT_MINUTES = (RecordViewModel.MAX_DURATION_MS / 60_000L).toInt()

@Composable
private fun Recording(state: RecordUiState) {
    val accent = SiteproofTheme.colors.heroAccent
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            if (state.status == RecordStatus.RECORDING) LiveDot()
            Text(
                stringResource(
                    when (state.status) {
                        RecordStatus.RECORDING -> R.string.voice_recording
                        RecordStatus.SAVING, RecordStatus.FINISHED -> R.string.voice_saving
                        else -> R.string.voice_starting
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (state.status == RecordStatus.RECORDING) accent else RecordMuted,
            )
        }
        // Not a live region: it changes ten times a second.
        Text(DurationLabels.clock(state.elapsedMs), style = MaterialTheme.typography.displaySmall, color = RecordText)
        LevelMeter(state.levels, accent, Modifier.fillMaxWidth().height(72.dp))
        Text(
            pluralStringResource(R.plurals.voice_limit_hint, LIMIT_MINUTES, LIMIT_MINUTES),
            style = MaterialTheme.typography.bodySmall,
            color = RecordMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/** Recent loudness as bars, newest on the right (real microphone levels, not decoration). */
@Composable
private fun LevelMeter(levels: List<Float>, color: Color, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.voice_level_description)
    Canvas(modifier.semantics { contentDescription = description }) {
        val count = RecordViewModel.LEVEL_HISTORY
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val minHeight = 4.dp.toPx()
        val padded = List(count - levels.size) { 0f } + levels
        padded.forEachIndexed { i, level ->
            val h = (minHeight + (size.height - minHeight) * level.coerceIn(0f, 1f))
            drawRoundRect(
                color = if (i < count - levels.size) RecordChrome else color,
                topLeft = Offset(i * (barWidth + gap), (size.height - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

@Composable
private fun StopButton(state: RecordUiState, onStop: () -> Unit) {
    val colors = SiteproofTheme.colors
    val label = stringResource(R.string.voice_stop_save)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            onClick = onStop,
            enabled = state.status == RecordStatus.RECORDING,
            shape = CircleShape,
            color = colors.heroAccent,
            contentColor = colors.onHeroAccent,
            modifier = Modifier.size(80.dp).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state.status == RecordStatus.SAVING) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp, color = colors.onHeroAccent)
                } else {
                    Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = RecordText)
    }
}

@Composable
private fun Message(title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = RecordText, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = RecordMuted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onAction) { Text(action, color = SiteproofTheme.colors.heroAccent) }
        }
    }
}
