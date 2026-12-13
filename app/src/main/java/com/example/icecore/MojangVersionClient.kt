package com.example.icecore

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class MinecraftVersionEntry(
    val id: String,
    val type: String,
    val url: String,
    val releaseTime: String,
    val sha1: String
)

data class DownloadProgress(
    val stage: String,
    val completedItems: Int,
    val totalItems: Int,
    val currentFile: String
) {
    val fraction: Float
        get() = if (totalItems <= 0) 0f else (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
}

/**
 * Fetches complete official Mojang Piston Meta v2 manifests (all releases, snapshots,
 * old_beta, old_alpha), filters OS rules for Android/Linux, and downloads version JSONs,
 * client JARs, libraries, and asset indexes concurrently with SHA-1 validation.
 */
class MojangVersionClient(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val instancesRoot: File
        get() = File(context.filesDir, "ice_instances").apply { mkdirs() }

    private val sharedAssetsDir: File
        get() = File(context.filesDir, "ice_shared/assets").apply { mkdirs() }

    private val sharedLibrariesDir: File
        get() = File(context.filesDir, "ice_shared/libraries").apply { mkdirs() }

    private val manifestCacheFile: File
        get() = File(context.cacheDir, "mojang_version_manifest_v2.json")

    fun getInstanceDir(instanceId: String): File {
        val safe = instanceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "default" }
        return File(instancesRoot, safe).apply {
            mkdirs()
            listOf("mods", "config", "resourcepacks", "shaderpacks", "saves", "screenshots", "logs", "versions")
                .forEach { File(this, it).mkdirs() }
        }
    }

    fun isVersionInstalledLocally(instanceId: String, mcVersion: String): Boolean {
        val dir = getInstanceDir(instanceId)
        val verDir = File(dir, "versions/$mcVersion")
        val jar = File(verDir, "$mcVersion.jar")
        val json = File(verDir, "$mcVersion.json")
        return jar.exists() && jar.length() > 1024L && json.exists() && json.length() > 128L
    }

    /**
     * Fetches the complete Mojang version manifest containing all releases, snapshots,
     * old_beta, and old_alpha entries. Falls back to disk cache if offline.
     */
    suspend fun fetchVersionManifest(
        includeSnapshots: Boolean = true,
        includeHistorical: Boolean = true
    ): Result<List<MinecraftVersionEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()

                val bodyString = try {
                    http.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) error("Mojang manifest HTTP ${resp.code}")
                        val text = resp.body?.string().orEmpty()
                        if (text.isNotBlank()) manifestCacheFile.writeText(text)
                        text
                    }
                } catch (networkErr: Exception) {
                    if (manifestCacheFile.exists()) {
                        manifestCacheFile.readText()
                    } else {
                        throw networkErr
                    }
                }

                val root = JSONObject(bodyString)
                val arr = root.getJSONArray("versions")
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val type = obj.optString("type", "release")
                        val include = when (type) {
                            "release" -> true
                            "snapshot" -> includeSnapshots
                            "old_beta", "old_alpha" -> includeHistorical
                            else -> includeSnapshots
                        }
                        if (include) {
                            add(
                                MinecraftVersionEntry(
                                    id = obj.getString("id"),
                                    type = type,
                                    url = obj.getString("url"),
                                    releaseTime = obj.optString("releaseTime", ""),
                                    sha1 = obj.optString("sha1", "")
                                )
                            )
                        }
                    }
                }
                Result.success(list)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun findVersionEntry(mcVersion: String): Result<MinecraftVersionEntry> =
        fetchVersionManifest(includeSnapshots = true, includeHistorical = true).mapCatching { all ->
            all.firstOrNull { it.id == mcVersion }
                ?: error("Version $mcVersion not found in Mojang manifest.")
        }

    private fun isLibraryAllowedOnAndroid(rules: JSONArray?): Boolean {
        if (rules == null || rules.length() == 0) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val action = rule.optString("action", "allow")
            val os = rule.optJSONObject("os")
            val matches = if (os == null) {
                true
            } else {
                val osName = os.optString("name", "")
                osName.equals("linux", ignoreCase = true)
            }
            if (matches) {
                allowed = action == "allow"
            }
        }
        return allowed
    }

    suspend fun installOrRepairVersion(
        instanceId: String,
        entry: MinecraftVersionEntry,
        onProgress: (DownloadProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val instanceDir = getInstanceDir(instanceId)
            val versionDir = File(instanceDir, "versions/${entry.id}").apply { mkdirs() }
            val jsonFile = File(versionDir, "${entry.id}.json")
            val jarFile = File(versionDir, "${entry.id}.jar")

            onProgress(DownloadProgress("Fetching metadata", 0, 4, "${entry.id}.json"))
            downloadWithSha1AndResume(entry.url, jsonFile, entry.sha1.ifBlank { null })

            val versionJson = JSONObject(jsonFile.readText())
            val downloads = versionJson.getJSONObject("downloads")
            val clientObj = downloads.getJSONObject("client")
            val clientUrl = clientObj.getString("url")
            val clientSha1 = clientObj.optString("sha1", "")

            val libraries = versionJson.optJSONArray("libraries")
            val libDownloads = mutableListOf<Triple<String, File, String?>>()
            if (libraries != null) {
                for (i in 0 until libraries.length()) {
                    val lib = libraries.getJSONObject(i)
                    if (!isLibraryAllowedOnAndroid(lib.optJSONArray("rules"))) continue
                    val artifact = lib.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
                    val path = artifact.optString("path", "")
                    val url = artifact.optString("url", "")
                    val sha1 = artifact.optString("sha1", "").ifBlank { null }
                    if (path.isNotBlank() && url.isNotBlank()) {
                        libDownloads.add(Triple(url, File(sharedLibrariesDir, path), sha1))
                    }
                }
            }

            val assetIndexObj = versionJson.optJSONObject("assetIndex")
            val totalSteps = 2 + libDownloads.size + (if (assetIndexObj != null) 1 else 0)
            val completed = AtomicInteger(1)

            onProgress(DownloadProgress("Downloading client JAR", completed.get(), totalSteps, jarFile.name))
            downloadWithSha1AndResume(clientUrl, jarFile, clientSha1.ifBlank { null })
            completed.incrementAndGet()

            if (assetIndexObj != null) {
                val assetId = assetIndexObj.getString("id")
                val assetUrl = assetIndexObj.getString("url")
                val assetSha1 = assetIndexObj.optString("sha1", "").ifBlank { null }
                val indexDir = File(sharedAssetsDir, "indexes").apply { mkdirs() }
                onProgress(DownloadProgress("Downloading asset index", completed.get(), totalSteps, "$assetId.json"))
                downloadWithSha1AndResume(assetUrl, File(indexDir, "$assetId.json"), assetSha1)
                completed.incrementAndGet()
            }

            // Concurrent library download pool (6 simultaneous transfers)
            val pool = Semaphore(6)
            coroutineScope {
                libDownloads.map { (url, target, sha1) ->
                    async(Dispatchers.IO) {
                        pool.withPermit {
                            downloadWithSha1AndResume(url, target, sha1)
                            val doneCount = completed.incrementAndGet()
                            onProgress(DownloadProgress("Libraries", doneCount, totalSteps, target.name))
                        }
                    }
                }.awaitAll()
            }

            onProgress(DownloadProgress("Ready", totalSteps, totalSteps, entry.id))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun downloadWithSha1AndResume(url: String, target: File, expectedSha1: String?) {
        if (target.exists() && target.length() > 0L) {
            if (expectedSha1 == null || verifySha1(target, expectedSha1)) {
                return
            }
        }
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.${Thread.currentThread().id}.part")
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        var attempts = 0
        while (attempts < 2) {
            attempts++
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "ICELauncher/1.0 (Android)")
            if (existingBytes > 0L && attempts == 1) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            val resultCode = http.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 416 && attempts == 1) {
                    partFile.delete()
                    existingBytes = 0L
                    return@use 416
                }
                if (!resp.isSuccessful && resp.code != 206) {
                    error("Download failed (${resp.code}) for ${target.name}")
                }
                val append = resp.code == 206 && existingBytes > 0L
                val body = resp.body ?: error("Empty response body for ${target.name}")
                body.byteStream().use { input ->
                    java.io.FileOutputStream(partFile, append).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
                resp.code
            }
            if (resultCode != 416) break
        }

        if (expectedSha1 != null && !verifySha1(partFile, expectedSha1)) {
            partFile.delete()
            error("SHA-1 checksum mismatch for ${target.name}")
        }
        if (target.exists()) target.delete()
        if (!partFile.renameTo(target)) {
            partFile.copyTo(target, overwrite = true)
            partFile.delete()
        }
    }

    fun verifySha1(file: File, expectedHex: String): Boolean {
        if (!file.exists()) return false
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex, ignoreCase = true)
    }

    fun deleteInstanceFiles(instanceId: String): Boolean {
        val safe = instanceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { return false }
        val dir = File(instancesRoot, safe)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    fun duplicateInstanceFiles(sourceId: String, targetId: String): Boolean {
        val src = getInstanceDir(sourceId)
        val dst = getInstanceDir(targetId)
        return try {
            src.copyRecursively(dst, overwrite = true)
            true
        } catch (_: Exception) {
            false
        }
    }
}
