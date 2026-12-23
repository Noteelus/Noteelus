package com.melanoxy.noteelus.data.keychain.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.melanoxy.noteelus.data.keychain.R
import com.melanoxy.noteelus.data.keychain.AutofillNodeSnapshot
import com.melanoxy.noteelus.data.keychain.AutofillStructureParser
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntry
import com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind
import com.melanoxy.noteelus.data.keychain.KeychainRecord
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.keychain.KeychainUrlMatcher
import com.melanoxy.noteelus.data.keychain.ParsedAutofillRequest
import com.melanoxy.noteelus.data.keychain.TotpGenerator
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.common.getString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.keychain_autofill_open_picker
import com.melanoxy.noteelus.core.resources.keychain_autofill_unlock_title
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

@RequiresApi(Build.VERSION_CODES.O)
class NoteelusAutofillService : AutofillService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback,
    ) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }
        val extracted = extractAssistStructure(structure)
        val parsed = AutofillStructureParser.parse(extracted.activityPackage, extracted.nodes)
        if (!parsed.hasFillableFields) {
            callback.onSuccess(null)
            return
        }

        val job = serviceScope.launch {
            val koin = runCatching { KoinPlatform.getKoin() }.getOrNull()
            val repo = koin?.getOrNull<KeychainRepository>()
            if (repo == null || !repo.hasAnyKeychain()) {
                callback.onSuccess(null)
                return@launch
            }
            val appLocked = koin.getOrNull<AppLock>()?.state?.value?.isLocked == true
            val matches = if (appLocked) {
                emptyList()
            } else {
                val trustedDomain = parsed.webDomain?.takeIf { isTrustedBrowserPackage(parsed.activityPackage) }
                repo.findMatches(webDomain = trustedDomain, androidPackage = parsed.activityPackage)
                    .filter { rec ->
                        KeychainUrlMatcher.domainMatchScore(
                            rec.entry,
                            webDomain = trustedDomain,
                            androidPackage = parsed.activityPackage,
                        ) >= 80
                    }
                    .take(5)
            }

            val responseBuilder = FillResponse.Builder()
            var datasetCount = 0

            for (rec in matches) {
                val ds = buildFilledDataset(
                    context = this@NoteelusAutofillService,
                    parsed = parsed,
                    autofillIds = extracted.autofillIds,
                    record = rec,
                )
                if (ds != null) {
                    responseBuilder.addDataset(ds)
                    datasetCount++
                }
            }

            // Always attach an unlock/picker dataset so locked vaults or unmatched apps remain fillable
            val authDataset = buildAuthDataset(
                context = this@NoteelusAutofillService,
                parsed = parsed,
                autofillIds = extracted.autofillIds,
                title = getString(
                    if (matches.isEmpty()) Res.string.keychain_autofill_unlock_title
                    else Res.string.keychain_autofill_open_picker
                ),
                subtitle = parsed.webDomain ?: parsed.activityPackage.orEmpty(),
            )
            if (authDataset != null) {
                responseBuilder.addDataset(authDataset)
                datasetCount++
            }

            val saveIds = listOfNotNull(
                parsed.usernameNodeKey?.let(extracted.autofillIds::get),
                parsed.passwordNodeKey?.let(extracted.autofillIds::get),
            )
            val passwordId = parsed.passwordNodeKey?.let(extracted.autofillIds::get)
            if (passwordId != null && saveIds.isNotEmpty()) {
                responseBuilder.setSaveInfo(
                    SaveInfo.Builder(
                        SaveInfo.SAVE_DATA_TYPE_PASSWORD,
                        saveIds.toTypedArray(),
                    ).build()
                )
            }

            if (datasetCount == 0) {
                callback.onSuccess(null)
            } else {
                callback.onSuccess(responseBuilder.build())
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess()
            return
        }
        val extracted = extractAssistStructure(structure)
        val parsed = AutofillStructureParser.parse(extracted.activityPackage, extracted.nodes)
        val username = parsed.submittedUsername?.trim().orEmpty()
        val password = parsed.submittedPassword.orEmpty()
        if (password.isEmpty()) {
            callback.onSuccess()
            return
        }

        val intent = Intent(this, AutofillAuthActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AutofillAuthActivity.EXTRA_SAVE_MODE, true)
            putExtra(AutofillAuthActivity.EXTRA_WEB_DOMAIN, parsed.webDomain)
            putExtra(AutofillAuthActivity.EXTRA_ACTIVITY_PACKAGE, parsed.activityPackage)
            putExtra(AutofillAuthActivity.EXTRA_SAVE_USERNAME, username)
            putExtra(AutofillAuthActivity.EXTRA_SAVE_PASSWORD, password)
        }
        runCatching { startActivity(intent) }
        callback.onSuccess()
    }
}

