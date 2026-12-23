package com.melanoxy.noteelus.ui.tiny

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.core.notee.NOTEE_CONTAINER_DIRECTIVES
import com.melanoxy.noteelus.core.notee.NOTEE_SECTION_OPEN
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeData
import com.melanoxy.noteelus.core.notee.NoteeEmbed
import com.melanoxy.noteelus.core.notee.NoteeField
import com.melanoxy.noteelus.core.notee.NoteeGraphChipKind
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isNoteeNumber
import com.melanoxy.noteelus.core.notee.noteeGraphKindOf
import com.melanoxy.noteelus.core.notee.noteeGraphTitleOf
import com.melanoxy.noteelus.core.notee.noteeTableCellCheckboxOf
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeCallout
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.readNoteeField
import com.melanoxy.noteelus.core.notee.readNoteeGraph
import com.melanoxy.noteelus.core.notee.readNoteeGraphSettings
import com.melanoxy.noteelus.core.notee.withoutNoteeSettings
import com.melanoxy.noteelus.core.notee.code.prettify.PrettifyParser
import com.melanoxy.noteelus.core.notee.code.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeEmbedPlace
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphDefaultColors
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeList.NoteeListUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownValues
import com.melanoxy.noteelus.ui.screens.composition.noteeStyledText
import com.melanoxy.noteelus.ui.screens.composition.noteeValueWords
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_error_unclosed_fence
import com.melanoxy.noteelus.core.resources.composition_graph_chip_decimal_comma
import com.melanoxy.noteelus.core.resources.composition_graph_chip_different_lengths
import com.melanoxy.noteelus.core.resources.composition_graph_chip_formula
import com.melanoxy.noteelus.core.resources.composition_graph_chip_list_expected
import com.melanoxy.noteelus.core.resources.composition_graph_chip_negative_slice
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_slice
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_y_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_not_a_number
import com.melanoxy.noteelus.core.resources.composition_graph_chip_other_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_second_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_unclosed_list

private val tinyCodeParser = PrettifyParser()

private val tinyPrettifyAliases = mapOf(
    "kotlin" to "kt", "kt" to "kt",
    "javascript" to "js", "js" to "js", "jsx" to "js",
    "typescript" to "ts", "ts" to "ts", "tsx" to "ts",
    "python" to "py", "py" to "py",
    "java" to "java",
    "json" to "js",
    "xml" to "xml", "html" to "html", "htm" to "html",
    "css" to "css",
    "sql" to "sql",
    "sh" to "sh", "bash" to "sh", "zsh" to "sh", "shell" to "sh",
    "c" to "c", "cpp" to "cpp", "h" to "c",
    "swift" to "swift", "go" to "go", "rust" to "rs", "rs" to "rs",
    "yaml" to "yaml", "yml" to "yaml", "toml" to "yaml",
    "ruby" to "rb", "rb" to "rb", "php" to "php",
)

/**
 * Renders standalone Notee/Markdown content for Tiny Noteelus without touching the Noteelus DB.
 * Supports formulas, tables, sculpted graphs, callouts, syntax-highlighted code blocks, collapsible
 * sections, embedded preview pictures (DOCX/ODT), and local sibling images for disk Markdown files.
 */
