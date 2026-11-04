package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.theme.AshGrayColor
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.DefaultTitleTextSize
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.about_app_name
import noteelus.composeapp.generated.resources.about_crash_log
import noteelus.composeapp.generated.resources.about_crash_log_clear
import noteelus.composeapp.generated.resources.about_crash_log_copy
import noteelus.composeapp.generated.resources.about_licences
import noteelus.composeapp.generated.resources.about_no_crash
import org.jetbrains.compose.resources.stringResource

@Composable
fun AboutSection(
    version: String,
    crashLog: String?,
    onCopy: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isLicencesOpen by remember { mutableStateOf(false) }
    var noticesText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isLicencesOpen) {
        if (isLicencesOpen && noticesText == null) {
            noticesText = Res.readBytes("files/third_party_notices.md").decodeToString()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BigPadding)
    ) {
        // 1. « Noteelus » and the version
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(MediumPadding)
        ) {
            Text(
                text = stringResource(Res.string.about_app_name),
                style = NoteeStyle().copy(
                    fontSize = DefaultTitleTextSize,
                    fontWeight = FontWeight.Bold,
                    color = RavenBlackColor
                )
            )
            Text(
                text = version,
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize,
                    fontWeight = FontWeight.Medium,
                    color = AshGrayColor
                )
            )
        }

        // 2. « Licences » / « Licences »: a row that opens and closes the notices text
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(SteamyGrayColor.copy(0.3f))
                    .clickable(role = Role.Button) { isLicencesOpen = !isLicencesOpen }
                    .padding(MediumPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    modifier = Modifier.size(SmallIconSize).rotate(if (isLicencesOpen) 90f else 0f),
                    imageVector = NoteeIconPack.CaretRight,
                    contentDescription = null,
                    tint = RavenBlackColor
                )
                Spacer(modifier = Modifier.width(MediumPadding))
                Text(
                    text = stringResource(Res.string.about_licences),
                    style = NoteeStyle().copy(
                        color = RavenBlackColor,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            if (isLicencesOpen && noticesText != null) {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = MediumPadding)
                ) {
                    Text(
                        text = noticesText!!,
                        style = EditorStyle().copy(
                            fontWeight = FontWeight.Normal,
                            color = RavenBlackColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize))
                            .padding(MediumPadding)
                    )
                }
            }
        }

        // 3. « Journal de plantage » / « Crash log »
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MediumPadding)
        ) {
            Text(
                text = stringResource(Res.string.about_crash_log),
                style = NoteeStyle().copy(
                    fontSize = MediumTextSize,
                    fontWeight = FontWeight.SemiBold,
                    color = RavenBlackColor
                )
            )

            if (crashLog.isNullOrBlank()) {
                Text(
                    text = stringResource(Res.string.about_no_crash),
                    style = NoteeStyle().copy(
                        fontSize = DefaultTextSize,
                        fontWeight = FontWeight.Normal,
                        color = AshGrayColor
                    )
                )
            } else {
                val displayedLog = crashLog.takeLast(4000)
                SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = displayedLog,
                        style = EditorStyle().copy(
                            fontWeight = FontWeight.Normal,
                            color = RavenBlackColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                            .background(SteamyGrayColor.copy(0.3f), RoundedCornerShape(CornerShapeInSize))
                            .padding(MediumPadding)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(MediumPadding)
                ) {
                    Button(
                        onClick = { onCopy(crashLog) },
                        shape = RoundedCornerShape(CornerShapeInSize),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = stringResource(Res.string.about_crash_log_copy),
                            style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onPrimary)
                        )
                    }

                    Button(
                        onClick = onClear,
                        shape = RoundedCornerShape(CornerShapeInSize),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Text(
                            text = stringResource(Res.string.about_crash_log_clear),
                            style = NoteeStyle().copy(color = MaterialTheme.colorScheme.onSecondary)
                        )
                    }
                }
            }
        }
    }
}
