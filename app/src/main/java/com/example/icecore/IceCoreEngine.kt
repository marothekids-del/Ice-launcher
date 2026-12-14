package com.example.icecore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * ICE Core — Real Minecraft Java Execution Engine.
 *
 * Responsibilities:
 * - Resolves merged Mojang + ModLoader metadata (`inheritsFrom`, `mainClass`, full `-cp`, natives, assets).
 * - Substitutes all `${...}` JVM and Game argument variables with real paths & auth profile values.
 * - Verifies OpenJDK binary, ABI compatibility, live `java -version` exec capability, game artifacts,
 *   and native graphics `.so` availability before launching.
 * - Executes a real JVM child process via `ProcessBuilder`, streams live stdout/stderr, tracks exit
 *   codes cleanly, and supports Stop / Restart. Never emits synthetic Running state on blockers.
 */
class IceCoreEngine(private val context: Context) {

    companion object {
        const val ENGINE_NAME = "ICE Core"
        const val ENGINE_VERSION = "1.0.0-native"
        private const val MAX_LOG_LINES = 500
        private val TOKEN_REGEX = Regex("""\$\{([^}]+)\}""")

        fun substituteLaunchTokens(tokens: List<String>, vars: Map<String, String>): List<String> {
            return tokens.map { token ->
                TOKEN_REGEX.replace(token) { match ->
                    val key = match.groupValues[1]
                    vars[key] ?: match.value
                }
            }
        }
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
    @Volatile
    private var lastLaunchPlan: LaunchPlan? = null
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
        hasSodiumOrIris: Boolean,
        resolutionScalePercent: Int = 100,
        loaderVersion: String = "",
        mcAccessToken: String = "0",
        userType: String = "legacy"
    ): LaunchPlan {
        val hardware = hardwareDetector.captureSnapshot()
        val gfxRec = graphicsEngine.evaluate(
            hardware = hardware,
            requestedBackend = requestedBackend,
            requestedProfile = requestedGraphicsProfile,
            minecraftVersion = minecraftVersion,
            hasSodiumOrIris = hasSodiumOrIris,
            context = context
        )
        val memPlan = memoryAdvisor.calculatePlan(
            hardware = hardware,
            profile = performanceProfile,
            requestedRamMb = allocatedRamMb
        )

        val requiredJava = javaRuntimeManager.requiredJavaMajorForMinecraft(minecraftVersion)
        val runtimeDir = File(context.filesDir, "ice_runtimes/jre-$requestedJavaVersion-${hardware.primaryAbi}")
        val runtimeCheck = javaRuntimeManager.verifyRuntimeDirectory(
            dir = runtimeDir,
            expectedMajor = requestedJavaVersion,
            expectedAbi = hardware.primaryAbi,
            runLiveExecCheck = false
        )

        val gameDir = versionClient.getInstanceDir(instanceId)
        val launchMeta = versionClient.resolveLaunchMetadata(
            instanceId = instanceId,
            mcVersion = minecraftVersion,
            modLoader = modLoader,
            loaderVersion = loaderVersion
        )

        val blockers = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!runtimeCheck.installed) {
            blockers.add("OpenJDK $requestedJavaVersion (${hardware.primaryAbi}) is not installed in ICE Runtimes. Download or import a compatible archive in Settings > Java Runtimes.")
        } else if (!runtimeCheck.integrityVerified) {
            blockers.add(runtimeCheck.detail)
        }

        if (requestedJavaVersion < requiredJava) {
            warnings.add("Minecraft $minecraftVersion requires Java $requiredJava compatibility (currently selected: Java $requestedJavaVersion).")
        }

        if (launchMeta == null || !launchMeta.clientJarFile.exists() || launchMeta.clientJarFile.length() <= 1024L) {
            blockers.add("Minecraft $minecraftVersion client files are missing locally. Tap Install / Play to download official Mojang files.")
        } else {
            if (launchMeta.missingClasspathJars.isNotEmpty()) {
                blockers.add("${launchMeta.missingClasspathJars.size} required library/client JARs missing (first: ${launchMeta.missingClasspathJars.first().name}).")
            }
            if (!launchMeta.assetIndexFile.exists() || launchMeta.missingAssetObjects > 0) {
                blockers.add("Missing asset index or ${launchMeta.missingAssetObjects} asset object(s) in assets/objects. Run Repair/Install.")
            }
            launchMeta.loaderStatusNote?.let { warnings.add(it) }
        }

