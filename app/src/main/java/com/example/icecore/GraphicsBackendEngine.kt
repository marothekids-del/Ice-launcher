package com.example.icecore

import android.content.Context
import java.io.File

/**
 * Selects the highest-FPS & highest-stability graphics translation backend
 * based on probed GPU capabilities, Minecraft version, mod/shader profile,
 * and actually installed native `.so` translation libraries.
 */
class GraphicsBackendEngine {

    fun expectedLibraryNames(backend: GraphicsBackend): List<String> = when (backend) {
        GraphicsBackend.MOBILEGLUES -> listOf("libmobileglues.so", "libMG.so")
        GraphicsBackend.GL4ES -> listOf("libgl4es.so", "libgl4es_114.so", "libgl4es_115.so")
        GraphicsBackend.ZINK_TURNIP -> listOf("libzink_dri.so", "libvulkan_freedreno.so")
        GraphicsBackend.ANGLE -> listOf("libEGL_angle.so", "libGLESv2_angle.so")
        GraphicsBackend.VIRGL -> listOf("libvirgl_test_server.so", "libvtest_wrapper.so")
        GraphicsBackend.AUTO -> emptyList()
    }

    fun probeRendererLibraries(
        context: Context?,
        backend: GraphicsBackend
    ): Triple<Boolean, String?, List<String>> {
        val expected = expectedLibraryNames(backend)
        if (context == null || expected.isEmpty()) {
            return Triple(false, null, expected)
        }
        val searchDirs = buildList {
            context.applicationInfo?.nativeLibraryDir?.let { add(File(it)) }
            add(File(context.filesDir, "ice_renderers/${backend.name.lowercase()}"))
            add(File(context.filesDir, "ice_renderers"))
            add(File(context.filesDir, "ice_runtimes"))
        }.filter { it.exists() && it.isDirectory }

        for (dir in searchDirs) {
            val found = dir.walkTopDown()
                .maxDepth(3)
                .firstOrNull { file ->
                    file.isFile && file.length() > 0L && expected.any { it.equals(file.name, ignoreCase = false) }
                }
            if (found != null) {
                return Triple(true, found.absolutePath, expected)
            }
        }
        return Triple(false, null, expected)
    }

    fun evaluate(
        hardware: DeviceHardwareSnapshot,
        requestedBackend: GraphicsBackend,
        requestedProfile: GraphicsProfile,
        minecraftVersion: String,
        hasSodiumOrIris: Boolean,
        context: Context? = null
    ): GraphicsRecommendation {
        val isLegacyMc = isLegacyMinecraft(minecraftVersion)
        val gles32Plus = hardware.glesMajorMinor.first > 3 ||
            (hardware.glesMajorMinor.first == 3 && hardware.glesMajorMinor.second >= 2)

        val autoBackend = when {
            hasSodiumOrIris && gles32Plus -> GraphicsBackend.MOBILEGLUES
            isLegacyMc -> GraphicsBackend.GL4ES
            hardware.gpuVendor == GpuVendor.ADRENO && hardware.vulkanSupported && requestedProfile == GraphicsProfile.EXPERIMENTAL ->
                GraphicsBackend.ZINK_TURNIP
            gles32Plus -> GraphicsBackend.MOBILEGLUES
            else -> GraphicsBackend.GL4ES
        }

        val effectiveBackend = if (requestedBackend == GraphicsBackend.AUTO) autoBackend else requestedBackend

        val gl4esEval = if (effectiveBackend == GraphicsBackend.GL4ES) {
            evaluateGl4esCompatibility(minecraftVersion, hasSodiumOrIris)
        } else null

        val (nativeAvailable, detectedPath, expectedLibs) = probeRendererLibraries(context, effectiveBackend)
        val gpuWarning = buildWarning(hardware, effectiveBackend, isLegacyMc, hasSodiumOrIris, gles32Plus, gl4esEval)
        val libWarning = if (!nativeAvailable && expectedLibs.isNotEmpty()) {
            "Native translation library (${expectedLibs.joinToString(" or ")}) is not bundled in this APK or ice_renderers/."
        } else null
        val warning = listOfNotNull(gpuWarning, libWarning).joinToString(" ").ifBlank { null }

        val recommendedScale = when {
            hardware.thermalThrottling -> 70
            requestedProfile == GraphicsProfile.PERFORMANCE -> 75
            requestedProfile == GraphicsProfile.COMPATIBILITY -> 80
            hardware.gpuVendor == GpuVendor.MALI -> 80
            else -> 85
        }

        val reason = when (effectiveBackend) {
            GraphicsBackend.MOBILEGLUES ->
                "MobileGlues selected for ${hardware.gpuRenderer} (${hardware.glesVersion}) — best Sodium/Iris and modern MC 1.17+ compatibility."
            GraphicsBackend.GL4ES ->
                "GL4ES (${gl4esEval?.first?.displayName ?: "Checked"}) for MC $minecraftVersion on ${hardware.glesVersion}."
            GraphicsBackend.ZINK_TURNIP ->
                "Zink + Turnip selected for Qualcomm Adreno (${hardware.vulkanVersionLabel}) desktop GL-over-Vulkan throughput."
            GraphicsBackend.ANGLE ->
                "ANGLE selected to stabilize shader compilation on ${hardware.gpuRenderer}."
            GraphicsBackend.VIRGL ->
                "VirGL selected for experimental desktop GL compatibility."
            GraphicsBackend.AUTO -> ""
        }

        val envVars = buildEnvironmentVariables(
            backend = effectiveBackend,
            hardware = hardware,
            minecraftVersion = minecraftVersion,
            scalePercent = recommendedScale,
            detectedNativeLibPath = detectedPath,
            context = context
        )

        return GraphicsRecommendation(
            recommendedBackend = effectiveBackend,
            recommendedProfile = requestedProfile,
            recommendedResolutionPercent = recommendedScale,
            reason = reason,
            compatibilityWarning = warning,
            envVars = envVars,
            isNativeLibAvailable = nativeAvailable,
            detectedNativeLibPath = detectedPath,
            requiredLibraryNames = expectedLibs,
            gl4esCompatibility = gl4esEval?.first,
            gl4esCompatibilityNote = gl4esEval?.second
        )
    }

