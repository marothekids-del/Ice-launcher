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

        val (nativeAvailable, detectedPath, expectedLibs) = probeRendererLibraries(context, effectiveBackend)
        val gpuWarning = buildWarning(hardware, effectiveBackend, isLegacyMc, hasSodiumOrIris, gles32Plus)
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
                "GL4ES selected for minimal overhead on ${if (isLegacyMc) "legacy MC $minecraftVersion" else "OpenGL ES 2.0/3.0"}."
            GraphicsBackend.ZINK_TURNIP ->
                "Zink + Turnip selected for Qualcomm Adreno (${hardware.vulkanVersionLabel}) desktop GL-over-Vulkan throughput."
            GraphicsBackend.ANGLE ->
                "ANGLE selected to stabilize shader compilation on ${hardware.gpuRenderer}."
            GraphicsBackend.VIRGL ->
                "VirGL selected for experimental desktop GL compatibility."
            GraphicsBackend.AUTO -> ""
        }

        val envVars = buildEnvironmentVariables(effectiveBackend, hardware, recommendedScale, detectedPath, context)

        return GraphicsRecommendation(
            recommendedBackend = effectiveBackend,
            recommendedProfile = requestedProfile,
            recommendedResolutionPercent = recommendedScale,
            reason = reason,
            compatibilityWarning = warning,
            envVars = envVars,
            isNativeLibAvailable = nativeAvailable,
            detectedNativeLibPath = detectedPath,
            requiredLibraryNames = expectedLibs
        )
    }

    private fun buildWarning(
        hardware: DeviceHardwareSnapshot,
        backend: GraphicsBackend,
        isLegacyMc: Boolean,
        hasSodiumOrIris: Boolean,
        gles32Plus: Boolean
    ): String? {
        return when {
            backend == GraphicsBackend.ZINK_TURNIP && hardware.gpuVendor != GpuVendor.ADRENO ->
                "Warning: Turnip Vulkan drivers only support Qualcomm Adreno GPUs. On ${hardware.gpuRenderer}, switch to MobileGlues to avoid initialization crashes."
            backend == GraphicsBackend.ZINK_TURNIP && !hardware.vulkanSupported ->
                "Warning: Hardware Vulkan support was not detected on this device. Zink + Turnip may fail to initialize."
            backend == GraphicsBackend.GL4ES && hasSodiumOrIris ->
                "Warning: GL4ES does not support modern Sodium/Iris OpenGL 3.3+ shaders. Switch to MobileGlues to prevent black screens or mixin crashes."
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
                vars["LIBGL_ES"] = if (hardware.glesMajorMinor.first >= 3) "3" else "2"
                vars["LIBGL_MIPMAP"] = "3"
                vars["LIBGL_BATCH"] = "1"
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
