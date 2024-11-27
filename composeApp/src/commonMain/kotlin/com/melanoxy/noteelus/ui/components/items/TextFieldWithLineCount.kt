package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import com.melanoxy.noteelus.data.model.KeyShortcut
import com.melanoxy.noteelus.data.model.TextMetrics
import com.melanoxy.noteelus.data.model.toShortcut
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.EditorStyle
import kotlinx.coroutines.launch


@Composable
fun TextFieldWithLineCount(
    modifier: Modifier = Modifier,
    textFieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onKeyShortcutPressed: (KeyShortcut) -> Unit
) {
    val (lineCount, setLineCount) = remember { mutableStateOf(0) }
    val (lineHeight, setLineHeight) = remember { mutableStateOf(0f) }
    val (currentLine, setCurrentLine) = remember { mutableStateOf(0) } //selected line
    // Add this to store the TextLayoutResult
    val textLayoutResultState = remember { mutableStateOf<TextLayoutResult?>(null) }

    val textMeasurer = rememberTextMeasurer()

    val lineNumberMetrics = with(LocalDensity.current) {
        val textLayoutResult = textMeasurer.measure(
            text = AnnotatedString((lineCount).toString()),
            style = EditorStyle()
        )

        TextMetrics(
            width = textLayoutResult.size.width.toDp(),
            height = textLayoutResult.size.height.toDp()
        )
    }

    val totalLineSpacing = with(LocalDensity.current) {
        lineHeight.toDp()
    }

    // Update current line whenever the cursor moves
    textLayoutResultState.value?.let { textLayoutResult ->
        val cursorPosition = textFieldValue.selection.start
        setCurrentLine(textLayoutResult.getLineForOffset(cursorPosition))
    }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    /*LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }
            .collect { scrollOffset ->
                // Do something when scroll position changes
                println("Current scroll position: $scrollOffset")
                println("Is currently scrolling: ${scrollState.isScrollInProgress}")
                println("Can scroll forward: ${scrollState.canScrollForward}")
                println("Can scroll backward: ${scrollState.canScrollBackward}")
                println("Maximum scroll: ${scrollState.maxValue}")

                if (scrollOffset >= scrollState.maxValue - 200) {  // 200px threshold
                    // Add more items
                    //onBottomOfEditorReached()
                    println("end reached")
                }else println("end not reached")

            }
    }*/

    Box(
        modifier = modifier
            .onPreviewKeyEvent { keyEvent ->
                val shortcut = keyEvent.toShortcut()
                if (shortcut != null) {
                    onKeyShortcutPressed(shortcut)
                    true // Consume the event if a shortcut is detected
                } else {
                    false // Do not consume the event if no shortcut is detected
                }
            }
            .verticalScroll(scrollState)
    ) {
        // Line numbers
        repeat(lineCount) { line ->

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(lineNumberMetrics.height)
                    .offset(y = totalLineSpacing * line),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {

                Text(
                    text =  " ${line + 1}",
                    color = if (line == currentLine) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.surfaceTint,
                    style = EditorStyle()
                )

            }

        }

        val customTextSelectionColors = TextSelectionColors(
            handleColor = MaterialTheme.colorScheme.onPrimaryContainer,
            backgroundColor = MaterialTheme.colorScheme.onBackground
        )

        CompositionLocalProvider(LocalTextSelectionColors provides customTextSelectionColors) {

            val accentColor = MaterialTheme.colorScheme.primary
            val onBackgroundColor = MaterialTheme.colorScheme.onPrimaryContainer
            val surfaceColor = MaterialTheme.colorScheme.surface

            BasicTextField(
                modifier = Modifier
                    .drawBehind {
                        // Draw highlight for current line
                        val yOffset = currentLine * lineHeight
                        drawRect(
                            color = onBackgroundColor.copy(alpha = 0.02f),
                            topLeft = Offset(0f, yOffset),
                            size = Size(size.width, lineHeight)
                        )
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, yOffset),
                            size = Size(6f, lineHeight),
                            cornerRadius = CornerRadius(2f, 2f)
                        )

                        drawRoundRect(
                            color = surfaceColor,  // little border to show where is the edit part on the selected line
                            topLeft = Offset((lineNumberMetrics.width + BigPadding).toPx(), yOffset),
                            size = Size(size.width -(lineNumberMetrics.width + BigPadding).toPx(), lineHeight),
                            style = Stroke(width = 1f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                    .fillMaxSize()
                    .padding(start = lineNumberMetrics.width + BigPadding),
                value = textFieldValue,
                onValueChange = onValueChange,
                textStyle = EditorStyle(),
                onTextLayout = { result ->

                    if (result.lineCount > 0) {

                        setLineCount(result.lineCount)
                        setLineHeight(result.multiParagraph.height / result.lineCount)

                        textLayoutResultState.value = result //to trigger the visual show the line where we are

                        // Update current line where we at
                        val cursorPosition = textFieldValue.selection.start
                        setCurrentLine(result.getLineForOffset(cursorPosition))

                        // Check if cursor is near bottom
                        val isNearBottom = currentLine >= result.lineCount - 3

                        if (isNearBottom) { //if near bottom scroll to it
                            scope.launch {
                                scrollState.animateScrollTo(scrollState.maxValue)
                            }
                        }

                    }
                },
                cursorBrush = SolidColor(accentColor),
                keyboardActions = KeyboardActions(
                    onDone = {
                        // Handle done action
                    }
                ),
                visualTransformation = VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Text
                ),
            )

        }



    }
}