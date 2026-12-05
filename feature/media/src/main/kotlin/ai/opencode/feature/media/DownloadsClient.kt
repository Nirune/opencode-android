package ai.opencode.feature.media

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.files.AttachmentFileType
import ai.opencode.core.strings.localized
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies a file into the phone's Downloads folder; a MediaStore insert needs no permission. */
internal class DownloadsClient(val save: suspend (file: File, name: String, mime: String) -> Unit) {
    companion object Key : DependencyKey<DownloadsClient> {
        override val liveValue = DownloadsClient { file, name, mime -> saveToDownloads(dependency(AppContext), file, name, mime) }
        override val testValue = DownloadsClient { _, _, _ -> }

        private suspend fun saveToDownloads(context: Context, file: File, name: String, mime: String) {
            withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, AttachmentFileType.sanitizedName(name))
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = checkNotNull(resolver.insert(collection, values)) { "no download entry" }
                try {
                    checkNotNull(resolver.openOutputStream(uri)) { "no output stream" }.use { output ->
                        file.inputStream().use { it.copyTo(output) }
                    }
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                } catch (error: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw error
                }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(context, localized(R.string.media_file_saved_to_downloads), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
