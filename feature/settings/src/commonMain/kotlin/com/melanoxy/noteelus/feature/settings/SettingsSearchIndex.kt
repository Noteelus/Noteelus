package com.melanoxy.noteelus.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.melanoxy.noteelus.data.search.foldForDeepSearch
import com.melanoxy.noteelus.core.common.window.platformFollowsTheWindow
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_description
import com.melanoxy.noteelus.core.resources.settings_tablet_mode_title
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.about_crash_log
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_enabled
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_enabled_desc
import com.melanoxy.noteelus.core.resources.capture_settings_clipboard_hide_locked
import com.melanoxy.noteelus.core.resources.capture_settings_close_to_tray
import com.melanoxy.noteelus.core.resources.capture_settings_destination
import com.melanoxy.noteelus.core.resources.capture_settings_show_crosshair
import com.melanoxy.noteelus.core.resources.capture_settings_silent_save
import com.melanoxy.noteelus.core.resources.capture_settings_tray_enabled
import com.melanoxy.noteelus.core.resources.capture_settings_video_audio
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_clicks
import com.melanoxy.noteelus.core.resources.capture_settings_video_capture_keystrokes
import com.melanoxy.noteelus.core.resources.capture_settings_video_format
import com.melanoxy.noteelus.core.resources.capture_settings_video_fps
import com.melanoxy.noteelus.core.resources.capture_settings_video_quality
import com.melanoxy.noteelus.core.resources.capture_settings_video_record_camera
import com.melanoxy.noteelus.core.resources.keychain_settings_android_autofill_title
import com.melanoxy.noteelus.core.resources.keychain_settings_clipboard_clear_title
import com.melanoxy.noteelus.core.resources.keychain_settings_desktop_hotkey_title
import com.melanoxy.noteelus.core.resources.keychain_settings_mac_accessibility_title
import com.melanoxy.noteelus.core.resources.keychain_settings_section_title
import com.melanoxy.noteelus.core.resources.lock_settings_at_launch
import com.melanoxy.noteelus.core.resources.lock_settings_away
import com.melanoxy.noteelus.core.resources.lock_settings_password
import com.melanoxy.noteelus.core.resources.mcp_settings_permissions
import com.melanoxy.noteelus.core.resources.mcp_settings_clients_title
import com.melanoxy.noteelus.core.resources.mcp_settings_clipboard
import com.melanoxy.noteelus.core.resources.mcp_settings_enable
import com.melanoxy.noteelus.core.resources.mcp_settings_write_toast
import com.melanoxy.noteelus.core.resources.mcp_settings_manual_title
import com.melanoxy.noteelus.core.resources.mcp_settings_spaces
import com.melanoxy.noteelus.core.resources.semantic_pack_audio_title
import com.melanoxy.noteelus.core.resources.comic_tr_settings_header
import com.melanoxy.noteelus.core.resources.comic_tr_settings_llm_header
import com.melanoxy.noteelus.core.resources.comic_tr_settings_packs_header
import com.melanoxy.noteelus.core.resources.semantic_pack_text_title
import com.melanoxy.noteelus.core.resources.semantic_pack_vision_title
import com.melanoxy.noteelus.core.resources.semantic_settings_drive_sync
import com.melanoxy.noteelus.core.resources.semantic_settings_enable
import com.melanoxy.noteelus.core.resources.semantic_settings_reindex
import com.melanoxy.noteelus.core.resources.settings_accent
import com.melanoxy.noteelus.core.resources.settings_align_tables
import com.melanoxy.noteelus.core.resources.settings_always_on_top
import com.melanoxy.noteelus.core.resources.settings_animate_gifs
import com.melanoxy.noteelus.core.resources.settings_ask_import_destination
import com.melanoxy.noteelus.core.resources.settings_auto_backup
import com.melanoxy.noteelus.core.resources.settings_contact_support
import com.melanoxy.noteelus.core.resources.settings_crash_auto_send
import com.melanoxy.noteelus.core.resources.settings_containers
import com.melanoxy.noteelus.core.resources.settings_dark_background
import com.melanoxy.noteelus.core.resources.settings_demo_notes
import com.melanoxy.noteelus.core.resources.settings_editor_font
import com.melanoxy.noteelus.core.resources.settings_editor_line_spacing
import com.melanoxy.noteelus.core.resources.settings_export_all
import com.melanoxy.noteelus.core.resources.settings_graphics_renderer
import com.melanoxy.noteelus.core.resources.settings_graphics_vsync
import com.melanoxy.noteelus.core.resources.settings_language
import com.melanoxy.noteelus.core.resources.settings_launch_at_startup
import com.melanoxy.noteelus.core.resources.settings_line_numbers
import com.melanoxy.noteelus.core.resources.settings_desktop_install
import com.melanoxy.noteelus.core.resources.settings_phone_install
import com.melanoxy.noteelus.core.resources.settings_pretty_font
import com.melanoxy.noteelus.core.resources.settings_pretty_line_spacing
import com.melanoxy.noteelus.core.resources.settings_reopen_last_note
import com.melanoxy.noteelus.core.resources.settings_scroll_sync
import com.melanoxy.noteelus.core.resources.settings_section_about
import com.melanoxy.noteelus.core.resources.settings_section_agenda
import com.melanoxy.noteelus.core.resources.settings_section_appearance
import com.melanoxy.noteelus.core.resources.settings_section_capture
import com.melanoxy.noteelus.core.resources.settings_section_editor
import com.melanoxy.noteelus.core.resources.settings_section_general
import com.melanoxy.noteelus.core.resources.settings_section_google
import com.melanoxy.noteelus.core.resources.settings_section_lan
import com.melanoxy.noteelus.core.resources.settings_section_sharing
import com.melanoxy.noteelus.core.resources.settings_sharing_group_incoming
import com.melanoxy.noteelus.core.resources.settings_sharing_group_lan_peers
import com.melanoxy.noteelus.core.resources.settings_sharing_group_lan_spaces
import com.melanoxy.noteelus.core.resources.settings_sharing_group_outgoing
import com.melanoxy.noteelus.core.resources.settings_lan_ask_confirm
import com.melanoxy.noteelus.core.resources.settings_lan_default_dest
import com.melanoxy.noteelus.core.resources.settings_lan_disk_folder_choose
import com.melanoxy.noteelus.core.resources.settings_section_lock
import com.melanoxy.noteelus.core.resources.settings_section_mcp
import com.melanoxy.noteelus.core.resources.settings_section_notes_and_data
import com.melanoxy.noteelus.core.resources.settings_section_semantic
import com.melanoxy.noteelus.core.resources.settings_section_shortcuts
import com.melanoxy.noteelus.core.resources.settings_section_window
import com.melanoxy.noteelus.core.resources.settings_show_identifiers
import com.melanoxy.noteelus.core.resources.settings_text_size
import com.melanoxy.noteelus.core.resources.settings_theme
import com.melanoxy.noteelus.core.resources.settings_trash_auto_empty
import com.melanoxy.noteelus.core.resources.settings_trash_title
import com.melanoxy.noteelus.core.resources.settings_updates
import com.melanoxy.noteelus.core.resources.settings_updates_auto_check
import com.melanoxy.noteelus.core.resources.settings_user_guide
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.min

