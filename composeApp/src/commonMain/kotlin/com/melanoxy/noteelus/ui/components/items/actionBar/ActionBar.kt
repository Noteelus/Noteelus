package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.utils.platformIsDesktop

@Composable
fun ActionBar(
    modifier: Modifier = Modifier,
    onActionClick: (ActionBarAction) -> Unit
) {

    if(platformIsDesktop()) {
        DesktopActionBar(modifier.fillMaxHeight(), onActionClick)
    } else {
        MobileActionBar(modifier.fillMaxSize(), onActionClick)
    }

}


