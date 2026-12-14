package com.example.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class IceThemeMode(val displayName: String, val shortLabel: String) {
    OBSIDIAN("Obsidian Violet", "Dark Violet"),
    AMOLED("AMOLED Black", "AMOLED"),
    LIGHT("Clean White", "White"),
    MIDNIGHT("Midnight Slate", "Midnight")
}

enum class IceAccentPreset(
    val displayName: String,
    val primary: Color,
    val bright: Color,
    val deep: Color,
    val deepContainer: Color
) {
    PURPLE(
        displayName = "Lavender",
        primary = Color(0xFF9C78F7),
        bright = Color(0xFFB99EFF),
        deep = Color(0xFF7D57E6),
        deepContainer = Color(0xFF271F45)
    ),
    CYAN(
        displayName = "Ice Blue",
        primary = Color(0xFF38BDF8),
        bright = Color(0xFF7DD3FC),
        deep = Color(0xFF0284C7),
        deepContainer = Color(0xFF102A43)
    ),
    MINT(
        displayName = "Emerald",
        primary = Color(0xFF34D399),
        bright = Color(0xFF6EE7B7),
        deep = Color(0xFF059669),
        deepContainer = Color(0xFF0E2B22)
    ),
    CRIMSON(
        displayName = "Crimson",
        primary = Color(0xFFFB7185),
        bright = Color(0xFFFDA4AF),
        deep = Color(0xFFE11D48),
        deepContainer = Color(0xFF36121D)
    ),
    AMBER(
        displayName = "Amber",
        primary = Color(0xFFFBBF24),
        bright = Color(0xFFFDE68A),
        deep = Color(0xFFD97706),
        deepContainer = Color(0xFF2E2209)
    )
}

@Immutable
data class IcePalette(
    val isLight: Boolean,
    val void: Color,
    val background: Color,
    val surface: Color,
    val glassSurface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val frostBorder: Color,
    val outlineSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentBright: Color,
    val accentDeep: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val glowAccent: Color
)

object IceThemeState {
    private const val PREFS_NAME = "ice_appearance_prefs"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_ACCENT = "accent_preset"
    private const val KEY_AUTO_DOWNLOAD = "auto_download_on_play"
    private const val KEY_COMPACT_CARDS = "compact_cards"
    private const val KEY_ACQUIRE_WAKELOCK = "acquire_wakelock"

    var mode by mutableStateOf(IceThemeMode.OBSIDIAN)
        private set
    var accent by mutableStateOf(IceAccentPreset.PURPLE)
        private set
    var autoDownloadOnPlay by mutableStateOf(true)
        private set
    var compactCards by mutableStateOf(false)
        private set
    var acquireWakeLock by mutableStateOf(true)
        private set
    var palette by mutableStateOf(buildPalette(IceThemeMode.OBSIDIAN, IceAccentPreset.PURPLE))
        private set

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedMode = prefs.getString(KEY_MODE, null)?.let { raw ->
            IceThemeMode.entries.firstOrNull { it.name == raw }
        } ?: IceThemeMode.OBSIDIAN
        val savedAccent = prefs.getString(KEY_ACCENT, null)?.let { raw ->
            IceAccentPreset.entries.firstOrNull { it.name == raw }
        } ?: IceAccentPreset.PURPLE
        autoDownloadOnPlay = prefs.getBoolean(KEY_AUTO_DOWNLOAD, true)
        compactCards = prefs.getBoolean(KEY_COMPACT_CARDS, false)
        acquireWakeLock = prefs.getBoolean(KEY_ACQUIRE_WAKELOCK, true)
        mode = savedMode
        accent = savedAccent
        palette = buildPalette(savedMode, savedAccent)
    }

    fun setThemeMode(context: Context, newMode: IceThemeMode) {
        mode = newMode
        palette = buildPalette(newMode, accent)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, newMode.name).apply()
    }

    fun setAccentPreset(context: Context, newAccent: IceAccentPreset) {
        accent = newAccent
        palette = buildPalette(mode, newAccent)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACCENT, newAccent.name).apply()
    }

    fun setAutoDownload(context: Context, enabled: Boolean) {
        autoDownloadOnPlay = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_DOWNLOAD, enabled).apply()
    }

    fun setCompactCardsMode(context: Context, enabled: Boolean) {
        compactCards = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_COMPACT_CARDS, enabled).apply()
    }

    fun setAcquireWakeLock(context: Context, enabled: Boolean) {
        acquireWakeLock = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACQUIRE_WAKELOCK, enabled).apply()
    }

    private fun buildPalette(mode: IceThemeMode, accent: IceAccentPreset): IcePalette {
        val onAccentColor = when {
            accent == IceAccentPreset.AMBER || accent == IceAccentPreset.MINT -> Color(0xFF0A0812)
            accent == IceAccentPreset.CYAN -> Color(0xFF06131F)
            else -> Color(0xFFFFFFFF)
        }
        return when (mode) {
            IceThemeMode.OBSIDIAN -> IcePalette(
                isLight = false,
                void = Color(0xFF0A0812),
                background = Color(0xFF0E0C18),
                surface = Color(0xFF161324),
                glassSurface = Color(0xE6161324),
                surfaceElevated = Color(0xFF1E1A30),
                surfaceHighest = Color(0xFF282240),
                outline = Color(0xFF2D2745),
                frostBorder = Color(0xFF423963),
                outlineSubtle = Color(0xFF211C33),
                textPrimary = Color(0xFFF3F1FA),
                textSecondary = Color(0xFF9B95B0),
                textMuted = Color(0xFF6B6580),
                accent = accent.primary,
                accentBright = accent.bright,
                accentDeep = accent.deep,
                accentContainer = accent.deepContainer,
                onAccent = onAccentColor,
                glowAccent = accent.primary.copy(alpha = 0.18f)
            )
            IceThemeMode.AMOLED -> IcePalette(
                isLight = false,
                void = Color(0xFF000000),
                background = Color(0xFF050507),
                surface = Color(0xFF0D0D12),
                glassSurface = Color(0xEB0D0D12),
                surfaceElevated = Color(0xFF16161E),
                surfaceHighest = Color(0xFF20202B),
                outline = Color(0xFF24242F),
                frostBorder = Color(0xFF343446),
                outlineSubtle = Color(0xFF17171F),
                textPrimary = Color(0xFFFFFFFF),
                textSecondary = Color(0xFFA1A1B5),
                textMuted = Color(0xFF6B6B7E),
                accent = accent.primary,
                accentBright = accent.bright,
                accentDeep = accent.deep,
                accentContainer = accent.deepContainer,
                onAccent = onAccentColor,
                glowAccent = accent.primary.copy(alpha = 0.18f)
            )
            IceThemeMode.MIDNIGHT -> IcePalette(
                isLight = false,
                void = Color(0xFF070D19),
                background = Color(0xFF0B1324),
                surface = Color(0xFF121C33),
                glassSurface = Color(0xE6121C33),
                surfaceElevated = Color(0xFF192642),
                surfaceHighest = Color(0xFF223254),
                outline = Color(0xFF27385C),
                frostBorder = Color(0xFF384F7E),
                outlineSubtle = Color(0xFF1B2742),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textMuted = Color(0xFF64748B),
                accent = accent.primary,
                accentBright = accent.bright,
                accentDeep = accent.deep,
                accentContainer = accent.deepContainer,
                onAccent = onAccentColor,
                glowAccent = accent.primary.copy(alpha = 0.18f)
            )
            IceThemeMode.LIGHT -> IcePalette(
                isLight = true,
                void = Color(0xFFF4F5FA),
                background = Color(0xFFECEEF6),
                surface = Color(0xFFFFFFFF),
                glassSurface = Color(0xF2FFFFFF),
                surfaceElevated = Color(0xFFE8EBF4),
                surfaceHighest = Color(0xFFDCDEF0),
                outline = Color(0xFFD2D6E6),
                frostBorder = Color(0xFFB8BED6),
                outlineSubtle = Color(0xFFE0E3EF),
                textPrimary = Color(0xFF11131D),
                textSecondary = Color(0xFF525870),
                textMuted = Color(0xFF7B819B),
                accent = accent.deep,
                accentBright = accent.primary,
                accentDeep = accent.deep,
                accentContainer = accent.primary.copy(alpha = 0.16f),
                onAccent = if (accent == IceAccentPreset.AMBER) Color(0xFF11131D) else Color(0xFFFFFFFF),
                glowAccent = accent.deep.copy(alpha = 0.14f)
            )
        }
    }
}

