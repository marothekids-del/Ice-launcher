package com.example.icecore

import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class ElfBinaryInspection(
    val isValidElf: Boolean,
    val is64Bit: Boolean,
    val detectedAbi: String,
    val rawMachineHex: String
)

data class RuntimeVerificationResult(
    val installed: Boolean,
    val integrityVerified: Boolean,
    val executableVerified: Boolean,
    val detectedMajor: Int?,
    val detectedAbi: String,
    val javaBinary: File?,
    val libJvmFile: File?,
    val versionOutput: String,
    val detail: String
)

/**
 * Honest OpenJDK runtime manager for ARM64 Android (`filesDir/ice_runtimes/`).
 *
 * Rules enforced:
 * - Never substitutes Android ART for OpenJDK (ART cannot run desktop LWJGL / Minecraft JARs).
 * - Never reports a Java version as installed unless real `bin/java` + `libjvm.so` are present.
 * - Inspects ELF headers (`aarch64` / `arm64-v8a`), parses OpenJDK `release` metadata, and verifies
 *   whether `bin/java -version` actually executes under Android SELinux / W^X policy.
 * - Respects OpenJDK GPLv2 + Classpath Exception and Google Play System Integrity rules by never
 *   fetching remote executable binaries at runtime; accepts user-supplied local archives via SAF
 *   or bundled APK `nativeLibraryDir` runtimes if packaged at build time.
 */
class JavaRuntimeManager(private val context: Context) {

    private val runtimesRoot: File
        get() = File(context.filesDir, "ice_runtimes").apply { mkdirs() }

    private val execCheckCache = mutableMapOf<String, Pair<Long, Pair<Boolean, String>>>()

    fun requiredJavaMajorForMinecraft(mcVersion: String): Int {
        val parts = mcVersion.split(".")
        val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
        if (major >= 25) return 21
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return 21
        val patch = parts.getOrNull(2)?.substringBefore("-")?.toIntOrNull() ?: 0
        return when {
            minor <= 16 -> 8
            minor in 17..19 -> 17
            minor == 20 && patch < 5 -> 17
            else -> 21
        }
    }

    fun inspectRuntimes(runLiveExecCheck: Boolean = true): List<JavaRuntimeInfo> {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val supportedMajors = listOf(
            8 to "OpenJDK 8 (MC 1.7.10 – 1.16.5)",
            17 to "OpenJDK 17 (MC 1.17 – 1.20.4)",
            21 to "OpenJDK 21 LTS (MC 1.20.5 – 1.21+)",
            25 to "OpenJDK 25 (Experimental)"
        )
        return supportedMajors.map { (major, label) ->
            val dir = File(runtimesRoot, "jre-$major-$abi")
            val check = verifyRuntimeDirectory(
                dir = dir,
                expectedMajor = major,
                expectedAbi = abi,
                runLiveExecCheck = runLiveExecCheck
            )
            val sourceNote = when {
                !check.installed -> "Not installed — import an $abi OpenJDK $major archive (.zip / .tar.gz)"
                check.integrityVerified -> "Verified OpenJDK ${check.detectedMajor ?: major} (${check.detectedAbi}) · Ready"
                else -> check.detail
            }
            JavaRuntimeInfo(
                majorVersion = major,
                label = label,
                abi = abi,
                directoryPath = dir.absolutePath,
                installed = check.installed,
                integrityVerified = check.integrityVerified,
                sourceNote = sourceNote,
                isCustomImported = check.installed,
                detectedMajorVersion = check.detectedMajor,
                detectedArch = check.detectedAbi,
                executableVerified = check.executableVerified,
                verificationDetail = check.detail
            )
        }
    }

