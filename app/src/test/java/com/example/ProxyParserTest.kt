package com.example

import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.proxy.ProxyParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyParserTest {

    @Test
    fun `parses colon format with batch protocol`() {
        val input = "198.51.100.10:1080:alice:s3cr3t\n203.0.113.20:8080:bob:p4ss"
        val preview = ProxyParser.parseBatch(
            rawText = input,
            defaultProtocol = ProxyProtocol.SOCKS5,
            existingProxies = emptyList(),
            defaultCountry = "United States"
        )
        assertEquals(2, preview.valid.size)
        assertEquals(0, preview.invalid.size)
        assertEquals(0, preview.duplicates.size)
        assertEquals(ProxyProtocol.SOCKS5, preview.valid[0].protocol)
        assertEquals("198.51.100.10", preview.valid[0].host)
        assertEquals(1080, preview.valid[0].port)
        assertEquals("alice", preview.valid[0].username)
        assertEquals("s3cr3t", preview.valid[0].password)
        assertEquals("United States", preview.valid[0].countryLabel)
    }

    @Test
    fun `parses mixed pipe format with per-line protocols`() {
        val input = """
            SOCKS5|198.51.100.10|1080|user1|pass1
            HTTP|203.0.113.20|3128|user2|pass2
        """.trimIndent()
        val preview = ProxyParser.parseBatch(
            rawText = input,
            defaultProtocol = ProxyProtocol.SOCKS5,
            existingProxies = emptyList(),
            defaultCountry = "Germany"
        )
        assertEquals(2, preview.valid.size)
        assertEquals(ProxyProtocol.SOCKS5, preview.valid[0].protocol)
        assertEquals(ProxyProtocol.HTTP, preview.valid[1].protocol)
        assertEquals(3128, preview.valid[1].port)
    }

    @Test
    fun `detects invalid ports invalid hosts and duplicates`() {
        val existing = listOf(
            ProxyProfile(
                name = "Existing",
                protocol = ProxyProtocol.HTTP,
                host = "198.51.100.10",
                port = 1080,
                username = "u",
                password = "p"
            )
        )
        val input = """
            198.51.100.10:1080:u:p
            bad host:1080:u:p
            203.0.113.5:99999:u:p
            203.0.113.6:443:u:p
            203.0.113.6:443:u:p
        """.trimIndent()
        val preview = ProxyParser.parseBatch(
            rawText = input,
            defaultProtocol = ProxyProtocol.HTTP,
            existingProxies = existing,
            defaultCountry = "Singapore"
        )
        assertEquals(1, preview.valid.size)
        assertEquals(2, preview.duplicates.size)
        assertEquals(2, preview.invalid.size)
        assertTrue(preview.invalid[0].reason.contains("host", ignoreCase = true))
        assertTrue(preview.invalid[1].reason.contains("port", ignoreCase = true))
    }

    @Test
    fun `validates hosts ports and pipe csv exports`() {
        assertTrue(ProxyParser.isValidHost("198.51.100.10"))
        assertTrue(ProxyParser.isValidHost("proxy.example.com"))
        assertFalse(ProxyParser.isValidHost("bad host"))
        assertTrue(ProxyParser.isValidPort(1080))
        assertFalse(ProxyParser.isValidPort(0))
        assertFalse(ProxyParser.isValidPort(70000))

        val list = listOf(
            ProxyProfile(
                name = "US Node",
                protocol = ProxyProtocol.SOCKS5,
                host = "198.51.100.10",
                port = 1080,
                username = "u1",
                password = "p1",
                countryLabel = "United States"
            )
        )
        val pipeExport = ProxyParser.exportAsTxtPipe(list)
        assertEquals("SOCKS5|198.51.100.10|1080|u1|p1\n", pipeExport)
        val csvExport = ProxyParser.exportAsCsv(list)
        assertTrue(csvExport.contains("protocol,host,port,username,password,name,country"))
        assertTrue(csvExport.contains("SOCKS5,198.51.100.10,1080,u1,p1,\"US Node\",\"United States\""))
    }
}
