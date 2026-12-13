package com.example.features.servers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class ServerStatusResult(
    val online: Boolean,
    val latencyMs: Long,
    val motd: String,
    val versionName: String,
    val onlinePlayers: Int,
    val maxPlayers: Int,
    val errorMessage: String? = null
)

/**
 * Real Minecraft Java Edition Server List Ping (SLP) TCP status pinger.
 * Never fabricates ping or player counts.
 */
class ServerPinger {

    suspend fun ping(host: String, port: Int = 25565, timeoutMs: Int = 4500): ServerStatusResult =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
            if (cleanHost.isBlank()) {
                return@withContext ServerStatusResult(false, -1, "", "", 0, 0, "Empty server address")
            }
            try {
                val startNs = System.nanoTime()
                Socket().use { socket ->
                    socket.soTimeout = timeoutMs
                    socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                    val connectLatency = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

                    val out = DataOutputStream(socket.getOutputStream())
                    val input = DataInputStream(socket.getInputStream())

                    // Handshake packet (ID 0x00)
                    val handshakeBytes = ByteArrayOutputStream().apply {
                        val hsOut = DataOutputStream(this)
                        writeVarInt(hsOut, 0x00)
                        writeVarInt(hsOut, 767) // MC 1.21 protocol hint
                        val hostBytes = cleanHost.toByteArray(Charsets.UTF_8)
                        writeVarInt(hsOut, hostBytes.size)
                        hsOut.write(hostBytes)
                        hsOut.writeShort(port)
                        writeVarInt(hsOut, 1) // Next state: Status
                    }.toByteArray()

                    writeVarInt(out, handshakeBytes.size)
                    out.write(handshakeBytes)

                    // Status request packet (ID 0x00)
                    writeVarInt(out, 1)
                    writeVarInt(out, 0x00)
                    out.flush()

                    // Read response packet
                    readVarInt(input) // packet length
                    val packetId = readVarInt(input)
                    if (packetId != 0x00) {
                        error("Unexpected SLP packet ID $packetId")
                    }
                    val jsonLen = readVarInt(input)
                    val jsonBytes = ByteArray(jsonLen)
                    input.readFully(jsonBytes)

                    val json = JSONObject(String(jsonBytes, Charsets.UTF_8))
                    val playersObj = json.optJSONObject("players")
                    val online = playersObj?.optInt("online", 0) ?: 0
                    val max = playersObj?.optInt("max", 0) ?: 0
                    val version = json.optJSONObject("version")?.optString("name", "Unknown") ?: "Unknown"
                    val motd = extractMotd(json.opt("description"))

                    ServerStatusResult(
                        online = true,
                        latencyMs = connectLatency,
                        motd = motd,
                        versionName = version,
                        onlinePlayers = online,
                        maxPlayers = max
                    )
                }
            } catch (e: Exception) {
                ServerStatusResult(
                    online = false,
                    latencyMs = -1L,
                    motd = "",
                    versionName = "",
                    onlinePlayers = 0,
                    maxPlayers = 0,
                    errorMessage = e.localizedMessage ?: "Unreachable"
                )
            }
        }

    private fun extractMotd(desc: Any?): String = when (desc) {
        is String -> desc.replace(Regex("§."), "").trim()
        is JSONObject -> {
            val base = desc.optString("text", "")
            val extra = desc.optJSONArray("extra")
            val sb = StringBuilder(base)
            if (extra != null) {
                for (i in 0 until extra.length()) {
                    val item = extra.opt(i)
                    if (item is JSONObject) sb.append(item.optString("text", ""))
                    else if (item is String) sb.append(item)
                }
            }
            sb.toString().replace(Regex("§."), "").trim()
        }
        else -> "Minecraft Server"
    }

    private fun writeVarInt(out: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if ((v and 0xFFFFFF80.toInt()) == 0) {
                out.writeByte(v)
                return
            }
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(input: DataInputStream): Int {
        var numRead = 0
        var result = 0
        var read: Int
        do {
            read = input.readByte().toInt()
            val value = read and 0x7F
            result = result or (value shl (7 * numRead))
            numRead++
            if (numRead > 5) error("VarInt too big")
        } while ((read and 0x80) != 0)
        return result
    }
}
