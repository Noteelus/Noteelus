package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.core.designsystem.utils.RoundedCutoutShape
import com.melanoxy.noteelus.ui.screens.settings.AppUpdateBadgeDot
import com.melanoxy.noteelus.ui.screens.settings.LocalAppUpdater
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Transfer
import com.melanoxy.noteelus.core.designsystem.theme.ActionBarSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_bar_drawer
import com.melanoxy.noteelus.core.resources.action_bar_switch_view
import org.jetbrains.compose.resources.stringResource

@Composable
fun MobileActionBar(
    modifier: Modifier,
    actionBarUiState: ActionBarUiState,
) {


    val drawerLabel = stringResource(Res.string.action_bar_drawer)
    val switchLabel = stringResource(Res.string.action_bar_switch_view)
    val hasUpdate = LocalAppUpdater.current?.state?.collectAsState()?.value?.advertisedUpdate != null
    BoxWithConstraints(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(DefaultPadding)
    ) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCutoutShape())
                // Its own colour: the pane's header colour was dark on the dark bar in a dark theme
                .background(Notee.colors.inverseBarGrip)
                // The whole long part is the button, as it looks; the switch button and the menu
                // sign above it keep their own targets
                .clickable(onClickLabel = drawerLabel) {
                    actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                }
        )


        Icon(
            ActionbarIconPack.Transfer,
            contentDescription = switchLabel,
            modifier = Modifier
                .padding(end = maxWidth * 0.02f)
                .padding(bottom = maxHeight - maxHeight * 0.75f + DefaultPadding, top = 2.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                .align(Alignment.TopEnd)
                .height(maxHeight * 0.75f)
                .width(maxWidth * 0.25f)
                .padding(1.dp)
                .clickable {
                    actionBarUiState.onActionClick(ActionBarAction.OnToggleSwitchViewButtonClicked)
                },
            tint = MaterialTheme.colorScheme.onPrimary
        )


        Box(
            modifier = Modifier
                .padding(DefaultPadding)
                .clip(RoundedCornerShape(4.dp))
                .align(Alignment.TopStart)
                .aspectRatio(1f)
                .wrapContentSize()
                .clickable {
                    actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                }
        ) {

            Icon(
                ActionbarIconPack.Menu2,
                contentDescription = null,
                modifier = Modifier.size(ActionBarSize).offset(x = 2.dp, y = 2.dp),
                tint = Notee.colors.inverseBarGripContent.copy(alpha = 0.1f)
            )

            Icon(
                ActionbarIconPack.Menu2,
                contentDescription = drawerLabel,
                modifier = Modifier.size(ActionBarSize),
                tint = Notee.colors.inverseBarGripContent,
            )

            if (hasUpdate) {
                AppUpdateBadgeDot(
                    ringColor = Notee.colors.inverseBarGrip,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = (-1).dp, y = 1.dp),
                )
            }

        }

    }
}