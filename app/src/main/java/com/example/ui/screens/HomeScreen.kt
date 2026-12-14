package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.AccountType
import com.example.core.local.GameInstance
import com.example.core.local.LauncherAccount
import com.example.core.local.UserProfile
import com.example.core.service.IceWakeLockService
import com.example.icecore.GraphicsBackend
import com.example.icecore.ModLoader
import com.example.icecore.PerformanceProfile
import com.example.icecore.ProcessSessionState
import com.example.ui.components.IceAvatarBadge
import com.example.ui.components.IcePanelCard
import com.example.ui.components.ProcessSessionConsoleSheet
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceGlacier
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextMuted
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceThemeState
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: IceLauncherViewModel,
    activeAccount: LauncherAccount,
    onOpenLibrary: () -> Unit,
    onOpenMods: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAccountsAndSkins: () -> Unit,
    onOpenWorldsAndServers: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenDiagnostics: (String?) -> Unit
) {
    val context = LocalContext.current
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val runtimeDownloadProgress by viewModel.runtimeDownloadProgress.collectAsStateWithLifecycle()
    val mojangVersionsState by viewModel.mojangVersions.collectAsStateWithLifecycle()
    val installedMods by viewModel.installedMods.collectAsStateWithLifecycle()
    val localWorlds by viewModel.localWorlds.collectAsStateWithLifecycle()
    val javaRuntimes by viewModel.javaRuntimes.collectAsStateWithLifecycle()
    val controlLayoutsState by viewModel.controlLayouts.collectAsStateWithLifecycle()
    val showControlsOverlay by viewModel.showInGameControlsOverlay.collectAsStateWithLifecycle()
    val wakeLockActive by IceWakeLockService.isWakeLockActive.collectAsStateWithLifecycle()

    val userProfile: UserProfile? = (profileState as? UiState.Success)?.data
    val instances: List<GameInstance> = (instancesState as? UiState.Success)?.data.orEmpty()
    val controlLayouts = (controlLayoutsState as? UiState.Success)?.data.orEmpty()
    val activeInstance = remember(instances, userProfile) {
        instances.firstOrNull { it.id == userProfile?.activeInstanceId } ?: instances.firstOrNull()
    }
    val activeProfile = PerformanceProfile.fromString(userProfile?.activePerformanceProfile ?: "BALANCED")
    var profileMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(activeInstance?.id) {
        if (activeInstance != null) {
            viewModel.refreshInstanceContents(activeInstance)
        }
    }

    val versions = (mojangVersionsState as? UiState.Success)?.data.orEmpty()
    val matchingManifest = activeInstance?.let { inst ->
        versions.firstOrNull { it.id == inst.minecraftVersion }
    }
    val locallyInstalled = activeInstance != null &&
        viewModel.iceCore.versionClient.isVersionInstalledLocally(
            activeInstance.id,
            activeInstance.minecraftVersion,
            ModLoader.fromString(activeInstance.modLoader),
            activeInstance.loaderVersion
        )

    val launchPlan = remember(activeInstance, activeProfile, hardware, activeAccount, javaRuntimes, locallyInstalled) {
        activeInstance?.let { viewModel.buildPlanFor(it, activeProfile) }
    }

    val effBackend = GraphicsBackend.fromString(
        launchPlan?.effectiveBackend?.name ?: activeInstance?.graphicsBackend ?: "AUTO"
    )

    val overlayButtons = remember(activeInstance?.controlLayoutId, controlLayouts) {
        val layout = controlLayouts.firstOrNull { it.id == activeInstance?.controlLayoutId }
            ?: controlLayouts.firstOrNull()
        if (layout != null) {
            com.example.features.controls.TouchControlCodec.decodeButtons(layout.buttonsJson)
        } else {
            com.example.features.controls.TouchControlCodec.presetButtons(
                com.example.features.controls.ControlPreset.DEFAULT,
                false
            )
        }
    }

    val openGameViewport: () -> Unit = {
        val intent = Intent(context, com.example.ui.game.GameSurfaceActivity::class.java).apply {
            putExtra(com.example.ui.game.GameSurfaceActivity.EXTRA_BACKEND_NAME, effBackend.name)
        }
        context.startActivity(intent)
    }

    LaunchedEffect(sessionState) {
        if (sessionState is ProcessSessionState.Running) {
            openGameViewport()
        }
    }

    ProcessSessionConsoleSheet(
        sessionState = sessionState,
        onTerminate = { viewModel.iceCore.terminateActiveProcess() },
        onDismiss = { viewModel.iceCore.resetSession() },
        onOpenDiagnostics = { logs ->
            viewModel.iceCore.resetSession()
            onOpenDiagnostics(logs)
        },
        onRestart = { viewModel.restartActiveSession() },
        onOpenSettings = onOpenSettings,
        onOpenGameSurface = openGameViewport,
        showControlsOverlay = showControlsOverlay,
        onToggleControlsOverlay = { viewModel.setInGameControlsOverlayVisible(!showControlsOverlay) },
        controlsOverlayButtons = overlayButtons,
        touchInputBridge = viewModel.touchInputBridge
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top Utility Bar (Settings tune + Skin/Account Pill Dropdown matching Horizon top-right)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (activeAccount.type == AccountType.MICROSOFT) IceMint else IceCyan)
                    )
                    Text(
                        text = if (activeAccount.type == AccountType.MICROSOFT) "Microsoft Verified" else "Offline Mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceTextMuted,
                        maxLines = 1
                    )
                    if (wakeLockActive) {
                        Surface(
                            onClick = onOpenSettings,
                            color = IceSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, IceMint.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "WakeLock On",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceMint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onOpenSettings,
                        color = IceSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Open Settings",
                                tint = IceCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenAccountsAndSkins,
                        color = IceSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.testTag("home_account_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IceAvatarBadge(
                                username = activeAccount.username,
                                onClick = onOpenAccountsAndSkins,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = activeAccount.username,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = IceTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Switch Account",
                                tint = IceTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Main "Ready to play" Card matching Horizon Launcher reference
        item {
            Surface(
                color = IceSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, IceOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (activeInstance != null) "Ready to play" else "Set up your first profile",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp
                            ),
                            color = IceTextPrimary
                        )
                        Text(
                            text = activeInstance?.let { inst ->
                                val loader = ModLoader.fromString(inst.modLoader)
                                "Minecraft ${inst.minecraftVersion} • ${inst.name} • ${loader.displayName} • ${effBackend.displayName.substringBefore(" (")} / ${activeProfile.displayName.lowercase()}"
                            } ?: "Create an instance in Installed to download Minecraft and launch with ICE Core.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BulletFeatureLine("ICE Core client with ${effBackend.displayName.substringBefore(" (")} & OpenGL ES rendering")
                        BulletFeatureLine("Browse Mods, Resource Packs & Shaders with Modrinth previews")
                        BulletFeatureLine("Customize touch HUD & gamepad layouts in Controls Studio")
                    }

                    if (activeInstance != null) {
                        val ramGb = activeInstance.allocatedRamMb / 1024.0
                        val ramLabel = if (ramGb % 1.0 == 0.0) "${ramGb.toInt()} GB" else "${"%.1f".format(ramGb)} GB"
                        val matchingRuntime = javaRuntimes.firstOrNull { it.majorVersion == activeInstance.javaVersion.toInt() }
                        val runtimeTag = when {
                            matchingRuntime?.integrityVerified == true -> "OpenJDK ${activeInstance.javaVersion} · Verified"
                            matchingRuntime?.installed == true -> "OpenJDK ${activeInstance.javaVersion} · Check"
                            else -> "OpenJDK ${activeInstance.javaVersion} · Missing"
                        }
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactStatusTag(runtimeTag)
                            CompactStatusTag("$ramLabel RAM")
                            CompactStatusTag("${activeInstance.resolutionScalePercent}% Scale")
                            CompactStatusTag("${installedMods.count { it.enabled }} mods")
                            CompactStatusTag("${localWorlds.size} worlds")
                        }
                    }

                    if (launchPlan != null && launchPlan.preflightBlockers.isNotEmpty()) {
                        val activeJavaTarget = activeInstance?.javaVersion?.toInt() ?: 21
                        val missingActiveJava = javaRuntimes.firstOrNull { it.majorVersion == activeJavaTarget }?.integrityVerified != true
                        Surface(
                            color = IceAmberContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, IceAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = IceAmber, modifier = Modifier.size(15.dp))
                                        Text("Pre-Flight Notice", style = MaterialTheme.typography.labelMedium, color = IceAmber)
                                    }
                                    if (missingActiveJava && runtimeDownloadProgress == null) {
                                        Surface(
                                            onClick = { viewModel.downloadJavaRuntime(activeJavaTarget) },
                                            color = IceCyan.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.55f)),
                                            modifier = Modifier.testTag("home_download_java_button")
                                        ) {
                                            Text(
                                                text = "Download OpenJDK $activeJavaTarget",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = IceCyan,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                if (runtimeDownloadProgress != null) {
                                    val rdp = runtimeDownloadProgress!!
                                    Text(
                                        text = "OpenJDK ${rdp.majorVersion}: ${rdp.stage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IceCyan
                                    )
                                    if (rdp.totalBytes > 0L) {
                                        LinearProgressIndicator(
                                            progress = { rdp.fraction },
                                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                                            color = IceCyan,
                                            trackColor = IceOutline
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                                            color = IceCyan,
                                            trackColor = IceOutline
                                        )
                                    }
                                }
                                launchPlan.preflightBlockers.forEach { blocker ->
                                    Text("• $blocker", style = MaterialTheme.typography.bodySmall, color = IceTextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Download progress bar if active
        if (downloadProgress != null) {
            item {
                val dp = downloadProgress!!
                val speedText = when {
                    dp.speedBytesPerSec >= 1_048_576L -> "${"%.1f".format(dp.speedBytesPerSec / 1_048_576.0)} MB/s"
                    dp.speedBytesPerSec >= 1024L -> "${dp.speedBytesPerSec / 1024L} KB/s"
                    else -> ""
                }
                IcePanelCard(borderColor = IceCyan.copy(alpha = 0.55f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(dp.stage, style = MaterialTheme.typography.titleSmall, color = IceCyan, modifier = Modifier.weight(1f))
                            Text(
                                text = listOfNotNull("${dp.percent}%", "${dp.completedItems}/${dp.totalItems}", speedText.ifBlank { null }).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        LinearProgressIndicator(
                            progress = { dp.fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = IceCyan,
                            trackColor = IceOutline
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dp.currentFile,
                                style = MaterialTheme.typography.bodySmall,
                                color = IceTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = com.example.ui.theme.IceCrimson,
                                modifier = Modifier
                                    .clickable { viewModel.cancelActiveDownload() }
                                    .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
                                    .testTag("home_cancel_download_button")
                            )
                        }
                    }
                }
            }
        }

        // 3. Bottom Pill Action Row (Play Minecraft <ver>, Profile Picker, Secondary Pills)
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeInstance == null) {
                    PurplePillAction(
                        text = "Open Installed",
                        icon = Icons.Rounded.PlayArrow,
                        enabled = true,
                        onClick = onOpenLibrary,
                        modifier = Modifier.testTag("home_create_first_instance_button")
                    )
                } else {
                    val isDownloading = downloadProgress != null
                    val isRunning = sessionState is ProcessSessionState.Running
                    PurplePillAction(
                        text = when {
                            isDownloading -> "Preparing ${activeInstance.minecraftVersion}..."
                            isRunning -> "Running..."
                            else -> "Play Minecraft ${activeInstance.minecraftVersion}"
                        },
                        icon = Icons.Rounded.PlayArrow,
                        enabled = !isRunning && !isDownloading,
                        onClick = {
                            viewModel.launchOrInstallAndLaunch(
                                instance = activeInstance,
                                profile = activeProfile,
                                knownEntry = matchingManifest,
                                autoDownloadIfMissing = IceThemeState.autoDownloadOnPlay
                            )
                        },
                        modifier = Modifier.testTag("launch_game_button")
                    )

                    if (isRunning) {
                        DarkActionPill(
                            text = "Stop",
                            icon = Icons.Rounded.Warning,
                            onClick = { viewModel.iceCore.resetSession() },
                            modifier = Modifier.testTag("home_stop_session_button")
                        )
                    }

                    if (!locallyInstalled) {
                        DarkActionPill(
                            text = "Install",
                            icon = Icons.Rounded.Download,
                            onClick = { viewModel.installOrRepairInstance(activeInstance, matchingManifest) },
                            modifier = Modifier.testTag("home_download_client_button")
                        )
                    }

                    // Profile / Instance Dropdown Pill
                    Box {
                        Surface(
                            onClick = { profileMenuExpanded = true },
                            color = IceSurface,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, IceOutline),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activeInstance.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = IceTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Select profile",
                                    tint = IceTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = profileMenuExpanded,
                            onDismissRequest = { profileMenuExpanded = false },
                            containerColor = IceSurfaceElevated
                        ) {
                            instances.forEach { inst ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${inst.name} (${inst.minecraftVersion})",
                                            color = if (inst.id == activeInstance.id) IceCyan else IceTextPrimary
                                        )
                                    },
                                    trailingIcon = if (inst.id == activeInstance.id) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = IceCyan) }
                                    } else null,
                                    onClick = {
                                        viewModel.selectActiveInstance(inst)
                                        profileMenuExpanded = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Manage Installations...", color = IceCyan) },
                                onClick = {
                                    profileMenuExpanded = false
                                    onOpenLibrary()
                                }
                            )
                        }
                    }
                }

                DarkActionPill(
                    text = "Viewport",
                    icon = Icons.Rounded.Tv,
                    onClick = openGameViewport,
                    modifier = Modifier.testTag("quick_game_viewport")
                )

                DarkActionPill(
                    text = "Viewport",
                    icon = Icons.Rounded.Tv,
                    onClick = openGameViewport,
                    modifier = Modifier.testTag("quick_game_viewport")
                )

                DarkActionPill(
                    text = "Worlds",
                    icon = Icons.Outlined.Public,
                    onClick = onOpenWorldsAndServers,
                    modifier = Modifier.testTag("quick_worlds_servers")
                )

                DarkActionPill(
                    text = "Files",
                    icon = Icons.Outlined.FolderOpen,
                    onClick = onOpenFileManager,
                    modifier = Modifier.testTag("quick_file_manager")
                )

                DarkActionPill(
                    text = "Diagnostics",
                    icon = Icons.Outlined.BugReport,
                    onClick = { onOpenDiagnostics(null) },
                    modifier = Modifier.testTag("quick_diagnostics")
                )
            }
        }

        // 4. Compact Hardware & Accounts Footer Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${hardware.deviceModel} • ${hardware.availableRamMb} / ${hardware.totalRamMb} MB free • ${hardware.thermalStatusLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = IceTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onOpenAccountsAndSkins,
                    color = IceSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, IceOutline),
                    modifier = Modifier.testTag("quick_accounts_skins")
                ) {
                    Text(
                        text = "Skins & Accounts",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BulletFeatureLine(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodySmall,
            color = IceTextSecondary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = IceTextSecondary
        )
    }
}

@Composable
private fun CompactStatusTag(text: String) {
    Surface(
        color = IceSurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, IceOutline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = IceTextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PurplePillAction(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(IceCyan, IceGlacier))
    } else {
        Brush.horizontalGradient(listOf(IceSurfaceElevated, IceSurfaceElevated))
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) IceOnAccent else IceTextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) IceOnAccent else IceTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DarkActionPill(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = IceSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = IceTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = IceTextPrimary,
                maxLines = 1
            )
        }
    }
}
