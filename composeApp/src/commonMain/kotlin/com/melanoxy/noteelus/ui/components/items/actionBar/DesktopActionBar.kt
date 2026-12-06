package com.melanoxy.noteelus.ui.components.items.actionBar

import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.melanoxy.noteelus.ui.components.items.drive.shareButtonMenuEntries
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenu
import com.melanoxy.noteelus.ui.components.items.menu.NoteeMenuEntry
import com.melanoxy.noteelus.ui.icons.KeychainIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeMaxSize
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.keysName
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pin
import com.melanoxy.noteelus.ui.icons.actionbariconpack.PinFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.a11y_icon_settings
import noteelus.composeapp.generated.resources.keychain_container_type_keychain
import noteelus.composeapp.generated.resources.lock_padlock
import noteelus.composeapp.generated.resources.window_always_on_top
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.data.update.advertisedUpdate
import com.melanoxy.noteelus.ui.components.space.CollapsedRailSpaceCard
import com.melanoxy.noteelus.ui.screens.settings.AppUpdateBadgeDot
import com.melanoxy.noteelus.ui.screens.settings.LocalAppUpdater

@Composable
fun DesktopActionBar(
    modifier: Modifier,
    actionBarUiState: ActionBarUiState,
    isMac: Boolean = getPlatform().platformOs == PlatformOs.MAC,
) {

    // Outside the bar, which Minimal and the pane alone take out: the panel comes back as it was
    // within the session, and always starts collapsed when the app opens
    val isToggled by actionBarUiState.isExplorerOpenStateFlow.collectAsState()

    // Réglages open the panel on themselves, from the gear or from Cmd+,
    val isSettingsOpen by actionBarUiState.isSettingsOpenStateFlow.collectAsState()
    LaunchedEffect(isSettingsOpen) { if (isSettingsOpen) actionBarUiState.onExplorerOpenChange(true) }
    // So does a tab's « Afficher dans l'explorateur »
    val noteToReveal by actionBarUiState.noteToRevealStateFlow.collectAsState()
    LaunchedEffect(noteToReveal) { if (noteToReveal != null) actionBarUiState.onExplorerOpenChange(true) }

    // The panel's animations are read where the bar is measured and drawn, never while it is
    // composed: each frame of the opening then lays the bar out again without composing it, nor the
    // explorer in it, again (3.7 ms a frame of the main thread before, docs/perf)
    val actionBarMenuIconSizeScale = animateDpAsState(
        targetValue = if (isToggled) IconSize else IconSize * 1.2f,
        animationSpec = spring(),
        label = ""
    )

    val actionBarExpansionSize = animateDpAsState(
        targetValue = if (isToggled) 300.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 850f,
            visibilityThreshold = 0.5.dp,
        ),
        label = "",
    )

    val spaceContentAlpha = animateFloatAsState(
        targetValue = if (isToggled) 1f else 0f,
        animationSpec = tween(
            durationMillis = 150,
            delayMillis = 20,
        ),
    )


