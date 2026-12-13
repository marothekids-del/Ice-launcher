package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.local.GameInstance
import com.example.features.packs.ShaderQualityPreset
import com.example.icecore.GraphicsBackend
import com.example.icecore.ModLoader
import com.example.icecore.ModrinthProjectHit
import com.example.icecore.ModrinthProjectType
import com.example.icecore.ModrinthVersionInfo
import com.example.ui.components.IceGradientPlayButton
import com.example.ui.components.IceIconSquareButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSecondaryButton
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceToggleSwitch
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModsScreen(
    viewModel: IceLauncherViewModel,
    initialProjectType: ModrinthProjectType = ModrinthProjectType.MOD
) {
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val modrinthResults by viewModel.modrinthResults.collectAsStateWithLifecycle()
    val selectedVersionsState by viewModel.selectedProjectVersions.collectAsStateWithLifecycle()
    val installedMods by viewModel.installedMods.collectAsStateWithLifecycle()
    val installedResourcePacks by viewModel.installedResourcePacks.collectAsStateWithLifecycle()
    val installedShaderPacks by viewModel.installedShaderPacks.collectAsStateWithLifecycle()

    val activeId = (profileState as? UiState.Success)?.data?.activeInstanceId
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance: GameInstance? = instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull()

    val tabs = remember {
        listOf(
            ModrinthProjectType.MOD,
            ModrinthProjectType.SHADER,
            ModrinthProjectType.RESOURCE_PACK,
            ModrinthProjectType.MODPACK
        )
    }
    var selectedTab by remember { mutableIntStateOf(tabs.indexOf(initialProjectType).coerceAtLeast(0)) }
    LaunchedEffect(initialProjectType) {
        val idx = tabs.indexOf(initialProjectType)
        if (idx >= 0) selectedTab = idx
    }
    val activeType = tabs[selectedTab]
    var query by remember { mutableStateOf("") }
    var filterByInstance by remember { mutableStateOf(true) }
    var selectedHit by remember { mutableStateOf<ModrinthProjectHit?>(null) }

    fun triggerSearch() {
        viewModel.searchModrinth(
            query = query,
            type = activeType,
            mcVersion = if (filterByInstance) activeInstance?.minecraftVersion else null,
            loader = if (filterByInstance && activeInstance != null) ModLoader.fromString(activeInstance.modLoader) else null
        )
    }

    LaunchedEffect(activeInstance?.id) {
        if (activeInstance != null) viewModel.refreshInstanceContents(activeInstance)
    }

    LaunchedEffect(activeType, filterByInstance) {
        triggerSearch()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // 1. Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Mods",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = IceTextPrimary
                )
                Text(
                    text = activeInstance?.let {
                        "${ModLoader.fromString(it.modLoader).displayName} ${it.minecraftVersion} · ${installedMods.count { m -> m.enabled }} active"
                    } ?: "Create an instance in Library to manage mods",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IceIconSquareButton(
                icon = Icons.Rounded.Tune,
                contentDescription = "Toggle instance filter",
                tint = if (filterByInstance) IceCyan else IceTextSecondary,
                containerColor = if (filterByInstance) IceDeepBlue else IceSurface,
                onClick = { filterByInstance = !filterByInstance },
                modifier = Modifier.testTag("mods_filter_toggle")
            )
        }

        // 2. Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search ${activeType.label.lowercase()}", color = IceTextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = IceTextSecondary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = IceSurface,
                    unfocusedContainerColor = IceSurface,
                    focusedBorderColor = IceCyan,
                    unfocusedBorderColor = IceOutline
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("modrinth_search_input")
            )
            IceIconSquareButton(
                icon = Icons.Rounded.Search,
                contentDescription = "Search Modrinth",
                tint = IceTextPrimary,
                containerColor = IceCyan,
                onClick = { triggerSearch() },
                modifier = Modifier
                    .size(52.dp)
                    .testTag("modrinth_search_button")
            )
        }

        Spacer(Modifier.height(10.dp))

        // 3. Underline Tabs (Mods · Shaders · Resource Packs · Modpacks)
        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = IceVoid,
            contentColor = IceTextPrimary,
            divider = { HorizontalDivider(color = IceOutlineSubtle) },
            indicator = {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selectedTab),
                    height = 2.dp,
                    color = IceCyan
                )
            },
            modifier = Modifier.testTag("mods_tab_${activeType.facetValue}")
        ) {
            tabs.forEachIndexed { idx, type ->
                val selected = idx == selectedTab
                Tab(
                    selected = selected,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) IceTextPrimary else IceTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        // 4. Content List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeType == ModrinthProjectType.SHADER && activeInstance != null) {
                item {
                    val backend = GraphicsBackend.fromString(activeInstance.graphicsBackend)
                    IcePanelCard(
                        borderColor = if (backend == GraphicsBackend.GL4ES || backend == GraphicsBackend.VIRGL) IceAmber else IceOutline
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Iris / Shader Quality Preset", style = MaterialTheme.typography.titleSmall)
                            if (backend == GraphicsBackend.GL4ES || backend == GraphicsBackend.VIRGL) {
                                Text(
                                    text = "Warning: ${backend.displayName} has limited shader support. Switch instance to MobileGlues or Zink+Turnip.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceAmber
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ShaderQualityPreset.entries) { preset ->
                                    OutlinedButton(
                                        onClick = { viewModel.applyShaderPreset(activeInstance, preset) },
                                        border = BorderStroke(1.dp, IceOutline)
                                    ) {
                                        Text(preset.displayName, color = IceCyan)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Local Installed Content Section
            if (activeInstance != null) {
                when (activeType) {
                    ModrinthProjectType.MOD -> if (installedMods.isNotEmpty()) {
                        item {
                            Text(
                                text = "Installed (${installedMods.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = IceTextSecondary
                            )
                        }
                        items(installedMods, key = { it.absolutePath }) { mod ->
                            Surface(
                                color = IceSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, if (mod.isDuplicate) IceAmber else IceOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    ModMonogramBox(title = mod.displayName)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = mod.displayName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = IceTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (mod.isDuplicate) {
                                                IceStatusBadge("Duplicate", color = IceAmber, containerColor = IceAmberContainer)
                                            }
                                        }
                                        Text(
                                            text = "${mod.version} · ${mod.modId}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IceTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.packManager.deleteFile(mod.absolutePath)
                                            viewModel.refreshInstanceContents(activeInstance)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete mod", tint = IceTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    IceToggleSwitch(
                                        checked = mod.enabled,
                                        onCheckedChange = {
                                            viewModel.packManager.toggleModEnabled(mod)
                                            viewModel.refreshInstanceContents(activeInstance)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    ModrinthProjectType.RESOURCE_PACK -> if (installedResourcePacks.isNotEmpty()) {
                        item { Text("Installed Resource Packs (${installedResourcePacks.size})", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary) }
                        items(installedResourcePacks, key = { it.absolutePath }) { pack ->
                            LocalPackRow(
                                title = pack.displayName,
                                subtitle = "#${pack.priorityOrder} · ${pack.description}",
                                enabled = pack.enabled,
                                warning = pack.warning,
                                onToggle = {
                                    viewModel.packManager.togglePackEnabled(pack)
                                    viewModel.refreshInstanceContents(activeInstance)
                                },
                                onDelete = {
                                    viewModel.packManager.deleteFile(pack.absolutePath)
                                    viewModel.refreshInstanceContents(activeInstance)
                                }
                            )
                        }
                    }
                    ModrinthProjectType.SHADER -> if (installedShaderPacks.isNotEmpty()) {
                        item { Text("Installed Shaders (${installedShaderPacks.size})", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary) }
                        items(installedShaderPacks, key = { it.absolutePath }) { pack ->
                            LocalPackRow(
                                title = pack.displayName,
                                subtitle = pack.description,
                                enabled = pack.enabled,
                                warning = pack.warning,
                                onToggle = {
                                    viewModel.packManager.togglePackEnabled(pack)
                                    viewModel.refreshInstanceContents(activeInstance)
                                },
                                onDelete = {
                                    viewModel.packManager.deleteFile(pack.absolutePath)
                                    viewModel.refreshInstanceContents(activeInstance)
                                }
                            )
                        }
                    }
                    ModrinthProjectType.MODPACK -> Unit
                }
            }

            // Modrinth Catalog Header
            item {
                Text(
                    text = if (filterByInstance && activeInstance != null) {
                        "Browse Modrinth (${activeInstance.minecraftVersion})"
                    } else {
                        "Browse Modrinth (All versions)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = IceTextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            when (val res = modrinthResults) {
                UiState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = IceCyan)
                    }
                }
                is UiState.Error -> item {
                    Text(res.message, style = MaterialTheme.typography.bodySmall, color = IceCrimson)
                }
                is UiState.Success -> {
                    items(res.data, key = { it.projectId }) { hit ->
                        Surface(
                            onClick = {
                                selectedHit = hit
                                viewModel.loadProjectVersions(
                                    projectId = hit.projectId,
                                    mcVersion = if (filterByInstance) activeInstance?.minecraftVersion else null,
                                    loader = if (filterByInstance && activeInstance != null) ModLoader.fromString(activeInstance.modLoader) else null
                                )
                            },
                            color = IceSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, IceOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (hit.iconUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = hit.iconUrl,
                                        contentDescription = hit.title,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(IceSurfaceElevated),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    ModMonogramBox(title = hit.title)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = hit.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = IceTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "by ${hit.author} · ${formatDownloads(hit.downloads)} downloads",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IceTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = "Inspect ${hit.title}",
                                    tint = IceTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sleek ModalBottomSheet matching the Sodium 0.6.13 sheet in reference Screen 03
    selectedHit?.let { hit ->
        var chosenVersion by remember(hit.projectId) { mutableStateOf<ModrinthVersionInfo?>(null) }
        val versionsList = (selectedVersionsState as? UiState.Success)?.data.orEmpty()
        val effectiveVersion = chosenVersion ?: versionsList.firstOrNull()

        ModalBottomSheet(
            onDismissRequest = { selectedHit = null },
            containerColor = IceSurface,
            contentColor = IceTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (hit.iconUrl.isNotBlank()) {
                        AsyncImage(
                            model = hit.iconUrl,
                            contentDescription = hit.title,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(IceSurfaceElevated),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        ModMonogramBox(title = hit.title, sizeDp = 52)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (effectiveVersion != null) "${hit.title} ${effectiveVersion.versionNumber}" else hit.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = IceTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${hit.projectType.replaceFirstChar { it.uppercase() }} · by ${hit.author}",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compatibility pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = IceMintContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IceMint.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = IceMint, modifier = Modifier.size(14.dp))
                            Text(
                                text = activeInstance?.let { "Compatible with ${it.minecraftVersion}" } ?: "Select an instance",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceMint
                            )
                        }
                    }
                    Surface(
                        color = IceSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IceOutline)
                    ) {
                        Text(
                            text = activeInstance?.let { ModLoader.fromString(it.modLoader).displayName } ?: "Modrinth",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceTextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                when (val vers = selectedVersionsState) {
                    UiState.Loading -> Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = IceCyan)
                    }
                    is UiState.Error -> Text(vers.message, style = MaterialTheme.typography.bodySmall, color = IceCrimson)
                    is UiState.Success -> {
                        if (vers.data.isEmpty()) {
                            Text(
                                text = "No compatible builds found for this instance's MC version or mod loader.",
                                style = MaterialTheme.typography.bodySmall,
                                color = IceAmber
                            )
                        } else {
                            // 3-Column Stats Box (Size · Downloads · Version)
                            Surface(
                                color = IceSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, IceOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val sizeBytes = effectiveVersion?.fileSizeBytes ?: 0L
                                    val sizeText = if (sizeBytes >= 1_048_576L) {
                                        "${"%.1f".format(sizeBytes / 1_048_576.0)} MB"
                                    } else {
                                        "${(sizeBytes / 1024L).coerceAtLeast(1)} KB"
                                    }
                                    SheetStatColumn(label = "Size", value = sizeText)
                                    SheetStatColumn(label = "Downloads", value = formatDownloads(hit.downloads))
                                    SheetStatColumn(label = "Build", value = effectiveVersion?.versionNumber?.take(10) ?: "—")
                                }
                            }

                            if (vers.data.size > 1) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(vers.data.take(8), key = { it.id }) { ver ->
                                        val isPicked = ver.id == effectiveVersion?.id
                                        Surface(
                                            onClick = { chosenVersion = ver },
                                            color = if (isPicked) IceDeepBlue else IceSurfaceElevated,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (isPicked) IceCyan else IceOutline)
                                        ) {
                                            Text(
                                                text = ver.versionNumber,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isPicked) IceCyan else IceTextSecondary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom 2-Button Action Row (Cancel + Install)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IceSecondaryButton(
                        text = "Cancel",
                        onClick = { selectedHit = null },
                        modifier = Modifier.weight(1f)
                    )
                    IceGradientPlayButton(
                        text = "Install",
                        icon = Icons.Rounded.Download,
                        enabled = effectiveVersion != null && activeInstance != null,
                        onClick = {
                            if (activeInstance != null && effectiveVersion != null) {
                                viewModel.installModrinthVersion(activeInstance, activeType, effectiveVersion)
                            }
                            selectedHit = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mod_sheet_install_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun ModMonogramBox(title: String, sizeDp: Int = 44) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(IceSurfaceElevated)
            .border(1.dp, IceOutline, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.trim().firstOrNull()?.uppercase() ?: "M",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = IceTextPrimary
        )
    }
}

@Composable
private fun SheetStatColumn(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = IceTextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = IceTextPrimary)
    }
}

private fun formatDownloads(count: Long): String = when {
    count >= 1_000_000 -> "${"%.1f".format(count / 1_000_000.0)}M"
    count >= 1_000 -> "${"%.1f".format(count / 1_000.0)}K"
    else -> count.toString()
}

@Composable
private fun LocalPackRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    warning: String?,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = IceSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (warning != null) IceAmber else IceOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModMonogramBox(title = title)
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = IceTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = IceTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete pack", tint = IceTextSecondary, modifier = Modifier.size(18.dp))
                }
                IceToggleSwitch(checked = enabled, onCheckedChange = { onToggle() })
            }
            if (!warning.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = IceAmber, modifier = Modifier.size(14.dp))
                    Text(warning, style = MaterialTheme.typography.labelSmall, color = IceAmber)
                }
            }
        }
    }
}
