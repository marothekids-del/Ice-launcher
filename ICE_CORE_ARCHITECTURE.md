# ICE Core — Independent Execution Engine Architecture

- **Engine Name**: ICE Core
- **Engine Version**: `1.0.0-native`
- **Package Namespace**: `com.example.icecore`

## 1. Design Philosophy

ICE Core is designed as a modular, independently versioned execution engine separating **Android Native Launcher UI** (Jetpack Compose / Material 3) from **Minecraft Java Environment Management, Pre-Flight Verification, Graphics Backend Selection, Input Bridging, and Crash Intelligence**.

Unlike monolithic launchers that couple UI state directly to file paths and hardcoded JVM flags, ICE Core enforces strict boundaries:

```
Android Native UI (Jetpack Compose + ViewModels)
   │
   ▼
ICE Core Facade (com.example.icecore.IceCoreEngine)
   ├── DeviceCapabilityDetector (CPU ABI, RAM, EGL/GLES GPU, Vulkan, Thermal)
   ├── MemoryBudgetAdvisor (Safe JVM Heap & GC Profile Calculator)
   ├── JavaRuntimeManager (Java 8 / 17 / 21 / 25 Registry & Integrity Checks)
   ├── MinecraftVersionRepository (Mojang Piston Meta v2 + SHA-1 Asset/Lib Resolver)
   ├── ModLoaderResolver (Fabric / Quilt / Forge / NeoForge + Modrinth API v2)
   ├── GraphicsBackendEngine (MobileGlues / GL4ES / Zink+Turnip / ANGLE / VirGL)
   ├── InputBridge (Touch Control Studio Layouts + Keyboard/Mouse/Gamepad Mapper)
   ├── ProcessLifecycleManager (Isolated Instance Launch, Log Stream, Safe Shutdown)
   └── CrashDiagnosisEngine (Deterministic Stacktrace Classifier + Gemini AI Escalation)
```

## 2. Core Modules

### 2.1 DeviceCapabilityDetector
- Reads real hardware telemetry via Android SDK & OpenGL ES (`EGL14` + `GLES20`):
  - Supported ABIs (`Build.SUPPORTED_ABIS`)
  - Physical core count (`Runtime.getRuntime().availableProcessors()`)
  - Memory stats (`ActivityManager.MemoryInfo` + `/proc/meminfo`)
  - GPU Vendor, Renderer, GLES version string (EGL offscreen pbuffer context probe)
  - Vulkan hardware feature level (`PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL` & `VERSION`)
  - Thermal state (`PowerManager.currentThermalStatus` on API 29+)
  - Available internal storage (`StatFs`)

### 2.2 GraphicsBackendEngine
Evaluates `(GPU Vendor, GLES Version, Vulkan Support, Minecraft Version, Mod Loader/Shaders)` to recommend the highest-stability / highest-FPS backend:
- **MobileGlues (`MOBILEGLUES`)**: Recommended for MC 1.17+ and Sodium/Iris on GLES 3.2+ devices (Adreno & Mali).
- **Zink + Turnip (`ZINK_TURNIP`)**: Available for Qualcomm Adreno devices with verified Vulkan 1.1+ hardware support.
- **ANGLE (`ANGLE`)**: OpenGL ES-over-Vulkan compatibility fallback for Adreno driver quirks.
- **GL4ES (`GL4ES`)**: Fast lightweight GL 1.x–2.1 -> GLES translation for MC <= 1.16.5.
- **VirGL (`VIRGL`)**: Experimental desktop-GL bridge for legacy edge cases.

### 2.3 MemoryBudgetAdvisor
Prevents `lmkd` crashes by reserving OS + native GPU driver headroom:
- `Ultra Lightweight`: ~35% of total RAM (min 768 MB, max 2048 MB)
- `Balanced`: ~45% of total RAM (min 1024 MB, max 3072 MB)
- `Performance`: ~55% of total RAM (min 1536 MB, max 4608 MB)
- `Custom`: User-controlled with real-time low-memory safety warnings.

### 2.4 ProcessLifecycleManager & Google Play Compliance
- Manages isolated game instance directories under app-scoped `filesDir/ice_instances/<instanceId>/` (`mods/`, `config/`, `resourcepacks/`, `shaderpacks/`, `saves/`, `screenshots/`, `logs/`).
- Builds deterministic JVM launch plans (classpath, asset index, `-Xms`/`-Xmx`, GC flags, renderer environment variables, `--username`, `--version`, `--gameDir`, `--assetsDir`, `--assetIndex`, `--uuid`, `--accessToken`, `--userType`).
- Captures real stdout/stderr logs in bounded ring buffers (avoiding OOM from unbounded log growth) and triggers `CrashDiagnosisEngine` on non-zero exit codes.
- Adheres strictly to Google Play System Integrity rules (no downloading/executing unbundled `.dex`/`.so`/executable binaries from external servers).

### 2.5 CrashDiagnosisEngine
- Deterministic pattern matcher covering 10 failure categories:
  1. `JVM_FAILURE` (`UnsupportedClassVersionError`, `NoClassDefFoundError`)
  2. `GRAPHICS_FAILURE` (`GL_INVALID_OPERATION`, `Failed to find a suitable GPU`, EGL context loss)
  3. `MISSING_LIBRARY` (`UnsatisfiedLinkError`, LWJGL/JNA mismatch)
  4. `MOD_CONFLICT` (Mixin apply failed, duplicate mod IDs)
  5. `MISSING_DEPENDENCY` (Fabric/Forge missing required mod version)
  6. `MEMORY_PROBLEM` (`OutOfMemoryError`, Exit Code 137 / LMK)
  7. `RUNTIME_INCOMPATIBILITY` (Wrong Java 8/17/21 for MC version)
  8. `STORAGE_PERMISSION` (`AccessDeniedException`, read-only filesystem)
  9. `CORRUPTED_INSTALLATION` (`ZipException`, SHA-1 mismatch)
  10. `ANDROID_COMPATIBILITY` (`SIGSEGV`, W^X restriction)
- Pairs deterministic diagnosis with Firebase AI Logic (`gemini-4-carbon` high-thinking analysis for deep stacktraces, `gemini-4-neon` for crash screenshot inspection, `gemini-3.5-flash-lite` for fast compatibility Q&A).
