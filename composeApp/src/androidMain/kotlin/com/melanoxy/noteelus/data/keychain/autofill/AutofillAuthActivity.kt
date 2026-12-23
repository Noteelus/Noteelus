package com.melanoxy.noteelus.data.keychain.autofill

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.SystemAnswer
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.core.designsystem.icons.KeychainIcons
import com.melanoxy.noteelus.ui.screens.keychain.entryKindIcon
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.designsystem.theme.containerSwatchOf
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.container_unlock
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.keychain_autofill_open_picker
import com.melanoxy.noteelus.core.resources.keychain_autofill_save_button
import com.melanoxy.noteelus.core.resources.keychain_autofill_save_title
import com.melanoxy.noteelus.core.resources.keychain_empty_entries
import com.melanoxy.noteelus.core.resources.keychain_search_placeholder
import com.melanoxy.noteelus.core.resources.lock_password
import com.melanoxy.noteelus.core.resources.lock_wrong_password
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

@RequiresApi(Build.VERSION_CODES.O)
class AutofillAuthActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)

        val koin = runCatching { KoinPlatform.getKoin() }.getOrNull()
        val vault = koin?.getOrNull<ContainerVault>()
        val repo = koin?.getOrNull<KeychainRepository>()
        val appLock = koin?.getOrNull<AppLock>()
        val clipboardController = koin?.getOrNull<SecureClipboardController>()
        val prefsRepo = koin?.getOrNull<UserPreferencesRepository>()

        if (vault == null || repo == null) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        val webDomain = intent.getStringExtra(EXTRA_WEB_DOMAIN)
        val activityPackage = intent.getStringExtra(EXTRA_ACTIVITY_PACKAGE)
        val isSaveMode = intent.getBooleanExtra(EXTRA_SAVE_MODE, false)
        val saveUsername = intent.getStringExtra(EXTRA_SAVE_USERNAME).orEmpty()
        val savePassword = intent.getStringExtra(EXTRA_SAVE_PASSWORD).orEmpty()

        val usernameId = IntentCompat.getParcelableExtra(intent, EXTRA_USERNAME_ID, AutofillId::class.java)
        val passwordId = IntentCompat.getParcelableExtra(intent, EXTRA_PASSWORD_ID, AutofillId::class.java)
        val cardNumberId = IntentCompat.getParcelableExtra(intent, EXTRA_CARD_NUMBER_ID, AutofillId::class.java)
        val cardExpMonthId = IntentCompat.getParcelableExtra(intent, EXTRA_CARD_EXP_MONTH_ID, AutofillId::class.java)
        val cardExpYearId = IntentCompat.getParcelableExtra(intent, EXTRA_CARD_EXP_YEAR_ID, AutofillId::class.java)
        val cardCvvId = IntentCompat.getParcelableExtra(intent, EXTRA_CARD_CVV_ID, AutofillId::class.java)
        val otpId = IntentCompat.getParcelableExtra(intent, EXTRA_OTP_ID, AutofillId::class.java)

        setContent {
            val prefs = prefsRepo?.userPreferencesFlow?.collectAsState(initial = null)?.value
            NoteeTheme(
                themeMode = prefs?.themeMode ?: com.melanoxy.noteelus.core.database.model.ThemeMode.System,
                darkBackground = prefs?.darkBackground ?: com.melanoxy.noteelus.core.database.model.DarkBackground.Graphite,
                accent = prefs?.accentColor ?: com.melanoxy.noteelus.core.database.model.AccentColor.Coral,
            ) {
                AutofillSheet(
                    vault = vault,
                    repo = repo,
                    appLock = appLock,
                    webDomain = webDomain,
                    activityPackage = activityPackage,
                    isSaveMode = isSaveMode,
                    saveUsername = saveUsername,
                    savePassword = savePassword,
                    onPickRecord = { rec ->
                        val dataset = buildFilledDatasetFromIds(
                            context = this@AutofillAuthActivity,
                            usernameId = usernameId,
                            passwordId = passwordId,
                            cardNumberId = cardNumberId,
                            cardExpMonthId = cardExpMonthId,
                            cardExpYearId = cardExpYearId,
                            cardCvvId = cardCvvId,
                            otpId = otpId,
                            record = rec,
                        )
                        if (rec.entry.totpSecret.isNotBlank()) {
                            val totp = TotpGenerator.parseTotpInput(rec.entry.totpSecret)
                                ?.let { TotpGenerator.generateTotp(it, Clock.System.now().epochSeconds) }
                            if (totp != null) {
                                clipboardController?.copySecret(totp.code, "2FA · ${rec.entry.title}")
                            }
                        }
                        if (dataset != null) {
                            val reply = Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
                            setResult(Activity.RESULT_OK, reply)
                        } else {
                            setResult(Activity.RESULT_CANCELED)
                        }
                        finish()
                    },
                    onCancel = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    },
                    onSaved = {
                        setResult(Activity.RESULT_OK)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        const val EXTRA_WEB_DOMAIN = "noteelus.autofill.webDomain"
        const val EXTRA_ACTIVITY_PACKAGE = "noteelus.autofill.activityPackage"
        const val EXTRA_USERNAME_ID = "noteelus.autofill.usernameId"
        const val EXTRA_PASSWORD_ID = "noteelus.autofill.passwordId"
        const val EXTRA_CARD_NUMBER_ID = "noteelus.autofill.cardNumberId"
        const val EXTRA_CARD_EXP_MONTH_ID = "noteelus.autofill.cardExpMonthId"
        const val EXTRA_CARD_EXP_YEAR_ID = "noteelus.autofill.cardExpYearId"
        const val EXTRA_CARD_CVV_ID = "noteelus.autofill.cardCvvId"
        const val EXTRA_OTP_ID = "noteelus.autofill.otpId"
        const val EXTRA_SAVE_MODE = "noteelus.autofill.saveMode"
        const val EXTRA_SAVE_USERNAME = "noteelus.autofill.saveUsername"
        const val EXTRA_SAVE_PASSWORD = "noteelus.autofill.savePassword"
    }
}

@Composable
private fun AutofillSheet(
    vault: ContainerVault,
    repo: KeychainRepository,
    appLock: AppLock?,
    webDomain: String?,
    activityPackage: String?,
    isSaveMode: Boolean,
    saveUsername: String,
    savePassword: String,
    onPickRecord: (KeychainRecord) -> Unit,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val appLockState by (appLock?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.melanoxy.noteelus.data.notes.lock.AppLockState()) }).collectAsState()
    val vaultState by vault.state.collectAsState()
    var keychains by remember { mutableStateOf<List<ContainerEntity>>(emptyList()) }
    var matches by remember { mutableStateOf<List<KeychainRecord>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(appLockState.isLocked, vaultState.open, searchQuery) {
        keychains = repo.keychainContainers()
        if (appLockState.isLocked) {
            matches = emptyList()
            passwordInput = ""
            searchQuery = ""
        } else {
            val all = repo.findMatches(webDomain = if (searchQuery.isBlank()) webDomain else null, androidPackage = if (searchQuery.isBlank()) activityPackage else null, query = searchQuery)
            matches = if (all.isEmpty() && searchQuery.isBlank()) repo.allUnlockedEntries() else all
        }
    }

    val wrongPwdMsg = stringResource(Res.string.lock_wrong_password)
    val unlockLabel = stringResource(Res.string.container_unlock)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Notee.colors.windowBg)
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(KeychainIcons.ShieldKey, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(22.dp))
                    Text(
                        text = stringResource(if (isSaveMode) Res.string.keychain_autofill_save_title else Res.string.keychain_autofill_open_picker),
                        style = NoteeStyle().copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    )
                }
                TextButton(onClick = onCancel) {
                    Text(stringResource(Res.string.dialog_box_dismiss_button), style = NoteeStyle().copy(fontSize = 13.sp, color = Notee.colors.textMuted))
                }
            }

            if (appLockState.isLocked && appLock != null) {
                if (appLockState.systemUnlock) {
                    Button(
                        onClick = {
                            scope.launch {
                                appLock.unlockWithSystem("Noteelus")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(unlockLabel, style = NoteeStyle().copy(color = Notee.colors.onAccent))
                    }
                }
                if (appLockState.hasPassword) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it; errorMsg = null },
                        label = { Text(stringResource(Res.string.lock_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val ans = appLock.unlock(passwordInput)
                                if (ans !is PasswordCheck.Right) errorMsg = wrongPwdMsg
                                else passwordInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(unlockLabel)
                    }
                }
                errorMsg?.let { Text(it, color = Notee.colors.error, style = NoteeStyle().copy(fontSize = 12.sp)) }
            } else {
                val lockedKeychains = keychains.filter { it.uuid !in vaultState.open }
                for (kc in lockedKeychains) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CornerShapeInSize))
                            .background(Notee.colors.cardBg)
                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(KeychainIcons.ShieldKey, contentDescription = null, tint = containerSwatchOf(kc.color), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(kc.name, modifier = Modifier.weight(1f), style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    if (vault.hasSystemUnlock(kc.uuid)) {
                                        val res = vault.unlockWithSystem(kc.id, kc.name)
                                        if (res !is SystemVaultAnswer.Done) errorMsg = wrongPwdMsg
                                    } else if (passwordInput.isNotEmpty()) {
                                        val chars = passwordInput.toCharArray()
                                        val res = vault.unlock(kc.id, chars)
                                        chars.fill(' ')
                                        if (res != VaultAnswer.Done) errorMsg = wrongPwdMsg
                                        else passwordInput = ""
                                    }
                                }
                            },
                        ) {
                            Text(unlockLabel, style = NoteeStyle().copy(fontSize = 12.sp))
                        }
                    }
                }
                if (lockedKeychains.any { !vault.hasSystemUnlock(it.uuid) }) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it; errorMsg = null },
                        label = { Text(stringResource(Res.string.lock_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                errorMsg?.let { Text(it, color = Notee.colors.error, style = NoteeStyle().copy(fontSize = 12.sp)) }

                if (isSaveMode) {
                    val unlocked = keychains.filter { it.uuid in vaultState.open }
                    for (kc in unlocked) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val entry = KeychainEntry(
                                        kind = KeychainEntryKind.LOGIN,
                                        title = webDomain ?: activityPackage ?: saveUsername.ifBlank { "Login" },
                                        username = saveUsername,
                                        password = savePassword,
                                        urls = listOfNotNull(webDomain?.let { "https://$it" }),
                                        androidPackages = listOfNotNull(activityPackage),
                                    )
                                    repo.saveEntry(kc.id, null, null, entry)
                                    onSaved()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Notee.colors.accent, contentColor = Notee.colors.onAccent),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${stringResource(Res.string.keychain_autofill_save_button)} · ${kc.name}")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(Res.string.keychain_search_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (matches.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(stringResource(Res.string.keychain_empty_entries), style = NoteeStyle().copy(color = Notee.colors.textMuted))
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(matches, key = { it.noteId }) { rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(CornerShapeInSize))
                                        .background(Notee.colors.cardBg)
                                        .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                                        .clickable { onPickRecord(rec) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(entryKindIcon(rec.entry.kind), contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(rec.entry.title, style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (rec.entry.username.isNotBlank()) {
                                            Text(rec.entry.username, style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
}
