package scratchpad.desktop.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import scratchpad.shared.settings.FontSize
import scratchpad.shared.settings.SettingsRepository
import java.awt.GraphicsEnvironment
import java.awt.font.FontRenderContext

/** Emacs-like monospace candidates per platform, in order of preference. */
fun platformDefaultFamilies(osName: String = System.getProperty("os.name") ?: ""): List<String> = when {
    osName.contains("mac", ignoreCase = true) -> listOf("Menlo")
    osName.contains("win", ignoreCase = true) -> listOf("Consolas")
    else -> listOf("DejaVu Sans Mono")
}

/**
 * The family name to use: [stored] if installed, else the first installed of [defaults],
 * else null (meaning the generic monospace family).
 */
fun resolveFamilyName(stored: String, installed: Collection<String>, defaults: List<String>): String? {
    if (stored.isNotEmpty() && stored in installed) return stored
    return defaults.firstOrNull { it in installed }
}

/** Loads an installed family by name through Skia's font manager. */
private fun loadFamily(name: String): FontFamily? {
    val face = FontMgr.default.matchFamilyStyle(name, FontStyle.NORMAL) ?: return null
    return FontFamily(Typeface(face, name))
}

/** Installed font families and which of them are monospace. */
class InstalledFonts(
    val families: List<String> = GraphicsEnvironment.getLocalGraphicsEnvironment()
        .availableFontFamilyNames.toList(),
    private val monospaceCheck: (String) -> Boolean = ::awtIsMonospace,
) {
    val monospace: List<String> by lazy { families.filter(monospaceCheck) }
}

private fun awtIsMonospace(name: String): Boolean {
    val font = java.awt.Font(name, java.awt.Font.PLAIN, 12)
    val frc = FontRenderContext(null, true, true)
    val w = font.getStringBounds("iiii", frc).width
    return w > 0 && w == font.getStringBounds("WWWW", frc).width
}

/** The chosen font family and size, backed by [SettingsRepository]; the UI follows both live. */
class FontState(
    private val settingsRepo: SettingsRepository? = null,
    val installed: InstalledFonts = InstalledFonts(),
    private val defaults: List<String> = platformDefaultFamilies(),
    private val loader: (String) -> FontFamily? = ::loadFamily,
) {
    private val _familyName = MutableStateFlow(settingsRepo?.fontFamily() ?: "")

    /** The stored family name; empty means the default. */
    val familyName: StateFlow<String> = _familyName.asStateFlow()

    private val _size = MutableStateFlow(settingsRepo?.fontSize() ?: FontSize.DEFAULT)
    val size: StateFlow<Int> = _size.asStateFlow()

    private val _family = MutableStateFlow(resolve(_familyName.value))

    /** The resolved family applied app-wide. */
    val family: StateFlow<FontFamily> = _family.asStateFlow()

    fun setFamily(name: String) {
        settingsRepo?.setFontFamily(name)
        _familyName.value = name
        _family.value = resolve(name)
    }

    fun setSize(n: Int) {
        val v = FontSize.clamp(n)
        settingsRepo?.setFontSize(v)
        _size.value = v
    }

    fun bigger() = setSize(FontSize.bigger(_size.value))

    fun smaller() = setSize(FontSize.smaller(_size.value))

    fun reset() = setSize(FontSize.reset())

    private fun resolve(stored: String): FontFamily {
        val name = resolveFamilyName(stored, installed.families, defaults) ?: return FontFamily.Monospace
        return loader(name) ?: FontFamily.Monospace
    }
}
