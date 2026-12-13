# ICE Core — Compatibility Matrix

| Minecraft Version Range | Required Java | Recommended Renderer (Adreno) | Recommended Renderer (Mali) | Known Caveats |
|---|---|---|---|---|
| **1.21.x** | Java 21 | MobileGlues (or Zink+Turnip w/ VK 1.1+) | MobileGlues (GLES 3.2) | Sodium 0.6+ requires GLES 3.2+ or Zink; GL4ES unsupported for shaders. |
| **1.20.5 – 1.20.6** | Java 21 | MobileGlues / ANGLE | MobileGlues | Java 17 throws `UnsupportedClassVersionError` (class file 65). |
| **1.18 – 1.20.4** | Java 17 | MobileGlues / Zink+Turnip | MobileGlues / GL4ES (Vanilla) | Iris shaders require MobileGlues or Zink+Turnip; avoid Zink on Mali. |
| **1.17 – 1.17.1** | Java 17 | MobileGlues / GL4ES | GL4ES / MobileGlues | Transitional OpenGL 3.2 core profile requirement. |
| **1.13 – 1.16.5** | Java 8 | GL4ES / MobileGlues | GL4ES | Java 17+ breaks legacy Forge mod loaders (`URLClassLoader`). |
| **1.7.10 – 1.12.2** | Java 8 | GL4ES | GL4ES | Best performance with 1.5GB–2.5GB heap and G1GC. |

## Graphics Backend Tradeoffs
- **MobileGlues (LGPL-2.1)**: Best overall balance for MC 1.17–1.21+ with Sodium & Iris across both Adreno and Mali devices supporting OpenGL ES 3.2.
- **Zink + Turnip (MIT)**: High peak FPS on Qualcomm Adreno 6xx/7xx with Vulkan 1.1+ (`VK_KHR_dynamic_rendering`), unsupported on Mali/PowerVR.
- **GL4ES (MIT)**: Lowest overhead and highest compatibility for MC <= 1.16.5; not suitable for modern Sodium/Iris pipelines.
- **ANGLE (BSD-3-Clause)**: Useful fallback when vendor GLES drivers exhibit shader compilation glitches or black screens.
- **VirGL (MIT)**: Experimental compatibility fallback only.
