package ai.opencode.core.fonts

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class FontCatalog(
    /** Imported file names. */
    val fonts: List<String> = emptyList(),
    val selected: FontSelection = FontSelection(),
    val importFailed: Boolean = false,
) {
    val needsRestart: Boolean get() = selected != CustomFonts.applied
}

class FontLibraryClient(
    val catalog: StateFlow<FontCatalog> = MutableStateFlow(FontCatalog()),
    val refresh: suspend () -> Unit = {},
    /** Copies the picked font into the app; anything Android can't read as a font is refused. */
    val import: suspend (uri: String) -> Unit = {},
    val select: suspend (FontRole, String) -> Unit = { _, _ -> },
    val remove: suspend (String) -> Unit = {},
    val reset: suspend () -> Unit = {},
    /** Relaunches the app, which then draws with the selected fonts. */
    val restart: () -> Unit = {},
) {
    companion object Key : DependencyKey<FontLibraryClient> {
        private const val SIZE_LIMIT = 20L * 1024 * 1024

        override val liveValue: FontLibraryClient by lazy { live(dependency(AppContext)) }
        override val testValue: FontLibraryClient get() = FontLibraryClient()

        private fun live(context: Context): FontLibraryClient {
            val catalog = MutableStateFlow(FontCatalog(selected = CustomFonts.saved(context)))
            fun publish(importFailed: Boolean = false) {
                val fonts = CustomFonts.directory(context).listFiles().orEmpty()
                    .filter { it.isFile && !it.name.startsWith(".") }
                    .map { it.name }
                    .sortedBy { it.lowercase() }
                catalog.value = FontCatalog(fonts, CustomFonts.saved(context), importFailed)
            }
            suspend fun io(change: () -> Unit) = withContext(Dispatchers.IO) { change() }
            return FontLibraryClient(
                catalog = catalog,
                refresh = { io { publish() } },
                import = { uri -> io { publish(importFailed = !copy(context, Uri.parse(uri))) } },
                select = { role, name -> io { CustomFonts.save(context, CustomFonts.saved(context).with(role, name)); publish() } },
                remove = { name ->
                    io {
                        File(CustomFonts.directory(context), File(name).name).delete()
                        CustomFonts.save(context, CustomFonts.saved(context))
                        publish()
                    }
                },
                reset = { io { CustomFonts.save(context, FontSelection()); publish() } },
                restart = {
                    val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
                    if (launcher != null) {
                        context.startActivity(Intent.makeRestartActivityTask(launcher))
                        Runtime.getRuntime().exit(0)
                    }
                },
            )
        }

        private fun copy(context: Context, uri: Uri): Boolean {
            val directory = CustomFonts.directory(context).apply { mkdirs() }
            val staged = File(directory, ".incoming")
            return try {
                val name = displayName(context, uri)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    staged.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > SIZE_LIMIT) return false
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return false
                CustomFonts.loads(staged) && staged.renameTo(File(directory, name))
            } catch (_: Exception) {
                false
            } finally {
                staged.delete()
            }
        }

        private fun displayName(context: Context, uri: Uri): String {
            val shown = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            val name = File(shown ?: "font.ttf").name.trimStart('.').take(80)
            return if (name.isEmpty() || name == FontSelection.SYSTEM) "font.ttf" else name
        }
    }
}
