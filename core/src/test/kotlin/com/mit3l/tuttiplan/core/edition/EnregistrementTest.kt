package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

class EnregistrementTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val perso = UUID(0, 1)
    private val maintenant = Instant.parse("2027-03-10T09:20:00Z")
    private val idNouveau = UUID(9, 9)
    private fun h(texte: String) = Moment.horaire(texte, "Europe/Paris")

    private fun enregistrer(b: Brouillon, cible: Cible, portee: Portee? = null) =
        Enregistrement.enregistrer(b, cible, portee, maintenant, nouvelId = { idNouveau }, nouvelUid = { "nouveau@test" })

    @Test
    fun `nouvel evenement - un seul, version 1, champs du formulaire`() {
        val b = Brouillon.nouveau(LocalDate.parse("2027-03-12"), LocalTime.of(14, 0), perso, ZonedDateTime.ofInstant(maintenant, paris))
            .copy(titre = " Dentiste ", lieu = "Auxerre", categorie = Categorie.SANTE, repetition = Repetition.Reguliere(Frequence.ANNUELLE))
        val e = enregistrer(b, Cible.Nouvel).single()
        assertEquals(idNouveau, e.id)
        assertEquals("nouveau@test", e.uid)
        assertEquals("Dentiste", e.titre)
        assertEquals(h("2027-03-12T14:00") to h("2027-03-12T15:00"), e.debut to e.fin)
        assertEquals(Categorie.SANTE, e.categorie)
        assertEquals(Recurrence("FREQ=YEARLY"), e.recurrence)
        assertEquals(1L to maintenant, e.version to e.modifieLe)
        assertEquals(emptyList<Portee>(), Enregistrement.portees(Cible.Nouvel, b))
    }

    private val dentiste = Evenement(UUID(1, 1), perso, "dentiste@test", "Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30"), version = 3)

    private fun brouillonDe(e: Evenement, serie: Evenement? = null, occurrence: Occurrence = Occurrence(e, e.debut, e.fin, e.debut)) =
        Brouillon.depuis(occurrence, serie, paris)

    @Test
    fun `evenement simple - modifie sur place, version augmentee, pas de question`() {
        val cible = Cible.Simple(dentiste)
        val b = brouillonDe(dentiste).copy(titre = "Orthodontiste")
        assertEquals(emptyList<Portee>(), Enregistrement.portees(cible, b))
        val e = enregistrer(b, cible).single()
        assertEquals(dentiste.id to "Orthodontiste", e.id to e.titre)
        assertEquals(4L, e.version)
    }

    @Test
    fun `evenement simple qui se met a repeter - devient une serie`() {
        val b = brouillonDe(dentiste).copy(repetition = Repetition.Reguliere(Frequence.MENSUELLE, fin = FinRepetition.Apres(6)))
        assertEquals(Recurrence("FREQ=MONTHLY;COUNT=6"), enregistrer(b, Cible.Simple(dentiste)).single().recurrence)
    }

    private val serie = Evenement(
        UUID(2, 1), perso, "repet@test", "Répétition", h("2027-03-02T19:00"), h("2027-03-02T21:00"),
        recurrence = Recurrence("FREQ=WEEKLY;BYDAY=TU"),
    )
    private val mardi9 = Occurrence(serie, h("2027-03-09T19:00"), h("2027-03-09T21:00"), h("2027-03-09T19:00"))
    private val dansSerie = Cible.DansUneSerie(serie, emptyList(), mardi9)

    @Test
    fun `occurrence de serie - trois choix, deux si la repetition change`() {
        val b = brouillonDe(serie, serie, mardi9)
        assertEquals(Portee.entries, Enregistrement.portees(dansSerie, b))
        assertEquals(Portee.entries, Enregistrement.portees(dansSerie))
        assertEquals(
            listOf(Portee.CETTE_ET_LES_SUIVANTES, Portee.TOUTE_LA_SERIE),
            Enregistrement.portees(dansSerie, b.copy(repetition = Repetition.Aucune)),
        )
    }

    @Test
    fun `cette occurrence - une occurrence modifiee a part, la serie ne change pas`() {
        val b = brouillonDe(serie, serie, mardi9).copy(titre = "Répétition générale")
        val e = enregistrer(b, dansSerie, Portee.CETTE_OCCURRENCE).single()
        assertEquals("repet@test", e.uid)
        assertEquals(h("2027-03-09T19:00"), e.recurrenceId)
        assertEquals("Répétition générale", e.titre)
        assertEquals(null, e.recurrence)
    }

    @Test
    fun `toute la serie - le titre change partout, la regle reste`() {
        val b = brouillonDe(serie, serie, mardi9).copy(titre = "Chorale")
        val e = enregistrer(b, dansSerie, Portee.TOUTE_LA_SERIE).single()
        assertEquals(serie.id to "Chorale", e.id to e.titre)
        assertEquals(serie.recurrence, e.recurrence)
        assertEquals(serie.debut, e.debut)
    }

    @Test
    fun `celle-ci et les suivantes avec une nouvelle repetition - serie coupee, nouvelle serie`() {
        val b = brouillonDe(serie, serie, mardi9).copy(repetition = Repetition.Reguliere(Frequence.QUOTIDIENNE))
        val (ancienne, suite) = enregistrer(b, dansSerie, Portee.CETTE_ET_LES_SUIVANTES)
        assertTrue(ancienne.recurrence!!.rrule.contains("UNTIL"), ancienne.recurrence!!.rrule)
        assertEquals("nouveau@test", suite.uid)
        assertEquals(Recurrence("FREQ=DAILY"), suite.recurrence)
        assertEquals(h("2027-03-09T19:00"), suite.debut)
    }

    @Test
    fun `occurrence deja modifiee - son formulaire part de ses valeurs`() {
        val exception = serie.copy(
            id = UUID(2, 2), titre = "Répétition décalée", debut = h("2027-03-09T20:00"), fin = h("2027-03-09T22:00"),
            recurrence = null, recurrenceId = h("2027-03-09T19:00"),
        )
        val occurrence = Occurrence(exception, exception.debut, exception.fin, h("2027-03-09T19:00"))
        val cible = Cible.DansUneSerie(serie, listOf(exception), occurrence)
        val b = Brouillon.depuis(occurrence, serie, paris)
        assertEquals("Répétition décalée", b.titre)
        assertEquals(Repetition.Reguliere(Frequence.HEBDOMADAIRE, 1, setOf(java.time.DayOfWeek.TUESDAY)), b.repetition)
        val e = enregistrer(b.copy(lieu = "Salle 2"), cible, Portee.CETTE_OCCURRENCE).single()
        assertEquals(exception.id to "Salle 2", e.id to e.lieu)
        assertEquals(h("2027-03-09T20:00"), e.debut)
    }

    @Test
    fun `refus - brouillon invalide, portee manquante ou impossible`() {
        assertThrows<IllegalArgumentException> { enregistrer(brouillonDe(dentiste).copy(titre = ""), Cible.Simple(dentiste)) }
        val b = brouillonDe(serie, serie, mardi9)
        assertThrows<IllegalArgumentException> { enregistrer(b, dansSerie, null) }
        assertThrows<IllegalArgumentException> { enregistrer(b.copy(repetition = Repetition.Aucune), dansSerie, Portee.CETTE_OCCURRENCE) }
    }

    @Test
    fun `supprimer - evenement simple marque supprime, occurrence de serie exclue`() {
        val e = Enregistrement.supprimer(Cible.Simple(dentiste), null, maintenant).single()
        assertTrue(e.supprime)
        assertEquals(4L, e.version)

        val s = Enregistrement.supprimer(dansSerie, Portee.CETTE_OCCURRENCE, maintenant).single()
        assertEquals(setOf(h("2027-03-09T19:00")), s.recurrence!!.exdates)
        assertEquals(emptyList<Evenement>(), Enregistrement.supprimer(Cible.Nouvel, null, maintenant))
    }
}