@Immutable
data class SettingsSearchEntry(
    val id: String,
    val section: SettingsSection,
    val title: String,
    val description: String = "",
    val sectionTitle: String,
    val keywords: String = "",
    val isAvailable: Boolean = true,
    val autoExpandTrash: Boolean = false,
)

@Immutable
data class SettingsSearchResult(
    val entry: SettingsSearchEntry,
    val score: Float,
    val isSemanticMatch: Boolean,
)

/**
 * Pre-computes folded fields, deduplicated tokens, inverted token/prefix maps, and a stable
 * content fingerprint for fast instant matching and optional semantic cache keying.
 */
class PrecomputedSettingsIndex(entries: List<SettingsSearchEntry>) {

    private data class IndexedEntry(
        val entry: SettingsSearchEntry,
        val foldedTitle: String,
        val foldedSection: String,
        val foldedDesc: String,
        val foldedKeywords: String,
        val titleTokens: List<String>,
        val sectionTokens: List<String>,
        val descTokens: List<String>,
        val keywordTokens: List<String>,
        val allTokens: List<String>,
        val tokenWeights: Map<String, Float>,
    )

    val availableEntries: List<SettingsSearchEntry> = entries.filter { it.isAvailable }

    private val indexed: List<IndexedEntry> = availableEntries.map { entry ->
        val ft = foldForDeepSearch(entry.title)
        val fs = foldForDeepSearch(entry.sectionTitle)
        val fd = foldForDeepSearch(entry.description)
        val fk = foldForDeepSearch(entry.keywords)

        val tToks = tokenize(ft)
        val sToks = tokenize(fs)
        val dToks = tokenize(fd)
        val kToks = tokenize(fk)

        val weights = HashMap<String, Float>(tToks.size + sToks.size + dToks.size + kToks.size)
        for (t in dToks) weights[t] = maxOf(weights[t] ?: 0f, 18f)
        for (t in kToks) weights[t] = maxOf(weights[t] ?: 0f, 34f)
        for (t in sToks) weights[t] = maxOf(weights[t] ?: 0f, 44f)
        for (t in tToks) weights[t] = maxOf(weights[t] ?: 0f, 56f)

        IndexedEntry(
            entry = entry,
            foldedTitle = ft,
            foldedSection = fs,
            foldedDesc = fd,
            foldedKeywords = fk,
            titleTokens = tToks,
            sectionTokens = sToks,
            descTokens = dToks,
            keywordTokens = kToks,
            allTokens = weights.keys.toList(),
            tokenWeights = weights,
        )
    }

    private val exactTokenPosting: Map<String, Set<Int>> = buildMap<String, MutableSet<Int>> {
        indexed.forEachIndexed { idx, item ->
            for (tok in item.allTokens) {
                getOrPut(tok) { HashSet() }.add(idx)
            }
        }
    }

    val cacheFingerprint: String = computeFingerprint(availableEntries)

    fun semanticDocuments(): List<Pair<String, String>> = availableEntries.map { entry ->
        entry.id to buildString {
            append(entry.sectionTitle)
            append(": ")
            append(entry.title)
            if (entry.description.isNotBlank()) {
                append(". ")
                append(entry.description)
            }
            if (entry.keywords.isNotBlank()) {
                append(' ')
                append(entry.keywords)
            }
        }
    }

