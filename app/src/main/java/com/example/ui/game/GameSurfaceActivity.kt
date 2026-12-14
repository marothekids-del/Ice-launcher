package com.example.ui.game

import android.os.Bundle
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.core.service.IceWakeLockService
import com.example.features.controls.ButtonShape
import com.example.features.controls.ControlActionType
import com.example.features.controls.TouchButtonConfig
import com.example.features.controls.TouchInputBridge
import com.example.icecore.AndroidSurfaceBridge
import com.example.icecore.GraphicsBackend
import com.example.icecore.IceCoreEngine
import com.example.icecore.IceCoreSessionHost
import com.example.icecore.ProcessSessionState
import com.example.icecore.SurfaceBridgeState
import com.example.ui.components.CrashDiagnosisCard
import com.example.ui.components.IceStatusBadge
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCrimsonContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceLauncherTheme
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOnAccent
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextMuted
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceThemeState
import com.example.ui.theme.IceVoid
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dedicated immersive landscape viewport activity for Vanilla Minecraft Java Edition.
 *
 * Hosts an Android `SurfaceView` bound to [AndroidSurfaceBridge] (`EGL14` window surface +
 * native `.so` probe), attaches [TouchInputBridge] for HUD / keyboard / look forwarding, and
 * mirrors live [IceCoreEngine.sessionState] stdout/stderr logs cleanly.
 */
class GameSurfaceActivity : ComponentActivity() {

    private val iceCore: IceCoreEngine by lazy { IceCoreSessionHost.getEngine(applicationContext) }
    private val touchBridge: TouchInputBridge get() = IceCoreSessionHost.touchInputBridge
    private val surfaceBridge: AndroidSurfaceBridge get() = IceCoreSessionHost.surfaceBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IceThemeState.init(this)
        enableEdgeToEdge()
        configureImmersiveSystemBars()

        lifecycleScope.launch {
            IceWakeLockService.exitRequested.collect {
                iceCore.terminateActiveProcess()
                finishAndRemoveTask()
            }
        }

        val initialBackendName = intent?.getStringExtra(EXTRA_BACKEND_NAME)
        val initialBackend = initialBackendName?.let { GraphicsBackend.fromString(it) }
            ?: IceCoreSessionHost.activeLaunchPlan.value?.effectiveBackend
            ?: GraphicsBackend.GL4ES

