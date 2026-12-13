package com.example.ui.screens

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.local.ControlLayout
import com.example.features.controls.ButtonShape
import com.example.features.controls.ControlActionType
import com.example.features.controls.ControlPreset
import com.example.features.controls.GamepadSettings
import com.example.features.controls.JoystickMode
import com.example.features.controls.TapBehavior
import com.example.features.controls.TouchButtonConfig
import com.example.features.controls.TouchControlCodec
import com.example.ui.components.IceGradientPlayButton
import com.example.ui.components.IceIconSquareButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSecondaryButton
import com.example.ui.components.IceSectionHeader
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceToggleSwitch
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceSurfaceHighest
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

@Composable
fun ControlsScreen(
    viewModel: IceLauncherViewModel
) {
    val context = LocalContext.current
    val layoutsState by viewModel.controlLayouts.collectAsStateWithLifecycle()
    val savedLayouts = (layoutsState as? UiState.Success)?.data.orEmpty()

    var subTab by remember { mutableIntStateOf(0) } // 0 = Touch Studio, 1 = Hardware & Gamepad

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        if (subTab == 0) {
            TouchControlStudioTab(
                savedLayouts = savedLayouts,
                onSaveLayout = { viewModel.saveControlLayout(it) },
                onShowBanner = { viewModel.showBanner(it) },
                onOpenHardware = { subTab = 1 },
                context = context
            )
        } else {
            HardwareControlsTab(onBackToTouch = { subTab = 0 })
        }
    }
}

