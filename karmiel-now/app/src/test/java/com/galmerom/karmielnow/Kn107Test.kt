package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.UserRole
import com.galmerom.karmielnow.domain.buildDoctorWatchFields
import com.galmerom.karmielnow.domain.buildMedicineWatchFields
import com.galmerom.karmielnow.domain.canSeeDeals
import com.galmerom.karmielnow.domain.formatLastCheckLine
import com.galmerom.karmielnow.domain.resolveRole
import com.galmerom.karmielnow.domain.roleWire
import com.galmerom.karmielnow.ui.homeIconRows as uiHomeIconRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Kn107Test {
    @Test
    fun resolveRoleCoreFamilyRelativeAndNull() {
        assertEquals(UserRole.FAMILY, resolveRole("energy2@gmail.com", null))
        assertEquals(UserRole.FAMILY, resolveRole("other@x.com", "family"))
        assertEquals(UserRole.RELATIVE, resolveRole("cousin@x.com", "relative"))
        assertNull(resolveRole("stranger@x.com", null))
        assertNull(resolveRole("stranger@x.com", "guest"))
    }

    @Test
    fun relativeHomeShowsProtocolsNotDeals() {
        val tiles = uiHomeIconRows(UserRole.RELATIVE).flatten().map { it.screen }
        assertTrue(tiles.contains("info-protocols"))
        assertFalse(tiles.contains("deals"))
        assertFalse(canSeeDeals(UserRole.RELATIVE))
        assertTrue(canSeeDeals(UserRole.FAMILY))
    }

    @Test
    fun doctorWatchDocBuilderRequiresSpecialtyAndInterval() {
        val ok = buildDoctorWatchFields(
            "אורתופדיה",
            "12",
            "",
            "near",
            "both",
            "2026-12-19",
            2,
            false,
            "a@b.com",
            "uid",
            UserRole.FAMILY,
        )
        assertNotNull(ok)
        assertEquals(2, ok!!["intervalHours"])
        assertEquals("doctor", ok["kind"])
        assertEquals("active", ok["status"])
        assertNull(
            buildDoctorWatchFields("", "", "ד״ר כהן", "near", "both", "2026-12-19", 2, false, "a@b.com", "uid", UserRole.FAMILY),
        )
        assertNull(
            buildDoctorWatchFields("אורתופדיה", "", "", "near", "both", "2026-12-19", 7, false, "a@b.com", "uid", UserRole.FAMILY),
        )
    }

    @Test
    fun medicineWatchDocBuilderRequiresQueryAndHours() {
        val ok = buildMedicineWatchFields(
            "נולדיפין",
            "כרמיאל",
            listOf(10, 17),
            false,
            "a@b.com",
            "uid",
            UserRole.RELATIVE,
            "2027-01-01",
        )
        assertNotNull(ok)
        assertEquals(listOf(10, 17), ok!!["hours"])
        assertEquals(roleWire(UserRole.RELATIVE), ok["role"])
        assertNull(buildMedicineWatchFields("", "כרמיאל", listOf(10), false, "a@b.com", "uid", UserRole.FAMILY, "2027-01-01"))
        assertNull(buildMedicineWatchFields("x", "כרמיאל", emptyList(), false, "a@b.com", "uid", UserRole.FAMILY, "2027-01-01"))
    }

    @Test
    fun watchStatusLineFormatting() {
        assertEquals("טרם נבדק", formatLastCheckLine(null, "miss"))
        val line = formatLastCheckLine(1_700_000_000_000L, "miss")
        assertTrue(line.contains("נבדק לאחרונה"))
    }
}