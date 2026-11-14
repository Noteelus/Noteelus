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
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieCancellationBehavior
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import noteelus.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalResourceApi::class)
@Composable
fun AnimatedIcon(
    animatedIconAnimation: AnimatedIconAnimation,
    iconColor: Color = RavenBlackColor,
    animationType: AnimationType,
    withReverseAnimation: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    // A state kept elsewhere that the icon follows, as the compact layout the app opened in
    active: Boolean? = null,
) {

    val composition by rememberLottieComposition {
        LottieCompositionSpec.JsonString(
            Res.readBytes(animatedIconAnimation.path).decodeToString()
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isActive by remember { mutableStateOf(active ?: false) }
    LaunchedEffect(active) { if (active != null) isActive = active }

    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = withReverseAnimation || isHovered || isActive || animationType == AnimationType.INFINITE,
        speed = if ((animationType == AnimationType.CLICK && isActive) ||
            (animationType == AnimationType.HOVER && isHovered)) 1.5f else -2.3f,
        cancellationBehavior = LottieCancellationBehavior.OnIterationFinish,
        iterations = if( animationType == AnimationType.INFINITE ) Compottie.IterateForever else 1
    )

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
                    AnimationType.CLICK -> Modifier.clickable {
                        // An icon that follows a state kept elsewhere waits for that state to change
                        if (active == null) isActive = !isActive
                        onClick?.invoke()
                    }
                    // Played under the mouse, and still a button when it is given a click: the
                    // explorer's gear opens Réglages this way
                    AnimationType.HOVER -> Modifier.hoverable(interactionSource)
                        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                    else -> Modifier
                }
            ),
        colorFilter = ColorFilter.tint(iconColor)
    )


}
