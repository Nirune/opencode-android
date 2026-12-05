package ai.opencode.core.fonts

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import java.io.RandomAccessFile

/** Which text a chosen font draws. */
enum class FontRole { Ui, Code }

/** A font choice: [DEFAULT], [SYSTEM] (UI only) or an imported file's name. */
data class FontSelection(val ui: String = DEFAULT, val code: String = DEFAULT) {
    fun of(role: FontRole): String = if (role == FontRole.Ui) ui else code
    fun with(role: FontRole, name: String): FontSelection = if (role == FontRole.Ui) copy(ui = name) else copy(code = name)

    companion object {
        const val DEFAULT = ""
        const val SYSTEM = "system"
    }
}

/**
 * The imported fonts and the choice among them, read once before the first screen: the type styles
 * are built once per process, so a new choice shows after a restart.
 */
object CustomFonts {
    private const val PREFERENCES = "custom-fonts"
    private const val DIRECTORY = "fonts"

    /** What this process draws with. */
    var applied: FontSelection = FontSelection()
        private set

    private var directory: File? = null

    /** Call from `Application.onCreate`, before anything reads a font. */
    fun install(context: Context) {
        directory = File(context.filesDir, DIRECTORY)
        applied = saved(context)
    }

    fun directory(context: Context): File = File(context.filesDir, DIRECTORY)

    fun saved(context: Context): FontSelection {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        fun read(key: String): String {
            val name = preferences.getString(key, null) ?: return FontSelection.DEFAULT
            return if (name == FontSelection.SYSTEM || File(directory(context), name).isFile) name else FontSelection.DEFAULT
        }
        return FontSelection(ui = read("ui"), code = read("code"))
    }

    /** Written at once: a restart may follow. */
    fun save(context: Context, selection: FontSelection) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString("ui", selection.ui)
            .putString("code", selection.code)
            .commit()
    }

    val appliedUiFamily: FontFamily? get() = family(applied.ui)
    val appliedCodeFamily: FontFamily? get() = family(applied.code)

    /** The imported file the code font reads from, for surfaces that draw outside Compose. */
    val appliedCodeFile: File? get() = file(applied.code)

    /** Null for the app's own font, or one that no longer loads. */
    fun family(name: String): FontFamily? = when (name) {
        FontSelection.DEFAULT -> null
        FontSelection.SYSTEM -> FontFamily.Default
        else -> file(name)?.takeIf(::loads)?.let(::familyOf)
    }

    private fun file(name: String): File? {
        if (name == FontSelection.DEFAULT || name == FontSelection.SYSTEM) return null
        return directory?.let { File(it, name) }?.takeIf { it.isFile }
    }

    /** Whether Android reads [file] as a font. */
    fun loads(file: File): Boolean {
        val isFontFile = runCatching {
            RandomAccessFile(file, "r").use { it.readInt() in listOf(0x00010000, 0x4F54544F, 0x74727565) }
        }.getOrDefault(false)
        return isFontFile && runCatching { Typeface.Builder(file).build() != null }.getOrDefault(false)
    }

    /** A variable font serves every weight; a single face lets Android embolden it. */
    @OptIn(ExperimentalTextApi::class)
    private fun familyOf(file: File): FontFamily {
        if (!isVariable(file)) return FontFamily(Font(file, FontWeight.Normal))
        val weights = listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        return FontFamily(weights.map { Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })
    }

    private fun isVariable(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { font ->
            font.seek(4)
            val tables = font.readUnsignedShort()
            (0 until tables).any { index ->
                font.seek(12L + index * 16L)
                font.readInt() == 0x66766172 // "fvar"
            }
        }
    }.getOrDefault(false)
}