        if (gfxRec.recommendedBackend == GraphicsBackend.GL4ES &&
            gfxRec.gl4esCompatibility == Gl4esCompatibilityTier.UNSUPPORTED
        ) {
            blockers.add(
                gfxRec.gl4esCompatibilityNote
                    ?: "GL4ES is not compatible with Minecraft $minecraftVersion. Switch renderer to MobileGlues or Zink+Turnip."
            )
        }

        if (!gfxRec.isNativeLibAvailable && gfxRec.requiredLibraryNames.isNotEmpty()) {
            blockers.add("Native graphics translation library (${gfxRec.requiredLibraryNames.joinToString(" or ")}) is not bundled for ${gfxRec.recommendedBackend.displayName}.")
        }
        gfxRec.compatibilityWarning?.let { warnings.add(it) }
        memPlan.warningMessage?.let { warnings.add(it) }

        val nativesPath = launchMeta?.nativesDir?.absolutePath
            ?: File(gameDir, "versions/$minecraftVersion/natives").absolutePath
        val assetsRootPath = launchMeta?.assetsRootDir?.absolutePath
            ?: versionClient.sharedAssetsDir.absolutePath
        val assetIndexId = launchMeta?.assetIndexId?.ifBlank { minecraftVersion } ?: minecraftVersion
        val mainClass = launchMeta?.mainClass?.ifBlank { "net.minecraft.client.main.Main" }
            ?: "net.minecraft.client.main.Main"
        val classpathFiles = launchMeta?.classpathJars
            ?: listOf(File(gameDir, "versions/$minecraftVersion/$minecraftVersion.jar"))
        val classpathString = classpathFiles.joinToString(File.pathSeparator) { it.absolutePath }

        val cleanUser = playerUsername.ifBlank { "Player" }
        val cleanUuid = playerUuid.ifBlank { "00000000-0000-0000-0000-000000000000" }
        val cleanToken = mcAccessToken.ifBlank { "0" }

        val tokenVars = mapOf(
            "auth_player_name" to cleanUser,
            "version_name" to (launchMeta?.profileId ?: minecraftVersion),
            "game_directory" to gameDir.absolutePath,
            "assets_root" to assetsRootPath,
            "assets_index_name" to assetIndexId,
            "auth_uuid" to cleanUuid,
            "auth_access_token" to cleanToken,
            "user_type" to userType.ifBlank { "legacy" },
            "version_type" to "ICE-Launcher",
            "clientid" to "ICE-Client",
            "auth_xuid" to "0",
            "natives_directory" to nativesPath,
            "launcher_name" to "ICE-Launcher",
            "launcher_version" to ENGINE_VERSION,
            "classpath" to classpathString,
            "classpath_separator" to File.pathSeparator,
            "library_directory" to versionClient.sharedLibrariesDir.absolutePath,
            "resolution_width" to "1280",
            "resolution_height" to "720"
        )

        val resolvedMetaJvmArgs = if (launchMeta != null && launchMeta.jvmArgTokens.isNotEmpty()) {
            val cleaned = mutableListOf<String>()
            var skipNextCpValue = false
            for (tok in launchMeta.jvmArgTokens) {
                if (skipNextCpValue) {
                    skipNextCpValue = false
                    continue
                }
                if (tok == "-cp" || tok == "-classpath") {
                    skipNextCpValue = true
                    continue
                }
                if (tok == "-XstartOnFirstThread" || tok.contains("\${classpath}")) continue
                cleaned.add(tok)
            }
            substituteLaunchTokens(cleaned, tokenVars)
        } else {
            emptyList()
        }

        val jvmFlags = buildList {
            add("-Xms${(allocatedRamMb / 2).coerceAtLeast(512)}M")
            add("-Xmx${allocatedRamMb}M")
            add("-Djava.library.path=$nativesPath")
            add("-Dminecraft.launcher.brand=ICE-Launcher")
            add("-Dminecraft.launcher.version=$ENGINE_VERSION")
            add("-Djava.io.tmpdir=${context.cacheDir.absolutePath}")
            addAll(customJvmArgs.split(" ").filter { it.isNotBlank() })
            resolvedMetaJvmArgs.forEach { flag ->
                if (!flag.startsWith("-Djava.library.path=") && flag !in this) {
                    add(flag)
                }
            }
        }

