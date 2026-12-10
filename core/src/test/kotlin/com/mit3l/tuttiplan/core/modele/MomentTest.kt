package com.mit3l.tuttiplan.core.modele

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId

class MomentTest {

    @Test
    fun `l'heure locale est gardee, l'instant UTC change avec l'heure d'ete`() {
        val hiver = Moment.horaire("2027-03-23T19:00", "Europe/Paris")
        val ete = Moment.horaire("2027-03-30T19:00", "Europe/Paris")
        assertEquals(Instant.parse("2027-03-23T18:00:00Z"), hiver.versInstant(ZoneId.of("UTC")))
        assertEquals(Instant.parse("2027-03-30T17:00:00Z"), ete.versInstant(ZoneId.of("UTC")))
    }

    @Test
    fun `heure inexistante (saut de l'heure d'ete) decalee vers l'avant`() {
        val m = Moment.horaire("2027-03-28T02:30", "Europe/Paris")
        assertEquals("2027-03-28T03:30+02:00[Europe/Paris]", m.dateHeure.toString())
    }

    @Test
    fun `heure en double (passage a l'heure d'hiver) - la premiere est retenue`() {
        val m = Moment.horaire("2027-10-31T02:30", "Europe/Paris")
        assertEquals(Instant.parse("2027-10-31T00:30:00Z"), m.versInstant(ZoneId.of("UTC")))
    }

    @Test
    fun `journee entiere - commence a minuit dans le fuseau de l'appareil`() {
        val jour = Moment.jour("2027-03-12")
        assertEquals(Instant.parse("2027-03-11T23:00:00Z"), jour.versInstant(ZoneId.of("Europe/Paris")))
        assertEquals(Instant.parse("2027-03-12T05:00:00Z"), jour.versInstant(ZoneId.of("America/New_York")))
    }

    @Test
    fun `tri chronologique entre fuseaux differents`() {
        val tokyo = Moment.horaire("2027-03-12T09:00", "Asia/Tokyo") // 00:00 UTC
        val paris = Moment.horaire("2027-03-12T08:00", "Europe/Paris") // 07:00 UTC
        assertTrue(tokyo < paris)
        assertEquals(listOf(tokyo, paris), listOf(paris, tokyo).sorted())
    }
}
