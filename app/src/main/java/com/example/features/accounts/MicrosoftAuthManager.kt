package com.example.features.accounts

import com.example.core.security.EncryptedTokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OfficialCapeInfo(
    val id: String,
    val state: String,
    val url: String,
    val alias: String
)

data class MinecraftAccountSession(
    val uuid: String,
    val username: String,
    val ownsMinecraft: Boolean,
    val mcAccessToken: String,
    val msRefreshToken: String,
    val expiresAtMs: Long,
    val activeSkinUrl: String,
    val capes: List<OfficialCapeInfo>
)

data class DeviceCodePrompt(
    val userCode: String,
    val verificationUri: String,
    val deviceCode: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int
)

/**
 * Microsoft OAuth2 (login.live.com Authorization Code flow) -> Xbox Live -> XSTS ->
 * Minecraft Services authentication, profile/skin/cape management, and encrypted persistence.
 */
class MicrosoftAuthManager(
    private val tokenStore: EncryptedTokenStore
) {
    companion object {
        // Official public Minecraft Java client ID registered on login.live.com
        const val CLIENT_ID = "00000000402b5328"
        const val REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"
        const val LIVE_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"
        const val LIVE_TOKEN_URL = "https://login.live.com/oauth20_token.srf"

        fun buildLiveAuthorizeUrl(): String {
            val encodedRedirect = URLEncoder.encode(REDIRECT_URI, "UTF-8")
            val encodedScope = URLEncoder.encode(LIVE_SCOPE, "UTF-8")
            return "https://login.live.com/oauth20_authorize.srf" +
                "?client_id=$CLIENT_ID" +
                "&response_type=code" +
                "&redirect_uri=$encodedRedirect" +
                "&scope=$encodedScope" +
                "&prompt=select_account"
        }
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun loadSavedAccounts(): List<MinecraftAccountSession> = withContext(Dispatchers.IO) {
        val raw = tokenStore.loadDecryptedPayload() ?: return@withContext emptyList()
        try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val capesArr = obj.optJSONArray("capes") ?: JSONArray()
                    val capes = (0 until capesArr.length()).map { cIdx ->
                        val c = capesArr.getJSONObject(cIdx)
                        OfficialCapeInfo(
                            id = c.optString("id"),
                            state = c.optString("state"),
                            url = c.optString("url"),
                            alias = c.optString("alias")
                        )
                    }
                    add(
                        MinecraftAccountSession(
                            uuid = obj.getString("uuid"),
                            username = obj.getString("username"),
                            ownsMinecraft = obj.optBoolean("ownsMinecraft", false),
                            mcAccessToken = obj.optString("mcAccessToken", ""),
                            msRefreshToken = obj.optString("msRefreshToken", ""),
                            expiresAtMs = obj.optLong("expiresAtMs", 0L),
                            activeSkinUrl = obj.optString("activeSkinUrl", ""),
                            capes = capes
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveAccounts(accounts: List<MinecraftAccountSession>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            val capesArr = JSONArray()
            acc.capes.forEach { cape ->
                capesArr.put(
                    JSONObject().apply {
                        put("id", cape.id)
                        put("state", cape.state)
                        put("url", cape.url)
                        put("alias", cape.alias)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("uuid", acc.uuid)
                    put("username", acc.username)
                    put("ownsMinecraft", acc.ownsMinecraft)
                    put("mcAccessToken", acc.mcAccessToken)
                    put("msRefreshToken", acc.msRefreshToken)
                    put("expiresAtMs", acc.expiresAtMs)
                    put("activeSkinUrl", acc.activeSkinUrl)
                    put("capes", capesArr)
                }
            )
        }
        tokenStore.saveEncryptedPayload(arr.toString())
    }

    /**
     * Exchanges the OAuth authorization code captured from login.live.com/oauth20_desktop.srf
     * for Microsoft, Xbox Live, XSTS, and Minecraft Java tokens.
     */
    suspend fun completeLoginWithAuthCode(authCode: String): Result<MinecraftAccountSession> =
        withContext(Dispatchers.IO) {
            try {
                val form = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("code", authCode)
                    .add("grant_type", "authorization_code")
                    .add("redirect_uri", REDIRECT_URI)
                    .add("scope", LIVE_SCOPE)
                    .build()

                val tokenReq = Request.Builder()
                    .url(LIVE_TOKEN_URL)
                    .post(form)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .build()

                val tokenJsonText = http.newCall(tokenReq).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val errDesc = runCatching {
                            val j = JSONObject(text)
                            j.optString("error_description").ifBlank { j.optString("error") }
                        }.getOrDefault("")
                        error("Microsoft sign-in token error (${resp.code}): $errDesc")
                    }
                    text
                }
                val tokenJson = JSONObject(tokenJsonText)
                val msAccessToken = tokenJson.getString("access_token")
                val msRefreshToken = tokenJson.optString("refresh_token", "")
                exchangeMsTokenForMinecraftSession(msAccessToken, msRefreshToken)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun refreshSession(msRefreshToken: String): Result<MinecraftAccountSession> =
        withContext(Dispatchers.IO) {
            try {
                require(msRefreshToken.isNotBlank()) { "No refresh token available. Please sign in again." }
                val form = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("refresh_token", msRefreshToken)
                    .add("grant_type", "refresh_token")
                    .add("redirect_uri", REDIRECT_URI)
                    .add("scope", LIVE_SCOPE)
                    .build()
                val req = Request.Builder()
                    .url(LIVE_TOKEN_URL)
                    .post(form)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .build()
                val tokenJsonText = http.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Microsoft refresh HTTP ${resp.code}")
                    text
                }
                val tokenJson = JSONObject(tokenJsonText)
                val msAccessToken = tokenJson.getString("access_token")
                val newRefresh = tokenJson.optString("refresh_token", msRefreshToken)
                exchangeMsTokenForMinecraftSession(msAccessToken, newRefresh)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun authenticateXboxLive(msAccessToken: String): JSONObject {
        val candidates = listOf("t=$msAccessToken", msAccessToken, "d=$msAccessToken")
        var lastError = "Xbox Live authentication failed"
        for (ticket in candidates) {
            val payload = JSONObject().apply {
                put("Properties", JSONObject().apply {
                    put("AuthMethod", "RPS")
                    put("SiteName", "user.auth.xboxlive.com")
                    put("RpsTicket", ticket)
                })
                put("RelyingParty", "http://auth.xboxlive.com")
                put("TokenType", "JWT")
            }.toString()

            http.newCall(
                Request.Builder()
                    .url("https://user.auth.xboxlive.com/user/authenticate")
                    .post(payload.toRequestBody(jsonMedia))
                    .header("Accept", "application/json")
                    .header("x-xbl-contract-version", "1")
                    .build()
            ).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return JSONObject(body)
                }
                lastError = "Xbox Live auth HTTP ${resp.code}"
                if (resp.code != 400 && resp.code != 401) {
                    error(lastError)
                }
            }
        }
        error(lastError)
    }

    private fun exchangeMsTokenForMinecraftSession(
        msAccessToken: String,
        msRefreshToken: String
    ): Result<MinecraftAccountSession> {
        // 1. Xbox Live Auth
        val xblResp = authenticateXboxLive(msAccessToken)
        val xblToken = xblResp.getString("Token")
        val userHash = xblResp.getJSONObject("DisplayClaims")
            .getJSONArray("xui").getJSONObject(0).getString("uhs")

        // 2. XSTS Auth
        val xstsPayload = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("SandboxId", "RETAIL")
                put("UserTokens", JSONArray(listOf(xblToken)))
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }.toString()

        val xstsResp = http.newCall(
            Request.Builder()
                .url("https://xsts.auth.xboxlive.com/xsts/authorize")
                .post(xstsPayload.toRequestBody(jsonMedia))
                .header("Accept", "application/json")
                .header("x-xbl-contract-version", "1")
                .build()
        ).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val xErr = runCatching { JSONObject(bodyStr).optLong("XErr", 0L) }.getOrDefault(0L)
                val friendly = when (xErr) {
                    2148916233L -> "This Microsoft account has no Xbox profile yet. Sign in at xbox.com once to create one."
                    2148916235L -> "Xbox Live is unavailable in this account's region."
                    2148916236L, 2148916237L -> "Adult verification is required on xbox.com for this Microsoft account."
                    2148916238L -> "Child account: must be added to a Microsoft Family group by an adult."
                    else -> "XSTS auth HTTP ${resp.code}"
                }
                error(friendly)
            }
            JSONObject(bodyStr)
        }
        val xstsToken = xstsResp.getString("Token")

        // 3. Minecraft Services Login
        val mcAuthPayload = JSONObject().apply {
            put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
        }.toString()
        val mcAuthResp = http.newCall(
            Request.Builder()
                .url("https://api.minecraftservices.com/authentication/login_with_xbox")
                .post(mcAuthPayload.toRequestBody(jsonMedia))
                .header("Accept", "application/json")
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("Minecraft Services login HTTP ${resp.code}")
            JSONObject(resp.body?.string().orEmpty())
        }
        val mcAccessToken = mcAuthResp.getString("access_token")
        val expiresIn = mcAuthResp.optLong("expires_in", 86400L)

        // 4. Fetch Profile (works for both purchased Java Edition & PC Game Pass)
        return fetchProfileWithToken(
            mcAccessToken = mcAccessToken,
            msRefreshToken = msRefreshToken,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L
        )
    }

    suspend fun fetchProfile(
        mcAccessToken: String,
        msRefreshToken: String,
        expiresAtMs: Long
    ): Result<MinecraftAccountSession> = withContext(Dispatchers.IO) {
        try {
            fetchProfileWithToken(mcAccessToken, msRefreshToken, expiresAtMs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchProfileWithToken(
        mcAccessToken: String,
        msRefreshToken: String,
        expiresAtMs: Long
    ): Result<MinecraftAccountSession> {
        val profResp = http.newCall(
            Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile")
                .header("Authorization", "Bearer $mcAccessToken")
                .get()
                .build()
        ).execute().use { resp ->
            if (resp.code == 404) {
                error("This Microsoft account does not own Minecraft: Java Edition (or has no Java profile created yet).")
            }
            if (!resp.isSuccessful) error("Profile fetch HTTP ${resp.code}")
            JSONObject(resp.body?.string().orEmpty())
        }

        val skinsArr = profResp.optJSONArray("skins") ?: JSONArray()
        var activeSkinUrl = ""
        for (i in 0 until skinsArr.length()) {
            val s = skinsArr.getJSONObject(i)
            if (s.optString("state").equals("ACTIVE", ignoreCase = true)) {
                activeSkinUrl = s.optString("url", "")
                break
            }
        }
        if (activeSkinUrl.isBlank() && skinsArr.length() > 0) {
            activeSkinUrl = skinsArr.getJSONObject(0).optString("url", "")
        }

        val capesArr = profResp.optJSONArray("capes") ?: JSONArray()
        val capes = (0 until capesArr.length()).map { idx ->
            val c = capesArr.getJSONObject(idx)
            OfficialCapeInfo(
                id = c.optString("id"),
                state = c.optString("state"),
                url = c.optString("url"),
                alias = c.optString("alias", "Cape")
            )
        }

        return Result.success(
            MinecraftAccountSession(
                uuid = profResp.getString("id"),
                username = profResp.getString("name"),
                ownsMinecraft = true,
                mcAccessToken = mcAccessToken,
                msRefreshToken = msRefreshToken,
                expiresAtMs = expiresAtMs,
                activeSkinUrl = activeSkinUrl,
                capes = capes
            )
        )
    }

    suspend fun uploadSkinToProfile(
        mcAccessToken: String,
        pngBytes: ByteArray,
        slimModel: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val variant = if (slimModel) "slim" else "classic"
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("variant", variant)
                .addFormDataPart("file", "skin.png", pngBytes.toRequestBody("image/png".toMediaType()))
                .build()
            val req = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/skins")
                .header("Authorization", "Bearer $mcAccessToken")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Skin upload failed HTTP ${resp.code}")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun equipOfficialCape(
        mcAccessToken: String,
        capeId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put("capeId", capeId).toString()
            val req = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/capes/active")
                .header("Authorization", "Bearer $mcAccessToken")
                .put(payload.toRequestBody(jsonMedia))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Equip cape failed HTTP ${resp.code}")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun hideOfficialCape(mcAccessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/capes/active")
                .header("Authorization", "Bearer $mcAccessToken")
                .delete()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Hide cape failed HTTP ${resp.code}")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadTextureBytes(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            require(url.isNotBlank()) { "Empty texture URL" }
            val req = Request.Builder().url(url).get().build()
            val bytes = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Texture download HTTP ${resp.code}")
                resp.body?.bytes() ?: error("Empty texture body")
            }
            Result.success(bytes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
