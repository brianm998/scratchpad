package scratchpad.desktop.ui.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldDefaults
import scratchpad.desktop.ui.fieldColors
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.layout.defaultMinSize
import scratchpad.shared.keys.VisualLines
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import scratchpad.desktop.platform.isAppShortcut
import scratchpad.desktop.platform.isStrayControlChar
import scratchpad.desktop.platform.toKeyInput
import scratchpad.shared.keys.ClipboardPort
import scratchpad.shared.keys.EditorText
import scratchpad.shared.keys.FieldKind
import scratchpad.shared.keys.KeyEffect
import scratchpad.shared.keys.KeyHandler
import scratchpad.shared.keys.ModeState
import scratchpad.shared.keys.shiftedKeyEdit
import java.text.BreakIterator

/**
 * Text field with a [KeyHandler] in front of it. Key presses go to the handler first;
 * when it consumes them, the field shows the handler's text and selection instead.
 * App-owned shortcuts never reach the handler. The handler is replaced at once when
 * [handler] changes (editing mode switched in settings). [modifier] applies to the field, [containerModifier] to the field plus indicator. [indicator] is shown under
 * the field with the current mode state (vi uses it for `-- NORMAL --`).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ModalTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    field: FieldKind,
    handler: KeyHandler,
    clipboard: ClipboardPort,
    onFocusEffect: (KeyEffect) -> Unit,
    modifier: Modifier = Modifier,
    containerModifier: Modifier = Modifier,
    isNewItem: Boolean = false,
    fillHeight: Boolean = false,
    singleLine: Boolean = false,
    placeholder: @Composable (() -> Unit)? = null,
    indicator: @Composable (ModeState) -> Unit = { ModeIndicator(it, field) },
) {
    var modeState by remember(handler) { mutableStateOf(handler.initialState(field, isNewItem)) }
    val highlight = REGION_COLOR
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportHeight by remember { mutableStateOf(0) }
    val interaction = remember { MutableInteractionSource() }
    val mac = scratchpad.desktop.platform.LocalMac.current
    var focused by remember { mutableStateOf(false) }
    val fieldFocus = scratchpad.desktop.platform.LocalTextFieldFocus.current
    androidx.compose.runtime.DisposableEffect(fieldFocus) { onDispose { fieldFocus.focused = false } }
    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(MaterialTheme.colorScheme.primary, REGION_COLOR),
    ) {
    Column(containerModifier) {
        val vt = regionHighlight(modeState.markAnchor(), value.selection.end, highlight)
        BasicTextField(
            value = value,
            onValueChange = { nv ->
                if (nv.text != value.text) {
                    modeState = handler.onTextChanged(
                        modeState,
                        EditorText(value.text, value.selection.start, value.selection.end),
                        EditorText(nv.text, nv.selection.start, nv.selection.end),
                    )
                }
                onValueChange(nv)
            },
            singleLine = singleLine,
            visualTransformation = vt,
            onTextLayout = { layout = it },
            textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            interactionSource = interaction,
            decorationBox = { inner ->
                val colors = fieldColors()
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value.text,
                    innerTextField = inner,
                    enabled = true,
                    singleLine = singleLine,
                    visualTransformation = vt,
                    interactionSource = interaction,
                    placeholder = placeholder,
                    colors = colors,
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = true,
                            isError = false,
                            interactionSource = interaction,
                            colors = colors,
                        )
                    },
                )
            },
            modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = TextFieldDefaults.MinHeight).onSizeChanged { viewportHeight = it.height }.onFocusChanged { focused = it.isFocused; fieldFocus.focused = it.isFocused }.then(if (fillHeight) Modifier.weight(1f) else Modifier)
                .onPreviewKeyEvent { e ->
                val typed = fieldFocus.typedEvents
                if (typed.swallows(e.type)) return@onPreviewKeyEvent true
                val owns = fieldFocus.modeOwnsCtrl
                if (!isAppShortcut(e, mac, owns) && isStrayControlChar(e.type, e.isCtrlPressed)) return@onPreviewKeyEvent true
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (isAppShortcut(e, mac, owns)) {
                    typed.keyDown(consumedByHandler = false)
                    return@onPreviewKeyEvent false
                }
                val r = handler.handle(
                    modeState, e.toKeyInput(),
                    EditorText(value.text, value.selection.start, value.selection.end, layout?.let { LayoutLines(it, viewportHeight) }),
                    field, clipboard,
                )
                modeState = r.modeState
                typed.keyDown(r.consumed)
                if (!r.consumed) {
                    // Shift+Enter / Shift+Backspace: the text field binds neither, so apply them like typing.
                    val old = EditorText(value.text, value.selection.start, value.selection.end)
                    val new = shiftedKeyEdit(e.toKeyInput(), old, field, ::precedingCharacterBreak)
                        ?: return@onPreviewKeyEvent false
                    modeState = handler.onTextChanged(modeState, old, new)
                    onValueChange(TextFieldValue(new.text, TextRange(new.selectionStart, new.selectionEnd)))
                    return@onPreviewKeyEvent true
                }
                onValueChange(
                    TextFieldValue(r.text.text, TextRange(r.text.selectionStart, r.text.selectionEnd)),
                )
                for (fx in r.effects) {
                    when (fx) {
                        is KeyEffect.WriteClipboard -> clipboard.write(fx.text)
                        KeyEffect.FocusTitle, KeyEffect.FocusBody -> onFocusEffect(fx)
                    }
                }
                true
            },
        )
        if (focused) indicator(modeState)
    }
    }
}

/** Where plain Backspace stops: the start of the character (grapheme cluster) before [index]. */
private fun precedingCharacterBreak(text: String, index: Int): Int =
    BreakIterator.getCharacterInstance().run {
        setText(text)
        preceding(index).coerceAtLeast(0)
    }

/** macOS-style selection blue, used for the emacs region. */
private val REGION_COLOR = Color(0xFFB3D4FC)

/** [VisualLines] backed by the field's last text layout. */
private class LayoutLines(private val layout: TextLayoutResult, private val viewportHeight: Int) : VisualLines {
    override val pageLines: Int
        get() {
            val lineHeight = layout.getLineBottom(0) - layout.getLineTop(0)
            return if (viewportHeight <= 0 || lineHeight <= 0f) super.pageLines
            else maxOf(1, (viewportHeight / lineHeight).toInt())
        }

    override fun moveVertical(pos: Int, dir: Int, goalX: Int?): Pair<Int, Int> {
        val p = pos.coerceIn(0, layout.layoutInput.text.length)
        val x = goalX ?: layout.getHorizontalPosition(p, true).toInt()
        val target = layout.getLineForOffset(p) + dir
        if (target < 0 || target >= layout.lineCount) return p to x
        val y = (layout.getLineTop(target) + layout.getLineBottom(target)) / 2
        return layout.getOffsetForPosition(Offset(x.toFloat(), y)) to x
    }
}

/** Highlights the emacs region between [mark] and [cursor] while the real selection stays collapsed. */
private fun regionHighlight(mark: Int?, cursor: Int, color: Color): VisualTransformation =
    if (mark == null || mark == cursor) VisualTransformation.None
    else VisualTransformation { text ->
        val a = minOf(mark, cursor).coerceIn(0, text.length)
        val b = maxOf(mark, cursor).coerceIn(0, text.length)
        TransformedText(
            AnnotatedString.Builder(text).apply { addStyle(SpanStyle(background = color), a, b) }.toAnnotatedString(),
            OffsetMapping.Identity,
        )
    }