@RequiresApi(Build.VERSION_CODES.O)
internal data class ExtractedStructure(
    val activityPackage: String?,
    val nodes: List<AutofillNodeSnapshot>,
    val autofillIds: Map<String, AutofillId>,
)

@RequiresApi(Build.VERSION_CODES.O)
internal fun extractAssistStructure(structure: AssistStructure): ExtractedStructure {
    val pkg = structure.activityComponent?.packageName
    val nodes = mutableListOf<AutofillNodeSnapshot>()
    val ids = linkedMapOf<String, AutofillId>()
    var counter = 0

    fun walk(node: AssistStructure.ViewNode) {
        val afId = node.autofillId
        if (afId != null) {
            val key = "n${counter++}"
            ids[key] = afId
            val htmlInfo = node.htmlInfo
            val attrs = htmlInfo?.attributes?.associate { it.first.lowercase() to it.second }.orEmpty()
            val inputType = node.inputType
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val cls = inputType and InputType.TYPE_MASK_CLASS
            val isPwd = cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                ) || (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            val isEmail = cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                )
            val isNum = cls == InputType.TYPE_CLASS_NUMBER

            val textVal = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
                ?: node.text?.toString()

            val safeWebDomain = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val scheme = node.webScheme?.lowercase()
                if (scheme == null || scheme == "https") node.webDomain else null
            } else {
                node.webDomain
            }
            nodes += AutofillNodeSnapshot(
                nodeKey = key,
                autofillHints = node.autofillHints?.toList().orEmpty(),
                webDomain = safeWebDomain,
                htmlTag = htmlInfo?.tag,
                htmlType = attrs["type"],
                htmlName = attrs["name"],
                htmlId = attrs["id"],
                htmlAutocomplete = attrs["autocomplete"],
                idEntry = node.idEntry,
                hint = node.hint,
                isPasswordInputType = isPwd,
                isEmailInputType = isEmail,
                isNumberInputType = isNum,
                isFocused = node.isFocused,
                textValue = textVal,
            )
        }
        for (i in 0 until node.childCount) {
            walk(node.getChildAt(i))
        }
    }

    for (i in 0 until structure.windowNodeCount) {
        walk(structure.getWindowNodeAt(i).rootViewNode)
    }
    return ExtractedStructure(pkg, nodes, ids)
}

@RequiresApi(Build.VERSION_CODES.O)
internal fun buildFilledDataset(
    context: Context,
    parsed: ParsedAutofillRequest,
    autofillIds: Map<String, AutofillId>,
    record: KeychainRecord,
): Dataset? = buildFilledDatasetFromIds(
    context = context,
    usernameId = parsed.usernameNodeKey?.let(autofillIds::get),
    passwordId = parsed.passwordNodeKey?.let(autofillIds::get),
    cardNumberId = parsed.cardNumberNodeKey?.let(autofillIds::get),
    cardExpMonthId = parsed.cardExpMonthNodeKey?.let(autofillIds::get),
    cardExpYearId = parsed.cardExpYearNodeKey?.let(autofillIds::get),
    cardCvvId = parsed.cardCvvNodeKey?.let(autofillIds::get),
    otpId = parsed.otpNodeKey?.let(autofillIds::get),
    record = record,
)