// ACTION BAR SHAPE
    // Match the macOS window's bottom-left 16.dp corner inside TwoPaneLayout's 4.dp outer padding
    // so the bottom-left corner stays concentric and never pokes past the rounded window
    val barShape = RoundedCornerShape(
        topStart = 10.dp,
        topEnd = 10.dp,
        bottomEnd = 10.dp,
        bottomStart = if (isMac) CornerShapeMaxSize - DefaultPadding else 10.dp,
    )
    val isDarkTheme = Notee.colors.isDark
    val barBg = if (isDarkTheme) Notee.colors.headerBg else Color(0xFFF4F5F8)
    val barBorder = Notee.colors.cardBorder
    val hasUpdate = LocalAppUpdater.current?.state?.collectAsState()?.value?.advertisedUpdate != null
    Column(
        modifier = modifier.fillMaxHeight().wrapContentHeight()
            .background(barBg, barShape)
            .border(1.dp, barBorder, barShape),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        //CONTENT OF ACTIONBAR

        Column(
            modifier = Modifier.fillMaxHeight().width(IntrinsicSize.Min),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Top section with menu and settings ICONS
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = if (isToggled) 8.dp else DefaultPadding, vertical = DefaultPadding),
                verticalAlignment = Alignment.CenterVertically,
                // Alone in the closed bar, the menu sign sits in its middle, over the cards: at the
                // bar's left edge it looked off, with an odd padding (the owner, 12 November)
                horizontalArrangement = if (isToggled) Arrangement.SpaceBetween else Arrangement.Center,
            ) {

                Column(
                    modifier = Modifier.width(IntrinsicSize.Min),
                ) {
                    // The icon follows the panel, not its own clicks: the three bars while it is closed,
                    // the cross while it is open.
                    AnimatedIcon(animatedIconAnimation = AnimatedIconAnimation.MENU,
                        iconColor = Notee.colors.icon,
                        animationType = AnimationType.CLICK,
                        active = isToggled,
                        modifier = Modifier.sizeReadWhenMeasured { actionBarMenuIconSizeScale.value },
                        onClick = {
                            val opens = !isToggled
                            actionBarUiState.onExplorerOpenChange(opens)
                            // Closing the panel closes Réglages with it
                            if (!opens && isSettingsOpen) actionBarUiState.onCloseSettings()
                            actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked)
                        })

                    if (isToggled) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.outline,
                            thickness = 2.dp
                        )
                    }
                }

                if (isToggled) Text(
                    modifier = Modifier,
                    text = "Noteelus",
                    style = NoteeStyle(),
                    fontWeight = FontWeight.SemiBold,
                )

                if (isToggled) {
                    // Windows and Linux have no title band of the app's own: the padlock and the
                    // pin sit at the right of the open header there. The Mac keeps its title centered.
                    val appLock = currentKoinScope().getOrNull<AppLock>()
                    val userPreferencesRepository = currentKoinScope().getOrNull<UserPreferencesRepository>()
                    val hasLockHere = !isMac && appLock != null && appLock.canLock
                    val hasPinHere = !isMac && userPreferencesRepository != null
                    if (hasLockHere || hasPinHere) {
                        val scope = rememberCoroutineScope()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (hasLockHere) {
                                NoteeIconButton(
                                    icon = ActionbarIconPack.Lock,
                                    onClick = appLock::onPadlock,
                                    tooltip = Res.string.lock_padlock,
                                    size = IconSize,
                                    iconSize = ExplorerHeaderIconSize,
                                    tint = Notee.colors.icon.copy(alpha = 0.72f),
                                )
                            }
                            if (hasPinHere) {
                                ExplorerBarPin(
                                    preferences = userPreferencesRepository,
                                    onToggle = { scope.launch { userPreferencesRepository.toggleAlwaysOnTop() } },
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.size(IconSize))
                    }
                }
            }

            // FOLDER SEARCH SECTION
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(DefaultPadding),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.Center
            ) {

                Column(
                    modifier = Modifier.fillMaxHeight()
                        .padding(horizontal = if (isToggled) DefaultPadding else 0.dp)
                        .clipToBounds()
                        // Measure the explorer once at 300.dp while revealing 0..300.dp so it never
                        // re-layouts at intermediate widths during the opening/closing spring.
                        .revealWidthReadWhenMeasured(fixedChildWidth = 300.dp) { actionBarExpansionSize.value }
                        .alphaReadWhenDrawn { spaceContentAlpha.value }
                ) {

                    if (isToggled) {
                        if (isSettingsOpen) actionBarUiState.settingsContent()
                        else actionBarUiState.explorerContent(actionBarUiState)
                    }

                }

                if (isToggled) Spacer(Modifier.width(4.dp))


                Column(
                    modifier = Modifier.fillMaxHeight().wrapContentWidth()
                        .padding(top = BigPadding, start = 4.dp, end = 4.dp),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {


                    // Soft floating white capsules per category with ambient halo shadows and hairline borders;
                    // « Fichiers » (+ any Keychain vault) shares a bottom capsule above Spaces & Settings.
                    val groups = buildList<List<ActionStateItem>> {
                        var group = mutableListOf<ActionStateItem>()
                        actionBarUiState.actionStateItems.forEach { item ->
                            if (item.imageVector == ActionbarIconPack.Dots) {
                                if (group.isNotEmpty()) add(group)
                                group = mutableListOf()
                            } else group += item
                        }
                        if (group.isNotEmpty()) add(group)
                    }
                    // « Fichiers » is a place, not an action on the open note: its slot stands apart
                    // from the actions', last, at the bar's foot (the owner's choice, FilesEntry.kt)
                    val places = groups.filter { group -> group.any { it.isAPlace } }
                    val capsuleShape = RoundedCornerShape(13.dp)
                    val capsuleBg = if (isDarkTheme) Notee.colors.menuBg else Notee.colors.cardBg
                    val capsuleBorder = if (isDarkTheme) {
                        Notee.colors.border
                    } else {
                        Color(0xFF0F172A).copy(alpha = 0.055f)
                    }
                    val capsuleBorderWidth = if (isDarkTheme) 1.dp else 0.5.dp
                    val railIconTint = if (isDarkTheme) {
                        Notee.colors.icon.copy(alpha = 0.88f)
                    } else {
                        Color(0xFF475569)
                    }
                    val capsuleModifier = Modifier
                        .padding(vertical = 5.dp)
                        .softRailCapsuleShadow(13.dp, isDarkTheme)
                        .background(capsuleBg, capsuleShape)
                        .border(capsuleBorderWidth, capsuleBorder, capsuleShape)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                    val renderActionItem: @Composable (ActionStateItem) -> Unit = { actionItem ->
                        if (actionItem.imageVector == ActionbarIconPack.Share) {
                            var shareMenuOpen by remember { mutableStateOf(false) }
                            val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
                            val canSharePublicly by actionBarUiState.canShareCurrentNotePubliclyStateFlow.collectAsState()
                            val currentOutShare by actionBarUiState.currentNoteSharedOutStateFlow.collectAsState()
                            Box {
                                NoteeIconButtonBox(
                                    onClick = { shareMenuOpen = true },
                                    size = ActionBarButtonSize,
                                    label = actionItem.labelResourceId?.let { stringResource(it) },
                                    tooltip = actionItem.labelResourceId,
                                    shortcut = null,
                                ) {
                                    Icon(
                                        imageVector = actionItem.imageVector,
                                        contentDescription = null,
                                        modifier = Modifier.size(ActionBarIconSize),
                                        tint = actionItem.iconTint ?: railIconTint,
                                    )
                                }
                                if (shareMenuOpen) {
                                    NoteeMenu(
                                        expanded = true,
                                        onDismissRequest = { shareMenuOpen = false },
                                        entries = shareButtonMenuEntries(
                                            isDriveConnected = isDriveConnected,
                                            canShareCurrentNote = canSharePublicly,
                                            currentNoteOutShare = currentOutShare,
                                            onAction = actionBarUiState.onActionClick,
                                        ),
                                    )
                                }
                            }
                        } else {
                            NoteeIconButtonBox(
                                onClick = { actionItem.onClick?.invoke() },
                                size = ActionBarButtonSize,
                                label = actionItem.labelResourceId?.let { stringResource(it) },
                                tooltip = actionItem.labelResourceId,
                                // « Fichiers » has keys of its own, said after its name
                                shortcut = if (actionItem.isAPlace) KeyShortcut.FILES.keysName() else null,
                            ) {
                                Icon(
                                    imageVector = actionItem.imageVector,
                                    contentDescription = null,
                                    modifier = Modifier.size(ActionBarIconSize),
                                    tint = actionItem.iconTint ?: railIconTint,
                                )
                            }
                        }
                    }
                    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
                    val explorerTree by actionBarUiState.explorerTreeStateFlow.collectAsState()
                    val defaultAccent by actionBarUiState.defaultAccentStateFlow.collectAsState()
                    val keychainTargets = remember(spacesTree, explorerTree) {
                        val trees = if (spacesTree.spaces.isNotEmpty()) {
                            spacesTree.spaces.map { it.space.id as Long? to it.tree }
                        } else {
                            listOf(null to explorerTree)
                        }
                        trees.flatMap { (spaceId, tree) ->
                            tree.containers
                                .filter { it.container.isKeychain }
                                .map { branch -> Triple(spaceId, branch.container, branch.isLocked) }
                        }
                    }
                    val actionGroups = groups - places.toSet()
                    actionGroups.forEach { group ->
                        Column(
                            modifier = capsuleModifier,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            group.forEach { renderActionItem(it) }
                        }
                    }
                    if (places.isNotEmpty() || keychainTargets.isNotEmpty()) {
                        Column(
                            modifier = capsuleModifier,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            places.flatten().forEach { renderActionItem(it) }
                            if (keychainTargets.isNotEmpty()) {
                                var keychainMenuOpen by remember { mutableStateOf(false) }
                                val keychainLabel = stringResource(Res.string.keychain_container_type_keychain)
                                Box {
                                    NoteeIconButtonBox(
                                        onClick = {
                                            if (keychainTargets.size == 1) {
                                                val (spaceId, container, isLocked) = keychainTargets.first()
                                                actionBarUiState.onActionClick(
                                                    ActionBarAction.OpenKeychainContainer(spaceId, container, isLocked)
                                                )
                                            } else {
                                                keychainMenuOpen = true
                                            }
                                        },
                                        size = ActionBarButtonSize,
                                        label = keychainLabel,
                                        tooltip = Res.string.keychain_container_type_keychain,
                                    ) {
                                        Icon(
                                            imageVector = KeychainIcons.ShieldKey,
                                            contentDescription = null,
                                            modifier = Modifier.size(ActionBarIconSize),
                                            tint = railIconTint,
                                        )
                                    }
                                    if (keychainMenuOpen && keychainTargets.size > 1) {
                                        NoteeMenu(
                                            expanded = true,
                                            onDismissRequest = { keychainMenuOpen = false },
                                            entries = keychainTargets.map { (spaceId, container, isLocked) ->
                                                NoteeMenuEntry.Action(
                                                    label = container.name,
                                                    onClick = {
                                                        actionBarUiState.onActionClick(
                                                            ActionBarAction.OpenKeychainContainer(spaceId, container, isLocked)
                                                        )
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (!isToggled) {
                        CollapsedRailSpaceCard(
                            spaces = spacesTree.spaces.map { it.space },
                            activeSpaceId = spacesTree.activeSpaceId,
                            defaultAccent = defaultAccent,
                            onSelectSpace = { actionBarUiState.onActionClick(ActionBarAction.SelectSpace(it)) },
                            onCreateSpace = { actionBarUiState.onActionClick(ActionBarAction.CreateNewSpace) },
                        )
                    }
                    run {
                        val settingsInteractionSource = remember { MutableInteractionSource() }
                        val isSettingsHovered by settingsInteractionSource.collectIsHoveredAsState()
                        val settingsRotation by animateFloatAsState(
                            targetValue = when {
                                isSettingsOpen -> 45f
                                isSettingsHovered -> 30f
                                else -> 0f
                            },
                            animationSpec = tween(220),
                            label = "rail_settings_gear_rotation",
                        )
                        val settingsTint by animateColorAsState(
                            targetValue = when {
                                isSettingsOpen -> Notee.colors.accent
                                else -> railIconTint
                            },
                            animationSpec = tween(120),
                            label = "rail_settings_gear_tint",
                        )
                        Box(modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) {
                            NoteeIconButtonBox(
                                onClick = {
                                    if (isSettingsOpen) actionBarUiState.onCloseSettings()
                                    else actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings)
                                },
                                modifier = if (isSettingsOpen) {
                                    Modifier.background(Notee.colors.accent.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                } else {
                                    Modifier
                                },
                                size = ActionBarButtonSize,
                                label = stringResource(Res.string.a11y_icon_settings),
                                tooltip = Res.string.a11y_icon_settings,
                                shortcut = if (isMac) "⌘," else null,
                                isSelected = isSettingsOpen,
                                interactionSource = settingsInteractionSource,
                            ) {
                                Box {
                                    Icon(
                                        imageVector = ActionbarIconPack.Settings,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(ActionBarIconSize)
                                            .graphicsLayer { rotationZ = settingsRotation },
                                        tint = settingsTint,
                                    )
                                    if (hasUpdate) {
                                        AppUpdateBadgeDot(
                                            ringColor = Notee.colors.windowBg,
                                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Multi-layer Canvas ambient halo for floating white rail capsules in light themes
private fun Modifier.softRailCapsuleShadow(cornerRadius: Dp, isDark: Boolean): Modifier =
    if (isDark) this
    else drawBehind {
        val baseCorner = cornerRadius.toPx()
        val layers = listOf(
            Triple(0.032f, 1.dp.toPx(), 1.dp.toPx()),
            Triple(0.020f, 2.5.dp.toPx(), 2.dp.toPx()),
            Triple(0.012f, 4.5.dp.toPx(), 3.5.dp.toPx()),
        )
        for ((alpha, offsetY, spread) in layers) {
            val r = baseCorner + spread
            drawRoundRect(
                color = Color(0xFF0F172A).copy(alpha = alpha),
                topLeft = Offset(-spread, offsetY - spread),
                size = Size(size.width + spread * 2f, size.height + spread * 2f),
                cornerRadius = CornerRadius(r, r),
            )
        }
    }

// The groups of actions in the rail
private val ActionBarButtonSize = 30.dp
private val ActionBarIconSize = 18.dp
private val ExplorerHeaderIconSize = 18.dp

@Composable
private fun ExplorerBarPin(
    preferences: UserPreferencesRepository,
    onToggle: () -> Unit,
) {
    val isAlwaysOnTop by remember(preferences) {
        preferences.userPreferencesFlow.map { it.noteeIsAlwaysOnTop }
    }.collectAsState(initial = false)
    NoteeIconButton(
        icon = if (isAlwaysOnTop) ActionbarIconPack.PinFilled else ActionbarIconPack.Pin,
        onClick = onToggle,
        tooltip = Res.string.window_always_on_top,
        size = IconSize,
        iconSize = ExplorerHeaderIconSize,
        tint = if (isAlwaysOnTop) Notee.colors.accent else Notee.colors.icon.copy(alpha = 0.72f),
        isSelected = isAlwaysOnTop,
    )
}

// Modifier.alpha, its value read when the layer is drawn: a layer that clips while it fades
private fun Modifier.alphaReadWhenDrawn(alpha: () -> Float): Modifier = graphicsLayer {
    val value = alpha()
    this.alpha = value
    clip = value != 1f
}

// Modifier.size and Modifier.width, their value read when the bar is measured
private fun Modifier.sizeReadWhenMeasured(size: () -> Dp): Modifier = this then ReadWhenMeasuredElement(size, size)

private fun Modifier.revealWidthReadWhenMeasured(fixedChildWidth: Dp, width: () -> Dp): Modifier =
    this then ReadWhenMeasuredElement(width, null, fixedChildWidth)

private class ReadWhenMeasuredElement(
    val width: () -> Dp,
    val height: (() -> Dp)?,
    val fixedChildWidth: Dp? = null,
) : ModifierNodeElement<ReadWhenMeasuredNode>() {
    override fun create() = ReadWhenMeasuredNode(width, height, fixedChildWidth)
    override fun update(node: ReadWhenMeasuredNode) {
        node.width = width
        node.height = height
        node.fixedChildWidth = fixedChildWidth
        node.invalidateMeasurement()
    }
    override fun equals(other: Any?) = other is ReadWhenMeasuredElement &&
        other.width === width && other.height === height && other.fixedChildWidth == fixedChildWidth
    override fun hashCode() = (31 * width.hashCode() + height.hashCode()) * 31 + (fixedChildWidth?.hashCode() ?: 0)
}

// As Compose's own size node: a fixed width (and height), within the constraints the bar is given,
// and the same for the intrinsic sizes the bar's column asks for. When fixedChildWidth is set, the
// child is always measured at that target width while the reported layout width animates 0..target.
private class ReadWhenMeasuredNode(
    var width: () -> Dp,
    var height: (() -> Dp)?,
    var fixedChildWidth: Dp? = null,
) : Modifier.Node(), LayoutModifierNode {

    // Within the constraints given, as Modifier.size does it: a spring read at a frame whose clock
    // went back (a test's picture) can be far out of them, past what Constraints can hold
    private fun Density.target(constraints: Constraints): Constraints {
        val width = width().roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth.coerceAtMost(LARGEST))
        val height = height?.invoke()?.roundToPx()?.coerceIn(constraints.minHeight, constraints.maxHeight.coerceAtMost(LARGEST))
        return Constraints(
            minWidth = width, maxWidth = width,
            minHeight = height ?: constraints.minHeight, maxHeight = height ?: constraints.maxHeight,
        )
    }

    private companion object {
        // The largest side a window ever has, well inside what Constraints holds
        const val LARGEST = 32_767
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val layoutConstraints = target(constraints)
        val childFixedW = fixedChildWidth?.roundToPx()?.coerceIn(0, LARGEST)
        val childConstraints = if (childFixedW != null) {
            layoutConstraints.copy(minWidth = childFixedW, maxWidth = childFixedW)
        } else {
            layoutConstraints
        }
        val placeable = measurable.measure(childConstraints)
        return layout(layoutConstraints.maxWidth, placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            placeable.placeRelative(0, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = width().roundToPx().coerceAtLeast(0)
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = width().roundToPx().coerceAtLeast(0)
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int {
        val childW = fixedChildWidth?.roundToPx()?.coerceIn(0, LARGEST) ?: this@ReadWhenMeasuredNode.width().roundToPx().coerceAtLeast(0)
        return height?.invoke()?.roundToPx()?.coerceAtLeast(0) ?: measurable.minIntrinsicHeight(childW)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int {
        val childW = fixedChildWidth?.roundToPx()?.coerceIn(0, LARGEST) ?: this@ReadWhenMeasuredNode.width().roundToPx().coerceAtLeast(0)
        return height?.invoke()?.roundToPx()?.coerceAtLeast(0) ?: measurable.maxIntrinsicHeight(childW)
    }
}
