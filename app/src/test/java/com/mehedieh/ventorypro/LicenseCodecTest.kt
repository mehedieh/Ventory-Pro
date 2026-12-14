package com.mehedieh.ventorypro

import com.mehedieh.ventorypro.licensing.LicenseCodec
import com.mehedieh.ventorypro.licensing.LicensePlan
import com.mehedieh.ventorypro.licensing.TokenResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vectors produced by licensing/tools/ventory_license.py with a TEST-ONLY key
 * (private key = bytes 0..31). Proves the Kotlin verifier and Python signer agree.
 */
class LicenseCodecTest {
    private val pub = "A6EHv/POEL4dcN0Y50vAmWfk1jCbpQ1fHdyGZBJVMbg="
    private val code = "VENT-PRO-LKQX-F93Q-NR9N-KQL7"
    private val device = "ABCDEFGHJKLMNPQR"
    private val life = "VPL1.eyJkZXYiOiJBQkNERUZHSEpLTE1OUFFSIiwiZXhwIjowLCJpYXQiOjE3MDAwMDAwMDAsImtpZCI6IlZQSy0wMDAxIiwibGlkIjoiTC1URVNUMDAwMDAxIiwibmFtZSI6IlRlc3QgU2hvcCIsInBsYW4iOiJMSUZFVElNRSIsInYiOjF9.UWj_F2U5CI1bgLIyyAjUzB3c-i6UkPx_fHsZp9ggEecnJ94_zh3s6QyAeHSOqJrlJZ62Yp3PtZSm3eLYDnqXBQ"
    private val sub = "VPL1.eyJkZXYiOiJBQkNERUZHSEpLTE1OUFFSIiwiZXhwIjoxNzAyNjc4NDAwLCJpYXQiOjE3MDAwMDAwMDAsImxpZCI6IkwtVEVTVDAwMDAwMiIsInBsYW4iOiJNT05USExZIiwidiI6MX0.2BnPCQepmfxn_KBs14tIrDC4voJpvrPpWIQIlHbXTowZYGIcOmXTGilgH2qSYDrDo9qeYWvgt8yV26NyfRcqDg"
    private val otherDevice = "VPL1.eyJkZXYiOiJaWlpaWlpaWlpaWlpaWlpaIiwiZXhwIjowLCJpYXQiOjE3MDAwMDAwMDAsImxpZCI6IkwtVEVTVDAwMDAwMyIsInBsYW4iOiJMSUZFVElNRSIsInYiOjF9.Y07R6wQ8x7bXs61B9ZCfqkJ6jRFC--tbO3zYIgRXFwNdi4_p1YOWHCKJ_mm9mmHs8slEEPSpmnTcnNbZrzhhBg"

    @Test fun normalisesValidCodesAndRejectsTypos() {
        assertEquals(code, LicenseCodec.normalizeCode("vent-pro-lkqx f93q nr9n kql7"))
        assertEquals(code, LicenseCodec.normalizeCode("LKQXF93QNR9NKQL7"))
        assertNull(LicenseCodec.normalizeCode("VENT-PRO-LKQX-F93Q-NR9N-KQL8")) // checksum
        assertNull(LicenseCodec.normalizeCode("VENT-PRO-LKQX-F93Q-NR9N-KQL"))  // short
        assertNull(LicenseCodec.normalizeCode("VENT-PRO-LKQX-F93Q-NR9N-KQL0")) // excluded symbol
    }

    @Test fun requestMatchesPythonFormat() {
        assertEquals("VPR1.LKQX-F93Q-NR9N-KQL7.ABCDEFGHJKLMNPQR.R", LicenseCodec.buildRequest(code, device))
    }

    @Test fun deviceIdDerivationMatchesTooling() {
        assertEquals("42WMN327WJJRS2Q3", LicenseCodec.deviceIdFrom("android-id-123"))
    }

    @Test fun verifiesLifetimeLicense() {
        val r = LicenseCodec.verifyToken(life, pub, device)
        assertTrue(r is TokenResult.Valid)
        r as TokenResult.Valid
        assertEquals(LicensePlan.LIFETIME, r.plan)
        assertEquals("VPK-0001", r.payload.kid)
        assertEquals("Test Shop", r.payload.name)
    }

    @Test fun verifiesSubscriptionWithExpiry() {
        val r = LicenseCodec.verifyToken(sub, pub, device) as TokenResult.Valid
        assertEquals(LicensePlan.MONTHLY, r.plan)
        assertEquals(1702678400L, r.payload.exp)
    }

    @Test fun rejectsLicenseForAnotherDevice() {
        val r = LicenseCodec.verifyToken(otherDevice, pub, device)
        assertTrue(r is TokenResult.Invalid && r.reason.contains("different device"))
    }

    @Test fun rejectsTamperedPayload() {
        // flip plan in payload without re-signing
        val parts = life.split(".")
        val payload = String(java.util.Base64.getUrlDecoder().decode(parts[1])).replace("LIFETIME", "YEARLY")
        val forged = parts[0] + "." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray()) + "." + parts[2]
        assertTrue(LicenseCodec.verifyToken(forged, pub, device) is TokenResult.Invalid)
    }

    @Test fun rejectsWrongKeyAndGarbage() {
        val otherPub = "Rfn1CjeQkDQgGVeBVsF0jl6CH8VjnzBKx0vfyMZ3G9Q="
        assertTrue(LicenseCodec.verifyToken(life, otherPub, device) is TokenResult.Invalid)
        assertTrue(LicenseCodec.verifyToken("isPremium=true", pub, device) is TokenResult.Invalid)
        assertTrue(LicenseCodec.verifyToken("VPL1.abc.def", pub, device) is TokenResult.Invalid)
    }
}
