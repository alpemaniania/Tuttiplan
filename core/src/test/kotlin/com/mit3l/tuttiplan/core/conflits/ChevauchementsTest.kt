package com.mit3l.tuttiplan.core.conflits

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.Periode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class ChevauchementsTest {

    private val paris = ZoneId.of("Europe/Paris")

    private fun occ(
        titre: String,
        debut: Moment,
        fin: Moment,
        statut: StatutEvenement = StatutEvenement.CONFIRME,
    ): Occurrence {
        val e = Evenement(
            id = UUID.randomUUID(),
            calendrierId = UUID.randomUUID(),
            uid = "$titre@tuttiplan",
            titre = titre,
            debut = debut,
            fin = fin,
            statut = statut,
        )
        return Occurrence(e, debut, fin, debut)
    }

    private fun h(heure: String) = Moment.horaire(heure, "Europe/Paris")

    private fun paires(vararg o: Occurrence, options: Chevauchements.Options = Chevauchements.Options()) =
        Chevauchements.detecter(o.toList(), paris, options).map { it.premiere.evenement.titre to it.seconde.evenement.titre }

    @Test
    fun `deux evenements en meme temps - chevauchement et duree commune`() {
        val r = Chevauchements.detecter(
            listOf(
                occ("Réunion", h("2027-05-10T09:00"), h("2027-05-10T11:00")),
                occ("Dentiste", h("2027-05-10T10:30"), h("2027-05-10T11:30")),
            ),
            paris,
        )
        assertEquals(1, r.size)
        assertEquals("Réunion", r[0].premiere.evenement.titre)
        assertEquals(Duration.ofMinutes(30), r[0].duree)
    }

    @Test
    fun `evenements qui se touchent - pas de chevauchement`() {
        assertEquals(
            emptyList<Pair<String, String>>(),
            paires(occ("A", h("2027-05-10T09:00"), h("2027-05-10T10:00")), occ("B", h("2027-05-10T10:00"), h("2027-05-10T11:00"))),
        )
    }

    @Test
    fun `evenement contenu dans un autre`() {
        val r = Chevauchements.detecter(
            listOf(
                occ("Journée de travail", h("2027-05-10T09:00"), h("2027-05-10T18:00")),
                occ("Appel", h("2027-05-10T14:00"), h("2027-05-10T14:15")),
            ),
            paris,
        )
        assertEquals(Duration.ofMinutes(15), r.single().duree)
    }

    @Test
    fun `trois evenements simultanes - trois paires, dans l'ordre`() {
        assertEquals(
            listOf("A" to "B", "A" to "C", "B" to "C"),
            paires(
                occ("C", h("2027-05-10T10:00"), h("2027-05-10T10:30")),
                occ("A", h("2027-05-10T09:00"), h("2027-05-10T12:00")),
                occ("B", h("2027-05-10T09:30"), h("2027-05-10T11:00")),
            ),
        )
    }

    @Test
    fun `annule, duree nulle et journee entiere ignores par defaut`() {
        val reunion = occ("Réunion", h("2027-05-10T09:00"), h("2027-05-10T11:00"))
        assertEquals(
            emptyList<Pair<String, String>>(),
            paires(
                reunion,
                occ("Annulé", h("2027-05-10T09:30"), h("2027-05-10T10:00"), StatutEvenement.ANNULE),
                occ("Rappel", h("2027-05-10T10:00"), h("2027-05-10T10:00")),
                occ("Anniversaire", Moment.jour("2027-05-10"), Moment.jour("2027-05-11")),
            ),
        )
    }

    @Test
    fun `options - journees entieres comptees, provisoires exclus`() {
        val reunion = occ("Réunion", h("2027-05-10T09:00"), h("2027-05-10T11:00"))
        val conges = occ("Congés", Moment.jour("2027-05-10"), Moment.jour("2027-05-12"))
        val peutEtre = occ("Peut-être", h("2027-05-10T10:00"), h("2027-05-10T12:00"), StatutEvenement.PROVISOIRE)
        val options = Chevauchements.Options(journeesEntieres = true, provisoires = false)
        assertEquals(listOf("Congés" to "Réunion"), paires(reunion, conges, peutEtre, options = options))
    }

    @Test
    fun `fuseaux differents compares en temps reel`() {
        // 9 h à New York = 15 h à Paris.
        val visio = occ("Visio New York", Moment.horaire("2027-05-10T09:00", "America/New_York"), Moment.horaire("2027-05-10T10:00", "America/New_York"))
        val sport = occ("Sport", h("2027-05-10T15:30"), h("2027-05-10T16:30"))
        assertEquals(listOf("Visio New York" to "Sport"), paires(visio, sport))
    }

    @Test
    fun `avec les occurrences d'une serie - un conflit par semaine`() {
        val serie = Evenement(
            id = UUID.randomUUID(), calendrierId = UUID.randomUUID(), uid = "cours", titre = "Cours",
            debut = h("2027-09-06T18:00"), fin = h("2027-09-06T20:00"), recurrence = Recurrence("FREQ=WEEKLY;BYDAY=MO"),
        )
        val match = Evenement(
            id = UUID.randomUUID(), calendrierId = UUID.randomUUID(), uid = "match", titre = "Match",
            debut = h("2027-09-13T19:00"), fin = h("2027-09-13T21:00"),
        )
        val periode = Periode(
            LocalDateTime.parse("2027-09-01T00:00").atZone(paris).toInstant(),
            LocalDateTime.parse("2027-10-01T00:00").atZone(paris).toInstant(),
        )
        val occurrences = Occurrences.calculer(listOf(serie, match), periode, paris).occurrences
        val conflits = Chevauchements.detecter(occurrences, paris)
        assertEquals(1, conflits.size)
        assertEquals(h("2027-09-13T18:00"), conflits.single().premiere.debut)
    }

    @Test
    fun `une annee chargee reste rapide`() {
        // 2 000 événements d'une heure, un toutes les 30 minutes : chacun chevauche le suivant.
        val debut = LocalDateTime.parse("2027-01-01T00:00")
        val liste = (0 until 2_000).map { i ->
            val d = debut.plusMinutes(30L * i)
            occ("E$i", Moment.Horaire(d, paris), Moment.Horaire(d.plusHours(1), paris))
        }
        val t0 = System.nanoTime()
        val r = Chevauchements.detecter(liste, paris)
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 2_000, "détection trop lente")
        assertEquals(1_999, r.size)
    }
}