    fun search(
        query: String,
        semanticScores: Map<String, Float> = emptyMap(),
        limit: Int = 8,
    ): List<SettingsSearchResult> {
        val foldedQuery = foldForDeepSearch(query).trim()
        if (foldedQuery.isBlank()) return emptyList()
        val queryTokens = tokenize(foldedQuery)
        if (queryTokens.isEmpty()) return emptyList()

        // Pre-rank semantic scores so hybrid RRF blends smoothly with lexical rankings
        val semanticSorted = semanticScores.entries
            .asSequence()
            .filter { it.value >= MIN_SEMANTIC_SCORE }
            .sortedByDescending { it.value }
            .toList()
        val semanticRankById = HashMap<String, Int>(semanticSorted.size)
        semanticSorted.forEachIndexed { rank, pair -> semanticRankById[pair.key] = rank }

        val lexicalScores = HashMap<Int, Float>()
        indexed.forEachIndexed { idx, item ->
            val lex = scoreLexical(item, foldedQuery, queryTokens)
            if (lex > 0f) lexicalScores[idx] = lex
        }

        val lexicalSorted = lexicalScores.entries
            .sortedByDescending { it.value }
        val lexicalRankByIdx = HashMap<Int, Int>(lexicalSorted.size)
        lexicalSorted.forEachIndexed { rank, pair -> lexicalRankByIdx[pair.key] = rank }

        val results = ArrayList<SettingsSearchResult>(indexed.size)
        indexed.forEachIndexed { idx, item ->
            val lex = lexicalScores[idx] ?: 0f
            val semScore = semanticScores[item.entry.id]?.takeIf { it >= MIN_SEMANTIC_SCORE } ?: 0f
            if (lex <= 0f && semScore <= 0f) return@forEachIndexed

            val semRank = semanticRankById[item.entry.id]
            val lexRank = lexicalRankByIdx[idx]
            val rrfBonus = buildDouble {
                var sum = 0.0
                if (lexRank != null) sum += 1.5 / (60.0 + lexRank)
                if (semRank != null) sum += 1.0 / (60.0 + semRank)
                sum
            }.toFloat() * 1200f

            val combined = lex + (semScore * 72f) + rrfBonus
            val isPureOrBoostedSemantic = semScore >= MIN_SEMANTIC_SCORE &&
                (lex <= 0f || (semScore >= 0.68f && lex < 70f))

            results += SettingsSearchResult(
                entry = item.entry,
                score = combined,
                isSemanticMatch = isPureOrBoostedSemantic,
            )
        }

        return results
            .sortedByDescending { it.score }
            .take(limit)
    }

    private fun scoreLexical(
        item: IndexedEntry,
        foldedQuery: String,
        queryTokens: List<String>,
    ): Float {
        var score = 0f

        when {
            item.foldedTitle == foldedQuery -> score += 140f
            item.foldedTitle.startsWith(foldedQuery) -> score += 110f
            item.foldedTitle.contains(foldedQuery) -> score += 85f
        }
        if (item.foldedSection == foldedQuery || item.foldedSection.contains(foldedQuery)) {
            score += 65f
        }
        if (item.foldedKeywords.contains(foldedQuery)) {
            score += 55f
        }
        if (item.foldedDesc.contains(foldedQuery)) {
            score += 36f
        }

        var matchedQueryTokens = 0
        for (qt in queryTokens) {
            var bestTokenScore = 0f
            val directWeight = item.tokenWeights[qt]
            if (directWeight != null) {
                bestTokenScore = directWeight * 1.15f
            } else {
                for ((tok, weight) in item.tokenWeights) {
                    val candidate = when {
                        tok.startsWith(qt) -> weight * 0.92f
                        qt.length >= 3 && tok.contains(qt) -> weight * 0.72f
                        qt.length >= 4 && abs(tok.length - qt.length) <= 1 && isEditDistanceAtMostOne(qt, tok) ->
                            weight * 0.68f
                        qt.length >= 5 && tok.length > qt.length && (
                            isEditDistanceAtMostOne(qt, tok.substring(0, qt.length)) ||
                                isEditDistanceAtMostOne(qt, tok.substring(0, qt.length + 1)) ||
                                isEditDistanceAtMostOne(qt, tok.substring(0, qt.length - 1))
                            ) -> weight * 0.58f
                        else -> 0f
                    }
                    if (candidate > bestTokenScore) bestTokenScore = candidate
                }
            }
            if (bestTokenScore > 0f) {
                matchedQueryTokens++
                score += bestTokenScore
            }
        }

        if (matchedQueryTokens == 0) return 0f

        // Strong multi-token match bonus when every word in the query resolves inside this entry
        if (queryTokens.size > 1) {
            score += if (matchedQueryTokens == queryTokens.size) 65f else -12f * (queryTokens.size - matchedQueryTokens)
        }

        // Fast inverted index check ensures consistent boosting on exact vocabulary hits
        if (queryTokens.size == 1 && exactTokenPosting[queryTokens[0]]?.contains(indexed.indexOf(item)) == true) {
            score += 12f
        }

        return score.coerceAtLeast(0f)
    }

