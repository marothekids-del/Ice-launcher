package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.AccountType
import com.example.core.local.IceLocalRepository
import com.example.features.skins.LocalCapeStyle
import com.example.features.skins.SkinBodyRegion
import com.example.features.skins.SkinCanvasState
import com.example.features.skins.SkinModelType
import com.example.features.skins.SkinPresetStyle
import com.example.features.skins.SkinTool
import com.example.ui.auth.MicrosoftLoginDialog
import com.example.ui.components.IceGradientPlayButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSectionHeader
import com.example.ui.components.IceSegmentedPillBar
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceSubScreenTopBar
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
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

@Composable
fun AccountsAndCosmeticsScreen(
    viewModel: IceLauncherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Accounts", "Skin Studio", "Capes")
    val showMsWebLogin by viewModel.showMsWebLogin.collectAsStateWithLifecycle()

    if (showMsWebLogin) {
        MicrosoftLoginDialog(
            onCodeCaptured = { code -> viewModel.submitMicrosoftAuthCode(code) },
            onError = { err ->
                viewModel.dismissMicrosoftLogin()
                viewModel.showBanner(err)
            },
            onDismiss = { viewModel.dismissMicrosoftLogin() }
        )
    }

    Scaffold(
        containerColor = IceVoid,
        topBar = {
            IceSubScreenTopBar(
                title = "Accounts & Cosmetics",
                subtitle = "Offline Player, Microsoft OAuth, 64x64 Skin Editor & Capes",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            IceSegmentedPillBar(
                options = tabs,
                selectedIndex = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
            when (tab) {
                0 -> AccountsHubTab(viewModel)
                1 -> SkinStudioTab(viewModel)
                else -> CapesTab(viewModel)
            }
        }
    }
}

@Composable
private fun AccountsHubTab(viewModel: IceLauncherViewModel) {
    val accounts by viewModel.allAccounts.collectAsStateWithLifecycle()
    val activeAcc by viewModel.activeAccount.collectAsStateWithLifecycle()
    val isMsBusy by viewModel.isMsAuthBusy.collectAsStateWithLifecycle()

    var offlineName by remember { mutableStateOf("") }
    val isOfflineValid = IceLocalRepository.isValidOfflineUsername(offlineName)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IcePanelCard(borderColor = IceOutline) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IceSectionHeader(
                        title = "Add Offline Username",
                        subtitle = "Play instantly with a Minecraft Java player name (3–16 chars)"
                    )
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { if (it.length <= 16) offlineName = it },
                        label = { Text("Minecraft Username") },
                        placeholder = { Text("Steve_ICE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("accounts_offline_input")
                    )
                    IceGradientPlayButton(
                        text = "Create & Activate Offline Profile",
                        icon = Icons.Rounded.Person,
                        enabled = isOfflineValid,
                        onClick = {
                            viewModel.signInWithOfflineUsername(offlineName)
                            offlineName = ""
                        },
                        modifier = Modifier.fillMaxWidth().testTag("accounts_offline_add_button")
                    )
                }
            }
        }

        item {
            IcePanelCard(borderColor = IceMint.copy(alpha = 0.45f)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IceSectionHeader(
                        title = "Official Microsoft Account",
                        subtitle = "Sign in directly via Xbox Live to sync official skins & capes"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.startMicrosoftLogin() },
                            enabled = !isMsBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = IceMint, contentColor = IceVoid),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ms_oauth_start_button")
                        ) {
                            if (isMsBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = IceVoid, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (isMsBusy) "Signing In..." else "Sign In Microsoft")
                        }
                        if (activeAcc?.type == AccountType.MICROSOFT) {
                            OutlinedButton(
                                onClick = { viewModel.refreshActiveMicrosoftProfile() },
                                enabled = !isMsBusy,
                                border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.6f)),
                                modifier = Modifier.height(48.dp).testTag("ms_sync_profile_button")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = "Sync Profile", tint = IceCyan)
                                Spacer(Modifier.width(4.dp))
                                Text("Sync")
                            }
                        }
                    }
                }
            }
        }

        if (accounts.isNotEmpty()) {
            item {
                Text("Saved Minecraft Profiles (${accounts.size})", style = MaterialTheme.typography.titleSmall, color = IceCyan)
            }
        }

        items(accounts, key = { it.id }) { acc ->
            val isActive = acc.id == activeAcc?.id
            val isMs = acc.type == AccountType.MICROSOFT
            IcePanelCard(
                borderColor = if (isActive) IceMint else IceOutlineSubtle,
                modifier = Modifier.clickable { viewModel.switchActiveAccount(acc) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isMs) Icons.Rounded.VerifiedUser else Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = if (isMs) IceMint else IceAmber
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(acc.username, style = MaterialTheme.typography.titleMedium)
                            IceStatusBadge(
                                label = if (isMs) "Microsoft" else "Offline",
                                color = if (isMs) IceMint else IceAmber,
                                containerColor = if (isMs) IceMintContainer else IceAmberContainer
                            )
                        }
                        Text("UUID: ${acc.uuid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IceStatusBadge(
                        label = if (isActive) "Active" else "Use",
                        color = if (isActive) IceMint else IceCyan,
                        containerColor = if (isActive) IceMintContainer else IceDeepBlue
                    )
                    IconButton(onClick = { viewModel.removeAccount(acc) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove account", tint = IceCrimson)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinStudioTab(viewModel: IceLauncherViewModel) {
    val scope = rememberCoroutineScope()
    val activeAcc by viewModel.activeAccount.collectAsStateWithLifecycle()
    val skinsState by viewModel.skins.collectAsStateWithLifecycle()
    val savedSkins = (skinsState as? UiState.Success)?.data.orEmpty()

    val skinCanvas = remember {
        SkinCanvasState().also { canvas ->
            viewModel.skinStorage.loadSkinBitmap("active_local_skin.png")?.let { bmp ->
                canvas.loadFromBitmap(bmp)
            }
        }
    }
    var revision by remember { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf(SkinTool.PENCIL) }
    var activeColor by remember { mutableStateOf(Color(0xFF38BDF8)) }
    var mirrorX by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(true) }
    var previewBack by remember { mutableStateOf(false) }
    var modelType by remember { mutableStateOf(SkinModelType.CLASSIC) }
    var region by remember { mutableStateOf(SkinBodyRegion.HEAD_FRONT) }
    var skinName by remember { mutableStateOf("ICE Pilot") }
    var lineStart by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var isSyncingSkin by remember { mutableStateOf(false) }

    val currentTool by rememberUpdatedState(activeTool)
    val currentColor by rememberUpdatedState(activeColor)
    val currentMirror by rememberUpdatedState(mirrorX)

    val palette = remember {
        listOf(
            Color(0xFF38BDF8), Color(0xFF0C4A6E), Color(0xFF2DD4BF), Color(0xFFFBBF24),
            Color(0xFFFB7185), Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFF0F172A),
            Color(0xFFE0B495), Color(0xFF8B5CF6), Color(0xFF22C55E), Color(0xFFDC2626)
        )
    }

    val pngImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.skinStorage.importPngFromUri(uri).onSuccess { bmp ->
                skinCanvas.loadFromBitmap(bmp)
                revision++
                viewModel.showBanner("Loaded PNG skin into editor")
            }.onFailure {
                viewModel.showBanner("Skin import failed: ${it.localizedMessage}")
            }
        }
    }

    val pngExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.skinStorage.exportPngToUri(uri, skinCanvas.toPngBytes())
                .onSuccess { viewModel.showBanner("Exported skin PNG") }
                .onFailure { viewModel.showBanner("Export failed: ${it.localizedMessage}") }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2.5D Preview + Actions
        item {
            IcePanelCard {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val rev = revision
                    Canvas(
                        modifier = Modifier
                            .size(92.dp, 132.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(IceVoid)
                            .border(1.dp, IceOutline, MaterialTheme.shapes.medium)
                            .clickable { previewBack = !previewBack }
                    ) {
                        val unit = size.width / 16f
                        fun drawRegion(sx: Int, sy: Int, w: Int, h: Int, dx: Float, dy: Float) {
                            for (py in 0 until h) {
                                for (px in 0 until w) {
                                    val argb = skinCanvas.getPixel(sx + px, sy + py)
                                    if ((argb ushr 24) > 0) {
                                        drawRect(
                                            color = Color(argb),
                                            topLeft = Offset((dx + px) * unit, (dy + py) * unit),
                                            size = Size(unit + 0.5f, unit + 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                        val armW = if (modelType == SkinModelType.SLIM) 3 else 4
                        if (!previewBack) {
                            drawRegion(8, 8, 8, 8, 4f, 1f) // Head Front
                            drawRegion(40, 8, 8, 8, 4f, 1f) // Head Hat Overlay
                            drawRegion(20, 20, 8, 12, 4f, 9f) // Torso Front
                            drawRegion(44, 20, armW, 12, (4 - armW).toFloat(), 9f) // Right Arm Front
                            drawRegion(36, 52, armW, 12, 12f, 9f) // Left Arm Front
                            drawRegion(4, 20, 4, 12, 4f, 21f) // Right Leg Front
                            drawRegion(20, 52, 4, 12, 8f, 21f) // Left Leg Front
                        } else {
                            drawRegion(24, 8, 8, 8, 4f, 1f) // Head Back
                            drawRegion(56, 8, 8, 8, 4f, 1f) // Head Hat Back
                            drawRegion(32, 20, 8, 12, 4f, 9f) // Torso Back
                            drawRegion(44, 52, armW, 12, (4 - armW).toFloat(), 9f) // Left Arm Back
                            drawRegion(52, 20, armW, 12, 12f, 9f) // Right Arm Back
                            drawRegion(28, 52, 4, 12, 4f, 21f) // Left Leg Back
                            drawRegion(12, 20, 4, 12, 8f, 21f) // Right Leg Back
                        }
                        if (rev < 0) Unit
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (previewBack) "Back View" else "Front View", style = MaterialTheme.typography.titleSmall)
                            IconButton(onClick = { previewBack = !previewBack }) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate preview", tint = IceCyan)
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SkinModelType.entries) { mt ->
                                FilterChip(
                                    selected = modelType == mt,
                                    onClick = { modelType = mt },
                                    label = { Text(mt.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    pngImportPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PNG")
                            }
                            OutlinedButton(
                                onClick = { pngExportPicker.launch("${skinName.replace(" ", "_")}.png") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export")
                            }
                        }
                        if (!activeAcc?.activeSkinUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val url = activeAcc?.activeSkinUrl ?: return@OutlinedButton
                                    isSyncingSkin = true
                                    scope.launch {
                                        viewModel.downloadAccountSkinBitmap(url)
                                            .onSuccess { bmp ->
                                                skinCanvas.loadFromBitmap(bmp)
                                                skinName = activeAcc?.username ?: "Account Skin"
                                                revision++
                                                viewModel.showBanner("Loaded ${activeAcc?.username}'s official skin")
                                            }
                                            .onFailure {
                                                viewModel.showBanner("Could not download skin: ${it.localizedMessage}")
                                            }
                                        isSyncingSkin = false
                                    }
                                },
                                enabled = !isSyncingSkin,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isSyncingSkin) "Loading..." else "Load Account Skin")
                            }
                        }
                    }
                }
            }
        }

        // Presets Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SkinPresetStyle.entries) { preset ->
                    OutlinedButton(
                        onClick = {
                            skinCanvas.loadPreset(preset)
                            skinName = preset.label
                            revision++
                        },
                        border = BorderStroke(1.dp, IceOutline)
                    ) {
                        Text("Preset: ${preset.label}")
                    }
                }
            }
        }

        // Body Region Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SkinBodyRegion.entries) { reg ->
                    FilterChip(
                        selected = region == reg,
                        onClick = {
                            region = reg
                            lineStart = null
                        },
                        label = { Text(reg.label) }
                    )
                }
            }
        }

        // Drawing Tools + Undo/Redo
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(SkinTool.entries) { tool ->
                        FilterChip(
                            selected = activeTool == tool,
                            onClick = {
                                activeTool = tool
                                lineStart = null
                            },
                            label = { Text(tool.name.replace("_", " ")) }
                        )
                    }
                }
                IconButton(onClick = { skinCanvas.undo(); revision++ }, enabled = skinCanvas.canUndo) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo pixel")
                }
                IconButton(onClick = { skinCanvas.redo(); revision++ }, enabled = skinCanvas.canRedo) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo pixel")
                }
            }
        }

        // Interactive Pixel Editor Canvas (Tap + Smooth Drag Strokes)
        item {
            val rev = revision
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.large)
                    .background(IceSurface)
                    .border(1.dp, IceOutline, MaterialTheme.shapes.large)
                    .pointerInput(region) {
                        detectTapGestures { offset ->
                            val px = (offset.x / size.width * region.width).toInt().coerceIn(0, region.width - 1) + region.baseX
                            val py = (offset.y / size.height * region.height).toInt().coerceIn(0, region.height - 1) + region.baseY
                            when (currentTool) {
                                SkinTool.LINE -> {
                                    val start = lineStart
                                    if (start == null) {
                                        lineStart = px to py
                                    } else {
                                        skinCanvas.applyLine(start.first, start.second, px, py, currentColor.toArgb(), currentMirror)
                                        lineStart = null
                                        revision++
                                    }
                                }
                                SkinTool.RECTANGLE -> {
                                    val start = lineStart
                                    if (start == null) {
                                        lineStart = px to py
                                    } else {
                                        skinCanvas.applyRectangle(start.first, start.second, px, py, currentColor.toArgb())
                                        lineStart = null
                                        revision++
                                    }
                                }
                                else -> {
                                    val picked = skinCanvas.applyPointTool(
                                        x = px,
                                        y = py,
                                        tool = currentTool,
                                        colorArgb = currentColor.toArgb(),
                                        mirrorX = currentMirror,
                                        regionWidth = region.width,
                                        regionOriginX = region.baseX
                                    )
                                    if (picked != null && (picked ushr 24) > 0) {
                                        activeColor = Color(picked)
                                        activeTool = SkinTool.PENCIL
                                    }
                                    revision++
                                }
                            }
                        }
                    }
                    .pointerInput(region) {
                        var lastCell: Pair<Int, Int>? = null
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                if (currentTool == SkinTool.PENCIL || currentTool == SkinTool.ERASER) {
                                    skinCanvas.beginStroke()
                                    val px = (startOffset.x / size.width * region.width).toInt().coerceIn(0, region.width - 1) + region.baseX
                                    val py = (startOffset.y / size.height * region.height).toInt().coerceIn(0, region.height - 1) + region.baseY
                                    skinCanvas.applyStrokePixel(
                                        x = px,
                                        y = py,
                                        erase = currentTool == SkinTool.ERASER,
                                        colorArgb = currentColor.toArgb(),
                                        mirrorX = currentMirror,
                                        regionWidth = region.width,
                                        regionOriginX = region.baseX
                                    )
                                    lastCell = px to py
                                    revision++
                                }
                            },
                            onDrag = { change, _ ->
                                if (currentTool == SkinTool.PENCIL || currentTool == SkinTool.ERASER) {
                                    change.consume()
                                    val px = (change.position.x / size.width * region.width).toInt().coerceIn(0, region.width - 1) + region.baseX
                                    val py = (change.position.y / size.height * region.height).toInt().coerceIn(0, region.height - 1) + region.baseY
                                    val next = px to py
                                    if (next != lastCell) {
                                        skinCanvas.applyStrokePixel(
                                            x = px,
                                            y = py,
                                            erase = currentTool == SkinTool.ERASER,
                                            colorArgb = currentColor.toArgb(),
                                            mirrorX = currentMirror,
                                            regionWidth = region.width,
                                            regionOriginX = region.baseX
                                        )
                                        lastCell = next
                                        revision++
                                    }
                                }
                            },
                            onDragEnd = { lastCell = null },
                            onDragCancel = { lastCell = null }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = size.width / region.width.toFloat()
                    val cellH = size.height / region.height.toFloat()
                    for (ry in 0 until region.height) {
                        for (rx in 0 until region.width) {
                            val argb = skinCanvas.getPixel(region.baseX + rx, region.baseY + ry)
                            val bg = if ((rx + ry) % 2 == 0) IceSurface else IceSurfaceElevated
                            drawRect(
                                color = bg,
                                topLeft = Offset(rx * cellW, ry * cellH),
                                size = Size(cellW, cellH)
                            )
                            if ((argb ushr 24) > 0) {
                                drawRect(
                                    color = Color(argb),
                                    topLeft = Offset(rx * cellW, ry * cellH),
                                    size = Size(cellW, cellH)
                                )
                            }
                            if (showGrid && region != SkinBodyRegion.FULL_SHEET) {
                                drawRect(
                                    color = IceOutline.copy(alpha = 0.35f),
                                    topLeft = Offset(rx * cellW, ry * cellH),
                                    size = Size(cellW, cellH),
                                    style = Stroke(1f)
                                )
                            }
                        }
                    }
                    if (rev < 0) Unit
                }
            }
        }

        // Color Palette, Grid & Mirror
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    items(palette) { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(if (activeColor == color) 2.5.dp else 1.dp, if (activeColor == color) Color.White else IceOutline, CircleShape)
                                .clickable { activeColor = color }
                        )
                    }
                }
                FilterChip(
                    selected = showGrid,
                    onClick = { showGrid = !showGrid },
                    label = { Text("Grid") }
                )
                FilterChip(
                    selected = mirrorX,
                    onClick = { mirrorX = !mirrorX },
                    leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Mirror") }
                )
            }
        }

        // Save Local & Upload to Microsoft Profile
        item {
            IcePanelCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = skinName,
                        onValueChange = { skinName = it },
                        label = { Text("Skin Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.saveSkinToLibrary(skinName, modelType.name, skinCanvas.toPngBytes(), uploadToMc = false) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Equip Local")
                        }
                        Button(
                            onClick = { viewModel.saveSkinToLibrary(skinName, modelType.name, skinCanvas.toPngBytes(), uploadToMc = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceVoid),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Upload MC")
                        }
                    }
                }
            }
        }

        if (savedSkins.isNotEmpty()) {
            item { Text("Saved Skin Library (${savedSkins.size})", style = MaterialTheme.typography.titleSmall, color = IceCyan) }
            items(savedSkins, key = { it.id }) { saved ->
                val bmp = remember(saved.localFileName) {
                    viewModel.skinStorage.loadSkinBitmap(saved.localFileName)
                }
                IcePanelCard {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (bmp != null) {
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            Canvas(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, IceOutline, RoundedCornerShape(8.dp))
                            ) {
                                drawImage(
                                    image = imgBmp,
                                    srcOffset = IntOffset(8, 8),
                                    srcSize = IntSize(8, 8),
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                                    filterQuality = FilterQuality.None
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(saved.name, style = MaterialTheme.typography.titleSmall)
                            Text("${saved.modelType} • Saved", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = {
                            if (bmp != null) {
                                skinCanvas.loadFromBitmap(bmp)
                                skinName = saved.name
                                revision++
                                viewModel.equipSavedSkinLocally(saved)
                            }
                        }) {
                            Text("Equip")
                        }
                        IconButton(onClick = { viewModel.deleteSkin(saved) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete skin", tint = IceCrimson)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapesTab(viewModel: IceLauncherViewModel) {
    val activeAcc by viewModel.activeAccount.collectAsStateWithLifecycle()
    val isMsBusy by viewModel.isMsAuthBusy.collectAsStateWithLifecycle()
    val activeStyle by viewModel.activeLocalCapeStyle.collectAsStateWithLifecycle()
    val customLocalCape by viewModel.customLocalCapeBitmap.collectAsStateWithLifecycle()

    val customCapePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importCustomLocalCape(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IceSectionHeader(
                title = "Official Microsoft Capes",
                subtitle = "Verified from Minecraft Services — equip or hide directly",
                trailing = if (activeAcc?.type == AccountType.MICROSOFT) {
                    {
                        OutlinedButton(
                            onClick = { viewModel.refreshActiveMicrosoftProfile() },
                            enabled = !isMsBusy
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }
                } else null
            )
        }
        if (activeAcc == null || activeAcc?.type != AccountType.MICROSOFT) {
            item {
                IcePanelCard {
                    Text(
                        "Switch to an official Microsoft Minecraft account in the Accounts tab to inspect and equip your official Mojang capes.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (activeAcc!!.capes.isEmpty()) {
            item {
                IcePanelCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "No official capes found on ${activeAcc!!.username}. Tap Sync above if you recently claimed a cape.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            items(activeAcc!!.capes, key = { it.id }) { cape ->
                val isActiveCape = cape.state.equals("ACTIVE", ignoreCase = true)
                val capeBitmap by produceState<Bitmap?>(initialValue = null, cape.url) {
                    if (cape.url.isNotBlank()) {
                        value = viewModel.downloadAccountSkinBitmap(cape.url).getOrNull()
                    }
                }

                IcePanelCard(borderColor = if (isActiveCape) IceMint else IceOutline) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CapeFrontThumbnail(bitmap = capeBitmap)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(cape.alias, style = MaterialTheme.typography.titleSmall)
                            IceStatusBadge(
                                label = if (isActiveCape) "Equipped" else "Available",
                                color = if (isActiveCape) IceMint else IceCyan,
                                containerColor = if (isActiveCape) IceMintContainer else IceDeepBlue
                            )
                        }
                        if (isActiveCape) {
                            OutlinedButton(
                                onClick = { viewModel.hideOfficialCape() },
                                enabled = !isMsBusy
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hide")
                            }
                        } else {
                            Button(
                                onClick = { viewModel.equipOfficialCape(cape.id) },
                                enabled = !isMsBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = IceMint, contentColor = IceVoid)
                            ) {
                                Text("Equip")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            IceSectionHeader(
                title = "Local Cosmetic Capes",
                subtitle = "Saved locally and rendered in offline/local preview",
                trailing = {
                    OutlinedButton(
                        onClick = {
                            customCapePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom PNG")
                    }
                }
            )
        }

        if (customLocalCape != null) {
            item {
                IcePanelCard(borderColor = IceCyan.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CapeFrontThumbnail(bitmap = customLocalCape)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Active Local Cape", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                            Text(
                                "Stored in local cosmetics cache for singleplayer & launcher preview.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Active local cape", tint = IceCyan)
                    }
                }
            }
        }

        items(LocalCapeStyle.entries, key = { it.id }) { style ->
            val previewBmp = remember(style) { viewModel.skinStorage.generateLocalCapeBitmap(style) }
            val selected = activeStyle == style
            IcePanelCard(
                borderColor = if (selected) IceAmber else IceOutlineSubtle,
                modifier = Modifier.clickable { viewModel.selectLocalCapeStyle(style) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CapeFrontThumbnail(bitmap = previewBmp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(style.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(style.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IceStatusBadge(
                        label = if (selected) "Selected" else "Equip",
                        color = if (selected) IceAmber else IceCyan,
                        containerColor = if (selected) IceAmberContainer else IceDeepBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun CapeFrontThumbnail(bitmap: Bitmap?) {
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(IceVoid)
            .border(1.dp, IceOutline, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IceCyan)
        } else {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            val srcW = if (bitmap.width >= 64) 10 else bitmap.width.coerceAtLeast(1)
            val srcH = if (bitmap.height >= 32) 16 else bitmap.height.coerceAtLeast(1)
            val offX = if (bitmap.width >= 64) 1 else 0
            val offY = if (bitmap.height >= 32) 1 else 0
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = img,
                    srcOffset = IntOffset(offX, offY),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}
