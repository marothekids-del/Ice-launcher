package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.GameInstance
import com.example.features.files.InstanceFileEntry
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSubScreenTopBar
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FileManagerScreen(
    viewModel: IceLauncherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()

    val activeId = (profileState as? UiState.Success)?.data?.activeInstanceId
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance: GameInstance? = instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull()

    val rootDir = remember(activeInstance?.id) {
        viewModel.iceCore.versionClient.getInstanceDir(activeInstance?.id ?: "default")
    }

    var currentDir by remember(rootDir) { mutableStateOf(rootDir) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<InstanceFileEntry?>(null) }
    var renameTarget by remember { mutableStateOf<InstanceFileEntry?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    val entries = remember(currentDir, searchQuery, refreshTick) {
        viewModel.fileManager.listEntries(currentDir, searchQuery)
    }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                viewModel.fileManager.importFromUri(uri, currentDir, "imported_file")
                    .onSuccess {
                        refreshTick++
                        viewModel.showBanner("Imported ${it.name}")
                    }
                    .onFailure { viewModel.showBanner("Import failed: ${it.localizedMessage}") }
            }
        }
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val src = pendingExportFile
        if (uri != null && src != null) {
            scope.launch {
                viewModel.fileManager.exportToUri(src, uri)
                    .onSuccess { viewModel.showBanner("Exported ${src.name}") }
                    .onFailure { viewModel.showBanner("Export failed: ${it.localizedMessage}") }
            }
        }
        pendingExportFile = null
    }

    val quickFolders = remember { listOf("", "mods", "config", "resourcepacks", "shaderpacks", "saves", "screenshots", "logs", "versions") }

    Scaffold(
        containerColor = IceVoid,
        topBar = {
            IceSubScreenTopBar(
                title = "Minecraft File Manager",
                subtitle = currentDir.relativeToOrNull(rootDir)?.path?.ifBlank { activeInstance?.name ?: "root" } ?: currentDir.name,
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickFolders) { sub ->
                        val target = if (sub.isEmpty()) rootDir else File(rootDir, sub).apply { mkdirs() }
                        FilterChip(
                            selected = currentDir.canonicalPath == target.canonicalPath,
                            onClick = { currentDir = target },
                            label = { Text(if (sub.isEmpty()) "root" else sub) }
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Filter files") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentDir.canonicalPath != rootDir.canonicalPath) {
                        IconButton(onClick = { currentDir.parentFile?.let { currentDir = it } }) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Parent folder", tint = IceCyan)
                        }
                    }
                    IconButton(onClick = { showNewFolder = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder", tint = IceMint)
                    }
                    IconButton(onClick = { importPicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import file", tint = IceCyan)
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    IcePanelCard {
                        Text(
                            text = "Directory is empty.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(entries, key = { it.absolutePath }) { entry ->
                    IcePanelCard(
                        modifier = Modifier.clickable {
                            if (entry.isDirectory) currentDir = File(entry.absolutePath)
                            else selectedEntry = entry
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) IceAmber else IceCyan
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (entry.isDirectory) "Directory" else "${entry.sizeBytes / 1024} KB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { selectedEntry = entry }) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "File actions", tint = IceCyan)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
            containerColor = IceSurface,
            title = { Text("Create Folder") },
            text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, label = { Text("Folder Name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    viewModel.fileManager.createFolder(currentDir, newFolderName)
                        .onFailure { viewModel.showBanner(it.localizedMessage ?: "Failed") }
                    newFolderName = ""
                    showNewFolder = false
                    refreshTick++
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolder = false }) { Text("Cancel") } }
        )
    }

    selectedEntry?.let { entry ->
        val file = File(entry.absolutePath)
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            containerColor = IceSurface,
            title = { Text(entry.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            renameTarget = entry
                            renameValue = entry.name
                            selectedEntry = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rename")
                    }
                    if (!entry.isDirectory) {
                        OutlinedButton(
                            onClick = {
                                pendingExportFile = file
                                exportPicker.launch(entry.name)
                                selectedEntry = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export via SAF")
                        }
                    }
                    if (entry.name.endsWith(".zip", true)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    viewModel.fileManager.extractZip(file, File(currentDir, file.nameWithoutExtension))
                                        .onSuccess { viewModel.showBanner("Extracted $it file(s)") }
                                        .onFailure { viewModel.showBanner("Extract failed: ${it.localizedMessage}") }
                                    refreshTick++
                                }
                                selectedEntry = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Extract ZIP Here")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    viewModel.fileManager.compressToZip(file, File(currentDir, "${file.name}.zip"))
                                        .onSuccess { viewModel.showBanner("Compressed to ${it.name}") }
                                    refreshTick++
                                }
                                selectedEntry = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Compress to ZIP")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val modsDir = File(rootDir, "mods").apply { mkdirs() }
                            viewModel.fileManager.moveEntry(file, modsDir)
                            refreshTick++
                            selectedEntry = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Move to mods/")
                    }
                    Button(
                        onClick = {
                            viewModel.fileManager.deleteEntry(file)
                            refreshTick++
                            selectedEntry = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IceCrimson, contentColor = IceVoid),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Permanently")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedEntry = null }) { Text("Close") } }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = IceSurface,
            title = { Text("Rename '${target.name}'") },
            text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    viewModel.fileManager.renameEntry(File(target.absolutePath), renameValue)
                    refreshTick++
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }
}