    companion object {
        private const val MIN_SEMANTIC_SCORE = 0.64f

        private inline fun buildDouble(block: () -> Double): Double = block()

        fun tokenize(folded: String): List<String> {
            if (folded.isBlank()) return emptyList()
            val out = ArrayList<String>(8)
            val sb = StringBuilder()
            for (ch in folded) {
                if (ch.isLetterOrDigit()) {
                    sb.append(ch)
                } else if (sb.isNotEmpty()) {
                    out += sb.toString()
                    sb.setLength(0)
                }
            }
            if (sb.isNotEmpty()) out += sb.toString()
            return out
        }

        internal fun isEditDistanceAtMostOne(a: String, b: String): Boolean {
            val la = a.length
            val lb = b.length
            if (abs(la - lb) > 1) return false
            if (la == lb) {
                var diffs = 0
                for (i in 0 until la) {
                    if (a[i] != b[i]) {
                        diffs++
                        if (diffs > 1) return false
                    }
                }
                return diffs <= 1
            }
            val shorter = if (la < lb) a else b
            val longer = if (la < lb) b else a
            var i = 0
            var j = 0
            var skipped = false
            while (i < shorter.length && j < longer.length) {
                if (shorter[i] == longer[j]) {
                    i++
                    j++
                } else if (skipped) {
                    return false
                } else {
                    skipped = true
                    j++
                }
            }
            return true
        }

        private fun computeFingerprint(entries: List<SettingsSearchEntry>): String {
            var h = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
            val prime = 0x100000001b3L
            fun mix(s: String) {
                for (ch in s) {
                    h = (h xor ch.code.toLong()) * prime
                }
                h = (h xor 0x1fL) * prime
            }
            for (e in entries) {
                mix(e.id)
                mix(e.section.name)
                mix(e.sectionTitle)
                mix(e.title)
                mix(e.description)
                mix(e.keywords)
            }
            val hex = "0123456789abcdef"
            return buildString(16) {
                for (shift in 60 downTo 0 step 4) {
                    append(hex[((h ushr shift) and 0xfL).toInt()])
                }
            }
        }
    }
}