    /**
     * Explicit GL4ES compatibility matrix across Minecraft versions:
     * - 1.7.10–1.12.2: Full COMPATIBLE (OpenGL 2.1 fixed/light shaders, unless Sodium/Iris installed)
     * - 1.13–1.16.5: COMPATIBLE (OpenGL 2.1/3.0, unless Sodium/Iris installed)
     * - 1.17–1.20.4: CONDITIONAL (requires OpenGL 3.2 Core profile patches; FBO/shader artifacts likely)
     * - 1.20.5+ / 25.x+ or Sodium/Iris: UNSUPPORTED on standard GL4ES (use MobileGlues or Zink+Turnip)
     */
    fun evaluateGl4esCompatibility(
        minecraftVersion: String,
        hasSodiumOrIris: Boolean
    ): Pair<Gl4esCompatibilityTier, String> {
        if (hasSodiumOrIris) {
            return Gl4esCompatibilityTier.UNSUPPORTED to
                "GL4ES does not support Sodium/Iris OpenGL 3.3+ shaders (causes black screens or Mixin crashes). Switch to MobileGlues."
        }
        val (major, minor, patch) = parseMcVersionTuple(minecraftVersion)
        return when {
            major >= 25 || (major == 1 && (minor > 20 || (minor == 20 && patch >= 5))) ->
                Gl4esCompatibilityTier.UNSUPPORTED to
                    "Minecraft $minecraftVersion requires OpenGL 3.2/3.3+ core shaders incompatible with standard GL4ES (select MobileGlues or Zink+Turnip)."
            major == 1 && minor in 17..20 ->
                Gl4esCompatibilityTier.CONDITIONAL to
                    "Minecraft $minecraftVersion uses OpenGL 3.2 Core; GL4ES support is conditional and may exhibit black textures or shader errors."
            major == 1 && minor in 13..16 ->
                Gl4esCompatibilityTier.COMPATIBLE to
                    "Minecraft $minecraftVersion (1.13–1.16.5) is compatible with GL4ES (LIBGL_GL=30 / GLES 3)."
            else ->
                Gl4esCompatibilityTier.COMPATIBLE to
                    "Minecraft $minecraftVersion (<= 1.12.2) uses OpenGL 1.x/2.1 and is fully compatible with GL4ES (MIT)."
        }
    }

    private fun parseMcVersionTuple(version: String): Triple<Int, Int, Int> {
        val clean = version.trim().substringBefore("-")
        val parts = clean.split(".")
        val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return Triple(major, minor, patch)
    }

