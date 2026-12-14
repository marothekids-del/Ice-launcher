package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.AccountType
import com.example.core.local.GameInstance
import com.example.core.service.IceWakeLockService
import com.example.icecore.GraphicsBackend
import com.example.icecore.GraphicsProfile
import com.example.icecore.IceCoreEngine
import com.example.icecore.PerformanceProfile
import com.example.ui.components.IceAvatarBadge
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceToggleSwitch
import com.example.ui.theme.IceAccentPreset
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCrimsonContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceSurfaceHighest
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceThemeMode
import com.example.ui.theme.IceThemeState
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: IceLauncherViewModel,
    onOpenAccountsAndSkins: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {}
) {
    val context = LocalContext.current
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val runtimes by viewModel.javaRuntimes.collectAsStateWithLifecycle()
    val runtimeDownloadProgress by viewModel.runtimeDownloadProgress.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()

    val userProfile = (profileState as? UiState.Success)?.data
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance = remember(instances, userProfile) {
        instances.firstOrNull { it.id == userProfile?.activeInstanceId } ?: instances.firstOrNull()
    }

    val globalBackend = GraphicsBackend.fromString(
        activeInstance?.graphicsBackend ?: userProfile?.preferredGraphicsBackend ?: "AUTO"
    )
    val globalProfile = PerformanceProfile.fromString(userProfile?.activePerformanceProfile ?: "BALANCED")

    var advancedJdkExpanded by remember { mutableStateOf(false) }
    var rendererExpanded by remember { mutableStateOf(false) }
    var pendingRuntimeMajor by remember { mutableIntStateOf(21) }

    val runtimeZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importJavaRuntime(pendingRuntimeMajor, uri)
        }
    }

    val wakeLockRunning by IceWakeLockService.isWakeLockActive.collectAsStateWithLifecycle()
    val wakeNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        IceThemeState.setAcquireWakeLock(context, true)
        IceWakeLockService.start(context)
    }

    val memPlan = remember(hardware, globalProfile) {
        viewModel.iceCore.memoryAdvisor.calculatePlan(hardware, globalProfile)
    }

    val maxSafeRam = memPlan.maxSafeHeapMb.coerceAtLeast(2048)
    var ramSliderMb by remember(activeInstance?.id, activeInstance?.allocatedRamMb) {
        mutableFloatStateOf(
            (activeInstance?.allocatedRamMb ?: memPlan.recommendedHeapMb.toLong())
                .toFloat()
                .coerceIn(512f, maxSafeRam.toFloat())
        )
    }
    var scaleSliderPct by remember(activeInstance?.id, activeInstance?.resolutionScalePercent) {
        mutableFloatStateOf(
            (activeInstance?.resolutionScalePercent ?: 85L)
                .toFloat()
                .coerceIn(50f, 100f)
        )
    }
    var jvmArgsDraft by remember(activeInstance?.id, activeInstance?.jvmArgs) {
        mutableStateOf(activeInstance?.jvmArgs ?: memPlan.recommendedJvmArgs)
    }

    LaunchedEffect(activeInstance?.allocatedRamMb) {
        activeInstance?.let {
            ramSliderMb = it.allocatedRamMb.toFloat().coerceIn(512f, maxSafeRam.toFloat())
        }
    }

    val ramUsedFraction = if (hardware.totalRamMb > 0) {
        1f - (hardware.availableRamMb.toFloat() / hardware.totalRamMb.toFloat())
    } else 0.5f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary
                    )
                    Text(
                        text = "Appearance, RAM & Engine · ${hardware.deviceModel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IceAvatarBadge(
                    username = activeAccount?.username ?: userProfile?.displayName ?: "Player",
                    onClick = onOpenAccountsAndSkins
                )
            }
        }

        // 2. APPEARANCE & THEME CUSTOMIZATION
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "APPEARANCE & THEMES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextSecondary
                )
                IcePanelCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = IceCyan, modifier = Modifier.size(19.dp))
                            Text("Theme Surface", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IceThemeMode.entries.forEach { themeOption ->
                                val selected = IceThemeState.mode == themeOption
                                val previewBg = when (themeOption) {
                                    IceThemeMode.OBSIDIAN -> Color(0xFF0E0C18)
                                    IceThemeMode.AMOLED -> Color(0xFF000000)
                                    IceThemeMode.LIGHT -> Color(0xFFFFFFFF)
                                    IceThemeMode.MIDNIGHT -> Color(0xFF0B1324)
                                }
                                val previewText = if (themeOption == IceThemeMode.LIGHT) Color(0xFF11131D) else Color(0xFFF3F1FA)

                                Surface(
                                    onClick = { IceThemeState.setThemeMode(context, themeOption) },
                                    color = if (selected) IceDeepBlue else IceSurfaceElevated,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) IceCyan else IceOutline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_mode_${themeOption.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(previewBg)
                                                .border(1.5.dp, if (selected) IceCyan else IceOutline, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected ${themeOption.displayName}",
                                                    tint = IceCyan,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(previewText.copy(alpha = 0.55f))
                                                )
                                            }
                                        }
                                        Text(
                                            text = themeOption.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) IceCyan else IceTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = IceOutlineSubtle)

                        Text("Accent Color", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IceAccentPreset.entries.forEach { preset ->
                                val selected = IceThemeState.accent == preset
                                val swatchColor = if (IceThemeState.mode == IceThemeMode.LIGHT) preset.deep else preset.primary
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { IceThemeState.setAccentPreset(context, preset) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("accent_preset_${preset.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) IceTextPrimary else IceOutline,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = preset.displayName,
                                                tint = IceOnAccent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) IceCyan else IceTextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = IceOutlineSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Auto-download Minecraft on Play", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                Text(
                                    text = "Automatically fetch missing game files when launching",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary
                                )
                            }
                            IceToggleSwitch(
                                checked = IceThemeState.autoDownloadOnPlay,
                                onCheckedChange = { IceThemeState.setAutoDownload(context, it) },
                                modifier = Modifier.testTag("toggle_auto_download_play")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Compact Library Cards", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                Text(
                                    text = "Show tighter spacing in the Installed versions list",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary
                                )
                            }
                            IceToggleSwitch(
                                checked = IceThemeState.compactCards,
                                onCheckedChange = { IceThemeState.setCompactCardsMode(context, it) },
                                modifier = Modifier.testTag("toggle_compact_cards")
                            )
                        }

                        HorizontalDivider(color = IceOutlineSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Acquire WakeLock", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                    IceStatusBadge(
                                        label = if (wakeLockRunning) "Active" else "Off",
                                        color = if (wakeLockRunning) IceMint else IceTextSecondary,
                                        containerColor = if (wakeLockRunning) IceMintContainer else IceSurfaceElevated
                                    )
                                }
                                Text(
                                    text = "Keep app awake in background until you tap Exit in notifications",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary
                                )
                            }
                            IceToggleSwitch(
                                checked = IceThemeState.acquireWakeLock,
                                onCheckedChange = { enabled ->
                                    IceThemeState.setAcquireWakeLock(context, enabled)
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            wakeNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            IceWakeLockService.start(context)
                                        }
                                    } else {
                                        IceWakeLockService.releaseOnly(context)
                                    }
                                },
                                modifier = Modifier.testTag("toggle_acquire_wakelock")
                            )
                        }
                    }
                }
            }
        }

        // 3. RAM, RESOLUTION & INSTANCE ENGINE TUNING
        if (activeInstance != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "RAM, RESOLUTION & JVM TUNING",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = IceTextSecondary
                    )
                    IcePanelCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (instances.size > 1) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(instances, key = { it.id }) { inst ->
                                        FilterChip(
                                            selected = inst.id == activeInstance.id,
                                            onClick = { viewModel.selectActiveInstance(inst) },
                                            label = { Text("${inst.name} (${inst.minecraftVersion})") }
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = IceCyan, modifier = Modifier.size(18.dp))
                                        Text(activeInstance.name, style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                    }
                                    IceStatusBadge(label = "MC ${activeInstance.minecraftVersion}")
                                }
                            }

                            // RAM Heap Slider + Presets
                            val roundedRamMb = ((ramSliderMb / 128f).roundToInt() * 128).coerceIn(512, maxSafeRam)
                            val ramGb = roundedRamMb / 1024.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Allocated RAM (Heap)", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                Text(
                                    text = "$roundedRamMb MB (${"%.1f".format(ramGb)} GB)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = IceCyan
                                )
                            }
                            Slider(
                                value = ramSliderMb,
                                onValueChange = { ramSliderMb = ((it / 128f).roundToInt() * 128f).coerceIn(512f, maxSafeRam.toFloat()) },
                                onValueChangeFinished = {
                                    val newRam = ((ramSliderMb / 128f).roundToInt() * 128L).coerceIn(512L, maxSafeRam.toLong())
                                    viewModel.updateInstanceSettings(
                                        activeInstance.copy(allocatedRamMb = newRam),
                                        "RAM set to $newRam MB for ${activeInstance.name}"
                                    )
                                },
                                valueRange = 512f..maxSafeRam.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = IceCyan,
                                    activeTrackColor = IceCyan,
                                    inactiveTrackColor = IceOutline
                                ),
                                modifier = Modifier.testTag("settings_ram_slider")
                            )

                            val ramPresets = remember(maxSafeRam, memPlan.recommendedHeapMb) {
                                listOf(
                                    1024 to "1 GB",
                                    2048 to "2 GB",
                                    3072 to "3 GB",
                                    4096 to "4 GB",
                                    memPlan.recommendedHeapMb to "Auto (${memPlan.recommendedHeapMb} MB)"
                                ).filter { it.first <= maxSafeRam || it.first == memPlan.recommendedHeapMb }.distinctBy { it.first }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ramPresets.forEach { (presetMb, label) ->
                                    val selected = roundedRamMb == presetMb
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            ramSliderMb = presetMb.toFloat()
                                            viewModel.updateInstanceSettings(
                                                activeInstance.copy(allocatedRamMb = presetMb.toLong()),
                                                "RAM set to $presetMb MB"
                                            )
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Text(
                                text = "Safe ceiling: $maxSafeRam MB · OS Headroom: ${memPlan.osHeadroomMb} MB · Free now: ${hardware.availableRamMb} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceTextSecondary
                            )

                            HorizontalDivider(color = IceOutlineSubtle)

                            // Resolution Scale Slider
                            val roundedScale = ((scaleSliderPct / 5f).roundToInt() * 5).coerceIn(50, 100)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Render Resolution Scale", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                                Text(
                                    text = "$roundedScale%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = IceCyan
                                )
                            }
                            Slider(
                                value = scaleSliderPct,
                                onValueChange = { scaleSliderPct = ((it / 5f).roundToInt() * 5f).coerceIn(50f, 100f) },
                                onValueChangeFinished = {
                                    val newScale = ((scaleSliderPct / 5f).roundToInt() * 5L).coerceIn(50L, 100L)
                                    viewModel.updateInstanceSettings(
                                        activeInstance.copy(resolutionScalePercent = newScale),
                                        "Resolution scale set to $newScale%"
                                    )
                                },
                                valueRange = 50f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = IceCyan,
                                    activeTrackColor = IceCyan,
                                    inactiveTrackColor = IceOutline
                                ),
                                modifier = Modifier.testTag("settings_resolution_slider")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(65, 75, 85, 100).forEach { pct ->
                                    FilterChip(
                                        selected = roundedScale == pct,
                                        onClick = {
                                            scaleSliderPct = pct.toFloat()
                                            viewModel.updateInstanceSettings(
                                                activeInstance.copy(resolutionScalePercent = pct.toLong()),
                                                "Resolution scale set to $pct%"
                                            )
                                        },
                                        label = { Text("$pct%") }
                                    )
                                }
                            }

                            HorizontalDivider(color = IceOutlineSubtle)

                            // Graphics Profile
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, tint = IceCyan, modifier = Modifier.size(18.dp))
                                Text("Graphics Quality Profile", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                            }
                            val currentGfxProfile = GraphicsProfile.fromString(activeInstance.graphicsProfile)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GraphicsProfile.entries.forEach { gp ->
                                    FilterChip(
                                        selected = currentGfxProfile == gp,
                                        onClick = {
                                            viewModel.updateInstanceSettings(
                                                activeInstance.copy(graphicsProfile = gp.name),
                                                "Graphics profile: ${gp.displayName}"
                                            )
                                        },
                                        label = { Text(gp.displayName) }
                                    )
                                }
                            }

                            HorizontalDivider(color = IceOutlineSubtle)

                            // JVM Flags & GC Presets
                            Text("Custom JVM Flags", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                            val gcPresets = listOf(
                                "Balanced G1GC" to "-XX:+UseG1GC -XX:MaxGCPauseMillis=30 -XX:+UnlockExperimentalVMOptions",
                                "Low Memory" to "-XX:+UseSerialGC -XX:MaxHeapFreeRatio=30 -XX:MinHeapFreeRatio=10",
                                "High FPS" to "-XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=18"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                gcPresets.forEach { (title, flags) ->
                                    FilterChip(
                                        selected = jvmArgsDraft.trim() == flags,
                                        onClick = {
                                            jvmArgsDraft = flags
                                            viewModel.updateInstanceSettings(
                                                activeInstance.copy(jvmArgs = flags),
                                                "Applied $title JVM flags"
                                            )
                                        },
                                        label = { Text(title) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = jvmArgsDraft,
                                    onValueChange = { jvmArgsDraft = it },
                                    label = { Text("JVM Arguments") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = IceCyan,
                                        unfocusedBorderColor = IceOutline
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        viewModel.updateInstanceSettings(
                                            activeInstance.copy(jvmArgs = jvmArgsDraft.trim()),
                                            "Saved JVM flags"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceOnAccent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(52.dp)
                                ) {
                                    Text("Apply", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. 3-Column Live Telemetry Row (CPU / MEMORY / THERMAL)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PerformanceMetricBox(
                    label = "CPU CORES",
                    value = "${hardware.cpuCores}",
                    progress = (hardware.cpuCores / 12f).coerceIn(0.25f, 1f),
                    accent = IceCyan,
                    modifier = Modifier.weight(1f)
                )
                PerformanceMetricBox(
                    label = "MEMORY",
                    value = "${"%.1f".format(hardware.availableRamMb / 1024.0)} GB",
                    progress = ramUsedFraction,
                    accent = IceCyan,
                    modifier = Modifier.weight(1f)
                )
                PerformanceMetricBox(
                    label = "THERMAL",
                    value = hardware.thermalStatusLabel.substringBefore(" "),
                    progress = if (hardware.thermalThrottling) 0.9f else 0.4f,
                    accent = if (hardware.thermalThrottling) IceAmber else IceCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 5. RENDERER Expandable Selector
        item {
            val evalRec = remember(globalBackend, activeInstance?.minecraftVersion, activeInstance?.graphicsProfile, hardware) {
                viewModel.iceCore.graphicsEngine.evaluate(
                    hardware = hardware,
                    requestedBackend = globalBackend,
                    requestedProfile = GraphicsProfile.fromString(activeInstance?.graphicsProfile ?: "BALANCED"),
                    minecraftVersion = activeInstance?.minecraftVersion ?: "1.21.4",
                    hasSodiumOrIris = false,
                    context = context
                )
            }
            val nativeSoReady = evalRec.isNativeLibAvailable
            val nativeSoPath = evalRec.detectedNativeLibPath
            val expectedLibs = evalRec.requiredLibraryNames
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "GRAPHICS RENDERER",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextSecondary
                )
                IcePanelCard {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { rendererExpanded = !rendererExpanded }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IceSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Tv, contentDescription = null, tint = IceCyan, modifier = Modifier.size(19.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = globalBackend.displayName.substringBefore(" ("),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = IceTextPrimary
                                    )
                                    IceStatusBadge(
                                        label = if (nativeSoReady) ".so Ready" else ".so Missing",
                                        color = if (nativeSoReady) IceMint else IceAmber,
                                        containerColor = if (nativeSoReady) IceMintContainer else com.example.ui.theme.IceAmberContainer
                                    )
                                }
                                Text(
                                    text = buildString {
                                        if (nativeSoReady) {
                                            append("Loaded: ${nativeSoPath?.substringAfterLast('/') ?: ""} · GLES ${hardware.glesMajorMinor.first}.${hardware.glesMajorMinor.second}")
                                        } else {
                                            append("Requires ${expectedLibs.joinToString(" / ")} · GLES ${hardware.glesMajorMinor.first}.${hardware.glesMajorMinor.second} · ${if (hardware.vulkanSupported) "Vulkan supported" else "GLES only"}")
                                        }
                                        evalRec.gl4esCompatibility?.let { tier ->
                                            append(" · GL4ES: ${tier.displayName}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (evalRec.gl4esCompatibility) {
                                        com.example.icecore.Gl4esCompatibilityTier.UNSUPPORTED -> IceCrimson
                                        com.example.icecore.Gl4esCompatibilityTier.CONDITIONAL -> IceAmber
                                        else -> IceTextSecondary
                                    }
                                )
                            }
                            Icon(
                                imageVector = if (rendererExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Toggle renderer options",
                                tint = IceTextSecondary
                            )
                        }
                        if (!evalRec.gl4esCompatibilityNote.isNullOrBlank()) {
                            Text(
                                text = evalRec.gl4esCompatibilityNote!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (evalRec.gl4esCompatibility == com.example.icecore.Gl4esCompatibilityTier.UNSUPPORTED) IceCrimson else IceAmber,
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                            )
                        }

                        AnimatedVisibility(visible = rendererExpanded) {
                            Column {
                                HorizontalDivider(color = IceOutlineSubtle)
                                GraphicsBackend.entries.forEach { b ->
                                    val selected = globalBackend == b
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (selected) IceDeepBlue.copy(alpha = 0.65f) else Color.Transparent)
                                            .clickable {
                                                viewModel.updateGlobalGraphicsBackend(b)
                                                activeInstance?.let { inst ->
                                                    viewModel.updateInstanceSettings(inst.copy(graphicsBackend = b.name))
                                                }
                                                rendererExpanded = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = b.displayName,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                color = if (selected) IceCyan else IceTextPrimary
                                            )
                                            Text(
                                                text = b.shortSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IceTextSecondary
                                            )
                                        }
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = IceCyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. PERFORMANCE PROFILE Segmented Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PERFORMANCE PROFILE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextSecondary
                )
                Surface(
                    color = IceSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, IceOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PerformanceProfile.entries.forEach { profile ->
                            val selected = globalProfile == profile
                            val shortLabel = when (profile) {
                                PerformanceProfile.ULTRA_LIGHTWEIGHT -> "Lite"
                                PerformanceProfile.BALANCED -> "Balanced"
                                PerformanceProfile.PERFORMANCE -> "Perf"
                                PerformanceProfile.CUSTOM -> "Custom"
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) IceSurfaceHighest else Color.Transparent)
                                    .clickable { viewModel.updateGlobalPerformanceProfile(profile) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (selected) IceCyan else IceTextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. OPENJDK ARM64 RUNTIME ENGINE (Honest Verification)
        item {
            val selectedJavaTarget = activeInstance?.javaVersion?.toInt() ?: 21
            val selectedRuntime = runtimes.firstOrNull { it.majorVersion == selectedJavaTarget }
            val runtimeBadgeLabel = when {
                selectedRuntime?.integrityVerified == true -> "Verified"
                selectedRuntime?.installed == true -> "Check Failed"
                else -> "Not Installed"
            }
            val runtimeBadgeColor = when {
                selectedRuntime?.integrityVerified == true -> IceMint
                selectedRuntime?.installed == true -> IceAmber
                else -> IceCrimson
            }
            val runtimeBadgeContainer = when {
                selectedRuntime?.integrityVerified == true -> IceMintContainer
                selectedRuntime?.installed == true -> com.example.ui.theme.IceAmberContainer
                else -> IceCrimsonContainer
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "OPENJDK RUNTIME ENGINE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextSecondary
                )
                IcePanelCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IceSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = IceCyan, modifier = Modifier.size(19.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "OpenJDK $selectedJavaTarget (${hardware.primaryAbi})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = IceTextPrimary
                                    )
                                    IceStatusBadge(
                                        label = runtimeBadgeLabel,
                                        color = runtimeBadgeColor,
                                        containerColor = runtimeBadgeContainer
                                    )
                                }
                                Text(
                                    text = selectedRuntime?.sourceNote
                                        ?: "Download or import a compatible ${hardware.primaryAbi} OpenJDK $selectedJavaTarget (.tar.xz / .tar.gz / .zip)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary
                                )
                            }
                            Text(
                                text = "Verify",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = IceCyan,
                                modifier = Modifier
                                    .clickable { viewModel.refreshHardware() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        if (runtimeDownloadProgress != null) {
                            val rdp = runtimeDownloadProgress!!
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IceSurfaceElevated)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "OpenJDK ${rdp.majorVersion} · ${rdp.stage}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = IceCyan,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Cancel",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = IceCrimson,
                                        modifier = Modifier
                                            .clickable { viewModel.cancelJavaRuntimeDownload() }
                                            .padding(start = 8.dp)
                                            .testTag("cancel_java_download_button")
                                    )
                                }
                                if (rdp.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { rdp.fraction },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                        color = IceCyan,
                                        trackColor = IceOutline
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                        color = IceCyan,
                                        trackColor = IceOutline
                                    )
                                }
                            }
                        }

                        if (activeInstance != null) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(8, 17, 21, 25).forEach { ver ->
                                    FilterChip(
                                        selected = selectedJavaTarget == ver,
                                        onClick = {
                                            viewModel.updateInstanceSettings(
                                                activeInstance.copy(javaVersion = ver.toLong()),
                                                "Java target set to Java $ver"
                                            )
                                        },
                                        label = { Text("Java $ver") }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = IceOutlineSubtle)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { advancedJdkExpanded = !advancedJdkExpanded }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Manage OpenJDK Runtimes (GPLv2+CE · ${runtimes.count { it.integrityVerified }}/${runtimes.size} Verified)",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceCyan
                            )
                            Icon(
                                imageVector = if (advancedJdkExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Toggle runtime slots",
                                tint = IceTextSecondary
                            )
                        }

                        AnimatedVisibility(visible = advancedJdkExpanded || selectedRuntime?.integrityVerified != true) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                runtimes.forEach { rt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(IceSurfaceElevated)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = rt.label,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = IceTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = rt.sourceNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    rt.integrityVerified -> IceMint
                                                    rt.installed -> IceAmber
                                                    else -> IceTextSecondary
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val isDownloadingThis = runtimeDownloadProgress?.majorVersion == rt.majorVersion
                                        if (!rt.integrityVerified) {
                                            Button(
                                                onClick = { viewModel.downloadJavaRuntime(rt.majorVersion) },
                                                enabled = runtimeDownloadProgress == null,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = IceCyan,
                                                    contentColor = IceOnAccent
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .height(34.dp)
                                                    .testTag("download_java_${rt.majorVersion}_button")
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = if (isDownloadingThis) "..." else "Download",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                pendingRuntimeMajor = rt.majorVersion
                                                runtimeZipPicker.launch(arrayOf("*/*"))
                                            },
                                            border = BorderStroke(1.dp, IceOutline),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("import_java_${rt.majorVersion}_button")
                                        ) {
                                            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = IceCyan, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (rt.installed) "Replace" else "Import", style = MaterialTheme.typography.labelSmall, color = IceTextPrimary)
                                        }
                                        if (rt.installed) {
                                            IconButton(
                                                onClick = { viewModel.removeJavaRuntime(rt.majorVersion) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Remove OpenJDK ${rt.majorVersion}", tint = IceCrimson, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Crash & Telemetry Diagnostics
        item {
            Surface(
                onClick = onOpenDiagnostics,
                color = IceSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, IceOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(IceSurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = IceCyan, modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Crash & Telemetry Diagnostics", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                        Text(
                            text = "Analyze crash logs, inspect screenshots & compatibility guide",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary
                        )
                    }
                }
            }
        }

        // 9. Active Player Session & Sign Out
        item {
            val isMs = activeAccount?.type == AccountType.MICROSOFT
            IcePanelCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (isMs) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = if (isMs) IceMint else IceCyan
                            )
                            Text("Active Player Session", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                        }
                        if (activeAccount != null) {
                            IceStatusBadge(
                                label = activeAccount!!.type.label,
                                color = if (isMs) IceMint else IceCyan,
                                containerColor = if (isMs) IceMintContainer else IceDeepBlue
                            )
                        }
                    }
                    Text(
                        text = "${activeAccount?.username ?: userProfile?.displayName ?: "Player"} · UUID ${activeAccount?.uuid ?: "N/A"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                    Button(
                        onClick = { viewModel.signOutToAccountGate() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IceCrimsonContainer,
                            contentColor = IceCrimson
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Switch / Sign Out Account")
                    }
                }
            }
        }

        // 10. Engine Attributions & GPL-3.0-only Notice
        item {
            IcePanelCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Engine License & Open-Source Attributions", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                    Text(
                        text = "${IceCoreEngine.ENGINE_NAME} ${IceCoreEngine.ENGINE_VERSION} (GPL-3.0-only) builds on PojavLauncher (android-openjdk-build-multiarch / jre_lwjgl3glfw, GPL-3.0), Millida Launcher Mobile (GPL-3.0-only bridge/runtime architecture), OpenJDK (GPLv2+CE), GL4ES (MIT), MobileGlues (LGPL-2.1), Mesa/Zink (MIT), ANGLE (BSD-3-Clause), VirGL (MIT), and Tukaani XZ (0BSD). See LICENSE and ICE_THIRD_PARTY_LICENSES.md.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                    Text(
                        text = "Storage Free: ${hardware.freeStorageMb / 1024} GB / ${hardware.totalStorageMb / 1024} GB",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceCyan.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PerformanceMetricBox(
    label: String,
    value: String,
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = IceSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = IceTextSecondary,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = IceTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = accent,
                trackColor = IceOutline
            )
        }
    }
}
