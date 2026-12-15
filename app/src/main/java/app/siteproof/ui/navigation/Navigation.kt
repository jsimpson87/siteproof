package app.siteproof.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.domain.model.EntryKind

/** Every screen in the app. Encoded as text so the back stack survives process death. */
sealed interface Route {
    data object Jobs : Route
    /** Settings (S-1). */
    data object Settings : Route
    /** The business profile shown on reports (S-1). */
    data object BusinessProfile : Route
    /** Backup and restore (B-1). */
    data object Backup : Route
    /** Deleted jobs, kept for 30 days (D-1). */
    data object RecentlyDeleted : Route
    data class JobDetail(val jobId: String) : Route
    /** [jobId] null means "create a new job". */
    data class JobEditor(val jobId: String?) : Route
    data class Camera(val jobId: String) : Route
    /** Voice note recorder. */
    data class Record(val jobId: String) : Route
    /** The client report for a job (R-1). */
    data class Report(val jobId: String) : Route
    /** Full-screen photo viewer, opened at [photoId]. */
    data class Photo(val jobId: String, val photoId: String) : Route
    /** Note or measurement editor; [entryId] null means "add a new one". */
    data class Entry(val jobId: String, val kind: EntryKind, val entryId: String?) : Route
}

internal fun Route.encode(): String = when (this) {
    Route.Jobs -> "jobs"
    Route.Settings -> "settings"
    Route.BusinessProfile -> "business"
    Route.Backup -> "backup"
    Route.RecentlyDeleted -> "deleted"
    is Route.JobDetail -> "job/$jobId"
    is Route.JobEditor -> "edit/${jobId.orEmpty()}"
    is Route.Camera -> "camera/$jobId"
    is Route.Record -> "record/$jobId"
    is Route.Report -> "report/$jobId"
    is Route.Photo -> "photo/$jobId/$photoId"
    is Route.Entry -> "entry/${kind.name}/$jobId/${entryId.orEmpty()}"
}

internal fun decodeRoute(value: String): Route = when {
    value == "settings" -> Route.Settings
    value == "business" -> Route.BusinessProfile
    value == "backup" -> Route.Backup
    value == "deleted" -> Route.RecentlyDeleted
    value.startsWith("job/") && value.length > 4 -> Route.JobDetail(value.removePrefix("job/"))
    value.startsWith("edit/") -> Route.JobEditor(value.removePrefix("edit/").ifEmpty { null })
    value.startsWith("camera/") && value.length > 7 -> Route.Camera(value.removePrefix("camera/"))
    value.startsWith("record/") && value.length > 7 -> Route.Record(value.removePrefix("record/"))
    value.startsWith("report/") && value.length > 7 -> Route.Report(value.removePrefix("report/"))
    value.startsWith("photo/") -> value.removePrefix("photo/").split('/').let { parts ->
        if (parts.size == 2 && parts.all { it.isNotEmpty() }) Route.Photo(parts[0], parts[1]) else Route.Jobs
    }
    value.startsWith("entry/") -> value.removePrefix("entry/").split('/').let { parts ->
        val kind = parts.getOrNull(0)?.let { name -> EntryKind.entries.firstOrNull { it.name == name } }
        if (parts.size == 3 && kind != null && parts[1].isNotEmpty()) Route.Entry(parts[1], kind, parts[2].ifEmpty { null }) else Route.Jobs
    }
    else -> Route.Jobs
}

/** A minimal back stack. The Jobs screen is always at the bottom. */
class BackStack internal constructor(val entries: SnapshotStateList<Route>) {
    val top: Route get() = entries.last()

    fun push(route: Route) {
        entries.add(route)
    }

    /** Removes the top screen; returns false when already at the root. */
    fun pop(): Boolean {
        if (entries.size <= 1) return false
        entries.removeAt(entries.lastIndex) // not removeLast(): unavailable before API 35
        return true
    }

    /** Replaces the top screen (e.g. editor → the job it just created). */
    fun replaceTop(route: Route) {
        entries[entries.lastIndex] = route
    }

    companion object {
        fun of(vararg routes: Route): BackStack =
            BackStack(mutableStateListOf<Route>().apply { addAll(routes.ifEmpty { arrayOf(Route.Jobs) }) })

        internal val Saver = listSaver<BackStack, String>(
            save = { stack -> stack.entries.map { it.encode() } },
            // The recorder is never restored: it would start recording without the user asking.
            restore = { saved -> of(*saved.map(::decodeRoute).filterNot { it is Route.Record }.toTypedArray()) },
        )
    }
}

@Composable
fun rememberBackStack(): BackStack = rememberSaveable(saver = BackStack.Saver) { BackStack.of(Route.Jobs) }

/** Holds one ViewModelStore per back-stack entry so each screen's ViewModels die with it. */
class RouteViewModelStores : ViewModel() {
    private val stores = mutableMapOf<String, ViewModelStore>()

    fun ownerFor(key: String): ViewModelStoreOwner {
        val store = stores.getOrPut(key) { ViewModelStore() }
        return object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }

    fun retainOnly(keys: Set<String>) {
        (stores.keys - keys).forEach { stores.remove(it)?.clear() }
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

private fun keyOf(index: Int, route: Route) = "$index:${route.encode()}"

/** Shows the top route with a horizontal slide; handles system back. */
@Composable
fun SiteproofNavHost(backStack: BackStack, content: @Composable (Route) -> Unit) {
    val stores: RouteViewModelStores = viewModel()
    val holder = rememberSaveableStateHolder()
    val keys = backStack.entries.mapIndexed(::keyOf)

    BackHandler(enabled = backStack.entries.size > 1) { backStack.pop() }

    DisposableEffect(keys) {
        val live = keys.toSet()
        stores.retainOnly(live)
        onDispose { }
    }

    val topIndex = backStack.entries.lastIndex
    AnimatedContent(
        targetState = topIndex to backStack.top,
        contentKey = { (index, route) -> keyOf(index, route) },
        transitionSpec = {
            val forward = targetState.first >= initialState.first
            val direction = if (forward) 1 else -1
            (slideInHorizontally { width -> direction * width / 5 } + fadeIn())
                .togetherWith(slideOutHorizontally { width -> -direction * width / 5 } + fadeOut())
        },
        label = "route",
    ) { (index, route) ->
        val key = keyOf(index, route)
        val owner = remember(key) { stores.ownerFor(key) }
        DisposableEffect(key) {
            onDispose { if (key !in backStack.entries.mapIndexed(::keyOf)) holder.removeState(key) }
        }
        holder.SaveableStateProvider(key) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                content(route)
            }
        }
    }
}
