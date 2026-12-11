package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

class BrouillonTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val perso = UUID(0, 1)
    private fun d(texte: String) = LocalDate.parse(texte)
    private fun t(texte: String) = LocalTime.parse(texte)

    /** Mercredi 10 mars 2027, 10 h 20 à Paris. */
    private val maintenant = ZonedDateTime.of(2027, 3, 10, 10, 20, 0, 0, paris)

    private fun nouveau(date: String = "2027-03-10", heure: String? = null) =
        Brouillon.nouveau(d(date), heure?.let(::t), perso, maintenant).copy(titre = "Dentiste")

    @Test
    fun `nouveau aujourd'hui - heure pleine suivante, une heure, rappel 30 min`() {
        val b = nouveau()
        assertEquals(listOf(d("2027-03-10"), t("11:00"), d("2027-03-10"), t("12:00")), listOf(b.dateDebut, b.heureDebut, b.dateFin, b.heureFin))
        assertEquals(paris, b.fuseau)
        assertEquals(setOf(Rappel.PAR_DEFAUT_HORAIRE), b.rappels)
        assertFalse(b.journeeEntiere)
    }

    @Test
    fun `nouveau un autre jour - 9 h, ou l'heure touchee dans la grille`() {
        assertEquals(t("09:00"), nouveau("2027-03-12").heureDebut)
        val b = nouveau("2027-03-12", "14:00")
        assertEquals(t("14:00") to t("15:00"), b.heureDebut to b.heureFin)
    }

    @Test
    fun `nouveau a 23 h 30 - 23 h jusqu'a minuit`() {
        val b = Brouillon.nouveau(d("2027-03-10"), null, perso, maintenant.withHour(23).withMinute(30))
        assertEquals(listOf(t("23:00"), d("2027-03-11"), t("00:00")), listOf(b.heureDebut, b.dateFin, b.heureFin))
    }

    @Test
    fun `changer le debut - la fin suit et la duree reste`() {
        val b = nouveau().avecFin(d("2027-03-10"), t("13:30")).avecDebut(d("2027-03-12"), t("22:00"))
        assertEquals(d("2027-03-13") to t("00:30"), b.dateFin to b.heureFin)
    }

    @Test
    fun `changer le jour du debut - la repetition chaque mercredi devient chaque vendredi`() {
        val hebdo = Repetition.Reguliere(Frequence.HEBDOMADAIRE, jours = setOf(DayOfWeek.WEDNESDAY))
        assertEquals(setOf(DayOfWeek.FRIDAY), (nouveau().copy(repetition = hebdo).avecDebut(d("2027-03-12")).repetition as Repetition.Reguliere).jours)
        // Jours choisis à la main : on n'y touche pas.
        val choisis = hebdo.copy(jours = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals(choisis, nouveau().copy(repetition = choisis).avecDebut(d("2027-03-12")).repetition)
    }

    @Test
    fun `journee entiere - le rappel par defaut suit, un rappel choisi reste`() {
        val b = nouveau().avecJourneeEntiere(true)
        assertTrue(b.journeeEntiere)
        assertEquals(setOf(Rappel.PAR_DEFAUT_JOURNEE), b.rappels)
        assertEquals(setOf(Rappel.PAR_DEFAUT_HORAIRE), b.avecJourneeEntiere(false).rappels)
        val choisi = setOf(Rappel(Duration.ofHours(2)))
        assertEquals(choisi, nouveau().copy(rappels = choisi).avecJourneeEntiere(true).rappels)
    }

    @Test
    fun `journee entiere - fin incluse dans le formulaire, exclue dans le modele`() {
        val b = nouveau().avecJourneeEntiere(true).avecFin(d("2027-03-12"))
        assertEquals(Moment.jour("2027-03-10"), b.debut)
        assertEquals(Moment.jour("2027-03-13"), b.fin)
    }

    @Test
    fun `erreurs - titre vide, fin avant debut, repetition mal reglee`() {
        assertEquals(emptySet<ErreurValidation>(), nouveau().erreurs())
        assertEquals(setOf(ErreurValidation.TITRE_VIDE), nouveau().copy(titre = "   ").erreurs())
        assertEquals(setOf(ErreurValidation.FIN_AVANT_DEBUT), nouveau().avecFin(d("2027-03-10"), t("10:59")).erreurs())
        assertEquals(setOf(ErreurValidation.FIN_AVANT_DEBUT), nouveau().avecJourneeEntiere(true).avecFin(d("2027-03-09")).erreurs())
        // Même jour, journée entière : valable (un seul jour).
        assertEquals(emptySet<ErreurValidation>(), nouveau().avecJourneeEntiere(true).avecFin(d("2027-03-10")).erreurs())
        assertEquals(
            setOf(ErreurValidation.AUCUN_JOUR_DE_REPETITION),
            nouveau().copy(repetition = Repetition.Reguliere(Frequence.HEBDOMADAIRE)).erreurs(),
        )
        assertEquals(
            setOf(ErreurValidation.FIN_REPETITION_AVANT_DEBUT),
            nouveau().copy(repetition = Repetition.Reguliere(Frequence.QUOTIDIENNE, fin = FinRepetition.Le(d("2027-03-09")))).erreurs(),
        )
        assertEquals(setOf(ErreurValidation.TITRE_TROP_LONG), nouveau().copy(titre = "x".repeat(Evenement.TITRE_MAX + 1)).erreurs())
    }

    @Test
    fun `passage a l'heure d'ete - 1 h 30 a 3 h 30 est valable et ne dure qu'une heure`() {
        val b = nouveau().copy(dateDebut = d("2027-03-28"), heureDebut = t("01:30"), dateFin = d("2027-03-28"), heureFin = t("03:30"))
        assertEquals(emptySet<ErreurValidation>(), b.erreurs())
        val e = b.appliquerA(serie)
        assertEquals(Duration.ofHours(1), Duration.between((e.debut as Moment.Horaire).dateHeure, (e.fin as Moment.Horaire).dateHeure))
    }

    private val serie = Evenement(
        id = UUID(1, 1), calendrierId = perso, uid = "repet@test", titre = "Répétition",
        debut = Moment.horaire("2027-03-02T19:00", "Europe/Paris"), fin = Moment.horaire("2027-03-02T21:00", "Europe/Paris"),
        lieu = "Auxerre",
        recurrence = Recurrence("FREQ=WEEKLY;BYDAY=TU", exdates = setOf(Moment.horaire("2027-03-16T19:00", "Europe/Paris"))),
    )

    private fun occurrence(e: Evenement, debut: String, fin: String, origine: String = debut) = Occurrence(
        e,
        Moment.horaire(debut, "Europe/Paris"),
        Moment.horaire(fin, "Europe/Paris"),
        Moment.horaire(origine, "Europe/Paris"),
    )

    @Test
    fun `depuis une occurrence de serie - ses horaires, la repetition de la serie`() {
        val b = Brouillon.depuis(occurrence(serie, "2027-03-09T19:00", "2027-03-09T21:00"), serie, paris)
        assertEquals(listOf(d("2027-03-09"), t("19:00"), d("2027-03-09"), t("21:00")), listOf(b.dateDebut, b.heureDebut, b.dateFin, b.heureFin))
        assertEquals("Auxerre", b.lieu)
        assertEquals(Repetition.Reguliere(Frequence.HEBDOMADAIRE, 1, setOf(DayOfWeek.TUESDAY)), b.repetition)
        assertFalse(b.repetitionChangee)
        // Répétition intacte : la règle d'origine est gardée avec ses dates supprimées.
        assertSame(serie.recurrence, b.recurrence())
        // Répétition changée : nouvelle règle.
        val quotidien = b.copy(repetition = Repetition.Reguliere(Frequence.QUOTIDIENNE))
        assertTrue(quotidien.repetitionChangee)
        assertEquals(Recurrence("FREQ=DAILY"), quotidien.recurrence())
        assertEquals(null, b.copy(repetition = Repetition.Aucune).recurrence())
    }

    @Test
    fun `depuis un evenement a New York - montre dans son fuseau`() {
        val ny = Evenement(
            UUID(1, 2), perso, "ny@test", "Réunion",
            Moment.horaire("2027-03-10T10:00", "America/New_York"), Moment.horaire("2027-03-10T17:00", "Europe/Paris"),
        )
        val b = Brouillon.depuis(Occurrence(ny, ny.debut, ny.fin, ny.debut), null, paris)
        assertEquals(ZoneId.of("America/New_York"), b.fuseau)
        // 17 h à Paris = 11 h à New York.
        assertEquals(t("10:00") to t("11:00"), b.heureDebut to b.heureFin)
    }

    @Test
    fun `depuis une journee entiere - dernier jour inclus`() {
        val vacances = Evenement(UUID(1, 3), perso, "vac@test", "Vacances", Moment.jour("2027-04-19"), Moment.jour("2027-04-22"))
        val b = Brouillon.depuis(Occurrence(vacances, vacances.debut, vacances.fin, vacances.debut), null, paris)
        assertTrue(b.journeeEntiere)
        assertEquals(d("2027-04-19") to d("2027-04-21"), b.dateDebut to b.dateFin)
        assertEquals(vacances.fin, b.fin)
    }

    @Test
    fun `appliquer - champs nettoyes, vides devenus absents`() {
        val e = nouveau().copy(titre = "  Dentiste ", lieu = "  ", description = " Apporter la carte ").appliquerA(serie)
        assertEquals("Dentiste", e.titre)
        assertEquals(null, e.lieu)
        assertEquals("Apporter la carte", e.description)
    }
}
