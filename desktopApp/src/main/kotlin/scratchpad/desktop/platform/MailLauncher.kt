package scratchpad.desktop.platform

import java.awt.Desktop
import java.net.URI

/** Opens the default mail client on a mailto URI; faked in tests. */
interface MailLauncher {
    fun mail(uri: URI)
}

class DesktopMailLauncher : MailLauncher {
    override fun mail(uri: URI) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
            Desktop.getDesktop().mail(uri)
        }
    }
}
