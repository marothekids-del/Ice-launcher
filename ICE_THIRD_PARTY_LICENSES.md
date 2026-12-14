# ICE Launcher — Third-Party Licenses

ICE Launcher and ICE Core are implemented in clean-room Kotlin and Jetpack Compose while referencing architectural patterns from the open-source Android Minecraft Java ecosystem. Below is the complete license inventory of the Android SDK, Jetpack, Firebase, networking libraries, and open-source launcher/graphics reference ecosystems.

## 1. Bundled Project Dependencies
| Library / Component | License | Usage in ICE Launcher |
|---|---|---|
| **AndroidX Core / Lifecycle / Activity / Navigation** | Apache License 2.0 | Native Android architecture & navigation |
| **Jetpack Compose & Material 3** | Apache License 2.0 | Native AMOLED UI & custom Control Studio canvas |
| **Jetpack Credential Manager & GoogleId** | Apache License 2.0 | Google Sign-In authentication |
| **Firebase Android SDK (Auth, Firestore, AI Logic, App Check)** | Apache License 2.0 | Cloud instance sync, authentication, Gemini AI diagnostics |
| **OkHttp / Retrofit / Moshi** | Apache License 2.0 | Mojang Piston Meta, Modrinth API, Microsoft OAuth HTTP clients |
| **Kotlin Coroutines & Kotlin Stdlib** | Apache License 2.0 | Asynchronous I/O, streaming, and process lifecycle |
| **Coil Compose** | Apache License 2.0 | Mod & asset icon loading |
| **Tukaani XZ for Java (`org.tukaani:xz`)** | 0BSD / Public Domain | Pure-Java `.tar.xz` decompression for OpenJDK ARM64 runtimes |
| **Space Grotesk / Inter / JetBrains Mono Fonts** | SIL Open Font License 1.1 | Bundled typography in `res/font/` |

## 2. Open-Source Launcher, Bridge & Graphics Components

| Project | Repository | License | License Impact & Integration Boundary |
|---|---|---|---|
| **Millida Launcher Mobile** | `https://github.com/millida/launcher-mobile` | **GPL-3.0-only** | Architectural reference & bridge/runtime structure; imposes **GPL-3.0-only** source distribution obligations upon derived APKs. Millida trademarks/branding excluded. |
| **PojavLauncher & `jre_lwjgl3glfw`** | `https://github.com/PojavLauncherTeam/PojavLauncher` | **GPL-3.0** + **zlib** (`GLFW`) + **BSD-3-Clause** (`LWJGL`) | Mobile OpenJDK lifecycle, `CallbackBridge` input/window design, and `glfw_stub` compatibility architecture. |
| **Pojav Android OpenJDK Builds** | `https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch` | **GPL-2.0-only with Classpath Exception** | On-demand ARM64 JRE 8/17/21 `.tar.xz` runtime archives downloaded per version requirements (`filesDir/ice_runtimes/`), never bundled inside the APK. |
| **GL4ES** | `https://github.com/ptitSeb/gl4es` | **MIT License** | Primary Phase 1 OpenGL-to-GLES translator (compatible with GPL-3.0; version compatibility matrix enforced). |
| **FlameLauncher-Android / SDL3** | `https://github.com/FlameLaunchers` | **AGPL-3.0** *(FlameLauncher-SDL3 not publicly found)* | **Explicitly excluded** to avoid AGPL-3.0 network-copyleft propagation. |
| **MojoLauncher / FCL / Amethyst / Zalith2 / HMCL** | Upstream GitHub repositories | **LGPL-3.0 / GPL-3.0** | Compatibility & architecture research attributions only; Zalith2 Section 7(c) branding marks avoided. |
| **MobileGlues / Mesa Zink / Turnip / ANGLE** | Upstream open-source projects | **LGPL-2.1 / MIT / BSD-3-Clause** | Optional graphics backend specifications evaluated in `GraphicsBackendEngine`. |

## 3. GPL-3.0 Distribution Obligations Summary
1. Whenever compiled binaries (APK) incorporating GPL-3.0-only components are distributed, the full corresponding source code of ICE Launcher and its modifications must be provided under **GPL-3.0-only**.
2. All upstream copyright notices and license texts (`MIT`, `BSD-3-Clause`, `zlib`, `Apache-2.0`, `GPLv2+CE`) must remain intact in `LICENSE` and `ICE_THIRD_PARTY_LICENSES.md`.
3. Runtime `.tar.xz` / `.so` downloads are verified by hash/ELF checks and target direct sideload / GitHub Releases distribution; Google Play Store builds must bundle native binaries cleanly inside `jniLibs/arm64-v8a/` without runtime Dynamic Code Loading.

