package com.example.icecore

import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Manages Java 8, 17, 21, and 25 runtimes in app-scoped storage (`filesDir/ice_runtimes/`),
 * maps Minecraft version requirements to exact Java major versions, and validates runtime integrity.
 */
class JavaRuntimeManager(private val context: Context) {

    private val runtimesRoot: File
        get() = File(context.filesDir, "ice_runtimes").apply { mkdirs() }

    fun requiredJavaMajorForMinecraft(mcVersion: String): Int {
        val parts = mcVersion.split(".")
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return 21
        val patch = parts.getOrNull(2)?.substringBefore("-")?.toIntOrNull() ?: 0
        return when {
            minor <= 16 -> 8
            minor in 17..19 -> 17
            minor == 20 && patch < 5 -> 17
            else -> 21
        }
    }

    fun inspectRuntimes(): List<JavaRuntimeInfo> {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val supportedMajors = listOf(
            8 to "OpenJDK 8 (Legacy 1.7.10 – 1.16.5)",
            17 to "OpenJDK 17 (MC 1.17 – 1.20.4)",
            21 to "OpenJDK 21 LTS (MC 1.20.5 – 1.21+)",
            25 to "OpenJDK 25 (Future Snapshots)"
        )
        return supportedMajors.map { (major, label) ->
            val dir = File(runtimesRoot, "jre-$major-$abi")
            val javaBin = File(dir, "bin/java")
            val releaseFile = File(dir, "release")
            val libJvm = dir.walkTopDown().firstOrNull { it.isFile && it.name == "libjvm.so" }
            val installed = dir.exists() && (javaBin.exists() || libJvm != null)
            val verified = installed && releaseFile.exists() && (libJvm?.length() ?: javaBin.length()) > 0L
            JavaRuntimeInfo(
                majorVersion = major,
                label = label,
                abi = abi,
                directoryPath = dir.absolutePath,
                installed = installed,
                integrityVerified = verified,
                sourceNote = if (verified) {
                    "Verified local runtime (${dir.name})"
                } else if (installed) {
                    "Incomplete runtime directory — missing release/libjvm.so"
                } else {
                    "Not installed — import OpenJDK $major ($abi) ZIP via SAF"
                }
            )
        }
    }

    fun importRuntimeZip(majorVersion: Int, uri: Uri): Result<JavaRuntimeInfo> {
        return try {
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
            val targetDir = File(runtimesRoot, "jre-$majorVersion-$abi")
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(targetDir, entry.name).canonicalFile
                        require(outFile.path.startsWith(targetDir.canonicalPath)) {
                            "Blocked unsafe ZIP path traversal: ${entry.name}"
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { out -> zis.copyTo(out) }
                            if (entry.name.endsWith("/java") || entry.name.endsWith("/keytool")) {
                                outFile.setExecutable(true, true)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return Result.failure(IllegalStateException("Could not open selected archive."))

            val inspected = inspectRuntimes().first { it.majorVersion == majorVersion }
            Result.success(inspected)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun removeRuntime(majorVersion: Int): Boolean {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val targetDir = File(runtimesRoot, "jre-$majorVersion-$abi")
        return if (targetDir.exists()) targetDir.deleteRecursively() else false
    }

    fun resolveJavaBinary(majorVersion: Int): File? {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val dir = File(runtimesRoot, "jre-$majorVersion-$abi")
        val bin = File(dir, "bin/java")
        return bin.takeIf { it.exists() && it.canExecute() }
    }
}
