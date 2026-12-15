package app.siteproof.domain.model

/**
 * The tradesperson's own business, shown at the top of every client report
 * (S-1). Everything is optional: a report with no profile looks as it did
 * before. Stored on the phone only, never sent anywhere.
 */
data class BusinessProfile(
    val details: BusinessDetails = BusinessDetails(),
    /** The logo under the media folder (`branding/…png`), or null when there is none. */
    val logoPath: String? = null,
    /** Logo width / height, so reports can size it without opening the file. */
    val logoAspect: Float = 1f,
) {
    val isEmpty: Boolean get() = details.normalized() == BusinessDetails() && logoPath == null
}

/** The words of a business profile, as typed. */
data class BusinessDetails(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val licenceNumber: String = "",
) {
    fun normalized(): BusinessDetails = BusinessDetails(
        name = name.trim(),
        phone = phone.trim(),
        email = email.trim(),
        // Addresses may run over lines; blank lines and trailing spaces are dropped.
        address = address.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
        licenceNumber = licenceNumber.trim(),
    )

    fun value(field: BusinessField): String = when (field) {
        BusinessField.NAME -> name
        BusinessField.PHONE -> phone
        BusinessField.EMAIL -> email
        BusinessField.ADDRESS -> address
        BusinessField.LICENCE -> licenceNumber
    }

    /** Problems with the (normalized) details; empty when they can be saved. */
    fun validate(): Map<BusinessField, BusinessFieldError> {
        val clean = normalized()
        val errors = mutableMapOf<BusinessField, BusinessFieldError>()
        BusinessField.entries.forEach { field ->
            if (clean.value(field).length > field.maxLength) errors[field] = BusinessFieldError.TOO_LONG
        }
        if (BusinessField.EMAIL !in errors && clean.email.isNotEmpty() && !looksLikeEmail(clean.email)) {
            errors[BusinessField.EMAIL] = BusinessFieldError.INVALID
        }
        return errors
    }

    companion object {
        /** Something@something.something, no spaces: catches typos without rejecting real addresses. */
        fun looksLikeEmail(text: String): Boolean {
            if (text.any { it.isWhitespace() }) return false
            val at = text.lastIndexOf('@')
            if (at <= 0 || text.indexOf('@') != at) return false
            val domain = text.substring(at + 1)
            val dot = domain.lastIndexOf('.')
            return dot > 0 && dot < domain.length - 1
        }
    }
}

enum class BusinessField(val maxLength: Int) {
    NAME(80),
    PHONE(40),
    EMAIL(120),
    ADDRESS(200),
    LICENCE(60),
}

enum class BusinessFieldError { TOO_LONG, INVALID }
