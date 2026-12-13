# ICE Core — Changelog

## v1.0.0 (2026-12-13)
### Added
- **ICE Core Facade (`IceCoreEngine`)**: Independent versioned core (`1.0.0-native`) decoupling launcher UI from runtime management, instance provisioning, graphics selection, and diagnostics.
- **Real Hardware Telemetry (`DeviceCapabilityDetector`)**: EGL14/GLES20 GPU vendor/renderer probing, `/proc/meminfo` & `ActivityManager` RAM inspection, Vulkan feature detection, CPU ABI/core counting, thermal state reading, and `StatFs` disk telemetry.
- **Smart Graphics Backend Selector (`GraphicsBackendEngine`)**: Automatic hardware-aware routing between MobileGlues, GL4ES, Zink+Turnip, ANGLE, and VirGL with Compatibility, Balanced, Performance, and Experimental profiles.
- **Memory Budget Advisor (`MemoryBudgetAdvisor`)**: Safe OS-headroom-preserving JVM heap calculation and G1GC argument generation.
- **Mojang Piston Meta v2 Client**: Real download & SHA-1 verification pipeline for official Minecraft releases/snapshots, version JSONs, libraries, and asset indexes.
- **Modrinth API v2 & Loader Metadata**: Real mod/modpack/shader/resource-pack search, dependency inspection, `.mrpack` manifest parsing, and Fabric/Quilt/Forge/NeoForge version support.
- **Crash Diagnosis Engine**: 10-category deterministic log analyzer backed by `CompatibilityDatabase` and Firebase AI Logic (`gemini-4-carbon`, `gemini-4-neon`, `gemini-3.5-flash-lite`).
- **Real Server List Ping (SLP)**: Direct TCP Minecraft Java server status & latency pinger.
