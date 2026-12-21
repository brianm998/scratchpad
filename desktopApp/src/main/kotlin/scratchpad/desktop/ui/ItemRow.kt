package scratchpad.desktop.ui

import scratchpad.desktop.platform.ShareAnchor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import scratchpad.shared.model.ItemRow

@Composable
fun ItemRowView(
    row: ItemRow,
    statusName: String,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onComplete: () -> Unit,
    onEmail: () -> Unit,
    onSaveMarkdown: () -> Unit,
    onNativeShare: ((ShareAnchor) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val item = row.item
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 52.dp).clickable(onClick = onOpen).testTag("item-row-${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier.width(6.dp).fillMaxHeight().background(PriorityColors.of(item.priority))
                .testTag("priority-${item.id}"),
        )
        Text(
            item.title.ifEmpty { "Untitled" },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).testTag("item-title-${item.id}"),
        )
        Text(statusName, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp))
        if (row.attachmentCount > 0) {
            Icon(Icons.Outlined.AttachFile, contentDescription = "Attachments", modifier = Modifier.padding(end = 2.dp))
            Text(row.attachmentCount.toString(), modifier = Modifier.padding(end = 8.dp).testTag("attachments-${item.id}"))
        }
        CopyButton(onCopy, tag = "copy-${item.id}")
        ShareButton(onEmail, onSaveMarkdown, tag = "share-${item.id}", onNativeShare = onNativeShare)
        CompleteButton(onComplete, tag = "complete-${item.id}")
    }
}
