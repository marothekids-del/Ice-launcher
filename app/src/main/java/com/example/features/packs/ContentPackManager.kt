package com.example.features.packs

import android.content.Context
import android.net.Uri
import com.example.icecore.GraphicsBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class LocalModFile(
    val fileName: String,
    val modId: String,
    val displayName: String,
    val version: String,
    val enabled: Boolean,
    val sizeBytes: Long,
    val absolutePath: String,
    val isDuplicate: Boolean = false
)

data class LocalPackFile(
    val fileName: String,
    val displayName: String,
    val description: String,
    val packFormat: Int?,
    val enabled: Boolean,
    val priorityOrder: Int,
    val sizeBytes: Long,
    val absolutePath: String,
    val warning: String? = null
)

data class MrpackDownloadFile(
    val relativePath: String,
    val downloadUrl: String,
    val sha1: String?,
    val fileSize: Long
)

data class MrpackSummary(
    val name: String,
    val versionId: String,
    val minecraftVersion: String,
    val modLoader: String,
    val loaderVersion: String,
    val fileCount: Int,
    val totalDownloadBytes: Long,
    val downloadFiles: List<MrpackDownloadFile> = emptyList()
)

enum class ShaderQualityPreset(val displayName: String, val description: String) {
    LOW_END("Low-End Mobile", "Disabled shadows/volumetric fog, reduced shadow distance for max FPS"),
    BALANCED("Balanced", "Moderate shadow map (1024px) and bloom tuned for MobileGlues"),
    HIGH_QUALITY("High Quality", "Full reflections, 2048px shadows & PBR (high-end Adreno/Vulkan recommended)")
}

/**
 * Real manager for instance mods, `.mrpack` modpacks, resource packs, and shader packs.
 */
class ContentPackManager(private val context: Context) {