@RequiresApi(Build.VERSION_CODES.O)
internal fun buildFilledDatasetFromIds(
    context: Context,
    usernameId: AutofillId?,
    passwordId: AutofillId?,
    cardNumberId: AutofillId?,
    cardExpMonthId: AutofillId?,
    cardExpYearId: AutofillId?,
    cardCvvId: AutofillId?,
    otpId: AutofillId?,
    record: KeychainRecord,
): Dataset? {
    val entry: KeychainEntry = record.entry
    val presentation = RemoteViews(context.packageName, R.layout.autofill_dataset_item).apply {
        setTextViewText(R.id.autofill_title, entry.title.ifBlank { record.containerName })
        val sub = when (entry.kind) {
            KeychainEntryKind.LOGIN -> entry.username.ifBlank { entry.urls.firstOrNull().orEmpty() }
            KeychainEntryKind.CARD -> "•••• ${entry.cardNumber.takeLast(4)}"
            KeychainEntryKind.SECURE_NOTE -> entry.secretCategory.ifBlank { record.containerName }
        }
        setTextViewText(R.id.autofill_subtitle, sub)
    }
    val builder = Dataset.Builder(presentation)
    var hasValue = false

    when (entry.kind) {
        KeychainEntryKind.LOGIN -> {
            if (usernameId != null && entry.username.isNotEmpty()) {
                builder.setValue(usernameId, AutofillValue.forText(entry.username))
                hasValue = true
            }
            if (passwordId != null && entry.password.isNotEmpty()) {
                builder.setValue(passwordId, AutofillValue.forText(entry.password))
                hasValue = true
            }
            if (otpId != null && entry.totpSecret.isNotBlank()) {
                val totp = TotpGenerator.parseTotpInput(entry.totpSecret)
                    ?.let { TotpGenerator.generateTotp(it, Clock.System.now().epochSeconds) }
                if (totp != null) {
                    builder.setValue(otpId, AutofillValue.forText(totp.code))
                    hasValue = true
                }
            }
        }
        KeychainEntryKind.CARD -> {
            if (cardNumberId != null && entry.cardNumber.isNotBlank()) {
                builder.setValue(cardNumberId, AutofillValue.forText(entry.cardNumber.filter { it.isDigit() }))
                hasValue = true
            }
            if (cardExpMonthId != null && entry.cardExpiryMonth.isNotBlank()) {
                builder.setValue(cardExpMonthId, AutofillValue.forText(entry.cardExpiryMonth))
                hasValue = true
            }
            if (cardExpYearId != null && entry.cardExpiryYear.isNotBlank()) {
                builder.setValue(cardExpYearId, AutofillValue.forText(entry.cardExpiryYear))
                hasValue = true
            }
            if (cardCvvId != null && entry.cardCvv.isNotBlank()) {
                builder.setValue(cardCvvId, AutofillValue.forText(entry.cardCvv))
                hasValue = true
            }
        }
        KeychainEntryKind.SECURE_NOTE -> {
            if (passwordId != null && entry.secretValue.isNotBlank()) {
                builder.setValue(passwordId, AutofillValue.forText(entry.secretValue))
                hasValue = true
            }
        }
    }

    if (!hasValue) return null
    return builder.build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun buildAuthDataset(
    context: Context,
    parsed: ParsedAutofillRequest,
    autofillIds: Map<String, AutofillId>,
    title: String,
    subtitle: String,
): Dataset? {
    val targetIds = parsed.allTargetKeys.mapNotNull { autofillIds[it] }
    if (targetIds.isEmpty()) return null

    val intent = Intent(context, AutofillAuthActivity::class.java).apply {
        putExtra(AutofillAuthActivity.EXTRA_WEB_DOMAIN, parsed.webDomain)
        putExtra(AutofillAuthActivity.EXTRA_ACTIVITY_PACKAGE, parsed.activityPackage)
        parsed.usernameNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, it) }
        parsed.passwordNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, it) }
        parsed.cardNumberNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_CARD_NUMBER_ID, it) }
        parsed.cardExpMonthNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_CARD_EXP_MONTH_ID, it) }
        parsed.cardExpYearNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_CARD_EXP_YEAR_ID, it) }
        parsed.cardCvvNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_CARD_CVV_ID, it) }
        parsed.otpNodeKey?.let(autofillIds::get)?.let { putExtra(AutofillAuthActivity.EXTRA_OTP_ID, it) }
    }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    val pending = PendingIntent.getActivity(
        context,
        System.identityHashCode(parsed),
        intent,
        flags,
    )

    val presentation = RemoteViews(context.packageName, R.layout.autofill_dataset_item).apply {
        setTextViewText(R.id.autofill_title, title)
        setTextViewText(R.id.autofill_subtitle, subtitle.ifBlank { "Noteelus" })
    }
    val builder = Dataset.Builder(presentation)
    for (id in targetIds) {
        builder.setValue(id, null)
    }
    builder.setAuthentication(pending.intentSender)
    return builder.build()
}

private val TRUSTED_BROWSER_PACKAGES = setOf(
    "com.android.chrome",
    "com.chrome.beta",
    "com.chrome.dev",
    "com.chrome.canary",
    "org.mozilla.firefox",
    "org.mozilla.firefox_beta",
    "org.mozilla.fenix",
    "com.brave.browser",
    "com.microsoft.emmx",
    "com.opera.browser",
    "com.vivaldi.browser",
    "com.duckduckgo.mobile.android",
    "com.sec.android.app.sbrowser",
)

private fun isTrustedBrowserPackage(pkg: String?): Boolean =
    pkg != null && pkg.trim().lowercase() in TRUSTED_BROWSER_PACKAGES
