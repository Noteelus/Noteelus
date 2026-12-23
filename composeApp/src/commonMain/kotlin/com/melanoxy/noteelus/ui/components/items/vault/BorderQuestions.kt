package com.melanoxy.noteelus.ui.components.items.vault

import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.copy_out_text
import noteelus.composeapp.generated.resources.copy_out_title
import noteelus.composeapp.generated.resources.exit_between_text
import noteelus.composeapp.generated.resources.exit_between_title
import noteelus.composeapp.generated.resources.exit_copy_between_text
import noteelus.composeapp.generated.resources.exit_copy_between_title
import noteelus.composeapp.generated.resources.exit_folder_name_only
import noteelus.composeapp.generated.resources.exit_here_too_not_you
import noteelus.composeapp.generated.resources.exit_here_too_text
import noteelus.composeapp.generated.resources.exit_here_too_title
import noteelus.composeapp.generated.resources.exit_move_button
import noteelus.composeapp.generated.resources.exit_unsealed_text
import noteelus.composeapp.generated.resources.exit_unsealed_title
import noteelus.composeapp.generated.resources.remove_encryption_button
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.move_out_button
import noteelus.composeapp.generated.resources.move_out_some
import noteelus.composeapp.generated.resources.move_out_text
import noteelus.composeapp.generated.resources.move_out_title
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.core.common.getPluralString
import com.melanoxy.noteelus.core.common.getString

// The questions at the border (docs/design/encrypted-containers.md, §5), asked before rows leave an
// encrypted container. Since the owner's decision of 14 November each is the exit's dialog
// (ContainerDialog.Exit) with the password of the container left; these are its words, which the
// dialog shows and the tests read

// A line of the question: a string or a plural with its arguments
sealed interface ExitLine {
    class Text(val resource: StringResource, val args: List<Any> = emptyList()) : ExitLine
    class Plural(val resource: PluralStringResource, val quantity: Int, val args: List<Any>) : ExitLine
}

suspend fun ExitLine.read(): String = when (this) {
    is ExitLine.Text -> getString(resource, *args.toTypedArray())
    is ExitLine.Plural -> getPluralString(resource, quantity, *args.toTypedArray())
}

// Its title, its text (none for an empty folder between two containers: the title says it all), its
// button, and a line under the field
class ExitLines(val title: ExitLine, val text: ExitLine?, val button: StringResource, val note: ExitLine?)

// « Sortir de « Coffre » ? » with how many notes leave the encryption, all those moved or some of the
// rows (« 2 des 5 notes sortent de « Coffre » »); « Copier hors de « Coffre » ? »; between two
// encrypted containers « Déplacer de « Coffre » vers « Archives » ? »; taken out on another device
// « Sortir de « Coffre » ici aussi ? »
fun exitLinesOf(dialog: ContainerDialog.Exit): ExitLines {
    val name = dialog.container.name
    return when (val question = dialog.question) {
        is ExitQuestion.Elsewhere -> if (question.isWhole) ExitLines(
            ExitLine.Text(Res.string.exit_unsealed_title, listOf(name)),
            ExitLine.Plural(Res.plurals.exit_unsealed_text, question.notes, listOf(question.notes)),
            Res.string.remove_encryption_button,
            ExitLine.Text(Res.string.exit_here_too_not_you),
        ) else ExitLines(
            ExitLine.Text(Res.string.exit_here_too_title, listOf(name)),
            ExitLine.Plural(Res.plurals.exit_here_too_text, question.notes, listOf(question.notes, name)),
            Res.string.move_out_button,
            ExitLine.Text(Res.string.exit_here_too_not_you),
        )
        is ExitQuestion.ByHand -> {
            val into = question.into
            val notes = question.notes
            when {
                into == null && !question.isCut ->
                    ExitLines(ExitLine.Text(Res.string.copy_out_title, listOf(name)), ExitLine.Text(Res.string.copy_out_text), Res.string.explorer_tool_copy, null)
                into == null -> ExitLines(
                    ExitLine.Text(Res.string.move_out_title, listOf(name)),
                    when (notes) {
                        // An empty folder: its name leaves the encryption all the same
                        0 -> ExitLine.Text(Res.string.exit_folder_name_only)
                        question.outOf -> ExitLine.Plural(Res.plurals.move_out_text, notes, listOf(notes))
                        else -> ExitLine.Plural(Res.plurals.move_out_some, notes, listOf(notes, question.outOf, name))
                    },
                    Res.string.move_out_button,
                    null,
                )
                !question.isCut -> ExitLines(
                    ExitLine.Text(Res.string.exit_copy_between_title, listOf(name, into.name)),
                    ExitLine.Text(Res.string.exit_copy_between_text, listOf(into.name)),
                    Res.string.explorer_tool_copy,
                    null,
                )
                else -> ExitLines(
                    ExitLine.Text(Res.string.exit_between_title, listOf(name, into.name)),
                    if (notes == 0) null else ExitLine.Plural(Res.plurals.exit_between_text, notes, listOf(notes, name, into.name)),
                    Res.string.exit_move_button,
                    null,
                )
            }
        }
    }
}