        val resolvedGameArgs = if (launchMeta != null && launchMeta.gameArgTokens.isNotEmpty()) {
            substituteLaunchTokens(launchMeta.gameArgTokens, tokenVars)
        } else {
            listOf(
                "--username", cleanUser,
                "--version", minecraftVersion,
                "--gameDir", gameDir.absolutePath,
                "--assetsDir", assetsRootPath,
                "--assetIndex", assetIndexId,
                "--uuid", cleanUuid,
                "--accessToken", cleanToken,
                "--userType", userType.ifBlank { "legacy" },
                "--versionType", "ICE-Launcher"
            )
        }

        val clampedScale = resolutionScalePercent.coerceIn(50, 100)
        val javaHomeDir = runtimeCheck.javaBinary?.parentFile?.parentFile
        val ldPaths = buildList {
            runtimeCheck.libJvmFile?.parentFile?.absolutePath?.let { add(it) }
            javaHomeDir?.let { File(it, "lib").takeIf { f -> f.exists() }?.absolutePath }?.let { add(it) }
            javaHomeDir?.let { File(it, "lib/jli").takeIf { f -> f.exists() }?.absolutePath }?.let { add(it) }
            if (File(nativesPath).exists()) add(nativesPath)
            gfxRec.envVars["ICE_RENDERER_LD_PATH"]?.takeIf { it.isNotBlank() }?.let { add(it) }
            context.applicationInfo?.nativeLibraryDir?.let { add(it) }
        }.distinct()

        val env = linkedMapOf<String, String>().apply {
            putAll(gfxRec.envVars)
            put("HOME", gameDir.absolutePath)
            put("TMPDIR", context.cacheDir.absolutePath)
            if (javaHomeDir != null) put("JAVA_HOME", javaHomeDir.absolutePath)
            if (ldPaths.isNotEmpty()) put("LD_LIBRARY_PATH", ldPaths.joinToString(":"))
            put("ICE_PLAYER_NAME", cleanUser)
            put("ICE_PLAYER_UUID", cleanUuid)
            put("ICE_RENDER_SCALE", clampedScale.toString())
        }

        val javaDisplay = runtimeCheck.javaBinary?.absolutePath ?: "<missing-openjdk-$requestedJavaVersion>"
        val cmdPreview = buildString {
            append(javaDisplay)
            append(" ")
            append(jvmFlags.joinToString(" "))
            append(" -cp <").append(classpathFiles.size).append(" verified JARs>")
            append(" ").append(mainClass)
            append(" ").append(
                resolvedGameArgs.map { arg ->
                    if (cleanToken != "0" && arg == cleanToken) "<redacted-token>" else arg
                }.joinToString(" ")
            )
        }

