package com.melanoxy.noteelus.ui.components.items.animatedIcon

import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.melanoxy.noteelus.core.designsystem.utils.clickable
import com.melanoxy.noteelus.core.designsystem.theme.RavenBlackColor
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieCancellationBehavior
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import com.melanoxy.noteelus.core.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalResourceApi::class)
@Composable
fun AnimatedIcon(
    animatedIconAnimation: AnimatedIconAnimation,
    iconColor: Color = RavenBlackColor,
    activeIconColor: Color = iconColor,
    animationType: AnimationType,
    withReverseAnimation: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    // A state kept elsewhere that the icon follows, as the compact layout the app opened in
    active: Boolean? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {

    val composition by rememberLottieComposition {
        LottieCompositionSpec.JsonString(
            Res.readBytes(animatedIconAnimation.path).decodeToString()
        )
    }

    val ownInteractionSource = remember { MutableInteractionSource() }
    val isOwnHovered by ownInteractionSource.collectIsHoveredAsState()
    val isExternalHovered by interactionSource.collectIsHoveredAsState()
    val isHovered = isOwnHovered || isExternalHovered

    var isActive by remember { mutableStateOf(active ?: false) }
    var previousActive by remember { mutableStateOf(active) }
    var hasToggled by remember { mutableStateOf(false) }
    if (active != null && active != previousActive) {
        previousActive = active
        isActive = active
        hasToggled = true
    }

    val forward = (animationType == AnimationType.CLICK && isActive) ||
        (animationType == AnimationType.HOVER && isHovered)
    val shouldPlay = when (animationType) {
        AnimationType.CLICK -> (withReverseAnimation && hasToggled) || isActive
        AnimationType.HOVER -> withReverseAnimation || isHovered
        AnimationType.INFINITE -> true
    }
    val animationState = animateLottieCompositionAsState(
        composition = composition,
        isPlaying = shouldPlay,
        restartOnPlay = !withReverseAnimation,
        speed = if (forward) 1.5f else -2.3f,
        cancellationBehavior = LottieCancellationBehavior.OnIterationFinish,
        iterations = if( animationType == AnimationType.INFINITE ) Compottie.IterateForever else 1
    )
    val progress by animationState
    val targetProgress = if (forward) 1f else 0f
    val isAnimating = animationType == AnimationType.INFINITE ||
        (hasToggled && (composition == null || animationState.isPlaying || progress != targetProgress))

    LaunchedEffect(hasToggled, composition, animationState.isPlaying, progress, targetProgress) {
        if (hasToggled && composition != null && !animationState.isPlaying && progress == targetProgress) {
            hasToggled = false
        }
    }

    val currentColor = if (isHovered || isAnimating) activeIconColor else iconColor

    Image(
        painter = rememberLottiePainter(
            composition = composition,
            progress = { progress }
        ),
        contentDescription = stringResource(animatedIconAnimation.label),
        modifier = modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .then(
                when (animationType) {
                    AnimationType.CLICK -> Modifier
                        .hoverable(ownInteractionSource)
                        .clickable {
                            // An icon that follows a state kept elsewhere waits for that state to change
                            if (active == null) {
                                isActive = !isActive
                                hasToggled = true
                            }
                            onClick?.invoke()
                        }
                    // Played under the mouse, and still a button when it is given a click: the
                    // explorer's gear opens Réglages this way
                    AnimationType.HOVER -> Modifier.hoverable(ownInteractionSource)
                        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                    else -> Modifier
                }
            ),
        colorFilter = ColorFilter.tint(currentColor)
    )


}