    fun verifyRuntimeDirectory(
        dir: File,
        expectedMajor: Int,
        expectedAbi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
        runLiveExecCheck: Boolean = true
    ): RuntimeVerificationResult {
        if (!dir.exists() || !dir.isDirectory) {
            return RuntimeVerificationResult(
                installed = false,
                integrityVerified = false,
                executableVerified = false,
                detectedMajor = null,
                detectedAbi = "",
                javaBinary = null,
                libJvmFile = null,
                versionOutput = "",
                detail = "OpenJDK $expectedMajor ($expectedAbi) directory does not exist in ice_runtimes."
            )
        }

        val javaBin = resolveJavaBinaryInDir(dir)
        val libJvm = findLibJvm(dir)
        if (javaBin == null || libJvm == null) {
            val missing = buildList {
                if (javaBin == null) add("bin/java")
                if (libJvm == null) add("libjvm.so")
            }.joinToString(" and ")
            return RuntimeVerificationResult(
                installed = false,
                integrityVerified = false,
                executableVerified = false,
                detectedMajor = null,
                detectedAbi = "",
                javaBinary = javaBin,
                libJvmFile = libJvm,
                versionOutput = "",
                detail = "Runtime incomplete: missing $missing in ${dir.name}."
            )
        }

        val binElf = inspectElfBinary(javaBin)
        val jvmElf = inspectElfBinary(libJvm)
        val detectedAbi = when {
            jvmElf.isValidElf -> jvmElf.detectedAbi
            binElf.isValidElf -> binElf.detectedAbi
            else -> "unknown"
        }

        val releaseMeta = parseReleaseFile(dir)
        val releaseMajor = releaseMeta["JAVA_VERSION"]?.let { parseJavaMajorFromVersionString(it) }

        val abiCompatible = when {
            !jvmElf.isValidElf && !binElf.isValidElf -> false
            expectedAbi == "arm64-v8a" -> detectedAbi == "arm64-v8a"
            expectedAbi == "armeabi-v7a" -> detectedAbi == "armeabi-v7a"
            expectedAbi == "x86_64" -> detectedAbi == "x86_64"
            else -> detectedAbi == expectedAbi
        }

        if (!abiCompatible) {
            return RuntimeVerificationResult(
                installed = true,
                integrityVerified = false,
                executableVerified = false,
                detectedMajor = releaseMajor,
                detectedAbi = detectedAbi,
                javaBinary = javaBin,
                libJvmFile = libJvm,
                versionOutput = "",
                detail = "Architecture mismatch: archive is $detectedAbi, device requires $expectedAbi."
            )
        }

        if (releaseMajor != null && releaseMajor != expectedMajor) {
            return RuntimeVerificationResult(
                installed = true,
                integrityVerified = false,
                executableVerified = false,
                detectedMajor = releaseMajor,
                detectedAbi = detectedAbi,
                javaBinary = javaBin,
                libJvmFile = libJvm,
                versionOutput = "",
                detail = "Java version mismatch: archive is Java $releaseMajor, slot expects Java $expectedMajor."
            )
        }

        if (!javaBin.canExecute()) {
            javaBin.setExecutable(true, true)
        }

        var execOk = false
        var execOutput = ""
        var parsedExecMajor = releaseMajor
        if (runLiveExecCheck) {
            val cacheKey = "${javaBin.absolutePath}:${javaBin.lastModified()}"
            val cached = execCheckCache[cacheKey]
            val res = if (cached != null && System.currentTimeMillis() - cached.first < 15_000L) {
                cached.second
            } else {
                val live = runJavaVersionProbe(javaBin, libJvm.parentFile)
                execCheckCache[cacheKey] = System.currentTimeMillis() to live
                live
            }
            execOk = res.first
            execOutput = res.second
            if (execOk) {
                parseJavaMajorFromVersionString(execOutput)?.let { parsedExecMajor = it }
            }
        }

        val integrityVerified = abiCompatible &&
            javaBin.canExecute() &&
            (!runLiveExecCheck || execOk) &&
            (parsedExecMajor == null || parsedExecMajor == expectedMajor)

        val detail = when {
            !javaBin.canExecute() -> "bin/java is not marked executable on this filesystem."
            runLiveExecCheck && !execOk -> "Execution check failed: $execOutput"
            parsedExecMajor != null && parsedExecMajor != expectedMajor ->
                "Detected OpenJDK $parsedExecMajor instead of OpenJDK $expectedMajor."
            else -> if (execOutput.isNotBlank()) execOutput.lines().first() else "ELF ($detectedAbi) & release verified."
        }

        return RuntimeVerificationResult(
            installed = true,
            integrityVerified = integrityVerified,
            executableVerified = execOk,
            detectedMajor = parsedExecMajor,
            detectedAbi = detectedAbi,
            javaBinary = javaBin,
            libJvmFile = libJvm,
            versionOutput = execOutput,
            detail = detail
        )
    }

