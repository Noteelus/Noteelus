package com.melanoxy.noteelus.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle

// A button inside a dialog's content, beside what it acts on (Copier le lien): smaller and quieter
// than the dialog's own at its foot
@Composable
fun SmallActionButton(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val bgColor = if (emphasized) Notee.colors.accent.copy(alpha = 0.12f) else Notee.colors.cardBg
    val borderColor = if (emphasized) Notee.colors.accent.copy(alpha = 0.35f) else Notee.colors.border
    val textColor = if (emphasized) Notee.colors.accent else Notee.colors.text
    Text(
        text = label,
        maxLines = 1,
        softWrap = false,
        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = textColor),
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(0.5.dp, borderColor, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
