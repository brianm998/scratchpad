package scratchpad.desktop.ui.edit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import scratchpad.shared.attach.Attachment
import scratchpad.shared.attach.AttachmentKind
import java.io.File
import java.util.concurrent.ConcurrentHashMap

fun AttachmentKind.icon(): ImageVector = when (this) {
    AttachmentKind.IMAGE -> Icons.Default.Image
    AttachmentKind.VIDEO -> Icons.Default.Videocam
    AttachmentKind.PDF -> Icons.Default.PictureAsPdf
    AttachmentKind.TEXT -> Icons.Default.Description
    AttachmentKind.AUDIO -> Icons.Default.AudioFile
    AttachmentKind.ARCHIVE -> Icons.Default.FolderZip
    AttachmentKind.GENERIC -> Icons.AutoMirrored.Filled.InsertDriveFile
}

/** Downscaled thumbnails, cached by file path; null results (undecodable) are cached too. */
object ThumbnailCache {
    private const val SIZE = 64
    private val cache = ConcurrentHashMap<String, java.util.Optional<ImageBitmap>>()

    fun load(file: File): ImageBitmap? =
        cache.getOrPut(file.path) { java.util.Optional.ofNullable(decode(file)) }.orElse(null)

    private fun decode(file: File): ImageBitmap? = try {
        val image = SkiaImage.makeFromEncoded(file.readBytes())
        val scale = minOf(SIZE.toFloat() / image.width, SIZE.toFloat() / image.height, 1f)
        val w = maxOf(1, (image.width * scale).toInt())
        val h = maxOf(1, (image.height * scale).toInt())
        val surface = Surface.makeRasterN32Premul(w, h)
        surface.canvas.drawImageRect(image, Rect.makeWH(w.toFloat(), h.toFloat()))
        surface.makeImageSnapshot().toComposeImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttachmentIcon(attachment: Attachment, file: File, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val thumbnail by produceState<ImageBitmap?>(null, file.path, attachment.kind) {
        value = if (attachment.kind == AttachmentKind.IMAGE) {
            withContext(Dispatchers.IO) { ThumbnailCache.load(file) }
        } else null
    }
    TooltipArea(
        tooltip = {
            Surface(shape = RoundedCornerShape(4.dp), tonalElevation = 4.dp) {
                Text(attachment.originalName, Modifier.androidx_pad())
            }
        },
        modifier = modifier,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(4.dp))
                .testTag("attachment-${attachment.id}")
                .combinedClickable(onClick = {}, onDoubleClick = onOpen),
        ) {
            val bmp = thumbnail
            if (bmp != null) {
                Image(bmp, attachment.originalName, Modifier.size(36.dp), contentScale = ContentScale.Crop)
            } else {
                Icon(
                    attachment.kind.icon(), attachment.originalName, Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun Modifier.androidx_pad(): Modifier = this.then(Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
