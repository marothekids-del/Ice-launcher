package com.example.features.files

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class InstanceFileEntry(
    val name: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

/**
 * Native scoped-storage-compliant Minecraft file manager operating strictly within
 * app-owned instance directories (`mods/`, `config/`, `resourcepacks/`, `shaderpacks/`,
 * `saves/`, `screenshots/`, `logs/`, `versions/`, plus shared `libraries/` and `assets/`).
 */
class InstanceFileManager(private val context: Context) {

    fun listEntries(directory: File, searchQuery: String = ""): List<InstanceFileEntry> {
        if (!directory.exists() || !directory.isDirectory) return emptyList()
        val query = searchQuery.trim().lowercase()
        return directory.listFiles()
            ?.filter { query.isEmpty() || it.name.lowercase().contains(query) }
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map { f ->
                InstanceFileEntry(
                    name = f.name,
                    absolutePath = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isFile) f.length() else 0L,
                    lastModifiedMs = f.lastModified()
                )
            } ?: emptyList()
    }

    fun createFolder(parentDir: File, folderName: String): Result<File> {
        val clean = folderName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Folder name required."))
        val target = File(parentDir, clean)
        return if (target.exists()) {
            Result.failure(IllegalStateException("Folder already exists."))
        } else if (target.mkdirs()) {
            Result.success(target)
        } else {
            Result.failure(IllegalStateException("Could not create folder."))
        }
    }

    fun renameEntry(file: File, newName: String): Result<File> {
        val clean = newName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Name cannot be empty."))
        val dest = File(file.parentFile, clean)
        if (dest.exists()) return Result.failure(IllegalStateException("Target name already exists."))
        return if (file.renameTo(dest)) Result.success(dest) else Result.failure(IllegalStateException("Rename failed."))
    }

    fun copyEntry(source: File, targetDir: File): Result<File> {
        return try {
            val dest = File(targetDir, source.name)
            source.copyRecursively(dest, overwrite = true)
            Result.success(dest)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun moveEntry(source: File, targetDir: File): Result<File> {
        val dest = File(targetDir, source.name)
        return if (source.renameTo(dest)) {
            Result.success(dest)
        } else {
            copyEntry(source, targetDir).onSuccess { source.deleteRecursively() }
        }
    }

    fun deleteEntry(file: File): Result<Unit> {
        return if (!file.exists() || file.deleteRecursively()) Result.success(Unit)
        else Result.failure(IllegalStateException("Failed to delete ${file.name}"))
    }

    suspend fun extractZip(zipFile: File, destDir: File): Result<Int> = withContext(Dispatchers.IO) {
        try {
            var count = 0
            destDir.mkdirs()
            ZipInputStream(zipFile.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(destDir, entry.name).canonicalFile
                    require(outFile.path.startsWith(destDir.canonicalPath)) { "Blocked path traversal: ${entry.name}" }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { zis.copyTo(it) }
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressToZip(source: File, outZip: File): Result<File> = withContext(Dispatchers.IO) {
        try {
            ZipOutputStream(outZip.outputStream()).use { zos ->
                if (source.isFile) {
                    zos.putNextEntry(ZipEntry(source.name))
                    source.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                } else {
                    source.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = f.relativeTo(source).path.replace("\\", "/")
                        zos.putNextEntry(ZipEntry(rel))
                        f.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            Result.success(outZip)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromUri(uri: Uri, destDir: File, fallbackName: String): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                destDir.mkdirs()
                val name = resolveDisplayName(uri) ?: fallbackName
                val dest = File(destDir, name)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not read selected file.")
                Result.success(dest)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportToUri(sourceFile: File, destUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { output ->
                    sourceFile.inputStream().use { input -> input.copyTo(output) }
                } ?: error("Could not open export destination.")
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return uri.lastPathSegment?.substringAfterLast("/")
    }
}
