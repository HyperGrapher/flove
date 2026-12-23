package com.hypergrapher.flove.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.hypergrapher.flove.core.data.SignOutHook
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * The exported file on this phone: in the cache, one at a time, gone when the account signs out. Only the app it is
 * shared with can read it, through the FileProvider.
 */
class ExportFiles
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : SignOutHook {
        private val folder get() = File(context.cacheDir, "exports")

        suspend fun write(
            name: String,
            content: ByteArray,
        ): File =
            withContext(Dispatchers.IO) {
                folder.deleteRecursively()
                folder.mkdirs()
                File(folder, name).apply { writeBytes(content) }
            }

        /** Copies the file to the place that was picked; false when it can't be written. */
        suspend fun copyTo(
            file: File,
            target: Uri,
        ): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    val out = context.contentResolver.openOutputStream(target, "wt")
                    out?.use { sink -> file.inputStream().use { it.copyTo(sink) } } != null
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }

        override suspend fun onUserGone() {
            withContext(Dispatchers.IO) { folder.deleteRecursively() }
        }

        companion object {
            const val TYPE = "application/json"

            fun shareIntent(
                context: Context,
                file: File,
            ): Intent {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
                val send =
                    Intent(Intent.ACTION_SEND)
                        .setType(TYPE)
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                // the chooser reads the file's name from the clip, and passes the permission on with it
                send.clipData = android.content.ClipData.newRawUri(file.name, uri)
                return Intent.createChooser(send, null)
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ExportFilesModule {
    @Binds
    @IntoSet
    abstract fun signOut(impl: ExportFiles): SignOutHook
}