internal suspend fun renderTinyNoteeItems(
    tabId: Long,
    text: String,
    colors: NoteeColors,
    sections: Map<String, Boolean>,
    onToggleSection: (String, Boolean) -> Unit,
    previewPicturePaths: Map<String, String>,
    sourceDirectoryPath: String?,
    fileStorageManager: FileStorageManager?,
): List<CompositionItem> {
    val words = noteeValueWords()
    return withContext(Dispatchers.Default) {
        val blocks = parseNoteeBlocks(text)
        val values = noteeValuesOf(blocks)
        val shown = NoteeShownValues(values, words)
        val inlineValues = HashMap<String, NoteeShownValue>()
        fun valueOf(source: String): NoteeShownValue = inlineValues.getOrPut(source) { shown.of(source) }
        fun styled(part: String): AnnotatedString = noteeStyledText(part, ::valueOf, colors)

        var rank = 0
        var sectionIndex = 0
        fun nextKey(kind: String) = "tiny:$tabId:$kind:${rank++}"

        suspend fun resolvePicturePath(dest: String): String? {
            previewPicturePaths[dest]?.let { return it }
            if (sourceDirectoryPath == null || fileStorageManager == null) return null
            if (dest.startsWith("http://", ignoreCase = true) || dest.startsWith("https://", ignoreCase = true)) return null
            val cleaned = dest.removePrefix("./").trim()
            if (cleaned.isEmpty() || ".." in cleaned) return null
            val candidate = if (cleaned.startsWith("/")) cleaned else "$sourceDirectoryPath/$cleaned"
            return if (runCatching { fileStorageManager.fileExists(candidate) }.getOrDefault(false)) candidate else null
        }

        suspend fun renderParagraphOrAttachments(raw: String): List<CompositionItem> {
            val key = nextKey("p")
            val items = mutableListOf<CompositionItem>()
            val gallery = mutableListOf<NoteeAttachedFile>()
            var textStart = -1
            var textEnd = 0
            var hasEmbed = false

            fun subKey() = "$key:${items.size}"
            fun flushGallery() {
                if (gallery.isEmpty()) return
                items += CompositionItem.Attachment(subKey(), NoteeAttachmentUiState(NoteeAttachmentKind.Gallery, gallery.toList()))
                gallery.clear()
            }
            fun flushText() {
                if (textStart < 0) return
                items += CompositionItem.Text(subKey(), styled(raw.substring(textStart, textEnd)))
                textStart = -1
            }

            var start = 0
            while (true) {
                var end = start
                while (!isNoteeLineEnd(raw, end)) end++
                val embeds = readNoteeEmbeds(raw.substring(start, end))
                if (embeds == null) {
                    flushGallery()
                    if (textStart < 0) textStart = start
                    textEnd = end
                } else {
                    hasEmbed = true
                    flushText()
                    embeds.forEachIndexed { idx, embed ->
                        val place = NoteeEmbedPlace(start, end, idx)
                        if (embed.dest.startsWith("http://", ignoreCase = true) || embed.dest.startsWith("https://", ignoreCase = true)) {
                            flushGallery()
                            val label = embed.alt.ifEmpty { embed.dest }
                            items += CompositionItem.Text(subKey(), styled("[$label](${embed.dest})"))
                        } else {
                            val resolved = resolvePicturePath(embed.dest)
                            val fileType = FileType.fromExtension(embed.dest.substringAfterLast('.', ""))
                            if (resolved != null && fileType == FileType.PICTURE) {
                                gallery += NoteeAttachedFile(
                                    alt = embed.alt,
                                    name = embed.dest,
                                    path = resolved,
                                    hasIgnoredAttributes = false,
                                    look = embed.look,
                                    place = place,
                                )
                            } else {
                                flushGallery()
                                val kind = when {
                                    resolved == null -> NoteeAttachmentKind.Missing
                                    fileType == FileType.PDF -> NoteeAttachmentKind.Pdf
                                    else -> NoteeAttachmentKind.File
                                }
                                items += CompositionItem.Attachment(
                                    subKey(),
                                    NoteeAttachmentUiState(
                                        kind,
                                        listOf(
                                            NoteeAttachedFile(
                                                alt = embed.alt,
                                                name = embed.dest,
                                                path = resolved.orEmpty(),
                                                hasIgnoredAttributes = false,
                                                look = NoteePictureLook(),
                                                place = place,
                                            )
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                }
                if (end == raw.length) break
                start = if (raw.startsWith("\r\n", end)) end + 2 else end + 1
            }
            flushGallery()
            flushText()
            return if (hasEmbed) items else listOf(CompositionItem.Text(key = key, text = styled(raw)))
        }

        suspend fun convertBlocks(list: List<NoteeBlock>): List<CompositionItem> {
            val out = mutableListOf<CompositionItem>()
            for (block in list) {
                val raw = text.substring(block.start, block.end)
                when (block) {
                    is NoteeBlock.Blank -> Unit

                    is NoteeBlock.Title -> {
                        val size = when (block.level.coerceIn(1, 6)) {
                            1 -> NoteeTitleSize.BIG_TITLE
                            2 -> NoteeTitleSize.MEDIUM_TITLE
                            3 -> NoteeTitleSize.LARGE_TITLE
                            4 -> NoteeTitleSize.DEFAULT_TITLE
                            5 -> NoteeTitleSize.SMALL_TITLE
                            else -> NoteeTitleSize.TINY_TITLE
                        }
                        out += CompositionItem.Title(
                            key = nextKey("title"),
                            uiState = NoteeTitleUiState(
                                title = styled(block.text),
                                size = size,
                                level = block.level,
                            ),
                        )
                    }

                    is NoteeBlock.Divider -> {
                        out += CompositionItem.Divider(key = nextKey("divider"))
                    }

                    is NoteeBlock.Quote -> {
                        val callout = readNoteeCallout(block.text)
                        if (callout != null) {
                            out += CompositionItem.Callout(
                                key = nextKey("callout"),
                                type = callout.type,
                                title = callout.title?.let(::styled),
                                text = styled(callout.text),
                            )
                        } else {
                            out += CompositionItem.Quote(
                                key = nextKey("quote"),
                                quote = styled(block.text),
                            )
                        }
                    }

                    is NoteeBlock.ItemList -> {
                        val key = nextKey("list")
                        out += CompositionItem.ItemList(
                            key = key,
                            uiState = NoteeListUiState(
                                items = block.items.map { item ->
                                    NoteeListItemUiState(
                                        level = item.level,
                                        number = item.number,
                                        isChecked = item.isChecked.takeIf { item.box != null },
                                        text = styled(item.text),
                                        onCheckedChange = {},
                                    )
                                }
                            ),
                        )
                    }

                    is NoteeBlock.Table -> {
                        val headers = block.columns.map { it.header.text.withoutNoteeSettings() }
                        out += CompositionItem.Table(
                            key = nextKey("table"),
                            uiState = NoteeTableUiState(
                                caption = block.caption?.let { styled(it.text) },
                                name = block.caption?.name,
                                columns = block.columns.mapIndexed { idx, col ->
                                    NoteeTableColumnUiState(header = styled(headers[idx]), alignment = col.alignment)
                                },
                                sources = block.rows.map { row -> row.cells.map { it.text } },
                                backgrounds = block.rows.map { row -> row.cells.map { it.background } },
                                headerBackgrounds = block.columns.map { it.header.background },
                                cellCheckboxes = block.rows.map { row ->
                                    row.cells.map { cell -> if (cell.isFormula) null else noteeTableCellCheckboxOf(cell.text) }
                                },
                                rows = block.rows.mapIndexed { r, row ->
                                    row.cells.mapIndexed { c, cell ->
                                        when {
                                            cell.isFormula -> shown.styledOf(shown.values.valueOfCell(block, r, c) ?: NoteeData.Empty)
                                            isNoteeNumber(cell.text) -> AnnotatedString(cell.text.replace('.', ','))
                                            else -> styled(cell.text)
                                        }
                                    }
                                },
                            ),
                        )
                    }

                    is NoteeBlock.Code -> {
                        val graphKind = noteeGraphKindOf(block.language.lowercase())
                        if (graphKind != null) {
                            out += CompositionItem.Graph(
                                key = nextKey("graph"),
                                uiState = tinyGraphUiStateOf(graphKind, block, shown),
                            )
                        } else {
                            out += CompositionItem.Code(
                                key = nextKey("code"),
                                language = block.language,
                                code = tinyHighlightCode(block.language, block.code, colors),
                            )
                        }
                    }

                    is NoteeBlock.UnclosedFence -> {
                        out += CompositionItem.Error(
                            key = nextKey("error"),
                            raw = raw,
                            reason = Res.string.composition_error_unclosed_fence,
                        )
                    }

                    is NoteeBlock.Container -> {
                        val nested = convertBlocks(block.blocks)
                        if (block.name.substringBefore('-') in NOTEE_CONTAINER_DIRECTIVES) {
                            val secKey = "tiny:$tabId:sec:${sectionIndex++}"
                            val defaultOpen = block.attributes.any {
                                it.name.equals(NOTEE_SECTION_OPEN, ignoreCase = true) && it.value == null
                            }
                            out += CompositionItem.Details(
                                key = nextKey("details"),
                                title = block.label?.takeIf { it.isNotBlank() }?.let(::styled),
                                isOpen = sections[secKey] ?: defaultOpen,
                                onOpenChange = { open -> onToggleSection(secKey, open) },
                                items = nested,
                            )
                        } else {
                            out += CompositionItem.Frame(
                                key = nextKey("frame"),
                                name = block.name,
                                items = nested,
                            )
                        }
                    }

                    is NoteeBlock.ContainerCard -> {
                        out += CompositionItem.Text(key = nextKey("card"), text = styled(raw))
                    }

                    is NoteeBlock.Directive -> {
                        val field = readNoteeField(block) as? NoteeField
                        if (field != null && field.mode != "hide") {
                            val displayed = shown.of(field.name).text.ifEmpty { field.value.text }
                            out += CompositionItem.Variable(
                                key = nextKey("var"),
                                uiState = NoteeVariableUiState(
                                    editType = "ro",
                                    inputType = field.type,
                                    onValueChange = {},
                                    name = field.name,
                                    label = styled(field.label),
                                    value = displayed,
                                    options = field.options,
                                ),
                            )
                        }
                    }

                    is NoteeBlock.DirectiveError -> {
                        out += CompositionItem.Text(key = nextKey("dir"), text = styled(raw))
                    }

                    is NoteeBlock.Paragraph -> {
                        out += renderParagraphOrAttachments(raw)
                    }
                }
            }
            return out
        }

        convertBlocks(blocks)
    }
}

private fun tinyHighlightCode(language: String, code: String, colors: NoteeColors): AnnotatedString {
    val lang = language.lowercase().let { tinyPrettifyAliases[it] ?: it }
    if (!tinyCodeParser.knowsLanguage(lang)) return AnnotatedString(code)
    return parseCodeAsAnnotatedString(
        parser = tinyCodeParser,
        theme = codeThemeOf(colors),
        lang = lang,
        code = code,
    )
}

private fun tinyGraphUiStateOf(
    kind: String,
    block: NoteeBlock.Code,
    shown: NoteeShownValues,
): NoteeGraphUiState {
    val graph = readNoteeGraph(block.code, kind) { formula -> shown.values.valueOfFormula(formula) }
    val isPie = kind == "pie"
    val series = if (isPie) graph.series.take(1) else graph.series
    val settings = readNoteeGraphSettings(block.title)
    val count = if (isPie) series.firstOrNull()?.size ?: 0 else series.size
    val colors = noteeGraphDefaultColors(count).mapIndexed { rank, default ->
        settings.colors.getOrNull(rank)?.let(::noteeGraphColorOf) ?: default
    }
    val title = noteeGraphTitleOf(block.title)
    return NoteeGraphUiState(
        title = title,
        height = settings.height,
        graphType = kind,
        graphItems = series.mapIndexedNotNull { index, yValues ->
            if (yValues == null) null else NoteeGraphItem(
                label = graph.seriesNames.getOrElse(index) { "" },
                color = if (isPie) Color.Unspecified else colors[index],
                xUnitLabel = "",
                yUnitLabel = "",
                xValues = graph.xValues.take(yValues.size),
                yValues = yValues,
            )
        },
        xLabels = graph.xLabels,
        sliceColors = if (isPie) colors else emptyList(),
        chips = graph.chips.map { chip ->
            chip.error?.let { NoteeGraphChipUiState(Res.string.composition_graph_chip_formula, listOf(shown.chipOf(it))) }
                ?: NoteeGraphChipUiState(tinyGraphChipTextOf(chip.kind), chip.args)
        },
    )
}

private fun tinyGraphChipTextOf(kind: NoteeGraphChipKind) = when (kind) {
    NoteeGraphChipKind.DecimalComma -> Res.string.composition_graph_chip_decimal_comma
    NoteeGraphChipKind.UnclosedList -> Res.string.composition_graph_chip_unclosed_list
    NoteeGraphChipKind.NotANumber -> Res.string.composition_graph_chip_not_a_number
    NoteeGraphChipKind.ListExpected -> Res.string.composition_graph_chip_list_expected
    NoteeGraphChipKind.Formula, NoteeGraphChipKind.Waiting -> Res.string.composition_graph_chip_formula
    NoteeGraphChipKind.DifferentLengths -> Res.string.composition_graph_chip_different_lengths
    NoteeGraphChipKind.SecondXLine -> Res.string.composition_graph_chip_second_x_line
    NoteeGraphChipKind.OtherLine -> Res.string.composition_graph_chip_other_line
    NoteeGraphChipKind.NoXLine -> Res.string.composition_graph_chip_no_x_line
    NoteeGraphChipKind.NoYLine -> Res.string.composition_graph_chip_no_y_line
    NoteeGraphChipKind.NegativeSlice -> Res.string.composition_graph_chip_negative_slice
    NoteeGraphChipKind.NoSlice -> Res.string.composition_graph_chip_no_slice
}
