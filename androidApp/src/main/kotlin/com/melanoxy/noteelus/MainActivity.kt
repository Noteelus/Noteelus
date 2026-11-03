package com.melanoxy.noteelus

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.ui.components.fileKit.core.PlatformDirectory
import com.melanoxy.noteelus.ui.components.utils.ProvideSoftKeyboard

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {

            val configuration = LocalConfiguration.current

            // A phone has a soft keyboard: the editor keeps its focus only while it is open
            ProvideSoftKeyboard {
                App(
                    appConfiguration = AppConfiguration(
                        screenWidthInDp = configuration.screenWidthDp.dp,
                        screenHeightInDp = configuration.screenHeightDp.dp,
                    )
                )
            }

        }
    }
}