// Reactive color tokens backed by IceThemeState
val IceVoid: Color get() = IceThemeState.palette.void
val IceBackground: Color get() = IceThemeState.palette.background
val IceSurface: Color get() = IceThemeState.palette.surface
val IceGlassSurface: Color get() = IceThemeState.palette.glassSurface
val IceSurfaceElevated: Color get() = IceThemeState.palette.surfaceElevated
val IceSurfaceHighest: Color get() = IceThemeState.palette.surfaceHighest
val IceOutline: Color get() = IceThemeState.palette.outline
val IceFrostBorder: Color get() = IceThemeState.palette.frostBorder
val IceOutlineSubtle: Color get() = IceThemeState.palette.outlineSubtle

val IceCyan: Color get() = IceThemeState.palette.accent
val IceCyanBright: Color get() = IceThemeState.palette.accentBright
val IceGlowCyan: Color get() = IceThemeState.palette.glowAccent
val IceGlacier: Color get() = IceThemeState.palette.accentDeep
val IceDeepBlue: Color get() = IceThemeState.palette.accentContainer
val IceOnAccent: Color get() = IceThemeState.palette.onAccent

val IceMint = Color(0xFF34D399)
val IceMintContainer get() = if (IceThemeState.palette.isLight) Color(0xFFD1FAE5) else Color(0xFF0E2B22)

val IceAmber = Color(0xFFF59E0B)
val IceAmberContainer get() = if (IceThemeState.palette.isLight) Color(0xFFFEF3C7) else Color(0xFF2E2209)

val IceCrimson = Color(0xFFFB7185)
val IceCrimsonContainer get() = if (IceThemeState.palette.isLight) Color(0xFFFFE4E6) else Color(0xFF36121D)

val IceViolet = Color(0xFFA78BFA)
val IceVioletContainer get() = if (IceThemeState.palette.isLight) Color(0xFFEDE9FE) else Color(0xFF271E47)

// Mod Loader Semantic Tokens
val IceLoaderFabric = Color(0xFFB99EFF)
val IceLoaderForge = Color(0xFF60A5FA)
val IceLoaderNeoForge = Color(0xFFFB923C)
val IceLoaderQuilt = Color(0xFFC084FC)
val IceLoaderOptiFine = Color(0xFFF87171)
val IceLoaderVanilla = Color(0xFF34D399)

val IceTextPrimary: Color get() = IceThemeState.palette.textPrimary
val IceTextSecondary: Color get() = IceThemeState.palette.textSecondary
val IceTextMuted: Color get() = IceThemeState.palette.textMuted