@Composable
fun rememberSettingsSearchEntries(
    isDesktop: Boolean,
    isWindows: Boolean,
    isMac: Boolean,
    showLaunchAtStartup: Boolean,
    showLockSection: Boolean,
    showKeychainSection: Boolean,
    showCaptureSection: Boolean,
    showMcpSection: Boolean,
    showSemanticSection: Boolean,
    hasPhoneInstaller: Boolean,
    showDesktopInstall: Boolean = !isDesktop,
    hasAppUpdater: Boolean,
    hasTabletMode: Boolean = platformFollowsTheWindow(),
): List<SettingsSearchEntry> {
    val secGeneral = stringResource(Res.string.settings_section_general)
    val secGoogle = stringResource(Res.string.settings_section_google)
    val secLan = stringResource(Res.string.settings_section_lan)
    val secSharing = stringResource(Res.string.settings_section_sharing)
    val tShareOut = stringResource(Res.string.settings_sharing_group_outgoing)
    val tShareIn = stringResource(Res.string.settings_sharing_group_incoming)
    val tShareLanSpaces = stringResource(Res.string.settings_sharing_group_lan_spaces)
    val tShareLanPeers = stringResource(Res.string.settings_sharing_group_lan_peers)
    val tLanAsk = stringResource(Res.string.settings_lan_ask_confirm)
    val tLanDest = stringResource(Res.string.settings_lan_default_dest)
    val tLanFolder = stringResource(Res.string.settings_lan_disk_folder_choose)
    val secLock = stringResource(Res.string.settings_section_lock)
    val secKeychain = stringResource(Res.string.keychain_settings_section_title)
    val secCapture = stringResource(Res.string.settings_section_capture)
    val secMcp = stringResource(Res.string.settings_section_mcp)
    val secSemantic = stringResource(Res.string.settings_section_semantic)
    val secAppearance = stringResource(Res.string.settings_section_appearance)
    val secEditor = stringResource(Res.string.settings_section_editor)
    val secWindow = stringResource(Res.string.settings_section_window)
    val secNotesData = stringResource(Res.string.settings_section_notes_and_data)
    val secShortcuts = stringResource(Res.string.settings_section_shortcuts)
    val secAbout = stringResource(Res.string.settings_section_about)

    val tReopenLast = stringResource(Res.string.settings_reopen_last_note)
    val tLaunchStartup = stringResource(Res.string.settings_launch_at_startup)
    val tAskImport = stringResource(Res.string.settings_ask_import_destination)
    val tLanguage = stringResource(Res.string.settings_language)
    val tRenderer = stringResource(Res.string.settings_graphics_renderer)
    val tVsync = stringResource(Res.string.settings_graphics_vsync)

    val tAgenda = stringResource(Res.string.settings_section_agenda)

    val tLockPassword = stringResource(Res.string.lock_settings_password)
    val tLockLaunch = stringResource(Res.string.lock_settings_at_launch)
    val tLockAway = stringResource(Res.string.lock_settings_away)
    val tContainersLock = stringResource(Res.string.settings_containers)

    val tKeychainClear = stringResource(Res.string.keychain_settings_clipboard_clear_title)
    val tKeychainHotkey = stringResource(Res.string.keychain_settings_desktop_hotkey_title)
    val tKeychainMacAccess = stringResource(Res.string.keychain_settings_mac_accessibility_title)
    val tKeychainAndroidAutofill = stringResource(Res.string.keychain_settings_android_autofill_title)

    val tCaptureTray = stringResource(Res.string.capture_settings_tray_enabled)
    val tCaptureCloseTray = stringResource(Res.string.capture_settings_close_to_tray)
    val tCaptureDest = stringResource(Res.string.capture_settings_destination)
    val tCapturePreview = stringResource(Res.string.capture_settings_silent_save)
    val tCaptureCrosshair = stringResource(Res.string.capture_settings_show_crosshair)
    val tCaptureVideo = stringResource(Res.string.capture_settings_video_format)
    val tCaptureVideoQuality = stringResource(Res.string.capture_settings_video_quality)
    val tCaptureVideoFps = stringResource(Res.string.capture_settings_video_fps)
    val tCaptureClicks = stringResource(Res.string.capture_settings_video_capture_clicks)
    val tCaptureKeystrokes = stringResource(Res.string.capture_settings_video_capture_keystrokes)
    val tCaptureCamera = stringResource(Res.string.capture_settings_video_record_camera)
    val tCaptureAudio = stringResource(Res.string.capture_settings_video_audio)
    val tCaptureClip = stringResource(Res.string.capture_settings_clipboard_enabled)
    val tCaptureClipDesc = stringResource(Res.string.capture_settings_clipboard_enabled_desc)
    val tCaptureClipHide = stringResource(Res.string.capture_settings_clipboard_hide_locked)

    val tMcpEnable = stringResource(Res.string.mcp_settings_enable)
    val tMcpScope = stringResource(Res.string.mcp_settings_spaces)
    val tMcpWrites = stringResource(Res.string.mcp_settings_permissions)
    val tMcpWriteToast = stringResource(Res.string.mcp_settings_write_toast)
    val tMcpClipboard = stringResource(Res.string.mcp_settings_clipboard)
    val tMcpClients = stringResource(Res.string.mcp_settings_clients_title)
    val tMcpManual = stringResource(Res.string.mcp_settings_manual_title)

    val tSemEnable = stringResource(Res.string.semantic_settings_enable)
    val tSemText = stringResource(Res.string.semantic_pack_text_title)
    val tSemVision = stringResource(Res.string.semantic_pack_vision_title)
    val tSemAudio = stringResource(Res.string.semantic_pack_audio_title)
    val tSemDrive = stringResource(Res.string.semantic_settings_drive_sync)
    val tSemReindex = stringResource(Res.string.semantic_settings_reindex)
    val tComicTrHeader = stringResource(Res.string.comic_tr_settings_header)
    val tComicTrPacks = stringResource(Res.string.comic_tr_settings_packs_header)
    val tComicTrLlm = stringResource(Res.string.comic_tr_settings_llm_header)

    val tTheme = stringResource(Res.string.settings_theme)
    val tDarkBg = stringResource(Res.string.settings_dark_background)
    val tAccent = stringResource(Res.string.settings_accent)
    val tGifs = stringResource(Res.string.settings_animate_gifs)
    val tTabletMode = stringResource(Res.string.settings_tablet_mode_title)
    val tTabletModeDesc = stringResource(Res.string.settings_tablet_mode_description)

    val tLineNumbers = stringResource(Res.string.settings_line_numbers)
    val tAlignTables = stringResource(Res.string.settings_align_tables)
    val tIdentifiers = stringResource(Res.string.settings_show_identifiers)
    val tScrollSync = stringResource(Res.string.settings_scroll_sync)
    val tTextSize = stringResource(Res.string.settings_text_size)
    val tEditorFont = stringResource(Res.string.settings_editor_font)
    val tPrettyFont = stringResource(Res.string.settings_pretty_font)
    val tEditorSpacing = stringResource(Res.string.settings_editor_line_spacing)
    val tPrettySpacing = stringResource(Res.string.settings_pretty_line_spacing)

    val tAlwaysOnTop = stringResource(Res.string.settings_always_on_top)

    val tTrashAuto = stringResource(Res.string.settings_trash_auto_empty)
    val tTrash = stringResource(Res.string.settings_trash_title)
    val tAutoBackup = stringResource(Res.string.settings_auto_backup)
    val tExportAll = stringResource(Res.string.settings_export_all)
    val tDemoNotes = stringResource(Res.string.settings_demo_notes)
    val tPhoneInstall = stringResource(Res.string.settings_phone_install)
    val tDesktopInstall = stringResource(Res.string.settings_desktop_install)

    val tUpdates = stringResource(Res.string.settings_updates)
    val tUpdatesAuto = stringResource(Res.string.settings_updates_auto_check)
    val tCrashLog = stringResource(Res.string.about_crash_log)
    val tCrashAutoSend = stringResource(Res.string.settings_crash_auto_send)
    val tUserGuide = stringResource(Res.string.settings_user_guide)
    val tContactSupport = stringResource(Res.string.settings_contact_support)

    return remember(
        isDesktop,
        isWindows,
        isMac,
        showLaunchAtStartup,
        showLockSection,
        showKeychainSection,
        showCaptureSection,
        showMcpSection,
        showSemanticSection,
        hasPhoneInstaller,
        showDesktopInstall,
        hasAppUpdater,
        hasTabletMode,
        secGeneral,
        secGoogle,
        secLan,
        secSharing,
        secLock,
        secKeychain,
        secCapture,
        secMcp,
        secSemantic,
        secAppearance,
        secEditor,
        secWindow,
        secNotesData,
        secShortcuts,
        secAbout,
        tLanguage,
        tTheme,
        tDarkBg,
        tAccent,
        tSemEnable,
    ) {
        buildList {
            // GENERAL
            add(SettingsSearchEntry("gen_reopen", SettingsSection.GENERAL, tReopenLast, "", secGeneral, "startup launch last opened workspace ouverture démarrage dernière note"))
            add(SettingsSearchEntry("gen_startup", SettingsSection.GENERAL, tLaunchStartup, "", secGeneral, "autostart login tray démarrage automatique connexion boot windows macos", isAvailable = showLaunchAtStartup))
            add(SettingsSearchEntry("gen_import_dest", SettingsSection.GENERAL, tAskImport, "", secGeneral, "importation drag drop space folder destination fichier externe"))
            add(SettingsSearchEntry("gen_language", SettingsSection.GENERAL, tLanguage, "", secGeneral, "locale french english spanish portuguese russian turkish chinese langue français anglais espagnol"))
            add(SettingsSearchEntry("gen_renderer", SettingsSection.GENERAL, tRenderer, "", secGeneral, "direct3d opengl software gpu hardware acceleration skia affichage moteur rendu windows", isAvailable = isDesktop && isWindows))
            add(SettingsSearchEntry("gen_vsync", SettingsSection.GENERAL, tVsync, "", secGeneral, "vertical sync fps refresh stutter lag fps écran windows", isAvailable = isDesktop && isWindows))

            // GOOGLE DRIVE & CALENDAR
            add(SettingsSearchEntry("google_drive", SettingsSection.GOOGLE, secGoogle, "", secGoogle, "cloud sync account sign in oauth multi account secondary backup conflict connexion compte google drive synchronisation nuage conflits"))
            add(SettingsSearchEntry("google_calendar", SettingsSection.GOOGLE, tAgenda, "", secGoogle, "agenda calendar events week magnets synchronisation calendrier google événements semaine"))

            // LOCAL NETWORK (LAN)
            add(SettingsSearchEntry("lan_main", SettingsSection.LAN, secLan, "", secLan, "lan wifi local reseau peer send receive airdrop file fichier disque note"))
            add(SettingsSearchEntry("lan_ask_confirm", SettingsSection.LAN, tLanAsk, "", secLan, "lan wifi auto accept confirm demander accepter transfert"))
            add(SettingsSearchEntry("lan_default_dest", SettingsSection.LAN, tLanDest, "", secLan, "lan wifi destination save disk note downloads dossier disque"))
            add(SettingsSearchEntry("lan_disk_folder", SettingsSection.LAN, tLanFolder, "", secLan, "lan wifi folder directory downloads dossier disque", isAvailable = isDesktop))

            // SHARING
            add(SettingsSearchEntry("sharing_main", SettingsSection.SHARING, secSharing, "", secSharing, "partage partages shared link lien drive collaborateur"))
            add(SettingsSearchEntry("sharing_outgoing", SettingsSection.SHARING, tShareOut, "", secSharing, "partagé par moi outgoing public link web read write collaborateurs revoker"))
            add(SettingsSearchEntry("sharing_incoming", SettingsSection.SHARING, tShareIn, "", secSharing, "partagé avec moi incoming received link sync disconnect"))
            add(SettingsSearchEntry("sharing_lan_spaces", SettingsSection.SHARING, tShareLanSpaces, "", secSharing, "lan espace space room local wifi quitter ouvrir"))
            add(SettingsSearchEntry("sharing_lan_peers", SettingsSection.SHARING, tShareLanPeers, "", secSharing, "lan instance peer detected appareil trouvé rejoindre wifi"))

            // LOCK
            add(SettingsSearchEntry("lock_password", SettingsSection.LOCK, tLockPassword, "", secLock, "pin code touchid biometric windows hello faceid verrouillage mot de passe biométrie", isAvailable = showLockSection))
            add(SettingsSearchEntry("lock_launch", SettingsSection.LOCK, tLockLaunch, "", secLock, "startup require password ouvrir verrouiller lancement", isAvailable = showLockSection))
            add(SettingsSearchEntry("lock_timeout", SettingsSection.LOCK, tLockAway, "", secLock, "idle auto lock sleep timer timeout minutes délai mise en veille inactivité", isAvailable = showLockSection))
            add(SettingsSearchEntry("lock_containers", SettingsSection.LOCK, tContainersLock, "", secLock, "vault encrypted folder cipher coffre chiffré conteneur dossier sécurisé", isAvailable = showLockSection))

            // KEYCHAIN
            add(SettingsSearchEntry("keychain_main", SettingsSection.KEYCHAIN, secKeychain, "", secKeychain, "passwords totp 2fa otp cards wifi secrets trousseau mots de passe codes double authentification cartes bancaires", isAvailable = showKeychainSection))
            add(SettingsSearchEntry("keychain_clear", SettingsSection.KEYCHAIN, tKeychainClear, "", secKeychain, "clipboard secret timer wipe auto clear vider presse papiers secondes", isAvailable = showKeychainSection))
            add(SettingsSearchEntry("keychain_hotkey", SettingsSection.KEYCHAIN, tKeychainHotkey, "", secKeychain, "quickfill floating palette cmd shift l shortcut raccourci remplissage rapide", isAvailable = showKeychainSection && isDesktop))
            add(SettingsSearchEntry("keychain_mac_access", SettingsSection.KEYCHAIN, tKeychainMacAccess, "", secKeychain, "accessibility permissions auto type saisie automatique accessibilité macos", isAvailable = showKeychainSection && isMac))
            add(SettingsSearchEntry("keychain_android_autofill", SettingsSection.KEYCHAIN, tKeychainAndroidAutofill, "", secKeychain, "autofill service android browser passwords remplissage automatique", isAvailable = showKeychainSection && !isDesktop))

            // CAPTURE & CLIPBOARD
            add(SettingsSearchEntry("cap_tray", SettingsSection.CAPTURE, tCaptureTray, "", secCapture, "menubar tray icon quick note capture barre de menus icône zone notification", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_close_tray", SettingsSection.CAPTURE, tCaptureCloseTray, "", secCapture, "hide window background minimize cacher fenêtre fermer", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_dest", SettingsSection.CAPTURE, tCaptureDest, "", secCapture, "screenshot ocr webclip inbox target destination captures écran", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_preview", SettingsSection.CAPTURE, tCapturePreview, "", secCapture, "screenshot hud preview aperçu après capture", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_crosshair", SettingsSection.CAPTURE, tCaptureCrosshair, "", secCapture, "crosshair réticule guides alignment lines lignes alignement sélection écran", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_video_audio", SettingsSection.CAPTURE, "$tCaptureVideo · $tCaptureAudio", "", secCapture, "mp4 webm mic microphone system audio record screen enregistrement vidéo son", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_video_quality", SettingsSection.CAPTURE, "$tCaptureVideoQuality · $tCaptureVideoFps", "", secCapture, "quality resolution fps 15fps 24fps 30fps 60fps 720p retina bitrate qualité résolution images seconde", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_video_clicks", SettingsSection.CAPTURE, tCaptureClicks, "", secCapture, "clicks mouse ripple highlight clics souris onde enregistrement vidéo", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_video_keystrokes", SettingsSection.CAPTURE, tCaptureKeystrokes, "", secCapture, "keystrokes keyboard keys shortcuts hud touches clavier raccourcis enregistrement vidéo", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_video_camera", SettingsSection.CAPTURE, tCaptureCamera, "", secCapture, "camera webcam pip face video bubble visage caméra bulle enregistrement vidéo", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_clipboard", SettingsSection.CAPTURE, tCaptureClip, tCaptureClipDesc, secCapture, "maccy clipboard history paste excluded apps clear presse papiers historique", isAvailable = showCaptureSection))
            add(SettingsSearchEntry("cap_clip_hide", SettingsSection.CAPTURE, tCaptureClipHide, "", secCapture, "privacy lock hide clipboard history masquer verrouillé", isAvailable = showCaptureSection))

            // MCP
            add(SettingsSearchEntry("mcp_enable", SettingsSection.MCP, tMcpEnable, "", secMcp, "ai assistant server loopback http stdio token claude desktop cursor antigravity codex windsurf", isAvailable = showMcpSection))
            add(SettingsSearchEntry("mcp_scope_writes", SettingsSection.MCP, "$tMcpScope · $tMcpWrites", "", secMcp, "permissions space write access toast authorization écriture lecture autorisation", isAvailable = showMcpSection))
            add(SettingsSearchEntry("mcp_lock_clip", SettingsSection.MCP, "$tMcpWriteToast · $tMcpClipboard", "", secMcp, "toast notification vault locked pause clipboard read", isAvailable = showMcpSection))
            add(SettingsSearchEntry("mcp_clients", SettingsSection.MCP, "$tMcpClients · $tMcpManual", "", secMcp, "claude code cursor antigravity install config json", isAvailable = showMcpSection))

            // SEMANTIC
            add(SettingsSearchEntry("sem_enable", SettingsSection.SEMANTIC, tSemEnable, "", secSemantic, "embedding gemma onnx local ai deep search vector carte notes map", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("sem_packs", SettingsSection.SEMANTIC, "$tSemText · $tSemVision · $tSemAudio", "", secSemantic, "model download q4 pack multimodal image photo video voice mp3 onnx", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("sem_drive_sync", SettingsSection.SEMANTIC, tSemDrive, "", secSemantic, "phone mobile vector index sync android ios google drive", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("sem_reindex", SettingsSection.SEMANTIC, tSemReindex, "", secSemantic, "rebuild vectors model updates notes map réindexer vecteurs mise à jour", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("comic_tr_enable", SettingsSection.SEMANTIC, tComicTrHeader, "", secSemantic, "comic bd manga webtoon translate traduction vf vo onomatopée sfx onnx local", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("comic_tr_packs", SettingsSection.SEMANTIC, tComicTrPacks, "", secSemantic, "onnx model download rt-detr pp-ocr manga-ocr lama m2m100 cjk latin pack", isAvailable = showSemanticSection))
            add(SettingsSearchEntry("comic_tr_llm", SettingsSection.SEMANTIC, tComicTrLlm, "", secSemantic, "ollama lm studio local llm vision vlm localhost openai", isAvailable = showSemanticSection))

            // APPEARANCE
            add(SettingsSearchEntry("app_theme", SettingsSection.APPEARANCE, tTheme, "", secAppearance, "light dark system mode thème clair sombre système"))
            add(SettingsSearchEntry("app_dark_bg", SettingsSection.APPEARANCE, tDarkBg, "", secAppearance, "graphite ink mocha moka noir encre fond sombre nuance"))
            add(SettingsSearchEntry("app_accent", SettingsSection.APPEARANCE, tAccent, "", secAppearance, "coral blue green violet gold corail bleu vert or couleur accentuation"))
            add(SettingsSearchEntry("app_gifs", SettingsSection.APPEARANCE, tGifs, "", secAppearance, "motion animation gifs images animées"))
            add(SettingsSearchEntry("app_tablet_mode", SettingsSection.APPEARANCE, tTabletMode, tTabletModeDesc, secAppearance, "ipad tablet phone layout wide screen split view two panes tablette téléphone grand écran volets", isAvailable = hasTabletMode))

            // EDITOR
            add(SettingsSearchEntry("ed_line_num", SettingsSection.EDITOR, tLineNumbers, "", secEditor, "gutter numbers numéros de ligne"))
            add(SettingsSearchEntry("ed_tables", SettingsSection.EDITOR, tAlignTables, "", secEditor, "markdown tables pipe alignment tableaux aligner"))
            add(SettingsSearchEntry("ed_identifiers", SettingsSection.EDITOR, tIdentifiers, "", secEditor, "uuid block ids identifiants blocs"))
            add(SettingsSearchEntry("ed_scroll_sync", SettingsSection.EDITOR, tScrollSync, "", secEditor, "split pane preview scroll synchronization défilement synchronisé", isAvailable = isDesktop))
            add(SettingsSearchEntry("ed_font_size", SettingsSection.EDITOR, "$tEditorFont · $tPrettyFont · $tTextSize", "", secEditor, "jetbrains mono space mono cascadia code inter literata nunito serif sans font scale zoom typography police rendu taille texte"))
            add(SettingsSearchEntry("ed_spacing", SettingsSection.EDITOR, "$tEditorSpacing · $tPrettySpacing", "", secEditor, "line height interligne espacement lignes"))

            // WINDOW
            add(SettingsSearchEntry("win_top", SettingsSection.WINDOW, tAlwaysOnTop, "", secWindow, "pin float window always top épingle premier plan fenêtre flottante", isAvailable = isDesktop))

            // NOTES & DATA
            add(SettingsSearchEntry("data_trash", SettingsSection.NOTES_AND_DATA, "$tTrash · $tTrashAuto", "", secNotesData, "deleted restore empty trash bin corbeille supprimer restaurer vider", autoExpandTrash = true))
            add(SettingsSearchEntry("data_backup", SettingsSection.NOTES_AND_DATA, tAutoBackup, "", secNotesData, "zip archive folder automatic backup sauvegarde automatique dossier"))
            add(SettingsSearchEntry("data_export", SettingsSection.NOTES_AND_DATA, tExportAll, "", secNotesData, "pdf markdown zip export all notes exporter tout"))
            add(SettingsSearchEntry("data_demo", SettingsSection.NOTES_AND_DATA, tDemoNotes, "", secNotesData, "examples tutorial starter welcome notes démonstration exemples tutoriel"))
            add(SettingsSearchEntry("data_phone", SettingsSection.NOTES_AND_DATA, tPhoneInstall, "", secNotesData, "apk qr code android mobile sideload installer téléphone", isAvailable = hasPhoneInstaller && isDesktop))
            add(SettingsSearchEntry("data_desktop", SettingsSection.NOTES_AND_DATA, tDesktopInstall, "", secNotesData, "desktop computer pc mac macos windows linux appimage pkg exe download installer ordinateur bureau télécharger", isAvailable = showDesktopInstall))

            // SHORTCUTS
            add(SettingsSearchEntry("short_all", SettingsSection.SHORTCUTS, secShortcuts, "", secShortcuts, "hotkeys keybindings cmd ctrl shift bold italic underline undo redo find replace back forward agenda files notes map raccourcis clavier", isAvailable = isDesktop))

            // ABOUT
            add(SettingsSearchEntry("about_updates", SettingsSection.ABOUT, "$tUpdates · $tUpdatesAuto", "", secAbout, "version release check update install mise à jour version beta bêta prerelease channel canal", isAvailable = hasAppUpdater))
            add(SettingsSearchEntry("about_crash", SettingsSection.ABOUT, tCrashLog, "", secAbout, "diagnostics debug error stacktrace crash log github rapport plantage erreur"))
            add(SettingsSearchEntry("about_crash_auto_send", SettingsSection.ABOUT, tCrashAutoSend, "", secAbout, "crash anonymous automatic report telemetry plantage anonyme envoi automatique"))
            add(SettingsSearchEntry("about_guide_support", SettingsSection.ABOUT, "$tUserGuide · $tContactSupport", "", secAbout, "help documentation manual email support guide utilisateur aide contact"))
        }
    }
}
