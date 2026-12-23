package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.notee.noteeBoardAttachmentNamesOf
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds

// The stored names of the files a note's embeds use, ![légende](nom.ext): only names as the app
// stores them, never an address, a path or another file of the data folder
fun attachmentNamesOf(content: String): Set<String> {
    val hasBoard = "```board" in content.lowercase()
    if ("![" !in content && !hasBoard) return emptySet()
    val names = mutableSetOf<String>()
    if ("![" in content) {
        for (line in content.lineSequence()) {
            if ("![" !in line) continue
            readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                if (STORED_NAME.matches(embed.dest)) names += embed.dest
            }
        }
        noteeMapEmbedsIn(content).forEach { embed ->
            if (STORED_NAME.matches(embed.dest)) names += embed.dest
        }
        noteeTableEmbedsIn(content).forEach { embed ->
            if (STORED_NAME.matches(embed.dest)) names += embed.dest
        }
    }
    if (hasBoard) {
        names += noteeBoardAttachmentNamesOf(content)
    }
    return names
}
