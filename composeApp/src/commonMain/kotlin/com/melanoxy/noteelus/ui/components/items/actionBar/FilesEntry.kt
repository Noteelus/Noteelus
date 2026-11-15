package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import org.jetbrains.compose.resources.stringResource

// « Fichiers », the way into the files of the notes as a library (docs/design/files-gallery.md,
// « The library »). It is a place of the app, as the explorer and Réglages are, not an action on
// the open note: the bars keep it apart from their actions. Where it stands is a look, drawn both
// ways for the owner (docs/design/files-gallery/library/entry-*):
// - Prominent: on a computer its own card first in the left bar, under the menu sign; on a phone
//   its own row in the drawer, under the actions and over the explorer
// - Discreet: on a computer its own card last, at the foot of the left bar; on a phone an icon in
//   the drawer's header, beside the gear
internal enum class FilesEntryPlace { Prominent, Discreet }

// The one switch between the two
internal var filesEntryPlace = FilesEntryPlace.Prominent

// The phone drawer's row: the whole row is the button
@Composable
internal fun FilesEntryRow(item: ActionStateItem, modifier: Modifier = Modifier) {
    val label = item.labelResourceId?.let { stringResource(it) } ?: ""
    Card(
        modifier = modifier
            .padding(start = DefaultPadding, end = DefaultPadding, top = MediumPadding)
            .fillMaxWidth(),
        shape = CardDefaults.shape,
        colors = CardDefaults.cardColors(containerColor = Notee.colors.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceTint),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics { contentDescription = label }
                .clickable(showRipple = true, role = Role.Button) { item.onClick?.invoke() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = item.imageVector,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                modifier = Modifier.weight(1f),
                text = label,
                maxLines = 1,
                style = NoteeStyle().copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
            )
            Icon(
                imageVector = NoteeIconPack.CaretRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Notee.colors.textSecondary.copy(alpha = 0.7f),
            )
        }
    }
}

// The icon of the phone drawer's header, beside the gear and in its colour; nothing in the look
// that gives « Fichiers » its row
@Composable
fun FilesEntryIcon(actionStateItems: List<ActionStateItem>, modifier: Modifier = Modifier) {
    if (filesEntryPlace != FilesEntryPlace.Discreet) return
    val item = actionStateItems.firstOrNull { it.isAPlace } ?: return
    val label = item.labelResourceId?.let { stringResource(it) } ?: ""
    Icon(
        imageVector = item.imageVector,
        contentDescription = label,
        tint = MaterialTheme.colorScheme.outline,
        modifier = modifier
            .size(IconSize)
            .clickable(role = Role.Button) { item.onClick?.invoke() },
    )
}

// The sign of « Fichiers »: a picture in its frame over the sheet behind it, a gallery of files.
// Drawn in lines as the bars' icons are (Tabler's), and unlike any of them: the stacked sheets of
// the icon pack read as « copy »
val FilesEntrySign: ImageVector by lazy {
    ImageVector.Builder(name = "FilesEntry", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            // The frame in front
            moveTo(9f, 3f)
            lineTo(19f, 3f)
            arcTo(2f, 2f, 0f, false, true, 21f, 5f)
            lineTo(21f, 15f)
            arcTo(2f, 2f, 0f, false, true, 19f, 17f)
            lineTo(9f, 17f)
            arcTo(2f, 2f, 0f, false, true, 7f, 15f)
            lineTo(7f, 5f)
            arcTo(2f, 2f, 0f, false, true, 9f, 3f)
            close()
            // The sheet behind
            moveTo(3f, 8f)
            lineTo(3f, 19f)
            arcTo(2f, 2f, 0f, false, false, 5f, 21f)
            lineTo(16f, 21f)
            // Its hills, and its sun
            moveTo(7f, 13.5f)
            lineTo(10.5f, 10.5f)
            lineTo(14f, 13.5f)
            lineTo(16.5f, 11.5f)
            lineTo(21f, 15f)
            moveTo(16f, 7f)
            lineTo(16.01f, 7f)
        }
    }.build()
}
