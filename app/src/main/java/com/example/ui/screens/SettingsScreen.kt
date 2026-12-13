package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.AccountType
import com.example.icecore.GraphicsBackend
import com.example.icecore.IceCoreEngine
import com.example.icecore.PerformanceProfile
import com.example.ui.components.IceAvatarBadge
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceStatusBadge
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCrimsonContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceSurfaceHighest
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun SettingsScreen(
    viewModel: IceLauncherViewModel,
    onOpenAccountsAndSkins: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {}
) {
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val runtimes by viewModel.javaRuntimes.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()

    val userProfile = (profileState as? UiState.Success)?.data
    val globalBackend = GraphicsBackend.fromString(userProfile?.preferredGraphicsBackend ?: "AUTO")
    val globalProfile = PerformanceProfile.fromString(userProfile?.activePerformanceProfile ?: "BALANCED")

    var javaExpanded by remember { mutableStateOf(true) }
    var rendererExpanded by remember { mutableStateOf(false) }
    var selectedRuntimeMajor by remember { mutableIntStateOf(21) }
    var pendingRuntimeMajor by remember { mutableIntStateOf(21) }

    val runtimeZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importJavaRuntime(pendingRuntimeMajor, uri)
        }
    }

    val memPlan = remember(hardware, globalProfile) {
        viewModel.iceCore.memoryAdvisor.calculatePlan(hardware, globalProfile)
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
        // 1. Header ("Performance" + subtitle + Initials Avatar)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Performance",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary
                    )
                    Text(
                        text = "Tuned for ${hardware.deviceModel}",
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

        // 2. 3-Column Live Telemetry Row (CPU / MEMORY / THERMAL)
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

        // 3. JAVA RUNTIME Expandable Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "JAVA RUNTIME",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = IceTextSecondary
                )

                val activeRt = runtimes.firstOrNull { it.majorVersion == selectedRuntimeMajor } ?: runtimes.firstOrNull()
                IcePanelCard {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { javaExpanded = !javaExpanded }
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
                                Icon(Icons.Rounded.Code, contentDescription = null, tint = IceCyan, modifier = Modifier.size(19.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = activeRt?.label ?: "OpenJDK $selectedRuntimeMajor",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = IceTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${hardware.primaryAbi} · ${if (activeRt?.integrityVerified == true) "Verified runtime" else "Tap to manage or import"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (javaExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Toggle Java runtimes",
                                tint = IceTextSecondary
                            )
                        }

                        AnimatedVisibility(visible = javaExpanded) {
                            Column {
                                HorizontalDivider(color = IceOutlineSubtle)
                                runtimes.forEach { rt ->
                                    val isSelected = rt.majorVersion == selectedRuntimeMajor
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isSelected) IceDeepBlue.copy(alpha = 0.65f) else Color.Transparent)
                                            .clickable { selectedRuntimeMajor = rt.majorVersion }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Java ${rt.majorVersion} (${rt.label})",
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    color = if (isSelected) IceCyan else IceTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                IceStatusBadge(
                                                    label = when {
                                                        rt.integrityVerified -> "Verified"
                                                        rt.installed -> "Incomplete"
                                                        else -> "Missing"
                                                    },
                                                    color = when {
                                                        rt.integrityVerified -> IceMint
                                                        rt.installed -> IceAmber
                                                        else -> IceTextSecondary
                                                    },
                                                    containerColor = when {
                                                        rt.integrityVerified -> IceMintContainer
                                                        rt.installed -> IceAmberContainer
                                                        else -> IceSurfaceElevated
                                                    }
                                                )
                                            }
                                            Text(
                                                text = rt.sourceNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IceTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                pendingRuntimeMajor = rt.majorVersion
                                                runtimeZipPicker.launch(arrayOf("application/zip", "*/*"))
                                            },
                                            border = BorderStroke(1.dp, IceOutline),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("import_java_${rt.majorVersion}_button")
                                        ) {
                                            Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = IceCyan, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Import", style = MaterialTheme.typography.labelSmall, color = IceTextPrimary)
                                        }
                                        if (rt.installed) {
                                            IconButton(
                                                onClick = { viewModel.removeJavaRuntime(rt.majorVersion) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Remove Java ${rt.majorVersion}", tint = IceCrimson, modifier = Modifier.size(16.dp))
                                            }
                                        } else if (isSelected) {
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

        // 4. RENDERER Expandable Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "RENDERER",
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = globalBackend.displayName.substringBefore(" ("),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = IceTextPrimary
                                )
                                Text(
                                    text = "OpenGL ES ${hardware.glesMajorMinor.first}.${hardware.glesMajorMinor.second} · ${if (hardware.vulkanSupported) "Vulkan supported" else "GLES only"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary
                                )
                            }
                            Icon(
                                imageVector = if (rendererExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Toggle renderer options",
                                tint = IceTextSecondary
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

        // 5. PERFORMANCE PROFILE Segmented Selector (matching the 30 | 60 | 120 | Max bar in Screen 05)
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

        // 6. Memory & Storage Budget
        item {
            IcePanelCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = IceCyan, modifier = Modifier.size(18.dp))
                        Text("Memory & Storage Budget", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "Recommended Heap: ${memPlan.recommendedHeapMb} MB · Max Safe: ${memPlan.maxSafeHeapMb} MB · OS Headroom: ${memPlan.osHeadroomMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextPrimary
                    )
                    Text(
                        text = "App Storage Free: ${hardware.freeStorageMb / 1024} GB / ${hardware.totalStorageMb / 1024} GB",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                    Text(
                        text = "Flags: ${memPlan.recommendedJvmArgs}",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceCyan
                    )
                }
            }
        }

        // 7. Crash & AI Diagnostics Shortcut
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
                        Text("Crash & Telemetry Diagnostics", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Analyze crash logs, inspect screenshots & compatibility guide",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary
                        )
                    }
                }
            }
        }

        // 8. Active Player Session & Sign Out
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
                            Text("Active Player Session", style = MaterialTheme.typography.titleSmall)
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

        // 9. Attributions
        item {
            IcePanelCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Engine & Open-Source Attributions", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                    Text(
                        text = "${IceCoreEngine.ENGINE_NAME} ${IceCoreEngine.ENGINE_VERSION} incorporates architectural research and attribution for MojoLauncher, Fold Craft Launcher, PojavLauncher, Amethyst-Android, HMCL, ZalithLauncher2, MobileGlues (LGPL-2.1), GL4ES (MIT), Mesa/Zink (MIT), ANGLE (BSD-3-Clause), and VirGL (MIT).",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                    Text(
                        text = "See ICE_THIRD_PARTY_LICENSES.md & ICE_OPEN_SOURCE_ATTRIBUTIONS.md in the project documentation.",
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
