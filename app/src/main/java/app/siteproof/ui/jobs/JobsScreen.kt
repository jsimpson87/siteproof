package app.siteproof.ui.jobs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobStatus
import app.siteproof.ui.components.EmptyState
import app.siteproof.ui.components.LiveDot
import app.siteproof.ui.components.MonogramTile
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.format.RelativeLabel
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.theme.SiteproofTheme
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@Composable
fun JobsRoute(
    container: AppContainer,
    snackbarHostState: SnackbarHostState,
    onOpenJob: (String) -> Unit,
    onNewJob: () -> Unit,
    onSettings: () -> Unit,
    onRecentlyDeleted: () -> Unit,
) {
    val viewModel: JobsViewModel = viewModel(
        factory = JobsViewModel.factory(container.jobRepository, container.recentlyDeletedRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now = remember(state) { container.clock.instant() }
    JobsScreen(
        state = state,
        now = now,
        zone = container.clock.zone,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::select,
        onOpenJob = onOpenJob,
        onNewJob = onNewJob,
        onSettings = onSettings,
        onRecentlyDeleted = onRecentlyDeleted,
    )
}

@Composable
fun JobsScreen(
    state: JobsUiState,
    now: Instant,
    zone: ZoneId,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (JobStatus) -> Unit,
    onOpenJob: (String) -> Unit,
    onNewJob: () -> Unit,
    onSettings: () -> Unit,
    onRecentlyDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewJob,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                // M3 hides the label text from accessibility services (so the FAB reads
                // the same expanded or collapsed); the icon carries the spoken label.
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.jobs_new)) },
                text = { Text(stringResource(R.string.jobs_new), style = MaterialTheme.typography.labelLarge) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 104.dp,
            ),
        ) {
            item(key = "header") {
                Row(
                    Modifier.padding(start = 24.dp, end = 16.dp, top = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            TimeLabels.headerDate(now.atZone(zone).toLocalDate(), locale),
                            style = MaterialTheme.typography.bodySmall,
                            color = SiteproofTheme.colors.meta,
                        )
                        Text(
                            stringResource(R.string.jobs_title),
                            style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    CircleIconButton(
                        icon = R.drawable.ic_settings,
                        contentDescription = stringResource(R.string.settings_action),
                        onClick = onSettings,
                        containerColor = SiteproofTheme.colors.card,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            state.current?.let { job ->
                item(key = "current") {
                    CurrentJobCard(
                        job = job,
                        now = now,
                        zone = zone,
                        locale = locale,
                        onClick = { onOpenJob(job.id) },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
                    )
                }
            }
            item(key = "tabs") {
                StatusTabs(
                    selected = state.selected,
                    counts = state.counts,
                    onSelect = onSelectTab,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp),
                )
            }
            if (state.isEmpty) {
                item(key = "empty") { TabEmptyState(state.selected) }
            }
            if (state.error) {
                item(key = "error") {
                    Text(
                        stringResource(R.string.error_generic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
            itemsIndexed(state.jobs, key = { _, job -> job.id }) { index, job ->
                JobRow(
                    job = job,
                    trailing = relativeText(job.updatedAt, now, zone, locale),
                    isFirst = index == 0,
                    isLast = index == state.jobs.lastIndex,
                    onClick = { onOpenJob(job.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (state.deletedCount > 0) {
                item(key = "recently-deleted") {
                    RecentlyDeletedLink(
                        count = state.deletedCount,
                        onClick = onRecentlyDeleted,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun relativeText(instant: Instant, now: Instant, zone: ZoneId, locale: Locale): String =
    when (val label = TimeLabels.relative(instant, now, zone, locale)) {
        is RelativeLabel.Time -> label.text
        RelativeLabel.Yesterday -> stringResource(R.string.time_yesterday)
        is RelativeLabel.Weekday -> label.text
        is RelativeLabel.Date -> label.text
    }

@Composable
private fun CurrentJobCard(
    job: Job,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SiteproofTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val started = TimeLabels.timeOrDate(job.startedAt ?: job.createdAt, now, zone, locale)
    val openLabel = stringResource(R.string.jobs_current_open, job.title)
    Surface(
        onClick = onClick,
        shape = shape,
        color = colors.hero,
        contentColor = colors.onHero,
        modifier = modifier
            .fillMaxWidth()
            .shadow(16.dp, shape, ambientColor = colors.hero, spotColor = colors.hero)
            .semantics { contentDescription = openLabel },
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveDot()
                Text(
                    stringResource(R.string.jobs_current_started, started),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.heroAccent,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.onHeroMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                job.title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            subtitle(job)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onHeroMuted)
            }
            countsText(job)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onHeroMuted)
            }
        }
    }
}

private fun subtitle(job: Job): String? =
    listOfNotNull(job.clientName, job.siteAddress).joinToString(" · ").ifEmpty { null }

@Composable
private fun countsText(job: Job): String? {
    val parts = buildList {
        if (job.photoCount > 0) add(pluralStringResource(R.plurals.count_photos, job.photoCount, job.photoCount))
        if (job.noteCount > 0) add(pluralStringResource(R.plurals.count_notes, job.noteCount, job.noteCount))
    }
    return parts.joinToString(" · ").ifEmpty { null }
}

@Composable
private fun StatusTabs(
    selected: JobStatus,
    counts: Map<JobStatus, Int>,
    onSelect: (JobStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        JobStatus.ACTIVE to R.string.jobs_tab_active,
        JobStatus.COMPLETED to R.string.jobs_tab_completed,
        JobStatus.ARCHIVED to R.string.jobs_tab_archived,
    )
    val indicator = MaterialTheme.colorScheme.primary
    val tabsLabel = stringResource(R.string.jobs_tabs_label)
    Row(
        modifier = modifier
            .selectableGroup()
            .semantics { contentDescription = tabsLabel },
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        tabs.forEach { (status, label) ->
            val isSelected = status == selected
            val count = counts[status] ?: 0
            val text = if (status == JobStatus.ACTIVE && count > 0) "${stringResource(label)}  $count" else stringResource(label)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(selected = isSelected, onClick = { onSelect(status) }, role = Role.Tab)
                    .drawBehind {
                        if (isSelected) {
                            val y = size.height - 1.dp.toPx()
                            drawLine(indicator, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else SiteproofTheme.colors.meta,
                )
            }
        }
    }
}

@Composable
private fun JobRow(
    job: Job,
    trailing: String,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val radius = 22.dp
    val shape = RoundedCornerShape(
        topStart = if (isFirst) radius else 0.dp,
        topEnd = if (isFirst) radius else 0.dp,
        bottomStart = if (isLast) radius else 0.dp,
        bottomEnd = if (isLast) radius else 0.dp,
    )
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SiteproofTheme.colors.card)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MonogramTile(job.title)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    job.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = subtitle(job) ?: countsText(job)
                if (sub != null) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = SiteproofTheme.colors.meta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(trailing, style = MaterialTheme.typography.bodySmall, color = SiteproofTheme.colors.meta)
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 82.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.surfaceContainer,
            )
        }
    }
}

/** Quiet link under the list, shown only while something is in Recently deleted (D-1). */
@Composable
private fun RecentlyDeletedLink(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_delete),
            contentDescription = null,
            tint = SiteproofTheme.colors.meta,
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(R.string.deleted_title),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            pluralStringResource(R.plurals.count_jobs, count, count),
            style = MaterialTheme.typography.bodySmall,
            color = SiteproofTheme.colors.meta,
        )
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = SiteproofTheme.colors.meta,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TabEmptyState(status: JobStatus) {
    val (title, body) = when (status) {
        JobStatus.ACTIVE -> R.string.jobs_empty_active_title to R.string.jobs_empty_active_body
        JobStatus.COMPLETED -> R.string.jobs_empty_completed_title to R.string.jobs_empty_completed_body
        JobStatus.ARCHIVED -> R.string.jobs_empty_archived_title to R.string.jobs_empty_archived_body
    }
    EmptyState(stringResource(title), stringResource(body), Modifier.height(240.dp))
}
