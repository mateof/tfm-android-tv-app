package com.mateof.tfmtv.offline

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** A place downloads can go: the device's own storage, a memory card or a USB drive. */
data class StorageFolder(
    val path: String,
    val label: String,
    val removable: Boolean,
    val freeBytes: Long,
    val totalBytes: Long
)

/**
 * The folders of this app on every storage the device has mounted. They need
 * no permission, other apps do not see them, and Android deletes them with the
 * app.
 */
@Singleton
class OfflineStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun folders(): List<StorageFolder> {
        val manager = context.getSystemService(StorageManager::class.java)
        return context.getExternalFilesDirs(Environment.DIRECTORY_MOVIES)
            .filterNotNull()
            .filter { runCatching { Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }.getOrDefault(false) }
            .mapIndexed { index, dir ->
                dir.mkdirs()
                val removable = runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(index > 0)
                val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    runCatching { manager?.getStorageVolume(dir)?.getDescription(context) }.getOrNull()
                } else null
                StorageFolder(
                    path = dir.absolutePath,
                    label = description?.takeIf { it.isNotBlank() }
                        ?: if (removable) "Almacenamiento externo ${index}" else "Este aparato",
                    removable = removable,
                    freeBytes = dir.usableSpace,
                    totalBytes = dir.totalSpace
                )
            }
            .ifEmpty {
                // Nothing mounted as external storage: the private folder of the app.
                val dir = File(context.filesDir, "movies").apply { mkdirs() }
                listOf(StorageFolder(dir.absolutePath, "Este aparato", false, dir.usableSpace, dir.totalSpace))
            }
    }

    /** The folder chosen, or the first one when it is not mounted now (or none was chosen). */
    fun folder(chosen: String?): StorageFolder {
        val all = folders()
        return all.firstOrNull { it.path == chosen } ?: all.first()
    }
}
