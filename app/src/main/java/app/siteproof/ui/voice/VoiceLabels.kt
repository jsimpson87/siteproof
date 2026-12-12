package app.siteproof.ui.voice

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import app.siteproof.R
import app.siteproof.ui.format.DurationLabels

/** "42 seconds", "1 minute 5 seconds", "2 minutes": for TalkBack, where "1:05" reads badly. */
@Composable
fun spokenDuration(ms: Long): String {
    val (minutes, seconds) = DurationLabels.minutesAndSeconds(ms)
    val parts = buildList {
        if (minutes > 0) add(pluralStringResource(R.plurals.duration_minutes, minutes, minutes))
        if (seconds > 0 || minutes == 0) add(pluralStringResource(R.plurals.duration_seconds, seconds, seconds))
    }
    return parts.joinToString(" ")
}
