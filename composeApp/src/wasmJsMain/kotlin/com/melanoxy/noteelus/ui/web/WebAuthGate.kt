package com.melanoxy.noteelus.ui.web

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.DriveAccount
import com.melanoxy.noteelus.data.drive.DriveAuth
import com.melanoxy.noteelus.data.drive.WebDriveAuth
import com.melanoxy.noteelus.data.drive.jsIsGisReady
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.noteelus_app_icon
import noteelus.composeapp.generated.resources.web_auth_continue_as
import noteelus.composeapp.generated.resources.web_auth_error_generic
import noteelus.composeapp.generated.resources.web_auth_not_configured
import noteelus.composeapp.generated.resources.web_auth_ram_notice
import noteelus.composeapp.generated.resources.web_auth_remember_device
import noteelus.composeapp.generated.resources.web_auth_remember_notice
import noteelus.composeapp.generated.resources.web_auth_sign_in_button
import noteelus.composeapp.generated.resources.web_auth_signing_in
import noteelus.composeapp.generated.resources.web_auth_subtitle
import noteelus.composeapp.generated.resources.web_auth_title
import noteelus.composeapp.generated.resources.web_auth_use_another_account
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Dedicated Google Drive sign-in gate for Noteelus Web (no demo mode).
 * Nothing is created locally until the user connects their Google Drive account.
 */
@Composable
fun WebAuthGate(
    driveAuth: DriveAuth,
    onSignedInContent: @Composable () -> Unit,
) {
    val account by driveAuth.account.collectAsState()
    val isAuthenticated = account is DriveAccount.SignedIn || account is DriveAccount.MustReconnect
    if (isAuthenticated) {
        onSignedInContent()
        return
    }

    val isDark = isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf(false) }
    var gisReady by remember { mutableStateOf(jsIsGisReady()) }
    LaunchedEffect(Unit) {
        var attempts = 0
        while (!gisReady && attempts < 40) {
            delay(75)
            gisReady = jsIsGisReady()
            attempts++
        }
        // Always unlock the button after 3s even if GIS failed to load so signIn() can report the error.
        gisReady = true
    }
    val webAuth = driveAuth as? WebDriveAuth
    val lastError by remember(webAuth) {
        webAuth?.lastError ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()
    val rememberDevice by remember(webAuth) {
        webAuth?.rememberDevice ?: kotlinx.coroutines.flow.MutableStateFlow(false)
    }.collectAsState()
    val rememberedEmail by remember(webAuth) {
        webAuth?.rememberedEmail ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()

    val triggerSignIn: (Boolean) -> Unit = { forcePicker ->
        if (!signingIn && account !is DriveAccount.NotSetUp) {
            signingIn = true
            // Launch UNDISPATCHED so GIS requestAccessToken() runs synchronously
            // inside the browser pointerup/click user gesture (preventing popup blocks).
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    if (webAuth != null) {
                        webAuth.signIn(forceAccountPicker = forcePicker)
                    } else {
                        driveAuth.signIn()
                    }
                } finally {
                    signingIn = false
                }
            }
        }
    }

    NoteeTheme(themeMode = if (isDark) ThemeMode.Dark else ThemeMode.Light) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Notee.colors.windowBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = Notee.colors.border,
                        shape = RoundedCornerShape(20.dp),
                    ),
                shape = RoundedCornerShape(20.dp),
                color = Notee.colors.cardBg,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(Res.drawable.noteelus_app_icon),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(elevation = 4.dp, shape = RoundedCornerShape(16.dp), clip = false)
                            .clip(RoundedCornerShape(16.dp)),
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = stringResource(Res.string.web_auth_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Notee.colors.text,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(Res.string.web_auth_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Notee.colors.textMuted,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    val isConfigured = account !is DriveAccount.NotSetUp
                    val savedEmail = rememberedEmail
                    Button(
                        onClick = { triggerSignIn(false) },
                        enabled = isConfigured && gisReady && !signingIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Notee.colors.accent,
                            contentColor = Notee.colors.onAccent,
                            disabledContainerColor = Notee.colors.controlRestBg,
                            disabledContentColor = Notee.colors.textMuted,
                        ),
                    ) {
                        if (signingIn) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Notee.colors.onAccent,
                                )
                                Text(text = stringResource(Res.string.web_auth_signing_in))
                            }
                        } else {
                            Text(
                                text = if (savedEmail != null) {
                                    stringResource(Res.string.web_auth_continue_as, savedEmail)
                                } else {
                                    stringResource(Res.string.web_auth_sign_in_button)
                                },
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (savedEmail != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = { triggerSignIn(true) },
                            enabled = isConfigured && gisReady && !signingIn,
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Text(
                                text = stringResource(Res.string.web_auth_use_another_account),
                                style = MaterialTheme.typography.bodySmall,
                                color = Notee.colors.textMuted,
                            )
                        }
                    }

                    if (webAuth != null && isConfigured) {
                        Spacer(modifier = Modifier.height(if (savedEmail != null) 4.dp else 12.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .toggleable(
                                    value = rememberDevice,
                                    enabled = !signingIn,
                                    role = Role.Checkbox,
                                    onValueChange = { webAuth.setRememberDevice(it) },
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = rememberDevice,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = Notee.colors.accent,
                                    checkmarkColor = Notee.colors.onAccent,
                                    uncheckedColor = Notee.colors.textMuted,
                                ),
                            )
                            Text(
                                text = stringResource(Res.string.web_auth_remember_device),
                                style = MaterialTheme.typography.bodySmall,
                                color = Notee.colors.text,
                            )
                        }
                    }

                    if (!isConfigured) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(Res.string.web_auth_not_configured),
                            style = MaterialTheme.typography.bodySmall,
                            color = Notee.colors.error,
                            textAlign = TextAlign.Center,
                        )
                    } else if (!lastError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(Res.string.web_auth_error_generic),
                            style = MaterialTheme.typography.bodySmall,
                            color = Notee.colors.error,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Notee.colors.insetBg,
                                RoundedCornerShape(12.dp),
                            )
                            .border(
                                width = 1.dp,
                                color = Notee.colors.borderSoft,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (rememberDevice) Res.string.web_auth_remember_notice
                                else Res.string.web_auth_ram_notice
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Notee.colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
