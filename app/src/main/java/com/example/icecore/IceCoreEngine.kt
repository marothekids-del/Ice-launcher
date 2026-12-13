package com.example.icecore

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * ICE Core v1.0.0 — Independent Execution Engine Facade.
 * Orchestrates hardware probing, graphics backend routing, memory budgeting,
 * runtime validation, pre-flight verification, real JVM process execution, and crash diagnosis.
 */
class IceCoreEngine(private val context: Context) {

    companion object {
        const val ENGINE_NAME = "ICE Core"
        const val ENGINE_VERSION = "1.0.0-native"
        private const val MAX_LOG_LINES = 400
    }

    val hardwareDetector = DeviceCapabilityDetector(context)
    val graphicsEngine = GraphicsBackendEngine()
    val memoryAdvisor = MemoryBudgetAdvisor()
    val javaRuntimeManager = JavaRuntimeManager(context)
    val versionClient = MojangVersionClient(context)
    val modrinthClient = ModrinthClient()
    val crashEngine = CrashDiagnosisEngine()

    private val _sessionState = MutableStateFlow<ProcessSessionState>(ProcessSessionState.Idle)
    val sessionState: StateFlow<ProcessSessionState> = _sessionState.asStateFlow()

    @Volatile
    private var activeProcess: Process? = null
    private var monitorJob: Job? = null

    fun buildLaunchPlan(
        instanceId: String,
        instanceName: String,
        minecraftVersion: String,
        modLoader: ModLoader,
        requestedJavaVersion: Int,
        requestedBackend: GraphicsBackend,
        requestedGraphicsProfile: GraphicsProfile,
        performanceProfile: PerformanceProfile,
        allocatedRamMb: Int,
        customJvmArgs: String,
        playerUsername: String,
        playerUuid: String,
        hasSodiumOrIris: Boolean
    ): LaunchPlan {
        val hardware = hardwareDetector.captureSnapshot()
        val gfxRec = graphicsEngine.evaluate(
            hardware = hardware,
            requestedBackend = requestedBackend,
            requestedProfile = requestedGraphicsProfile,
            minecraftVersion = minecraftVersion,
            hasSodiumOrIris = hasSodiumOrIris
        )
        val memPlan = memoryAdvisor.calculatePlan(
            hardware = hardware,
            profile = performanceProfile,
            requestedRamMb = allocatedRamMb
        )

        val requiredJava = javaRuntimeManager.requiredJavaMajorForMinecraft(minecraftVersion)
        val javaBin = javaRuntimeManager.resolveJavaBinary(requestedJavaVersion)
        val gameDir = versionClient.getInstanceDir(instanceId)
        val versionInstalled = versionClient.isVersionInstalledLocally(instanceId, minecraftVersion)

        val blockers = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!versionInstalled) {
            blockers.add("Minecraft $minecraftVersion client files are not downloaded yet. Install or repair the instance in Library.")
        }
        if (javaBin == null) {
            blockers.add("OpenJDK $requestedJavaVersion (${hardware.primaryAbi}) is not installed in ICE Runtimes. Import a compatible runtime ZIP in Settings > Java Runtimes.")
        }
        if (requestedJavaVersion < requiredJava) {
            warnings.add("Minecraft $minecraftVersion requires Java $requiredJava (selected Java $requestedJavaVersion).")
        }
        gfxRec.compatibilityWarning?.let { warnings.add(it) }
        memPlan.warningMessage?.let { warnings.add(it) }

        val jvmFlags = buildList {
            add("-Xms${(allocatedRamMb / 2).coerceAtLeast(512)}M")
            add("-Xmx${allocatedRamMb}M")
            addAll(customJvmArgs.split(" ").filter { it.isNotBlank() })
            add("-Dminecraft.launcher.brand=ICE-Launcher")
            add("-Dminecraft.launcher.version=$ENGINE_VERSION")
            add("-Djava.io.tmpdir=${context.cacheDir.absolutePath}")
        }

        val env = linkedMapOf<String, String>().apply {
            putAll(gfxRec.envVars)
            put("HOME", gameDir.absolutePath)
            put("TMPDIR", context.cacheDir.absolutePath)
            put("ICE_PLAYER_NAME", playerUsername.ifBlank { "Player" })
            put("ICE_PLAYER_UUID", playerUuid.ifBlank { "00000000-0000-0000-0000-000000000000" })
        }

        val cmdPreview = buildString {
            append(javaBin?.absolutePath ?: "java$requestedJavaVersion")
            append(" ")
            append(jvmFlags.joinToString(" "))
            append(" -cp <verified-libraries>:${File(gameDir, "versions/$minecraftVersion/$minecraftVersion.jar").name}")
            append(" net.minecraft.client.main.Main")
            append(" --username ").append(playerUsername.ifBlank { "Player" })
            append(" --version ").append(minecraftVersion)
            append(" --gameDir ").append(gameDir.absolutePath)
        }

