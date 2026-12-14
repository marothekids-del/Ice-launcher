package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.local.GameInstance
import com.example.icecore.GraphicsBackend
import com.example.icecore.GraphicsProfile
import com.example.icecore.MinecraftVersionEntry
import com.example.icecore.ModLoader
import com.example.icecore.PerformanceProfile
import com.example.ui.components.IceIconSquareButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceStatusBadge
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceThemeState
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class LibraryFilterPill(val label: String) {
    ALL("All"),
    RELEASE("Release"),
    SNAPSHOT("Snapshot"),
    MODDED("Modded")
}

private enum class VersionFilterType(val label: String) {
    ALL("All"),
    RELEASE("Releases"),
    SNAPSHOT("Snapshots"),
    HISTORICAL("Beta / Alpha")
}

@Composable
fun LibraryScreen(
    viewModel: IceLauncherViewModel
) {
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val mojangVersionsState by viewModel.mojangVersions.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()

    val userProfile = (profileState as? UiState.Success)?.data
    val activeInstanceId = userProfile?.activeInstanceId
    val activeProfile = PerformanceProfile.fromString(userProfile?.activePerformanceProfile ?: "BALANCED")
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val versions = (mojangVersionsState as? UiState.Success)?.data.orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LibraryFilterPill.ALL) }
    var editingInstance by remember { mutableStateOf<GameInstance?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GameInstance?>(null) }

    val mrpackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importMrpackUri(uri)
    }

    val filteredInstances = remember(instances, searchQuery, selectedFilter, versions) {
        val q = searchQuery.trim().lowercase()
        instances.filter { inst ->
            val matchesQuery = q.isEmpty() ||
                inst.name.lowercase().contains(q) ||
                inst.minecraftVersion.lowercase().contains(q) ||
                inst.modLoader.lowercase().contains(q)

            val loader = ModLoader.fromString(inst.modLoader)
            val versionType = versions.firstOrNull { it.id == inst.minecraftVersion }?.type ?: "release"
            val matchesFilter = when (selectedFilter) {
                LibraryFilterPill.ALL -> true
                LibraryFilterPill.RELEASE -> versionType == "release"
                LibraryFilterPill.SNAPSHOT -> versionType == "snapshot" || inst.minecraftVersion.contains("w", ignoreCase = true)
                LibraryFilterPill.MODDED -> loader != ModLoader.VANILLA
            }
            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        containerColor = IceVoid,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingInstance = null
                    showCreateDialog = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = {
                    Text(
                        text = "New installation",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                containerColor = IceCyan,
                contentColor = IceOnAccent,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("create_instance_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(IceVoid)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = IceTextPrimary
                        )
                        Text(
                            text = "${instances.size} installations · ${versions.size} versions",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IceIconSquareButton(
                            icon = Icons.Rounded.FileUpload,
                            contentDescription = "Import .mrpack modpack",
                            tint = IceTextPrimary,
                            onClick = { mrpackPicker.launch(arrayOf("application/zip", "application/x-modrinth-modpack+zip", "*/*")) },
                            modifier = Modifier.testTag("import_mrpack_button")
                        )
                        IceIconSquareButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "New installation",
                            tint = IceCyan,
                            onClick = {
                                editingInstance = null
                                showCreateDialog = true
                            }
                        )
                    }
                }
            }

            // 2. Search + Refresh Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search installations", color = IceTextSecondary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = IceTextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = IceSurface,
                            unfocusedContainerColor = IceSurface,
                            focusedBorderColor = IceCyan,
                            unfocusedBorderColor = IceOutline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("library_search_input")
                    )
                    IceIconSquareButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Mojang versions",
                        onClick = { viewModel.loadMojangVersions(includeSnapshots = true, includeHistorical = true) },
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            // 3. Filter Pills Row
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LibraryFilterPill.entries) { pill ->
                        val selected = selectedFilter == pill
                        Surface(
                            onClick = { selectedFilter = pill },
                            color = if (selected) IceCyan else IceSurface,
                            shape = RoundedCornerShape(20.dp),
                            border = if (selected) null else BorderStroke(1.dp, IceOutline)
                        ) {
                            Text(
                                text = pill.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) IceOnAccent else IceTextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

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
                                    color = IceCrimson,
                                    modifier = Modifier
                                        .clickable { viewModel.cancelActiveDownload() }
                                        .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (mojangVersionsState is UiState.Error) {
                item {
                    IcePanelCard(borderColor = IceAmber.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Version list offline: ${(mojangVersionsState as UiState.Error).message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = IceAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.loadMojangVersions(true, true) }) {
                                Text("Retry", color = IceCyan)
                            }
                        }
                    }
                }
            }

            if (instancesState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = IceCyan)
                    }
                }
            } else if (filteredInstances.isEmpty()) {
                item {
                    IcePanelCard(borderColor = IceOutline) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (instances.isEmpty()) "No installations yet" else "No matching installations",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (instances.isEmpty()) {
                                    "Tap + New installation to set up a Vanilla, Fabric, Forge, NeoForge, Quilt, or OptiFine profile, or import a .mrpack modpack."
                                } else {
                                    "Try clearing the search query or switching filter pills."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = IceTextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredInstances, key = { it.id }) { inst ->
                    val isActive = inst.id == activeInstanceId
                    val loader = ModLoader.fromString(inst.modLoader)
                    val isLocallyInstalled = viewModel.iceCore.versionClient.isVersionInstalledLocally(
                        inst.id,
                        inst.minecraftVersion,
                        loader,
                        inst.loaderVersion
                    )
                    val manifestEntry = versions.firstOrNull { it.id == inst.minecraftVersion }
                    val ramGb = inst.allocatedRamMb / 1024.0
                    val ramLabel = if (ramGb % 1.0 == 0.0) "${ramGb.toInt()} GB" else "${"%.1f".format(ramGb)} GB"

                    Surface(
                        onClick = { viewModel.selectActiveInstance(inst) },
                        color = IceSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, if (isActive) IceCyan.copy(alpha = 0.65f) else IceOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("instance_card_${inst.id}")
                    ) {
                        val compact = IceThemeState.compactCards
                        Row(
                            modifier = Modifier.padding(if (compact) 9.dp else 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left Thumbnail
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 52.dp else 68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, IceOutline, RoundedCornerShape(14.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_ice_hero_banner_1797183457894),
                                    contentDescription = inst.name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }

                            // Middle Info Column
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = inst.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = IceTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        color = IceDeepBlue,
                                        shape = RoundedCornerShape(7.dp)
                                    ) {
                                        Text(
                                            text = "${loader.displayName}${if (inst.loaderVersion.isNotBlank()) " ${inst.loaderVersion.take(6)}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceCyan,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    Surface(
                                        color = IceSurfaceElevated,
                                        shape = RoundedCornerShape(7.dp)
                                    ) {
                                        Text(
                                            text = manifestEntry?.type?.replaceFirstChar { it.uppercase() } ?: "Release",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceTextSecondary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${inst.minecraftVersion} · $ramLabel · Java ${inst.javaVersion}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Right Actions Column
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isLocallyInstalled) {
                                    Surface(
                                        onClick = {
                                            viewModel.selectActiveInstance(inst)
                                            viewModel.launchInstance(inst, activeProfile)
                                        },
                                        color = IceCyan,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("install_instance_${inst.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play ${inst.name}",
                                                tint = IceOnAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Play",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = IceOnAccent
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        onClick = { viewModel.installOrRepairInstance(inst, manifestEntry) },
                                        enabled = downloadProgress == null,
                                        color = IceSurfaceElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("install_instance_${inst.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Install ${inst.name}",
                                                tint = IceCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Install",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = IceCyan
                                            )
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = {
                                            editingInstance = inst
                                            showCreateDialog = true
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit instance",
                                            tint = IceTextSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.duplicateInstance(inst) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Duplicate instance",
                                            tint = IceTextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = inst },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete instance",
                                            tint = IceCrimson.copy(alpha = 0.85f),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        InstanceEditorDialog(
            initial = editingInstance,
            versions = versions,
            maxSafeRamMb = viewModel.iceCore.memoryAdvisor.calculatePlan(hardware, PerformanceProfile.BALANCED).maxSafeHeapMb,
            onResolveLoaderVersion = { loader, mcVer -> viewModel.resolveSuggestedLoaderVersion(loader, mcVer) },
            suggestedOptiFine = { mcVer -> viewModel.iceCore.modrinthClient.suggestedOptiFineVersion(mcVer) },
            requiredJavaForMc = { mcVer -> viewModel.iceCore.javaRuntimeManager.requiredJavaMajorForMinecraft(mcVer) },
            onDismiss = { showCreateDialog = false },
            onSave = { saved, autoDownload ->
                viewModel.createOrUpdateInstance(saved, autoDownloadIfMissing = autoDownload)
                showCreateDialog = false
            }
        )
    }

    pendingDelete?.let { inst ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = IceSurface,
            title = { Text("Delete '${inst.name}'?") },
            text = { Text("This removes the saved profile configuration and all local instance worlds, mods, and configs.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteInstance(inst)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceCrimson, contentColor = IceVoid)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InstanceEditorDialog(
    initial: GameInstance?,
    versions: List<MinecraftVersionEntry>,
    maxSafeRamMb: Int,
    onResolveLoaderVersion: suspend (ModLoader, String) -> Result<String>,
    suggestedOptiFine: (String) -> String,
    requiredJavaForMc: (String) -> Int,
    onDismiss: () -> Unit,
    onSave: (GameInstance, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var mcVersion by remember { mutableStateOf(initial?.minecraftVersion ?: versions.firstOrNull { it.type == "release" }?.id ?: "1.21.4") }
    var modLoader by remember { mutableStateOf(ModLoader.fromString(initial?.modLoader ?: "VANILLA")) }
    var loaderVersion by remember { mutableStateOf(initial?.loaderVersion ?: "") }
    var javaMajor by remember { mutableStateOf(initial?.javaVersion?.toInt() ?: requiredJavaForMc(mcVersion)) }
    var backend by remember { mutableStateOf(GraphicsBackend.fromString(initial?.graphicsBackend ?: "AUTO")) }
    var gfxProfile by remember { mutableStateOf(GraphicsProfile.fromString(initial?.graphicsProfile ?: "BALANCED")) }
    var ramSlider by remember { mutableFloatStateOf((initial?.allocatedRamMb ?: 2048L).toFloat().coerceIn(768f, maxSafeRamMb.coerceAtLeast(2048).toFloat())) }
    var jvmArgs by remember { mutableStateOf(initial?.jvmArgs ?: "-XX:+UseG1GC -XX:MaxGCPauseMillis=30") }
    var showVersionPicker by remember { mutableStateOf(false) }

    val availableVersions = remember(versions) {
        if (versions.isNotEmpty()) versions else listOf(
            MinecraftVersionEntry("1.21.4", "release", "", "", ""),
            MinecraftVersionEntry("1.21.1", "release", "", "", ""),
            MinecraftVersionEntry("1.20.4", "release", "", "", ""),
            MinecraftVersionEntry("1.20.1", "release", "", "", ""),
            MinecraftVersionEntry("1.19.4", "release", "", "", ""),
            MinecraftVersionEntry("1.18.2", "release", "", "", ""),
            MinecraftVersionEntry("1.16.5", "release", "", "", ""),
            MinecraftVersionEntry("1.12.2", "release", "", "", ""),
            MinecraftVersionEntry("1.8.9", "release", "", "", ""),
            MinecraftVersionEntry("1.7.10", "release", "", "", "")
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IceSurface,
        title = { Text(if (initial == null) "New Installation" else "Edit Installation") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Instance Name") },
                    placeholder = { Text("Minecraft $mcVersion") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("instance_name_input")
                )

                OutlinedButton(
                    onClick = { showVersionPicker = true },
                    border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("open_version_picker_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Version: $mcVersion (${availableVersions.size} total)")
                }

                Text("Mod Loader", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ModLoader.entries) { loader ->
                        FilterChip(
                            selected = modLoader == loader,
                            onClick = {
                                modLoader = loader
                                if (loader == ModLoader.VANILLA) {
                                    loaderVersion = ""
                                } else {
                                    scope.launch {
                                        onResolveLoaderVersion(loader, mcVersion).onSuccess { loaderVersion = it }
                                    }
                                }
                            },
                            label = { Text(loader.displayName) }
                        )
                    }
                }
                if (modLoader != ModLoader.VANILLA) {
                    OutlinedTextField(
                        value = loaderVersion,
                        onValueChange = { loaderVersion = it },
                        label = { Text("${modLoader.displayName} Build Version") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (modLoader == ModLoader.OPTIFINE) {
                        Text(
                            text = "OptiFine runs best with GL4ES or MobileGlues; for modern Sodium/Iris shaders use Fabric.",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceAmber
                        )
                    }
                }

                Text("Java Runtime", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(8, 17, 21, 25)) { ver ->
                        FilterChip(
                            selected = javaMajor == ver,
                            onClick = { javaMajor = ver },
                            label = { Text("Java $ver") }
                        )
                    }
                }

                Text("Graphics Backend", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GraphicsBackend.entries) { b ->
                        FilterChip(
                            selected = backend == b,
                            onClick = { backend = b },
                            label = { Text(b.displayName.substringBefore(" (")) }
                        )
                    }
                }

                Text("Graphics Profile", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GraphicsProfile.entries) { p ->
                        FilterChip(
                            selected = gfxProfile == p,
                            onClick = { gfxProfile = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }

                Text(
                    text = "JVM Heap: ${ramSlider.roundToInt()} MB (Safe ceiling: $maxSafeRamMb MB)",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = ramSlider,
                    onValueChange = { ramSlider = (it / 128f).roundToInt() * 128f },
                    valueRange = 768f..maxSafeRamMb.coerceAtLeast(2048).toFloat()
                )

                OutlinedTextField(
                    value = jvmArgs,
                    onValueChange = { jvmArgs = it },
                    label = { Text("JVM Flags") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val result = (initial ?: GameInstance()).copy(
                            name = name.ifBlank { "Minecraft $mcVersion" },
                            minecraftVersion = mcVersion,
                            modLoader = modLoader.name,
                            loaderVersion = loaderVersion,
                            javaVersion = javaMajor.toLong(),
                            graphicsBackend = backend.name,
                            graphicsProfile = gfxProfile.name,
                            allocatedRamMb = ramSlider.roundToInt().toLong(),
                            resolutionScalePercent = gfxProfile.defaultScalePercent.toLong(),
                            jvmArgs = jvmArgs
                        )
                        onSave(result, false)
                    }
                ) {
                    Text("Save")
                }
                Button(
                    onClick = {
                        val result = (initial ?: GameInstance()).copy(
                            name = name.ifBlank { "Minecraft $mcVersion" },
                            minecraftVersion = mcVersion,
                            modLoader = modLoader.name,
                            loaderVersion = loaderVersion,
                            javaVersion = javaMajor.toLong(),
                            graphicsBackend = backend.name,
                            graphicsProfile = gfxProfile.name,
                            allocatedRamMb = ramSlider.roundToInt().toLong(),
                            resolutionScalePercent = gfxProfile.defaultScalePercent.toLong(),
                            jvmArgs = jvmArgs
                        )
                        onSave(result, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceOnAccent),
                    modifier = Modifier.testTag("save_instance_button")
                ) {
                    Text(if (initial == null) "Create & Install" else "Save & Verify")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showVersionPicker) {
        AllVersionsPickerDialog(
            versions = availableVersions,
            selectedVersion = mcVersion,
            onSelect = { chosen ->
                mcVersion = chosen.id
                javaMajor = requiredJavaForMc(chosen.id)
                if (modLoader == ModLoader.OPTIFINE) {
                    loaderVersion = suggestedOptiFine(chosen.id)
                }
                showVersionPicker = false
            },
            onDismiss = { showVersionPicker = false }
        )
    }
}

@Composable
private fun AllVersionsPickerDialog(
    versions: List<MinecraftVersionEntry>,
    selectedVersion: String,
    onSelect: (MinecraftVersionEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf(VersionFilterType.ALL) }

    val filtered = remember(versions, search, filterType) {
        val q = search.trim().lowercase()
        versions.filter { entry ->
            val typeMatches = when (filterType) {
                VersionFilterType.ALL -> true
                VersionFilterType.RELEASE -> entry.type == "release"
                VersionFilterType.SNAPSHOT -> entry.type == "snapshot"
                VersionFilterType.HISTORICAL -> entry.type == "old_beta" || entry.type == "old_alpha"
            }
            typeMatches && (q.isEmpty() || entry.id.lowercase().contains(q) || entry.type.lowercase().contains(q))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IceSurface,
        title = { Text("Select Minecraft Version (${filtered.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search version (e.g. 1.21.4, 1.12.2, 24w)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("version_search_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(VersionFilterType.entries) { ft ->
                        FilterChip(
                            selected = filterType == ft,
                            onClick = { filterType = ft },
                            label = { Text(ft.label) }
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        val isSelected = entry.id == selectedVersion
                        val typeColor = when (entry.type) {
                            "release" -> IceMint
                            "snapshot" -> IceCyan
                            else -> IceAmber
                        }
                        Surface(
                            color = if (isSelected) IceDeepBlue else IceSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSelected) IceCyan else IceOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(entry) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(entry.id, style = MaterialTheme.typography.titleSmall)
                                    if (entry.releaseTime.isNotBlank()) {
                                        Text(
                                            text = entry.releaseTime.take(10),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceTextSecondary
                                        )
                                    }
                                }
                                IceStatusBadge(
                                    label = entry.type.replace("old_", ""),
                                    color = typeColor,
                                    containerColor = IceVoid
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
