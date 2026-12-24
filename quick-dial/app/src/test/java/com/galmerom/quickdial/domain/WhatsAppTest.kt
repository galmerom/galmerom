package com.galmerom.quickdial.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppTest {
    private fun row(id: Long, data1: String?, business: Boolean = false) = WhatsAppRow(
        rowId = id,
        mimeType = if (business) WHATSAPP_BUSINESS_MIME else WHATSAPP_MIME,
        data1 = data1,
    )

    private fun waMe(digits: String, packageName: String?) =
        WhatsAppAttempt.Phone(digits, "https://wa.me/$digits", packageName)

    private fun send(digits: String, packageName: String?) =
        WhatsAppAttempt.Phone(digits, "whatsapp://send?phone=$digits", packageName)

    @Test
    fun data1Jid_preferredOverTileNumber_profileRowLast() {
        val plan = whatsAppPlan(
            rows = listOf(row(1, "972501111111@s.whatsapp.net")),
            tileNumber = "052-765-4321",
        )
        assertEquals(7, plan.attempts.size)
        assertEquals(waMe("972501111111", WHATSAPP_PACKAGE), plan.attempts[0])
        assertEquals(send("972501111111", WHATSAPP_PACKAGE), plan.attempts[1])
        assertEquals(waMe("972501111111", null), plan.attempts[2])
        assertEquals(waMe("972527654321", WHATSAPP_PACKAGE), plan.attempts[3])
        assertEquals(
            WhatsAppAttempt.Profile(
                "content://com.android.contacts/data/1",
                WHATSAPP_MIME,
                WHATSAPP_PACKAGE,
            ),
            plan.attempts.last(),
        )
    }

    @Test
    fun data1NonNumeric_skipped_tileNumberUsed() {
        val plan = whatsAppPlan(
            rows = listOf(row(1, "דנה כהן")),
            tileNumber = "052-765-4321",
        )
        assertEquals(waMe("972527654321", WHATSAPP_PACKAGE), plan.attempts.first())
        assertTrue(plan.attempts.last() is WhatsAppAttempt.Profile)
    }

    @Test
    fun data1EmptyAndGarbage_skipped_contactMobileUsed() {
        val plan = whatsAppPlan(
            rows = listOf(row(1, ""), row(2, "not a jid", business = true)),
            tileNumber = "123",
            contactNumbers = listOf(ContactNumber("054-111-2222", mobile = true)),
        )
        assertEquals(waMe("972541112222", WHATSAPP_PACKAGE), plan.attempts.first())
        val profiles = plan.attempts.filterIsInstance<WhatsAppAttempt.Profile>()
        assertEquals(
            listOf(
                "content://com.android.contacts/data/1",
                "content://com.android.contacts/data/2",
            ),
            profiles.map { it.dataUri },
        )
        assertEquals(profiles, plan.attempts.takeLast(2))
    }

    @Test
    fun multipleRows_deterministicChoice_regardlessOfInputOrder() {
        val rows = listOf(
            row(2, "972502222222@s.whatsapp.net", business = true),
            row(9, "972501111111@s.whatsapp.net"),
            row(3, "972503333333@s.whatsapp.net"),
        )
        val plan = whatsAppPlan(rows, tileNumber = "")
        // Regular rows before Business, then by row id: row 3 wins.
        assertEquals(waMe("972503333333", WHATSAPP_PACKAGE), plan.attempts.first())
        assertEquals(
            listOf(3L, 9L, 2L),
            plan.attempts.filterIsInstance<WhatsAppAttempt.Profile>()
                .map { it.dataUri.substringAfterLast('/').toLong() },
        )
        assertEquals(plan, whatsAppPlan(rows.reversed(), tileNumber = ""))
        assertEquals(plan, whatsAppPlan(rows.shuffled(), tileNumber = ""))
    }

    @Test
    fun businessOnlyRow_businessPackage_phoneRouteStillFirst() {
        val plan = whatsAppPlan(
            rows = listOf(row(7, "972501234567@s.whatsapp.net", business = true)),
            tileNumber = "050-123-4567",
        )
        assertEquals(
            listOf(
                waMe("972501234567", WHATSAPP_BUSINESS_PACKAGE),
                send("972501234567", WHATSAPP_BUSINESS_PACKAGE),
                waMe("972501234567", null),
                WhatsAppAttempt.Profile(
                    "content://com.android.contacts/data/7",
                    WHATSAPP_BUSINESS_MIME,
                    WHATSAPP_BUSINESS_PACKAGE,
                ),
            ),
            plan.attempts,
        )
    }

    @Test
    fun businessOnlyRow_badData1_tileNumberPinnedToBusiness() {
        val plan = whatsAppPlan(
            rows = listOf(row(7, "החנות של דנה", business = true)),
            tileNumber = "050-123-4567",
        )
        assertEquals(waMe("972501234567", WHATSAPP_BUSINESS_PACKAGE), plan.attempts.first())
        assertTrue(plan.attempts.last() is WhatsAppAttempt.Profile)
    }

    @Test
    fun noValidNumberAnywhere_profileRowOnly() {
        val plan = whatsAppPlan(
            rows = listOf(row(5, "דנה")),
            tileNumber = "123",
            contactNumbers = listOf(ContactNumber("abc"), ContactNumber("")),
        )
        assertEquals(
            listOf(
                WhatsAppAttempt.Profile(
                    "content://com.android.contacts/data/5",
                    WHATSAPP_MIME,
                    WHATSAPP_PACKAGE,
                ),
            ),
            plan.attempts,
        )
    }

    @Test
    fun nothingAtAll_emptyPlan() {
        val plan = whatsAppPlan(rows = emptyList(), tileNumber = "")
        assertTrue(plan.isEmpty)
        assertEquals(emptyList<WhatsAppAttempt>(), plan.attempts)
    }

    @Test
    fun noRows_validTile_singleUnpinnedWaMe() {
        val plan = whatsAppPlan(rows = emptyList(), tileNumber = "050-123-4567")
        assertEquals(listOf(waMe("972501234567", null)), plan.attempts)
    }

    @Test
    fun contactNumbers_primaryMobileFirst_thenMobile_thenOther() {
        val plan = whatsAppPlan(
            rows = emptyList(),
            tileNumber = "",
            contactNumbers = listOf(
                ContactNumber("03-1234567"),
                ContactNumber("054-111-2222", mobile = true),
                ContactNumber("050-999-8888", mobile = true, primary = true),
            ),
        )
        assertEquals(
            listOf(
                waMe("972509998888", null),
                waMe("972541112222", null),
                waMe("97231234567", null),
            ),
            plan.attempts,
        )
    }

    @Test
    fun tileNumber_beforeContactNumbers() {
        val plan = whatsAppPlan(
            rows = emptyList(),
            tileNumber = "050-123-4567",
            contactNumbers = listOf(ContactNumber("054-111-2222", mobile = true)),
        )
        assertEquals(
            listOf(waMe("972501234567", null), waMe("972541112222", null)),
            plan.attempts,
        )
    }

    @Test
    fun directionalMarksInTileNumber_cleanedInPlan() {
        val plan = whatsAppPlan(
            rows = emptyList(),
            tileNumber = "\u200f050-123-4567\u202c",
        )
        assertEquals(listOf(waMe("972501234567", null)), plan.attempts)
    }

    @Test
    fun fallback_phoneAttemptsFail_profileRouteTried() {
        val plan = whatsAppPlan(
            rows = listOf(row(4, "972501234567@s.whatsapp.net")),
            tileNumber = "050-123-4567",
        )
        val tried = mutableListOf<WhatsAppAttempt>()
        val started = tryWhatsAppAttempts(plan.attempts) { attempt ->
            tried += attempt
            attempt is WhatsAppAttempt.Profile
        }
        assertTrue(started)
        assertEquals(plan.attempts, tried)
        assertTrue(tried.last() is WhatsAppAttempt.Profile)
    }

    @Test
    fun fallback_profileAttemptFails_phoneRouteTriedNext() {
        val attempts = listOf(
            WhatsAppAttempt.Profile(
                "content://com.android.contacts/data/4",
                WHATSAPP_MIME,
                WHATSAPP_PACKAGE,
            ),
            waMe("972501234567", WHATSAPP_PACKAGE),
        )
        val tried = mutableListOf<WhatsAppAttempt>()
        val started = tryWhatsAppAttempts(attempts) { attempt ->
            tried += attempt
            attempt is WhatsAppAttempt.Phone
        }
        assertTrue(started)
        assertEquals(attempts, tried)
    }

    @Test
    fun fallback_everythingFails_returnsFalse_emptyPlanNeverTries() {
        val plan = whatsAppPlan(
            rows = listOf(row(4, "972501234567@s.whatsapp.net")),
            tileNumber = "050-123-4567",
        )
        val tried = mutableListOf<WhatsAppAttempt>()
        val started = tryWhatsAppAttempts(plan.attempts) { attempt ->
            tried += attempt
            false
        }
        assertFalse(started)
        assertEquals(plan.attempts, tried)

        var calls = 0
        assertFalse(tryWhatsAppAttempts(emptyList()) { calls++; true })
        assertEquals(0, calls)
    }

    @Test
    fun fallback_stopsAtFirstSuccess() {
        val attempts = listOf(
            waMe("972501234567", WHATSAPP_PACKAGE),
            send("972501234567", WHATSAPP_PACKAGE),
            waMe("972501234567", null),
        )
        val tried = mutableListOf<WhatsAppAttempt>()
        val started = tryWhatsAppAttempts(attempts) { attempt ->
            tried += attempt
            tried.size == 2
        }
        assertTrue(started)
        assertEquals(attempts.take(2), tried)
    }
}
