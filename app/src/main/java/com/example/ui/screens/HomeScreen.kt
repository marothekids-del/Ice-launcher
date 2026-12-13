package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.local.AccountType
import com.example.core.local.GameInstance
import com.example.core.local.LauncherAccount
import com.example.core.local.UserProfile
import com.example.icecore.GraphicsBackend
import com.example.icecore.ModLoader
import com.example.icecore.PerformanceProfile
import com.example.icecore.ProcessSessionState
import com.example.ui.components.IceAvatarBadge
import com.example.ui.components.IceGradientPlayButton
import com.example.ui.components.IceIconSquareButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSecondaryButton
import com.example.ui.components.ProcessSessionConsoleSheet
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun HomeScreen(
    viewModel: IceLauncherViewModel,
    activeAccount: LauncherAccount,
    onOpenLibrary: () -> Unit,
    onOpenMods: () -> Unit,
    onOpenAccountsAndSkins: () -> Unit,
    onOpenWorldsAndServers: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenDiagnostics: (String?) -> Unit
) {
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val mojangVersionsState by viewModel.mojangVersions.collectAsStateWithLifecycle()
    val installedMods by viewModel.installedMods.collectAsStateWithLifecycle()
    val localWorlds by viewModel.localWorlds.collectAsStateWithLifecycle()

    val userProfile: UserProfile? = (profileState as? UiState.Success)?.data
    val instances: List<GameInstance> = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance = remember(instances, userProfile) {
        instances.firstOrNull { it.id == userProfile?.activeInstanceId } ?: instances.firstOrNull()
    }
    val activeProfile = PerformanceProfile.fromString(userProfile?.activePerformanceProfile ?: "BALANCED")

    LaunchedEffect(activeInstance?.id) {
        if (activeInstance != null) {
            viewModel.refreshInstanceContents(activeInstance)
        }
    }

    val launchPlan = remember(activeInstance, activeProfile, hardware, activeAccount) {
        activeInstance?.let { viewModel.buildPlanFor(it, activeProfile) }
    }

    ProcessSessionConsoleSheet(
        sessionState = sessionState,
        onTerminate = { viewModel.iceCore.terminateActiveProcess() },
        onDismiss = { viewModel.iceCore.resetSession() },
        onOpenDiagnostics = { logs ->
            viewModel.iceCore.resetSession()
            onOpenDiagnostics(logs)
        }
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Minimal AMOLED Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_ice_cubes_fg),
                            contentDescription = "ICE Launcher Logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text(
                        text = "ICE Launcher",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IceIconSquareButton(
                        icon = Icons.Outlined.Notifications,
                        contentDescription = "Open Diagnostics & Alerts",
                        onClick = { onOpenDiagnostics(null) },
                        modifier = Modifier.testTag("home_notifications_button")
                    )
                    IceAvatarBadge(
                        username = activeAccount.username,
                        onClick = onOpenAccountsAndSkins,
                        modifier = Modifier.testTag("home_account_chip")
                    )
                }
            }
        }

        // 2. Welcome & Account Status Header
        item {
            val isMs = activeAccount.type == AccountType.MICROSOFT
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Welcome Back",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceTextSecondary
                )
                Text(
                    text = activeAccount.username,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = IceTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable(onClick = onOpenAccountsAndSkins)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isMs) IceMint else IceCyan)
                    )
                    Text(
                        text = if (isMs) {
                            "${activeAccount.username} · Java account verified"
                        } else {
                            "${activeAccount.username} · Offline profile active"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                }
            }
        }

        // 3. Hero Instance Card + Full-Width Solid Ice-Blue PLAY CTA
        item {
            val versions = (mojangVersionsState as? UiState.Success)?.data.orEmpty()
            val matchingManifest = activeInstance?.let { inst ->
                versions.firstOrNull { it.id == inst.minecraftVersion }
            }
            val locallyInstalled = activeInstance != null &&
                viewModel.iceCore.versionClient.isVersionInstalledLocally(
                    activeInstance.id,
                    activeInstance.minecraftVersion
                )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 168.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, IceOutline, RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ice_hero_banner_1797183457894),
                        contentDescription = "ICE Launcher Active Instance Banner",
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        IceVoid.copy(alpha = 0.25f),
                                        IceVoid.copy(alpha = 0.65f),
                                        IceVoid.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )

                    if (activeInstance == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroPillBadge(text = "No instance selected")
                            Text(
                                text = "Create Your First Profile",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = IceTextPrimary
                            )
                            Text(
                                text = "Set up Vanilla, Fabric, Forge, NeoForge, Quilt, or OptiFine in Library.",
                                style = MaterialTheme.typography.bodySmall,
                                color = IceTextSecondary
                            )
                        }
                    } else {
                        val loader = ModLoader.fromString(activeInstance.modLoader)
                        val ramGb = activeInstance.allocatedRamMb / 1024.0
                        val ramLabel = if (ramGb % 1.0 == 0.0) "${ramGb.toInt()} GB" else "${"%.1f".format(ramGb)} GB"

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 168.dp)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HeroPillBadge(
                                    text = matchingManifest?.type?.replaceFirstChar { it.uppercase() } ?: "Active release"
                                )
                                HeroPillBadge(text = loader.displayName)
                            }

                            Spacer(Modifier.height(28.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = activeInstance.name,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = IceTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "MC ${activeInstance.minecraftVersion} · Java ${activeInstance.javaVersion} · $ramLabel · ${if (locallyInstalled) "Installed" else "Not downloaded"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (activeInstance == null) {
                    IceGradientPlayButton(
                        text = "OPEN LIBRARY",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onOpenLibrary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_create_first_instance_button")
                    )
                } else {
                    if (!locallyInstalled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IceSecondaryButton(
                                text = "Install Files",
                                icon = Icons.Rounded.Download,
                                enabled = downloadProgress == null,
                                onClick = { viewModel.installOrRepairInstance(activeInstance, matchingManifest) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_download_client_button")
                            )
                            IceGradientPlayButton(
                                text = if (sessionState is ProcessSessionState.Running) "RUNNING" else "PLAY",
                                icon = Icons.Rounded.PlayArrow,
                                enabled = sessionState !is ProcessSessionState.Running,
                                onClick = { viewModel.launchInstance(activeInstance, activeProfile) },
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("launch_game_button")
                            )
                        }
                    } else {
                        IceGradientPlayButton(
                            text = if (sessionState is ProcessSessionState.Running) "RUNNING" else "PLAY",
                            icon = Icons.Rounded.PlayArrow,
                            enabled = sessionState !is ProcessSessionState.Running,
                            onClick = { viewModel.launchInstance(activeInstance, activeProfile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launch_game_button")
                        )
                    }

                    if (launchPlan != null && launchPlan.preflightBlockers.isNotEmpty()) {
                        Surface(
                            color = IceAmberContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, IceAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = IceAmber, modifier = Modifier.size(16.dp))
                                    Text("Pre-Flight Notice", style = MaterialTheme.typography.labelLarge, color = IceAmber)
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
                IcePanelCard(borderColor = IceCyan.copy(alpha = 0.55f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(dp.stage, style = MaterialTheme.typography.titleSmall, color = IceCyan)
                            Text("${dp.completedItems}/${dp.totalItems}", style = MaterialTheme.typography.labelMedium)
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
                        Text(
                            text = dp.currentFile,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Quick Instance Switcher when multiple instances exist
        if (instances.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(instances, key = { it.id }) { inst ->
                        val selected = inst.id == activeInstance?.id
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectActiveInstance(inst) },
                            label = { Text("${inst.name} (${inst.minecraftVersion})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IceDeepBlue,
                                selectedLabelColor = IceCyan,
                                containerColor = IceSurface,
                                labelColor = IceTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = IceOutline,
                                selectedBorderColor = IceCyan.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }
        }

        // 4. 3-Column Quick Stats Row (Installations / Mods / Worlds)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HomeQuickStatTile(
                    icon = Icons.Outlined.Folder,
                    title = "Installations",
                    subtitle = "${instances.size} installed",
                    onClick = onOpenLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_installations")
                )
                HomeQuickStatTile(
                    icon = Icons.Outlined.Extension,
                    title = "Mods",
                    subtitle = "${installedMods.count { it.enabled }} active",
                    onClick = onOpenMods,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_mods")
                )
                HomeQuickStatTile(
                    icon = Icons.Outlined.Public,
                    title = "Worlds",
                    subtitle = "${localWorlds.size} saves",
                    onClick = onOpenWorldsAndServers,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_worlds")
                )
            }
        }

        // 5. Recent Activity & Launcher Studios List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextPrimary
                )
                Text(
                    text = "See all",
                    style = MaterialTheme.typography.labelLarge,
                    color = IceCyan,
                    modifier = Modifier
                        .clickable { onOpenDiagnostics(null) }
                        .padding(vertical = 4.dp)
                )
            }
        }

        item {
            val effBackend = GraphicsBackend.fromString(
                launchPlan?.effectiveBackend?.name ?: activeInstance?.graphicsBackend ?: "AUTO"
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ActivityStudioRow(
                    icon = Icons.Rounded.History,
                    title = activeInstance?.let { "Ready · ${it.name}" } ?: "ICE Core Engine",
                    subtitle = "${effBackend.displayName.substringBefore(" (")} · ${activeProfile.displayName} profile",
                    onClick = { onOpenDiagnostics(null) },
                    testTag = "home_activity_engine"
                )
                ActivityStudioRow(
                    icon = Icons.Rounded.Memory,
                    title = "Device Telemetry",
                    subtitle = "${hardware.availableRamMb} / ${hardware.totalRamMb} MB free · ${hardware.thermalStatusLabel}",
                    onClick = { onOpenDiagnostics(null) },
                    testTag = "home_activity_telemetry"
                )
                ActivityStudioRow(
                    icon = Icons.Outlined.Face,
                    title = "Accounts & Skin Studio",
                    subtitle = "Offline & Microsoft profiles, 64×64 editor & capes",
                    onClick = onOpenAccountsAndSkins,
                    testTag = "quick_accounts_skins"
                )
                ActivityStudioRow(
                    icon = Icons.Outlined.Public,
                    title = "Worlds & Multiplayer",
                    subtitle = "World backups, ZIP export & live server ping",
                    onClick = onOpenWorldsAndServers,
                    testTag = "quick_worlds_servers"
                )
                ActivityStudioRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Instance File Manager",
                    subtitle = "Scoped instance explorer & ZIP tools",
                    onClick = onOpenFileManager,
                    testTag = "quick_file_manager"
                )
                ActivityStudioRow(
                    icon = Icons.Outlined.BugReport,
                    title = "Crash & AI Diagnostics",
                    subtitle = "Log analyzer, screenshot inspector & compatibility guide",
                    onClick = { onOpenDiagnostics(null) },
                    testTag = "quick_diagnostics"
                )
            }
        }
    }
}

@Composable
private fun HeroPillBadge(text: String) {
    Surface(
        color = IceVoid.copy(alpha = 0.72f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = IceTextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun HomeQuickStatTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = IceSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(IceSurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = IceCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = IceTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ActivityStudioRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = IceSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(IceSurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = IceCyan,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IceTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = IceTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = IceTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