@Composable
private fun TouchControlStudioTab(
    savedLayouts: List<ControlLayout>,
    onSaveLayout: (ControlLayout) -> Unit,
    onShowBanner: (String) -> Unit,
    onOpenHardware: () -> Unit,
    context: android.content.Context
) {
    var activeLayoutId by remember { mutableStateOf("") }
    var activePreset by remember { mutableStateOf(ControlPreset.DEFAULT) }
    var layoutName by remember { mutableStateOf("Default Layout") }
    var leftHanded by remember { mutableStateOf(false) }
    var joystickMode by remember { mutableStateOf(JoystickMode.FIXED) }
    var cameraSens by remember { mutableFloatStateOf(1.0f) }
    var mouseSens by remember { mutableFloatStateOf(1.0f) }
    var touchAccel by remember { mutableStateOf(true) }
    var gridSnap by remember { mutableStateOf(true) }
    var testMode by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var testedButtonId by remember { mutableStateOf<String?>(null) }

    var buttons by remember { mutableStateOf(TouchControlCodec.presetButtons(ControlPreset.DEFAULT, false)) }
    val undoStack = remember { mutableStateListOf<List<TouchButtonConfig>>() }
    val redoStack = remember { mutableStateListOf<List<TouchButtonConfig>>() }
    var selectedButtonId by remember { mutableStateOf<String?>(buttons.firstOrNull()?.id) }

    fun pushUndo(next: List<TouchButtonConfig>) {
        if (undoStack.size >= 25) undoStack.removeAt(0)
        undoStack.add(buttons)
        redoStack.clear()
        buttons = next
    }

    LaunchedEffect(savedLayouts) {
        if (activeLayoutId.isBlank() && savedLayouts.isNotEmpty()) {
            val first = savedLayouts.first()
            activeLayoutId = first.id
            layoutName = first.name
            activePreset = ControlPreset.entries.firstOrNull { it.name == first.presetType } ?: ControlPreset.CUSTOM
            leftHanded = first.leftHanded
            joystickMode = JoystickMode.entries.firstOrNull { it.name == first.joystickMode } ?: JoystickMode.FIXED
            cameraSens = first.cameraSensitivity.toFloat()
            mouseSens = first.mouseSensitivity.toFloat()
            touchAccel = first.touchAcceleration
            buttons = TouchControlCodec.decodeButtons(first.buttonsJson)
            selectedButtonId = buttons.firstOrNull()?.id
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
            }.onSuccess { raw ->
                if (raw.isNotBlank()) {
                    pushUndo(TouchControlCodec.decodeButtons(raw))
                    onShowBanner("Imported Touch Control JSON")
                }
            }.onFailure { onShowBanner("Import failed: ${it.localizedMessage}") }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(TouchControlCodec.encodeButtons(buttons))
                }
            }.onSuccess { onShowBanner("Exported Touch Control JSON") }
                .onFailure { onShowBanner("Export failed: ${it.localizedMessage}") }
        }
    }

    val selectedBtn = buttons.firstOrNull { it.id == selectedButtonId } ?: buttons.firstOrNull()
    val presetChoices = listOf(ControlPreset.DEFAULT, ControlPreset.PVP, ControlPreset.SURVIVAL, ControlPreset.CUSTOM)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header ("Controls" + subtitle + Reset + Hardware Gamepad icon)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Controls",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary
                    )
                    Text(
                        text = if (testMode) "Test Mode active · tap buttons to verify" else "Drag to move, tap a button to resize",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testMode) IceMint else IceTextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IceIconSquareButton(
                        icon = Icons.Rounded.Gamepad,
                        contentDescription = "Hardware & Gamepad bindings",
                        onClick = onOpenHardware,
                        modifier = Modifier.testTag("controls_tab_hardware")
                    )
                    Surface(
                        onClick = {
                            val resetPreset = if (activePreset == ControlPreset.CUSTOM) ControlPreset.DEFAULT else activePreset
                            pushUndo(TouchControlCodec.presetButtons(resetPreset, leftHanded))
                            selectedButtonId = buttons.firstOrNull()?.id
                        },
                        color = IceSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = IceTextPrimary, modifier = Modifier.size(16.dp))
                            Text("Reset", style = MaterialTheme.typography.labelLarge, color = IceTextPrimary)
                        }
                    }
                }
            }
        }

        // 2. Preset Pills (Default · PvP · Survival · Custom)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetChoices.forEach { preset ->
                    val selected = activePreset == preset
                    Surface(
                        onClick = {
                            activePreset = preset
                            if (preset != ControlPreset.CUSTOM) {
                                val nextButtons = TouchControlCodec.presetButtons(preset, leftHanded)
                                pushUndo(nextButtons)
                                layoutName = preset.label
                                selectedButtonId = nextButtons.firstOrNull()?.id
                            }
                        },
                        color = if (selected) IceSurfaceHighest else IceSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (selected) IceCyan.copy(alpha = 0.6f) else IceOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) IceCyan else IceTextSecondary
                            )
                        }
                    }
                }
            }
        }

        // 3. Interactive Minecraft-Themed HUD Canvas
        item {
            val density = LocalDensity.current
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(238.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = 1.5.dp,
                        color = if (testMode) IceMint else IceOutline,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .testTag("touch_studio_canvas")
            ) {
                val canvasW = with(density) { maxWidth.toPx() }
                val canvasH = with(density) { maxHeight.toPx() }

                Image(
                    painter = painterResource(id = R.drawable.img_ice_hero_banner_1797183457894),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(IceVoid.copy(alpha = 0.42f))
                )

                if (gridSnap) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stepX = size.width / 10f
                        val stepY = size.height / 6f
                        for (i in 1..9) {
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(i * stepX, 0f), Offset(i * stepX, size.height), 1f)
                        }
                        for (j in 1..5) {
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, j * stepY), Offset(size.width, j * stepY), 1f)
                        }
                    }
                }

                // Subtle Minecraft HUD Hearts & Hotbar Preview Overlay
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    repeat(8) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(IceCrimson.copy(alpha = 0.78f))
                        )
                    }
                }

                // Virtual Joystick Visual Guide on Bottom-Left
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp, bottom = 36.dp)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(IceVoid.copy(alpha = 0.28f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                }

                // Hotbar slots at bottom-center
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(IceVoid.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(7) { idx ->
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .border(
                                    width = if (idx == 0) 1.5.dp else 0.5.dp,
                                    color = if (idx == 0) IceCyan else Color.White.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                }

                // Draggable Touch Buttons
                buttons.forEach { btn ->
                    val btnPx = with(density) { (btn.sizeDp * 0.65f).dp.toPx() }
                    val xPx = (btn.xFraction * canvasW - btnPx / 2f).roundToInt()
                    val yPx = (btn.yFraction * canvasH - btnPx / 2f).roundToInt()
                    val isSelected = btn.id == selectedButtonId
                    val isPressed = testMode && testedButtonId == btn.id
                    val shape = when (btn.shape) {
                        ButtonShape.CIRCLE -> CircleShape
                        ButtonShape.ROUNDED -> RoundedCornerShape(10.dp)
                        ButtonShape.DIAMOND -> RoundedCornerShape(4.dp)
                    }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(xPx, yPx) }
                            .size((btn.sizeDp * 0.65f).dp)
                            .alpha(btn.opacity)
                            .clip(shape)
                            .background(
                                if (isPressed) IceMint.copy(alpha = 0.5f)
                                else IceVoid.copy(alpha = 0.55f)
                            )
                            .border(
                                width = if (isSelected && !testMode) 2.dp else 1.dp,
                                color = if (isSelected && !testMode) IceCyan else Color.White.copy(alpha = 0.65f),
                                shape = shape
                            )
                            .clickable {
                                if (testMode) testedButtonId = btn.id
                                else selectedButtonId = btn.id
                            }
                            .pointerInput(btn.id, testMode, gridSnap) {
                                if (!testMode) {
                                    detectDragGestures(
                                        onDragStart = { selectedButtonId = btn.id },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            activePreset = ControlPreset.CUSTOM
                                            buttons = buttons.map { item ->
                                                if (item.id != btn.id) item else {
                                                    var nx = (item.xFraction + dragAmount.x / canvasW).coerceIn(0.06f, 0.94f)
                                                    var ny = (item.yFraction + dragAmount.y / canvasH).coerceIn(0.08f, 0.92f)
                                                    if (gridSnap) {
                                                        nx = (nx * 20f).roundToInt() / 20f
                                                        ny = (ny * 12f).roundToInt() / 12f
                                                    }
                                                    item.copy(xFraction = nx, yFraction = ny)
                                                }
                                            }
                                        }
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = btn.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = IceTextPrimary
                        )
                    }
                }
            }
        }

        // 4. Compact Canvas Toolbar (Undo / Redo / Snap / Test / + Button / More)
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    IceIconSquareButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) IceTextPrimary else IceTextSecondary.copy(alpha = 0.4f),
                        onClick = {
                            val prev = undoStack.removeLastOrNull() ?: return@IceIconSquareButton
                            redoStack.add(buttons)
                            buttons = prev
                        }
                    )
                }
                item {
                    IceIconSquareButton(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) IceTextPrimary else IceTextSecondary.copy(alpha = 0.4f),
                        onClick = {
                            val next = redoStack.removeLastOrNull() ?: return@IceIconSquareButton
                            undoStack.add(buttons)
                            buttons = next
                        }
                    )
                }
                item {
                    FilterChip(
                        selected = gridSnap,
                        onClick = { gridSnap = !gridSnap },
                        leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Snap") }
                    )
                }
                item {
                    FilterChip(
                        selected = testMode,
                        onClick = {
                            testMode = !testMode
                            testedButtonId = null
                        },
                        leadingIcon = { Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Test") },
                        modifier = Modifier.testTag("touch_studio_test_toggle")
                    )
                }
                item {
                    OutlinedButton(
                        onClick = {
                            val id = "custom_${System.currentTimeMillis()}"
                            val newBtn = TouchButtonConfig(
                                id = id,
                                action = ControlActionType.JUMP,
                                label = "NEW",
                                xFraction = 0.5f,
                                yFraction = 0.5f,
                                sizeDp = 64f,
                                opacity = 0.75f,
                                colorHex = 0xFFA6E0FFL,
                                shape = ButtonShape.ROUNDED,
                                tapBehavior = TapBehavior.TAP
                            )
                            pushUndo(buttons + newBtn)
                            activePreset = ControlPreset.CUSTOM
                            selectedButtonId = id
                        },
                        border = BorderStroke(1.dp, IceOutline),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_touch_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = IceCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Button", color = IceTextPrimary)
                    }
                }
                item {
                    IceIconSquareButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Toggle advanced button & layout options",
                        tint = if (showAdvanced) IceCyan else IceTextSecondary,
                        containerColor = if (showAdvanced) IceDeepBlue else IceSurface,
                        onClick = { showAdvanced = !showAdvanced }
                    )
                }
            }
        }

        // 5. Opacity & Button Size Sliders Card (matching Screen 04)
        if (selectedBtn != null) {
            item {
                IcePanelCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Opacity (${selectedBtn.label})", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                            Text(
                                text = "${(selectedBtn.opacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = IceCyan
                            )
                        }
                        Slider(
                            value = selectedBtn.opacity,
                            onValueChange = { op ->
                                buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(opacity = op) else it }
                            },
                            valueRange = 0.2f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = IceTextPrimary,
                                activeTrackColor = IceCyan,
                                inactiveTrackColor = IceOutline
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Button size", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                            Text(
                                text = "${selectedBtn.sizeDp.roundToInt()} px",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = IceCyan
                            )
                        }
                        Slider(
                            value = selectedBtn.sizeDp,
                            onValueChange = { sz ->
                                buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(sizeDp = sz) else it }
                            },
                            valueRange = 48f..140f,
                            colors = SliderDefaults.colors(
                                thumbColor = IceTextPrimary,
                                activeTrackColor = IceCyan,
                                inactiveTrackColor = IceOutline
                            )
                        )

                        AnimatedVisibility(visible = showAdvanced) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Button Properties", style = MaterialTheme.typography.labelLarge, color = IceCyan)
                                    IconButton(
                                        onClick = {
                                            pushUndo(buttons.filterNot { it.id == selectedBtn.id })
                                            selectedButtonId = buttons.firstOrNull { it.id != selectedBtn.id }?.id
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove button", tint = IceCrimson)
                                    }
                                }
                                OutlinedTextField(
                                    value = selectedBtn.label,
                                    onValueChange = { txt ->
                                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(label = txt.take(8)) else it }
                                    },
                                    label = { Text("Button Label") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Action Mapping", style = MaterialTheme.typography.labelMedium, color = IceTextSecondary)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(ControlActionType.entries) { act ->
                                        FilterChip(
                                            selected = selectedBtn.action == act,
                                            onClick = {
                                                buttons = buttons.map {
                                                    if (it.id == selectedBtn.id) it.copy(action = act, label = act.defaultKeyLabel) else it
                                                }
                                            },
                                            label = { Text(act.label) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ButtonShape.entries.forEach { shp ->
                                        FilterChip(
                                            selected = selectedBtn.shape == shp,
                                            onClick = { buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(shape = shp) else it } },
                                            label = { Text(shp.label) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TapBehavior.entries.forEach { tb ->
                                        FilterChip(
                                            selected = selectedBtn.tapBehavior == tb,
                                            onClick = { buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(tapBehavior = tb) else it } },
                                            label = { Text(tb.label) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = layoutName,
                                    onValueChange = { layoutName = it },
                                    label = { Text("Layout Profile Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = leftHanded,
                                        onClick = {
                                            leftHanded = !leftHanded
                                            pushUndo(buttons.map { it.copy(xFraction = (1f - it.xFraction).coerceIn(0.06f, 0.94f)) })
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text(if (leftHanded) "Left-Hand" else "Right-Hand") }
                                    )
                                    JoystickMode.entries.forEach { jm ->
                                        FilterChip(
                                            selected = joystickMode == jm,
                                            onClick = { joystickMode = jm },
                                            label = { Text(jm.label) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Import")
                                    }
                                    OutlinedButton(
                                        onClick = { exportLauncher.launch("${layoutName.replace(" ", "_")}.json") },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Export")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Bottom 2-Button Action Row (Cancel + Save layout)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IceSecondaryButton(
                    text = "Cancel",
                    onClick = {
                        val prev = undoStack.removeLastOrNull()
                        if (prev != null) {
                            buttons = prev
                        } else {
                            buttons = TouchControlCodec.presetButtons(ControlPreset.DEFAULT, leftHanded)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                IceGradientPlayButton(
                    text = "Save layout",
                    icon = Icons.Rounded.Check,
                    onClick = {
                        onSaveLayout(
                            ControlLayout(
                                id = activeLayoutId,
                                name = layoutName,
                                presetType = activePreset.name,
                                leftHanded = leftHanded,
                                joystickMode = joystickMode.name,
                                cameraSensitivity = cameraSens.toDouble(),
                                mouseSensitivity = mouseSens.toDouble(),
                                touchAcceleration = touchAccel,
                                buttonsJson = TouchControlCodec.encodeButtons(buttons)
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("save_control_layout_button")
                )
            }
        }
    }
}

@Composable
private fun HardwareControlsTab(onBackToTouch: () -> Unit) {
    var bindings by remember { mutableStateOf(TouchControlCodec.defaultHardwareBindings()) }
    var gamepadSettings by remember { mutableStateOf(GamepadSettings()) }
    var captureMouse by remember { mutableStateOf(true) }
    var remappingAction by remember { mutableStateOf<ControlActionType?>(null) }

    val duplicates = remember(bindings) {
        bindings.groupBy { it.androidKeyCode }.filter { it.value.size > 1 }.keys
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hardware & Gamepad",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary
                    )
                    Text(
                        text = "Physical keyboard, mouse capture & controller tuning",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                }
                IceSecondaryButton(
                    text = "Touch",
                    onClick = onBackToTouch,
                    modifier = Modifier.width(90.dp)
                )
            }
        }

        item {
            IcePanelCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Gamepad & Mouse Tuning", style = MaterialTheme.typography.titleSmall, color = IceCyan)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mouse Pointer Capture (Android O+)", style = MaterialTheme.typography.bodySmall)
                        IceToggleSwitch(checked = captureMouse, onCheckedChange = { captureMouse = it })
                    }
                    Text("Stick Dead-Zone: ${(gamepadSettings.deadZone * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = gamepadSettings.deadZone,
                        onValueChange = { gamepadSettings = gamepadSettings.copy(deadZone = it) },
                        valueRange = 0.05f..0.35f,
                        colors = SliderDefaults.colors(
                            thumbColor = IceTextPrimary,
                            activeTrackColor = IceCyan,
                            inactiveTrackColor = IceOutline
                        )
                    )
                    Text("Gamepad Look Sensitivity: ${"%.2f".format(gamepadSettings.lookSensitivity)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = gamepadSettings.lookSensitivity,
                        onValueChange = { gamepadSettings = gamepadSettings.copy(lookSensitivity = it) },
                        valueRange = 0.5f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = IceTextPrimary,
                            activeTrackColor = IceCyan,
                            inactiveTrackColor = IceOutline
                        )
                    )
                }
            }
        }

        item {
            IceSectionHeader(
                title = "Physical Key Bindings",
                subtitle = "Tap any row to bind a physical keyboard or controller key"
            )
        }

        items(bindings, key = { it.action.name }) { binding ->
            val hasConflict = binding.androidKeyCode in duplicates
            IcePanelCard(borderColor = if (hasConflict) IceAmber else IceOutline) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { remappingAction = binding.action }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(binding.action.label, style = MaterialTheme.typography.titleSmall)
                        if (hasConflict) {
                            Text("Duplicate key binding detected", style = MaterialTheme.typography.labelSmall, color = IceAmber)
                        }
                    }
                    IceStatusBadge(
                        label = binding.keyLabel,
                        color = if (hasConflict) IceAmber else IceCyan,
                        containerColor = if (hasConflict) IceAmberContainer else IceDeepBlue
                    )
                }
            }
        }
    }

    remappingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { remappingAction = null },
            containerColor = IceSurface,
            title = { Text("Bind ${action.label}") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(IceSurfaceElevated)
                        .onKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (code != KeyEvent.KEYCODE_UNKNOWN) {
                                val label = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
                                bindings = bindings.map {
                                    if (it.action == action) it.copy(androidKeyCode = code, keyLabel = label) else it
                                }
                                remappingAction = null
                                true
                            } else false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Press any physical key or gamepad button now...",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceCyan
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { remappingAction = null }) { Text("Cancel") }
            }
        )
    }
}
