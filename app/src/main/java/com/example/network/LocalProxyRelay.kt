package com.example.network

import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * In-process loopback HTTP/CONNECT proxy relay on 127.0.0.1.
 * Bridges Android WebView's ProxyController to authenticated SOCKS5 or HTTP upstream proxies,
 * tracks live download/upload speeds, and fails closed when no active proxy is connected.
 */
class LocalProxyRelay {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptExecutor: ExecutorService? = null
    private var relayExecutor: ExecutorService? = null
    private var tickerJob: Job? = null

    @Volatile
    private var activeProxy: ProxyProfile? = null

    @Volatile
    private var timeoutMs: Int = 15_000

    @Volatile
    private var remoteDnsEnabled: Boolean = true

    @Volatile
    private var running: Boolean = false

    @Volatile
    var lastUpstreamError: String? = null
        private set

    var port: Int = 0
        private set

    private val totalRxBytes = AtomicLong(0L)
    private val totalTxBytes = AtomicLong(0L)

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    @Synchronized
    fun start(): Int {
        if (running && serverSocket != null && !serverSocket!!.isClosed) {
            return port
        }
        val loopback = InetAddress.getByName("127.0.0.1")
        val server = ServerSocket(0, 64, loopback)
        serverSocket = server
        port = server.localPort
        running = true

        acceptExecutor = Executors.newSingleThreadExecutor()
        relayExecutor = Executors.newCachedThreadPool()

        acceptExecutor?.execute {
            while (running && !server.isClosed) {
                try {
                    val client = server.accept()
                    relayExecutor?.execute { handleClient(client) }
                } catch (_: Exception) {
                    if (!running) break
                }
            }
        }

        startSpeedTicker()
        return port
    }

    fun setUpstreamProxy(proxy: ProxyProfile?, timeoutSec: Int, remoteDns: Boolean) {
        activeProxy = proxy
        lastUpstreamError = null
        timeoutMs = (timeoutSec * 1000).coerceIn(5_000, 60_000)
        remoteDnsEnabled = remoteDns
    }

    fun resetCounters() {
        lastUpstreamError = null
        totalRxBytes.set(0L)
        totalTxBytes.set(0L)
        _trafficStats.value = TrafficStats()
    }

    fun recordExternalBytes(txBytes: Long, rxBytes: Long) {
        if (txBytes > 0L) totalTxBytes.addAndGet(txBytes)
        if (rxBytes > 0L) totalRxBytes.addAndGet(rxBytes)
    }

    @Synchronized
    fun stop() {
        running = false
        activeProxy = null
        tickerJob?.cancel()
        tickerJob = null
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        port = 0
        acceptExecutor?.shutdownNow()
        acceptExecutor = null
        relayExecutor?.shutdownNow()
        relayExecutor = null
        resetCounters()
    }