    private fun runJavaVersionProbe(javaBin: File, jvmLibDir: File?): Pair<Boolean, String> {
        return try {
            val pb = ProcessBuilder(javaBin.absolutePath, "-version")
                .redirectErrorStream(true)
            val libDir = javaBin.parentFile?.parentFile?.let { File(it, "lib") }
            val ldPaths = listOfNotNull(
                jvmLibDir?.absolutePath,
                libDir?.absolutePath,
                libDir?.let { File(it, "jli").absolutePath },
                context.applicationInfo?.nativeLibraryDir
            ).filter { File(it).exists() }
            if (ldPaths.isNotEmpty()) {
                val existing = pb.environment()["LD_LIBRARY_PATH"].orEmpty()
                val joined = (ldPaths + listOfNotNull(existing.ifBlank { null })).joinToString(":")
                pb.environment()["LD_LIBRARY_PATH"] = joined
            }
            val process = pb.start()
            val finished = process.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false to "Timed out executing bin/java -version."
            }
            val out = process.inputStream.bufferedReader().readText().trim()
            val exit = process.exitValue()
            if (exit == 0) {
                true to (out.ifBlank { "java exit 0" })
            } else {
                false to "Exit code $exit: ${out.ifBlank { "No output (check W^X / linker dependencies)" }}"
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: e.javaClass.simpleName
            val hint = if ("permission denied" in msg.lowercase() || "error=13" in msg.lowercase()) {
                "Android W^X / SELinux denied executing binaries from app data dir ($msg)."
            } else {
                msg
            }
            false to hint
        }
    }

