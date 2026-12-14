package com.mehedieh.ventorypro.licensing

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.mehedieh.ventorypro.BuildConfig
import com.mehedieh.ventorypro.data.repo.FeaturePolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface Entitlement {
    data object Free : Entitlement
    data class Premium(
        val plan: LicensePlan,
        val licenseId: String,
        val licensee: String?,
        val issuedAt: Long,
        /** Epoch millis; 0 for lifetime. */
        val expiresAt: Long,
        val inGracePeriod: Boolean,
    ) : Entitlement
    data class Expired(val plan: LicensePlan, val expiredAt: Long) : Entitlement

    val isPremium get() = this is Premium
}

@Serializable
private data class Stored(val token: String = "", val watermark: Long = 0)

@Singleton
class LicenseManager @Inject constructor(@ApplicationContext private val context: Context) : FeaturePolicy {

    val config: PlanConfig = PlanConfig.load(context)
    private val store = SecureStore(File(context.noBackupFilesDir, "license/entitlement.bin"))
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow<Entitlement>(Entitlement.Free)
    val state: StateFlow<Entitlement> = _state.asStateFlow()

    /** Stable per device + app-signing key (survives reinstall; changes on factory reset). */
    @SuppressLint("HardwareIds")
    val deviceId: String = LicenseCodec.deviceIdFrom(
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
    )

    init { refresh() }

    fun refresh() {
        val stored = load()
        if (stored.token.isEmpty()) { _state.value = Entitlement.Free; return }
        // Clock-rollback guard: never evaluate expiry earlier than the latest time we have seen.
        val now = maxOf(System.currentTimeMillis(), stored.watermark)
        if (now > stored.watermark) save(stored.copy(watermark = now))
        _state.value = evaluate(stored.token, now)
    }

    private fun evaluate(token: String, now: Long): Entitlement {
        return when (val r = LicenseCodec.verifyToken(token, BuildConfig.LICENSE_PUBLIC_KEY, deviceId)) {
            is TokenResult.Invalid -> Entitlement.Free
            is TokenResult.Valid -> {
                val exp = r.payload.exp * 1000
                val grace = config.subscriptionGraceDays * 86_400_000L
                when {
                    r.plan == LicensePlan.LIFETIME ->
                        Entitlement.Premium(r.plan, r.payload.lid, r.payload.name, r.payload.iat * 1000, 0, false)
                    now < exp -> Entitlement.Premium(r.plan, r.payload.lid, r.payload.name, r.payload.iat * 1000, exp, false)
                    now < exp + grace -> Entitlement.Premium(r.plan, r.payload.lid, r.payload.name, r.payload.iat * 1000, exp, true)
                    else -> Entitlement.Expired(r.plan, exp)
                }
            }
        }
    }

    fun isValidCodeFormat(raw: String) = LicenseCodec.normalizeCode(raw) != null

    fun activationRequest(rawCode: String): String? =
        LicenseCodec.normalizeCode(rawCode)?.let { LicenseCodec.buildRequest(it, deviceId) }

    /** Verify and persist a license key. Returns null on success or a user-facing error. */
    fun applyLicense(token: String): String? {
        val t = token.trim().substringAfter("license=").trim()
        return when (val r = LicenseCodec.verifyToken(t, BuildConfig.LICENSE_PUBLIC_KEY, deviceId)) {
            is TokenResult.Invalid -> r.reason
            is TokenResult.Valid -> {
                val now = maxOf(System.currentTimeMillis(), load().watermark)
                val ent = evaluate(t, now)
                if (ent is Entitlement.Expired) return "This subscription license has already expired"
                // Never replace a lifetime license with a shorter subscription.
                val cur = _state.value
                if (cur is Entitlement.Premium && cur.plan == LicensePlan.LIFETIME && r.plan != LicensePlan.LIFETIME) {
                    return "A lifetime license is already active on this device"
                }
                save(Stored(t, now))
                _state.value = ent
                null
            }
        }
    }

    fun removeLicense() { store.clear(); _state.value = Entitlement.Free }

    /** Token for inclusion in backups (device-bound, so harmless if copied). */
    fun currentToken(): String? = load().token.ifEmpty { null }

    /** Restore a token from a backup only if it is valid for this device. */
    fun restoreFromBackup(token: String) {
        if (_state.value.isPremium) return
        applyLicense(token)
    }

    fun has(feature: Feature): Boolean = _state.value.isPremium || config.freeHas(feature)

    override suspend fun maxProducts(): Int? = if (_state.value.isPremium) null else config.freeMaxProducts

    private fun load(): Stored = store.read()?.let {
        runCatching { json.decodeFromString(Stored.serializer(), it.decodeToString()) }.getOrNull()
    } ?: Stored()

    private fun save(s: Stored) = store.write(json.encodeToString(Stored.serializer(), s).encodeToByteArray())
}
