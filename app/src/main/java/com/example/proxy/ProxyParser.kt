package com.example.proxy

import com.example.network.CountryCatalog
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.security.CredentialCryptoManager
import org.json.JSONArray
import org.json.JSONObject

data class ParsedProxyInvalid(
    val lineNumber: Int,
    val rawLine: String,
    val reason: String
)

data class ImportPreviewResult(
    val valid: List<ProxyProfile>,
    val duplicates: List<ProxyProfile>,
    val invalid: List<ParsedProxyInvalid>
)

object ProxyParser {
    private val ipv4Regex = Regex(
        """^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$"""
    )
    private val hostnameRegex = Regex(
        """^(?=.{1,253}$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\.)*[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$"""
    )

    fun isValidHost(host: String): Boolean {
        val h = host.trim().removeSurrounding("[", "]")
        if (h.isBlank() || h.contains(" ")) return false
        if (ipv4Regex.matches(h)) return true
        if (h.contains(":")) {
            // Basic IPv6 literal sanity check
            return h.length in 2..45 && h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' }
        }
        return hostnameRegex.matches(h)
    }

    fun isValidPort(port: Int?): Boolean = port != null && port in 1..65535

    fun parseBatch(
        rawText: String,
        defaultProtocol: ProxyProtocol,
        existingProxies: List<ProxyProfile>,
        defaultCountry: String = "Unassigned"
    ): ImportPreviewResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return ImportPreviewResult(emptyList(), emptyList(), emptyList())
        }

        // Check encrypted or plain JSON backup
        if (CredentialCryptoManager.isEncryptedBackup(trimmed) || trimmed.startsWith("[") || trimmed.startsWith("{")) {
            return parseJsonBackup(trimmed, existingProxies)
        }

        val existingKeys = existingProxies.map { dedupKey(it) }.toMutableSet()
        val valid = mutableListOf<ProxyProfile>()
        val duplicates = mutableListOf<ProxyProfile>()
        val invalid = mutableListOf<ParsedProxyInvalid>()

        trimmed.lineSequence().forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEachIndexed
            // Skip CSV header row
            if (lineNum == 1 && (line.lowercase().startsWith("protocol,") || line.lowercase().startsWith("ip,") || line.lowercase().startsWith("host,"))) {
                return@forEachIndexed
            }

            val parsed = parseSingleLine(line, defaultProtocol, defaultCountry)
            if (parsed.isFailure) {
                invalid += ParsedProxyInvalid(
                    lineNumber = lineNum,
                    rawLine = maskPasswordForPreview(line),
                    reason = parsed.exceptionOrNull()?.message ?: "Invalid format"
                )
            } else {
                val profile = parsed.getOrThrow()
                val key = dedupKey(profile)
                if (!existingKeys.add(key)) {
                    duplicates += profile
                } else {
                    valid += profile
                }
            }
        }

        return ImportPreviewResult(valid, duplicates, invalid)
    }

    private fun parseSingleLine(
        line: String,
        defaultProtocol: ProxyProtocol,
        defaultCountry: String
    ): Result<ProxyProfile> {
        // 1. URI format: protocol://[user:pass@]host:port
        if (line.contains("://")) {
            return runCatching {
                val protoPart = line.substringBefore("://")
                val protocol = ProxyProtocol.fromRaw(protoPart)
                    ?: throw IllegalArgumentException("Unsupported protocol '$protoPart'")
                val rest = line.substringAfter("://").substringBefore("/")
                val (user, pass, hostPort) = if (rest.contains("@")) {
                    val auth = rest.substringBeforeLast("@")
                    val hp = rest.substringAfterLast("@")
                    val u = auth.substringBefore(":")
                    val p = if (auth.contains(":")) auth.substringAfter(":") else ""
                    Triple(u, p, hp)
                } else {
                    Triple("", "", rest)
                }
                val (host, portInt) = splitHostPort(hostPort)
                validateHostAndPort(host, portInt)
                ProxyProfile(
                    name = "${protocol.label} $host:$portInt",
                    protocol = protocol,
                    host = host,
                    port = portInt!!,
                    username = user,
                    password = pass,
                    countryLabel = defaultCountry
                )
            }
        }

        // 2. Pipe-delimited: PROTOCOL|IP|PORT|USERNAME|PASSWORD (or PROTOCOL|IP|PORT)
        if (line.contains("|")) {
            val parts = line.split("|").map { it.trim() }
            if (parts.size < 3) {
                return Result.failure(IllegalArgumentException("Expected PROTOCOL|IP|PORT[|USER|PASS]"))
            }
            val protocol = ProxyProtocol.fromRaw(parts[0])
                ?: return Result.failure(IllegalArgumentException("Unknown protocol '${parts[0]}'"))
            val host = parts[1]
            val port = parts[2].toIntOrNull()
            if (!isValidHost(host)) return Result.failure(IllegalArgumentException("Invalid host '$host'"))
            if (!isValidPort(port)) return Result.failure(IllegalArgumentException("Invalid port '${parts[2]}'"))
            val user = parts.getOrNull(3).orEmpty()
            val pass = parts.getOrNull(4).orEmpty()
            val country = parts.getOrNull(5)?.takeIf { it.isNotBlank() }?.let {
                CountryCatalog.findByNameOrCode(it)?.name ?: it
            } ?: defaultCountry
            val name = parts.getOrNull(6)?.takeIf { it.isNotBlank() } ?: "${protocol.label} $host:$port"
            return Result.success(
                ProxyProfile(
                    name = name,
                    protocol = protocol,
                    host = host,
                    port = port!!,
                    username = user,
                    password = pass,
                    countryLabel = country
                )
            )
        }

        // 3. CSV comma-delimited
        if (line.contains(",")) {
            val parts = line.split(",").map { it.trim().removeSurrounding("\"") }
            if (parts.size < 2) {
                return Result.failure(IllegalArgumentException("Invalid CSV row"))
            }
            val firstAsProto = ProxyProtocol.fromRaw(parts[0])
            return if (firstAsProto != null && parts.size >= 3) {
                val host = parts[1]
                val port = parts[2].toIntOrNull()
                if (!isValidHost(host)) return Result.failure(IllegalArgumentException("Invalid host '$host'"))
                if (!isValidPort(port)) return Result.failure(IllegalArgumentException("Invalid port '${parts[2]}'"))
                val user = parts.getOrNull(3).orEmpty()
                val pass = parts.getOrNull(4).orEmpty()
                val name = parts.getOrNull(5)?.takeIf { it.isNotBlank() } ?: "${firstAsProto.label} $host:$port"
                val country = parts.getOrNull(6)?.takeIf { it.isNotBlank() } ?: defaultCountry
                Result.success(
                    ProxyProfile(
                        name = name,
                        protocol = firstAsProto,
                        host = host,
                        port = port!!,
                        username = user,
                        password = pass,
                        countryLabel = country
                    )
                )
            } else {
                val host = parts[0]
                val port = parts[1].toIntOrNull()
                if (!isValidHost(host)) return Result.failure(IllegalArgumentException("Invalid host '$host'"))
                if (!isValidPort(port)) return Result.failure(IllegalArgumentException("Invalid port '${parts[1]}'"))
                val user = parts.getOrNull(2).orEmpty()
                val pass = parts.getOrNull(3).orEmpty()
                val name = parts.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "${defaultProtocol.label} $host:$port"
                Result.success(
                    ProxyProfile(
                        name = name,
                        protocol = defaultProtocol,
                        host = host,
                        port = port!!,
                        username = user,
                        password = pass,
                        countryLabel = defaultCountry
                    )
                )
            }
        }

        // 4. Original colon format: IP:PORT:USERNAME:PASSWORD or IP:PORT
        val parts = line.split(":")
        if (parts.size == 2 || parts.size >= 4) {
            val host = parts[0].trim()
            val port = parts[1].trim().toIntOrNull()
            if (!isValidHost(host)) return Result.failure(IllegalArgumentException("Invalid host '$host'"))
            if (!isValidPort(port)) return Result.failure(IllegalArgumentException("Invalid port '${parts[1]}'"))
            val user = if (parts.size >= 3) parts[2].trim() else ""
            val pass = if (parts.size >= 4) parts.drop(3).joinToString(":") else ""
            return Result.success(
                ProxyProfile(
                    name = "${defaultProtocol.label} $host:$port",
                    protocol = defaultProtocol,
                    host = host,
                    port = port!!,
                    username = user,
                    password = pass,
                    countryLabel = defaultCountry
                )
            )
        }

        return Result.failure(IllegalArgumentException("Unrecognized format. Use IP:PORT:USER:PASS or PROTOCOL|IP|PORT|USER|PASS"))
    }

    private fun parseJsonBackup(
        jsonText: String,
        existingProxies: List<ProxyProfile>
    ): ImportPreviewResult {
        return try {
            val arr = if (jsonText.trimStart().startsWith("{")) {
                JSONObject(jsonText).optJSONArray("proxies") ?: JSONArray()
            } else {
                JSONArray(jsonText)
            }
            val existingKeys = existingProxies.map { dedupKey(it) }.toMutableSet()
            val valid = mutableListOf<ProxyProfile>()
            val duplicates = mutableListOf<ProxyProfile>()
            val invalid = mutableListOf<ParsedProxyInvalid>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val protocol = ProxyProtocol.fromRaw(obj.optString("protocol", "SOCKS5"))
                val host = obj.optString("host").trim()
                val port = obj.optInt("port", -1)
                if (protocol == null || !isValidHost(host) || !isValidPort(port)) {
                    invalid += ParsedProxyInvalid(i + 1, "$host:$port", "Invalid JSON proxy entry")
                    continue
                }
                val profile = ProxyProfile(
                    name = obj.optString("name").ifBlank { "${protocol.label} $host:$port" },
                    protocol = protocol,
                    host = host,
                    port = port,
                    username = obj.optString("username"),
                    password = obj.optString("password"),
                    countryLabel = obj.optString("countryLabel").ifBlank { "Unassigned" }
                )
                if (!existingKeys.add(dedupKey(profile))) {
                    duplicates += profile
                } else {
                    valid += profile
                }
            }
            ImportPreviewResult(valid, duplicates, invalid)
        } catch (e: Exception) {
            ImportPreviewResult(
                valid = emptyList(),
                duplicates = emptyList(),
                invalid = listOf(ParsedProxyInvalid(1, "JSON", e.message ?: "Malformed JSON"))
            )
        }
    }

    fun exportAsTxtPipe(proxies: List<ProxyProfile>): String = buildString {
        proxies.forEach { p ->
            append("${p.protocol.name}|${p.host}|${p.port}|${p.username}|${p.password}\n")
        }
    }

    fun exportAsCsv(proxies: List<ProxyProfile>): String = buildString {
        append("protocol,host,port,username,password,name,country\n")
        proxies.forEach { p ->
            append("${p.protocol.name},${p.host},${p.port},${p.username},${p.password},\"${p.name.replace("\"", "'")}\",\"${p.countryLabel}\"\n")
        }
    }

    fun exportAsJson(proxies: List<ProxyProfile>): String {
        val arr = JSONArray()
        proxies.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("protocol", p.protocol.name)
                put("host", p.host)
                put("port", p.port)
                put("username", p.username)
                put("password", p.password)
                put("countryLabel", p.countryLabel)
            })
        }
        return JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("proxies", arr)
        }.toString(2)
    }

    private fun dedupKey(p: ProxyProfile): String =
        "${p.protocol.name}:${p.host.lowercase()}:${p.port}:${p.username}"

    private fun splitHostPort(hostPort: String): Pair<String, Int?> {
        val trimmed = hostPort.trim()
        return if (trimmed.startsWith("[")) {
            val end = trimmed.indexOf(']')
            if (end <= 1) "" to null
            else trimmed.substring(1, end) to trimmed.substring(end + 1).removePrefix(":").toIntOrNull()
        } else {
            val idx = trimmed.lastIndexOf(':')
            if (idx <= 0) trimmed to null
            else trimmed.substring(0, idx) to trimmed.substring(idx + 1).toIntOrNull()
        }
    }

    private fun validateHostAndPort(host: String, port: Int?) {
        if (!isValidHost(host)) throw IllegalArgumentException("Invalid host '$host'")
        if (!isValidPort(port)) throw IllegalArgumentException("Invalid port '$port'")
    }

    private fun maskPasswordForPreview(line: String): String {
        val colonParts = line.split(":")
        if (colonParts.size >= 4) {
            return "${colonParts[0]}:${colonParts[1]}:${colonParts[2]}:••••"
        }
        val pipeParts = line.split("|")
        if (pipeParts.size >= 5) {
            return "${pipeParts[0]}|${pipeParts[1]}|${pipeParts[2]}|${pipeParts[3]}|••••"
        }
        return line
    }
}
