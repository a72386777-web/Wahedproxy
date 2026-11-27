package com.example

import com.example.network.ProxyAuthException
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.network.ProxyTunnelEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.Executors

class ProxyTunnelEngineTest {

    @Test
    fun `socks5 tunnel performs real RFC 1928 handshake and RFC 1929 username password auth`() {
        val executor = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val expectedUser = "zexan_user"
        val expectedPass = "s3cr3t_99"
        var capturedHost = ""
        var capturedPort = -1

        val serverFuture = executor.submit {
            server.accept().use { client ->
                val input = DataInputStream(client.getInputStream())
                val output = client.getOutputStream()

                // Greeting: VER=5, NMETHODS=2, NOAUTH=0, USERPASS=2
                assertEquals(5, input.readUnsignedByte())
                val nMethods = input.readUnsignedByte()
                val methods = ByteArray(nMethods)
                input.readFully(methods)
                assertTrue(methods.contains(0x02.toByte()))
                output.write(byteArrayOf(0x05, 0x02))
                output.flush()

                // Auth: VER=1, ULEN, USER, PLEN, PASS
                assertEquals(1, input.readUnsignedByte())
                val uLen = input.readUnsignedByte()
                val uBytes = ByteArray(uLen)
                input.readFully(uBytes)
                val pLen = input.readUnsignedByte()
                val pBytes = ByteArray(pLen)
                input.readFully(pBytes)

                val u = String(uBytes, StandardCharsets.UTF_8)
                val p = String(pBytes, StandardCharsets.UTF_8)
                if (u != expectedUser || p != expectedPass) {
                    output.write(byteArrayOf(0x01, 0x01))
                    output.flush()
                    return@use
                }
                output.write(byteArrayOf(0x01, 0x00))
                output.flush()

                // CONNECT request: VER=5, CMD=1, RSV=0, ATYP=3 (remote domain)
                assertEquals(5, input.readUnsignedByte())
                assertEquals(1, input.readUnsignedByte())
                assertEquals(0, input.readUnsignedByte())
                val atyp = input.readUnsignedByte()
                assertEquals(3, atyp)
                val dLen = input.readUnsignedByte()
                val dBytes = ByteArray(dLen)
                input.readFully(dBytes)
                capturedHost = String(dBytes, StandardCharsets.UTF_8)
                capturedPort = input.readUnsignedShort()

                output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0x1F, 0x90.toByte()))
                output.flush()

                // Echo payload through tunnel
                val buf = ByteArray(64)
                val read = input.read(buf)
                if (read > 0) {
                    output.write(buf, 0, read)
                    output.flush()
                }
            }
        }

        try {
            val proxy = ProxyProfile(
                name = "Test SOCKS5",
                protocol = ProxyProtocol.SOCKS5,
                host = "127.0.0.1",
                port = server.localPort,
                username = expectedUser,
                password = expectedPass
            )
            ProxyTunnelEngine.openTunnel(
                proxy = proxy,
                targetHost = "mail.google.com",
                targetPort = 443,
                timeoutMs = 3000,
                remoteDnsEnabled = true
            ).use { sock ->
                sock.getOutputStream().write("PING_ZEXAN".toByteArray(StandardCharsets.UTF_8))
                sock.getOutputStream().flush()
                val reply = ByteArray(10)
                DataInputStream(sock.getInputStream()).readFully(reply)
                assertEquals("PING_ZEXAN", String(reply, StandardCharsets.UTF_8))
            }
            serverFuture.get()
            assertEquals("mail.google.com", capturedHost)
            assertEquals(443, capturedPort)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    @Test(expected = ProxyAuthException::class)
    fun `socks5 tunnel rejects wrong credentials with ProxyAuthException`() {
        val executor = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))

        executor.submit {
            server.accept().use { client ->
                val input = DataInputStream(client.getInputStream())
                val output = client.getOutputStream()
                input.readUnsignedByte()
                val n = input.readUnsignedByte()
                input.readFully(ByteArray(n))
                output.write(byteArrayOf(0x05, 0x02))
                output.flush()
                input.readUnsignedByte()
                val uLen = input.readUnsignedByte()
                input.readFully(ByteArray(uLen))
                val pLen = input.readUnsignedByte()
                input.readFully(ByteArray(pLen))
                output.write(byteArrayOf(0x01, 0x01)) // Auth failure
                output.flush()
            }
        }

        try {
            val proxy = ProxyProfile(
                name = "Bad Auth",
                protocol = ProxyProtocol.SOCKS5,
                host = "127.0.0.1",
                port = server.localPort,
                username = "wrong",
                password = "bad"
            )
            ProxyTunnelEngine.openTunnel(proxy, "example.com", 443, 3000, true).close()
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun `http connect tunnel sends basic proxy authorization header and establishes tunnel`() {
        val executor = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val expectedAuth = Base64.getEncoder().encodeToString("alice:pass123".toByteArray(StandardCharsets.UTF_8))
        var sawConnectLine = false
        var sawAuthHeader = false

        val serverFuture = executor.submit {
            server.accept().use { client ->
                val input = client.getInputStream()
                val output = client.getOutputStream()
                val headers = ProxyTunnelEngine.readHttpHeaderBlock(input)
                sawConnectLine = headers.startsWith("CONNECT www.youtube.com:443 HTTP/1.1")
                sawAuthHeader = headers.contains("Proxy-Authorization: Basic $expectedAuth")
                output.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                output.flush()

                val buf = ByteArray(10)
                val read = input.read(buf)
                if (read > 0) {
                    output.write(buf, 0, read)
                    output.flush()
                }
            }
        }

        try {
            val proxy = ProxyProfile(
                name = "HTTP Proxy",
                protocol = ProxyProtocol.HTTP,
                host = "127.0.0.1",
                port = server.localPort,
                username = "alice",
                password = "pass123"
            )
            ProxyTunnelEngine.openTunnel(proxy, "www.youtube.com", 443, 3000, true).use { sock ->
                sock.getOutputStream().write("HELLO_HTTP".toByteArray(StandardCharsets.UTF_8))
                sock.getOutputStream().flush()
                val reply = ByteArray(10)
                DataInputStream(sock.getInputStream()).readFully(reply)
                assertEquals("HELLO_HTTP", String(reply, StandardCharsets.UTF_8))
            }
            serverFuture.get()
            assertTrue(sawConnectLine)
            assertTrue(sawAuthHeader)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }
}
