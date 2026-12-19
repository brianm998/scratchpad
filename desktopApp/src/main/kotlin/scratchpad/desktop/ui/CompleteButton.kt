package scratchpad.desktop.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

@Composable
fun CompleteButton(onComplete: () -> Unit, modifier: Modifier = Modifier, tag: String = "complete-button") {
    IconButton(onClick = onComplete, modifier = modifier.testTag(tag)) {
        Icon(Icons.Outlined.CheckCircle, contentDescription = "Complete")
    }
}
