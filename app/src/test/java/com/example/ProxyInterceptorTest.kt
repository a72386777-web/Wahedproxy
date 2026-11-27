package com.example

import com.example.data.local.ProxyDao
import com.example.data.local.ProxyEntity
import com.example.network.CountryCatalog
import com.example.network.ProxyConnectionException
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.network.ProxyTunnelEngine
import com.example.network.ZeXaNProxyInterceptor
import com.example.network.computeConnectionPercent
import com.example.network.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class ProxyInterceptorTest {

    private class FakeProxyDao(private val items: List<ProxyEntity>) : ProxyDao {
        override fun observeAll(): Flow<List<ProxyEntity>> = flowOf(items)
        override suspend fun getAllOnce(): List<ProxyEntity> = items
        override suspend fun getById(id: Long): ProxyEntity? = items.firstOrNull { it.id == id }
        override suspend fun getDefaultProxy(): ProxyEntity? = items.firstOrNull { it.isDefault }
        override suspend fun insert(proxy: ProxyEntity): Long = proxy.id
        override suspend fun insertAll(proxies: List<ProxyEntity>): List<Long> = proxies.map { it.id }
        override suspend fun update(proxy: ProxyEntity) {}
        override suspend fun clearDefaultFlags() {}
        override suspend fun markDefault(id: Long) {}
        override suspend fun updateTestResult(
            id: Long,
            status: String,
            latencyMs: Long?,
            exitIp: String?,
            verifiedCountry: String?,
            lastError: String?,
            testedAt: Long
        ) {}
        override suspend fun updateLastUsed(id: Long, usedAt: Long) {}
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteByIds(ids: List<Long>) {}
        override suspend fun deleteAll() {}
    }

    @Test(expected = ProxyConnectionException::class)
    fun `interceptor fails closed when proxy mode is enabled with no active proxy`() {
        val dao = FakeProxyDao(emptyList())
        val interceptor = ZeXaNProxyInterceptor(
            proxyDao = dao,
            activeProxyIdProvider = { null },
            activeProxyProfileProvider = { null },
            proxyModeProvider = { true }
        )
        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .build()

        val request = Request.Builder().url("http://127.0.0.1:1/blocked").build()
        client.newCall(request).execute().close()
    }

    @Test
    fun `interceptor resolves DB proxy profile injects mobile chrome user agent and meters rx tx bytes`() {
        val executor = Executors.newSingleThreadExecutor()
        val proxyServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val expectedAuth = Base64.getEncoder().encodeToString("zuser:zpass".toByteArray(StandardCharsets.UTF_8))
        var capturedRequest = ""

        val future = executor.submit {
            proxyServer.accept().use { client ->
                val input = client.getInputStream()
                val out = client.getOutputStream()
                capturedRequest = ProxyTunnelEngine.readHttpHeaderBlock(input)
                val body = "GMAIL_OK_THROUGH_PROXY"
                val response = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/plain\r\n" +
                    "Content-Length: ${body.length}\r\n" +
                    "Connection: close\r\n\r\n" +
                    body
                out.write(response.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        }

        val dbEntity = ProxyEntity(
            id = 42L,
            name = "DB HTTP Proxy",
            protocol = ProxyProtocol.HTTP.name,
            host = "127.0.0.1",
            port = proxyServer.localPort,
            username = "zuser",
            encryptedPassword = "zpass",
            isDefault = true
        )
        val dao = FakeProxyDao(listOf(dbEntity))
        val txCounter = AtomicLong(0L)
        val rxCounter = AtomicLong(0L)

        try {
            val profile = dbEntity.toDomain()
            val handle = ProxyTunnelEngine.createProxiedOkHttpClient(profile, timeoutMs = 4000, remoteDnsEnabled = true)
            handle.use { proxied ->
                val interceptor = ZeXaNProxyInterceptor(
                    proxyDao = dao,
                    activeProxyIdProvider = { 42L },
                    activeProxyProfileProvider = { null }, // forces DB lookup via ProxyDao.getById
                    proxyModeProvider = { true },
                    onBytesTransferred = { tx, rx ->
                        txCounter.addAndGet(tx)
                        rxCounter.addAndGet(rx)
                    }
                )
                val client = proxied.client.newBuilder()
                    .addInterceptor(interceptor)
                    .build()

                val req = Request.Builder().url("http://mail.google.com/mail/u/0/").build()
                client.newCall(req).execute().use { resp ->
                    assertEquals(200, resp.code)
                    val text = resp.body?.string().orEmpty()
                    assertEquals("GMAIL_OK_THROUGH_PROXY", text)
                }
            }
            future.get()
            assertTrue(capturedRequest.contains("Proxy-Authorization: Basic $expectedAuth"))
            assertTrue(capturedRequest.contains("User-Agent: ${ZeXaNProxyInterceptor.MOBILE_CHROME_USER_AGENT}"))
            assertFalse(capturedRequest.contains("; wv)"))
            assertTrue(txCounter.get() > 0L)
            assertEquals("GMAIL_OK_THROUGH_PROXY".length.toLong(), rxCounter.get())
        } finally {
            proxyServer.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun `proxied okhttp client with interceptor routes HTTP traffic through SOCKS5 LocalProxyRelay`() {
        val executor = Executors.newSingleThreadExecutor()
        val socksServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        var targetHostCaptured = ""
        var httpHeadersCaptured = ""

        val future = executor.submit {
            socksServer.accept().use { client ->
                val input = DataInputStream(client.getInputStream())
                val out = client.getOutputStream()

                // SOCKS5 greeting
                assertEquals(5, input.readUnsignedByte())
                val nMethods = input.readUnsignedByte()
                input.readFully(ByteArray(nMethods))
                out.write(byteArrayOf(0x05, 0x02))
                out.flush()

                // SOCKS5 user/pass auth
                assertEquals(1, input.readUnsignedByte())
                val uLen = input.readUnsignedByte()
                val u = ByteArray(uLen).also { input.readFully(it) }
                val pLen = input.readUnsignedByte()
                val p = ByteArray(pLen).also { input.readFully(it) }
                assertEquals("suser", String(u, StandardCharsets.UTF_8))
                assertEquals("spass", String(p, StandardCharsets.UTF_8))
                out.write(byteArrayOf(0x01, 0x00))
                out.flush()

                // CONNECT target
                assertEquals(5, input.readUnsignedByte())
                assertEquals(1, input.readUnsignedByte())
                assertEquals(0, input.readUnsignedByte())
                assertEquals(3, input.readUnsignedByte())
                val dLen = input.readUnsignedByte()
                val d = ByteArray(dLen).also { input.readFully(it) }
                targetHostCaptured = String(d, StandardCharsets.UTF_8)
                assertEquals(80, input.readUnsignedShort())

                out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0x00, 0x50))
                out.flush()

                httpHeadersCaptured = ProxyTunnelEngine.readHttpHeaderBlock(input)
                val body = "YOUTUBE_SOCKS5_OK"
                val httpReply = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/plain\r\n" +
                    "Content-Length: ${body.length}\r\n" +
                    "Connection: close\r\n\r\n" +
                    body
                out.write(httpReply.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        }

        val entity = ProxyEntity(
            id = 99L,
            name = "SOCKS5 Relay Proxy",
            protocol = ProxyProtocol.SOCKS5.name,
            host = "127.0.0.1",
            port = socksServer.localPort,
            username = "suser",
            encryptedPassword = "spass"
        )
        val dao = FakeProxyDao(listOf(entity))

        try {
            val profile = entity.toDomain()
            ProxyTunnelEngine.createProxiedOkHttpClient(profile, timeoutMs = 4000, remoteDnsEnabled = true).use { proxied ->
                val interceptor = ZeXaNProxyInterceptor(
                    proxyDao = dao,
                    activeProxyIdProvider = { 99L },
                    activeProxyProfileProvider = { profile },
                    proxyModeProvider = { true }
                )
                val client = proxied.client.newBuilder().addInterceptor(interceptor).build()
                val req = Request.Builder().url("http://m.youtube.com/watch?v=123").build()
                client.newCall(req).execute().use { resp ->
                    assertEquals(200, resp.code)
                    assertEquals("YOUTUBE_SOCKS5_OK", resp.body?.string())
                }
            }
            future.get()
            assertEquals("m.youtube.com", targetHostCaptured)
            assertTrue(httpHeadersCaptured.contains("GET /watch?v=123 HTTP/1.1"))
        } finally {
            socksServer.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun `computeConnectionPercent reflects exit ip verification and measured latency`() {
        assertEquals(0, computeConnectionPercent(100L, null, "Singapore"))
        assertEquals(99, computeConnectionPercent(85L, "104.28.10.2", "Singapore"))
        assertEquals(91, computeConnectionPercent(300L, "104.28.10.2", "United States"))
        assertEquals(89, computeConnectionPercent(85L, "104.28.10.2", "Unknown"))
        assertTrue(computeConnectionPercent(1600L, "104.28.10.2", "Germany") in 45..55)
    }

    @Test
    fun `country catalog resolves ISO codes for showcase emblems`() {
        assertEquals("BD", CountryCatalog.isoCodeFor("Bangladesh"))
        assertEquals("SG", CountryCatalog.isoCodeFor("Singapore"))
        assertEquals("US", CountryCatalog.isoCodeFor("United States"))
        assertEquals("KR", CountryCatalog.isoCodeFor("Unknown", fallbackCode = "kr"))
    }
}
