package com.melanoxy.noteelus.ui.components.items.animatedIcon

import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import io.github.alexzhirkevich.compottie.LottieCancellationBehavior
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

@OptIn(ExperimentalResourceApi::class)
@Composable
fun AnimatedIcon(
    animatedIconAnimation: AnimatedIconAnimation,
    iconColor: Color = RavenBlackColor,
    animationType: AnimationType,
    withReverseAnimation: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val composition by rememberLottieComposition {
        LottieCompositionSpec.JsonString(
            Res.readBytes(animatedIconAnimation.path).decodeToString()
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isActive by remember { mutableStateOf(false) }

    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = withReverseAnimation || isHovered || isActive,
        speed = if ((animationType == AnimationType.CLICK && isActive) ||
            (animationType == AnimationType.HOVER && isHovered)) 1.5f else -2.3f,
        cancellationBehavior = LottieCancellationBehavior.OnIterationFinish,
        iterations = 1
    )

    Image(
        painter = rememberLottiePainter(
            composition = composition,
            progress = { progress }
        ),
        contentDescription = animatedIconAnimation.name,
        modifier = modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .then(
                when (animationType) {
                    AnimationType.CLICK -> Modifier.clickable {
                        isActive = !isActive
                        onClick?.invoke()
                    }
                    AnimationType.HOVER -> Modifier.hoverable(interactionSource)
                }
            ),
        colorFilter = ColorFilter.tint(iconColor)
    )
}



/*
@Composable
fun AnimatedIcon(
    animationPath: String,
    animationType: AnimationType,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    contentDescription: String = "",
    onClick: (() -> Unit)? = null,
) {
    val composition by rememberLottieComposition {
        LottieCompositionSpec.JsonString(
            Res.readBytes(animationPath).decodeToString()
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val lottieAnimatable = rememberLottieAnimatable()
    var shouldAnimate by remember { mutableStateOf(false) }

    LaunchedEffect(shouldAnimate, isHovered) {
        when (animationType) {
            AnimationType.CLICK -> {
                if (shouldAnimate) {
                    lottieAnimatable.animate(
                        composition = composition,
                        iterations = 1,
                        initialProgress = 0f
                    )
                    shouldAnimate = false
                }
            }
            AnimationType.HOVER -> {
                if (isHovered) {
                    lottieAnimatable.animate(
                        composition = composition,
                        iterations = 1,
                        initialProgress = 0f
                    )
                } else {
                    // Optional: Reverse animation when hover ends
                    lottieAnimatable.snapTo(progress = 0f)
                }
            }
        }
    }

    Image(
        painter = rememberLottiePainter(
            composition = composition,
            progress = { lottieAnimatable.progress }
        ),
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .then(
                when (animationType) {
                    AnimationType.CLICK -> Modifier.clickable {
                        shouldAnimate = true
                        onClick?.invoke()
                    }
                    AnimationType.HOVER -> Modifier.hoverable(interactionSource)
                }
            )
    )
}*/
