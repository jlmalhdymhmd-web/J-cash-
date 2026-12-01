package com.example

import com.example.core.security.SecurityUtils
import org.junit.Assert.*
import org.junit.Test

class JCASHSecurityAndMathTest {

    @Test
    fun `sudanese phone normalization and validation`() {
        assertEquals("+249912345678", SecurityUtils.normalizeSudanesePhone("0912345678"))
        assertEquals("+249912345678", SecurityUtils.normalizeSudanesePhone("912345678"))
        assertTrue(SecurityUtils.isValidSudanesePhone("0912345678"))
        assertTrue(SecurityUtils.isValidSudanesePhone("+249123456789"))
        assertFalse(SecurityUtils.isValidSudanesePhone("12345"))
    }

    @Test
    fun `pin hashing is deterministic and never plaintext`() {
        val hash = SecurityUtils.hashPin("4829", "uid_123")
        assertNotEquals("4829", hash)
        assertTrue(hash.length == 64)
        assertTrue(SecurityUtils.verifyPin("4829", "uid_123", hash))
        assertFalse(SecurityUtils.verifyPin("0000", "uid_123", hash))
    }

    @Test
    fun `fee calculation enforces minimum and percentage accurately`() {
        // 1% of 100.00 SDG (10000 cents) = 100 cents, min is 500 cents -> 500 cents
        assertEquals(500L, SecurityUtils.calculateFeeCents(10_000L, 100L, 500L))
        // 1% of 1,000.00 SDG (100000 cents) = 1000 cents -> 1000 cents
        assertEquals(1_000L, SecurityUtils.calculateFeeCents(100_000L, 100L, 500L))
    }

    @Test
    fun `wallet number format and idempotency uniqueness`() {
        val w1 = SecurityUtils.generateWalletNumber()
        assertTrue(Regex("^JC-\\d{6}$").matches(w1))
        val k1 = SecurityUtils.generateIdempotencyKey()
        val k2 = SecurityUtils.generateIdempotencyKey()
        assertNotEquals(k1, k2)
    }

    @Test
    fun `version comparison and service discount calculation`() {
        assertEquals(0, SecurityUtils.compareVersions("1.0", "1.0.0"))
        assertTrue(SecurityUtils.compareVersions("1.0", "1.0.1") < 0)
        assertTrue(SecurityUtils.compareVersions("2.0.0", "1.5.0") > 0)

        val (fee, disc, net) = SecurityUtils.computeServiceTotals(100_000L, 1.5, 5.0)
        assertEquals(1500L, fee)
        assertEquals(5000L, disc)
        assertEquals(96500L, net)
    }

    @Test
    fun `sdg parsing rejects invalid or negative amounts`() {
        assertEquals(25050L, SecurityUtils.parseSdgToCents("250.50"))
        assertNull(SecurityUtils.parseSdgToCents("-100"))
        assertNull(SecurityUtils.parseSdgToCents("0"))
        assertNull(SecurityUtils.parseSdgToCents("abc"))
    }

    @Test
    fun `lookup doc ids are always valid firestore ids`() {
        val validIdRegex = Regex("^[a-zA-Z0-9_\\-]+$")
        assertTrue(validIdRegex.matches(SecurityUtils.phoneLookupDocId("0912345678")))
        assertTrue(validIdRegex.matches(SecurityUtils.phoneLookupDocId("@bad input!")))
        assertTrue(validIdRegex.matches(SecurityUtils.walletLookupDocId("JC-123456")))
        assertTrue(validIdRegex.matches(SecurityUtils.walletLookupDocId("jc 123@456")))
    }
}
