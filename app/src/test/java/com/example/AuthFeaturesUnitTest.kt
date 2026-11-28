package com.example

import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import com.example.security.SecurityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFeaturesUnitTest {

    @Test
    fun `phone normalization and candidate generation bridge local and international formats`() {
        assertEquals("08012345678", Formatters.normalizePhoneForStorage("0801 234-5678"))
        assertEquals("+2348012345678", Formatters.normalizePhoneForStorage(" +234 801 234 5678 "))

        val fromLocal = Formatters.phoneLookupCandidates("08000000001")
        assertTrue(fromLocal.contains("08000000001"))
        assertTrue(fromLocal.contains("+2348000000001"))
        assertTrue(fromLocal.contains("2348000000001"))

        val fromIntl = Formatters.phoneLookupCandidates("+234 800 000 0002")
        assertTrue(fromIntl.contains("+2348000000002"))
        assertTrue(fromIntl.contains("08000000002"))
    }

    @Test
    fun `pin and optional email validation rules work accurately`() {
        assertTrue(Formatters.isValidPin("1234"))
        assertTrue(Formatters.isValidPin("00421"))
        assertTrue(Formatters.isValidPin("987654"))
        assertFalse(Formatters.isValidPin("123"))
        assertFalse(Formatters.isValidPin("1234567"))
        assertFalse(Formatters.isValidPin("12a4"))

        // Existing legacy passwords continue to validate under legacy password rule
        assertTrue(Formatters.isValidLegacyPassword("RoyalMember#2026"))
        assertTrue(Formatters.isValidLegacyPassword("StrongPass1"))
        assertFalse(Formatters.isValidLegacyPassword("weak"))

        // Email is strictly optional
        assertTrue(Formatters.isValidOptionalEmail(""))
        assertTrue(Formatters.isValidOptionalEmail("   "))
        assertTrue(Formatters.isValidOptionalEmail("member@gmail.com"))
        assertFalse(Formatters.isValidOptionalEmail("not-an-email"))
        assertFalse(Formatters.isValidOptionalEmail("bad@noemail.royalmoney.local"))
    }

    @Test
    fun `unprovided email placeholder is unique per phone and hidden from UI display`() {
        val placeholder1 = Formatters.buildUnprovidedEmailPlaceholder("08012345678")
        val placeholder2 = Formatters.buildUnprovidedEmailPlaceholder("+2348098765432")
        assertNotEquals(placeholder1, placeholder2)
        assertTrue(Formatters.isSyntheticNoEmailPlaceholder(placeholder1))
        assertNull(Formatters.displayEmail(placeholder1))
        assertNull(Formatters.displayEmail(""))
        assertEquals("ada@gmail.com", Formatters.displayEmail("ada@gmail.com"))
    }

    @Test
    fun `pbkdf2 hashing securely validates both numeric pins and legacy passwords`() {
        val pinHash = SecurityManager.hashPassword("4829")
        assertTrue(SecurityManager.verifyPassword("4829", pinHash))
        assertFalse(SecurityManager.verifyPassword("4820", pinHash))

        assertTrue(Formatters.isValidPin("123456"))
        val adminPinHash = SecurityManager.hashPassword("123456")
        assertTrue(SecurityManager.verifyPassword("123456", adminPinHash))
        assertFalse(SecurityManager.verifyPassword("123456789", adminPinHash))

        val legacyHash = SecurityManager.hashPassword("RoyalMember#2026")
        assertTrue(SecurityManager.verifyPassword("RoyalMember#2026", legacyHash))
        assertFalse(SecurityManager.verifyPassword("RoyalMember#2025", legacyHash))
    }

    @Test
    fun `desired daily amount enforces minimum of 1000 naira`() {
        assertFalse(Formatters.isValidDesiredAmountKobo(null))
        assertFalse(Formatters.isValidDesiredAmountKobo(0L))
        assertFalse(Formatters.isValidDesiredAmountKobo(Formatters.parseNairaToKobo("999")))
        assertFalse(Formatters.isValidDesiredAmountKobo(99_999L))
        assertTrue(Formatters.isValidDesiredAmountKobo(Formatters.parseNairaToKobo("1000")))
        assertTrue(Formatters.isValidDesiredAmountKobo(Formatters.parseNairaToKobo("2,500")))
    }

    @Test
    fun `streak calculator caps current and longest streak at 31 days`() {
        assertEquals(31, StreakCalculator.MAX_STREAK_DAYS)
        val startIso = "2026-10-01"
        val dates = (0 until 35).map { offset -> Formatters.addDaysIso(startIso, offset) }
        val todayIso = dates.last()

        val summary = StreakCalculator.calculate(
            approvedDates = dates,
            todayIso = todayIso
        )
        assertEquals(31, summary.currentStreak)
        assertEquals(31, summary.longestStreak)
        assertEquals(todayIso, summary.lastApprovedDate)
        assertTrue(summary.contributedToday)
    }

    @Test
    fun `end of month withdrawal bank account number validation accepts 6 to 12 digits`() {
        assertTrue(Formatters.isValidBankAccountNumber("0123456789"))
        assertTrue(Formatters.isValidBankAccountNumber(" 0123456789 "))
        assertTrue(Formatters.isValidBankAccountNumber("123456"))
        assertTrue(Formatters.isValidBankAccountNumber("123456789012"))
        assertFalse(Formatters.isValidBankAccountNumber(""))
        assertFalse(Formatters.isValidBankAccountNumber("12345"))
        assertFalse(Formatters.isValidBankAccountNumber("1234567890123"))
        assertFalse(Formatters.isValidBankAccountNumber("01234ABC89"))
    }
}
