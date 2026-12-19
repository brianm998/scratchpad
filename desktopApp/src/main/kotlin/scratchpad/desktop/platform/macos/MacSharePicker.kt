package scratchpad.desktop.platform.macos

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import scratchpad.desktop.platform.NativeSharePicker
import scratchpad.desktop.platform.ShareAnchor

/** NSSharingServicePicker through the Objective-C runtime via JNA. Native failures are logged, not thrown. */
class MacSharePicker : NativeSharePicker {
    @Structure.FieldOrder("x", "y", "w", "h")
    open class NSRect(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var w: Double = 0.0, @JvmField var h: Double = 0.0) : Structure() {
        class ByValue(x: Double, y: Double, w: Double, h: Double) : NSRect(x, y, w, h), Structure.ByValue
    }

    fun interface Work : Callback { fun invoke(context: Pointer?) }

    private val objc = NativeLibrary.getInstance("objc")
    private val system = NativeLibrary.getInstance("System")
    private val msgSend: Function = objc.getFunction("objc_msgSend")
    private val dispatchAsync: Function = system.getFunction("dispatch_async_f")
    private val mainQueue: Pointer = system.getGlobalVariableAddress("_dispatch_main_q")
    private val pending = java.util.concurrent.ConcurrentLinkedQueue<Work>()
    private var picker: Pointer? = null

    init {
        NativeLibrary.getInstance("AppKit") // load AppKit so its classes are registered
    }

    private fun cls(name: String): Pointer = objc.getFunction("objc_getClass").invokePointer(arrayOf(name))
    private fun sel(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf(name))
    private fun send(target: Pointer?, selector: String, vararg args: Any?): Pointer? =
        msgSend.invokePointer(arrayOf(target, sel(selector), *args))

    override fun show(text: String, attachmentPaths: List<String>, anchor: ShareAnchor?) {
        val work = object : Work {
            override fun invoke(context: Pointer?) {
                pending.remove(this)
                try { showOnMainThread(text, attachmentPaths, anchor) } catch (e: Throwable) {
                    System.err.println("Native share failed: $e")
                }
            }
        }
        try {
            pending.add(work) // keeps the callback reachable until it has run
            dispatchAsync.invoke(Void.TYPE, arrayOf(mainQueue, null, work))
        } catch (e: Throwable) {
            pending.remove(work)
            System.err.println("Native share failed: $e")
        }
    }

    private fun showOnMainThread(text: String, paths: List<String>, anchor: ShareAnchor?) {
        val array = send(cls("NSMutableArray"), "arrayWithCapacity:", 8L)
        send(array, "addObject:", send(cls("NSString"), "stringWithUTF8String:", text))
        for (p in paths) {
            send(array, "addObject:", send(cls("NSURL"), "fileURLWithPath:", send(cls("NSString"), "stringWithUTF8String:", p)))
        }
        val app = send(cls("NSApplication"), "sharedApplication")
        val window = send(app, "keyWindow") ?: send(app, "mainWindow") ?: error("no key window")
        val view = send(window, "contentView") ?: error("no content view")
        val a = anchor ?: ShareAnchor(0.0, 0.0, 1.0, 1.0, 1.0)
        // AppKit views are not flipped: y counts from the bottom.
        val rect = NSRect.ByValue(a.x, a.contentHeight - a.y - a.height, a.width, a.height)
        val created = send(send(cls("NSSharingServicePicker"), "alloc"), "initWithItems:", array)
            ?: error("picker not created")
        picker = created
        // NSRectEdge: NSMinYEdge = 1 (below the button in an unflipped view)
        send(created, "showRelativeToRect:ofView:preferredEdge:", rect, view, 1L)
    }
}
