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
| **Space Grotesk / Inter / JetBrains Mono Fonts** | SIL Open Font License 1.1 | Bundled typography in `res/font/` |

## 2. Open-Source Launcher & Graphics Reference Projects Studied
*(No GPL/LGPL source files are copied verbatim into the ICE Launcher APK; license boundaries are strictly respected.)*

| Project | Repository | License | License Notes & Redistribution Boundaries |
|---|---|---|---|
| **MojoLauncher** | `https://github.com/MojoLauncher/MojoLauncher` | **LGPL-3.0** | Derivative of PojavLauncher; bundles MIT/BSD/GPLv2+CPE runtime libraries. Any direct source reuse triggers LGPL-3.0 obligations. |
| **Fold Craft Launcher (FCL)** | `https://github.com/FCL-Team/FoldCraftLauncher` | **GPL-3.0** | Copyleft license; any derivative incorporating FCL source code must be distributed under GPL-3.0. |
| **PojavLauncher** | `https://github.com/PojavLauncherTeam/PojavLauncher` | **LGPL-3.0** | Original mobile JVM/LWJGL launcher architecture; LGPL-3.0 + component licenses. |
| **Amethyst-Android** | `https://github.com/AngelAuraMC/Amethyst-Android` | **LGPL-3.0** | Community continuation of PojavLauncher; LGPL-3.0. |
| **ZalithLauncher2** | `https://github.com/ZalithLauncher/ZalithLauncher2` | **GPL-3.0 (with Section 7(c) terms)** | Strict naming/branding restriction under GPLv3 Section 7(c); prohibits reusing name/marks. |
| **HMCL** | `https://github.com/HMCL-dev/HMCL` | **GPL-3.0 (with additional terms)** | Desktop launcher core architecture reference. |
| **MobileGlues** | `https://github.com/MobileGL-Dev/MobileGlues` | **LGPL-2.1** | OpenGL-over-GLES 3.2 translation layer; depends on SPIRV-Cross (Apache 2.0), glslang, FSR (MIT). |
| **GL4ES** | `https://github.com/ptitSeb/gl4es` | **MIT** | OpenGL 1.x/2.x -> GLES translator. |
| **Mesa 3D / Zink / Turnip** | `https://gitlab.freedesktop.org/mesa/mesa` | **MIT** | OpenGL-over-Vulkan (Zink) & Adreno Vulkan driver (Turnip). |
| **ANGLE** | `https://chromium.googlesource.com/angle/angle` | **BSD-3-Clause** | OpenGL ES -> Vulkan/Metal/D3D translation engine. |
| **LWJGL 3** | `https://github.com/LWJGL/lwjgl3` | **BSD-3-Clause** | Desktop Java graphics/audio/input native bindings. |
| **OpenJDK** | `https://openjdk.org/` | **GPL-2.0 with Classpath Exception** | Java Virtual Machine runtime specification. |
