package com.example.icecore

enum class ModLoader(val displayName: String) {
    VANILLA("Vanilla"),
    OPTIFINE("OptiFine"),
    FABRIC("Fabric"),
    FORGE("Forge"),
    NEOFORGE("NeoForge"),
    QUILT("Quilt");

    companion object {
        fun fromString(raw: String): ModLoader =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VANILLA
    }
}

enum class GraphicsBackend(
    val displayName: String,
    val license: String,
    val shortSummary: String
) {
    AUTO("Auto (ICE Smart Select)", "ICE Core", "Selects optimal backend from GPU & MC version"),
    MOBILEGLUES("MobileGlues (GLES 3.2+)", "LGPL-2.1", "Best overall for 1.17+ Sodium & Iris shaders"),
    GL4ES("GL4ES (OpenGL 1.x/2.x)", "MIT", "Lowest overhead for MC <= 1.16.5 & lightweight packs"),
    ZINK_TURNIP("Zink + Turnip (Vulkan)", "MIT", "High peak FPS on Snapdragon Adreno w/ Vulkan 1.1+"),
    ANGLE("ANGLE (GLES-on-Vulkan)", "BSD-3-Clause", "High stability fallback for Adreno driver glitches"),
    VIRGL("VirGL (Experimental)", "MIT", "Desktop GL bridge for edge-case compatibility");

    companion object {
        fun fromString(raw: String): GraphicsBackend =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class GraphicsProfile(val displayName: String, val defaultScalePercent: Int) {
    COMPATIBILITY("Compatibility", 80),
    BALANCED("Balanced", 85),
    PERFORMANCE("Performance", 75),
    EXPERIMENTAL("Experimental", 100);

    companion object {
        fun fromString(raw: String): GraphicsProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class PerformanceProfile(val displayName: String, val description: String) {
    ULTRA_LIGHTWEIGHT("Ultra Lightweight", "Minimal RAM & conservative GC for 3-4GB devices"),
    BALANCED("Balanced", "Stable frame times and OS headroom for 6-8GB devices"),
    PERFORMANCE("Performance", "Max practical FPS, aggressive G1GC tuning & 75-85% scale"),
    CUSTOM("Custom", "User-tuned heap, GC flags, and render scale");

    companion object {
        fun fromString(raw: String): PerformanceProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class GpuVendor {
    ADRENO,
    MALI,
    POWERVR,
    XCLIPSE,
    EMULATOR_SWIFTSHADER,
    UNKNOWN
}

data class DeviceHardwareSnapshot(
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val launcherProcessRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val gpuVendorName: String,
    val gpuRenderer: String,
    val glesVersion: String,
    val glesMajorMinor: Pair<Int, Int>,
    val gpuVendor: GpuVendor,
    val vulkanSupported: Boolean,
    val vulkanVersionLabel: String,
    val thermalStatusLabel: String,
    val thermalThrottling: Boolean
)

data class MemoryBudgetPlan(
    val minHeapMb: Int,
    val recommendedHeapMb: Int,
    val maxSafeHeapMb: Int,
    val osHeadroomMb: Int,
    val recommendedJvmArgs: String,
    val warningMessage: String?
)

enum class Gl4esCompatibilityTier(val displayName: String) {
    COMPATIBLE("Compatible"),
    CONDITIONAL("Conditional"),
    UNSUPPORTED("Unsupported")
}

data class GraphicsRecommendation(
    val recommendedBackend: GraphicsBackend,
    val recommendedProfile: GraphicsProfile,
    val recommendedResolutionPercent: Int,
    val reason: String,
    val compatibilityWarning: String?,
    val envVars: Map<String, String>,
    val isNativeLibAvailable: Boolean = false,
    val detectedNativeLibPath: String? = null,
    val requiredLibraryNames: List<String> = emptyList(),
    val gl4esCompatibility: Gl4esCompatibilityTier? = null,
    val gl4esCompatibilityNote: String? = null
)

data class JavaRuntimeInfo(
    val majorVersion: Int,
    val label: String,
    val abi: String,
    val directoryPath: String,
    val installed: Boolean,
    val integrityVerified: Boolean,
    val sourceNote: String,
    val isCustomImported: Boolean = false,
    val detectedMajorVersion: Int? = null,
    val detectedArch: String = "",
    val executableVerified: Boolean = false,
    val verificationDetail: String = "",
    val licenseNote: String = "OpenJDK (GPLv2 + Classpath Exception) — user-supplied ARM64 build"
)

enum class CrashCategory(val displayName: String) {
    JVM_FAILURE("JVM Failure"),
    GRAPHICS_FAILURE("Graphics / Driver Failure"),
    MISSING_LIBRARY("Missing Native Library"),
    MOD_CONFLICT("Mod Conflict / Mixin"),
    MISSING_DEPENDENCY("Missing Mod Dependency"),
    MEMORY_PROBLEM("Memory / LMK Kill"),
    RUNTIME_INCOMPATIBILITY("Java Runtime Mismatch"),
    STORAGE_PERMISSION("Scoped Storage Error"),
    CORRUPTED_INSTALLATION("Corrupted Game Files"),
    ANDROID_COMPATIBILITY("Android ABI / W^X Fault"),
    UNKNOWN("Unclassified Error")
}

data class CrashDiagnosis(
    val category: CrashCategory,
    val headline: String,
    val rootCause: String,
    val repairSteps: List<String>,
    val suggestedBackend: GraphicsBackend? = null,
    val suggestedJavaVersion: Int? = null,
    val suggestedRamMb: Int? = null
)

data class LaunchPlan(
    val instanceId: String,
    val instanceName: String,
    val minecraftVersion: String,
    val modLoader: ModLoader,
    val javaVersion: Int,
    val effectiveBackend: GraphicsBackend,
    val allocatedRamMb: Int,
    val jvmArgs: List<String>,
    val environment: Map<String, String>,
    val gameDirPath: String,
    val commandLinePreview: String,
    val preflightBlockers: List<String>,
    val warnings: List<String>,
    val mainClass: String = "net.minecraft.client.main.Main",
    val classpathJars: List<String> = emptyList(),
    val nativesDirPath: String = "",
    val assetsRootPath: String = "",
    val assetsIndexId: String = "",
    val gameArgs: List<String> = emptyList(),
    val resolvedVersionChain: List<String> = emptyList(),
    val javaBinaryPath: String? = null,
    val isReadyToExecute: Boolean = false
)

sealed interface ProcessSessionState {
    data object Idle : ProcessSessionState
    data class Preparing(val step: String, val progress: Float) : ProcessSessionState
    data class Running(
        val instanceName: String,
        val minecraftVersion: String,
        val backend: GraphicsBackend,
        val startedAtMs: Long,
        val logLines: List<String>,
        val activeProcessAlive: Boolean = true
    ) : ProcessSessionState
    data class Exited(
        val instanceName: String,
        val exitCode: Int,
        val logLines: List<String>,
        val diagnosis: CrashDiagnosis?
    ) : ProcessSessionState
}
