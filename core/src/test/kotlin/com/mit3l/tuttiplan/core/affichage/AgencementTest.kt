package com.mit3l.tuttiplan.core.affichage

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class AgencementTest {

    private val paris = ZoneId.of("Europe/Paris")
    private fun d(texte: String) = LocalDate.parse(texte)
    private fun jours(du: String, au: String) = generateSequence(d(du)) { it.plusDays(1) }.takeWhile { !it.isAfter(d(au)) }.toList()

    private fun occ(titre: String, debut: Moment, fin: Moment): Occurrence {
        val e = Evenement(UUID.randomUUID(), UUID(0, 1), "$titre@test", titre, debut, fin)
        return Occurrence(e, debut, fin, debut)
    }

    private fun h(heure: String, fuseau: String = "Europe/Paris") = Moment.horaire(heure, fuseau)
    private fun j(date: String) = Moment.jour(date)

    private fun titresParJour(occurrences: List<Occurrence>, du: String = "2027-03-08", au: String = "2027-03-14") =
        Agencement.parJour(occurrences, jours(du, au), paris).mapKeys { it.key.dayOfMonth }.mapValues { (_, l) -> l.map { it.evenement.titre } }.filterValues { it.isNotEmpty() }

    @Test
    fun `journee entiere sur plusieurs jours - presente chaque jour, fin exclue`() {
        assertEquals(
            mapOf(10 to listOf("Vacances"), 11 to listOf("Vacances"), 12 to listOf("Vacances")),
            titresParJour(listOf(occ("Vacances", j("2027-03-10"), j("2027-03-13")))),
        )
    }

    @Test
    fun `soiree qui finit apres minuit - deux jours, qui finit a minuit pile - un seul`() {
        assertEquals(
            mapOf(12 to listOf("Fête", "Concert"), 13 to listOf("Fête")),
            titresParJour(
                listOf(
                    occ("Fête", h("2027-03-12T22:00"), h("2027-03-13T03:00")),
                    occ("Concert", h("2027-03-12T22:30"), h("2027-03-13T00:00")),
                ),
            ),
        )
    }

    @Test
    fun `duree nulle - le jour du debut, meme a minuit`() {
        assertEquals(mapOf(11 to listOf("Rappel")), titresParJour(listOf(occ("Rappel", h("2027-03-11T00:00"), h("2027-03-11T00:00")))))
    }

    @Test
    fun `ordre - journees entieres puis par heure puis par titre`() {
        val liste = listOf(
            occ("B", h("2027-03-10T09:00"), h("2027-03-10T10:00")),
            occ("Anniversaire", j("2027-03-10"), j("2027-03-11")),
            occ("A", h("2027-03-10T09:00"), h("2027-03-10T09:30")),
            occ("Tôt", h("2027-03-10T07:00"), h("2027-03-10T08:00")),
        )
        assertEquals(mapOf(10 to listOf("Anniversaire", "Tôt", "A", "B")), titresParJour(liste))
    }

    @Test
    fun `fuseau de l'appareil - un evenement a New York tombe le lendemain a Paris`() {
        // 21 h à New York le 10 mars = 2 h du matin le 11 à Paris.
        assertEquals(
            mapOf(11 to listOf("Appel")),
            titresParJour(listOf(occ("Appel", h("2027-03-10T21:00", "America/New_York"), h("2027-03-10T21:30", "America/New_York")))),
        )
    }

    @Test
    fun `jours sans evenement presents et hors plage ignores`() {
        val r = Agencement.parJour(listOf(occ("Long", j("2027-03-01"), j("2027-03-31"))), jours("2027-03-08", "2027-03-09"), paris)
        assertEquals(setOf(d("2027-03-08"), d("2027-03-09")), r.keys)
        assertEquals(1, r.getValue(d("2027-03-08")).size)
        assertEquals(emptyList<Occurrence>(), Agencement.parJour(emptyList(), jours("2027-03-08", "2027-03-08"), paris).getValue(d("2027-03-08")))
    }

    @Test
    fun `continue depuis la veille`() {
        val fete = occ("Fête", h("2027-03-12T22:00"), h("2027-03-13T03:00"))
        assertFalse(Agencement.continueDepuisLaVeille(fete, d("2027-03-12"), paris))
        assertTrue(Agencement.continueDepuisLaVeille(fete, d("2027-03-13"), paris))
    }
}
