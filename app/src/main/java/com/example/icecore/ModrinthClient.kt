package com.example.icecore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class ModrinthProjectType(val facetValue: String, val label: String) {
    MOD("mod", "Mods"),
    MODPACK("modpack", "Modpacks"),
    RESOURCE_PACK("resourcepack", "Resource Packs"),
    SHADER("shader", "Shaders")
}

data class ModrinthProjectHit(
    val projectId: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val iconUrl: String,
    val downloads: Long,
    val projectType: String,
    val categories: List<String>
)

data class ModrinthDependency(
    val projectId: String?,
    val versionId: String? = null,
    val dependencyType: String
)

data class ModrinthVersionInfo(
    val id: String,
    val projectId: String = "",
    val name: String,
    val versionNumber: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val primaryFileName: String,
    val primaryDownloadUrl: String,
    val fileSizeBytes: Long,
    val primarySha1: String? = null,
    val dependencies: List<ModrinthDependency>
)

/**
 * Real Modrinth v2, Fabric Meta, Quilt Meta, Forge Promotions, and NeoForge Maven API client.
 */
class ModrinthClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun searchProjects(
        query: String,
        projectType: ModrinthProjectType,
        mcVersion: String? = null,
        loader: ModLoader? = null,
        limit: Int = 20
    ): Result<List<ModrinthProjectHit>> = withContext(Dispatchers.IO) {
        try {
            val facetsList = mutableListOf<List<String>>()
            facetsList.add(listOf("project_type:${projectType.facetValue}"))
            if (!mcVersion.isNullOrBlank()) {
                facetsList.add(listOf("versions:$mcVersion"))
            }
            if (projectType == ModrinthProjectType.MOD && loader != null && loader != ModLoader.VANILLA && loader != ModLoader.OPTIFINE) {
                facetsList.add(listOf("categories:${loader.name.lowercase()}"))
            }
            val facetsJson = JSONArray(facetsList.map { JSONArray(it) }).toString()
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val encodedFacets = URLEncoder.encode(facetsJson, "UTF-8")
            val url = "https://api.modrinth.com/v2/search?query=$encodedQuery&facets=$encodedFacets&limit=$limit"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ICELauncher/1.0 (Android)")
                .build()

            val body = http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Modrinth search HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val root = JSONObject(body)
            val hits = root.getJSONArray("hits")
            val results = buildList {
                for (i in 0 until hits.length()) {
                    val obj = hits.getJSONObject(i)
                    val catsArr = obj.optJSONArray("categories")
                    val cats = buildList {
                        if (catsArr != null) {
                            for (j in 0 until catsArr.length()) add(catsArr.optString(j))
                        }
                    }
                    add(
                        ModrinthProjectHit(
                            projectId = obj.getString("project_id"),
                            slug = obj.optString("slug", ""),
                            title = obj.getString("title"),
                            description = obj.optString("description", ""),
                            author = obj.optString("author", "Unknown"),
                            iconUrl = obj.optString("icon_url", ""),
                            downloads = obj.optLong("downloads", 0L),
                            projectType = obj.optString("project_type", projectType.facetValue),
                            categories = cats
                        )
                    )
                }
            }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getProjectVersions(
        projectId: String,
        mcVersion: String? = null,
        loader: ModLoader? = null
    ): Result<List<ModrinthVersionInfo>> = withContext(Dispatchers.IO) {
        try {
            val params = mutableListOf<String>()
            if (!mcVersion.isNullOrBlank()) {
                val arr = JSONArray(listOf(mcVersion)).toString()
                params.add("game_versions=${URLEncoder.encode(arr, "UTF-8")}")
            }
            if (loader != null && loader != ModLoader.VANILLA && loader != ModLoader.OPTIFINE) {
                val arr = JSONArray(listOf(loader.name.lowercase())).toString()
                params.add("loaders=${URLEncoder.encode(arr, "UTF-8")}")
            }
            val querySuffix = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
            val url = "https://api.modrinth.com/v2/project/$projectId/version$querySuffix"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "ICELauncher/1.0 (Android)")
                .build()

            val body = http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Modrinth versions HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val arr = JSONArray(body)
            val versions = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val files = obj.getJSONArray("files")
                    if (files.length() == 0) continue
                    var chosenFile = files.getJSONObject(0)
                    for (fIdx in 0 until files.length()) {
                        val f = files.getJSONObject(fIdx)
                        if (f.optBoolean("primary", false)) {
                            chosenFile = f
                            break
                        }
                    }
                    val hashes = chosenFile.optJSONObject("hashes")
                    val sha1 = hashes?.optString("sha1", "")?.ifBlank { null }
                    val gameVers = obj.optJSONArray("game_versions")?.let { gv ->
                        (0 until gv.length()).map { gv.getString(it) }
                    } ?: emptyList()
                    val loaders = obj.optJSONArray("loaders")?.let { ld ->
                        (0 until ld.length()).map { ld.getString(it) }
                    } ?: emptyList()
                    val deps = obj.optJSONArray("dependencies")?.let { dp ->
                        (0 until dp.length()).map { dIdx ->
                            val d = dp.getJSONObject(dIdx)
                            ModrinthDependency(
                                projectId = d.optString("project_id", "").ifBlank { null },
                                versionId = d.optString("version_id", "").ifBlank { null },
                                dependencyType = d.optString("dependency_type", "optional")
                            )
                        }
                    } ?: emptyList()

                    add(
                        ModrinthVersionInfo(
                            id = obj.getString("id"),
                            projectId = obj.optString("project_id", projectId),
                            name = obj.optString("name", obj.optString("version_number", "")),
                            versionNumber = obj.optString("version_number", ""),
                            gameVersions = gameVers,
                            loaders = loaders,
                            primaryFileName = chosenFile.getString("filename"),
                            primaryDownloadUrl = chosenFile.getString("url"),
                            fileSizeBytes = chosenFile.optLong("size", 0L),
                            primarySha1 = sha1,
                            dependencies = deps
                        )
                    )
                }
            }
            Result.success(versions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getVersionById(versionId: String): Result<ModrinthVersionInfo> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.modrinth.com/v2/version/$versionId")
                .header("User-Agent", "ICELauncher/1.0 (Android)")
                .build()
            val body = http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Modrinth version HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val obj = JSONObject(body)
            val files = obj.getJSONArray("files")
            if (files.length() == 0) error("No files in Modrinth version $versionId")
            var chosenFile = files.getJSONObject(0)
            for (fIdx in 0 until files.length()) {
                val f = files.getJSONObject(fIdx)
                if (f.optBoolean("primary", false)) {
                    chosenFile = f
                    break
                }
            }
            val sha1 = chosenFile.optJSONObject("hashes")?.optString("sha1", "")?.ifBlank { null }
            val gameVers = obj.optJSONArray("game_versions")?.let { gv -> (0 until gv.length()).map { gv.getString(it) } } ?: emptyList()
            val loaders = obj.optJSONArray("loaders")?.let { ld -> (0 until ld.length()).map { ld.getString(it) } } ?: emptyList()
            val deps = obj.optJSONArray("dependencies")?.let { dp ->
                (0 until dp.length()).map { dIdx ->
                    val d = dp.getJSONObject(dIdx)
                    ModrinthDependency(
                        projectId = d.optString("project_id", "").ifBlank { null },
                        versionId = d.optString("version_id", "").ifBlank { null },
                        dependencyType = d.optString("dependency_type", "optional")
                    )
                }
            } ?: emptyList()
            Result.success(
                ModrinthVersionInfo(
                    id = obj.getString("id"),
                    projectId = obj.optString("project_id", ""),
                    name = obj.optString("name", obj.optString("version_number", "")),
                    versionNumber = obj.optString("version_number", ""),
                    gameVersions = gameVers,
                    loaders = loaders,
                    primaryFileName = chosenFile.getString("filename"),
                    primaryDownloadUrl = chosenFile.getString("url"),
                    fileSizeBytes = chosenFile.optLong("size", 0L),
                    primarySha1 = sha1,
                    dependencies = deps
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFile(url: String, destinationFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                destinationFile.parentFile?.mkdirs()
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Download HTTP ${resp.code}")
                    val body = resp.body ?: error("Empty response body")
                    body.byteStream().use { input ->
                        destinationFile.outputStream().use { out ->
                            input.copyTo(out)
                        }
                    }
                }
                Result.success(destinationFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // --- Fabric Meta ---

    suspend fun fetchLatestFabricLoaderVersion(mcVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://meta.fabricmc.net/v2/versions/loader/$mcVersion")
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Fabric Meta HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val arr = JSONArray(body)
                if (arr.length() == 0) error("No Fabric loader found for $mcVersion")
                val loaderVer = arr.getJSONObject(0).getJSONObject("loader").getString("version")
                Result.success(loaderVer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchFabricProfileJson(mcVersion: String, loaderVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val resolvedLoader = loaderVersion.ifBlank {
                    fetchLatestFabricLoaderVersion(mcVersion).getOrThrow()
                }
                val url = "https://meta.fabricmc.net/v2/versions/loader/$mcVersion/$resolvedLoader/profile/json"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Fabric profile HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                require(body.isNotBlank() && JSONObject(body).has("mainClass")) {
                    "Invalid Fabric profile JSON returned for $mcVersion / $resolvedLoader"
                }
                Result.success(body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // --- Quilt Meta ---

    suspend fun fetchLatestQuiltLoaderVersion(mcVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://meta.quiltmc.org/v3/versions/loader/$mcVersion")
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Quilt Meta HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val arr = JSONArray(body)
                if (arr.length() == 0) error("No Quilt loader found for $mcVersion")
                val loaderVer = arr.getJSONObject(0).getJSONObject("loader").getString("version")
                Result.success(loaderVer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchQuiltProfileJson(mcVersion: String, loaderVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val resolvedLoader = loaderVersion.ifBlank {
                    fetchLatestQuiltLoaderVersion(mcVersion).getOrThrow()
                }
                val url = "https://meta.quiltmc.org/v3/versions/loader/$mcVersion/$resolvedLoader/profile/json"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Quilt profile HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                require(body.isNotBlank() && JSONObject(body).has("mainClass")) {
                    "Invalid Quilt profile JSON returned for $mcVersion / $resolvedLoader"
                }
                Result.success(body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // --- Forge & NeoForge Metadata ---

    suspend fun fetchForgeBuildForMc(mcVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("Forge promotions HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val promos = JSONObject(body).optJSONObject("promos") ?: error("Missing Forge promos object")
                val recommended = promos.optString("$mcVersion-recommended", "").ifBlank {
                    promos.optString("$mcVersion-latest", "")
                }
                if (recommended.isBlank()) error("No Forge build published for MC $mcVersion")
                Result.success(recommended)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchNeoForgeBuildForMc(mcVersion: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge")
                    .header("User-Agent", "ICELauncher/1.0 (Android)")
                    .build()
                val body = http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("NeoForge Maven HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val arr = JSONObject(body).optJSONArray("versions") ?: error("Missing NeoForge versions")
                val parts = mcVersion.split(".")
                val prefix = if (parts.size >= 2 && parts[0] == "1") {
                    val minor = parts[1]
                    val patch = parts.getOrNull(2) ?: "0"
                    "$minor.$patch."
                } else ""
                val matches = buildList {
                    for (i in 0 until arr.length()) {
                        val v = arr.getString(i)
                        if (prefix.isEmpty() || v.startsWith(prefix)) add(v)
                    }
                }
                val latest = matches.lastOrNull() ?: error("No NeoForge build found for MC $mcVersion")
                Result.success(latest)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun suggestedOptiFineVersion(mcVersion: String): String = when {
        mcVersion.startsWith("1.21.4") -> "HD_U_J3"
        mcVersion.startsWith("1.21.3") -> "HD_U_J2"
        mcVersion.startsWith("1.21.1") -> "HD_U_J1"
        mcVersion.startsWith("1.21") -> "HD_U_J1"
        mcVersion.startsWith("1.20.4") -> "HD_U_I7"
        mcVersion.startsWith("1.20.1") -> "HD_U_I6"
        mcVersion.startsWith("1.19.4") -> "HD_U_I4"
        mcVersion.startsWith("1.19.2") -> "HD_U_I2"
        mcVersion.startsWith("1.18.2") -> "HD_U_H9"
        mcVersion.startsWith("1.16.5") -> "HD_U_G8"
        mcVersion.startsWith("1.12.2") -> "HD_U_G5"
        mcVersion.startsWith("1.8.9") -> "HD_U_M5"
        mcVersion.startsWith("1.7.10") -> "HD_U_E7"
        else -> "HD_U_Latest"
    }
}
