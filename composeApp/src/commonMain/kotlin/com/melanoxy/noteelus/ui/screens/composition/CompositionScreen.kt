package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import noteelus.composeapp.generated.resources.window_always_on_top
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.stringResource
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCode.NoteeCode
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeBanner.NoteeBanner
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDetails.NoteeDetails
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeDivider.NoteeDivider
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeFrame.NoteeFrame
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeUnknown.NoteeUnknown
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeError.NoteeError
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraph
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeList
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCallout.NoteeCallout
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeQuote.NoteeQuote
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTable
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariable
import com.melanoxy.noteelus.ui.components.items.trafficLightControls.TrafficLightControls
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultElevation
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteelGrayColor
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch


@Composable
fun CompositionScreen(
    compositionUiState: CompositionUiState
) {

    val scrollState = rememberLazyListState()
    val interactionSource = remember { MutableInteractionSource() }
    val scrollbarAlpha = remember { Animatable(0f) }
    var isScrollInProgress by remember { mutableStateOf(false) }

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }.distinctUntilChanged()
            .collect { isScrollInProgress = it }
    }

    val isDragging by interactionSource.collectIsDraggedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    LaunchedEffect(isDragging, isHovered, isScrollInProgress) {
        launch {
            if (isDragging || isHovered || isScrollInProgress) {
                scrollbarAlpha.animateTo(1f)
            } else {
                delay(1000L)
                scrollbarAlpha.animateTo(0f)
            }
        }
    }

    val compositionItems by compositionUiState.compositionItemListStateFlow.collectAsStateWithLifecycle()
    val isFullScreen by compositionUiState.isFullScreenStateFlow.collectAsStateWithLifecycle()


    Card(
        modifier = Modifier.fillMaxSize().padding(top = if (isFullScreen) 0.dp else DefaultPadding)
            .padding(horizontal = if (platformIsDesktop() && !isFullScreen) DefaultPadding else 0.dp),
        shape = RoundedCornerShape(if (platformIsDesktop() && !isFullScreen) CornerShapeInSize else 0.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (platformIsDesktop() && !isFullScreen) DefaultElevation else 0.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = SnowWhiteColor
        )
    ) {

        if (platformIsDesktop()) Column(
            modifier = Modifier.fillMaxWidth().height(SmallIconSize).shadow(
                elevation = if (isFullScreen) 0.dp else DefaultElevation,
            ).background(if (isFullScreen) SnowWhiteColor else SteelGrayColor),
            verticalArrangement = Arrangement.Bottom,

            ) {

            Row(
                modifier = Modifier.fillMaxSize().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ) {

                // The pin keeps the Mac window above the others, lit while it does
                val isAlwaysOnTop by compositionUiState.isAlwaysOnTopStateFlow.collectAsState()
                val pinLabel = stringResource(Res.string.window_always_on_top)
                NoteeTooltip(labelResourceId = Res.string.window_always_on_top) {
                    Icon(
                        imageVector = ActionbarIconPack.Pin,
                        contentDescription = pinLabel,
                        tint = if (isAlwaysOnTop) CoralOrangeColor else StormGrayColor.copy(alpha = 0.45f),
                        modifier = Modifier.size(SmallIconSize * 0.6f)
                            .semantics { selected = isAlwaysOnTop }
                            .clickable { compositionUiState.onToggleAlwaysOnTop() }
                    )
                }

                TrafficLightControls(
                    modifier = Modifier,
                    windowControlButtonsStateFlow = compositionUiState.windowControlButtonsStateFlow
                )

            }

        }

        /*Box(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopEnd
        ) {*/


        // A link of the note opens through the platform, and one it cannot open does nothing
        val platformUriHandler = LocalUriHandler.current
        val uriHandler = remember(platformUriHandler) { NoteeUriHandler(platformUriHandler) }

        CompositionLocalProvider(LocalUriHandler provides uriHandler) {

            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
                contentPadding = PaddingValues(BigPadding)
            ) {

                items(items = compositionItems, key = { item -> item.key }) { item ->
                    NoteeCompositionItem(item = item)
                }
            }

        }


    }


}


