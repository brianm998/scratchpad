package scratchpad.shared.copy

import scratchpad.shared.attach.Attachment

/** What the Copy button puts on the clipboard: the text and, when there is one, an image. */
data class CopyPayload(val text: String, val image: Attachment?)
