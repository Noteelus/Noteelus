package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeStyle

internal enum class AttachmentExtensionFamily {
    Pdf,
    Document,
    Spreadsheet,
    Presentation,
    Archive,
    Code,
    Text,
    Design,
    Calendar,
    Generic,
}

@Immutable
internal data class AttachmentExtensionStyle(
    val family: AttachmentExtensionFamily,
    val badgeLabel: String,
    val accentLight: Color?,
    val accentDark: Color?,
) {
    val isRecognized: Boolean
        get() = accentLight != null && accentDark != null

    fun accent(isDark: Boolean): Color? = if (isDark) accentDark else accentLight
}

internal fun attachmentExtensionStyleOf(fileName: String): AttachmentExtensionStyle {
    val ext = attachmentExtensionOf(fileName).lowercase()
    val badgeLabel = when (ext) {
        "markdown" -> "MD"
        else -> ext.uppercase().take(5)
    }
    return when (ext) {
        "pdf" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Pdf,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFFC9342B),
            accentDark = Color(0xFFEF6B64),
        )
        "doc", "docx", "odt", "rtf", "pages" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Document,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFF2B5EA7),
            accentDark = Color(0xFF6EA8F5),
        )
        "xls", "xlsx", "ods", "numbers", "csv", "tsv" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Spreadsheet,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFF1E7E4B),
            accentDark = Color(0xFF55C484),
        )
        "ppt", "pptx", "odp", "key" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Presentation,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFFCC5526),
            accentDark = Color(0xFFF28C5C),
        )
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Archive,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFFB3741A),
            accentDark = Color(0xFFE5AC4E),
        )
        "json", "xml", "yaml", "yml", "toml", "html", "htm", "css",
        "js", "mjs", "cjs", "ts", "tsx", "jsx", "kt", "kts", "java",
        "py", "rb", "go", "rs", "swift", "c", "cc", "cpp", "h", "hpp",
        "cs", "php", "sh", "bash", "zsh", "sql" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Code,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFF6A4CD8),
            accentDark = Color(0xFFA78BFA),
        )
        "txt", "md", "markdown", "epub", "log" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Text,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFF2B7A88),
            accentDark = Color(0xFF5EC2D0),
        )
        "svg", "fig", "sketch", "psd", "ai", "eps", "ttf", "otf", "woff", "woff2" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Design,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFFBA3378),
            accentDark = Color(0xFFED7BB3),
        )
        "ics", "vcf" -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Calendar,
            badgeLabel = badgeLabel,
            accentLight = Color(0xFF0E7C94),
            accentDark = Color(0xFF4DC0D6),
        )
        else -> AttachmentExtensionStyle(
            family = AttachmentExtensionFamily.Generic,
            badgeLabel = badgeLabel,
            accentLight = null,
            accentDark = null,
        )
    }
}

@Immutable
internal data class AttachmentCardChrome(
    val background: Color,
    val border: Color,
    val accent: Color?,
)

internal fun attachmentCardChrome(
    colors: NoteeColors,
    style: AttachmentExtensionStyle,
    emphasized: Boolean = true,
): AttachmentCardChrome {
    val baseBg = if (colors.isDark) colors.insetBg else Color(0xFFF5F6F8)
    val accent = if (emphasized) style.accent(colors.isDark) else null
    if (accent == null) {
        return AttachmentCardChrome(
            background = baseBg,
            border = colors.cardBorder,
            accent = null,
        )
    }
    val background = if (colors.isDark) {
        accent.copy(alpha = 0.06f).compositeOver(baseBg)
    } else {
        lerp(baseBg, accent, 0.035f)
    }
    val border = lerp(colors.cardBorder, accent, if (colors.isDark) 0.28f else 0.22f)
    return AttachmentCardChrome(
        background = background,
        border = border,
        accent = accent,
    )
}

internal fun Modifier.attachmentCardSurface(
    chrome: AttachmentCardChrome,
    cornerRadius: Dp = 12.dp,
    isDark: Boolean,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val accent = chrome.accent
    return this
        .clip(shape)
        .background(chrome.background)
        .then(
            if (accent != null) {
                Modifier.drawBehind {
                    drawRect(
                        color = accent.copy(alpha = if (isDark) 0.78f else 0.85f),
                        size = Size(3.5.dp.toPx(), size.height),
                    )
                }
            } else {
                Modifier
            }
        )
        .border(1.dp, chrome.border, shape)
}

@Composable
internal fun AttachmentExtensionBadge(
    label: String,
    accent: Color?,
    modifier: Modifier = Modifier,
) {
    if (label.isEmpty()) return
    val colors = Notee.colors
    val shape = RoundedCornerShape(4.dp)
    val bgColor = if (accent != null) {
        accent.copy(alpha = if (colors.isDark) 0.18f else 0.11f)
    } else {
        if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f)
    }
    val borderColor = if (accent != null) {
        accent.copy(alpha = if (colors.isDark) 0.34f else 0.22f)
    } else {
        colors.cardBorder
    }
    val textColor = accent ?: colors.textMuted
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(0.5.dp, borderColor, shape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            style = NoteeStyle().copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 13.sp,
            ),
        )
    }
}