    fun listInstalledMods(instanceDir: File): List<LocalModFile> {
        val modsDir = File(instanceDir, "mods").apply { mkdirs() }
        val files = modsDir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true))
        } ?: emptyList()

        val rawList = files.map { f ->
            val enabled = f.name.endsWith(".jar", true)
            val meta = inspectFabricModMetadata(f)
            val fallbackName = f.name.removeSuffix(".disabled").removeSuffix(".jar")
            LocalModFile(
                fileName = f.name,
                modId = meta?.first ?: fallbackName.lowercase(),
                displayName = meta?.second ?: fallbackName,
                version = meta?.third ?: "unknown",
                enabled = enabled,
                sizeBytes = f.length(),
                absolutePath = f.absolutePath
            )
        }

        val idCounts = rawList.groupingBy { it.modId }.eachCount()
        return rawList.map { mod ->
            mod.copy(isDuplicate = (idCounts[mod.modId] ?: 0) > 1)
        }.sortedBy { it.displayName.lowercase() }
    }

    fun toggleModEnabled(modFile: LocalModFile): Result<Unit> {
        val file = File(modFile.absolutePath)
        if (!file.exists()) return Result.failure(IllegalStateException("Mod file missing."))
        val target = if (modFile.enabled) {
            File(file.parentFile, "${file.name}.disabled")
        } else {
            File(file.parentFile, file.name.removeSuffix(".disabled"))
        }
        return if (file.renameTo(target)) Result.success(Unit)
        else Result.failure(IllegalStateException("Could not toggle mod state."))
    }

    fun deleteFile(path: String): Boolean = File(path).delete()

    fun listResourcePacks(instanceDir: File): List<LocalPackFile> {
        val rpDir = File(instanceDir, "resourcepacks").apply { mkdirs() }
        val files = rpDir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".zip", true) || it.name.endsWith(".zip.disabled", true))
        } ?: emptyList()

        return files.mapIndexed { index, f ->
            val enabled = f.name.endsWith(".zip", true)
            val mcmeta = inspectPackMcmeta(f)
            LocalPackFile(
                fileName = f.name,
                displayName = f.name.removeSuffix(".disabled").removeSuffix(".zip"),
                description = mcmeta?.first ?: "Resource pack archive",
                packFormat = mcmeta?.second,
                enabled = enabled,
                priorityOrder = index + 1,
                sizeBytes = f.length(),
                absolutePath = f.absolutePath
            )
        }
    }

    fun listShaderPacks(instanceDir: File, activeBackend: GraphicsBackend): List<LocalPackFile> {
        val spDir = File(instanceDir, "shaderpacks").apply { mkdirs() }
        val files = spDir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".zip", true) || it.name.endsWith(".zip.disabled", true))
        } ?: emptyList()

        val backendWarning = when (activeBackend) {
            GraphicsBackend.GL4ES -> "GL4ES does not support modern Iris/OptiFine GLSL shaders. Switch to MobileGlues or Zink+Turnip."
            GraphicsBackend.VIRGL -> "VirGL shader compatibility is experimental and may crash."
            else -> null
        }

        return files.mapIndexed { index, f ->
            val enabled = f.name.endsWith(".zip", true)
            LocalPackFile(
                fileName = f.name,
                displayName = f.name.removeSuffix(".disabled").removeSuffix(".zip"),
                description = "Iris / Oculus / OptiFine compatible shader archive",
                packFormat = null,
                enabled = enabled,
                priorityOrder = index + 1,
                sizeBytes = f.length(),
                absolutePath = f.absolutePath,
                warning = backendWarning
            )
        }
    }

    fun togglePackEnabled(pack: LocalPackFile): Result<Unit> {
        val file = File(pack.absolutePath)
        if (!file.exists()) return Result.failure(IllegalStateException("Pack file missing."))
        val target = if (pack.enabled) {
            File(file.parentFile, "${file.name}.disabled")
        } else {
            File(file.parentFile, file.name.removeSuffix(".disabled"))
        }
        return if (file.renameTo(target)) Result.success(Unit)
        else Result.failure(IllegalStateException("Could not toggle pack state."))
    }

    fun applyShaderQualityPreset(instanceDir: File, preset: ShaderQualityPreset): Result<File> {
        return try {
            val configDir = File(instanceDir, "config").apply { mkdirs() }
            val irisProps = File(configDir, "iris.properties")
            val content = when (preset) {
                ShaderQualityPreset.LOW_END ->
                    "enableShaders=true\nshadowDistance=64\nmaxShadowRenderDistance=4\n"
                ShaderQualityPreset.BALANCED ->
                    "enableShaders=true\nshadowDistance=128\nmaxShadowRenderDistance=8\n"
                ShaderQualityPreset.HIGH_QUALITY ->
                    "enableShaders=true\nshadowDistance=256\nmaxShadowRenderDistance=12\n"
            }
            irisProps.writeText(content)
            Result.success(irisProps)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectAndExtractMrpack(uri: Uri, targetInstanceDir: File): Result<MrpackSummary> =
        withContext(Dispatchers.IO) {
            try {
                var indexJsonText: String? = null
                targetInstanceDir.mkdirs()
                val overridesDir = targetInstanceDir

                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (entry.name == "modrinth.index.json") {
                                indexJsonText = zis.bufferedReader().readText()
                            } else if (entry.name.startsWith("overrides/") && !entry.isDirectory) {
                                val rel = entry.name.removePrefix("overrides/")
                                val out = File(overridesDir, rel).canonicalFile
                                require(out.path.startsWith(overridesDir.canonicalPath)) { "Unsafe path in mrpack" }
                                out.parentFile?.mkdirs()
                                out.outputStream().use { zis.copyTo(it) }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: error("Could not open .mrpack file.")

                val rawIndex = indexJsonText ?: error("Missing modrinth.index.json inside .mrpack archive.")
                val root = JSONObject(rawIndex)
                val deps = root.optJSONObject("dependencies") ?: JSONObject()
                val mcVer = deps.optString("minecraft", "1.21.4")
                val (loader, loaderVer) = when {
                    deps.has("fabric-loader") -> "FABRIC" to deps.getString("fabric-loader")
                    deps.has("quilt-loader") -> "QUILT" to deps.getString("quilt-loader")
                    deps.has("neoforge") -> "NEOFORGE" to deps.getString("neoforge")
                    deps.has("forge") -> "FORGE" to deps.getString("forge")
                    else -> "VANILLA" to ""
                }
                val filesArr = root.optJSONArray("files")
                var totalBytes = 0L
                val count = filesArr?.length() ?: 0
                val parsedFiles = mutableListOf<MrpackDownloadFile>()
                if (filesArr != null) {
                    for (i in 0 until filesArr.length()) {
                        val fObj = filesArr.getJSONObject(i)
                        val envObj = fObj.optJSONObject("env")
                        val clientEnv = envObj?.optString("client", "required") ?: "required"
                        if (clientEnv.equals("unsupported", ignoreCase = true)) continue

                        val relPath = fObj.optString("path", "").trimStart('/')
                        val downloads = fObj.optJSONArray("downloads")
                        val url = if (downloads != null && downloads.length() > 0) downloads.optString(0, "") else ""
                        val sha1 = fObj.optJSONObject("hashes")?.optString("sha1", "")?.ifBlank { null }
                        val fSize = fObj.optLong("fileSize", 0L)
                        totalBytes += fSize
                        if (relPath.isNotBlank() && url.isNotBlank()) {
                            parsedFiles.add(
                                MrpackDownloadFile(
                                    relativePath = relPath,
                                    downloadUrl = url,
                                    sha1 = sha1,
                                    fileSize = fSize
                                )
                            )
                        }
                    }
                }

                Result.success(
                    MrpackSummary(
                        name = root.optString("name", "Imported Modpack"),
                        versionId = root.optString("versionId", "1.0.0"),
                        minecraftVersion = mcVer,
                        modLoader = loader,
                        loaderVersion = loaderVer,
                        fileCount = count,
                        totalDownloadBytes = totalBytes,
                        downloadFiles = parsedFiles
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun inspectFabricModMetadata(jarFile: File): Triple<String, String, String>? {
        return try {
            ZipFile(jarFile).use { zip ->
                val fabricEntry = zip.getEntry("fabric.mod.json")
                if (fabricEntry != null) {
                    val json = JSONObject(zip.getInputStream(fabricEntry).bufferedReader().readText())
                    val id = json.optString("id", jarFile.nameWithoutExtension)
                    val name = json.optString("name", id)
                    val ver = json.optString("version", "1.0")
                    return Triple(id, name, ver)
                }

                val quiltEntry = zip.getEntry("quilt.mod.json")
                if (quiltEntry != null) {
                    val qRoot = JSONObject(zip.getInputStream(quiltEntry).bufferedReader().readText())
                    val ql = qRoot.optJSONObject("quilt_loader")
                    val id = ql?.optString("id", jarFile.nameWithoutExtension) ?: jarFile.nameWithoutExtension
                    val meta = ql?.optJSONObject("metadata")
                    val name = meta?.optString("name", id) ?: id
                    val ver = ql?.optString("version", "1.0") ?: "1.0"
                    return Triple(id, name, ver)
                }

                val tomlEntry = zip.getEntry("META-INF/neoforge.mods.toml") ?: zip.getEntry("META-INF/mods.toml")
                if (tomlEntry != null) {
                    val text = zip.getInputStream(tomlEntry).bufferedReader().readText()
                    val modId = Regex("""modId\s*=\s*"([^"]+)"""").find(text)?.groupValues?.getOrNull(1)
                        ?: jarFile.nameWithoutExtension
                    val displayName = Regex("""displayName\s*=\s*"([^"]+)"""").find(text)?.groupValues?.getOrNull(1)
                        ?: modId
                    val ver = Regex("""version\s*=\s*"([^"]+)"""").find(text)?.groupValues?.getOrNull(1)
                        ?.takeIf { !it.startsWith("\${") } ?: "1.0"
                    return Triple(modId, displayName, ver)
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun inspectPackMcmeta(zipFile: File): Pair<String, Int?>? {
        return try {
            ZipFile(zipFile).use { zip ->
                val entry = zip.getEntry("pack.mcmeta") ?: return null
                val root = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
                val pack = root.optJSONObject("pack") ?: return null
                val desc = pack.optString("description", "").replace(Regex("§."), "")
                val format = if (pack.has("pack_format")) pack.getInt("pack_format") else null
                desc to format
            }
        } catch (_: Exception) {
            null
        }
    }
}
