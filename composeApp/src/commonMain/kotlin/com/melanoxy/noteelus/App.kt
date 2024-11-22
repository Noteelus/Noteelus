package com.melanoxy.noteelus

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.Card
import androidx.compose.material.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.model.AppConfiguration
import com.melanoxy.noteelus.data.services.NoteeEvent
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.ObserveAsEvents
import com.melanoxy.noteelus.di.appModules
import com.melanoxy.noteelus.di.viewModelModule
import com.melanoxy.noteelus.ui.components.items.NoteeSnackbar
import com.melanoxy.noteelus.ui.components.navigation.AppNavigation
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.KoinApplication
import org.koin.compose.LocalKoinScope

private lateinit var snackbarHostState: SnackbarHostState

@Composable
fun App(
    appConfiguration: AppConfiguration
) {

    KoinApplication({ modules(appModules, viewModelModule) }) {

        CompositionLocalProvider(
            LocalAppConfiguration provides appConfiguration
        ) {

            val navigator = LocalKoinScope.current.get<Navigator>()
            val noteeManager = LocalKoinScope.current.get<NoteeManager>()

            snackbarHostState = remember { SnackbarHostState() }

            // ---- GLOBAL EVENTS ----

            val scope = rememberCoroutineScope()

            ObserveAsEvents(
                flow = noteeManager.eventFlow, snackbarHostState
            ) { noteeEvent ->

                observeEvent(noteeEvent, scope)
            }

            // ---- SYSTEM DARK MODE OR LIGHT MODE ? ----
            val isSystemOnDarkMode = isSystemInDarkTheme()
            noteeManager.setIsPlatformInDarkMode(isSystemOnDarkMode)

            NoteeTheme(
                darkTheme = isSystemOnDarkMode
            ) {

                noteeManager.setSnackbarHostState(snackbarHostState)

                Scaffold(
                    modifier = Modifier,
                    topBar = {
                        /*if (getPlatform().platformCategory == PlatformCategory.DESKTOP) Row(
                            Modifier
                                .padding(horizontal = BigPadding)
                                .height(25.dp)
                        ) {

                            Card(
                                modifier = Modifier.fillMaxSize(),
                                elevation = 8.dp,
                                //backgroundColor = MaterialTheme.colorScheme.onBackground,

                            ) { }


                        }*/
                    },
                    backgroundColor =MaterialTheme.colorScheme.secondaryContainer, //Color( 0xFFebebeb),//MaterialTheme.colorScheme.onPrimary,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState,
                            modifier = Modifier.fillMaxSize(),
                            snackbar = { snackBarData ->
                                NoteeSnackbar(snackBarData)
                            })
                    },

                    ) { contentPadding ->

                    AppNavigation(
                        modifier = Modifier.padding(contentPadding)
                            .safeDrawingPadding(), //status/nav bar/software keyboard avoidance
                        navigator = navigator
                    )

                }

            }

        }

    }

}


private fun observeEvent(
    noteeEvent: NoteeEvent, scope: CoroutineScope
) {
    when (noteeEvent) {


        is NoteeEvent.DisplaySnackBar -> {

            println("NoteeEvent.DisplaySnackBar")
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()

                val actionToPerformed = snackbarHostState.showSnackbar(
                    message = noteeEvent.messageNativeText, duration = SnackbarDuration.Short/*actionLabel = if (cogTelEvent.actionLabelNativeText == null) null else cogTelEvent.actionLabelNativeText.toCharSequence(
                                this@RootActivity
                            )
                                .toString(),
                            duration = if (cogTelEvent.isWithInfiniteDuration) SnackbarDuration.Indefinite else SnackbarDuration.Short*/
                )

                /*cogTelEvent.onActionClicked?.let {
                            if (actionToPerformed == SnackbarResult.ActionPerformed) {
                                cogTelEvent.onActionClicked.invoke()
                            } else {
                                cogTelEvent.onActionDismissed.invoke()
                            }
                        }*/

            }
        }
    }
}


val LocalAppConfiguration = compositionLocalOf<AppConfiguration> {
    error("No Configuration provided")
}