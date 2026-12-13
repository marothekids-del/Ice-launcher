# ICE Launcher — Compatibility & Real-World Issue Research

This document catalogs verified compatibility, performance, graphics, runtime, and Android platform issues discovered across open-source Minecraft Java Android launchers (**MojoLauncher**, **Fold Craft Launcher**, **PojavLauncher**, **Amethyst-Android**, **ZalithLauncher / ZalithLauncher2**, and **MobileGlues**). Every entry documents the original project context, technical root cause, verified mitigation, limitations on Android, and how **ICE Core** addresses it.

---

## 1. Graphics Rendering & GPU Compatibility Issues

### 1.1 Sodium 0.5+ / 0.6+ Startup Crashes & Black Screens on GL4ES
- **Affected Projects**: PojavLauncher, MojoLauncher, Fold Craft Launcher
- **Reference Sources**:
  - `https://github.com/PojavLauncherTeam/PojavLauncher` (Issues & Renderer docs)
  - `https://github.com/MobileGL-Dev/MobileGlues`
- **Affected Versions**: Minecraft 1.20.x – 1.21.x with Sodium / Iris
- **Technical Cause**: Sodium relies on OpenGL 3.3+ / 4.5 features (including DSA/ARB extensions, shader precision rules, and multi-draw/instanced buffer semantics). Traditional `gl4es` translates OpenGL 1.x–2.1 subsets to OpenGL ES 2.0/3.0 and lacks full modern shader translation and GL 3.3+ core semantics, leading to `GL_INVALID_OPERATION`, mixin context creation errors, or black world rendering.
- **Verified Solutions**:
  1. Route modern Minecraft (1.17+) and Sodium/Iris setups to **MobileGlues** (on GLES 3.2 devices) or **Zink + Turnip** (on supported Adreno Vulkan devices).
  2. Disable problematic context creation mixins (`mixin.workarounds.context_creation=false` in `sodium-mixins.properties` when running under Android GL wrappers).
- **Android Limitations**: Turnip requires Qualcomm Adreno hardware with compatible Vulkan 1.1+ support; Mali and PowerVR GPUs cannot use Turnip and must rely on MobileGlues (GLES 3.0/3.2) or ANGLE.
- **ICE Core Solution**: `GraphicsBackendEngine` probes live EGL14/GLES extensions (`GL_VENDOR`, `GL_RENDERER`, `GL_VERSION`) and `PackageManager.FEATURE_VULKAN_HARDWARE_VERSION` before launch. It blocks selecting Zink+Turnip on Mali/PowerVR GPUs and automatically selects `MOBILEGLUES` for GLES 3.2+ or `GL4ES` for legacy MC <1.17.

### 1.2 Turnip / VulkanMod `IllegalStateException: Failed to find a suitable GPU` / Missing `VK_KHR_dynamic_rendering`
- **Affected Projects**: PojavLauncher, Fold Craft Launcher (`FCLDriverPlugin`)
- **Reference Sources**:
  - `https://github.com/FCL-Team/FoldCraftLauncher`
  - `https://github.com/PojavLauncherTeam/PojavLauncher`
- **Affected Versions**: Minecraft 1.20.4 – 1.21.x with Zink or VulkanMod
- **Technical Cause**: Forcing Mesa Turnip (`libvulkan_freedreno.so`) on non-Adreno GPUs (ARM Mali, Imagination PowerVR, Samsung Xclipse) or older Adreno 5xx chips lacking `VK_KHR_dynamic_rendering` / Vulkan 1.1+ causes immediate initialization aborts.
- **Verified Solution**: Gate Turnip/Zink selection behind explicit GPU vendor detection (`Adreno` family check) and Vulkan hardware feature level inspection; fall back to MobileGlues or ANGLE.
- **ICE Core Solution**: Pre-flight capability gate in `DeviceCapabilityDetector` + `CrashDiagnosisEngine` detects `VK_KHR_dynamic_rendering` / `Failed to find a suitable GPU` and offers one-tap switching to `MOBILEGLUES` or `ANGLE`.

### 1.3 Mali GPU Single-Digit FPS and Black Screen with Zink / Alternate Surface Rendering
- **Affected Projects**: PojavLauncher, MojoLauncher, Fold Craft Launcher
- **Reference Sources**:
  - `https://github.com/PojavLauncherTeam/PojavLauncher`
  - `https://github.com/MojoLauncher/MojoLauncher`
- **Affected Versions**: Android 11–15 on MediaTek Dimensity / Helio & Exynos Mali GPUs (e.g., Mali-G52, G57, G615)
- **Technical Cause**: Mali drivers often exhibit poor performance or synchronization faults under OpenGL-over-Vulkan (Zink) and specific `EGLSurface` buffer swapping modes ("Alternate Surface Rendering").
- **Verified Solution**: Prefer native OpenGL ES translation (`MobileGlues` or `GL4ES`) over `Zink` on Mali GPUs; disable alternate surface rendering; reduce render resolution scale to 75%–80%.
- **ICE Core Solution**: `GraphicsBackendEngine` classifies Mali GPUs under the `Balanced` / `Compatibility` profile with `MOBILEGLUES` (or `GL4ES` for legacy versions) and defaults resolution scale to 80% on mid/low-tier Mali devices.

---

## 2. JVM, Java Runtime & Memory Issues

