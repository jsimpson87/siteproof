package app.siteproof.ui.report

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.data.report.GeneratedReport
import app.siteproof.domain.report.PageSize
import app.siteproof.domain.report.ReportPage
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.launch

@Composable
fun ReportRoute(
    container: AppContainer,
    jobId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentLocale()
    val viewModel: ReportViewModel = viewModel(
        factory = ReportViewModel.factory(
            jobId,
            container.jobRepository,
            container.photoRepository,
            container.entryRepository,
            container.businessProfileRepository.profile,
            container.reportGenerator,
            LocalResources.current,
            container.clock,
            locale,
            openOutput = { uri -> container.appContext.contentResolver.openOutputStream(uri, "wt") },
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedText = stringResource(R.string.report_saved)
    val saveFailedText = stringResource(R.string.report_save_failed)
    val noAppText = stringResource(R.string.report_no_app)

    // The system "Save to" picker: the user chooses the folder (Downloads, Drive…); no storage permission needed.
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri ->
        if (uri != null) viewModel.saveTo(uri)
    }

    LaunchedEffect(event) {
        when (event) {
            ReportEvent.Saved -> snackbar.showSnackbar(savedText)
            ReportEvent.SaveFailed -> snackbar.showSnackbar(saveFailedText)
            null -> Unit
        }
        if (event != null) viewModel.eventHandled()
    }

    ReportScreen(
        state = state,
        pageSize = viewModel.pageSize,
        renderPage = { page, widthPx -> viewModel.generator.preview(page, viewModel.pageSize, widthPx, viewModel.missingPhotoText) },
        snackbar = snackbar,
        onBack = onBack,
        onIncludePhotos = viewModel::setIncludePhotos,
        onShowTimes = viewModel::setShowTimes,
        onRetry = viewModel::retry,
        onSave = { state.report?.let { saveLauncher.launch(it.file.name) } },
        onShare = {
            val report = state.report ?: return@ReportScreen
            val shared = shareReport(context, report, state.jobTitle.orEmpty())
            if (!shared) scope.launch { snackbar.showSnackbar(noAppText) }
        },
    )
}

/** Hands the PDF to an app the user picks; false if no app can take it. */
internal fun shareReport(context: Context, report: GeneratedReport, jobTitle: String): Boolean {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", report.file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = PDF
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.report_share_subject, jobTitle))
        clipData = ClipData.newRawUri(report.file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        val chooser = Intent.createChooser(send, context.getString(R.string.report_share_chooser))
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private const val PDF = "application/pdf"

@Composable
fun ReportScreen(
    state: ReportUiState,
    pageSize: PageSize,
    renderPage: suspend (ReportPage, Int) -> Bitmap,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onIncludePhotos: (Boolean) -> Unit,
    onShowTimes: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SiteproofTheme.colors
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(state, onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(18.dp))
                PreviewStage(state, pageSize, renderPage, onRetry)
                Spacer(Modifier.height(16.dp))
                Options(state, onIncludePhotos, onShowTimes)
                Text(
                    stringResource(R.string.report_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.meta,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 20.dp),
                )
            }
            SendBar(enabled = state.canSend, onSave = onSave, onShare = onShare)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
    }
}

@Composable
private fun Header(state: ReportUiState, onBack: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircleIconButton(
            icon = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack,
            containerColor = SiteproofTheme.colors.card,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.report_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            val context = LocalContext.current
            val details = listOfNotNull(
                state.jobTitle,
                state.report?.let { pluralStringResource(R.plurals.report_pages, it.pageCount, it.pageCount) },
                state.report?.let { Formatter.formatShortFileSize(context, it.sizeBytes) },
            ).joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, style = MaterialTheme.typography.bodySmall, color = SiteproofTheme.colors.meta, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PreviewStage(
    state: ReportUiState,
    pageSize: PageSize,
    renderPage: suspend (ReportPage, Int) -> Bitmap,
    onRetry: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(312.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val report = state.report
        when {
            state.status == ReportStatus.NOT_FOUND -> Message(stringResource(R.string.job_not_found), null)
            state.status == ReportStatus.FAILED -> Message(stringResource(R.string.report_failed_title), stringResource(R.string.report_failed_body)) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.report_try_again)) }
            }
            report != null -> Pages(report, pageSize, renderPage)
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                Text(stringResource(R.string.report_preparing), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (state.working && report != null) {
            CircularProgressIndicator(
                Modifier.align(Alignment.TopEnd).padding(14.dp).size(20.dp),
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun Pages(report: GeneratedReport, pageSize: PageSize, renderPage: suspend (ReportPage, Int) -> Bitmap) {
    val pager = rememberPagerState { report.pageCount }
    val description = stringResource(R.string.report_preview_description, pager.currentPage + 1, report.pageCount)
    Box(Modifier.fillMaxSize().semantics { contentDescription = description }) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            Box(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 28.dp), contentAlignment = Alignment.Center) {
                PagePicture(report, index, pageSize, renderPage)
            }
        }
        if (report.pageCount > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(report.pageCount.coerceAtMost(MAX_DOTS)) { i ->
                    val current = i == pager.currentPage.coerceAtMost(MAX_DOTS - 1)
                    Box(
                        Modifier
                            .height(6.dp)
                            .width(if (current) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline),
                    )
                }
            }
        }
    }
}

@Composable
private fun PagePicture(report: GeneratedReport, index: Int, pageSize: PageSize, renderPage: suspend (ReportPage, Int) -> Bitmap) {
    BoxWithConstraints(
        Modifier
            .aspectRatio(pageSize.width / pageSize.height)
            .shadow(10.dp, RoundedCornerShape(4.dp))
            .background(Color.White),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val picture by produceState<Bitmap?>(null, report.file, index, widthPx) {
            value = runCatching { renderPage(report.pages[index], widthPx) }.getOrNull()
        }
        picture?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun Message(title: String, body: String?, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        body?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = SiteproofTheme.colors.meta, textAlign = TextAlign.Center) }
        action()
    }
}

@Composable
private fun Options(state: ReportUiState, onIncludePhotos: (Boolean) -> Unit, onShowTimes: (Boolean) -> Unit) {
    val enabled = state.status != ReportStatus.NOT_FOUND
    Surface(shape = RoundedCornerShape(22.dp), color = SiteproofTheme.colors.card, shadowElevation = 1.dp) {
        Column {
            OptionRow(
                label = stringResource(R.string.report_option_photos),
                hint = if (state.photoCount > 0) {
                    pluralStringResource(R.plurals.report_option_photos_hint, state.photoCount, state.photoCount)
                } else {
                    stringResource(R.string.report_option_photos_none)
                },
                checked = state.options.includePhotos && state.photoCount > 0,
                enabled = enabled && state.photoCount > 0,
                onChange = onIncludePhotos,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainer)
            OptionRow(
                label = stringResource(R.string.report_option_times),
                hint = stringResource(R.string.report_option_times_hint),
                checked = state.options.showTimes,
                enabled = enabled,
                onChange = onShowTimes,
            )
        }
    }
}

@Composable
private fun OptionRow(label: String, hint: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = SiteproofTheme.colors.meta)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SendBar(enabled: Boolean, onSave: () -> Unit, onShare: () -> Unit) {
    Surface(
        color = SiteproofTheme.colors.card,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = onSave,
                enabled = enabled,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = stringResource(R.string.report_save), modifier = Modifier.size(22.dp))
                }
            }
            Button(
                onClick = onShare,
                enabled = enabled,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(painterResource(R.drawable.ic_share), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.report_share), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

private const val MAX_DOTS = 12
