package com.example.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class ProxyAuthException(message: String) : IOException(message)
class ProxyConnectionException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class ProxiedOkHttpClient(
    val client: OkHttpClient,
    private val relay: LocalProxyRelay? = null
) : Closeable {
    fun latestRelayError(): String? = relay?.lastUpstreamError

    override fun close() {
        try {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        } catch (_: Exception) {}
        relay?.stop()
    }
}

/**
 * Genuine SOCKS5 (RFC 1928 / RFC 1929) and HTTP CONNECT proxy tunnel engine.
 * Never logs credentials and strictly enforces TLS validation on HTTPS requests.
 */
object ProxyTunnelEngine {

    fun openTunnel(
        proxy: ProxyProfile,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int,
        remoteDnsEnabled: Boolean = true
    ): Socket {
        return when (proxy.protocol) {
            ProxyProtocol.SOCKS5 -> openSocks5Tunnel(proxy, targetHost, targetPort, timeoutMs, remoteDnsEnabled)
            ProxyProtocol.HTTP -> openHttpConnectTunnel(proxy, targetHost, targetPort, timeoutMs)
        }
    }

    private fun openSocks5Tunnel(
        proxy: ProxyProfile,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int,
        remoteDnsEnabled: Boolean
    ): Socket {
        val socket = Socket()
        try {
            socket.soTimeout = timeoutMs
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(proxy.host.trim(), proxy.port), timeoutMs)

            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = socket.getOutputStream()

            // 1. Greeting: Version 5 + auth methods
            val hasCreds = proxy.username.isNotEmpty() || proxy.password.isNotEmpty()
            val greeting = if (hasCreds) {
                byteArrayOf(0x05, 0x02, 0x00, 0x02) // No-Auth + Username/Password
            } else {
                byteArrayOf(0x05, 0x01, 0x00) // No-Auth only
            }
            output.write(greeting)
            output.flush()

            val ver = input.readUnsignedByte()
            if (ver != 0x05) {
                throw ProxyConnectionException("Invalid SOCKS5 version byte from proxy: $ver")
            }
            val chosenMethod = input.readUnsignedByte()
            when (chosenMethod) {
                0x00 -> { /* No auth required */ }
                0x02 -> {
                    if (!hasCreds) {
                        throw ProxyAuthException("SOCKS5 proxy requires username and password.")
                    }
                    performSocks5UserPassAuth(input, output, proxy.username, proxy.password)
                }
                0xFF -> throw ProxyAuthException("SOCKS5 proxy rejected authentication methods.")
                else -> throw ProxyConnectionException("Unsupported SOCKS5 auth method: $chosenMethod")
            }

            // 2. CONNECT command
            val req = ByteArrayOutputStream()
            req.write(0x05) // VER
            req.write(0x01) // CMD = CONNECT
            req.write(0x00) // RSV

            val ipLiteral = parseIpLiteralOrNull(targetHost)
            if (ipLiteral != null) {
                when (ipLiteral) {
                    is Inet4Address -> {
                        req.write(0x01)
                        req.write(ipLiteral.address)
                    }
                    is Inet6Address -> {
                        req.write(0x04)
                        req.write(ipLiteral.address)
                    }
                    else -> writeDomainTarget(req, targetHost)
                }
            } else if (remoteDnsEnabled) {
                // ATYP 0x03: let SOCKS5 proxy resolve DNS remotely
                writeDomainTarget(req, targetHost)
            } else {
                val resolved = InetAddress.getByName(targetHost)
                when (resolved) {
                    is Inet4Address -> {
                        req.write(0x01)
                        req.write(resolved.address)
                    }
                    is Inet6Address -> {
                        req.write(0x04)
                        req.write(resolved.address)
                    }
                    else -> writeDomainTarget(req, targetHost)
                }
            }

            req.write((targetPort shr 8) and 0xFF)
            req.write(targetPort and 0xFF)
            output.write(req.toByteArray())
            output.flush()

            // 3. Read CONNECT reply
            val replyVer = input.readUnsignedByte()
            if (replyVer != 0x05) {
                throw ProxyConnectionException("Unexpected SOCKS5 reply version: $replyVer")
            }
            val rep = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            when (atyp) {
                0x01 -> {
                    val addr = ByteArray(4)
                    input.readFully(addr)
                }
                0x03 -> {
                    val len = input.readUnsignedByte()
                    val domain = ByteArray(len)
                    input.readFully(domain)
                }
                0x04 -> {
                    val addr = ByteArray(16)
                    input.readFully(addr)
                }
                else -> throw ProxyConnectionException("Unknown SOCKS5 address type in reply: $atyp")
            }
            // Read bound port (2 bytes)
            input.readUnsignedShort()

            if (rep != 0x00) {
                throw ProxyConnectionException(mapSocks5ReplyCode(rep))
            }

            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) {}
            if (e is IOException) throw e
            throw ProxyConnectionException(e.message ?: "SOCKS5 handshake failed", e)
        }
    }

    private fun performSocks5UserPassAuth(
        input: DataInputStream,
        output: OutputStream,
        username: String,
        password: String
    ) {
        val userBytes = username.toByteArray(StandardCharsets.UTF_8)
        val passBytes = password.toByteArray(StandardCharsets.UTF_8)
        if (userBytes.size > 255 || passBytes.size > 255) {
            throw ProxyAuthException("Username or password exceeds 255 bytes.")
        }
        val authBuf = ByteArrayOutputStream(3 + userBytes.size + passBytes.size)
        authBuf.write(0x01) // Subnegotiation version 1
        authBuf.write(userBytes.size)
        authBuf.write(userBytes)
        authBuf.write(passBytes.size)
        authBuf.write(passBytes)
        output.write(authBuf.toByteArray())
        output.flush()

        val authVer = input.readUnsignedByte()
        val status = input.readUnsignedByte()
        if (authVer != 0x01 || status != 0x00) {
            throw ProxyAuthException("SOCKS5 authentication failed (rejected username/password).")
        }
    }

    private fun writeDomainTarget(out: ByteArrayOutputStream, host: String) {
        val hostBytes = host.toByteArray(StandardCharsets.UTF_8)
        if (hostBytes.size > 255) {
            throw ProxyConnectionException("Destination hostname too long for SOCKS5.")
        }
        out.write(0x03)
        out.write(hostBytes.size)
        out.write(hostBytes)
    }

    private fun openHttpConnectTunnel(
        proxy: ProxyProfile,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int
    ): Socket {
        val socket = Socket()
        try {
            socket.soTimeout = timeoutMs
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(proxy.host.trim(), proxy.port), timeoutMs)

            val output = socket.getOutputStream()
            val input = socket.getInputStream()

            val hostHeader = if (targetHost.contains(":")) "[$targetHost]:$targetPort" else "$targetHost:$targetPort"
            val sb = StringBuilder()
            sb.append("CONNECT ").append(hostHeader).append(" HTTP/1.1\r\n")
            sb.append("Host: ").append(hostHeader).append("\r\n")
            sb.append("Proxy-Connection: Keep-Alive\r\n")
            if (proxy.hasAuth) {
                val authValue = Credentials.basic(proxy.username, proxy.password, StandardCharsets.UTF_8)
                sb.append("Proxy-Authorization: ").append(authValue).append("\r\n")
            }
            sb.append("\r\n")
            output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            val headerText = readHttpHeaderBlock(input)
            val statusLine = headerText.lineSequence().firstOrNull().orEmpty().trim()
            val parts = statusLine.split(Regex("\\s+"))
            val statusCode = parts.getOrNull(1)?.toIntOrNull()
                ?: throw ProxyConnectionException("Invalid HTTP proxy response: $statusLine")

            when (statusCode) {
                200 -> return socket
                407 -> throw ProxyAuthException("HTTP proxy authentication failed (407 Proxy Auth Required).")
                else -> throw ProxyConnectionException("HTTP proxy CONNECT failed: $statusLine")
            }
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) {}
            if (e is IOException) throw e
            throw ProxyConnectionException(e.message ?: "HTTP CONNECT failed", e)
        }
    }

    fun readHttpHeaderBlock(input: InputStream): String {
        val buf = ByteArrayOutputStream()
        var state = 0
        while (buf.size() < 32768) {
            val b = input.read()
            if (b == -1) break
            buf.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else if (b == '\n'.code) 3 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else if (b == '\n'.code) 4 else 0
                3 -> if (b == '\n'.code) 4 else if (b == '\r'.code) 1 else 0
                else -> 4
            }
            if (state == 4) break
        }
        return String(buf.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    private fun mapSocks5ReplyCode(rep: Int): String = when (rep) {
        0x01 -> "SOCKS5 error: General SOCKS server failure."
        0x02 -> "SOCKS5 error: Connection not allowed by ruleset."
        0x03 -> "SOCKS5 error: Network unreachable."
        0x04 -> "SOCKS5 error: Destination host unreachable."
        0x05 -> "SOCKS5 error: Connection refused by destination."
        0x06 -> "SOCKS5 error: TTL expired."
        0x07 -> "SOCKS5 error: Command not supported."
        0x08 -> "SOCKS5 error: Address type not supported."
        else -> "SOCKS5 error code: 0x${rep.toString(16)}"
    }

    private fun parseIpLiteralOrNull(host: String): InetAddress? {
        val clean = host.trim().removeSurrounding("[", "]")
        val ipv4Regex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        val looksLikeIp = ipv4Regex.matches(clean) || clean.contains(':')
        if (!looksLikeIp) return null
        return try {
            InetAddress.getByName(clean)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Builds an OkHttpClient routed strictly through the given proxy with real OS sockets
     * and native Conscrypt TLS validation.
     * For SOCKS5, bridges via a dedicated LocalProxyRelay on 127.0.0.1 so remote DNS and
     * Conscrypt SSLSocket FileDescriptor handling work cleanly on every Android device.
     */
    fun createProxiedOkHttpClient(
        proxy: ProxyProfile,
        timeoutMs: Int,
        remoteDnsEnabled: Boolean = true
    ): ProxiedOkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)

        return when (proxy.protocol) {
            ProxyProtocol.SOCKS5 -> {
                val relay = LocalProxyRelay()
                val timeoutSec = (timeoutMs / 1000).coerceIn(5, 60)
                relay.setUpstreamProxy(proxy, timeoutSec, remoteDnsEnabled)
                val localPort = relay.start()
                builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", localPort)))
                ProxiedOkHttpClient(client = builder.build(), relay = relay)
            }
            ProxyProtocol.HTTP -> {
                builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(proxy.host.trim(), proxy.port)))
                if (proxy.hasAuth) {
                    val credential = Credentials.basic(proxy.username, proxy.password, StandardCharsets.UTF_8)
                    builder.proxyAuthenticator(Authenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") != null) {
                            return@Authenticator null
                        }
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    })
                    // Also send pre-emptive Proxy-Authorization for plain HTTP proxy requests
                    builder.addInterceptor { chain ->
                        val req = chain.request()
                        val updated = if (req.isHttps || req.header("Proxy-Authorization") != null) {
                            req
                        } else {
                            req.newBuilder().header("Proxy-Authorization", credential).build()
                        }
                        chain.proceed(updated)
                    }
                }
                ProxiedOkHttpClient(client = builder.build(), relay = null)
            }
        }
    }

    /**
     * Performs a real HTTPS connectivity test through the proxy and resolves actual exit IP and country.
     * Never returns fake IPs or countries.
     */
    suspend fun testAndVerifyProxy(
        proxy: ProxyProfile,
        timeoutMs: Int,
        remoteDnsEnabled: Boolean = true
    ): ProxyTestResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            createProxiedOkHttpClient(proxy, timeoutMs, remoteDnsEnabled).use { handle ->
                val client = handle.client

                // Primary endpoint: ipwho.is (HTTPS JSON with IP + country + code + ISP)
                val primaryResult = queryIpMetadata(client, "https://ipwho.is/")
                if (primaryResult != null) {
                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    return@withContext ProxyTestResult(
                        success = true,
                        latencyMs = latency,
                        exitIp = primaryResult.ip,
                        verifiedCountry = primaryResult.country,
                        countryCode = primaryResult.countryCode,
                        isp = primaryResult.isp
                    )
                }

                // If the SOCKS5 relay already hit a hard auth/connect error, surface it immediately
                handle.latestRelayError()?.let { relayErr ->
                    return@withContext ProxyTestResult(success = false, errorMessage = relayErr)
                }

                // Secondary endpoint: ipapi.co
                val secondaryResult = queryIpMetadata(client, "https://ipapi.co/json/")
                if (secondaryResult != null) {
                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    return@withContext ProxyTestResult(
                        success = true,
                        latencyMs = latency,
                        exitIp = secondaryResult.ip,
                        verifiedCountry = secondaryResult.country,
                        countryCode = secondaryResult.countryCode,
                        isp = secondaryResult.isp
                    )
                }

                handle.latestRelayError()?.let { relayErr ->
                    return@withContext ProxyTestResult(success = false, errorMessage = relayErr)
                }

                // Tertiary endpoint: ifconfig.co
                val tertiaryResult = queryIpMetadata(client, "https://ifconfig.co/json")
                if (tertiaryResult != null) {
                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    return@withContext ProxyTestResult(
                        success = true,
                        latencyMs = latency,
                        exitIp = tertiaryResult.ip,
                        verifiedCountry = tertiaryResult.country,
                        countryCode = tertiaryResult.countryCode,
                        isp = tertiaryResult.isp
                    )
                }

                // Fallback IP-only checks: api.ipify.org, checkip.amazonaws.com
                val ipOnly = queryIpify(client) ?: queryPlainTextIp(client, "https://checkip.amazonaws.com")
                if (ipOnly != null) {
                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    return@withContext ProxyTestResult(
                        success = true,
                        latencyMs = latency,
                        exitIp = ipOnly,
                        verifiedCountry = "Verified (Geo unavailable)",
                        countryCode = "",
                        isp = ""
                    )
                }

                val relayErr = handle.latestRelayError()
                ProxyTestResult(
                    success = false,
                    errorMessage = relayErr ?: "Proxy connected but exit IP verification failed."
                )
            }
        } catch (e: Exception) {
            ProxyTestResult(
                success = false,
                errorMessage = e.message ?: "Proxy connection failed."
            )
        }
    }

    private data class IpMeta(
        val ip: String,
        val country: String,
        val countryCode: String,
        val isp: String
    )

    private fun queryIpMetadata(client: OkHttpClient, url: String): IpMeta? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "ZeXaN-Proxy-Browser/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                if (json.has("success") && !json.optBoolean("success", true)) return null
                val ip = json.optString("ip").takeIf { it.isNotBlank() } ?: return null
                val country = json.optString("country")
                    .ifBlank { json.optString("country_name") }
                    .ifBlank { "Unknown" }
                val countryCode = json.optString("country_code")
                    .ifBlank { json.optString("country_iso") }
                    .ifBlank { json.optString("country_code_iso3") }
                val isp = json.optJSONObject("connection")?.optString("isp")
                    ?: json.optString("asn_org").takeIf { it.isNotBlank() }
                    ?: json.optString("org")
                IpMeta(ip = ip, country = country, countryCode = countryCode, isp = isp)
            }
        } catch (e: ProxyAuthException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun queryIpify(client: OkHttpClient): String? {
        return try {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val ip = JSONObject(body).optString("ip")
                ip.takeIf { it.isNotBlank() }
            }
        } catch (e: ProxyAuthException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun queryPlainTextIp(client: OkHttpClient, url: String): String? {
        return try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val ip = resp.body?.string()?.trim().orEmpty()
                ip.takeIf { it.isNotBlank() && it.length <= 64 && !it.contains("<") }
            }
        } catch (_: Exception) {
            null
        }
    }
}
