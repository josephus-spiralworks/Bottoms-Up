package com.mainsystem.bottomsup.spectator

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * A tiny read-only web server so other people can follow the game on their own phone.
 * They scan a QR code that opens http://<host ip>:<port>/ in their browser; no app install and
 * no internet needed, only the same Wi-Fi network or the host's hotspot.
 *
 * Only the host's phone can change the game: spectators just poll /state.
 */
class SpectatorServer(context: Context) {
    private val page: ByteArray = context.assets.open("spectator.html").use { it.readBytes() }
    private val pool = Executors.newCachedThreadPool()

    @Volatile var stateJson: String = "{}"
    @Volatile private var server: ServerSocket? = null

    val isRunning get() = server?.isClosed == false
    var port: Int = 0
        private set

    /** Starts listening (no-op if already running). Returns the URL to share, or null if no network. */
    fun start(): String? {
        if (!isRunning) {
            val socket = (PORTS).firstNotNullOfOrNull { p -> runCatching { ServerSocket(p) }.getOrNull() } ?: return null
            server = socket
            port = socket.localPort
            pool.execute { acceptLoop(socket) }
        }
        return localIp()?.let { "http://$it:$port/" }
    }

    fun stop() {
        runCatching { server?.close() }
        server = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = try { socket.accept() } catch (e: Exception) { break }
            pool.execute { handle(client) }
        }
    }

    private fun handle(client: Socket): Unit = client.use {
        try {
            it.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(it.getInputStream()))
            val requestLine = reader.readLine() ?: return@use
            // Drain headers.
            while (true) { val line = reader.readLine(); if (line.isNullOrEmpty()) break }
            val path = requestLine.split(" ").getOrNull(1)?.substringBefore('?') ?: "/"
            when (path) {
                "/", "/index.html" -> respond(it, 200, "text/html; charset=utf-8", page)
                "/state" -> respond(it, 200, "application/json; charset=utf-8", stateJson.toByteArray())
                else -> respond(it, 404, "text/plain", "Not found".toByteArray())
            }
        } catch (e: Exception) {
            Log.d(TAG, "Spectator request failed", e)
        }
    }

    private fun respond(socket: Socket, code: Int, type: String, body: ByteArray) {
        val status = if (code == 200) "OK" else "Not Found"
        val header = "HTTP/1.1 $code $status\r\n" +
            "Content-Type: $type\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(header.toByteArray())
            write(body)
            flush()
        }
    }

    companion object {
        private const val TAG = "SpectatorServer"
        private val PORTS = listOf(8080, 8181, 8888, 9090, 0)

        /** Best-guess LAN address: prefers Wi-Fi / hotspot interfaces over mobile data. */
        fun localIp(): String? {
            val candidates = runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it } }
                .filter { (_, addr) -> addr.isSiteLocalAddress }
            fun score(name: String) = when {
                name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 0
                name.startsWith("eth") -> 1
                else -> 2
            }
            return candidates.minByOrNull { score(it.first) }?.second?.hostAddress
        }
    }
}
