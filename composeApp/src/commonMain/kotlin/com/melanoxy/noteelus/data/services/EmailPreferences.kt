package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings

/**
 * Remembered toggle state for the quick "Send by email" note dialog.
 */
data class EmailNoteOptions(
    val includeBody: Boolean = true,
    val includePdf: Boolean = true,
    val includeAttachments: Boolean = true,
)

class EmailPreferences(private val settings: DeviceSettings) {

    fun load(): EmailNoteOptions = EmailNoteOptions(
        includeBody = settings.boolean(KEY_INCLUDE_BODY) ?: true,
        includePdf = settings.boolean(KEY_INCLUDE_PDF) ?: true,
        includeAttachments = settings.boolean(KEY_INCLUDE_ATTACHMENTS) ?: true,
    )

    fun save(options: EmailNoteOptions) {
        settings.setBoolean(KEY_INCLUDE_BODY, options.includeBody)
        settings.setBoolean(KEY_INCLUDE_PDF, options.includePdf)
        settings.setBoolean(KEY_INCLUDE_ATTACHMENTS, options.includeAttachments)
    }

    private companion object {
        const val KEY_INCLUDE_BODY = "email.includeBody"
        const val KEY_INCLUDE_PDF = "email.includePdf"
        const val KEY_INCLUDE_ATTACHMENTS = "email.includeAttachments"
    }
}