### 2.1 Java Version Mismatch Exit Codes (`UnsupportedClassVersionError` / Instant Exit)
- **Affected Projects**: PojavLauncher, MojoLauncher, Fold Craft Launcher, ZalithLauncher
- **Reference Sources**:
  - `https://github.com/MojoLauncher/MojoLauncher`
  - `https://github.com/FCL-Team/FoldCraftLauncher`
- **Affected Versions**:
  - MC <= 1.16.5 (requires Java 8)
  - MC 1.17 – 1.20.4 (requires Java 17)
  - MC 1.20.5+ / 1.21+ (requires Java 21)
- **Technical Cause**: Launching modern Minecraft class files (bytecode major version 65 for Java 21) on Java 8/17 throws `java.lang.UnsupportedClassVersionError`, while launching legacy Forge 1.12.2 on Java 17/21 breaks due to module system encapsulation (`URLClassLoader` casts).
- **ICE Core Solution**: `JavaRuntimeManager` maps every version's `javaVersion.majorVersion` from Mojang's version JSON (with deterministic fallback rules) and validates runtime compatibility prior to process launch.

### 2.2 Android `OutOfMemoryError` & LMK (Low Memory Killer) Process Termination
- **Affected Projects**: PojavLauncher, MojoLauncher, Fold Craft Launcher
- **Reference Sources**:
  - `https://github.com/PojavLauncherTeam/PojavLauncher`
- **Affected Versions**: 4GB–8GB RAM Android devices
- **Technical Cause**: Users frequently allocate 6GB+ JVM heap (`-Xmx`) on 8GB devices. Because Android's kernel, SurfaceFlinger, GPU driver allocations (outside JVM heap), and launcher UI require 2.5–3.5GB of headroom, Android's `lmkd` terminates the game process with `SIGKILL` (Exit Code 137 / silent crash).
- **Verified Solution**: Cap recommended `-Xmx` to ~45%–55% of total physical RAM (leaving >= 2.2GB for Android OS + native GPU memory), avoid aggressive `ZGC` flags on unsupported kernels, and tune `G1GC` pause targets conservatively (`-XX:+UseG1GC -XX:MaxGCPauseMillis=30`).
- **ICE Core Solution**: `MemoryBudgetAdvisor` computes safe min/recommended/max heap bounds dynamically from `/proc/meminfo` and `ActivityManager.MemoryInfo` and warns before launching with unsafe heap sizes.

### 2.3 JNA / Native Library `SIGSEGV` & `UnsatisfiedLinkError` on Android 14/15
- **Affected Projects**: PojavLauncher, MojoLauncher, ZalithLauncher
- **Reference Sources**:
  - `https://github.com/PojavLauncherTeam/PojavLauncher`
  - `https://github.com/ZalithLauncher/ZalithLauncher2`
- **Affected Versions**: Android 14 (API 34) & Android 15 (API 35)
- **Technical Cause**:
  1. Android 10–15 enforces strict `W^X` (Write-XOR-Execute) SELinux restrictions preventing `execve` or `mmap(PROT_WRITE|PROT_EXEC)` from writable app data directories on targets >= API 29 unless properly packaged or mapped.
  2. Version mismatches between desktop JNA (`libjnidispatch.so`) bundled in Minecraft/OSHI and Android Bionic libc ABI cause `Signal 11 (SIGSEGV)` or `UnsatisfiedLinkError`.
  3. Scoped storage restrictions block legacy `/sdcard/games/PojavLauncher` direct path access without proper SAF / app-scoped storage (`getExternalFilesDir` / `filesDir`).
- **ICE Core Solution**:
  - Strict Play-compliant app-scoped instance storage (`filesDir/ice_instances/`) with SAF (`OpenDocument` / `CreateDocument`) import/export — zero broad `READ_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE` usage.
  - Explicit `TMPDIR`, `HOME`, and library path diagnostics in `IceCoreEngine` and crash classification for `SIGSEGV` / `UnsatisfiedLinkError`.

---

## 3. LWJGL, Input & Audio Issues

### 3.1 LWJGL3 `NoSuchMethodError` / `STB` Symbol Mismatches
- **Affected Projects**: MojoLauncher, PojavLauncher
- **Reference Sources**: `https://github.com/MojoLauncher/MojoLauncher`
- **Technical Cause**: Replacing desktop LWJGL native binaries with Android-patched `liblwjgl.so` / `libglfw.so` requires exact API parity with the Java-side LWJGL JAR version declared in the Minecraft version manifest (e.g., LWJGL 3.3.1 vs 3.3.3).
- **ICE Core Solution**: `CompatibilityDatabase` tracks LWJGL version ranges per MC version and flags mismatched library overrides in crash diagnostics.

### 3.2 Touch vs. Hardware Mouse Capture & Controller Dead-Zone Drift
- **Affected Projects**: Fold Craft Launcher, PojavLauncher, ZalithLauncher
- **Reference Sources**:
  - `https://github.com/FCL-Team/FoldCraftLauncher`
  - `https://github.com/ZalithLauncher/ZalithLauncher2`
- **Technical Cause**: Analog sticks on Bluetooth/USB controllers (Xbox, DualSense, Backbone) emit micro-jitter (`0.02..0.08`) around center, causing continuous camera drift; additionally, Android `View.requestPointerCapture()` requires focus and API 26+ handling to deliver relative deltas (`AXIS_RELATIVE_X`/`Y`) instead of absolute screen coordinates.
- **ICE Core Solution**: `InputBridge` implements configurable radial dead-zone filtering, sensitivity curves, and Android `InputDevice` capability inspection for keyboards, mice, and gamepads.
