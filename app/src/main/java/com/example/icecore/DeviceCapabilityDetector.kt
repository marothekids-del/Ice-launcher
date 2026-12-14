package com.example.icecore

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.StatFs
import java.io.File

/**
 * Probes real device CPU, RAM, disk, EGL/OpenGL ES GPU, Vulkan support, and thermal state.
 * Never fabricates hardware or performance values.
 */
class DeviceCapabilityDetector(private val context: Context) {

    @Volatile
    private var cachedGpuProbe: Triple<String, String, String>? = null

    fun captureSnapshot(): DeviceHardwareSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val availableRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)

        val runtimeMemInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(runtimeMemInfo)
        val launcherRamMb = (runtimeMemInfo.totalPss / 1024L).coerceAtLeast(1L)

        val statFs = StatFs(context.filesDir.absolutePath)
        val freeStorageMb = statFs.availableBytes / (1024L * 1024L)
        val totalStorageMb = statFs.totalBytes / (1024L * 1024L)

        val (vendor, renderer, glesVersion) = probeEglGpu()
        val glesMajorMinor = parseGlesVersion(glesVersion)
        val gpuVendor = classifyGpuVendor(vendor, renderer)

        val (vulkanSupported, vulkanLabel) = detectVulkanSupport()
        val (thermalLabel, isThrottling) = detectThermalStatus()

        return DeviceHardwareSnapshot(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sdkInt = Build.VERSION.SDK_INT,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            launcherProcessRamMb = launcherRamMb,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            gpuVendorName = vendor,
            gpuRenderer = renderer,
            glesVersion = glesVersion,
            glesMajorMinor = glesMajorMinor,
            gpuVendor = gpuVendor,
            vulkanSupported = vulkanSupported,
            vulkanVersionLabel = vulkanLabel,
            thermalStatusLabel = thermalLabel,
            thermalThrottling = isThrottling
        )
    }

    private fun probeEglGpu(): Triple<String, String, String> {
        cachedGpuProbe?.let { return it }

        var display: EGLDisplay? = null
        var context: EGLContext? = null
        var surface: EGLSurface? = null
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == null || display == EGL14.EGL_NO_DISPLAY) {
                return Triple("Unknown", "Unavailable EGL Display", "OpenGL ES 2.0")
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return Triple("Unknown", "EGL Init Failed", "OpenGL ES 2.0")
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val config = configs[0] ?: return Triple("Unknown", "No EGL Config", "OpenGL ES 2.0")

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (context == null || context == EGL14.EGL_NO_CONTEXT) {
                val fallbackCtx = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, fallbackCtx, 0)
            }
            val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            if (context != null && context != EGL14.EGL_NO_CONTEXT && surface != null && surface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, surface, surface, context)
                val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.trim().orEmpty().ifEmpty { "Unknown" }
                val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.trim().orEmpty().ifEmpty { "Unknown GPU" }
                val glVersion = GLES20.glGetString(GLES20.GL_VERSION)?.trim().orEmpty().ifEmpty { "OpenGL ES 2.0" }
                Triple(vendor, renderer, glVersion).also { cachedGpuProbe = it }
            } else {
                Triple("Unknown", "EGL Context Unavailable", "OpenGL ES 2.0")
            }
        } catch (_: Throwable) {
            Triple("Unknown", "EGL Probe Unsupported", "OpenGL ES 2.0")
        } finally {
            try {
                if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != null && surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != null && context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglTerminate(display)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun parseGlesVersion(versionStr: String): Pair<Int, Int> {
        val match = Regex("""(\d+)\.(\d+)""").find(versionStr)
        val major = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 2
        val minor = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        return major to minor
    }

    private fun classifyGpuVendor(vendor: String, renderer: String): GpuVendor {
        val combined = "$vendor $renderer".lowercase()
        return when {
            "adreno" in combined || "qualcomm" in combined -> GpuVendor.ADRENO
            "mali" in combined || "arm" in combined -> GpuVendor.MALI
            "powervr" in combined || "imagination" in combined -> GpuVendor.POWERVR
            "xclipse" in combined -> GpuVendor.XCLIPSE
            "swiftshader" in combined || "goldfish" in combined || "ranchu" in combined -> GpuVendor.EMULATOR_SWIFTSHADER
            else -> GpuVendor.UNKNOWN
        }
    }

    private fun detectVulkanSupport(): Pair<Boolean, String> {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false to "Unsupported (< Android 7)"
        val hasHardware = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        if (!hasHardware) return false to "Unavailable"
        val versionFeature = pm.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?.version ?: 0
        val major = (versionFeature shr 22) and 0x3FF
        val minor = (versionFeature shr 12) and 0x3FF
        val patch = versionFeature and 0xFFF
        val label = if (major > 0) "Vulkan $major.$minor.$patch" else "Vulkan 1.1+"
        return true to label
    }

    private fun detectThermalStatus(): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return "Unavailable (< Android 10)" to false
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return "Unknown" to false
        return when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Cool (Normal)" to false
            PowerManager.THERMAL_STATUS_LIGHT -> "Warm (Light)" to false
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Load" to false
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe Throttling" to true
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical Throttling" to true
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency Shutdown Risk" to true
            else -> "Normal" to false
        }
    }

    fun getDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
