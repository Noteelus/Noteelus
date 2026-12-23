package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.core.resources.drive_size_tb
import com.melanoxy.noteelus.core.resources.gallery_decimal_separator
import com.melanoxy.noteelus.core.resources.gallery_size_bytes
import com.melanoxy.noteelus.core.resources.gallery_size_gb
import com.melanoxy.noteelus.core.resources.gallery_size_kb
import com.melanoxy.noteelus.core.resources.gallery_size_mb
import kotlin.math.roundToLong
import com.melanoxy.noteelus.core.resources.Res
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.ui.components.fileTree.explorerDateLabel
import kotlin.time.Instant

// Formats an instant in the language's own way, as the explorer's dates are: « 12 nov. 08:36 »
// or « Nov 12, 08:36 », not an ISO date. Also what the Corbeille shows.
internal fun formatDriveDateTime(instant: Instant): String {
    return try {
        explorerDateLabel(instant)
    } catch (_: Throwable) {
        instant.toString()
    }
}

private const val KIB = 1024.0
private const val MIB = KIB * 1024.0
private const val GIB = MIB * 1024.0
private const val TIB = GIB * 1024.0

// Binary units (1024) as Google Drive measures quotas: 15 GiB = « 15 Go », 20 TiB = « 20 To »
@Composable
internal fun driveSizeText(bytes: Long): String {
    val separator = stringResource(Res.string.gallery_decimal_separator)
    fun number(value: Double): String {
        if (value >= 100.0) return value.roundToLong().toString()
        val tenths = (value * 10.0).roundToLong()
        return if (tenths % 10 == 0L) (tenths / 10).toString() else "${tenths / 10}$separator${tenths % 10}"
    }
    return when {
        bytes < 1_024L -> stringResource(Res.string.gallery_size_bytes, bytes.toString())
        bytes < 1_048_576L -> stringResource(Res.string.gallery_size_kb, number(bytes / KIB))
        bytes < 1_073_741_824L -> stringResource(Res.string.gallery_size_mb, number(bytes / MIB))
        bytes < 1_099_511_627_776L -> stringResource(Res.string.gallery_size_gb, number(bytes / GIB))
        else -> stringResource(Res.string.drive_size_tb, number(bytes / TIB))
    }
}