        setContent {
            IceLauncherTheme {
                val sessionState by iceCore.sessionState.collectAsStateWithLifecycle()
                val surfaceState by surfaceBridge.state.collectAsStateWithLifecycle()
                val overlayButtons by IceCoreSessionHost.overlayButtons.collectAsStateWithLifecycle()
                val activePlan by IceCoreSessionHost.activeLaunchPlan.collectAsStateWithLifecycle()

                GameViewportScreen(
                    sessionState = sessionState,
                    surfaceState = surfaceState,
                    activeBackend = activePlan?.effectiveBackend ?: initialBackend,
                    overlayButtons = overlayButtons,
                    touchBridge = touchBridge,
                    onSurfaceCreated = { holder, backend ->
                        surfaceBridge.onSurfaceCreated(this@GameSurfaceActivity, holder, backend)
                    },
                    onSurfaceChanged = { holder, width, height, backend ->
                        surfaceBridge.onSurfaceChanged(this@GameSurfaceActivity, holder, width, height, backend)
                    },
                    onSurfaceDestroyed = {
                        surfaceBridge.onSurfaceDestroyed()
                    },
                    onStopProcess = { iceCore.terminateActiveProcess() },
                    onRestartProcess = { iceCore.restartLastInstance(lifecycleScope) },
                    onExitViewport = { finish() }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        touchBridge.releaseAll()
        touchBridge.attachView(null)
        surfaceBridge.onSurfaceDestroyed()
        super.onDestroy()
    }

    private fun configureImmersiveSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        const val EXTRA_BACKEND_NAME = "extra_backend_name"
    }
}

@Composable
private fun GameViewportScreen(
    sessionState: ProcessSessionState,
    surfaceState: SurfaceBridgeState,
    activeBackend: GraphicsBackend,
    overlayButtons: List<TouchButtonConfig>,
    touchBridge: TouchInputBridge,
    onSurfaceCreated: (SurfaceHolder, GraphicsBackend) -> Unit,
    onSurfaceChanged: (SurfaceHolder, Int, Int, GraphicsBackend) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onStopProcess: () -> Unit,
    onRestartProcess: () -> Unit,
    onExitViewport: () -> Unit
) {
    var showTouchOverlay by remember { mutableStateOf(true) }
    var showConsoleDrawer by remember { mutableStateOf(sessionState !is ProcessSessionState.Running) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Real SurfaceView + EGL14 Native Window Callback Host
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    isFocusable = true
                    isFocusableInTouchMode = true
                    keepScreenOn = true
                    touchBridge.attachView(this)
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            onSurfaceCreated(holder, activeBackend)
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            onSurfaceChanged(holder, width, height, activeBackend)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            onSurfaceDestroyed()
                        }
                    })
                    requestFocus()
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("game_native_surface_view")
        )

        // 2. Camera Look Drag Layer (captures swipe look outside buttons)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        touchBridge.onCameraDrag(dragAmount.x, dragAmount.y)
                    }
                }
        )

        // 3. Touch Control HUD Overlay Layer
        if (showTouchOverlay && overlayButtons.isNotEmpty()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val density = LocalDensity.current
                val maxW = with(density) { maxWidth.toPx() }
                val maxH = with(density) { maxHeight.toPx() }

                overlayButtons.forEach { btn ->
                    val wPx = with(density) { btn.widthDp.dp.toPx() }
                    val hPx = with(density) { btn.heightDp.dp.toPx() }
                    val xOff = (btn.xFraction * maxW - wPx / 2f).roundToInt().coerceIn(0, (maxW - wPx).roundToInt().coerceAtLeast(0))
                    val yOff = (btn.yFraction * maxH - hPx / 2f).roundToInt().coerceIn(0, (maxH - hPx).roundToInt().coerceAtLeast(0))
                    val shape = when (btn.shape) {
                        ButtonShape.CIRCLE -> CircleShape
                        ButtonShape.ROUNDED -> RoundedCornerShape(12.dp)
                        ButtonShape.DIAMOND -> RoundedCornerShape(16.dp)
                    }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(xOff, yOff) }
                            .size(btn.widthDp.dp, btn.heightDp.dp)
                            .alpha(btn.opacity)
                            .clip(shape)
                            .background(IceSurfaceElevated.copy(alpha = 0.65f))
                            .border(1.dp, IceCyan.copy(alpha = 0.55f), shape)
                            .pointerInput(btn.id) {
                                detectTapGestures(
                                    onPress = {
                                        if (btn.action == ControlActionType.JOYSTICK) {
                                            touchBridge.updateJoystickVector(0f, -0.85f)
                                            tryAwaitRelease()
                                            touchBridge.updateJoystickVector(0f, 0f)
                                        } else {
                                            touchBridge.dispatchAction(btn.action, isDown = true)
                                            tryAwaitRelease()
                                            touchBridge.dispatchAction(btn.action, isDown = false)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = btn.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = IceTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 4. Floating Top Telemetry & Session Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = IceSurface.copy(alpha = 0.9f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, IceOutline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onExitViewport,
                        modifier = Modifier.size(34.dp).testTag("viewport_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Return to launcher",
                            tint = IceCyan
                        )
                    }
                    Column {
                        val title = when (sessionState) {
                            is ProcessSessionState.Running -> "${sessionState.instanceName} · Running"
                            is ProcessSessionState.Preparing -> sessionState.step
                            is ProcessSessionState.Exited -> "${sessionState.instanceName} · Exit ${sessionState.exitCode}"
                            ProcessSessionState.Idle -> "Vanilla Surface Host (${activeBackend.displayName.substringBefore(" (")})"
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = IceTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${surfaceState.eglConfigSummary} · Native .so missing: ${surfaceState.missingBridgeLibs.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (surfaceState.eglReady && surfaceState.missingBridgeLibs.isEmpty()) IceMint else IceAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    onClick = { showTouchOverlay = !showTouchOverlay },
                    color = IceSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (showTouchOverlay) IceCyan else IceOutline),
                    modifier = Modifier.testTag("viewport_toggle_hud_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Gamepad,
                        contentDescription = "Toggle HUD",
                        tint = if (showTouchOverlay) IceCyan else IceTextSecondary,
                        modifier = Modifier.padding(10.dp).size(18.dp)
                    )
                }
                Surface(
                    onClick = { showConsoleDrawer = !showConsoleDrawer },
                    color = IceSurface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (showConsoleDrawer) IceCyan else IceOutline),
                    modifier = Modifier.testTag("viewport_toggle_console_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = "Toggle console logs",
                        tint = if (showConsoleDrawer) IceCyan else IceTextSecondary,
                        modifier = Modifier.padding(10.dp).size(18.dp)
                    )
                }
            }
        }

        // 5. Collapsible Native Bridge & Process Console Sheet
        AnimatedVisibility(
            visible = showConsoleDrawer,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
        ) {
            Surface(
                color = IceSurface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, IceOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IceStatusBadge(
                                label = if (surfaceState.eglReady) "EGL14 Bound" else "EGL Pending",
                                color = if (surfaceState.eglReady) IceMint else IceAmber,
                                containerColor = if (surfaceState.eglReady) IceMintContainer else IceAmberContainer
                            )
                            IceStatusBadge(
                                label = if (surfaceState.missingBridgeLibs.isEmpty()) "ARM64 Bridge Ready" else "Needs ARM64 NDK .so",
                                color = if (surfaceState.missingBridgeLibs.isEmpty()) IceMint else IceAmber,
                                containerColor = if (surfaceState.missingBridgeLibs.isEmpty()) IceMintContainer else IceAmberContainer
                            )
                        }
                        if (sessionState is ProcessSessionState.Running) {
                            Button(
                                onClick = onStopProcess,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = IceCrimsonContainer,
                                    contentColor = IceCrimson
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onRestartProcess,
                                    border = BorderStroke(1.dp, IceOutline),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = IceCyan, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry Launch", style = MaterialTheme.typography.labelSmall, color = IceTextPrimary)
                                }
                                Button(
                                    onClick = onExitViewport,
                                    colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceOnAccent),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Launcher", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (surfaceState.missingBridgeLibs.isNotEmpty()) {
                        Text(
                            text = "Native ARM64 bridge libraries not compiled yet (${surfaceState.missingBridgeLibs.joinToString(", ")}). " +
                                "EGL14 Surface (${surfaceState.surfaceWidth}x${surfaceState.surfaceHeight}) & ${surfaceState.glesRenderer.ifBlank { "SurfaceView" }} are active; " +
                                "NDK toolchain is required to compile C/C++ GLFW/GL4ES shared libraries.",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceAmber
                        )
                    }

                    if (sessionState is ProcessSessionState.Exited && sessionState.diagnosis != null) {
                        CrashDiagnosisCard(diagnosis = sessionState.diagnosis)
                    }

                    val logLines = when (sessionState) {
                        is ProcessSessionState.Running -> sessionState.logLines
                        is ProcessSessionState.Exited -> sessionState.logLines
                        is ProcessSessionState.Preparing -> listOf(sessionState.step)
                        ProcessSessionState.Idle -> emptyList()
                    }
                    Surface(
                        color = IceVoid,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 76.dp, max = 140.dp)
                    ) {
                        if (logLines.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                                Text("Waiting for OpenJDK / ICE Core output...", style = MaterialTheme.typography.bodySmall, color = IceTextMuted)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                items(logLines) { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            "[BLOCKER]" in line || "[ERROR]" in line -> IceCrimson
                                            "[ICE Core" in line -> IceCyan
                                            else -> IceTextPrimary
                                        }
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
