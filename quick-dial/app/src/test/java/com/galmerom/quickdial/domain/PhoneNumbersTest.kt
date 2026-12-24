package com.galmerom.quickdial.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumbersTest {
    @Test
    fun whatsAppDigits_nationalAndInternationalFormsCollapse() {
        assertEquals("972501234567", whatsAppDigits("050-123-4567"))
        assertEquals("972501234567", whatsAppDigits("+972 50 123 4567"))
        assertEquals("972501234567", whatsAppDigits("00972501234567"))
        assertEquals("972501234567", whatsAppDigits("(050) 123.4567"))
        assertEquals("972501234567", whatsAppDigits("972501234567@s.whatsapp.net"))
    }

    @Test
    fun whatsAppDigits_trunkZeroAfterCountryCode_collapses() {
        assertEquals("972501234567", whatsAppDigits("9720501234567"))
        assertEquals("972501234567", whatsAppDigits("+972 (0)50-123-4567"))
    }

    @Test
    fun whatsAppDigits_directionalMarksStripped() {
        assertEquals("972501234567", whatsAppDigits("\u200e+972-50-123-4567\u200f"))
        assertEquals("972501234567", whatsAppDigits("\u202a050 123 4567\u202c"))
        assertEquals("972501234567", whatsAppDigits("\u202b050-123-4567\u202e"))
        assertEquals("972501234567", whatsAppDigits("\u202d050-123-4567\u202c"))
        assertEquals("972501234567", whatsAppDigits("\u2066050-123-4567\u2069"))
        assertEquals("972501234567", whatsAppDigits("050\u200e-123\u200f-4567"))
    }

    @Test
    fun stripDirectionalMarks_removesOnlyMarks() {
        assertEquals("+972-50", stripDirectionalMarks("\u200e+972\u202a-50\u2069"))
        assertEquals("050 123", stripDirectionalMarks("050 123"))
        assertEquals("", stripDirectionalMarks("\u200e\u200f\u202a\u2066"))
    }

    @Test
    fun whatsAppDigits_rejectsEmptyShortAndCountryOnly() {
        assertNull(whatsAppDigits(""))
        assertNull(whatsAppDigits("   "))
        assertNull(whatsAppDigits("abc"))
        assertNull(whatsAppDigits("972"))
        assertNull(whatsAppDigits("+972"))
        assertNull(whatsAppDigits("050"))
        assertNull(whatsAppDigits("123"))
    }

    @Test
    fun whatsAppDigits_lengthBounds() {
        assertEquals("972501234567890", whatsAppDigits("972501234567890"))
        assertNull(whatsAppDigits("9725012345678901"))
    }

    @Test
    fun data1_jidAndPlainNumberAccepted() {
        assertEquals("972501234567", whatsAppDigitsFromData1("972501234567@s.whatsapp.net"))
        assertEquals(
            "972501234567",
            whatsAppDigitsFromData1("\u200e972501234567@s.whatsapp.net\u200f"),
        )
        assertEquals("972501234567", whatsAppDigitsFromData1(" 972501234567@s.whatsapp.net "))
        assertEquals("972501234567", whatsAppDigitsFromData1("+972-50-123-4567"))
        assertEquals("972501234567", whatsAppDigitsFromData1("050-123-4567"))
    }

    @Test
    fun data1_nameEmptyAndGarbageRejected() {
        assertNull(whatsAppDigitsFromData1(null))
        assertNull(whatsAppDigitsFromData1(""))
        assertNull(whatsAppDigitsFromData1("   "))
        assertNull(whatsAppDigitsFromData1("דנה כהן"))
        assertNull(whatsAppDigitsFromData1("Dana 0501234567"))
        assertNull(whatsAppDigitsFromData1("050-abc"))
        assertNull(whatsAppDigitsFromData1("dana@s.whatsapp.net"))
        assertNull(whatsAppDigitsFromData1("@s.whatsapp.net"))
    }

    @Test
    fun data1_wrongDomainRejected() {
        assertNull(whatsAppDigitsFromData1("972501234567@lid"))
        assertNull(whatsAppDigitsFromData1("120207123456789@g.us"))
        assertNull(whatsAppDigitsFromData1("972501234567@c.us"))
    }
}
