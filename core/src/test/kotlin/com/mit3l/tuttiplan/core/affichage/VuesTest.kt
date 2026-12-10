package com.mit3l.tuttiplan.core.affichage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class VuesTest {

    private fun d(texte: String) = LocalDate.parse(texte)
    private val lundi = DayOfWeek.MONDAY
    private val dimanche = DayOfWeek.SUNDAY

    @Test
    fun `jour - un seul jour`() {
        val p = Vues.plage(Vue.JOUR, d("2027-03-10"), lundi)
        assertEquals(listOf(d("2027-03-10")), p.jours)
    }

    @Test
    fun `semaine - du lundi au dimanche en France, du dimanche au samedi aux Etats-Unis`() {
        val fr = Vues.plage(Vue.SEMAINE, d("2027-03-10"), lundi) // mercredi
        assertEquals(d("2027-03-08") to d("2027-03-14"), fr.premierJour to fr.dernierJour)
        val us = Vues.plage(Vue.SEMAINE, d("2027-03-10"), dimanche)
        assertEquals(d("2027-03-07") to d("2027-03-13"), us.premierJour to us.dernierJour)
        assertEquals(7, fr.jours.size)
    }

    @Test
    fun `semaine - un lundi commence sa propre semaine`() {
        assertEquals(d("2027-03-08"), Vues.plage(Vue.SEMAINE, d("2027-03-08"), lundi).premierJour)
    }

    @Test
    fun `mois - semaines completes autour du mois`() {
        // Mars 2027 : du lundi 1er au mercredi 31.
        val mars = Vues.plage(Vue.MOIS, d("2027-03-15"), lundi)
        assertEquals(d("2027-03-01") to d("2027-04-04"), mars.premierJour to mars.dernierJour)
        assertEquals(35, mars.jours.size)
        // Février 2026 (dimanche 1er -> samedi 28), semaine commencée le dimanche : 4 semaines pile.
        val fevrier = Vues.plage(Vue.MOIS, d("2026-02-10"), dimanche)
        assertEquals(d("2026-02-01") to d("2026-02-28"), fevrier.premierJour to fevrier.dernierJour)
        // Août 2027 (dimanche 1er) en France : 6 semaines.
        assertEquals(42, Vues.plage(Vue.MOIS, d("2027-08-20"), lundi).jours.size)
    }

    @Test
    fun `liste - trente jours a partir de la date`() {
        val p = Vues.plage(Vue.LISTE, d("2027-03-10"), lundi)
        assertEquals(d("2027-04-08"), p.dernierJour)
        assertEquals(30, p.jours.size)
        assertEquals(60, Vues.plage(Vue.LISTE, d("2027-03-10"), lundi, joursListe = 60).jours.size)
        assertEquals(366, Vues.plage(Vue.LISTE, d("2027-03-10"), lundi, joursListe = 10_000).jours.size)
    }

    @Test
    fun `precedent et suivant`() {
        assertEquals(d("2027-03-11"), Vues.deplacer(Vue.JOUR, d("2027-03-10"), 1))
        assertEquals(d("2027-03-03"), Vues.deplacer(Vue.SEMAINE, d("2027-03-10"), -1))
        assertEquals(d("2027-02-28"), Vues.deplacer(Vue.MOIS, d("2027-01-31"), 1))
        assertEquals(d("2027-04-09"), Vues.deplacer(Vue.LISTE, d("2027-03-10"), 1))
    }

    @Test
    fun `periode - minuit a minuit dans le fuseau de l'appareil, journee de 23 h au changement d'heure`() {
        val paris = ZoneId.of("Europe/Paris")
        val p = Vues.plage(Vue.JOUR, d("2027-03-28"), lundi).periode(paris)
        assertEquals(Duration.ofHours(23), Duration.between(p.debut, p.fin))
        assertEquals(d("2027-03-28").atStartOfDay(paris).toInstant(), p.debut)
    }
}
