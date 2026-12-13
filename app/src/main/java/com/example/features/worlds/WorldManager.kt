package com.example.features.worlds

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class LocalWorldInfo(
    val folderName: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val hasLevelDat: Boolean,
    val lockedByActiveProcess: Boolean
)

data class WorldBackupInfo(
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMs: Long
)

/**
 * Manages instance `saves/` worlds, ZIP import/export via SAF, and local backups.
 * Enforces active-lock checks so worlds are never modified while in use.
 */
class WorldManager(private val context: Context) {

    private val backupsRoot: File
        get() = File(context.filesDir, "ice_world_backups").apply { mkdirs() }

    fun listWorlds(instanceDir: File, isInstanceRunning: Boolean): List<LocalWorldInfo> {
        val savesDir = File(instanceDir, "saves").apply { mkdirs() }
        return savesDir.listFiles()?.filter { it.isDirectory }?.map { dir ->
            val levelDat = File(dir, "level.dat")
            val lockFile = File(dir, "session.lock")
            val size = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            LocalWorldInfo(
                folderName = dir.name,
                displayName = dir.name,
                sizeBytes = size,
                lastModifiedMs = levelDat.takeIf { it.exists() }?.lastModified() ?: dir.lastModified(),
                hasLevelDat = levelDat.exists(),
                lockedByActiveProcess = isInstanceRunning || (lockFile.exists() && isInstanceRunning)
            )
        }?.sortedByDescending { it.lastModifiedMs } ?: emptyList()
    }

    fun listBackups(): List<WorldBackupInfo> {
        return backupsRoot.listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }?.map { f ->
            WorldBackupInfo(f.name, f.length(), f.lastModified())
        }?.sortedByDescending { it.createdAtMs } ?: emptyList()
    }

    suspend fun backupWorld(instanceDir: File, worldFolder: String, isInstanceRunning: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                if (isInstanceRunning) error("Cannot backup world while Minecraft instance is running.")
                val src = File(File(instanceDir, "saves"), worldFolder)
                if (!src.exists() || !src.isDirectory) error("World folder not found.")
                val outZip = File(backupsRoot, "${worldFolder}_${System.currentTimeMillis()}.zip")
                zipDirectory(src, outZip)
                Result.success(outZip)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun restoreBackup(backupFileName: String, instanceDir: File, isInstanceRunning: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (isInstanceRunning) error("Cannot restore backup while Minecraft instance is running.")
                val zipFile = File(backupsRoot, backupFileName)
                if (!zipFile.exists()) error("Backup archive not found.")
                val baseName = backupFileName.substringBeforeLast("_").ifBlank { "RestoredWorld" }
                val targetDir = uniqueWorldDir(File(instanceDir, "saves"), baseName)
                zipFile.inputStream().use { unzipStreamToDir(it, targetDir) }
                Result.success(targetDir.name)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun importWorldZip(uri: Uri, instanceDir: File, isInstanceRunning: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (isInstanceRunning) error("Stop active Minecraft session before importing worlds.")
                val savesDir = File(instanceDir, "saves").apply { mkdirs() }
                val targetDir = uniqueWorldDir(savesDir, "ImportedWorld")
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    unzipStreamToDir(stream, targetDir)
                } ?: error("Unable to read selected world ZIP.")
                Result.success(targetDir.name)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportWorldZip(instanceDir: File, worldFolder: String, destUri: Uri, isInstanceRunning: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (isInstanceRunning) error("Stop active Minecraft session before exporting worlds.")
                val src = File(File(instanceDir, "saves"), worldFolder)
                if (!src.exists()) error("World directory missing.")
                val temp = File(context.cacheDir, "${worldFolder}_export.zip")
                zipDirectory(src, temp)
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    temp.inputStream().use { it.copyTo(out) }
                } ?: error("Failed to open export destination.")
                temp.delete()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun duplicateWorld(instanceDir: File, worldFolder: String, isInstanceRunning: Boolean): Result<String> {
        if (isInstanceRunning) return Result.failure(IllegalStateException("Stop game before duplicating worlds."))
        val saves = File(instanceDir, "saves")
        val src = File(saves, worldFolder)
        if (!src.exists()) return Result.failure(IllegalStateException("World not found."))
        val dst = uniqueWorldDir(saves, "${worldFolder}_copy")
        return try {
            src.copyRecursively(dst, overwrite = false)
            Result.success(dst.name)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun renameWorld(instanceDir: File, oldName: String, newName: String, isInstanceRunning: Boolean): Result<Unit> {
        if (isInstanceRunning) return Result.failure(IllegalStateException("Stop game before renaming worlds."))
        val clean = newName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("World name cannot be empty."))
        val saves = File(instanceDir, "saves")
        val src = File(saves, oldName)
        val dst = File(saves, clean)
        if (dst.exists()) return Result.failure(IllegalStateException("A world named '$clean' already exists."))
        return if (src.renameTo(dst)) Result.success(Unit) else Result.failure(IllegalStateException("Rename failed."))
    }

    fun deleteWorld(instanceDir: File, worldFolder: String, isInstanceRunning: Boolean): Result<Unit> {
        if (isInstanceRunning) return Result.failure(IllegalStateException("Cannot delete world while Minecraft is running."))
        val target = File(File(instanceDir, "saves"), worldFolder)
        return if (!target.exists() || target.deleteRecursively()) Result.success(Unit)
        else Result.failure(IllegalStateException("Failed to delete world."))
    }

    private fun uniqueWorldDir(savesDir: File, base: String): File {
        var candidate = File(savesDir, base)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(savesDir, "${base}_$counter")
            counter++
        }
        candidate.mkdirs()
        return candidate
    }

    private fun zipDirectory(srcDir: File, destZip: File) {
        ZipOutputStream(destZip.outputStream()).use { zos ->
            srcDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val relPath = file.relativeTo(srcDir).path.replace("\\", "/")
                zos.putNextEntry(ZipEntry(relPath))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun unzipStreamToDir(stream: java.io.InputStream, targetDir: File) {
        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(targetDir, entry.name).canonicalFile
                require(outFile.path.startsWith(targetDir.canonicalPath)) { "Unsafe ZIP entry: ${entry.name}" }
                if (entry.isDirectory) outFile.mkdirs()
                else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { zis.copyTo(it) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