    private fun startSpeedTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var prevRx = totalRxBytes.get()
            var prevTx = totalTxBytes.get()
            while (isActive && running) {
                delay(1000L)
                val curRx = totalRxBytes.get()
                val curTx = totalTxBytes.get()
                _trafficStats.value = TrafficStats(
                    downloadBytes = curRx,
                    uploadBytes = curTx,
                    downloadBytesPerSec = (curRx - prevRx).coerceAtLeast(0L),
                    uploadBytesPerSec = (curTx - prevTx).coerceAtLeast(0L)
                )
                prevRx = curRx
                prevTx = curTx
            }
        }
    }

    private fun handleClient(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = timeoutMs
            client.tcpNoDelay = true
            val clientIn = client.getInputStream()
            val clientOut = client.getOutputStream()

            val headerBlock = ProxyTunnelEngine.readHttpHeaderBlock(clientIn)
            if (headerBlock.isBlank()) {
                client.close()
                return
            }

            val lines = headerBlock.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty()
            val parts = requestLine.split(" ")
            if (parts.size < 3) {
                sendBadGateway(clientOut, "Malformed proxy request")
                return
            }

            val method = parts[0].uppercase()
            val target = parts[1]
            val version = parts[2]

            val proxy = activeProxy
            if (proxy == null) {
                // Fail closed: never allow direct bypass when local relay has no upstream proxy
                sendBadGateway(clientOut, "ZeXaN proxy disconnected (fail-closed)")
                return
            }

            if (method == "CONNECT") {
                val (host, targetPort) = parseHostPort(target, 443)
                upstream = ProxyTunnelEngine.openTunnel(
                    proxy = proxy,
                    targetHost = host,
                    targetPort = targetPort,
                    timeoutMs = timeoutMs,
                    remoteDnsEnabled = remoteDnsEnabled
                )
                upstream.soTimeout = 0
                client.soTimeout = 0
                clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                clientOut.flush()
                relayBidirectional(client, upstream)
            } else {
                val uri = URI(target)
                val host = uri.host ?: extractHostHeader(lines)
                if (host.isNullOrBlank()) {
                    sendBadGateway(clientOut, "Missing host in HTTP request")
                    return
                }
                val targetPort = if (uri.port != -1) uri.port else 80

                when (proxy.protocol) {
                    ProxyProtocol.SOCKS5 -> {
                        upstream = ProxyTunnelEngine.openTunnel(
                            proxy = proxy,
                            targetHost = host,
                            targetPort = targetPort,
                            timeoutMs = timeoutMs,
                            remoteDnsEnabled = remoteDnsEnabled
                        )
                        upstream.soTimeout = 0
                        client.soTimeout = 0
                        val pathAndQuery = buildString {
                            append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
                            if (!uri.rawQuery.isNullOrEmpty()) append("?").append(uri.rawQuery)
                        }
                        val rewritten = rebuildHttpRequest(
                            method = method,
                            targetPath = pathAndQuery,
                            version = version,
                            headers = lines.drop(1),
                            extraHeader = null
                        )
                        val upOut = upstream.getOutputStream()
                        upOut.write(rewritten)
                        upOut.flush()
                        totalTxBytes.addAndGet(rewritten.size.toLong())
                        relayBidirectional(client, upstream)
                    }
                    ProxyProtocol.HTTP -> {
                        upstream = Socket()
                        upstream.tcpNoDelay = true
                        upstream.connect(InetSocketAddress(proxy.host, proxy.port), timeoutMs)
                        upstream.soTimeout = 0
                        client.soTimeout = 0
                        val authHeader = if (proxy.hasAuth) {
                            "Proxy-Authorization: ${okhttp3.Credentials.basic(proxy.username, proxy.password, StandardCharsets.UTF_8)}"
                        } else null
                        val forwarded = rebuildHttpRequest(
                            method = method,
                            targetPath = target,
                            version = version,
                            headers = lines.drop(1),
                            extraHeader = authHeader
                        )
                        val upOut = upstream.getOutputStream()
                        upOut.write(forwarded)
                        upOut.flush()
                        totalTxBytes.addAndGet(forwarded.size.toLong())
                        relayBidirectional(client, upstream)
                    }
                }
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "Upstream proxy relay error"
            lastUpstreamError = detail
            try {
                client.getOutputStream().let { sendBadGateway(it, detail) }
            } catch (_: Exception) {}
        } finally {
            try { client.close() } catch (_: Exception) {}
            try { upstream?.close() } catch (_: Exception) {}
        }
    }

    private fun relayBidirectional(client: Socket, upstream: Socket) {
        val t1 = relayExecutor?.submit {
            pump(client.getInputStream(), upstream.getOutputStream(), totalTxBytes)
            try { upstream.shutdownOutput() } catch (_: Exception) {}
        }
        pump(upstream.getInputStream(), client.getOutputStream(), totalRxBytes)
        try { client.shutdownOutput() } catch (_: Exception) {}
        try { t1?.get() } catch (_: Exception) {}
    }

    private fun pump(input: InputStream, output: OutputStream, counter: AtomicLong) {
        val buffer = ByteArray(16384)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                output.flush()
                counter.addAndGet(read.toLong())
            }
        } catch (_: Exception) {}
    }

    private fun rebuildHttpRequest(
        method: String,
        targetPath: String,
        version: String,
        headers: List<String>,
        extraHeader: String?
    ): ByteArray {
        val sb = StringBuilder()
        sb.append(method).append(" ").append(targetPath).append(" ").append(version).append("\r\n")
        for (line in headers) {
            if (line.isBlank()) continue
            if (line.startsWith("Proxy-Connection:", ignoreCase = true)) continue
            if (line.startsWith("Proxy-Authorization:", ignoreCase = true)) continue
            sb.append(line).append("\r\n")
        }
        if (extraHeader != null) {
            sb.append(extraHeader).append("\r\n")
        }
        sb.append("Connection: close\r\n\r\n")
        return sb.toString().toByteArray(StandardCharsets.ISO_8859_1)
    }

    private fun extractHostHeader(lines: List<String>): String? {
        val hostLine = lines.firstOrNull { it.startsWith("Host:", ignoreCase = true) } ?: return null
        return hostLine.substringAfter(":").trim().substringBefore(":")
    }

    private fun parseHostPort(authority: String, defaultPort: Int): Pair<String, Int> {
        val trimmed = authority.trim()
        return if (trimmed.startsWith("[")) {
            val endBracket = trimmed.indexOf(']')
            val host = trimmed.substring(1, endBracket)
            val port = trimmed.substring(endBracket + 1).removePrefix(":").toIntOrNull() ?: defaultPort
            host to port
        } else {
            val idx = trimmed.lastIndexOf(':')
            if (idx > 0) {
                trimmed.substring(0, idx) to (trimmed.substring(idx + 1).toIntOrNull() ?: defaultPort)
            } else {
                trimmed to defaultPort
            }
        }
    }

    private fun sendBadGateway(out: OutputStream, message: String) {
        val body = message.toByteArray(StandardCharsets.UTF_8)
        val header = ("HTTP/1.1 502 Bad Gateway\r\n" +
            "Content-Type: text/plain\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n").toByteArray(StandardCharsets.US_ASCII)
        out.write(header)
        out.write(body)
        out.flush()
    }
}
