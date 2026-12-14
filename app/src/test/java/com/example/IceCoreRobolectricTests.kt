package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.icecore.GraphicsBackend
import com.example.icecore.GraphicsBackendEngine
import com.example.icecore.GraphicsProfile
import com.example.icecore.IceCoreEngine
import com.example.icecore.JavaRuntimeManager
import com.example.icecore.ModLoader
import com.example.icecore.MojangVersionClient
import com.example.icecore.PerformanceProfile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IceCoreRobolectricTests {

    private lateinit var context: Context
    private lateinit var runtimeManager: JavaRuntimeManager
    private lateinit var mojangClient: MojangVersionClient

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        runtimeManager = JavaRuntimeManager(context)
        mojangClient = MojangVersionClient(context)
    }

    @Test
    fun javaRuntime_detectsRequiredJavaVersionAndParsesReleaseMetadata() {
        assertEquals(8, runtimeManager.requiredJavaMajorForMinecraft("1.12.2"))
        assertEquals(17, runtimeManager.requiredJavaMajorForMinecraft("1.20.1"))
        assertEquals(21, runtimeManager.requiredJavaMajorForMinecraft("1.21.11"))
        assertEquals(8, runtimeManager.parseJavaMajorFromVersionString("1.8.0_412"))
        assertEquals(21, runtimeManager.parseJavaMajorFromVersionString("openjdk version \"21.0.4\""))

        val tempDir = File(context.cacheDir, "test_jre_release_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(tempDir, "release").writeText(
                """
                JAVA_VERSION="21.0.4"
                OS_ARCH="aarch64"
                """.trimIndent()
            )
            val parsed = runtimeManager.parseReleaseFile(tempDir)
            assertEquals("21.0.4", parsed["JAVA_VERSION"])
            assertEquals("aarch64", parsed["OS_ARCH"])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun javaRuntime_inspectsElfHeadersAndRejectsIncompleteOrWrongAbi() {
        val tempDir = File(context.cacheDir, "test_jre_elf_${System.nanoTime()}").apply { mkdirs() }
        try {
            val binDir = File(tempDir, "bin").apply { mkdirs() }
            val libServer = File(tempDir, "lib/server").apply { mkdirs() }
            val javaBin = File(binDir, "java")
            val libJvm = File(libServer, "libjvm.so")

            fun makeElf(target: File, machineLow: Int, machineHigh: Int = 0x00) {
                val bytes = ByteArray(64)
                bytes[0] = 0x7F
                bytes[1] = 'E'.code.toByte()
                bytes[2] = 'L'.code.toByte()
                bytes[3] = 'F'.code.toByte()
                bytes[4] = 2 // 64-bit
                bytes[5] = 1 // Little-endian
                bytes[18] = machineLow.toByte()
                bytes[19] = machineHigh.toByte()
                target.writeBytes(bytes)
            }

            // arm64 ELF (e_machine = 0xB7)
            makeElf(javaBin, 0xB7)
            val elfArm64 = runtimeManager.inspectElfBinary(javaBin)
            assertTrue(elfArm64.isValidElf)
            assertTrue(elfArm64.is64Bit)
            assertEquals("arm64-v8a", elfArm64.detectedAbi)

            // Incomplete runtime without libjvm.so -> installed == false
            val missingLibCheck = runtimeManager.verifyRuntimeDirectory(
                dir = tempDir,
                expectedMajor = 21,
                expectedAbi = "arm64-v8a",
                runLiveExecCheck = false
            )
            assertFalse(missingLibCheck.installed)
            assertTrue(missingLibCheck.detail.contains("libjvm.so"))

            // x86_64 libjvm.so (e_machine = 0x3E) on arm64 slot -> architecture mismatch!
            makeElf(libJvm, 0x3E)
            val mismatchCheck = runtimeManager.verifyRuntimeDirectory(
                dir = tempDir,
                expectedMajor = 21,
                expectedAbi = "arm64-v8a",
                runLiveExecCheck = false
            )
            assertTrue(mismatchCheck.installed)
            assertFalse(mismatchCheck.integrityVerified)
            assertEquals("x86_64", mismatchCheck.detectedAbi)
            assertTrue(mismatchCheck.detail.contains("mismatch", ignoreCase = true))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun mojangClient_evaluatesOsArchRulesMergesInheritanceAndParsesAssets() {
        val rules = JSONArray().apply {
            put(JSONObject().put("action", "allow").put("os", JSONObject().put("name", "linux").put("arch", "arm64")))
            put(JSONObject().put("action", "disallow").put("os", JSONObject().put("name", "windows")))
        }
        assertTrue(MojangVersionClient.isRulesAllowed(rules, targetOs = "linux", targetArch = "arm64"))
        assertFalse(MojangVersionClient.isRulesAllowed(rules, targetOs = "windows", targetArch = "arm64"))
        assertFalse(MojangVersionClient.isRulesAllowed(rules, targetOs = "linux", targetArch = "x86_64"))

        val parent = JSONObject(
            """
            {
              "id": "1.21.4",
              "mainClass": "net.minecraft.client.main.Main",
              "assetIndex": { "id": "19", "url": "https://example.com/19.json" },
              "libraries": [
                { "name": "com.mojang:brigadier:1.2.9" }
              ],
              "arguments": {
                "jvm": ["-Xmx2G"],
                "game": ["--username", "${'$'}{auth_player_name}"]
              }
            }
            """.trimIndent()
        )
        val child = JSONObject(
            """
            {
              "id": "fabric-loader-0.16.10-1.21.4",
              "inheritsFrom": "1.21.4",
              "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
              "libraries": [
                { "name": "net.fabricmc:fabric-loader:0.16.10", "url": "https://maven.fabricmc.net/" }
              ],
              "arguments": {
                "jvm": ["-DFabricMcEmu=net.minecraft.client.main.Main"],
                "game": ["--quickPlaySingleplayer"]
              }
            }
            """.trimIndent()
        )

        val merged = MojangVersionClient.mergeVersionJsonObjects(parent, child)
        assertEquals("net.fabricmc.loader.impl.launch.knot.KnotClient", merged.getString("mainClass"))
        val libs = MojangVersionClient.collectLibraryDownloads(merged)
        assertEquals(2, libs.size)
        assertEquals("https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.16.10/fabric-loader-0.16.10.jar", libs[0].url)

        val assetIndexJson = JSONObject(
            """
            {
              "objects": {
                "minecraft/lang/en_us.json": { "hash": "4a1234567890", "size": 2048 }
              }
            }
            """.trimIndent()
        )
        val assets = MojangVersionClient.parseAssetObjects(assetIndexJson)
        assertEquals(1, assets.size)
        assertEquals("4a/4a1234567890", assets.first().relativePath)
        assertEquals("https://resources.minecraft.net/4a/4a1234567890", assets.first().url)
    }

    @Test
    fun iceCoreEngine_buildLaunchPlanReportsRealBlockersWhenFilesAndRuntimeMissing() {
        val engine = IceCoreEngine(context)
        val plan = engine.buildLaunchPlan(
            instanceId = "unit_test_missing",
            instanceName = "Test Instance",
            minecraftVersion = "1.21.4",
            modLoader = ModLoader.FABRIC,
            requestedJavaVersion = 21,
            requestedBackend = GraphicsBackend.MOBILEGLUES,
            requestedGraphicsProfile = GraphicsProfile.BALANCED,
            performanceProfile = PerformanceProfile.BALANCED,
            allocatedRamMb = 2048,
            customJvmArgs = "",
            playerUsername = "TestPlayer",
            playerUuid = "00000000-0000-0000-0000-000000000001",
            hasSodiumOrIris = true,
            loaderVersion = "0.16.10",
            mcAccessToken = "secret_mc_token",
            userType = "msa"
        )

        assertFalse(plan.isReadyToExecute)
        assertTrue(plan.preflightBlockers.any { it.contains("OpenJDK 21") })
        assertTrue(plan.preflightBlockers.any { it.contains("client files are missing") })
        assertTrue(plan.preflightBlockers.any { it.contains("libmobileglues.so") })
        // Secret access token must be redacted in command preview while still present in gameArgs
        assertFalse(plan.commandLinePreview.contains("secret_mc_token"))
        assertTrue(plan.gameArgs.contains("secret_mc_token"))
        assertTrue(plan.gameArgs.contains("msa"))
    }

    @Test
    fun graphicsBackend_probesRendererLibrariesInAppFilesDir() {
        val rendererDir = File(context.filesDir, "ice_renderers/mobileglues").apply { mkdirs() }
        val libFile = File(rendererDir, "libmobileglues.so")
        try {
            libFile.writeBytes(byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))
            val gfx = GraphicsBackendEngine()
            val (found, path, _) = gfx.probeRendererLibraries(context, GraphicsBackend.MOBILEGLUES)
            assertTrue(found)
            assertNotNull(path)
            assertEquals(libFile.absolutePath, path)
        } finally {
            rendererDir.deleteRecursively()
        }
    }
}
