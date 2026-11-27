package com.example.network

import com.example.data.local.ProxyEntity
import com.example.security.CredentialCryptoManager

enum class ProxyProtocol(val label: String) {
    SOCKS5("SOCKS5"),
    HTTP("HTTP");

    companion object {
        fun fromRaw(raw: String): ProxyProtocol? = when (raw.trim().uppercase()) {
            "SOCKS5", "SOCKS" -> SOCKS5
            "HTTP", "HTTPS" -> HTTP
            else -> null
        }
    }
}

enum class ProxyStatus(val label: String) {
    UNTESTED("Untested"),
    WORKING("Working"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String): ProxyStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNTESTED
    }
}

data class ProxyProfile(
    val id: Long = 0L,
    val name: String,
    val protocol: ProxyProtocol,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val countryLabel: String = "Unassigned",
    val verifiedCountry: String? = null,
    val exitIp: String? = null,
    val status: ProxyStatus = ProxyStatus.UNTESTED,
    val latencyMs: Long? = null,
    val lastError: String? = null,
    val lastTestedAt: Long? = null,
    val lastUsedAt: Long? = null,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val hasAuth: Boolean get() = username.isNotBlank() || password.isNotEmpty()
    val endpointLabel: String get() = "$host:$port"
}

fun ProxyEntity.toDomain(): ProxyProfile = ProxyProfile(
    id = id,
    name = name,
    protocol = ProxyProtocol.fromRaw(protocol) ?: ProxyProtocol.SOCKS5,
    host = host,
    port = port,
    username = username,
    password = CredentialCryptoManager.decrypt(encryptedPassword),
    countryLabel = countryLabel,
    verifiedCountry = verifiedCountry,
    exitIp = exitIp,
    status = ProxyStatus.fromRaw(status),
    latencyMs = latencyMs,
    lastError = lastError,
    lastTestedAt = lastTestedAt,
    lastUsedAt = lastUsedAt,
    isDefault = isDefault,
    createdAt = createdAt
)

fun ProxyProfile.toEntity(): ProxyEntity = ProxyEntity(
    id = id,
    name = name.ifBlank { "${protocol.label} $host:$port" },
    protocol = protocol.name,
    host = host.trim(),
    port = port,
    username = username.trim(),
    encryptedPassword = CredentialCryptoManager.encrypt(password),
    countryLabel = countryLabel.ifBlank { "Unassigned" },
    verifiedCountry = verifiedCountry,
    exitIp = exitIp,
    status = status.name,
    latencyMs = latencyMs,
    lastError = lastError,
    lastTestedAt = lastTestedAt,
    lastUsedAt = lastUsedAt,
    isDefault = isDefault,
    createdAt = createdAt
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(
        val proxy: ProxyProfile,
        val stage: String = "Opening proxy tunnel..."
    ) : ConnectionState

    data class Connected(
        val proxy: ProxyProfile,
        val exitIp: String,
        val verifiedCountry: String,
        val countryCode: String,
        val isp: String,
        val connectedAtMs: Long,
        val latencyMs: Long,
        val connectionStrengthPercent: Int = computeConnectionPercent(latencyMs, exitIp, verifiedCountry),
        val lastIpCheckAtMs: Long = connectedAtMs
    ) : ConnectionState

    data class Failed(
        val proxy: ProxyProfile?,
        val errorMessage: String,
        val failedAtMs: Long = System.currentTimeMillis()
    ) : ConnectionState
}

fun computeConnectionPercent(
    latencyMs: Long,
    exitIp: String?,
    verifiedCountry: String?
): Int {
    if (exitIp.isNullOrBlank()) return 0
    val latencyScore = when {
        latencyMs <= 0L -> 95
        latencyMs <= 120L -> 99
        latencyMs <= 220L -> 96
        latencyMs <= 350L -> 91
        latencyMs <= 550L -> 84
        latencyMs <= 850L -> 74
        latencyMs <= 1300L -> 62
        else -> 48
    }
    val hasVerifiedCountry = !verifiedCountry.isNullOrBlank() &&
        !verifiedCountry.equals("Unknown", ignoreCase = true) &&
        !verifiedCountry.contains("unavailable", ignoreCase = true)
    return if (hasVerifiedCountry) latencyScore else (latencyScore - 10).coerceAtLeast(35)
}

data class TrafficStats(
    val downloadBytes: Long = 0L,
    val uploadBytes: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L
) {
    val totalBytes: Long get() = downloadBytes + uploadBytes
}

data class ProxyTestResult(
    val success: Boolean,
    val latencyMs: Long? = null,
    val exitIp: String? = null,
    val verifiedCountry: String? = null,
    val countryCode: String? = null,
    val isp: String? = null,
    val errorMessage: String? = null
)

data class CountryCategory(
    val name: String,
    val isoCode: String,
    val flagEmoji: String
)

object CountryCatalog {
    val countries: List<CountryCategory> = listOf(
        CountryCategory("United States", "US", "🇺🇸"),
        CountryCategory("United Kingdom", "GB", "🇬🇧"),
        CountryCategory("Germany", "DE", "🇩🇪"),
        CountryCategory("France", "FR", "🇫🇷"),
        CountryCategory("Netherlands", "NL", "🇳🇱"),
        CountryCategory("Singapore", "SG", "🇸🇬"),
        CountryCategory("Japan", "JP", "🇯🇵"),
        CountryCategory("Canada", "CA", "🇨🇦"),
        CountryCategory("Australia", "AU", "🇦🇺"),
        CountryCategory("India", "IN", "🇮🇳"),
        CountryCategory("Bangladesh", "BD", "🇧🇩"),
        CountryCategory("South Korea", "KR", "🇰🇷"),
        CountryCategory("Hong Kong", "HK", "🇭🇰"),
        CountryCategory("Switzerland", "CH", "🇨🇭"),
        CountryCategory("Sweden", "SE", "🇸🇪"),
        CountryCategory("Italy", "IT", "🇮🇹"),
        CountryCategory("Spain", "ES", "🇪🇸"),
        CountryCategory("Turkey", "TR", "🇹🇷"),
        CountryCategory("United Arab Emirates", "AE", "🇦🇪"),
        CountryCategory("Brazil", "BR", "🇧🇷"),
        CountryCategory("Poland", "PL", "🇵🇱"),
        CountryCategory("Indonesia", "ID", "🇮🇩"),
        CountryCategory("Malaysia", "MY", "🇲🇾"),
        CountryCategory("Thailand", "TH", "🇹🇭"),
        CountryCategory("Vietnam", "VN", "🇻🇳"),
        CountryCategory("Ukraine", "UA", "🇺🇦")
    )

    val allLabels: List<String> = listOf("Unassigned") + countries.map { it.name }

    fun findByNameOrCode(value: String?): CountryCategory? {
        if (value.isNullOrBlank()) return null
        val trimmed = value.trim()
        return countries.firstOrNull {
            it.name.equals(trimmed, ignoreCase = true) ||
                it.isoCode.equals(trimmed, ignoreCase = true)
        }
    }

    fun isoCodeFor(countryName: String?, fallbackCode: String? = null): String {
        val fromFallback = fallbackCode?.trim()?.uppercase()?.takeIf { it.length == 2 }
        if (fromFallback != null) return fromFallback
        return findByNameOrCode(countryName)?.isoCode ?: ""
    }

    fun flagFor(countryName: String?): String =
        findByNameOrCode(countryName)?.flagEmoji ?: "🌐"
}
