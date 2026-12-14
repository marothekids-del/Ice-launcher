package com.example.icecore

/**
 * Deterministic 10-category crash & compatibility classifier grounded in real
 * MojoLauncher, Fold Craft Launcher, PojavLauncher, and MobileGlues issue patterns.
 */
class CrashDiagnosisEngine {

    fun diagnose(
        logs: String,
        minecraftVersion: String,
        javaVersion: Int,
        backend: GraphicsBackend,
        allocatedRamMb: Int,
        hardware: DeviceHardwareSnapshot
    ): CrashDiagnosis {
        val lower = logs.lowercase()

        return when {
            "is not installed in ice runtimes" in lower || "runtime incomplete" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.RUNTIME_INCOMPATIBILITY,
                    headline = "OpenJDK $javaVersion Runtime Missing or Incomplete",
                    rootCause = "Minecraft $minecraftVersion requires a verified OpenJDK $javaVersion (${hardware.primaryAbi}) installation with bin/java and libjvm.so.",
                    repairSteps = listOf(
                        "Open Settings > Java Runtimes.",
                        "Import a compatible ${hardware.primaryAbi} OpenJDK $javaVersion .zip or .tar.gz archive via local storage."
                    ),
                    suggestedJavaVersion = javaVersion
                )
            }

            "architecture mismatch" in lower || "elf" in lower && "mismatch" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.ANDROID_COMPATIBILITY,
                    headline = "Java Runtime CPU Architecture Mismatch",
                    rootCause = "The imported OpenJDK binary ABI does not match this device (${hardware.primaryAbi}).",
                    repairSteps = listOf(
                        "Remove the incompatible runtime in Settings > Java Runtimes.",
                        "Import an ${hardware.primaryAbi} / aarch64 OpenJDK build."
                    ),
                    suggestedJavaVersion = javaVersion
                )
            }

            "native translation library" in lower || "native graphics translation library" in lower || "not bundled in this apk" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.MISSING_LIBRARY,
                    headline = "Native GLES Translation Library Missing (.so)",
                    rootCause = "Desktop OpenGL -> OpenGL ES translation (${backend.displayName}) requires compiled Android native .so binaries that are not bundled in this APK or ice_renderers/.",
                    repairSteps = listOf(
                        "Bundle compiled Android ${hardware.primaryAbi} renderer libraries (e.g. libmobileglues.so or libgl4es.so) and LWJGL native bridges in jniLibs/ or ice_renderers/.",
                        "Alternatively switch renderer only after matching .so binaries are present."
                    ),
                    suggestedBackend = backend
                )
            }

            "client files are not downloaded yet" in lower || "client files are missing" in lower || "asset object" in lower || "library/client jars missing" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.CORRUPTED_INSTALLATION,
                    headline = "Incomplete Minecraft Installation or Assets",
                    rootCause = "Minecraft $minecraftVersion JARs, libraries, or asset objects are missing locally.",
                    repairSteps = listOf(
                        "Connect to the internet and tap Install / Repair on Home or Library to download all Mojang artifacts and assets."
                    )
                )
            }

            "unsupportedclassversionerror" in lower || "class file version 65" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.RUNTIME_INCOMPATIBILITY,
                    headline = "Java Runtime Version Too Old",
                    rootCause = "Minecraft $minecraftVersion requires Java 21 bytecode support, but Java $javaVersion was used.",
                    repairSteps = listOf(
                        "Switch instance Java runtime to OpenJDK 21.",
                        "Re-verify runtime integrity in Settings > Java Runtimes."
                    ),
                    suggestedJavaVersion = 21
                )
            }

            "failed to find a suitable gpu" in lower || "vk_khr_dynamic_rendering" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.GRAPHICS_FAILURE,
                    headline = "Turnip / Vulkan Driver Incompatible",
                    rootCause = "Zink + Turnip requires a supported Qualcomm Adreno GPU with Vulkan 1.1+ and VK_KHR_dynamic_rendering. Detected ${hardware.gpuRenderer}.",
                    repairSteps = listOf(
                        "Switch Graphics Backend from Zink + Turnip to MobileGlues.",
                        "Set Graphics Profile to Balanced (80-85% scale)."
                    ),
                    suggestedBackend = GraphicsBackend.MOBILEGLUES
                )
            }

            ("sodium" in lower || "iris" in lower) && (backend == GraphicsBackend.GL4ES || "gl_invalid_operation" in lower || "context_creation" in lower) -> {
                CrashDiagnosis(
                    category = CrashCategory.GRAPHICS_FAILURE,
                    headline = "Sodium / Iris Incompatible with GL4ES",
                    rootCause = "Sodium and Iris require OpenGL 3.3+ shaders and buffer semantics that GL4ES does not expose cleanly.",
                    repairSteps = listOf(
                        "Switch Graphics Backend to MobileGlues (recommended) or ANGLE.",
                        "Add mixin.workarounds.context_creation=false to config/sodium-mixins.properties if using Sodium 0.5+."
                    ),
                    suggestedBackend = GraphicsBackend.MOBILEGLUES
                )
            }

            "outofmemoryerror" in lower || "exit code 137" in lower || "java heap space" in lower -> {
                val safeTarget = (hardware.totalRamMb.toInt() * 0.45).toInt().coerceIn(1024, 3072)
                CrashDiagnosis(
                    category = CrashCategory.MEMORY_PROBLEM,
                    headline = "Memory Exhaustion or Android LMK Kill",
                    rootCause = "Either JVM heap (${allocatedRamMb}MB) ran out of object space or over-allocation starved Android OS causing SIGKILL (137).",
                    repairSteps = listOf(
                        "Set JVM Heap to balanced target (~${safeTarget}MB) preserving OS headroom.",
                        "Install FerriteCore and Sodium to reduce mod memory footprint."
                    ),
                    suggestedRamMb = safeTarget
                )
            }

            "unsatisfiedlinkerror" in lower || "libjnidispatch" in lower || "nosuchmethoderror" in lower && "lwjgl" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.MISSING_LIBRARY,
                    headline = "LWJGL / JNA Native Bridge Mismatch",
                    rootCause = "Desktop JNA or LWJGL native library version mismatches the Android Bionic/ARM64 ABI (${hardware.primaryAbi}).",
                    repairSteps = listOf(
                        "Repair the Minecraft version in Library to re-verify libraries.",
                        "Ensure an ${hardware.primaryAbi} Java runtime is selected."
                    )
                )
            }

            "modresolutionexception" in lower || "missing or unsupported" in lower || "requires version" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.MISSING_DEPENDENCY,
                    headline = "Missing Mod Dependency",
                    rootCause = "One or more installed mods require a library mod (e.g., Fabric API, Cloth Config, Architectury) that is missing or wrong version.",
                    repairSteps = listOf(
                        "Open Mods > Installed to inspect missing dependencies.",
                        "Disable the offending mod or install the matching dependency version."
                    )
                )
            }

            "mixinapplyerror" in lower || "duplicate mod" in lower || "conflict" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.MOD_CONFLICT,
                    headline = "Mod Conflict or Mixin Injection Failure",
                    rootCause = "Two or more mods attempted incompatible Mixin injections or share duplicate mod IDs.",
                    repairSteps = listOf(
                        "Check Mods > Compatibility Alerts for duplicate mod JARs.",
                        "Temporarily disable recently added mods and re-test."
                    )
                )
            }

            "sigsegv" in lower || "signal 11" in lower || "w^x" in lower || "permission denied" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.ANDROID_COMPATIBILITY,
                    headline = "Android Native / W^X Execution Fault",
                    rootCause = "A native library or JIT memory mapping triggered a segmentation fault or Android W^X SELinux restriction.",
                    repairSteps = listOf(
                        "Avoid custom unsafe JVM flags.",
                        "Switch Graphics Backend to MobileGlues or Compatibility profile."
                    ),
                    suggestedBackend = GraphicsBackend.MOBILEGLUES
                )
            }

            "zipexception" in lower || "checksum" in lower || "sha-1" in lower -> {
                CrashDiagnosis(
                    category = CrashCategory.CORRUPTED_INSTALLATION,
                    headline = "Corrupted Game Archive or Library",
                    rootCause = "A downloaded JAR or ZIP asset failed integrity verification or was truncated.",
                    repairSteps = listOf(
                        "Open Library and tap Repair Instance to re-verify SHA-1 checksums."
                    )
                )
            }

            else -> {
                CrashDiagnosis(
                    category = CrashCategory.UNKNOWN,
                    headline = "Unclassified Runtime Exit",
                    rootCause = "No known signature matched automatically. Use Deep Crash Log Analyzer in Diagnostics for full stacktrace inspection.",
                    repairSteps = listOf(
                        "Open Diagnostics > Deep Crash Log Analyzer to inspect the full stacktrace.",
                        "Verify Java runtime ($javaVersion) and Graphics Backend (${backend.displayName})."
                    )
                )
            }
        }
    }
}
