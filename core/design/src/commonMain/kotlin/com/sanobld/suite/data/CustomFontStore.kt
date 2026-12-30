package com.sanobld.suite.data

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.sanobld.suite.core.AppConstants
import com.sanobld.suite.core.fontFromBytes
import com.sanobld.suite.ui.theme.FontCatalog
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Font of the Material You design imported by the person. */
object CustomFontStore : ImportedFont(Prefs.customFontB64, Prefs.customFontName, "custom_font") {
    const val FAMILY = FontCatalog.CUSTOM_KEY

    override fun remove(settings: SettingsStore) {
        super.remove(settings)
        if (settings.get(Prefs.appFont) == FAMILY) settings.put(Prefs.appFont, FontCatalog.DEFAULT_KEY)
    }
}

/** Dot font of the Nothing design imported by the person, in place of the free one the app ships. */
object NothingFontStore : ImportedFont(Prefs.nothingFontB64, Prefs.nothingFontName, "nothing_font")

/** The file picked for the titles of the Nothing design. */
object NothingSerifStore : ImportedFont(Prefs.nothingSerifB64, Prefs.nothingSerifName, "nothing_serif")

/** A font file (.ttf or .otf) the person picked. It is saved as base64 in the settings, so it stays with them. */
@OptIn(ExperimentalEncodingApi::class)
open class ImportedFont(
    private val dataPref: StringPref,
    private val namePref: StringPref,
    private val identity: String,
) {
    private val _name = MutableStateFlow("")

    /** Display name of the imported font, empty when there is none. */
    val name: StateFlow<String> = _name

    private val _family = MutableStateFlow<FontFamily?>(null)
    val family: StateFlow<FontFamily?> = _family

    /** Registers the saved font. Call at startup and after a restore. */
    fun load(settings: SettingsStore) {
        val b64 = settings.get(dataPref)
        if (b64.isEmpty()) {
            clear()
            return
        }
        try {
            val bytes = Base64.Mime.decode(b64)
            if (!looksLikeFont(bytes)) {
                clear()
                return
            }
            val font = fontFromBytes(identity, bytes, FontWeight.Normal, FontStyle.Normal)
            _family.value = FontFamily(font)
            _name.value = settings.get(namePref).ifEmpty { "Font" }
        } catch (_: Exception) {
            clear()
        }
    }

    /**
     * Saves the font the person picked. [bytes] is the file content, [fileName] its name.
     * Returns null on success, else "size", "invalid" or "cancel".
     */
    fun import(settings: SettingsStore, bytes: ByteArray?, fileName: String?): String? {
        if (bytes == null) return "cancel"
        if (bytes.size > AppConstants.CUSTOM_FONT_MAX_BYTES) return "size"
        if (!looksLikeFont(bytes)) return "invalid"
        val name = (fileName ?: "Font").replace(Regex("\\.(ttf|otf)$", RegexOption.IGNORE_CASE), "")
        settings.putAll {
            dataPref.write(it, Base64.Default.encode(bytes))
            namePref.write(it, name)
        }
        load(settings)
        return if (_name.value.isEmpty()) "invalid" else null
    }

    open fun remove(settings: SettingsStore) {
        settings.remove(dataPref)
        settings.remove(namePref)
        clear()
    }

    private fun clear() {
        _family.value = null
        _name.value = ""
    }

    /** TrueType, OpenType and font collections start with a known tag. */
    private fun looksLikeFont(b: ByteArray): Boolean {
        if (b.size < 12) return false
        val tag = b.copyOfRange(0, 4).decodeToString()
        return tag == "OTTO" || tag == "true" || tag == "ttcf" ||
            (b[0] == 0.toByte() && b[1] == 1.toByte() && b[2] == 0.toByte() && b[3] == 0.toByte())
    }
}