    fun inspectElfBinary(file: File): ElfBinaryInspection {
        if (!file.exists() || file.length() < 20L) {
            return ElfBinaryInspection(false, false, "not-elf", "")
        }
        return try {
            val header = ByteArray(20)
            file.inputStream().use { input ->
                if (readFully(input, header) < 20) {
                    return ElfBinaryInspection(false, false, "truncated", "")
                }
            }
            val validMagic = header[0] == 0x7F.toByte() &&
                header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            if (!validMagic) {
                return ElfBinaryInspection(false, false, "not-elf", "")
            }
            val eiClass = header[4].toInt() and 0xFF
            val eiData = header[5].toInt() and 0xFF // 1 = little endian, 2 = big endian
            val machine = if (eiData == 2) {
                ((header[18].toInt() and 0xFF) shl 8) or (header[19].toInt() and 0xFF)
            } else {
                (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
            }
            val abi = when (machine) {
                0xB7 -> "arm64-v8a"     // EM_AARCH64
                0x28 -> "armeabi-v7a"   // EM_ARM
                0x3E -> "x86_64"        // EM_X86_64
                0x03 -> "x86"           // EM_386
                else -> "elf-0x${machine.toString(16)}"
            }
            ElfBinaryInspection(
                isValidElf = true,
                is64Bit = eiClass == 2,
                detectedAbi = abi,
                rawMachineHex = "0x${machine.toString(16)}"
            )
        } catch (_: Exception) {
            ElfBinaryInspection(false, false, "error", "")
        }
    }

    fun parseReleaseFile(dir: File): Map<String, String> {
        val releaseFile = listOf(
            File(dir, "release"),
            dir.walkTopDown().maxDepth(3).firstOrNull { it.isFile && it.name == "release" }
        ).firstOrNull { it != null && it.exists() } ?: return emptyMap()

        return runCatching {
            releaseFile.readLines().mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null
                else {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim().trim('"')
                    key to value
                }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun parseJavaMajorFromVersionString(raw: String): Int? {
        val legacyMatch = Regex("""1\.(\d+)""").find(raw)
        if (legacyMatch != null) {
            val minor = legacyMatch.groupValues[1].toIntOrNull()
            if (minor != null && minor in 6..8) return minor
        }
        val modernMatch = Regex("""(?:version\s+"?|JAVA_VERSION="?|^)(\d{1,2})(?:[._+\-"\s]|$)""").find(raw.trim())
        return modernMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun importRuntimeZip(majorVersion: Int, uri: Uri): Result<JavaRuntimeInfo> =
        importRuntimeArchive(majorVersion, uri)

    fun importRuntimeArchive(majorVersion: Int, uri: Uri): Result<JavaRuntimeInfo> {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val stagingDir = File(runtimesRoot, ".staging-jre-$majorVersion-${System.currentTimeMillis()}")
        val targetDir = File(runtimesRoot, "jre-$majorVersion-$abi")
        return try {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                val buffered = BufferedInputStream(rawStream, 64 * 1024)
                buffered.mark(4)
                val b0 = buffered.read()
                val b1 = buffered.read()
                buffered.reset()

                when {
                    b0 == 0x50 && b1 == 0x4B -> extractZip(buffered, stagingDir)
                    b0 == 0x1F && b1 == 0x8B -> GZIPInputStream(buffered).use { gz -> extractTar(gz, stagingDir) }
                    else -> extractTar(buffered, stagingDir)
                }
            } ?: return Result.failure(IllegalStateException("Could not open selected archive."))

            unwrapNestedRuntimeRoot(stagingDir)
            markBinariesExecutable(stagingDir)

            val check = verifyRuntimeDirectory(stagingDir, expectedMajor = majorVersion, expectedAbi = abi, runLiveExecCheck = true)
            if (!check.installed) {
                stagingDir.deleteRecursively()
                return Result.failure(IllegalStateException(check.detail))
            }
            if (check.detectedAbi.isNotBlank() && check.detectedAbi != abi && check.detectedAbi != "unknown") {
                stagingDir.deleteRecursively()
                return Result.failure(IllegalStateException(check.detail))
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
                markBinariesExecutable(targetDir)
            }

            val inspected = inspectRuntimes(runLiveExecCheck = true).first { it.majorVersion == majorVersion }
            Result.success(inspected)
        } catch (e: Exception) {
            stagingDir.deleteRecursively()
            Result.failure(e)
        }
    }

    private fun extractZip(input: InputStream, targetDir: File) {
        val canonicalRoot = targetDir.canonicalPath
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(targetDir, entry.name).canonicalFile
                require(outFile.path.startsWith(canonicalRoot + File.separator) || outFile.path == canonicalRoot) {
                    "Blocked unsafe ZIP path traversal: ${entry.name}"
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out -> zis.copyTo(out) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun extractTar(input: InputStream, targetDir: File) {
        val canonicalRoot = targetDir.canonicalPath
        val header = ByteArray(512)
        val buffer = ByteArray(16 * 1024)
        var longNameOverride: String? = null

        while (true) {
            val readHeader = readFully(input, header)
            if (readHeader < 512 || header.all { it == 0.toByte() }) break

            val rawName = header.copyOfRange(0, 100)
                .takeWhile { it != 0.toByte() }
                .toByteArray()
                .toString(Charsets.UTF_8)
            val prefix = header.copyOfRange(345, 500)
                .takeWhile { it != 0.toByte() }
                .toByteArray()
                .toString(Charsets.UTF_8)
            val fullName = longNameOverride ?: if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
            longNameOverride = null

            val sizeOctal = header.copyOfRange(124, 136)
                .takeWhile { it != 0.toByte() && it != ' '.code.toByte() }
                .toByteArray()
                .toString(Charsets.US_ASCII)
                .trim()
            val fileSize = sizeOctal.toLongOrNull(8) ?: 0L
            val typeFlag = header[156].toInt().toChar()

            if (typeFlag == 'L') {
                val nameBytes = ByteArray(fileSize.toInt().coerceIn(0, 8192))
                readFully(input, nameBytes)
                skipPadding(input, fileSize)
                longNameOverride = nameBytes.takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8)
                continue
            }

            if (typeFlag == 'g' || typeFlag == 'x') {
                skipBytesFully(input, fileSize)
                skipPadding(input, fileSize)
                continue
            }

            val cleanName = fullName.removePrefix("./").trimStart('/')
            if (cleanName.isNotEmpty() && typeFlag != '2') {
                val outFile = File(targetDir, cleanName).canonicalFile
                require(outFile.path.startsWith(canonicalRoot + File.separator) || outFile.path == canonicalRoot) {
                    "Blocked unsafe TAR path traversal: $cleanName"
                }
                if (typeFlag == '5' || cleanName.endsWith("/")) {
                    outFile.mkdirs()
                    skipBytesFully(input, fileSize)
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out ->
                        var remaining = fileSize
                        while (remaining > 0L) {
                            val chunk = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (chunk <= 0) break
                            out.write(buffer, 0, chunk)
                            remaining -= chunk
                        }
                    }
                }
            } else {
                skipBytesFully(input, fileSize)
            }
            skipPadding(input, fileSize)
        }
    }

    private fun readFully(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val n = input.read(dest, total, dest.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipBytesFully(input: InputStream, bytes: Long) {
        var rem = bytes
        val buf = ByteArray(4096)
        while (rem > 0) {
            val read = input.read(buf, 0, minOf(buf.size.toLong(), rem).toInt())
            if (read <= 0) break
            rem -= read
        }
    }

    private fun skipPadding(input: InputStream, fileSize: Long) {
        val rem = (512L - (fileSize % 512L)) % 512L
        if (rem > 0L) skipBytesFully(input, rem)
    }

    private fun unwrapNestedRuntimeRoot(targetDir: File) {
        if (File(targetDir, "bin/java").exists()) return
        val candidateJava = targetDir.walkTopDown()
            .maxDepth(4)
            .firstOrNull { it.isFile && it.name == "java" && it.parentFile?.name == "bin" }
            ?: return
        val actualRoot = candidateJava.parentFile?.parentFile ?: return
        if (actualRoot.canonicalPath == targetDir.canonicalPath) return

        val children = actualRoot.listFiles().orEmpty()
        children.forEach { child ->
            val dest = File(targetDir, child.name)
            if (!dest.exists()) {
                if (!child.renameTo(dest)) {
                    child.copyRecursively(dest, overwrite = true)
                    child.deleteRecursively()
                }
            }
        }
    }

    private fun markBinariesExecutable(targetDir: File) {
        targetDir.walkTopDown().forEach { file ->
            if (file.isFile) {
                val parentName = file.parentFile?.name
                if (parentName == "bin" || file.name.endsWith(".so") || file.name == "jspawnhelper") {
                    file.setExecutable(true, true)
                }
            }
        }
    }

    fun removeRuntime(majorVersion: Int): Boolean {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val targetDir = File(runtimesRoot, "jre-$majorVersion-$abi")
        execCheckCache.clear()
        return if (targetDir.exists()) targetDir.deleteRecursively() else false
    }

    fun resolveJavaBinary(majorVersion: Int): File? {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val dir = File(runtimesRoot, "jre-$majorVersion-$abi")
        return resolveJavaBinaryInDir(dir)
    }

    fun findLibJvm(dir: File): File? {
        if (!dir.exists()) return null
        val common = listOf(
            File(dir, "lib/server/libjvm.so"),
            File(dir, "lib/aarch64/server/libjvm.so"),
            File(dir, "lib/arm/server/libjvm.so"),
            File(dir, "jre/lib/aarch64/server/libjvm.so")
        ).firstOrNull { it.exists() && it.isFile }
        if (common != null) return common
        return dir.walkTopDown().maxDepth(6).firstOrNull { it.isFile && it.name == "libjvm.so" }
    }

    private fun resolveJavaBinaryInDir(dir: File): File? {
        if (!dir.exists()) return null
        val direct = File(dir, "bin/java")
        if (direct.exists() && direct.isFile) {
            if (!direct.canExecute()) direct.setExecutable(true, true)
            return direct
        }
        val nested = dir.walkTopDown()
            .maxDepth(4)
            .firstOrNull { it.isFile && it.name == "java" && it.parentFile?.name == "bin" }
        if (nested != null && !nested.canExecute()) nested.setExecutable(true, true)
        return nested
    }
}
