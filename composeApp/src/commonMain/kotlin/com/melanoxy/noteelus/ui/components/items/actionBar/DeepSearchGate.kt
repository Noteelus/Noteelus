package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.GatedDeepSearchCorpusFlow
import kotlinx.coroutines.flow.StateFlow

/** The deep-search corpus, held and collected only while a search is active; empty otherwise. */
@Composable
internal fun rememberGatedDeepSearchCorpus(
    corpusStateFlow: StateFlow<DeepSearchCorpus>,
    isActive: Boolean,
): DeepSearchCorpus {
    DisposableEffect(corpusStateFlow, isActive) {
        val gated = corpusStateFlow as? GatedDeepSearchCorpusFlow
        if (isActive && gated != null) {
            gated.acquire()
            onDispose { gated.release() }
        } else {
            onDispose {}
        }
    }
    return if (isActive) {
        corpusStateFlow.collectAsState().value
    } else {
        DeepSearchCorpus()
    }
}

/** Note uuid by note id, for every note the deep search may show: keychains and locked containers are left out. */
internal fun SpacesTree.noteUuidByNoteId(): Map<Long, String> = buildMap {
    for (branch in spaces) {
        for (cb in branch.tree.containers) {
            if (cb.container.isKeychain || cb.isLocked) continue
            for (fb in cb.folders) {
                for (n in fb.notes) put(n.id, n.uuid)
            }
            for (n in cb.notes) put(n.id, n.uuid)
        }
        for (fb in branch.tree.folders) {
            for (n in fb.notes) put(n.id, n.uuid)
        }
    }
}
