package app.siteproof.ui.report

import android.content.res.Resources
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.R
import app.siteproof.data.report.GeneratedReport
import app.siteproof.data.report.ReportGenerator
import app.siteproof.data.repository.EntryRepository
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.report.PageSize
import app.siteproof.domain.model.BusinessProfile
import app.siteproof.domain.report.ReportBuilder
import app.siteproof.domain.report.ReportFileName
import app.siteproof.domain.report.ReportOptions
import app.siteproof.domain.report.ReportStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import java.util.Locale

enum class ReportStatus { LOADING, READY, FAILED, NOT_FOUND }

data class ReportUiState(
    val status: ReportStatus = ReportStatus.LOADING,
    val jobTitle: String? = null,
    val photoCount: Int = 0,
    val options: ReportOptions = ReportOptions(),
    /** The latest finished report; kept on screen while a changed one is being made. */
    val report: GeneratedReport? = null,
    /** A report is being made (first time or after an option changed). */
    val working: Boolean = true,
    val saving: Boolean = false,
) {
    val canSend: Boolean get() = status == ReportStatus.READY && report != null && !working && !saving
}

sealed interface ReportEvent {
    data object Saved : ReportEvent
    data object SaveFailed : ReportEvent
}

/**
 * Builds the client report from the job as it is now and remakes it when an
 * option changes. The PDF is written to the cache; saving copies it to a place
 * the user picks, sharing hands it to another app (see [ReportRoute]).
 */
class ReportViewModel(
    jobId: String,
    jobs: JobRepository,
    photos: PhotoRepository,
    entries: EntryRepository,
    business: Flow<BusinessProfile>,
    val generator: ReportGenerator,
    private val strings: ReportStrings,
    private val fileSuffix: String,
    val missingPhotoText: String,
    private val clock: Clock,
    private val locale: Locale,
    private val openOutput: (android.net.Uri) -> OutputStream?,
) : ViewModel() {

    private val _state = MutableStateFlow(ReportUiState())
    val state: StateFlow<ReportUiState> = _state.asStateFlow()

    private val _event = MutableStateFlow<ReportEvent?>(null)
    val event: StateFlow<ReportEvent?> = _event.asStateFlow()

    private val options = MutableStateFlow(ReportOptions())
    private val attempt = MutableStateFlow(0)

    val pageSize: PageSize = PageSize.forLocale(locale)

    init {
        viewModelScope.launch {
            combine(
                jobs.observeJob(jobId),
                photos.observePhotos(jobId),
                entries.observeEntries(jobId),
                combine(options, business, ::Pair),
                attempt,
            ) { job, jobPhotos, jobEntries, settings, _ -> Triple(job, jobPhotos to jobEntries, settings) }
                .collectLatest { (job, content, settings) ->
                    val (chosen, profile) = settings
                    if (job == null) {
                        _state.update { it.copy(status = ReportStatus.NOT_FOUND, working = false) }
                        return@collectLatest
                    }
                    val (jobPhotos, jobEntries) = content
                    _state.update { it.copy(jobTitle = job.title, photoCount = jobPhotos.size, options = chosen, working = true) }
                    try {
                        val document = ReportBuilder.build(job, jobPhotos, jobEntries, chosen, strings, clock.instant(), clock.zone, locale, profile)
                        val report = generator.write(document, pageSize, ReportFileName.of(job.title, fileSuffix), missingPhotoText)
                        _state.update { it.copy(status = ReportStatus.READY, report = report, working = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        _state.update { it.copy(status = ReportStatus.FAILED, report = null, working = false) }
                    }
                }
        }
    }

    fun setIncludePhotos(on: Boolean) = options.update { it.copy(includePhotos = on) }

    fun setShowTimes(on: Boolean) = options.update { it.copy(showTimes = on) }

    fun retry() {
        _state.update { it.copy(status = ReportStatus.LOADING) }
        attempt.update { it + 1 }
    }

    /** Copies the current report to [target], a document the user created with the system file picker. */
    fun saveTo(target: android.net.Uri) {
        val report = _state.value.report ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val ok = try {
                withContext(Dispatchers.IO) {
                    val out = openOutput(target) ?: return@withContext false
                    out.use { stream -> report.file.inputStream().use { it.copyTo(stream) } }
                    true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            _state.update { it.copy(saving = false) }
            _event.value = if (ok) ReportEvent.Saved else ReportEvent.SaveFailed
        }
    }

    fun eventHandled() {
        _event.value = null
    }

    companion object {
        fun factory(
            jobId: String,
            jobs: JobRepository,
            photos: PhotoRepository,
            entries: EntryRepository,
            business: Flow<BusinessProfile>,
            generator: ReportGenerator,
            resources: Resources,
            clock: Clock,
            locale: Locale,
            openOutput: (android.net.Uri) -> OutputStream?,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ReportViewModel(
                    jobId, jobs, photos, entries, business, generator,
                    AndroidReportStrings(resources),
                    resources.getString(R.string.report_file_suffix),
                    resources.getString(R.string.report_pdf_photo_missing),
                    clock, locale, openOutput,
                )
            }
        }
    }
}

/** The PDF's words, from the app's string resources (so they follow the phone's language). */
class AndroidReportStrings(private val resources: Resources) : ReportStrings {
    override val overline: String get() = resources.getString(R.string.report_pdf_overline)
    override val jobNotesHeading: String get() = resources.getString(R.string.report_pdf_job_notes)
    override val completed: String get() = resources.getString(R.string.report_pdf_completed)
    override val empty: String get() = resources.getString(R.string.report_pdf_empty)
    override fun photos(count: Int) = resources.getQuantityString(R.plurals.report_pdf_photos, count, count)
    override fun notes(count: Int) = resources.getQuantityString(R.plurals.report_pdf_notes, count, count)
    override fun measurements(count: Int) = resources.getQuantityString(R.plurals.report_pdf_measurements, count, count)
    override fun prepared(date: String) = resources.getString(R.string.report_pdf_prepared, date)
    override fun preparedBy(business: String, date: String) = resources.getString(R.string.report_pdf_prepared_by, business, date)
    override fun licence(number: String) = resources.getString(R.string.report_pdf_licence, number)
    override fun page(page: Int, pages: Int) = resources.getString(R.string.report_pdf_page, page, pages)
}
