package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.features.controls.ControlActionType
import com.example.features.controls.TouchButtonConfig
import com.example.features.controls.TouchInputBridge
import com.example.icecore.CrashDiagnosis
import com.example.icecore.ModLoader
import com.example.icecore.ProcessSessionState
import kotlin.math.roundToInt
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCrimsonContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceGlacier
import com.example.ui.theme.IceLoaderFabric
import com.example.ui.theme.IceLoaderForge
import com.example.ui.theme.IceLoaderNeoForge
import com.example.ui.theme.IceLoaderOptiFine
import com.example.ui.theme.IceLoaderQuilt
import com.example.ui.theme.IceLoaderVanilla
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceSurfaceHighest
import com.example.ui.theme.IceTextMuted
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid

@Composable
fun IceSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun IcePanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = IceOutline,
    containerColor: Color = IceSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.large
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, shape),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        content = content
    )
}

/**
 * Primary pill-shaped lavender-purple CTA button matching the reference UI.
 */
@Composable
fun IceGradientPlayButton(
    text: String,
    icon: ImageVector,
    enabled: Boolean = true,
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
            .height(48.dp)
            .clip(shape)
            .background(brush)
            .border(
                width = 1.dp,
                color = if (enabled) IceCyan.copy(alpha = 0.65f) else IceOutline,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) IceOnAccent else IceTextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) IceOnAccent else IceTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun IceSecondaryButton(
    text: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = IceSurfaceElevated,
        contentColor = IceTextPrimary,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = IceTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = IceTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun IceAvatarBadge(
    username: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initials = username
        .trim()
        .split(" ", "_", "-")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { username.take(2).uppercase().ifBlank { "IC" } }

    Surface(
        onClick = onClick,
        color = IceSurfaceElevated,
        shape = CircleShape,
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = IceCyan
            )
        }
    }
}

@Composable
fun IceIconSquareButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = IceTextPrimary,
    containerColor: Color = IceSurfaceElevated
) {
    Surface(
        onClick = onClick,
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, IceOutline),
        modifier = modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun IceToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = IceTextPrimary,
            checkedTrackColor = IceCyan,
            checkedBorderColor = IceCyan,
            uncheckedThumbColor = IceTextSecondary,
            uncheckedTrackColor = IceSurfaceElevated,
            uncheckedBorderColor = IceOutline
        ),
        modifier = modifier
    )
}

@Composable
fun IceStatusBadge(
    label: String,
    color: Color = IceCyan,
    containerColor: Color = IceDeepBlue,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

fun loaderAccentColor(loader: ModLoader): Color = when (loader) {
    ModLoader.FABRIC -> IceLoaderFabric
    ModLoader.FORGE -> IceLoaderForge
    ModLoader.NEOFORGE -> IceLoaderNeoForge
    ModLoader.QUILT -> IceLoaderQuilt
    ModLoader.OPTIFINE -> IceLoaderOptiFine
    ModLoader.VANILLA -> IceLoaderVanilla
}

@Composable
fun IceSegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = IceSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, IceOutline)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) IceSurfaceHighest else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) IceCyan.copy(alpha = 0.5f) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) IceTextPrimary else IceTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun IceMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color = IceCyan,
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = IceSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, IceOutline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(IceSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = IceTextSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleSmall,
                        color = IceTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (progress != null) {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IceSubScreenTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = IceTextSecondary
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("subscreen_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back"
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = IceVoid,
            titleContentColor = IceTextPrimary,
            navigationIconContentColor = IceCyan
        )
    )
}

