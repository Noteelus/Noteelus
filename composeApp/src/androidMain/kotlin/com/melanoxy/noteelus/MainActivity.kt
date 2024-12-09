package com.melanoxy.noteelus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)


        this.window?.let {
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        }

        setContent {

            val configuration = LocalConfiguration.current

            App(
                appConfiguration = AppConfiguration(
                    windowSizeClass = calculateWindowSizeClass(this),
                    screenWidthInDp = configuration.screenWidthDp.dp,
                    screenHeightInDp = configuration.screenHeightDp.dp
                )
            )

        }
    }
}
