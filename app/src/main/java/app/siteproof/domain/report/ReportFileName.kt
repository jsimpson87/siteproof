package app.siteproof.domain.report

/** File names for shared and saved reports (pure, unit-tested). */
object ReportFileName {
    private const val MAX_STEM = 80

    /**
     * "Panel upgrade 200 A - work report.pdf": letters (any language), digits,
     * spaces, dots, dashes and underscores from the job title; anything else
     * (slashes, colons, quotes, emoji) is dropped so every app and computer
     * accepts it. Falls back to [suffix] alone when nothing usable is left.
     */
    fun of(title: String, suffix: String): String {
        val clean = { s: String ->
            s.map { if (it.isLetterOrDigit() || it in " ._-") it else ' ' }
                .joinToString("")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '.', '-', '_')
        }
        val safeSuffix = clean(suffix).ifEmpty { "report" }
        val stem = clean(title).take(MAX_STEM - safeSuffix.length - 3).trim(' ', '.', '-', '_')
        return (if (stem.isEmpty()) safeSuffix else "$stem - $safeSuffix") + ".pdf"
    }
}
