package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.local.GameInstance
import com.example.icecore.GraphicsBackend
import com.example.ui.components.CrashDiagnosisCard
import com.example.ui.components.IceMetricTile
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSectionHeader
import com.example.ui.components.IceStatusBadge
import com.example.ui.components.IceSubScreenTopBar
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceCrimson
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceMintContainer
import com.example.ui.theme.IceOutlineSubtle
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.DiagnosticTextState
import com.example.ui.viewmodel.IceLauncherViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun DiagnosticsAndPerformanceScreen(
    viewModel: IceLauncherViewModel,
    initialLogs: String?,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val instancesState by viewModel.instances.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareSnapshot.collectAsStateWithLifecycle()
    val diagnosticsState by viewModel.diagnostics.collectAsStateWithLifecycle()
    val diagDeepState by viewModel.diagDeepState.collectAsStateWithLifecycle()
    val diagImageState by viewModel.diagImageState.collectAsStateWithLifecycle()
    val diagQuickState by viewModel.diagQuickState.collectAsStateWithLifecycle()

    val activeId = (profileState as? UiState.Success)?.data?.activeInstanceId
    val instances = (instancesState as? UiState.Success)?.data.orEmpty()
    val activeInstance = instances.firstOrNull { it.id == activeId } ?: instances.firstOrNull()
        ?: GameInstance(name = "Default 1.21.4", minecraftVersion = "1.21.4", javaVersion = 21L, graphicsBackend = "MOBILEGLUES")

    var crashLogInput by remember(initialLogs) {
        mutableStateOf(
            initialLogs ?: "java.lang.RuntimeException: Mixin transformation failed for sodium.mixins.json\n" +
                "Caused by: org.lwjgl.opengl.GLException: GLSL 330 is not supported by active driver"
        )
    }
    var quickQuestion by remember { mutableStateOf("") }
    var screenshotNote by remember { mutableStateOf("Shader glitch / black screen diagnostic") }

    val deterministicDiagnosis = remember(crashLogInput, activeInstance, hardware) {
        viewModel.iceCore.crashEngine.diagnose(
            logs = crashLogInput,
            minecraftVersion = activeInstance.minecraftVersion,
            javaVersion = activeInstance.javaVersion.toInt(),
            backend = GraphicsBackend.fromString(activeInstance.graphicsBackend),
            allocatedRamMb = activeInstance.allocatedRamMb.toInt(),
            hardware = hardware
        )
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    viewModel.analyzeCrashScreenshot(bmp, screenshotNote, activeInstance)
                } else {
                    viewModel.showBanner("Could not decode selected screenshot.")
                }
            }.onFailure {
                viewModel.showBanner("Image read error: ${it.localizedMessage}")
            }
        }
    }

    Scaffold(
        containerColor = IceVoid,
        topBar = {
            IceSubScreenTopBar(
                title = "Diagnostics & Telemetry",
                subtitle = "ICE Core Hardware Probe, Crash Analyzer & Compatibility Guide",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                IceSectionHeader(
                    title = "Hardware Probe Snapshot",
                    subtitle = "${hardware.deviceModel} • Android ${hardware.androidVersion} (${hardware.primaryAbi})",
                    trailing = {
                        IconButton(onClick = { viewModel.refreshHardware() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = IceCyan)
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IceMetricTile(Icons.Rounded.Memory, "Available RAM", "${hardware.availableRamMb} / ${hardware.totalRamMb} MB", IceCyan, modifier = Modifier.weight(1f))
                        IceMetricTile(Icons.Rounded.Speed, "CPU / Launcher", "${hardware.cpuCores} cores • ${hardware.launcherProcessRamMb}MB", IceMint, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IceMetricTile(Icons.Rounded.Thermostat, "Thermal", hardware.thermalStatusLabel, if (hardware.thermalThrottling) IceAmber else IceMint, modifier = Modifier.weight(1f))
                        IceMetricTile(Icons.Rounded.BugReport, "GPU Renderer", hardware.gpuRenderer, IceCyan, modifier = Modifier.weight(1f))
                    }
                }
            }

            item {
                IceSectionHeader(
                    title = "Offline Signature Analyzer",
                    subtitle = "Instant rule classification for JVM, GPU, Mixin & LMK faults"
                )
                Spacer(Modifier.height(8.dp))
                CrashDiagnosisCard(diagnosis = deterministicDiagnosis)
            }

            // Deep Crash Log Analyzer (Zero AI mention)
            item {
                IcePanelCard(borderColor = IceCyan.copy(alpha = 0.45f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = IceCyan)
                            Text("Deep Crash Log Analyzer", style = MaterialTheme.typography.titleMedium)
                        }
                        IceStatusBadge("ICE Core Log Engine", color = IceCyan, containerColor = IceDeepBlue)
                        OutlinedTextField(
                            value = crashLogInput,
                            onValueChange = { crashLogInput = it },
                            label = { Text("Minecraft / JVM Crash Log") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth().testTag("crash_log_input")
                        )
                        Button(
                            onClick = { viewModel.runDeepCrashDiagnosis(activeInstance, crashLogInput) },
                            enabled = diagDeepState !is DiagnosticTextState.Loading && diagDeepState !is DiagnosticTextState.Streaming,
                            colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceVoid),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_deep_diagnosis_button")
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.diagnose_crash))
                        }
                        DiagnosticStateOutputCard(diagDeepState)
                    }
                }
            }

            // Visual Glitch Inspector (Zero AI mention)
            item {
                IcePanelCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = IceMint)
                            Text("Visual Glitch Inspector", style = MaterialTheme.typography.titleMedium)
                        }
                        IceStatusBadge("Screenshot Frame Inspector", color = IceMint, containerColor = IceMintContainer)
                        OutlinedTextField(
                            value = screenshotNote,
                            onValueChange = { screenshotNote = it },
                            label = { Text("Symptom Note") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = diagImageState !is DiagnosticTextState.Loading,
                            border = BorderStroke(1.dp, IceMint),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_crash_screenshot_button")
                        ) {
                            Text(stringResource(R.string.analyze_screenshot))
                        }
                        DiagnosticStateOutputCard(diagImageState)
                    }
                }
            }

            // Compatibility Guide (Zero AI mention)
            item {
                IcePanelCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = IceCyan)
                            Text(stringResource(R.string.quick_troubleshoot), style = MaterialTheme.typography.titleMedium)
                        }
                        IceStatusBadge("Hardware & Mod Compatibility", color = IceCyan, containerColor = IceDeepBlue)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = quickQuestion,
                                onValueChange = { quickQuestion = it },
                                label = { Text("Ask about MobileGlues, Zink, Sodium, Java...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("diag_quick_question_input")
                            )
                            Button(
                                onClick = { viewModel.askQuickCompatibility(quickQuestion) },
                                enabled = quickQuestion.isNotBlank() && diagQuickState !is DiagnosticTextState.Loading,
                                colors = ButtonDefaults.buttonColors(containerColor = IceCyan, contentColor = IceVoid),
                                modifier = Modifier.height(50.dp).testTag("diag_quick_ask_button")
                            ) {
                                Text("Check")
                            }
                        }
                        DiagnosticStateOutputCard(diagQuickState)
                    }
                }
            }

            val history = (diagnosticsState as? UiState.Success)?.data.orEmpty()
            if (history.isNotEmpty()) {
                item { Text("Saved Diagnostic Reports (${history.size})", style = MaterialTheme.typography.titleSmall, color = IceCyan) }
                items(history, key = { it.id }) { rec ->
                    IcePanelCard(borderColor = IceOutlineSubtle) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${rec.instanceName} • MC ${rec.minecraftVersion}", style = MaterialTheme.typography.titleSmall)
                            Text(rec.summary, style = MaterialTheme.typography.labelSmall, color = IceCyan)
                            Text(rec.recommendation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticStateOutputCard(state: DiagnosticTextState) {
    when (state) {
        DiagnosticTextState.Idle -> Unit
        DiagnosticTextState.Loading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = IceCyan, strokeWidth = 2.dp)
            Text("Inspecting diagnostics...", style = MaterialTheme.typography.bodySmall, color = IceCyan)
        }
        is DiagnosticTextState.Streaming -> Surface(
            color = IceSurfaceElevated,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, IceCyan.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Analyzing report...", style = MaterialTheme.typography.labelSmall, color = IceCyan)
                Text(state.text, style = MaterialTheme.typography.bodySmall)
            }
        }
        is DiagnosticTextState.Success -> Surface(
            color = IceSurfaceElevated,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, IceMint.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ICE Core Report", style = MaterialTheme.typography.labelSmall, color = IceMint)
                Text(state.text, style = MaterialTheme.typography.bodySmall)
            }
        }
        is DiagnosticTextState.Error -> Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium
        ) {
            Text(state.message, style = MaterialTheme.typography.bodySmall, color = IceCrimson, modifier = Modifier.padding(12.dp))
        }
    }
}
