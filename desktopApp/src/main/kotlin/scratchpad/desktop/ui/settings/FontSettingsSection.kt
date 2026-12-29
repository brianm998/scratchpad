package scratchpad.desktop.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import scratchpad.desktop.ui.fieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import scratchpad.desktop.platform.LocalMac
import scratchpad.desktop.ui.FontState
import scratchpad.shared.settings.FontSize

private const val DEFAULT_LABEL = "Default (monospace)"

/** The family choices: the default first, then installed monospace families, then all others. */
fun fontFamilyChoices(monospace: List<String>, all: List<String>): List<String> {
    val mono = monospace.toSet()
    return monospace + all.filter { it !in mono }
}

@Composable
fun FontSettingsSection(fonts: FontState) {
    val familyName by fonts.familyName.collectAsState()
    val size by fonts.size.collectAsState()
    val mac = LocalMac.current
    val mod = if (mac) "Cmd" else "Ctrl"

    Text("Font", style = MaterialTheme.typography.titleMedium)

    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.testTag("font-family")) {
            Text(familyName.ifEmpty { DEFAULT_LABEL })
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(DEFAULT_LABEL) },
                onClick = { fonts.setFamily(""); open = false },
                modifier = Modifier.testTag("font-family-default"),
            )
            val choices = remember(fonts) { fontFamilyChoices(fonts.installed.monospace, fonts.installed.families) }
            choices.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { fonts.setFamily(name); open = false },
                    modifier = Modifier.testTag("font-family-option-$name"),
                )
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = fonts::smaller, modifier = Modifier.testTag("font-smaller")) { Text("−") }
        var text by remember(size) { mutableStateOf(size.toString()) }
        OutlinedTextField(
            colors = fieldColors(),
            value = text,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(3)
                text = digits
                val n = digits.toIntOrNull()
                if (n != null && n >= FontSize.MIN) fonts.setSize(n).also { text = FontSize.clamp(n).toString() }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(96.dp).testTag("font-size-field")
                .onFocusChanged { if (!it.isFocused) text = size.toString() },
        )
        OutlinedButton(onClick = fonts::bigger, modifier = Modifier.testTag("font-bigger")) { Text("+") }
        TextButton(onClick = fonts::reset, modifier = Modifier.testTag("font-reset")) { Text("Reset") }
    }

    Text(
        "The quick brown fox jumps over the lazy dog 0123456789",
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("font-preview"),
    )
    Text("Shortcuts: $mod - / $mod +", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("font-hint"))
}