        val ready = blockers.isEmpty() && runtimeCheck.javaBinary != null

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
            warnings = warnings.distinct(),
            mainClass = mainClass,
            classpathJars = classpathFiles.map { it.absolutePath },
            nativesDirPath = nativesPath,
            assetsRootPath = assetsRootPath,
            assetsIndexId = assetIndexId,
            gameArgs = resolvedGameArgs,
            resolvedVersionChain = launchMeta?.versionChain ?: listOf(minecraftVersion),
            javaBinaryPath = runtimeCheck.javaBinary?.absolutePath,
            isReadyToExecute = ready
        )
    }

    fun restartLastInstance(scope: CoroutineScope) {
        val plan = lastLaunchPlan ?: return
        launchInstance(plan, scope)
    }

    /**
     * Executes a real OpenJDK child process via `ProcessBuilder`.
     * Never fakes a Running state if OpenJDK, Mojang libraries/assets, or native graphics `.so`
     * bridges are missing or fail live execution verification.
     */
    fun launchInstance(
        plan: LaunchPlan,
        scope: CoroutineScope
    ) {
        lastLaunchPlan = plan
        terminateActiveProcess()
        monitorJob = scope.launch(Dispatchers.IO) {
            val hardware = hardwareDetector.captureSnapshot()
            val logs = ArrayDeque<String>(MAX_LOG_LINES)
            fun appendLog(line: String) {
                if (logs.size >= MAX_LOG_LINES) logs.removeFirst()
                logs.addLast(line)
            }

            fun failWithLogs(exitCode: Int = -1) {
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
                    exitCode = exitCode,
                    logLines = logs.toList(),
                    diagnosis = diag
                )
            }

            _sessionState.value = ProcessSessionState.Preparing("Running ICE Core pre-flight checks", 0.25f)
            appendLog("[ICE Core $ENGINE_VERSION] Instance: ${plan.instanceName} (MC ${plan.minecraftVersion}, ${plan.modLoader.displayName})")
            appendLog("[ICE Core] Version chain: ${plan.resolvedVersionChain.joinToString(" -> ")} | Main: ${plan.mainClass}")
            appendLog("[ICE Core] GPU: ${hardware.gpuRenderer} | Backend: ${plan.effectiveBackend.displayName}")
            appendLog("[ICE Core] Heap: ${plan.allocatedRamMb}MB | Scale: ${plan.environment["ICE_RENDER_SCALE"] ?: "100"}% | Free RAM: ${hardware.availableRamMb}MB")

            // Live OpenJDK execution probe (bin/java -version)
            val runtimeDir = File(context.filesDir, "ice_runtimes/jre-${plan.javaVersion}-${hardware.primaryAbi}")
            val liveRuntimeCheck = javaRuntimeManager.verifyRuntimeDirectory(
                dir = runtimeDir,
                expectedMajor = plan.javaVersion,
                expectedAbi = hardware.primaryAbi,
                runLiveExecCheck = true
            )

            val allBlockers = plan.preflightBlockers.toMutableList()
            if (liveRuntimeCheck.installed && !liveRuntimeCheck.integrityVerified && liveRuntimeCheck.detail !in allBlockers) {
                allBlockers.add(liveRuntimeCheck.detail)
            }

            if (allBlockers.isNotEmpty() || !plan.isReadyToExecute || liveRuntimeCheck.javaBinary == null) {
                allBlockers.forEach { appendLog("[BLOCKER] $it") }
                if (allBlockers.isEmpty()) {
                    appendLog("[BLOCKER] Launch plan prerequisites incomplete (missing Java executable or game artifacts).")
                }
                failWithLogs(-1)
                return@launch
            }

            val javaBin = liveRuntimeCheck.javaBinary
            val gameDir = File(plan.gameDirPath)

            _sessionState.value = ProcessSessionState.Preparing(
                "Starting OpenJDK ${plan.javaVersion} (${plan.classpathJars.size} JARs)",
                0.75f
            )
            appendLog("[ICE Core] Runtime verified: ${liveRuntimeCheck.detail}")
            appendLog("[ICE Core] Spawning JVM process...")

            try {
                val cmd = mutableListOf(javaBin.absolutePath).apply {
                    addAll(plan.jvmArgs)
                    add("-cp")
                    add(plan.classpathJars.joinToString(File.pathSeparator))
                    add(plan.mainClass)
                    addAll(plan.gameArgs)
                }

                val pb = ProcessBuilder(cmd)
                    .directory(gameDir)
                    .redirectErrorStream(true)
                pb.environment().putAll(plan.environment)

                val process = pb.start()
                activeProcess = process
                val startedAt = System.currentTimeMillis()

                // Verify process stayed alive before declaring Running
                if (!process.isAlive) {
                    val immediateOutput = process.inputStream.bufferedReader().readText().trim()
                    if (immediateOutput.isNotBlank()) {
                        immediateOutput.lines().forEach { appendLog(it) }
                    }
                    val code = process.waitFor()
                    activeProcess = null
                    appendLog("[ERROR] JVM exited immediately after startup (code $code)")
                    failWithLogs(code)
                    return@launch
                }

                _sessionState.value = ProcessSessionState.Running(
                    instanceName = plan.instanceName,
                    minecraftVersion = plan.minecraftVersion,
                    backend = plan.effectiveBackend,
                    startedAtMs = startedAt,
                    logLines = logs.toList(),
                    activeProcessAlive = true
                )

                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        appendLog(line)
                        if (activeProcess === process) {
                            _sessionState.value = ProcessSessionState.Running(
                                instanceName = plan.instanceName,
                                minecraftVersion = plan.minecraftVersion,
                                backend = plan.effectiveBackend,
                                startedAtMs = startedAt,
                                logLines = logs.toList(),
                                activeProcessAlive = process.isAlive
                            )
                        }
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
            } catch (e: CancellationException) {
                terminateActiveProcess()
                throw e
            } catch (e: Exception) {
                activeProcess = null
                appendLog("[EXCEPTION] ${e.javaClass.simpleName}: ${e.localizedMessage}")
                failWithLogs(1)
            }
        }
    }

    fun terminateActiveProcess() {
        monitorJob?.cancel()
        monitorJob = null
        val proc = activeProcess
        activeProcess = null
        if (proc != null) {
            runCatching {
                proc.destroy()
                if (!proc.waitFor(250, TimeUnit.MILLISECONDS) && proc.isAlive) {
                    proc.destroyForcibly()
                }
            }
        }
    }

    fun resetSession() {
        terminateActiveProcess()
        _sessionState.value = ProcessSessionState.Idle
    }
}
