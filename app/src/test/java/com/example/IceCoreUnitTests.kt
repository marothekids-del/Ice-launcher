package com.example

import com.example.features.controls.ControlPreset
import com.example.features.controls.TouchControlCodec
import com.example.icecore.CrashCategory
import com.example.icecore.CrashDiagnosisEngine
import com.example.icecore.DeviceHardwareSnapshot
import com.example.icecore.GpuVendor
import com.example.icecore.GraphicsBackend
import com.example.icecore.GraphicsBackendEngine
import com.example.icecore.GraphicsProfile
import com.example.icecore.MemoryBudgetAdvisor
import com.example.icecore.PerformanceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IceCoreUnitTests {

    private fun adrenoHardware(totalRamMb: Long = 8192L, availableRamMb: Long = 3400L) =
        DeviceHardwareSnapshot(
            deviceModel = "Test Adreno Device",
            androidVersion = "14",
            sdkInt = 34,
            primaryAbi = "arm64-v8a",
            supportedAbis = listOf("arm64-v8a"),
            cpuCores = 8,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            launcherProcessRamMb = 96L,
            freeStorageMb = 16000L,
            totalStorageMb = 64000L,
            gpuVendorName = "Qualcomm",
            gpuRenderer = "Adreno (TM) 740",
            glesVersion = "OpenGL ES 3.2",
            glesMajorMinor = 3 to 2,
            gpuVendor = GpuVendor.ADRENO,
            vulkanSupported = true,
            vulkanVersionLabel = "Vulkan 1.3",
            thermalStatusLabel = "Normal",
            thermalThrottling = false
        )

    private fun maliHardware() = adrenoHardware().copy(
        deviceModel = "Test Mali Device",
        gpuVendorName = "ARM",
        gpuRenderer = "Mali-G715",
        gpuVendor = GpuVendor.MALI
    )

    @Test
    fun graphicsBackend_autoSelectsMobileGluesForModernSodium() {
        val engine = GraphicsBackendEngine()
        val rec = engine.evaluate(
            hardware = adrenoHardware(),
            requestedBackend = GraphicsBackend.AUTO,
            requestedProfile = GraphicsProfile.BALANCED,
            minecraftVersion = "1.21.4",
            hasSodiumOrIris = true
        )
        assertEquals(GraphicsBackend.MOBILEGLUES, rec.recommendedBackend)
    }

    @Test
    fun graphicsBackend_autoSelectsGl4esForLegacy1122() {
        val engine = GraphicsBackendEngine()
        val rec = engine.evaluate(
            hardware = adrenoHardware(),
            requestedBackend = GraphicsBackend.AUTO,
            requestedProfile = GraphicsProfile.BALANCED,
            minecraftVersion = "1.12.2",
            hasSodiumOrIris = false
        )
        assertEquals(GraphicsBackend.GL4ES, rec.recommendedBackend)
    }

    @Test
    fun graphicsBackend_warnsWhenTurnipSelectedOnMali() {
        val engine = GraphicsBackendEngine()
        val rec = engine.evaluate(
            hardware = maliHardware(),
            requestedBackend = GraphicsBackend.ZINK_TURNIP,
            requestedProfile = GraphicsProfile.PERFORMANCE,
            minecraftVersion = "1.21.4",
            hasSodiumOrIris = false
        )
        assertNotNull(rec.compatibilityWarning)
        assertTrue(rec.compatibilityWarning!!.contains("Adreno"))
    }

    @Test
    fun memoryBudget_respectsOsHeadroomAndFlagsHighHeap() {
        val advisor = MemoryBudgetAdvisor()
        val plan = advisor.calculatePlan(
            hardware = adrenoHardware(totalRamMb = 4096L, availableRamMb = 1500L),
            profile = PerformanceProfile.BALANCED,
            requestedRamMb = 3600
        )
        assertEquals(1600, plan.osHeadroomMb)
        assertEquals(2496, plan.maxSafeHeapMb)
        assertNotNull(plan.warningMessage)
        assertTrue(plan.recommendedJvmArgs.contains("-XX:+UseG1GC"))
    }

    @Test
    fun crashDiagnosis_classifiesJavaMismatchAndOom() {
        val engine = CrashDiagnosisEngine()
        val hw = adrenoHardware()

        val javaErr = engine.diagnose(
            logs = "java.lang.UnsupportedClassVersionError: net/minecraft/client/main/Main has been compiled by a more recent version of the Java Runtime (class file version 65.0)",
            minecraftVersion = "1.21.4",
            javaVersion = 17,
            backend = GraphicsBackend.MOBILEGLUES,
            allocatedRamMb = 2048,
            hardware = hw
        )
        assertEquals(CrashCategory.RUNTIME_INCOMPATIBILITY, javaErr.category)
        assertEquals(21, javaErr.suggestedJavaVersion)

        val oomErr = engine.diagnose(
            logs = "java.lang.OutOfMemoryError: Java heap space",
            minecraftVersion = "1.21.4",
            javaVersion = 21,
            backend = GraphicsBackend.MOBILEGLUES,
            allocatedRamMb = 1024,
            hardware = hw
        )
        assertEquals(CrashCategory.MEMORY_PROBLEM, oomErr.category)

        val missingRuntimeErr = engine.diagnose(
            logs = "[BLOCKER] OpenJDK 21 (arm64-v8a) is not installed in ICE Runtimes.",
            minecraftVersion = "1.21.11",
            javaVersion = 21,
            backend = GraphicsBackend.MOBILEGLUES,
            allocatedRamMb = 2048,
            hardware = hw
        )
        assertEquals(CrashCategory.RUNTIME_INCOMPATIBILITY, missingRuntimeErr.category)
        assertEquals(21, missingRuntimeErr.suggestedJavaVersion)
    }

    @Test
    fun touchControlCodec_presetsAndMirroringWork() {
        val original = TouchControlCodec.presetButtons(ControlPreset.PVP, leftHanded = false)
        assertTrue(original.isNotEmpty())

        val mirrored = TouchControlCodec.presetButtons(ControlPreset.PVP, leftHanded = true)
        assertEquals(original.size, mirrored.size)
        assertEquals(1f - original.first().xFraction, mirrored.first().xFraction, 0.001f)
    }

    @Test
    fun skinCanvas_supportsDrawingUndoRedoAndFloodFill() {
        val canvas = com.example.features.skins.SkinCanvasState()
        val initialPixel = canvas.getPixel(8, 8)
        canvas.applyPointTool(
            x = 8,
            y = 8,
            tool = com.example.features.skins.SkinTool.PENCIL,
            colorArgb = 0xFF38BDF8.toInt(),
            mirrorX = false
        )
        assertEquals(0xFF38BDF8.toInt(), canvas.getPixel(8, 8))
        assertTrue(canvas.canUndo)
        canvas.undo()
        assertEquals(initialPixel, canvas.getPixel(8, 8))
        assertTrue(canvas.canRedo)
        canvas.redo()
        assertEquals(0xFF38BDF8.toInt(), canvas.getPixel(8, 8))
    }

    @Test
    fun offlineAccount_validatesUsernameAndGeneratesDeterministicUuid() {
        assertTrue(com.example.core.local.IceLocalRepository.isValidOfflineUsername("Steve_ICE"))
        assertTrue(com.example.core.local.IceLocalRepository.isValidOfflineUsername("Notch"))
        org.junit.Assert.assertFalse(com.example.core.local.IceLocalRepository.isValidOfflineUsername("ab"))
        org.junit.Assert.assertFalse(com.example.core.local.IceLocalRepository.isValidOfflineUsername("Invalid Name!"))
        org.junit.Assert.assertFalse(com.example.core.local.IceLocalRepository.isValidOfflineUsername("ThisUsernameIsWayTooLong"))

        val uuidA = com.example.core.local.IceLocalRepository.offlineUuidFor("Steve_ICE")
        val uuidB = com.example.core.local.IceLocalRepository.offlineUuidFor("Steve_ICE")
        assertEquals(uuidA, uuidB)
        assertEquals(36, uuidA.length)
    }

    @Test
    fun modLoader_supportsOptiFineAndSuggestedBuilds() {
        val loader = com.example.icecore.ModLoader.fromString("OPTIFINE")
        assertEquals(com.example.icecore.ModLoader.OPTIFINE, loader)
        assertEquals("OptiFine", loader.displayName)
        val client = com.example.icecore.ModrinthClient()
        assertEquals("HD_U_J3", client.suggestedOptiFineVersion("1.21.4"))
    }

    @Test
    fun microsoftAuth_buildsValidLiveAuthorizeUrl() {
        val url = com.example.features.accounts.MicrosoftAuthManager.buildLiveAuthorizeUrl()
        assertTrue(url.startsWith("https://login.live.com/oauth20_authorize.srf"))
        assertTrue(url.contains("client_id=00000000402b5328"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("oauth20_desktop.srf"))
        assertTrue(url.contains("XboxLive") || url.contains("xboxlive.com"))
    }

    @Test
    fun skinCanvas_supportsDragStrokesMirroringAndPresets() {
        val canvas = com.example.features.skins.SkinCanvasState()
        canvas.loadPreset(com.example.features.skins.SkinPresetStyle.FROST_KNIGHT)
        canvas.beginStroke()
        canvas.applyStrokePixel(
            x = 9,
            y = 10,
            erase = false,
            colorArgb = 0xFF2DD4BF.toInt(),
            mirrorX = true,
            regionWidth = 8,
            regionOriginX = 8
        )
        assertEquals(0xFF2DD4BF.toInt(), canvas.getPixel(9, 10))
        // Mirrored pixel inside 8..15 for x=9 is 8 + (7 - 1) = 14
        assertEquals(0xFF2DD4BF.toInt(), canvas.getPixel(14, 10))
        assertTrue(canvas.canUndo)
        canvas.undo()
        assertTrue(canvas.canRedo)
    }

    @Test
    fun iceCoreEngine_substituteLaunchTokens_replacesAllVariables() {
        val template = listOf(
            "--username", "\${auth_player_name}",
            "--assetsDir", "\${assets_root}",
            "--assetIndex", "\${assets_index_name}",
            "--accessToken", "\${auth_access_token}",
            "--userType", "\${user_type}"
        )
        val resolved = com.example.icecore.IceCoreEngine.substituteLaunchTokens(
            template,
            mapOf(
                "auth_player_name" to "Alex_MC",
                "assets_root" to "/data/assets",
                "assets_index_name" to "17",
                "auth_access_token" to "tok_abc",
                "user_type" to "msa"
            )
        )
        assertEquals(
            listOf("--username", "Alex_MC", "--assetsDir", "/data/assets", "--assetIndex", "17", "--accessToken", "tok_abc", "--userType", "msa"),
            resolved
        )
    }

    @Test
    fun mojangClient_formatsMavenCoordinatesAndAssetPaths() {
        assertEquals(
            "com/mojang/brigadier/1.2.9/brigadier-1.2.9.jar",
            com.example.icecore.MojangVersionClient.mavenCoordinatesToPath("com.mojang:brigadier:1.2.9")
        )
        assertEquals(
            "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar",
            com.example.icecore.MojangVersionClient.mavenCoordinatesToPath("org.lwjgl:lwjgl:3.3.3:natives-linux")
        )
        assertEquals(
            "ab/abcdef123456",
            com.example.icecore.MojangVersionClient.formatAssetRelativePath("abcdef123456")
        )
    }

    @Test
    fun touchInputBridge_translatesJoystickAndCustomBindings() {
        val bridge = com.example.features.controls.TouchInputBridge(deadZone = 0.2f, lookSensitivity = 2.0f)
        // Within deadzone -> no events
        val dead = bridge.updateJoystickVector(0.1f, -0.1f)
        assertTrue(dead.isEmpty())

        // Push stick forward -> emits FORWARD DOWN (KEYCODE_W = 51)
        val pressed = bridge.updateJoystickVector(0f, -0.9f)
        assertEquals(1, pressed.size)
        assertEquals("W DOWN", pressed.first().label)
        assertTrue(pressed.first().isDown)
        assertEquals(51, pressed.first().androidKeyCode)

        // Return to center -> emits FORWARD UP
        val released = bridge.updateJoystickVector(0f, 0f)
        assertEquals(1, released.size)
        assertEquals("W UP", released.first().label)
        org.junit.Assert.assertFalse(released.first().isDown)

        // Remap JUMP to custom keyCode 99 and verify dispatchAction uses remap
        bridge.updateBindings(
            listOf(
                com.example.features.controls.HardwareKeyBinding(
                    action = com.example.features.controls.ControlActionType.JUMP,
                    androidKeyCode = 99,
                    keyLabel = "CUSTOM_JUMP"
                )
            )
        )
        val customJump = bridge.dispatchAction(com.example.features.controls.ControlActionType.JUMP, isDown = true)
        assertEquals(99, customJump.androidKeyCode)
    }

    @Test
    fun graphicsBackend_reportsUnbundledNativeLibrariesHonestlyWithoutContext() {
        val engine = GraphicsBackendEngine()
        val rec = engine.evaluate(
            hardware = adrenoHardware(),
            requestedBackend = GraphicsBackend.MOBILEGLUES,
            requestedProfile = GraphicsProfile.BALANCED,
            minecraftVersion = "1.21.4",
            hasSodiumOrIris = true,
            context = null
        )
        org.junit.Assert.assertFalse(rec.isNativeLibAvailable)
        assertTrue(rec.requiredLibraryNames.contains("libmobileglues.so"))
        assertNotNull(rec.compatibilityWarning)
        assertTrue(rec.compatibilityWarning!!.contains("libmobileglues.so"))
    }

    @Test
    fun gl4esCompatibilityMatrix_evaluatesAllVersionTiersAndSodium() {
        val engine = GraphicsBackendEngine()
        val hw = adrenoHardware()

        val tier112 = engine.evaluate(hw, GraphicsBackend.GL4ES, GraphicsProfile.BALANCED, "1.12.2", false)
        assertEquals(com.example.icecore.Gl4esCompatibilityTier.COMPATIBLE, tier112.gl4esCompatibility)
        assertEquals("21", tier112.envVars["LIBGL_GL"])

        val tier116 = engine.evaluate(hw, GraphicsBackend.GL4ES, GraphicsProfile.BALANCED, "1.16.5", false)
        assertEquals(com.example.icecore.Gl4esCompatibilityTier.COMPATIBLE, tier116.gl4esCompatibility)
        assertEquals("30", tier116.envVars["LIBGL_GL"])

        val tier119 = engine.evaluate(hw, GraphicsBackend.GL4ES, GraphicsProfile.BALANCED, "1.19.4", false)
        assertEquals(com.example.icecore.Gl4esCompatibilityTier.CONDITIONAL, tier119.gl4esCompatibility)
        assertEquals("32", tier119.envVars["LIBGL_GL"])
        assertEquals("1", tier119.envVars["LIBGL_NOERROR"])

        val tier121 = engine.evaluate(hw, GraphicsBackend.GL4ES, GraphicsProfile.BALANCED, "1.21.4", false)
        assertEquals(com.example.icecore.Gl4esCompatibilityTier.UNSUPPORTED, tier121.gl4esCompatibility)
        assertNotNull(tier121.gl4esCompatibilityNote)

        val sodiumOnLegacy = engine.evaluate(hw, GraphicsBackend.GL4ES, GraphicsProfile.BALANCED, "1.16.5", true)
        assertEquals(com.example.icecore.Gl4esCompatibilityTier.UNSUPPORTED, sodiumOnLegacy.gl4esCompatibility)
    }
}
