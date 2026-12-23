package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeWebClipMeta

sealed interface WebClipRefreshResult {
    data class Success(
        val updatedNoteId: Long?,
        val storedImageName: String? = null,
    ) : WebClipRefreshResult

    data class Failure(val reason: String) : WebClipRefreshResult
}

interface WebClipRefresher {
    val isSupported: Boolean
    suspend fun refresh(
        noteId: Long?,
        blockStart: Int,
        blockEnd: Int,
        meta: NoteeWebClipMeta,
        blockOrdinal: Int = -1,
    ): WebClipRefreshResult
}

object UnavailableWebClipRefresher : WebClipRefresher {
    override val isSupported: Boolean = false
    override suspend fun refresh(
        noteId: Long?,
        blockStart: Int,
        blockEnd: Int,
        meta: NoteeWebClipMeta,
        blockOrdinal: Int,
    ): WebClipRefreshResult = WebClipRefreshResult.Failure("Webclip refresh is only available on Desktop")
}
