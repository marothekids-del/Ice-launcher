package com.example.ui.screens

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.local.ControlLayout
import com.example.core.local.GameInstance
import com.example.features.controls.ButtonShape
import com.example.features.controls.ControlActionType
import com.example.features.controls.ControlPreset
import com.example.features.controls.GamepadSettings
import com.example.features.controls.JoystickMode
import com.example.features.controls.TapBehavior
import com.example.features.controls.TouchButtonConfig
import com.example.features.controls.TouchControlCodec
import com.example.features.controls.TouchInputBridge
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
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

private enum class ResizeHandleEdge {
    TOP_LEFT, TOP_CENTER, TOP_RIGHT,
    MID_LEFT, MID_RIGHT,
    BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
}

@Composable
fun ControlsScreen(
    viewModel: IceLauncherViewModel,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val layoutsState by viewModel.controlLayouts.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val savedLayouts = (layoutsState as? UiState.Success)?.data.orEmpty()
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstanceId = (profileState as? UiState.Success)?.data?.activeInstanceId
    val activeInstance = instances.firstOrNull { it.id == activeInstanceId } ?: instances.firstOrNull()

    var subTab by remember { mutableIntStateOf(0) } // 0 = Touch Studio, 1 = Hardware & Gamepad

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
    ) {
        if (subTab == 0) {
            TouchControlStudioTab(
                savedLayouts = savedLayouts,
                activeInstance = activeInstance,
                touchInputBridge = viewModel.touchInputBridge,
                onSaveLayout = { viewModel.saveControlLayout(it) },
                onAssignLayoutToInstance = { inst, layout -> viewModel.assignControlLayoutToInstance(inst, layout) },
                onShowBanner = { viewModel.showBanner(it) },
                onOpenHardware = { subTab = 1 },
                onBack = onBack,
                context = context
            )
        } else {
            HardwareControlsTab(
                touchInputBridge = viewModel.touchInputBridge,
                onBackToTouch = { subTab = 0 }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TouchControlStudioTab(
    savedLayouts: List<ControlLayout>,
    activeInstance: GameInstance?,
    touchInputBridge: TouchInputBridge,
    onSaveLayout: (ControlLayout) -> Unit,
    onAssignLayoutToInstance: (GameInstance, ControlLayout) -> Unit,
    onShowBanner: (String) -> Unit,
    onOpenHardware: () -> Unit,
    onBack: () -> Unit,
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
    var testedButtonId by remember { mutableStateOf<String?>(null) }
    var lastDispatchedSummary by remember { mutableStateOf<String?>(null) }

    var showStudioSettingsSheet by remember { mutableStateOf(false) }
    var showPropsSheet by remember { mutableStateOf(false) }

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
    val presetChoices = listOf(ControlPreset.DEFAULT, ControlPreset.PVP, ControlPreset.SURVIVAL, ControlPreset.COMPACT, ControlPreset.CUSTOM)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(IceVoid)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("touch_studio_canvas")
    ) {
        val density = LocalDensity.current
        val canvasW = with(density) { maxWidth.toPx() }
        val canvasH = with(density) { maxHeight.toPx() }
        val gridSpacingPx = with(density) { 26.dp.toPx() }
        val scaleFactor = if (maxWidth < 520.dp) 0.72f else 0.92f
        val gridColor = com.example.ui.theme.IceOutlineSubtle

        // 1. Full-screen grid background
        Canvas(modifier = Modifier.fillMaxSize()) {
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += gridSpacingPx
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += gridSpacingPx
            }
        }

        // 2. Joystick Active Zone (Mid-Bottom Left)
        val zoneModifier = if (leftHanded) {
            Modifier.align(Alignment.BottomEnd)
        } else {
            Modifier.align(Alignment.BottomStart)
        }
        Box(
            modifier = zoneModifier
                .fillMaxWidth(0.46f)
                .height(maxHeight * 0.50f)
                .padding(start = 10.dp, end = 10.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(IceDeepBlue.copy(alpha = 0.28f))
                .border(1.dp, IceCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (leftHanded) "Joystick Active Zone: Mid-Bottom Right (Anywhere)" else "Joystick Active Zone: Mid-Bottom Left (Anywhere)",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = IceCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 3. Draggable & Resizable Touch Controls on Canvas
        buttons.forEach { btn ->
            val drawW = (btn.widthDp * scaleFactor).coerceAtLeast(36f)
            val drawH = (btn.heightDp * scaleFactor).coerceAtLeast(36f)
            val wPx = with(density) { drawW.dp.toPx() }
            val hPx = with(density) { drawH.dp.toPx() }
            val xPx = (btn.xFraction * canvasW - wPx / 2f).roundToInt()
            val yPx = (btn.yFraction * canvasH - hPx / 2f).roundToInt()
            val isSelected = btn.id == selectedButtonId && !testMode
            val isPressed = testMode && testedButtonId == btn.id
            val isJoystick = btn.action == ControlActionType.JOYSTICK

            val shape = when {
                isJoystick || btn.shape == ButtonShape.CIRCLE -> CircleShape
                btn.shape == ButtonShape.DIAMOND -> RoundedCornerShape(4.dp)
                else -> RoundedCornerShape(12.dp)
            }

            // Selection Label Badge floating above the selected element
            if (isSelected) {
                Surface(
                    color = IceSurface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.65f)),
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (xPx + wPx / 2f - with(density) { 86.dp.toPx() }).roundToInt().coerceAtLeast(8),
                            y = (yPx - with(density) { 26.dp.toPx() }).roundToInt().coerceAtLeast(8)
                        )
                    }
                ) {
                    Text(
                        text = "${btn.label} (Drag corners/edges to resize)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                        color = IceTextPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(xPx, yPx) }
                    .size(width = drawW.dp, height = drawH.dp)
            ) {
                // Inner Control Visual (Joystick or Dark Translucent Touch Button)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(btn.opacity)
                        .clip(shape)
                        .background(
                            when {
                                isPressed -> IceMint.copy(alpha = 0.45f)
                                isJoystick -> Color(0xCC221A24)
                                else -> Color(0xCC211820)
                            }
                        )
                        .border(
                            width = if (isJoystick) 1.5.dp else 1.dp,
                            color = if (isPressed) IceMint else Color(0xFF523E4F),
                            shape = shape
                        )
                        .clickable {
                            if (testMode) {
                                testedButtonId = btn.id
                                if (btn.action == ControlActionType.JOYSTICK) {
                                    val events = touchInputBridge.updateJoystickVector(0f, -0.8f)
                                    touchInputBridge.updateJoystickVector(0f, 0f)
                                    lastDispatchedSummary = events.firstOrNull()?.let {
                                        "${it.label} (Key ${it.androidKeyCode ?: "N/A"})"
                                    } ?: "Joystick Vector"
                                } else {
                                    val downEv = touchInputBridge.dispatchAction(btn.action, isDown = true)
                                    touchInputBridge.dispatchAction(btn.action, isDown = false)
                                    lastDispatchedSummary = "${downEv.label} (Key ${downEv.androidKeyCode ?: "Mouse"})"
                                }
                            } else {
                                selectedButtonId = btn.id
                            }
                        }
                        .pointerInput(btn.id, testMode, gridSnap, canvasW, canvasH) {
                            if (!testMode) {
                                detectDragGestures(
                                    onDragStart = { selectedButtonId = btn.id },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        activePreset = ControlPreset.CUSTOM
                                        buttons = buttons.map { item ->
                                            if (item.id != btn.id) item else {
                                                var nx = (item.xFraction + dragAmount.x / canvasW).coerceIn(0.05f, 0.95f)
                                                var ny = (item.yFraction + dragAmount.y / canvasH).coerceIn(0.08f, 0.92f)
                                                if (gridSnap) {
                                                    nx = (nx * 24f).roundToInt() / 24f
                                                    ny = (ny * 14f).roundToInt() / 14f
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
                    if (isJoystick) {
                        Box(
                            modifier = Modifier
                                .size((drawW.coerceAtMost(drawH) * 0.42f).dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF3C6C6))
                        )
                    } else {
                        Text(
                            text = btn.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (drawW < 54f) 10.sp else 12.sp
                            ),
                            color = IceTextPrimary,
                            maxLines = 1
                        )
                    }
                }

                // 8-Handle Purple Resize Frame when selected
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(1.2.dp, IceCyan)
                    ) {
                        val onResizeEdge: (ResizeHandleEdge, Offset) -> Unit = { edge, drag ->
                            val dxDp = with(density) { drag.x.toDp().value } / scaleFactor
                            val dyDp = with(density) { drag.y.toDp().value } / scaleFactor
                            activePreset = ControlPreset.CUSTOM
                            buttons = buttons.map { item ->
                                if (item.id != btn.id) item else {
                                    var nw = item.widthDp
                                    var nh = item.heightDp
                                    when (edge) {
                                        ResizeHandleEdge.TOP_LEFT -> { nw -= dxDp; nh -= dyDp }
                                        ResizeHandleEdge.TOP_CENTER -> { nh -= dyDp }
                                        ResizeHandleEdge.TOP_RIGHT -> { nw += dxDp; nh -= dyDp }
                                        ResizeHandleEdge.MID_LEFT -> { nw -= dxDp }
                                        ResizeHandleEdge.MID_RIGHT -> { nw += dxDp }
                                        ResizeHandleEdge.BOTTOM_LEFT -> { nw -= dxDp; nh += dyDp }
                                        ResizeHandleEdge.BOTTOM_CENTER -> { nh += dyDp }
                                        ResizeHandleEdge.BOTTOM_RIGHT -> { nw += dxDp; nh += dyDp }
                                    }
                                    val clampedW = nw.coerceIn(44f, 180f)
                                    val clampedH = nh.coerceIn(40f, 160f)
                                    item.copy(
                                        widthDp = clampedW,
                                        heightDp = clampedH,
                                        sizeDp = ((clampedW + clampedH) / 2f).coerceIn(44f, 160f)
                                    )
                                }
                            }
                        }

                        ResizeHandleDot(Alignment.TopStart, ResizeHandleEdge.TOP_LEFT, onResizeEdge)
                        ResizeHandleDot(Alignment.TopCenter, ResizeHandleEdge.TOP_CENTER, onResizeEdge)
                        ResizeHandleDot(Alignment.TopEnd, ResizeHandleEdge.TOP_RIGHT, onResizeEdge)
                        ResizeHandleDot(Alignment.CenterStart, ResizeHandleEdge.MID_LEFT, onResizeEdge)
                        ResizeHandleDot(Alignment.CenterEnd, ResizeHandleEdge.MID_RIGHT, onResizeEdge)
                        ResizeHandleDot(Alignment.BottomStart, ResizeHandleEdge.BOTTOM_LEFT, onResizeEdge)
                        ResizeHandleDot(Alignment.BottomCenter, ResizeHandleEdge.BOTTOM_CENTER, onResizeEdge)
                        ResizeHandleDot(Alignment.BottomEnd, ResizeHandleEdge.BOTTOM_RIGHT, onResizeEdge)
                    }
                }
            }
        }

        // 4. Centered Floating Top Pill Toolbar
        Surface(
            color = IceSurface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, IceOutline),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp, start = 12.dp, end = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Launcher",
                        tint = IceTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Accent-tinted Quick Settings / Sliders circle button
                Surface(
                    onClick = { showStudioSettingsSheet = true },
                    color = IceDeepBlue,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.65f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Controls settings & presets",
                            tint = IceCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val prev = undoStack.removeLastOrNull() ?: return@IconButton
                        redoStack.add(buttons)
                        buttons = prev
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) IceTextPrimary else IceTextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val next = redoStack.removeLastOrNull() ?: return@IconButton
                        undoStack.add(buttons)
                        buttons = next
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) IceTextPrimary else IceTextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Props pill button
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .clickable { showPropsSheet = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = IceTextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Props",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = IceTextPrimary
                    )
                }

                // + Add button
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .clickable {
                            val id = "custom_${System.currentTimeMillis()}"
                            val newBtn = TouchButtonConfig(
                                id = id,
                                action = ControlActionType.JUMP,
                                label = "NEW",
                                xFraction = 0.5f,
                                yFraction = 0.5f,
                                sizeDp = 64f,
                                opacity = 0.85f,
                                colorHex = 0xFF9C78F7L,
                                shape = ButtonShape.ROUNDED,
                                tapBehavior = TapBehavior.TAP,
                                widthDp = 74f,
                                heightDp = 56f
                            )
                            pushUndo(buttons + newBtn)
                            activePreset = ControlPreset.CUSTOM
                            selectedButtonId = id
                        }
                        .padding(horizontal = 10.dp)
                        .testTag("add_touch_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = IceTextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = IceTextPrimary
                    )
                }

                // Solid Accent Save Pill
                Surface(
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
                    color = IceCyan,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("save_control_layout_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = com.example.ui.theme.IceOnAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = com.example.ui.theme.IceOnAccent
                        )
                    }
                }
            }
        }

        // Optional subtle Test Mode active pill at bottom-center when testing touch presses
        if (testMode) {
            Surface(
                color = Color(0xE6142A24),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, IceMint),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = lastDispatchedSummary ?: testedButtonId?.let { id ->
                            "Pressed: ${buttons.firstOrNull { it.id == id }?.label ?: id}"
                        } ?: "Test Mode Active — tap any HUD button",
                        style = MaterialTheme.typography.labelMedium,
                        color = IceMint
                    )
                    Text(
                        text = "Exit",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = IceTextPrimary,
                        modifier = Modifier.clickable {
                            testMode = false
                            testedButtonId = null
                            lastDispatchedSummary = null
                            touchInputBridge.releaseAll()
                        }
                    )
                }
            }
        }
    }

    // Studio Settings, Presets & Hardware Gamepad Modal Sheet
    if (showStudioSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showStudioSettingsSheet = false },
            containerColor = IceSurface,
            contentColor = IceTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Studio Settings & Presets", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    TextButton(
                        onClick = {
                            val resetPreset = if (activePreset == ControlPreset.CUSTOM) ControlPreset.DEFAULT else activePreset
                            val next = TouchControlCodec.presetButtons(resetPreset, leftHanded)
                            pushUndo(next)
                            selectedButtonId = next.firstOrNull()?.id
                        }
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = IceCyan)
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = IceCyan)
                    }
                }

                Text("Layout Presets", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presetChoices) { preset ->
                        val selected = activePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = {
                                activePreset = preset
                                if (preset != ControlPreset.CUSTOM) {
                                    val nextButtons = TouchControlCodec.presetButtons(preset, leftHanded)
                                    pushUndo(nextButtons)
                                    layoutName = preset.label
                                    selectedButtonId = nextButtons.firstOrNull()?.id
                                }
                            },
                            label = { Text(preset.label) }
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Test Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Tap buttons without moving them", style = MaterialTheme.typography.bodySmall, color = IceTextSecondary)
                    }
                    IceToggleSwitch(
                        checked = testMode,
                        onCheckedChange = {
                            testMode = it
                            testedButtonId = null
                        },
                        modifier = Modifier.testTag("touch_studio_test_toggle")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Grid Snap", style = MaterialTheme.typography.titleSmall)
                        Text("Snap controls to grid steps while dragging", style = MaterialTheme.typography.bodySmall, color = IceTextSecondary)
                    }
                    IceToggleSwitch(checked = gridSnap, onCheckedChange = { gridSnap = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Left-Handed Mirror", style = MaterialTheme.typography.titleSmall)
                        Text("Flip joystick zone & HUD layout horizontally", style = MaterialTheme.typography.bodySmall, color = IceTextSecondary)
                    }
                    IceToggleSwitch(
                        checked = leftHanded,
                        onCheckedChange = {
                            leftHanded = it
                            pushUndo(buttons.map { b -> b.copy(xFraction = (1f - b.xFraction).coerceIn(0.05f, 0.95f)) })
                        }
                    )
                }

                Text("Joystick Mode", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = IceCyan)
                        Spacer(Modifier.width(4.dp))
                        Text("Import JSON", color = IceTextPrimary)
                    }
                    OutlinedButton(
                        onClick = { exportLauncher.launch("${layoutName.replace(" ", "_")}.json") },
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = IceCyan)
                        Spacer(Modifier.width(4.dp))
                        Text("Export JSON", color = IceTextPrimary)
                    }
                }

                if (activeInstance != null) {
                    val currentLayoutObj = savedLayouts.firstOrNull { it.id == activeLayoutId }
                    if (currentLayoutObj != null) {
                        val isAssigned = activeInstance.controlLayoutId == currentLayoutObj.id
                        OutlinedButton(
                            onClick = { onAssignLayoutToInstance(activeInstance, currentLayoutObj) },
                            border = BorderStroke(1.dp, if (isAssigned) IceMint else IceCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isAssigned) {
                                    "Bound to ${activeInstance.name}"
                                } else {
                                    "Bind '${currentLayoutObj.name}' to ${activeInstance.name}"
                                },
                                color = if (isAssigned) IceMint else IceCyan
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        showStudioSettingsSheet = false
                        onOpenHardware()
                    },
                    color = IceDeepBlue,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("controls_tab_hardware")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Gamepad, contentDescription = null, tint = IceCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hardware & Gamepad Bindings", style = MaterialTheme.typography.titleSmall, color = IceTextPrimary)
                            Text("Remap physical keyboard keys, dead-zone & pointer capture", style = MaterialTheme.typography.bodySmall, color = IceTextSecondary)
                        }
                    }
                }
            }
        }
    }

    // Selected Button Properties Modal Sheet ("Props")
    if (showPropsSheet && selectedBtn != null) {
        ModalBottomSheet(
            onDismissRequest = { showPropsSheet = false },
            containerColor = IceSurface,
            contentColor = IceTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Properties · ${selectedBtn.label}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(
                        onClick = {
                            val remaining = buttons.filterNot { it.id == selectedBtn.id }
                            pushUndo(remaining)
                            selectedButtonId = remaining.firstOrNull()?.id
                            showPropsSheet = false
                        }
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove button", tint = IceCrimson)
                    }
                }

                OutlinedTextField(
                    value = selectedBtn.label,
                    onValueChange = { txt ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(label = txt.take(10)) else it }
                    },
                    label = { Text("Button Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", style = MaterialTheme.typography.titleSmall)
                    Text("${(selectedBtn.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = IceCyan)
                }
                Slider(
                    value = selectedBtn.opacity,
                    onValueChange = { op ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(opacity = op) else it }
                    },
                    valueRange = 0.2f..1f,
                    colors = SliderDefaults.colors(thumbColor = IceTextPrimary, activeTrackColor = IceCyan, inactiveTrackColor = IceOutline)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Width", style = MaterialTheme.typography.titleSmall)
                    Text("${selectedBtn.widthDp.roundToInt()} dp", style = MaterialTheme.typography.labelLarge, color = IceCyan)
                }
                Slider(
                    value = selectedBtn.widthDp,
                    onValueChange = { w ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(widthDp = w, sizeDp = (w + it.heightDp) / 2f) else it }
                    },
                    valueRange = 44f..180f,
                    colors = SliderDefaults.colors(thumbColor = IceTextPrimary, activeTrackColor = IceCyan, inactiveTrackColor = IceOutline)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Height", style = MaterialTheme.typography.titleSmall)
                    Text("${selectedBtn.heightDp.roundToInt()} dp", style = MaterialTheme.typography.labelLarge, color = IceCyan)
                }
                Slider(
                    value = selectedBtn.heightDp,
                    onValueChange = { h ->
                        buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(heightDp = h, sizeDp = (it.widthDp + h) / 2f) else it }
                    },
                    valueRange = 40f..160f,
                    colors = SliderDefaults.colors(thumbColor = IceTextPrimary, activeTrackColor = IceCyan, inactiveTrackColor = IceOutline)
                )

                Text("Action Mapping", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary)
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

                Text("Shape & Tap Mode", style = MaterialTheme.typography.labelLarge, color = IceTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ButtonShape.entries) { shp ->
                        FilterChip(
                            selected = selectedBtn.shape == shp,
                            onClick = { buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(shape = shp) else it } },
                            label = { Text(shp.label) }
                        )
                    }
                    items(TapBehavior.entries) { tb ->
                        FilterChip(
                            selected = selectedBtn.tapBehavior == tb,
                            onClick = { buttons = buttons.map { if (it.id == selectedBtn.id) it.copy(tapBehavior = tb) else it } },
                            label = { Text(tb.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ResizeHandleDot(
    alignment: Alignment,
    edge: ResizeHandleEdge,
    onDrag: (ResizeHandleEdge, Offset) -> Unit
) {
    Box(
        modifier = Modifier
            .align(alignment)
            .size(16.dp)
            .pointerInput(edge) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(edge, dragAmount)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(IceCyan)
                .border(1.dp, IceTextPrimary)
        )
    }
}

@Composable
private fun HardwareControlsTab(
    touchInputBridge: TouchInputBridge,
    onBackToTouch: () -> Unit
) {
    var bindings by remember { mutableStateOf(TouchControlCodec.defaultHardwareBindings()) }
    var gamepadSettings by remember { mutableStateOf(GamepadSettings(deadZone = touchInputBridge.deadZone, lookSensitivity = touchInputBridge.lookSensitivity)) }
    var captureMouse by remember { mutableStateOf(true) }
    var remappingAction by remember { mutableStateOf<ControlActionType?>(null) }

    val duplicates = remember(bindings) {
        bindings.groupBy { it.androidKeyCode }.filter { it.value.size > 1 }.keys
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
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
                        onValueChange = {
                            gamepadSettings = gamepadSettings.copy(deadZone = it)
                            touchInputBridge.deadZone = it
                        },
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
                        onValueChange = {
                            gamepadSettings = gamepadSettings.copy(lookSensitivity = it)
                            touchInputBridge.lookSensitivity = it
                        },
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
                                touchInputBridge.updateBindings(bindings)
                                remappingAction = null
                                true
                            } else false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Press any physical key or gamepad button...",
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
