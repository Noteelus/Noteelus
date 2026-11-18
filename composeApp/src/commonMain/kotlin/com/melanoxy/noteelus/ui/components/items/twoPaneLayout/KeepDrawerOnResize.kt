package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import androidx.compose.material.DrawerState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

// ModalDrawer updates its anchors from its BoxWithConstraints without passing the drawer's target
// value, so AnchoredDraggableState picks the anchor closest to the previous pixel offset. When a
// phone turns from portrait to landscape its width more than doubles, making the old closed offset
// (-portraitWidth) closer to 0 (Open) than to -landscapeWidth (Closed), which opens the drawer on
// its own. Measuring the drawer keeps the target it had entering the measure pass
@OptIn(ExperimentalMaterialApi::class)
fun Modifier.keepDrawerOnResize(drawerState: DrawerState): Modifier = layout { measurable, constraints ->
    val target = drawerState.targetValue
    val placeable = measurable.measure(constraints)
    if (drawerState.targetValue != target) {
        CoroutineScope(EmptyCoroutineContext).launch(start = CoroutineStart.UNDISPATCHED) {
            drawerState.snapTo(target)
        }
    }
    layout(placeable.width, placeable.height) {
        placeable.place(0, 0)
    }
}
