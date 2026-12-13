# ICE Launcher & ICE Core — Clean-Room Modifications & Improvements

ICE Launcher and ICE Core are implemented cleanly from scratch in Kotlin + Jetpack Compose rather than forking or bundling GPL-licensed codebases verbatim. Key architectural improvements over traditional mobile launcher designs include:

1. **Hardware-Aware Graphics Routing (`GraphicsBackendEngine`)**: Actively probes EGL14/GLES extensions and Vulkan capabilities at runtime rather than blindly defaulting to a single translator, preventing Turnip crashes on Mali/PowerVR GPUs and guiding Sodium/Iris users toward MobileGlues.
2. **OS-Headroom-Aware Memory Budgeting (`MemoryBudgetAdvisor`)**: Computes safe heap ranges from real `/proc/meminfo` and `ActivityManager.MemoryInfo` to prevent Android `lmkd` kills caused by over-allocation.
3. **Zero-Broad-Storage Play-Compliant File Management**: Uses app-scoped instance directories combined with Android Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument`/`CreateDocument`) rather than requesting prohibited broad storage permissions.
4. **Encrypted Token Storage**: Microsoft OAuth / Xbox / Minecraft tokens are encrypted using Android Keystore AES-GCM before local persistence and never logged.
5. **Hybrid Deterministic + Gemini AI Crash Diagnostics**: Combines instant local stacktrace classification with Firebase AI Logic (`gemini-4-carbon` high-thinking deep analysis, `gemini-4-neon` screenshot vision inspection, and `gemini-3.5-flash-lite` fast Q&A).
6. **Visual Touch Control Studio + Hardware Input Remapper**: Interactive drag/resize/grid-snap touch layout editor with floating/fixed/dynamic joysticks, tap/hold/double-tap bindings, presets, JSON import/export, and hardware keyboard/mouse/gamepad dead-zone & key remapping.
7. **Cloud Instance & Control Sync**: Authenticated Google Sign-In via Jetpack Credential Manager + Cloud Firestore synchronization for instances, control layouts, saved servers, skins, and diagnostic reports.
