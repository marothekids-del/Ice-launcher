package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.GameInstance
import com.example.core.local.SavedServer
import com.example.features.worlds.LocalWorldInfo
import com.example.icecore.ProcessSessionState
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSectionHeader
import com.example.ui.components.IceSegmentedPillBar
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceSubScreenTopBar
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCrimsonContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WorldsAndServersScreen(
    viewModel: IceLauncherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        containerColor = IceVoid,
        topBar = {
            IceSubScreenTopBar(
                title = "Worlds & Servers",
                subtitle = "World backups, ZIP import/export & real TCP Server List Ping",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            IceSegmentedPillBar(
                options = listOf("Worlds", "Servers"),
                selectedIndex = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
            if (tab == 0) WorldsTab(viewModel) else ServersTab(viewModel)
        }
    }
}

@Composable
private fun WorldsTab(viewModel: IceLauncherViewModel) {
    val scope = rememberCoroutineScope()
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val worlds by viewModel.localWorlds.collectAsStateWithLifecycle()
    val backups by viewModel.worldBackups.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()

    val activeId = (profileState as? UiState.Success)?.data?.activeInstanceId
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance: GameInstance? = instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull()
    val isRunning = sessionState is ProcessSessionState.Running

    var pendingExportWorld by remember { mutableStateOf<String?>(null) }
    var renamingWorld by remember { mutableStateOf<LocalWorldInfo?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingDeleteWorld by remember { mutableStateOf<LocalWorldInfo?>(null) }

    LaunchedEffect(activeInstance?.id) {
        if (activeInstance != null) viewModel.refreshInstanceContents(activeInstance)
    }

    val importWorldPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && activeInstance != null) {
            scope.launch {
                val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance.id)
                viewModel.worldManager.importWorldZip(uri, dir, isRunning)
                    .onSuccess {
                        viewModel.refreshInstanceContents(activeInstance)
                        viewModel.showBanner("Imported world '$it'")
                    }
                    .onFailure { viewModel.showBanner("World import failed: ${it.localizedMessage}") }
            }
        }
    }

    val exportWorldPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        val folder = pendingExportWorld
        if (uri != null && folder != null && activeInstance != null) {
            scope.launch {
                val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance.id)
                viewModel.worldManager.exportWorldZip(dir, folder, uri, isRunning)
                    .onSuccess { viewModel.showBanner("Exported '$folder'") }
                    .onFailure { viewModel.showBanner("Export failed: ${it.localizedMessage}") }
            }
        }
        pendingExportWorld = null
    }

    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IceSectionHeader(
                title = "Instance Worlds",
                subtitle = activeInstance?.name ?: "Create an instance first",
                trailing = {
                    OutlinedButton(
                        onClick = { importWorldPicker.launch(arrayOf("application/zip", "*/*")) },
                        enabled = activeInstance != null && !isRunning,
                        border = BorderStroke(1.dp, IceCyan)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import ZIP")
                    }
                }
            )
        }

        if (isRunning) {
            item {
                IcePanelCard(borderColor = IceAmber) {
                    Text(
                        text = "World lock active: Stop the running Minecraft process before modifying, backing up, or deleting worlds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceAmber,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (worlds.isEmpty()) {
            item {
                IcePanelCard {
                    Text(
                        text = "No worlds found in saves/. Launch Minecraft or import a world ZIP archive.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(worlds, key = { it.folderName }) { world ->
                IcePanelCard(borderColor = if (world.lockedByActiveProcess) IceAmber else IceOutline) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(world.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${world.sizeBytes / 1024} KB • ${dateFmt.format(Date(world.lastModifiedMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IceStatusBadge(
                                label = if (world.hasLevelDat) "Valid World" else "Missing level.dat",
                                color = if (world.hasLevelDat) IceMint else IceAmber,
                                containerColor = if (world.hasLevelDat) IceMintContainer else IceAmberContainer
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                enabled = !isRunning && activeInstance != null,
                                onClick = {
                                    scope.launch {
                                        val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance!!.id)
                                        viewModel.worldManager.backupWorld(dir, world.folderName, isRunning)
                                            .onSuccess {
                                                viewModel.refreshInstanceContents(activeInstance)
                                                viewModel.showBanner("Created backup ${it.name}")
                                            }
                                            .onFailure { viewModel.showBanner(it.localizedMessage ?: "Backup failed") }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = "Backup world", tint = IceCyan)
                            }
                            IconButton(
                                enabled = !isRunning && activeInstance != null,
                                onClick = {
                                    pendingExportWorld = world.folderName
                                    exportWorldPicker.launch("${world.folderName}.zip")
                                }
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = "Export ZIP", tint = IceMint)
                            }
                            IconButton(
                                enabled = !isRunning && activeInstance != null,
                                onClick = {
                                    val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance!!.id)
                                    viewModel.worldManager.duplicateWorld(dir, world.folderName, isRunning)
                                    viewModel.refreshInstanceContents(activeInstance)
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate world", tint = IceCyan)
                            }
                            IconButton(
                                enabled = !isRunning && activeInstance != null,
                                onClick = {
                                    renamingWorld = world
                                    renameText = world.folderName
                                }
                            ) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename world", tint = IceAmber)
                            }
                            IconButton(
                                enabled = !isRunning && activeInstance != null,
                                onClick = { pendingDeleteWorld = world }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete world", tint = IceCrimson)
                            }
                        }
                    }
                }
            }
        }

        if (backups.isNotEmpty()) {
            item { Text("Local World Backups (${backups.size})", style = MaterialTheme.typography.titleSmall, color = IceCyan) }
            items(backups, key = { it.fileName }) { b ->
                IcePanelCard {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.fileName, style = MaterialTheme.typography.titleSmall)
                            Text("${b.sizeBytes / 1024} KB • ${dateFmt.format(Date(b.createdAtMs))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            enabled = activeInstance != null && !isRunning,
                            onClick = {
                                scope.launch {
                                    val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance!!.id)
                                    viewModel.worldManager.restoreBackup(b.fileName, dir, isRunning)
                                        .onSuccess {
                                            viewModel.refreshInstanceContents(activeInstance)
                                            viewModel.showBanner("Restored as '$it'")
                                        }
                                        .onFailure { viewModel.showBanner(it.localizedMessage ?: "Restore failed") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                    }
                }
            }
        }
    }

    renamingWorld?.let { w ->
        AlertDialog(
            onDismissRequest = { renamingWorld = null },
            containerColor = IceSurface,
            title = { Text("Rename '${w.folderName}'") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("New Folder Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (activeInstance != null) {
                        val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance.id)
                        viewModel.worldManager.renameWorld(dir, w.folderName, renameText, isRunning)
                            .onFailure { viewModel.showBanner(it.localizedMessage ?: "Rename failed") }
                        viewModel.refreshInstanceContents(activeInstance)
                    }
                    renamingWorld = null
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renamingWorld = null }) { Text("Cancel") } }
        )
    }

    pendingDeleteWorld?.let { w ->
        AlertDialog(
            onDismissRequest = { pendingDeleteWorld = null },
            containerColor = IceSurface,
            title = { Text("Delete world '${w.folderName}'?") },
            text = { Text("This permanently deletes the local saves directory unless backed up.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (activeInstance != null) {
                            val dir = viewModel.iceCore.versionClient.getInstanceDir(activeInstance.id)
                            viewModel.worldManager.deleteWorld(dir, w.folderName, isRunning)
                            viewModel.refreshInstanceContents(activeInstance)
                        }
                        pendingDeleteWorld = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceCrimson, contentColor = IceVoid)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteWorld = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ServersTab(viewModel: IceLauncherViewModel) {
    val serversState by viewModel.servers.collectAsStateWithLifecycle()
    val statuses by viewModel.serverStatuses.collectAsStateWithLifecycle()
    val servers = (serversState as? UiState.Success)?.data.orEmpty()

    var showEditor by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editAddress by remember { mutableStateOf("") }
    var editPort by remember { mutableStateOf("25565") }
    var editGroup by remember { mutableStateOf("Survival") }
    var editFav by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IceSectionHeader(
                title = "Minecraft Server Browser",
                subtitle = "Live TCP Server List Ping (SLP) with zero fake telemetry",
                trailing = {
                    Button(
                        onClick = {
                            editingId = ""
                            editName = ""
                            editAddress = ""
                            editPort = "25565"
                            editGroup = "Survival"
                            editFav = false
                            showEditor = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceVoid),
                        modifier = Modifier.testTag("add_server_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            )
        }

        if (servers.isEmpty()) {
            item {
                IcePanelCard {
                    Text(
                        text = "No saved servers yet. Add a Java Edition server address to ping its real player count and latency.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(servers, key = { it.id }) { srv ->
                val status = statuses["${srv.address}:${srv.port}"]
                IcePanelCard(borderColor = if (srv.favorite) IceAmber.copy(alpha = 0.6f) else IceOutline) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (srv.favorite) {
                                        Icon(Icons.Rounded.Star, contentDescription = "Favorite", tint = IceAmber, modifier = Modifier.size(16.dp))
                                    }
                                    Text(srv.name, style = MaterialTheme.typography.titleMedium)
                                }
                                Text("${srv.address}:${srv.port} • ${srv.groupName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.pingServer(srv.address, srv.port.toInt()) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Ping server", tint = IceCyan)
                            }
                            IconButton(onClick = { viewModel.deleteServer(srv.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete server", tint = IceCrimson)
                            }
                        }
                        if (status != null) {
                            if (status.online) {
                                IceStatusBadge(
                                    label = "Online • ${status.latencyMs}ms • ${status.onlinePlayers}/${status.maxPlayers} players • ${status.versionName}",
                                    color = IceMint,
                                    containerColor = IceMintContainer
                                )
                                if (status.motd.isNotBlank()) {
                                    Text(status.motd, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                IceStatusBadge(
                                    label = "Offline: ${status.errorMessage ?: "Unreachable"}",
                                    color = IceCrimson,
                                    containerColor = IceCrimsonContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = IceSurface,
            title = { Text("Save Minecraft Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Server Name") }, singleLine = true)
                    OutlinedTextField(value = editAddress, onValueChange = { editAddress = it }, label = { Text("Host / IP (e.g. mc.hypixel.net)") }, singleLine = true)
                    OutlinedTextField(value = editPort, onValueChange = { editPort = it }, label = { Text("Port") }, singleLine = true)
                    OutlinedTextField(value = editGroup, onValueChange = { editGroup = it }, label = { Text("Group") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Favorite", modifier = Modifier.weight(1f))
                        Switch(checked = editFav, onCheckedChange = { editFav = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveServer(
                            SavedServer(
                                id = editingId,
                                name = editName.ifBlank { editAddress },
                                address = editAddress,
                                port = editPort.toLongOrNull() ?: 25565L,
                                groupName = editGroup.ifBlank { "General" },
                                favorite = editFav
                            )
                        )
                        showEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceVoid)
                ) { Text("Save & Ping") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )
    }
}