// One item of the rendered pane, as the note shows it
@Composable
internal fun NoteeCompositionItem(item: CompositionItem) {

    when (item) {

        is CompositionItem.Title -> NoteeTitle(
            modifier = Modifier, uiState = item.uiState
        )

        is CompositionItem.Quote -> NoteeQuote(
            modifier = Modifier, quote = item.quote
        )

        is CompositionItem.Callout -> NoteeCallout(
            modifier = Modifier, type = item.type, title = item.title, text = item.text
        )

        is CompositionItem.Divider -> NoteeDivider(
            modifier = Modifier
        )

        is CompositionItem.Text -> {
            if (item.text.isNotEmpty()) NoteeInlineText(
                modifier = Modifier, style = NoteeStyle().copy(
                    fontWeight = FontWeight.Normal
                ), text = item.text
            )
        }

        is CompositionItem.ItemList -> NoteeList(
            modifier = Modifier,
            uiState = item.uiState
        )

        is CompositionItem.Table -> NoteeTable(
            modifier = Modifier,
            uiState = item.uiState
        )

        is CompositionItem.Graph -> NoteeGraph(
            modifier = Modifier,
            noteeGraphUiState = item.uiState,
        )

        is CompositionItem.Variable -> NoteeVariable(
            modifier = Modifier,
            uiState = item.uiState
        )

        // What a section or a frame holds is shown as the pane shows it
        is CompositionItem.Details -> NoteeDetails(
            modifier = Modifier,
            title = item.title,
            isOpen = item.isOpen,
            onOpenChange = item.onOpenChange
        ) {
            NoteeCompositionItems(items = item.items)
        }

        is CompositionItem.Frame -> NoteeFrame(
            modifier = Modifier,
            name = item.name,
            hint = item.hint,
            hintArgs = item.hintArgs
        ) {
            NoteeCompositionItems(items = item.items)
        }

        is CompositionItem.Code -> NoteeCode(
            modifier = Modifier,
            code = item.code,
            hint = item.hint
        )

        is CompositionItem.Banner -> NoteeBanner(
            modifier = Modifier,
            text = item.text
        )

        is CompositionItem.Unknown -> NoteeUnknown(
            modifier = Modifier,
            raw = item.raw,
            hint = item.hint,
            hintArgs = item.hintArgs
        )

        is CompositionItem.Error -> NoteeError(
            modifier = Modifier,
            raw = item.raw,
            reason = item.reason,
            reasonArgs = item.reasonArgs
        )

    }
}

// The items inside a section or a frame, one under the other as in the pane. The parser puts 8
// containers at most one inside the other, so that this goes 8 times deep at most
@Composable
private fun NoteeCompositionItems(items: List<CompositionItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(MediumPadding)) {
        items.forEach { item ->
            key(item.key) {
                NoteeCompositionItem(item = item)
            }
        }
    }
}

// Opens the links of the rendered pane through the platform. Compose catches only some of what the
// platform throws: an address it cannot read on desktop, or no browser on Android, would end the app
internal class NoteeUriHandler(private val platformUriHandler: UriHandler) : UriHandler {

    override fun openUri(uri: String) {
        try {
            platformUriHandler.openUri(uri)
        } catch (e: Exception) {
            // Nothing opens, and the note stays as it is
        }
    }

}

/*
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        items(
            items = items,
            key = { item -> item }
        ) { item ->
            val index = items.indexOf(item)
            val backgroundColor = if (index % 2 == 0) {
                Color(0xFFF3F4F6) // Light gray for even items
            } else {
                Color(0xFFE5E7EB) // Darker gray for odd items
            }

            Text(
                text = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = backgroundColor,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(16.dp)
            )
        }
    }
}*/