    private fun buildWarning(
        hardware: DeviceHardwareSnapshot,
        backend: GraphicsBackend,
        isLegacyMc: Boolean,
        hasSodiumOrIris: Boolean,
        gles32Plus: Boolean,
        gl4esEval: Pair<Gl4esCompatibilityTier, String>?
    ): String? {
        return when {
            backend == GraphicsBackend.ZINK_TURNIP && hardware.gpuVendor != GpuVendor.ADRENO ->
                "Warning: Turnip Vulkan drivers only support Qualcomm Adreno GPUs. On ${hardware.gpuRenderer}, switch to MobileGlues to avoid initialization crashes."
            backend == GraphicsBackend.ZINK_TURNIP && !hardware.vulkanSupported ->
                "Warning: Hardware Vulkan support was not detected on this device. Zink + Turnip may fail to initialize."
            backend == GraphicsBackend.GL4ES && gl4esEval != null && gl4esEval.first != Gl4esCompatibilityTier.COMPATIBLE ->
                "Warning: ${gl4esEval.second}"
            backend == GraphicsBackend.MOBILEGLUES && !gles32Plus ->
                "Warning: MobileGlues recommends OpenGL ES 3.2+. Detected ${hardware.glesVersion}; some shaders may fail."
            backend == GraphicsBackend.MOBILEGLUES && isLegacyMc ->
                "Note: For Minecraft <= 1.16.5, GL4ES typically delivers lower overhead than MobileGlues."
            else -> null
        }
    }

    private fun buildEnvironmentVariables(
        backend: GraphicsBackend,
        hardware: DeviceHardwareSnapshot,
        minecraftVersion: String,
        scalePercent: Int,
        detectedNativeLibPath: String?,
        context: Context?
    ): Map<String, String> {
        val vars = linkedMapOf(
            "ICE_CORE_RENDERER" to backend.name,
            "ICE_RESOLUTION_SCALE" to scalePercent.toString(),
            "ICE_GPU_VENDOR" to hardware.gpuVendor.name
        )
        val libSearchPaths = buildList {
            detectedNativeLibPath?.let { File(it).parentFile?.absolutePath }?.let { add(it) }
            context?.applicationInfo?.nativeLibraryDir?.let { add(it) }
        }.distinct()
        if (libSearchPaths.isNotEmpty()) {
            vars["ICE_RENDERER_LD_PATH"] = libSearchPaths.joinToString(":")
        }
        if (detectedNativeLibPath != null) {
            vars["POJAV_RENDERER"] = backend.name.lowercase()
            vars["ICE_RENDERER_LIB"] = detectedNativeLibPath
        }
        when (backend) {
            GraphicsBackend.MOBILEGLUES -> {
                vars["LIBGL_ES"] = "3"
                vars["MG_ENABLE_ANGLE"] = "0"
                vars["MESA_GLSL_CACHE_DISABLE"] = "false"
            }
            GraphicsBackend.GL4ES -> {
                val (major, minor, _) = parseMcVersionTuple(minecraftVersion)
                val targetGl = when {
                    major == 1 && minor <= 12 -> "21"
                    major == 1 && minor <= 16 -> "30"
                    else -> "32"
                }
                vars["LIBGL_ES"] = if (hardware.glesMajorMinor.first >= 3) "3" else "2"
                vars["LIBGL_GL"] = targetGl
                vars["LIBGL_MIPMAP"] = "3"
                vars["LIBGL_BATCH"] = "1"
                if (targetGl == "32") {
                    vars["LIBGL_NOERROR"] = "1"
                }
            }
            GraphicsBackend.ZINK_TURNIP -> {
                vars["GALLIUM_DRIVER"] = "zink"
                vars["MESA_LOADER_DRIVER_OVERRIDE"] = "zink"
                vars["MESA_GL_VERSION_OVERRIDE"] = "4.6"
                vars["MESA_GLSL_VERSION_OVERRIDE"] = "460"
            }
            GraphicsBackend.ANGLE -> {
                vars["LIBGL_ES"] = "3"
                vars["ANGLE_DEFAULT_PLATFORM"] = "vulkan"
            }
            GraphicsBackend.VIRGL -> {
                vars["GALLIUM_DRIVER"] = "virpipe"
                vars["VTEST_WIN"] = "1"
            }
            GraphicsBackend.AUTO -> Unit
        }
        return vars
    }

    fun isLegacyMinecraft(version: String): Boolean {
        val parts = version.split(".")
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
        return minor <= 16
    }
}
