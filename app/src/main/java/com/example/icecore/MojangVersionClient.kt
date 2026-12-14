package com.example.icecore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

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
    val currentFile: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L
) {
    val fraction: Float
        get() = when {
            totalBytes > 0L -> (bytesDownloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            totalItems > 0 -> (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val percent: Int
        get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

data class AssetObjectEntry(
    val assetName: String,
    val hash: String,
    val size: Long,
    val relativePath: String,
    val url: String
)

data class ResolvedLibraryDownload(
    val coordinateName: String,
    val relativePath: String,
    val url: String,
    val sha1: String?,
    val size: Long,
    val isNativeJar: Boolean,
    val extractExcludes: List<String> = emptyList()
)

data class LaunchVersionMetadata(
    val profileId: String,
    val versionChain: List<String>,
    val mainClass: String,
    val clientJarFile: File,
    val nativesDir: File,
    val assetsRootDir: File,
    val assetIndexId: String,
    val assetIndexFile: File,
    val classpathJars: List<File>,
    val missingClasspathJars: List<File>,
    val expectedAssetObjects: Int,
    val missingAssetObjects: Int,
    val jvmArgTokens: List<String>,
    val gameArgTokens: List<String>,
    val loaderStatusNote: String? = null
)

/**
 * Complete Mojang Piston Meta v2 + Loader Profile Version Manager:
 * - Fetches Mojang Version Manifest v2 (with offline disk cache).
 * - Resolves `inheritsFrom` parent JSONs cleanly for Vanilla, Fabric, Quilt, Forge, NeoForge.
 * - Filters libraries by OS (`linux`) AND CPU architecture (`arm64` / `arm32` / etc.).
 * - Supports Maven coordinate downloads when `downloads.artifact` is omitted (Fabric/Quilt/Forge).
 * - Extracts native JAR `.so` files into `versions/<id>/natives/` honoring `extract.exclude`.
 * - Downloads Asset Index JSON AND all actual Asset Objects from `https://resources.minecraft.net/`.
 * - Verifies SHA-1 checksums, skips valid cached files, supports HTTP Range resume, retries with
 *   exponential backoff, tracks live byte speed, and cancels active HTTP calls cleanly.
 */
class MojangVersionClient(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val activeCalls = CopyOnWriteArrayList<Call>()

    private val instancesRoot: File
        get() = File(context.filesDir, "ice_instances").apply { mkdirs() }

    val sharedAssetsDir: File
        get() = File(context.filesDir, "ice_shared/assets").apply { mkdirs() }

    val sharedLibrariesDir: File
        get() = File(context.filesDir, "ice_shared/libraries").apply { mkdirs() }

    private val manifestCacheFile: File
        get() = File(context.cacheDir, "mojang_version_manifest_v2.json")

    fun cancelActiveDownloads() {
        activeCalls.forEach { runCatching { it.cancel() } }
        activeCalls.clear()
    }

    fun getInstanceDir(instanceId: String): File {
        val safe = instanceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "default" }
        return File(instancesRoot, safe).apply {
            mkdirs()
            listOf("mods", "config", "resourcepacks", "shaderpacks", "saves", "screenshots", "logs", "versions")
                .forEach { File(this, it).mkdirs() }
        }
    }

    fun activeProfileId(mcVersion: String, modLoader: ModLoader, loaderVersion: String): String {
        val cleanLoaderVer = loaderVersion.trim()
        return when (modLoader) {
            ModLoader.FABRIC -> if (cleanLoaderVer.isNotBlank()) "fabric-loader-$cleanLoaderVer-$mcVersion" else mcVersion
            ModLoader.QUILT -> if (cleanLoaderVer.isNotBlank()) "quilt-loader-$cleanLoaderVer-$mcVersion" else mcVersion
            ModLoader.FORGE -> if (cleanLoaderVer.isNotBlank()) "$mcVersion-forge-$cleanLoaderVer" else mcVersion
            ModLoader.NEOFORGE -> if (cleanLoaderVer.isNotBlank()) "neoforge-$cleanLoaderVer" else mcVersion
            ModLoader.VANILLA, ModLoader.OPTIFINE -> mcVersion
        }
    }

    fun isVersionInstalledLocally(
        instanceId: String,
        mcVersion: String,
        modLoader: ModLoader = ModLoader.VANILLA,
        loaderVersion: String = ""
    ): Boolean {
        val dir = getInstanceDir(instanceId)
        val mcVerDir = File(dir, "versions/$mcVersion")
        val jar = File(mcVerDir, "$mcVersion.jar")
        val json = File(mcVerDir, "$mcVersion.json")
        if (!jar.exists() || jar.length() <= 1024L || !json.exists() || json.length() <= 128L) {
            return false
        }
        val meta = resolveLaunchMetadata(instanceId, mcVersion, modLoader, loaderVersion) ?: return false
        return meta.missingClasspathJars.isEmpty() && meta.assetIndexFile.exists()
    }

    suspend fun fetchVersionManifest(
        includeSnapshots: Boolean = true,
        includeHistorical: Boolean = true
    ): Result<List<MinecraftVersionEntry>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
                .header("User-Agent", "ICELauncher/1.0 (Android)")
                .build()

            val bodyString = try {
                executeTrackedCall(request).use { resp ->
                    if (!resp.isSuccessful) error("Mojang manifest HTTP ${resp.code}")
                    val text = resp.body?.string().orEmpty()
                    if (text.isNotBlank()) manifestCacheFile.writeText(text)
                    text
                }
            } catch (networkErr: Exception) {
                if (networkErr is CancellationException) throw networkErr
                if (manifestCacheFile.exists()) manifestCacheFile.readText() else throw networkErr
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun findVersionEntry(mcVersion: String): Result<MinecraftVersionEntry> =
        fetchVersionManifest(includeSnapshots = true, includeHistorical = true).mapCatching { all ->
            all.firstOrNull { it.id == mcVersion }
                ?: error("Version $mcVersion not found in Mojang manifest.")
        }

    suspend fun installOrRepairVersion(
        instanceId: String,
        entry: MinecraftVersionEntry,
        modLoader: ModLoader = ModLoader.VANILLA,
        loaderVersion: String = "",
        modrinthClient: ModrinthClient = ModrinthClient(),
        onProgress: (DownloadProgress) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val instanceDir = getInstanceDir(instanceId)
            val vanillaDir = File(instanceDir, "versions/${entry.id}").apply { mkdirs() }
            val vanillaJsonFile = File(vanillaDir, "${entry.id}.json")
            val vanillaJarFile = File(vanillaDir, "${entry.id}.jar")

            onProgress(DownloadProgress("Fetching version metadata", 0, 10, "${entry.id}.json"))
            downloadWithSha1AndResume(entry.url, vanillaJsonFile, entry.sha1.ifBlank { null })

            // Optional Mod Loader profile JSON preparation (Fabric / Quilt / Forge / NeoForge)
            var activeJsonObj = JSONObject(vanillaJsonFile.readText())
            var effectiveProfileId = entry.id
            var loaderNote: String? = null

            when (modLoader) {
                ModLoader.FABRIC -> {
                    onProgress(DownloadProgress("Resolving Fabric profile", 1, 10, "Fabric ${entry.id}"))
                    val resolvedVer = loaderVersion.ifBlank {
                        modrinthClient.fetchLatestFabricLoaderVersion(entry.id).getOrThrow()
                    }
                    val profileJsonText = modrinthClient.fetchFabricProfileJson(entry.id, resolvedVer).getOrThrow()
                    effectiveProfileId = "fabric-loader-$resolvedVer-${entry.id}"
                    val profileDir = File(instanceDir, "versions/$effectiveProfileId").apply { mkdirs() }
                    File(profileDir, "$effectiveProfileId.json").writeText(profileJsonText)
                    val childJson = JSONObject(profileJsonText)
                    activeJsonObj = mergeVersionJsonObjects(activeJsonObj, childJson)
                }
                ModLoader.QUILT -> {
                    onProgress(DownloadProgress("Resolving Quilt profile", 1, 10, "Quilt ${entry.id}"))
                    val resolvedVer = loaderVersion.ifBlank {
                        modrinthClient.fetchLatestQuiltLoaderVersion(entry.id).getOrThrow()
                    }
                    val profileJsonText = modrinthClient.fetchQuiltProfileJson(entry.id, resolvedVer).getOrThrow()
                    effectiveProfileId = "quilt-loader-$resolvedVer-${entry.id}"
                    val profileDir = File(instanceDir, "versions/$effectiveProfileId").apply { mkdirs() }
                    File(profileDir, "$effectiveProfileId.json").writeText(profileJsonText)
                    val childJson = JSONObject(profileJsonText)
                    activeJsonObj = mergeVersionJsonObjects(activeJsonObj, childJson)
                }
                ModLoader.FORGE -> {
                    onProgress(DownloadProgress("Resolving Forge installer", 1, 10, "Forge ${entry.id}"))
                    val resolvedVer = loaderVersion.ifBlank {
                        modrinthClient.fetchForgeBuildForMc(entry.id).getOrNull().orEmpty()
                    }
                    if (resolvedVer.isNotBlank()) {
                        effectiveProfileId = "${entry.id}-forge-$resolvedVer"
                        val profileDir = File(instanceDir, "versions/$effectiveProfileId").apply { mkdirs() }
                        val fullVer = if (resolvedVer.startsWith("${entry.id}-")) resolvedVer else "${entry.id}-$resolvedVer"
                        val installerUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/$fullVer/forge-$fullVer-installer.jar"
                        val installerJar = File(profileDir, "forge-$fullVer-installer.jar")
                        runCatching {
                            downloadWithSha1AndResume(installerUrl, installerJar, null)
                            extractForgeInstallerProfile(installerJar, profileDir, entry.id)?.let { childJson ->
                                activeJsonObj = mergeVersionJsonObjects(activeJsonObj, childJson)
                            }
                        }.onFailure {
                            loaderNote = "Forge installer download failed: ${it.localizedMessage}"
                        }
                    } else {
                        loaderNote = "No Forge build resolved for MC ${entry.id}."
                    }
                }
                ModLoader.NEOFORGE -> {
                    onProgress(DownloadProgress("Resolving NeoForge installer", 1, 10, "NeoForge ${entry.id}"))
                    val resolvedVer = loaderVersion.ifBlank {
                        modrinthClient.fetchNeoForgeBuildForMc(entry.id).getOrNull().orEmpty()
                    }
                    if (resolvedVer.isNotBlank()) {
                        effectiveProfileId = "neoforge-$resolvedVer"
                        val profileDir = File(instanceDir, "versions/$effectiveProfileId").apply { mkdirs() }
                        val installerUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$resolvedVer/neoforge-$resolvedVer-installer.jar"
                        val installerJar = File(profileDir, "neoforge-$resolvedVer-installer.jar")
                        runCatching {
                            downloadWithSha1AndResume(installerUrl, installerJar, null)
                            extractForgeInstallerProfile(installerJar, profileDir, entry.id)?.let { childJson ->
                                activeJsonObj = mergeVersionJsonObjects(activeJsonObj, childJson)
                            }
                        }.onFailure {
                            loaderNote = "NeoForge installer download failed: ${it.localizedMessage}"
                        }
                    } else {
                        loaderNote = "No NeoForge build resolved for MC ${entry.id}."
                    }
                }
                ModLoader.VANILLA, ModLoader.OPTIFINE -> Unit
            }

            loaderNote?.let { note ->
                File(instanceDir, "versions/${entry.id}/loader_note.txt").writeText(note)
            }

            // Collect libraries (artifacts + natives + maven coordinates)
            val libDownloads = collectLibraryDownloads(activeJsonObj)
            val nativesDir = File(instanceDir, "versions/$effectiveProfileId/natives").apply { mkdirs() }

            // Download Client JAR + Asset Index first so we know exact total asset object count
            val downloadsObj = activeJsonObj.getJSONObject("downloads")
            val clientObj = downloadsObj.getJSONObject("client")
            val clientUrl = clientObj.getString("url")
            val clientSha1 = clientObj.optString("sha1", "").ifBlank { null }
            val clientSize = clientObj.optLong("size", 0L)

            val assetIndexObj = activeJsonObj.optJSONObject("assetIndex")
            val assetIndexId = assetIndexObj?.optString("id", "") ?: ""
            val indexDir = File(sharedAssetsDir, "indexes").apply { mkdirs() }
            val assetIndexFile = File(indexDir, "$assetIndexId.json")

            var totalExpectedBytes = clientSize + libDownloads.sumOf { it.size }
            val downloadedBytesCounter = AtomicLong(0L)
            val downloadStartNs = System.nanoTime()

            fun currentSpeedBytesPerSec(): Long {
                val elapsedSec = ((System.nanoTime() - downloadStartNs) / 1_000_000_000.0).coerceAtLeast(0.25)
                return (downloadedBytesCounter.get() / elapsedSec).toLong()
            }

            // Step 1: Client JAR
            onProgress(
                DownloadProgress(
                    stage = "Client JAR",
                    completedItems = 0,
                    totalItems = libDownloads.size + 2,
                    currentFile = vanillaJarFile.name,
                    bytesDownloaded = 0L,
                    totalBytes = totalExpectedBytes,
                    speedBytesPerSec = 0L
                )
            )
            downloadWithSha1AndResume(clientUrl, vanillaJarFile, clientSha1) { delta ->
                downloadedBytesCounter.addAndGet(delta)
            }

            // Step 2: Asset Index JSON + parse Asset Objects
            val assetEntries = if (assetIndexObj != null && assetIndexId.isNotBlank()) {
                val assetUrl = assetIndexObj.getString("url")
                val assetSha1 = assetIndexObj.optString("sha1", "").ifBlank { null }
                downloadWithSha1AndResume(assetUrl, assetIndexFile, assetSha1)
                parseAssetObjects(JSONObject(assetIndexFile.readText()))
            } else {
                emptyList()
            }
            totalExpectedBytes += assetEntries.sumOf { it.size }

            val totalItems = 1 + libDownloads.size + assetEntries.size
            val completedItems = AtomicInteger(1)

            // Step 3: Concurrent Libraries & Natives (6 workers)
            val libPool = Semaphore(6)
            coroutineScope {
                libDownloads.map { lib ->
                    async(Dispatchers.IO) {
                        libPool.withPermit {
                            coroutineContext.ensureActive()
                            val target = File(sharedLibrariesDir, lib.relativePath)
                            downloadWithSha1AndResume(lib.url, target, lib.sha1) { delta ->
                                downloadedBytesCounter.addAndGet(delta)
                            }
                            if (lib.isNativeJar) {
                                extractNativeLibraryJar(target, nativesDir, lib.extractExcludes)
                            }
                            val done = completedItems.incrementAndGet()
                            onProgress(
                                DownloadProgress(
                                    stage = "Libraries & Natives",
                                    completedItems = done,
                                    totalItems = totalItems,
                                    currentFile = target.name,
                                    bytesDownloaded = downloadedBytesCounter.get(),
                                    totalBytes = totalExpectedBytes,
                                    speedBytesPerSec = currentSpeedBytesPerSec()
                                )
                            )
                        }
                    }
                }.awaitAll()
            }

            // Step 4: Concurrent Assets Objects from https://resources.minecraft.net/ (8 workers)
            val objectsRoot = File(sharedAssetsDir, "objects").apply { mkdirs() }
            val assetPool = Semaphore(8)
            coroutineScope {
                assetEntries.map { asset ->
                    async(Dispatchers.IO) {
                        assetPool.withPermit {
                            coroutineContext.ensureActive()
                            val target = File(objectsRoot, asset.relativePath)
                            downloadWithSha1AndResume(asset.url, target, asset.hash) { delta ->
                                downloadedBytesCounter.addAndGet(delta)
                            }
                            val done = completedItems.incrementAndGet()
                            if (done % 12 == 0 || done >= totalItems) {
                                onProgress(
                                    DownloadProgress(
                                        stage = "Game Assets ($done/$totalItems)",
                                        completedItems = done,
                                        totalItems = totalItems,
                                        currentFile = asset.assetName,
                                        bytesDownloaded = downloadedBytesCounter.get(),
                                        totalBytes = totalExpectedBytes,
                                        speedBytesPerSec = currentSpeedBytesPerSec()
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }

            onProgress(
                DownloadProgress(
                    stage = "Verified & Ready",
                    completedItems = totalItems,
                    totalItems = totalItems,
                    currentFile = effectiveProfileId,
                    bytesDownloaded = totalExpectedBytes,
                    totalBytes = totalExpectedBytes,
                    speedBytesPerSec = currentSpeedBytesPerSec()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Resolves the merged version JSON chain (`inheritsFrom` supported recursively) from disk,
     * returning the exact mainClass, deduplicated Java classpath, natives dir, assets root/index,
     * and JVM/Game argument tokens for `IceCoreEngine`.
     */
    fun resolveLaunchMetadata(
        instanceId: String,
        mcVersion: String,
        modLoader: ModLoader = ModLoader.VANILLA,
        loaderVersion: String = ""
    ): LaunchVersionMetadata? {
        val instanceDir = getInstanceDir(instanceId)
        val versionsDir = File(instanceDir, "versions")

        // Prefer loader profile directory if it exists on disk, fallback to vanilla mcVersion
        val preferredProfileId = activeProfileId(mcVersion, modLoader, loaderVersion)
        val startId = if (File(versionsDir, "$preferredProfileId/$preferredProfileId.json").exists()) {
            preferredProfileId
        } else {
            mcVersion
        }

        val chain = mutableListOf<String>()
        val jsonChain = mutableListOf<JSONObject>()
        var cursor: String? = startId
        val visited = mutableSetOf<String>()

        while (!cursor.isNullOrBlank() && cursor !in visited) {
            visited.add(cursor)
            val jsonFile = File(versionsDir, "$cursor/$cursor.json")
            if (!jsonFile.exists()) break
            val obj = runCatching { JSONObject(jsonFile.readText()) }.getOrNull() ?: break
            chain.add(cursor)
            jsonChain.add(obj)
            cursor = obj.optString("inheritsFrom", "").ifBlank { null }
        }

        if (jsonChain.isEmpty()) return null

        // Merge from root parent down to leaf child
        var merged = jsonChain.last()
        for (idx in jsonChain.size - 2 downTo 0) {
            merged = mergeVersionJsonObjects(merged, jsonChain[idx])
        }

        val vanillaJar = File(versionsDir, "$mcVersion/$mcVersion.jar")
        val nativesDir = File(versionsDir, "$startId/natives")
        val libs = collectLibraryDownloads(merged)
        val classpathFiles = libs.map { File(sharedLibrariesDir, it.relativePath) }.distinctBy { it.absolutePath } + vanillaJar
        val missingJars = classpathFiles.filter { !it.exists() || it.length() == 0L }

        val assetIndexId = merged.optJSONObject("assetIndex")?.optString("id", "")
            ?.ifBlank { merged.optString("assets", mcVersion) }
            ?: merged.optString("assets", mcVersion)
        val assetIndexFile = File(sharedAssetsDir, "indexes/$assetIndexId.json")

        var expectedAssets = 0
        var missingAssets = 0
        if (assetIndexFile.exists()) {
            val objects = runCatching { parseAssetObjects(JSONObject(assetIndexFile.readText())) }.getOrDefault(emptyList())
            expectedAssets = objects.size
            val objRoot = File(sharedAssetsDir, "objects")
            missingAssets = objects.count { !File(objRoot, it.relativePath).exists() }
        }

        val jvmTokens = extractArgumentTokens(merged.optJSONObject("arguments")?.optJSONArray("jvm"))
        val gameTokens = extractArgumentTokens(merged.optJSONObject("arguments")?.optJSONArray("game")).ifEmpty {
            merged.optString("minecraftArguments", "").split(" ").filter { it.isNotBlank() }
        }

        val loaderNoteFile = File(versionsDir, "$mcVersion/loader_note.txt")
        val loaderNote = loaderNoteFile.takeIf { it.exists() }?.readText()?.ifBlank { null }

        return LaunchVersionMetadata(
            profileId = startId,
            versionChain = chain,
            mainClass = merged.optString("mainClass", "net.minecraft.client.main.Main"),
            clientJarFile = vanillaJar,
            nativesDir = nativesDir,
            assetsRootDir = sharedAssetsDir,
            assetIndexId = assetIndexId,
            assetIndexFile = assetIndexFile,
            classpathJars = classpathFiles,
            missingClasspathJars = missingJars,
            expectedAssetObjects = expectedAssets,
            missingAssetObjects = missingAssets,
            jvmArgTokens = jvmTokens,
            gameArgTokens = gameTokens,
            loaderStatusNote = loaderNote
        )
    }

    private fun extractForgeInstallerProfile(installerJar: File, profileDir: File, mcVersion: String): JSONObject? {
        return try {
            ZipFile(installerJar).use { zip ->
                val versionEntry = zip.getEntry("version.json") ?: return null
                val text = zip.getInputStream(versionEntry).bufferedReader().readText()
                val obj = JSONObject(text)
                if (!obj.has("inheritsFrom")) obj.put("inheritsFrom", mcVersion)
                val profileName = profileDir.name
                File(profileDir, "$profileName.json").writeText(obj.toString(2))
                obj
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractArgumentTokens(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            when (val item = arr.opt(i)) {
                is String -> result.add(item)
                is JSONObject -> {
                    val rules = item.optJSONArray("rules")
                    if (!isRulesAllowed(rules, targetOs = "linux", targetArch = "arm64")) continue
                    when (val value = item.opt("value")) {
                        is String -> result.add(value)
                        is JSONArray -> {
                            for (j in 0 until value.length()) {
                                val v = value.optString(j)
                                if (v.isNotBlank()) result.add(v)
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun extractNativeLibraryJar(jarFile: File, nativesDir: File, excludes: List<String>) {
        if (!jarFile.exists()) return
        runCatching {
            val canonicalNatives = nativesDir.canonicalPath
            ZipFile(jarFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (excludes.any { ex -> name.startsWith(ex) } || name.startsWith("META-INF/")) continue
                    if (!name.endsWith(".so") && !name.contains(".so.")) continue
                    val fileName = File(name).name
                    val out = File(nativesDir, fileName).canonicalFile
                    require(out.path.startsWith(canonicalNatives + File.separator)) {
                        "Blocked unsafe native path: $name"
                    }
                    zip.getInputStream(entry).use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }
    }

    private fun downloadWithSha1AndResume(
        url: String,
        target: File,
        expectedSha1: String?,
        onBytesChunk: ((Long) -> Unit)? = null
    ) {
        if (target.exists() && target.length() > 0L) {
            if (expectedSha1 == null || verifySha1(target, expectedSha1)) {
                return
            }
        }
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.${Thread.currentThread().id}.part")
        var existingBytes = if (partFile.exists()) partFile.length() else 0L

        var lastError: Exception? = null
        for (attempt in 1..3) {
            try {
                if (Thread.currentThread().isInterrupted) throw InterruptedException("Cancelled")
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                if (existingBytes > 0L && attempt == 1) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }

                val code = executeTrackedCall(reqBuilder.build()).use { resp ->
                    if (resp.code == 416) {
                        partFile.delete()
                        existingBytes = 0L
                        return@use 416
                    }
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code} for ${target.name}")
                    }
                    val append = resp.code == 206 && existingBytes > 0L
                    val body = resp.body ?: error("Empty response body for ${target.name}")
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                if (Thread.currentThread().isInterrupted) throw InterruptedException("Download cancelled")
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                onBytesChunk?.invoke(read.toLong())
                            }
                        }
                    }
                    resp.code
                }
                if (code == 416) continue

                if (expectedSha1 != null && !verifySha1(partFile, expectedSha1)) {
                    partFile.delete()
                    existingBytes = 0L
                    error("SHA-1 checksum mismatch for ${target.name}")
                }
                if (target.exists()) target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: InterruptedException) {
                throw CancellationException("Download cancelled", e)
            } catch (e: Exception) {
                lastError = e
                if (attempt < 3) {
                    Thread.sleep(350L * attempt)
                }
            }
        }
        throw (lastError ?: IllegalStateException("Download failed for ${target.name}"))
    }

    private fun executeTrackedCall(request: Request): okhttp3.Response {
        val call = http.newCall(request)
        activeCalls.add(call)
        return try {
            call.execute()
        } finally {
            activeCalls.remove(call)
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

    companion object {
        fun isRulesAllowed(
            rules: JSONArray?,
            targetOs: String = "linux",
            targetArch: String = "arm64",
            activeFeatures: Set<String> = emptySet()
        ): Boolean {
            if (rules == null || rules.length() == 0) return true
            var allowed = false
            for (i in 0 until rules.length()) {
                val rule = rules.getJSONObject(i)
                val action = rule.optString("action", "allow")
                val os = rule.optJSONObject("os")
                val features = rule.optJSONObject("features")

                val osMatches = if (os == null) {
                    true
                } else {
                    val nameMatch = if (os.has("name")) {
                        os.optString("name").equals(targetOs, ignoreCase = true)
                    } else true
                    val archMatch = if (os.has("arch")) {
                        val ruleArch = os.optString("arch").lowercase()
                        when (targetArch.lowercase()) {
                            "arm64", "aarch64", "arm64-v8a" -> ruleArch in setOf("arm64", "aarch64")
                            "arm", "arm32", "armeabi-v7a" -> ruleArch in setOf("arm", "arm32")
                            else -> ruleArch.equals(targetArch, ignoreCase = true)
                        }
                    } else true
                    nameMatch && archMatch
                }

                val featureMatches = if (features == null) {
                    true
                } else {
                    val keys = features.keys()
                    var allMatch = true
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val expected = features.optBoolean(k, false)
                        if ((k in activeFeatures) != expected) {
                            allMatch = false
                            break
                        }
                    }
                    allMatch
                }

                if (osMatches && featureMatches) {
                    allowed = action == "allow"
                }
            }
            return allowed
        }

        fun mavenCoordinatesToPath(coords: String): String? {
            val clean = coords.trim()
            if (clean.isBlank()) return null
            val atParts = clean.split("@")
            val ext = if (atParts.size > 1) atParts[1] else "jar"
            val parts = atParts[0].split(":")
            if (parts.size < 3) return null
            val groupPath = parts[0].replace('.', '/')
            val artifact = parts[1]
            val version = parts[2]
            val classifier = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
            val fileName = if (classifier != null) {
                "$artifact-$version-$classifier.$ext"
            } else {
                "$artifact-$version.$ext"
            }
            return "$groupPath/$artifact/$version/$fileName"
        }

        fun formatAssetRelativePath(hash: String): String {
            val prefix = hash.take(2)
            return "$prefix/$hash"
        }

        fun parseAssetObjects(assetIndexJson: JSONObject): List<AssetObjectEntry> {
            val objs = assetIndexJson.optJSONObject("objects") ?: return emptyList()
            val list = ArrayList<AssetObjectEntry>(objs.length())
            val keys = objs.keys()
            while (keys.hasNext()) {
                val assetName = keys.next()
                val entry = objs.optJSONObject(assetName) ?: continue
                val hash = entry.optString("hash", "")
                if (hash.length < 2) continue
                val rel = formatAssetRelativePath(hash)
                list.add(
                    AssetObjectEntry(
                        assetName = assetName,
                        hash = hash,
                        size = entry.optLong("size", 0L),
                        relativePath = rel,
                        url = "https://resources.minecraft.net/$rel"
                    )
                )
            }
            return list
        }

        fun mergeVersionJsonObjects(parent: JSONObject, child: JSONObject): JSONObject {
            val merged = JSONObject(parent.toString())
            if (child.has("id")) merged.put("id", child.getString("id"))
            if (child.has("type")) merged.put("type", child.getString("type"))
            if (child.has("mainClass")) merged.put("mainClass", child.getString("mainClass"))
            if (child.has("assets")) merged.put("assets", child.getString("assets"))
            if (child.has("assetIndex")) merged.put("assetIndex", child.getJSONObject("assetIndex"))
            if (child.has("minecraftArguments")) merged.put("minecraftArguments", child.getString("minecraftArguments"))

            // Merge libraries: child first so overrides take precedence, then parent libraries without duplicates
            val mergedLibs = JSONArray()
            val seenCoords = mutableSetOf<String>()
            fun appendLibs(arr: JSONArray?) {
                if (arr == null) return
                for (i in 0 until arr.length()) {
                    val lib = arr.getJSONObject(i)
                    val key = lib.optString("name", "idx_$i").substringBeforeLast(":")
                    if (seenCoords.add(key)) {
                        mergedLibs.put(lib)
                    }
                }
            }
            appendLibs(child.optJSONArray("libraries"))
            appendLibs(parent.optJSONArray("libraries"))
            merged.put("libraries", mergedLibs)

            // Merge arguments.jvm and arguments.game
            val parentArgs = parent.optJSONObject("arguments")
            val childArgs = child.optJSONObject("arguments")
            if (parentArgs != null || childArgs != null) {
                val mergedArgs = JSONObject()
                mergedArgs.put("jvm", concatJsonArrays(parentArgs?.optJSONArray("jvm"), childArgs?.optJSONArray("jvm")))
                mergedArgs.put("game", concatJsonArrays(parentArgs?.optJSONArray("game"), childArgs?.optJSONArray("game")))
                merged.put("arguments", mergedArgs)
            }

            return merged
        }

        private fun concatJsonArrays(a: JSONArray?, b: JSONArray?): JSONArray {
            val out = JSONArray()
            if (a != null) for (i in 0 until a.length()) out.put(a.get(i))
            if (b != null) for (i in 0 until b.length()) out.put(b.get(i))
            return out
        }

        fun collectLibraryDownloads(versionJson: JSONObject): List<ResolvedLibraryDownload> {
            val libraries = versionJson.optJSONArray("libraries") ?: return emptyList()
            val list = mutableListOf<ResolvedLibraryDownload>()
            val seenPaths = mutableSetOf<String>()

            for (i in 0 until libraries.length()) {
                val lib = libraries.getJSONObject(i)
                if (!isRulesAllowed(lib.optJSONArray("rules"), targetOs = "linux", targetArch = "arm64")) continue
                val coordName = lib.optString("name", "")
                val downloads = lib.optJSONObject("downloads")
                val artifact = downloads?.optJSONObject("artifact")

                if (artifact != null) {
                    val path = artifact.optString("path", "")
                    val url = artifact.optString("url", "")
                    val sha1 = artifact.optString("sha1", "").ifBlank { null }
                    val size = artifact.optLong("size", 0L)
                    if (path.isNotBlank() && url.isNotBlank() && seenPaths.add(path)) {
                        list.add(
                            ResolvedLibraryDownload(
                                coordinateName = coordName,
                                relativePath = path,
                                url = url,
                                sha1 = sha1,
                                size = size,
                                isNativeJar = false
                            )
                        )
                    }
                } else if (coordName.isNotBlank()) {
                    // Maven coordinate fallback (Fabric, Quilt, Forge, OptiFine)
                    val mavenPath = mavenCoordinatesToPath(coordName)
                    if (mavenPath != null && seenPaths.add(mavenPath)) {
                        val baseUrl = lib.optString("url", "https://libraries.minecraft.net/").let {
                            if (it.endsWith("/")) it else "$it/"
                        }
                        list.add(
                            ResolvedLibraryDownload(
                                coordinateName = coordName,
                                relativePath = mavenPath,
                                url = "$baseUrl$mavenPath",
                                sha1 = lib.optString("sha1", "").ifBlank { null },
                                size = 0L,
                                isNativeJar = false
                            )
                        )
                    }
                }

                // Native classifier resolution (`natives.linux` -> `downloads.classifiers[classifier]`)
                val nativesObj = lib.optJSONObject("natives")
                val linuxNativeClassifier = nativesObj?.optString("linux", "")?.replace("\${arch}", "64")
                if (!linuxNativeClassifier.isNullOrBlank()) {
                    val nativeArtifact = downloads?.optJSONObject("classifiers")?.optJSONObject(linuxNativeClassifier)
                    if (nativeArtifact != null) {
                        val nPath = nativeArtifact.optString("path", "")
                        val nUrl = nativeArtifact.optString("url", "")
                        val nSha1 = nativeArtifact.optString("sha1", "").ifBlank { null }
                        val nSize = nativeArtifact.optLong("size", 0L)
                        val excludesArr = lib.optJSONObject("extract")?.optJSONArray("exclude")
                        val excludes = buildList {
                            if (excludesArr != null) {
                                for (ex in 0 until excludesArr.length()) add(excludesArr.getString(ex))
                            }
                        }
                        if (nPath.isNotBlank() && nUrl.isNotBlank() && seenPaths.add(nPath)) {
                            list.add(
                                ResolvedLibraryDownload(
                                    coordinateName = "$coordName:$linuxNativeClassifier",
                                    relativePath = nPath,
                                    url = nUrl,
                                    sha1 = nSha1,
                                    size = nSize,
                                    isNativeJar = true,
                                    extractExcludes = excludes
                                )
                            )
                        }
                    }
                }
            }
            return list
        }
    }
}
