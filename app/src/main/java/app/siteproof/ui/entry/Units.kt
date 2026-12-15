package app.siteproof.ui.entry

/** One-tap units for the measurement value. */
internal val MeasurementUnits = listOf("m", "cm", "mm", "ft", "in", "m²", "ft²", "°C", "V", "A")

/**
 * Puts [unit] after the number in [value], replacing a unit already there:
 * "3.2" + m → "3.2 m"; "3.2 cm" + m → "3.2 m"; "" + m → "" (nothing to label yet).
 */
internal fun withUnit(value: String, unit: String): String {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return value
    val existing = MeasurementUnits.sortedByDescending { it.length }
        .firstOrNull { trimmed.endsWith(" $it") || (trimmed.endsWith(it) && trimmed.dropLast(it.length).lastOrNull()?.isDigit() == true) }
    val number = if (existing != null) trimmed.dropLast(existing.length).trimEnd() else trimmed
    return "$number $unit"
}