        return LaunchPlan(
            instanceId = instanceId,
            instanceName = instanceName,
            minecraftVersion = minecraftVersion,
            modLoader = modLoader,
            javaVersion = requestedJavaVersion,
            effectiveBackend = gfxRec.recommendedBackend,
            allocatedRamMb = allocatedRamMb,
            jvmArgs = jvmFlags,
            environment = env,
            gameDirPath = gameDir.absolutePath,
            commandLinePreview = cmdPreview,
            preflightBlockers = blockers,
            warnings = warnings
        )
    }

    /**
     * Launches the verified JVM runtime process if all pre-flight checks pass.
     * Never fakes a running game or synthetic FPS.
     */
    fun launchInstance(
        plan: LaunchPlan,
        scope: CoroutineScope
    ) {
        monitorJob?.cancel()
        monitorJob = scope.launch(Dispatchers.IO) {
            val hardware = hardwareDetector.captureSnapshot()
            val logs = ArrayDeque<String>(MAX_LOG_LINES)
            fun appendLog(line: String) {
                if (logs.size >= MAX_LOG_LINES) logs.removeFirst()
                logs.addLast(line)
            }

            _sessionState.value = ProcessSessionState.Preparing("Validating ICE Core pre-flight", 0.25f)
            appendLog("[ICE Core $ENGINE_VERSION] Instance: ${plan.instanceName} (MC ${plan.minecraftVersion}, ${plan.modLoader.displayName})")
            appendLog("[ICE Core] GPU: ${hardware.gpuRenderer} | Backend: ${plan.effectiveBackend.displayName}")
            appendLog("[ICE Core] Heap: ${plan.allocatedRamMb}MB | Free System RAM: ${hardware.availableRamMb}MB")

            if (plan.preflightBlockers.isNotEmpty()) {
                plan.preflightBlockers.forEach { appendLog("[BLOCKER] $it") }
                val joined = logs.joinToString("\n")
                val diag = crashEngine.diagnose(
                    logs = joined,
                    minecraftVersion = plan.minecraftVersion,
                    javaVersion = plan.javaVersion,
                    backend = plan.effectiveBackend,
                    allocatedRamMb = plan.allocatedRamMb,
                    hardware = hardware
                )
                _sessionState.value = ProcessSessionState.Exited(
                    instanceName = plan.instanceName,
                    exitCode = -1,
                    logLines = logs.toList(),
                    diagnosis = diag
                )
                return@launch
            }

            _sessionState.value = ProcessSessionState.Preparing("Starting OpenJDK ${plan.javaVersion} process", 0.7f)
            val javaBin = javaRuntimeManager.resolveJavaBinary(plan.javaVersion)
            if (javaBin == null) {
                appendLog("[ERROR] Java binary disappeared prior to exec.")
                _sessionState.value = ProcessSessionState.Exited(
                    instanceName = plan.instanceName,
                    exitCode = 127,
                    logLines = logs.toList(),
                    diagnosis = crashEngine.diagnose(logs.joinToString("\n"), plan.minecraftVersion, plan.javaVersion, plan.effectiveBackend, plan.allocatedRamMb, hardware)
                )
                return@launch
            }

            try {
                val gameDir = File(plan.gameDirPath)
                val cmd = mutableListOf(javaBin.absolutePath).apply {
                    addAll(plan.jvmArgs)
                    add("-jar")
                    add(File(gameDir, "versions/${plan.minecraftVersion}/${plan.minecraftVersion}.jar").absolutePath)
                    add("--username")
                    add(plan.environment["ICE_PLAYER_NAME"] ?: "Player")
                    add("--version")
                    add(plan.minecraftVersion)
                    add("--gameDir")
                    add(gameDir.absolutePath)
                }

                val pb = ProcessBuilder(cmd)
                    .directory(gameDir)
                    .redirectErrorStream(true)
                pb.environment().putAll(plan.environment)

                val process = pb.start()
                activeProcess = process
                val startedAt = System.currentTimeMillis()
                _sessionState.value = ProcessSessionState.Running(
                    instanceName = plan.instanceName,
                    minecraftVersion = plan.minecraftVersion,
                    backend = plan.effectiveBackend,
                    startedAtMs = startedAt,
                    logLines = logs.toList()
                )

                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        appendLog(line)
                        _sessionState.value = ProcessSessionState.Running(
                            instanceName = plan.instanceName,
                            minecraftVersion = plan.minecraftVersion,
                            backend = plan.effectiveBackend,
                            startedAtMs = startedAt,
                            logLines = logs.toList()
                        )
                    }
                }

                val exitCode = process.waitFor()
                activeProcess = null
                appendLog("[ICE Core] Process exited with code $exitCode")
                val diag = if (exitCode != 0) {
                    crashEngine.diagnose(
                        logs = logs.joinToString("\n"),
                        minecraftVersion = plan.minecraftVersion,
                        javaVersion = plan.javaVersion,
                        backend = plan.effectiveBackend,
                        allocatedRamMb = plan.allocatedRamMb,
                        hardware = hardware
                    )
                } else null

                _sessionState.value = ProcessSessionState.Exited(
                    instanceName = plan.instanceName,
                    exitCode = exitCode,
                    logLines = logs.toList(),
                    diagnosis = diag
                )
            } catch (e: Exception) {
                activeProcess = null
                appendLog("[EXCEPTION] ${e.javaClass.simpleName}: ${e.localizedMessage}")
                val diag = crashEngine.diagnose(
                    logs = logs.joinToString("\n"),
                    minecraftVersion = plan.minecraftVersion,
                    javaVersion = plan.javaVersion,
                    backend = plan.effectiveBackend,
                    allocatedRamMb = plan.allocatedRamMb,
                    hardware = hardware
                )
                _sessionState.value = ProcessSessionState.Exited(
                    instanceName = plan.instanceName,
                    exitCode = 1,
                    logLines = logs.toList(),
                    diagnosis = diag
                )
            }
        }
    }

    fun terminateActiveProcess() {
        activeProcess?.destroy()
        activeProcess = null
    }

    fun resetSession() {
        terminateActiveProcess()
        _sessionState.value = ProcessSessionState.Idle
    }
}