@Composable
fun ProcessSessionConsoleSheet(
    sessionState: ProcessSessionState,
    onTerminate: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDiagnostics: (String) -> Unit,
    onRestart: (() -> Unit)? = null,
    onImportJavaRuntime: ((Int) -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenGameSurface: (() -> Unit)? = null,
    showControlsOverlay: Boolean = false,
    onToggleControlsOverlay: (() -> Unit)? = null,
    controlsOverlayButtons: List<TouchButtonConfig> = emptyList(),
    touchInputBridge: TouchInputBridge? = null
) {
    if (sessionState is ProcessSessionState.Idle) return

    Dialog(
        onDismissRequest = {
            if (sessionState !is ProcessSessionState.Running) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = sessionState !is ProcessSessionState.Running,
            dismissOnClickOutside = sessionState !is ProcessSessionState.Running
        )
    ) {
        Surface(
            color = IceSurface,
            contentColor = IceTextPrimary,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, IceOutline),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 620.dp)
                .heightIn(max = 540.dp)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = IceCyan)
                        Text("ICE Core Runtime Console", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (sessionState is ProcessSessionState.Running && onToggleControlsOverlay != null) {
                            IconButton(onClick = onToggleControlsOverlay) {
                                Icon(
                                    imageVector = Icons.Rounded.Gamepad,
                                    contentDescription = "Toggle controls overlay",
                                    tint = if (showControlsOverlay) IceMint else IceCyan
                                )
                            }
                        }
                        if (sessionState !is ProcessSessionState.Running) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close console")
                            }
                        }
                    }
                }

                when (sessionState) {
                    is ProcessSessionState.Preparing -> {
                        Text(sessionState.step, style = MaterialTheme.typography.bodyMedium, color = IceCyan)
                        LinearProgressIndicator(
                            progress = { sessionState.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = IceCyan,
                            trackColor = IceOutline
                        )
                    }
                    is ProcessSessionState.Running -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (sessionState.activeProcessAlive) IceMint else IceAmber)
                                )
                                Text(
                                    text = "${sessionState.instanceName} • ${sessionState.backend.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (sessionState.activeProcessAlive) IceMint else IceAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (onOpenGameSurface != null) {
                                    Button(
                                        onClick = onOpenGameSurface,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = IceCyan,
                                            contentColor = IceOnAccent
                                        ),
                                        modifier = Modifier.testTag("open_game_surface_button")
                                    ) {
                                        Text("Viewport")
                                    }
                                }
                                Button(
                                    onClick = onTerminate,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IceCrimsonContainer,
                                        contentColor = IceCrimson
                                    ),
                                    modifier = Modifier.testTag("terminate_process_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                        }
                        if (showControlsOverlay && controlsOverlayButtons.isNotEmpty() && touchInputBridge != null) {
                            TouchOverlayPreviewBox(
                                buttons = controlsOverlayButtons,
                                bridge = touchInputBridge
                            )
                        }
                        LogListBox(sessionState.logLines)
                    }
                    is ProcessSessionState.Exited -> {
                        val isOk = sessionState.exitCode == 0
                        IceStatusBadge(
                            label = if (isOk) "Process exited cleanly (0)" else "Process exited with code ${sessionState.exitCode}",
                            color = if (isOk) IceMint else IceCrimson,
                            containerColor = if (isOk) IceMintContainer else IceCrimsonContainer
                        )
                        sessionState.diagnosis?.let { diag ->
                            CrashDiagnosisCard(diagnosis = diag)
                        }
                        LogListBox(sessionState.logLines)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onRestart != null) {
                                IceSecondaryButton(
                                    text = "Restart",
                                    icon = Icons.Rounded.Refresh,
                                    onClick = onRestart,
                                    modifier = Modifier.weight(0.75f).testTag("console_restart_button")
                                )
                            }
                            if (!isOk) {
                                Button(
                                    onClick = { onOpenDiagnostics(sessionState.logLines.joinToString("\n")) },
                                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceOnAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("console_diagnose_button")
                                ) {
                                    Text("Diagnose")
                                }
                                if (onOpenSettings != null) {
                                    IceSecondaryButton(
                                        text = "Settings",
                                        onClick = {
                                            onDismiss()
                                            onOpenSettings()
                                        },
                                        modifier = Modifier.weight(0.7f)
                                    )
                                }
                            } else {
                                Button(
                                    onClick = onDismiss,
                                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceOnAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("console_close_button")
                                ) {
                                    Text("Close")
                                }
                            }
                        }
                    }
                    ProcessSessionState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun TouchOverlayPreviewBox(
    buttons: List<TouchButtonConfig>,
    bridge: TouchInputBridge
) {
    Surface(
        color = IceVoid,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            buttons.forEach { btn ->
                val drawW = (btn.widthDp * 0.56f).coerceAtLeast(32f)
                val drawH = (btn.heightDp * 0.56f).coerceAtLeast(28f)
                val x = (btn.xFraction * wPx - with(density) { drawW.dp.toPx() } / 2f).roundToInt()
                val y = (btn.yFraction * hPx - with(density) { drawH.dp.toPx() } / 2f).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x, y) }
                        .size(drawW.dp, drawH.dp)
                        .alpha(btn.opacity)
                        .clip(if (btn.action == ControlActionType.JOYSTICK) CircleShape else RoundedCornerShape(8.dp))
                        .background(IceSurfaceElevated)
                        .border(
                            1.dp,
                            IceCyan.copy(alpha = 0.55f),
                            if (btn.action == ControlActionType.JOYSTICK) CircleShape else RoundedCornerShape(8.dp)
                        )
                        .pointerInput(btn.id) {
                            detectTapGestures(
                                onPress = {
                                    if (btn.action == ControlActionType.JOYSTICK) {
                                        bridge.updateJoystickVector(0f, -0.8f)
                                        tryAwaitRelease()
                                        bridge.updateJoystickVector(0f, 0f)
                                    } else {
                                        bridge.dispatchAction(btn.action, isDown = true)
                                        tryAwaitRelease()
                                        bridge.dispatchAction(btn.action, isDown = false)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = btn.label.take(5),
                        style = MaterialTheme.typography.labelSmall,
                        color = IceTextPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LogListBox(lines: List<String>) {
    Surface(
        color = IceVoid,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, IceOutline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = 260.dp)
    ) {
        if (lines.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Text("Waiting for JVM stdout/stderr...", style = MaterialTheme.typography.bodySmall, color = IceTextMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(lines) { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            line.contains("[BLOCKER]") || line.contains("[ERROR]") || line.contains("[EXCEPTION]") -> IceCrimson
                            line.contains("[ICE Core") -> IceCyan
                            else -> IceTextPrimary
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CrashDiagnosisCard(diagnosis: CrashDiagnosis) {
    Surface(
        color = IceAmberContainer.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, IceAmber.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${diagnosis.category.displayName}: ${diagnosis.headline}",
                style = MaterialTheme.typography.titleSmall,
                color = IceAmber
            )
            Text(
                text = diagnosis.rootCause,
                style = MaterialTheme.typography.bodySmall,
                color = IceTextPrimary
            )
            diagnosis.repairSteps.forEachIndexed { idx, step ->
                Text(
                    text = "${idx + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceTextSecondary
                )
            }
        }
    }
}
