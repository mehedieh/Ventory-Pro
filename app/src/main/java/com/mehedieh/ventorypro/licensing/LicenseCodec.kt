package com.mehedieh.ventorypro.licensing

import com.google.crypto.tink.subtle.Ed25519Verify
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Base64

@Serializable
data class LicensePayload(
    val v: Int,
    val lid: String,
    val plan: String,
    val dev: String,
    val iat: Long,
    val exp: Long,
    val kid: String? = null,
    val name: String? = null,
)

enum class LicensePlan { LIFETIME, MONTHLY, YEARLY }

sealed interface TokenResult {
    data class Valid(val payload: LicensePayload, val plan: LicensePlan) : TokenResult
    data class Invalid(val reason: String) : TokenResult
}

/**
 * Pure (Android-free) license format logic. Must stay byte-compatible with
 * licensing/tools/ventory_license.py.
 */
object LicenseCodec {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val CODE_PREFIX = "VENT-PRO-"
    private val json = Json { ignoreUnknownKeys = true }

    fun checkSymbol(body: String, domain: String): Char {
        val digest = MessageDigest.getInstance("SHA-256").digest("$domain|$body".toByteArray(Charsets.US_ASCII))
        return ALPHABET[(digest[0].toInt() and 0xFF) % 32]
    }

    /** Canonical "VENT-PRO-XXXX-XXXX-XXXX-XXXX", or null if malformed / checksum fails. */
    fun normalizeCode(raw: String): String? {
        var s = raw.uppercase().filter { it.isLetterOrDigit() }
        if (s.startsWith("VENTPRO")) s = s.substring(7)
        if (s.length != 16 || s.any { it !in ALPHABET }) return null
        if (checkSymbol(s.substring(0, 15), "VENT-PRO") != s[15]) return null
        return CODE_PREFIX + s.chunked(4).joinToString("-")
    }

    fun deviceIdFrom(seed: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest("$seed|ventory-pro-device-v1".toByteArray())
        return (0 until 16).map { ALPHABET[(d[it].toInt() and 0xFF) % 32] }.joinToString("")
    }

    fun buildRequest(canonicalCode: String, deviceId: String): String {
        val body = canonicalCode.removePrefix(CODE_PREFIX)
        val chk = checkSymbol("${body.replace("-", "")}.$deviceId", "VPR1")
        return "VPR1.$body.$deviceId.$chk"
    }

    fun verifyToken(token: String, publicKeyB64: String, deviceId: String): TokenResult {
        val parts = token.trim().split(".")
        if (parts.size != 3 || parts[0] != "VPL1") return TokenResult.Invalid("This is not a Ventory Pro license key")
        val pub = try { Base64.getDecoder().decode(publicKeyB64) } catch (e: Exception) { null }
        if (pub == null || pub.size != 32) return TokenResult.Invalid("App license key is misconfigured")
        val sig = runCatching { Base64.getUrlDecoder().decode(parts[2]) }.getOrNull()
            ?: return TokenResult.Invalid("License key is damaged")
        val ok = runCatching {
            Ed25519Verify(pub).verify(sig, "${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)); true
        }.getOrDefault(false)
        if (!ok) return TokenResult.Invalid("License signature is not valid")
        val payload = runCatching {
            json.decodeFromString(LicensePayload.serializer(), String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8))
        }.getOrNull() ?: return TokenResult.Invalid("License data is unreadable")
        if (payload.v != 1) return TokenResult.Invalid("License version is not supported by this app version")
        val plan = runCatching { LicensePlan.valueOf(payload.plan) }.getOrNull()
            ?: return TokenResult.Invalid("Unknown license plan")
        if (payload.dev != deviceId) return TokenResult.Invalid("This license was issued for a different device")
        if (plan != LicensePlan.LIFETIME && payload.exp <= 0) return TokenResult.Invalid("Subscription license has no expiry")
        return TokenResult.Valid(payload, plan)
    }
}
