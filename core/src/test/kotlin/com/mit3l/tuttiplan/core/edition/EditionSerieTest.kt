package com.mit3l.tuttiplan.core.edition

import com.mit3l.tuttiplan.core.modele.DonneeInvalide
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import com.mit3l.tuttiplan.core.recurrence.Occurrences
import com.mit3l.tuttiplan.core.recurrence.Periode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class EditionSerieTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val maintenant = Instant.parse("2027-02-20T12:00:00Z")
    private val calendrier = UUID(0, 1)

    private fun h(heure: String) = Moment.horaire(heure, "Europe/Paris")
    private fun j(date: String) = Moment.jour(date)

    /** Base de test : les événements par identifiant, comme la base de l'app. */
    private inner class Base(vararg evenements: Evenement) {
        val parId = evenements.associateBy { it.id }.toMutableMap()

        fun enregistrer(changements: List<Evenement>) = changements.forEach { parId[it.id] = it }

        val actifs get() = parId.values.filterNot { it.supprime }

        fun occurrences(du: String = "2027-03-01", au: String = "2027-05-01"): List<Occurrence> {
            val periode = Periode(LocalDate.parse(du).atStartOfDay(paris).toInstant(), LocalDate.parse(au).atStartOfDay(paris).toInstant())
            return Occurrences.calculer(parId.values.toList(), periode, paris).occurrences
        }

        /** Occurrences lisibles : « 2027-03-02T19:00 Répétition @ Salle A ». */
        fun affichage(du: String = "2027-03-01", au: String = "2027-05-01") = occurrences(du, au).map {
            val quand = when (val d = it.debut) {
                is Moment.Horaire -> d.heureLocale.toString()
                is Moment.Jour -> d.date.toString()
            }
            "$quand ${it.evenement.titre}" + (it.evenement.lieu?.let { l -> " @ $l" } ?: "")
        }

        fun occurrence(debut: String): Occurrence = occurrences("2027-01-01", "2031-01-01").single {
            val d = it.debut
            (d is Moment.Horaire && d.heureLocale == LocalDateTime.parse(debut)) || (d is Moment.Jour && d.date.toString() == debut)
        }

        fun serieDe(o: Occurrence): Evenement = actifs.single { it.uid == o.evenement.uid && it.estSerie }
        fun exceptionsDe(o: Occurrence): List<Evenement> = parId.values.filter { it.uid == o.evenement.uid && it.estException }

        fun modifier(debut: String, portee: Portee, modif: (Evenement) -> Evenement) {
            val o = occurrence(debut)
            // Comme le formulaire : la règle de la série, sans ses dates exclues.
            val regle = serieDe(o).recurrence?.let { Recurrence(it.rrule) }
            val affichee = o.evenement.copy(debut = o.debut, fin = o.fin, recurrence = regle, recurrenceId = null)
            enregistrer(EditionSerie.modifier(serieDe(o), exceptionsDe(o), o, modif(affichee), portee, maintenant))
        }

        fun supprimer(debut: String, portee: Portee) {
            val o = occurrence(debut)
            enregistrer(EditionSerie.supprimer(serieDe(o), exceptionsDe(o), o, portee, maintenant))
        }
    }

    private fun evt(
        debut: Moment,
        fin: Moment,
        rrule: String? = null,
        exdates: Set<Moment> = emptySet(),
        titre: String = "Répétition",
        lieu: String? = "Salle A",
        uid: String = "serie@tuttiplan",
        recurrenceId: Moment? = null,
        version: Long = 1,
    ) = Evenement(
        id = UUID.randomUUID(), calendrierId = calendrier, uid = uid, titre = titre, debut = debut, fin = fin, lieu = lieu,
        recurrence = rrule?.let { Recurrence(it, exdates) }, recurrenceId = recurrenceId, version = version,
        rappels = setOf(Rappel.PAR_DEFAUT_HORAIRE).takeIf { debut is Moment.Horaire }.orEmpty(),
    )

    /** Tous les mardis de mars à 19 h, sauf le 16 ; le 23 déplacé à 20 h au théâtre. */
    private fun repetitions(rrule: String = "FREQ=WEEKLY;BYDAY=TU;UNTIL=20270330T170000Z") = Base(
        evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), rrule, exdates = setOf(h("2027-03-16T19:00")), version = 3),
        evt(h("2027-03-23T20:00"), h("2027-03-23T22:00"), titre = "Répétition générale", lieu = "Théâtre", recurrenceId = h("2027-03-23T19:00")),
    )

    @Test
    fun `point de depart des tests`() {
        assertEquals(
            listOf(
                "2027-03-02T19:00 Répétition @ Salle A",
                "2027-03-09T19:00 Répétition @ Salle A",
                "2027-03-23T20:00 Répétition générale @ Théâtre",
                "2027-03-30T19:00 Répétition @ Salle A",
            ),
            repetitions().affichage(),
        )
    }

    @Nested
    inner class CetteOccurrence {

        @Test
        fun `seule l'occurrence change, rattachee a la serie`() {
            val base = repetitions()
            val serieAvant = base.actifs.single { it.estSerie }
            base.modifier("2027-03-09T19:00", Portee.CETTE_OCCURRENCE) { it.copy(lieu = "Salle B", debut = h("2027-03-09T18:00"), fin = h("2027-03-09T20:00")) }

            assertEquals(
                listOf(
                    "2027-03-02T19:00 Répétition @ Salle A",
                    "2027-03-09T18:00 Répétition @ Salle B",
                    "2027-03-23T20:00 Répétition générale @ Théâtre",
                    "2027-03-30T19:00 Répétition @ Salle A",
                ),
                base.affichage(),
            )
            assertEquals(serieAvant, base.actifs.single { it.estSerie }, "la série n'est pas touchée")
            val nouvelle = base.actifs.single { it.recurrenceId == h("2027-03-09T19:00") }
            assertEquals("serie@tuttiplan", nouvelle.uid)
            assertEquals(1L, nouvelle.version)
            assertEquals(maintenant, nouvelle.modifieLe)
        }

        @Test
        fun `une occurrence deja modifiee est mise a jour, pas dupliquee`() {
            val base = repetitions()
            val exception = base.actifs.single { it.estException }
            base.modifier("2027-03-23T20:00", Portee.CETTE_OCCURRENCE) { it.copy(titre = "Générale") }

            val maj = base.parId.getValue(exception.id)
            assertEquals("Générale", maj.titre)
            assertEquals(2L, maj.version)
            assertEquals(2, base.parId.size)
        }

        @Test
        fun `passer une seule occurrence en journee entiere est refuse`() {
            val e = assertThrows<DonneeInvalide> {
                repetitions().modifier("2027-03-09T19:00", Portee.CETTE_OCCURRENCE) { it.copy(debut = j("2027-03-09"), fin = j("2027-03-10")) }
            }
            assertEquals(ErreurValidation.RECURRENCE_ID_DE_TYPE_DIFFERENT, e.erreur)
        }
    }

    @Nested
    inner class TouteLaSerie {

        @Test
        fun `changer le lieu - toutes les occurrences, y compris celle deja modifiee`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) { it.copy(lieu = "Salle B") }
            assertEquals(
                listOf(
                    "2027-03-02T19:00 Répétition @ Salle B",
                    "2027-03-09T19:00 Répétition @ Salle B",
                    "2027-03-23T20:00 Répétition générale @ Salle B",
                    "2027-03-30T19:00 Répétition @ Salle B",
                ),
                base.affichage(),
            )
            assertEquals(4L, base.actifs.single { it.estSerie }.version)
        }

        @Test
        fun `avancer d'une heure - date exclue, occurrence modifiee et fin de regle suivent`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) { it.copy(debut = h("2027-03-09T18:00"), fin = h("2027-03-09T20:00")) }
            assertEquals(
                listOf(
                    "2027-03-02T18:00 Répétition @ Salle A",
                    "2027-03-09T18:00 Répétition @ Salle A",
                    // le 16 reste exclu ; le 23 garde l'horaire choisi à part
                    "2027-03-23T20:00 Répétition générale @ Théâtre",
                    "2027-03-30T18:00 Répétition @ Salle A",
                ),
                base.affichage(),
            )
            val serie = base.actifs.single { it.estSerie }
            assertEquals(setOf(h("2027-03-16T18:00")), serie.recurrence!!.exdates)
            assertEquals(h("2027-03-23T18:00"), base.actifs.single { it.estException }.recurrenceId)
            assertEquals("FREQ=WEEKLY;BYDAY=TU;UNTIL=20270330T160000Z", serie.recurrence!!.rrule)
        }

        @Test
        fun `retarder d'une heure - la derniere occurrence n'est pas perdue`() {
            val base = repetitions()
            base.modifier("2027-03-02T19:00", Portee.TOUTE_LA_SERIE) { it.copy(debut = h("2027-03-02T20:00"), fin = h("2027-03-02T22:00")) }
            assertEquals("2027-03-30T20:00 Répétition @ Salle A", base.affichage().last())
        }

        @Test
        fun `nouvelle regle - les modifications et exclusions sont oubliees`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) {
                it.copy(debut = h("2027-03-10T19:00"), fin = h("2027-03-10T21:00"), recurrence = Recurrence("FREQ=WEEKLY;BYDAY=WE;COUNT=4"))
            }
            assertEquals(
                listOf("03", "10", "17", "24").map { "2027-03-${it}T19:00 Répétition @ Salle A" },
                base.affichage(),
            )
            assertTrue(base.parId.values.single { it.estException }.supprime)
        }

        @Test
        fun `ne plus repeter - seule l'occurrence modifiee reste`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) { it.copy(recurrence = null) }
            assertEquals(listOf("2027-03-09T19:00 Répétition @ Salle A"), base.affichage())
            assertEquals(1, base.actifs.size)
        }

        @Test
        fun `passer en journee entiere - occurrences modifiees oubliees, dates exclues converties`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) { it.copy(debut = j("2027-03-09"), fin = j("2027-03-10")) }
            assertEquals(listOf("2027-03-02", "2027-03-09", "2027-03-23", "2027-03-30").map { "$it Répétition @ Salle A" }, base.affichage())
            val serie = base.actifs.single()
            assertEquals(setOf(j("2027-03-16")), serie.recurrence!!.exdates)
            assertEquals("FREQ=WEEKLY;BYDAY=TU;UNTIL=20270330", serie.recurrence!!.rrule)
        }

        @Test
        fun `depuis une occurrence deja modifiee - elle garde la saisie, la serie recoit les champs changes`() {
            val base = repetitions()
            base.modifier("2027-03-23T20:00", Portee.TOUTE_LA_SERIE) { it.copy(titre = "Orchestre") }
            assertEquals(
                listOf(
                    "2027-03-02T19:00 Orchestre @ Salle A",
                    "2027-03-09T19:00 Orchestre @ Salle A",
                    "2027-03-23T20:00 Orchestre @ Théâtre",
                    "2027-03-30T19:00 Orchestre @ Salle A",
                ),
                base.affichage(),
            )
        }

        @Test
        fun `changer de fuseau - toute la serie passe dans le nouveau fuseau`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.TOUTE_LA_SERIE) {
                it.copy(debut = Moment.horaire("2027-03-09T19:00", "Europe/London"), fin = Moment.horaire("2027-03-09T21:00", "Europe/London"))
            }
            val serie = base.actifs.single { it.estSerie }
            assertEquals(Moment.horaire("2027-03-02T19:00", "Europe/London"), serie.debut)
            assertEquals(setOf(Moment.horaire("2027-03-16T19:00", "Europe/London")), serie.recurrence!!.exdates)
        }
    }

    @Nested
    inner class CetteEtLesSuivantes {

        @Test
        fun `nouveau lieu a partir du 9 - la serie est coupee en deux`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(lieu = "Salle B") }
            assertEquals(
                listOf(
                    "2027-03-02T19:00 Répétition @ Salle A",
                    "2027-03-09T19:00 Répétition @ Salle B",
                    "2027-03-23T20:00 Répétition générale @ Salle B",
                    "2027-03-30T19:00 Répétition @ Salle B",
                ),
                base.affichage(),
            )
            val (ancienne, nouvelle) = base.actifs.filter { it.estSerie }.sortedBy { it.debut }
            // 9 mars 19 h à Paris = 18 h UTC : l'ancienne série s'arrête une seconde avant.
            assertEquals("FREQ=WEEKLY;BYDAY=TU;UNTIL=20270309T175959Z", ancienne.recurrence!!.rrule)
            assertEquals(emptySet<Moment>(), ancienne.recurrence!!.exdates)
            assertEquals(setOf(h("2027-03-16T19:00")), nouvelle.recurrence!!.exdates)
            assertTrue(nouvelle.uid != ancienne.uid)
            assertEquals(nouvelle.uid, base.actifs.single { it.estException }.uid)
            assertEquals(1L, nouvelle.version)
        }

        @Test
        fun `avec un nombre d'occurrences - le total reste le meme`() {
            val base = Base(evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), "FREQ=WEEKLY;BYDAY=TU;COUNT=5"))
            base.modifier("2027-03-16T19:00", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(debut = h("2027-03-16T20:00"), fin = h("2027-03-16T22:00")) }
            assertEquals(
                listOf("2027-03-02T19:00", "2027-03-09T19:00", "2027-03-16T20:00", "2027-03-23T20:00", "2027-03-30T20:00"),
                base.affichage().map { it.substringBefore(' ') },
            )
            assertEquals("FREQ=WEEKLY;BYDAY=TU;COUNT=3", base.actifs.single { it.debut == h("2027-03-16T20:00") }.recurrence!!.rrule)
        }

        @Test
        fun `depuis la premiere occurrence - comme toute la serie, sans nouvelle serie`() {
            val base = repetitions()
            base.modifier("2027-03-02T19:00", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(titre = "Orchestre") }
            assertEquals(1, base.actifs.count { it.estSerie })
            assertTrue(base.affichage().all { "Orchestre" in it })
        }

        @Test
        fun `nouvelle regle a partir du 9 - les modifications suivantes sont oubliees`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(recurrence = Recurrence("FREQ=DAILY;COUNT=3")) }
            assertEquals(
                listOf("2027-03-02T19:00", "2027-03-09T19:00", "2027-03-10T19:00", "2027-03-11T19:00"),
                base.affichage().map { it.substringBefore(' ') },
            )
            assertTrue(base.parId.values.single { it.estException }.supprime)
        }

        @Test
        fun `ne plus repeter a partir du 9 - il ne reste que le 2 et le 9`() {
            val base = repetitions()
            base.modifier("2027-03-09T19:00", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(recurrence = null, titre = "Dernière") }
            assertEquals(listOf("2027-03-02T19:00 Répétition @ Salle A", "2027-03-09T19:00 Dernière @ Salle A"), base.affichage())
        }

        @Test
        fun `journees entieres - anniversaire deplace au lendemain a partir de 2029`() {
            val base = Base(evt(j("2027-03-11"), j("2027-03-12"), "FREQ=YEARLY", titre = "Anniversaire", lieu = null))
            base.modifier("2029-03-11", Portee.CETTE_ET_LES_SUIVANTES) { it.copy(debut = j("2029-03-12"), fin = j("2029-03-13")) }
            assertEquals(
                listOf("2027-03-11", "2028-03-11", "2029-03-12", "2030-03-12"),
                base.affichage(du = "2027-01-01", au = "2031-01-01").map { it.substringBefore(' ') },
            )
            assertEquals("FREQ=YEARLY;UNTIL=20290310", base.actifs.single { it.debut == j("2027-03-11") }.recurrence!!.rrule)
        }
    }

    @Nested
    inner class Supprimer {

        @Test
        fun `cette occurrence - date exclue ajoutee`() {
            val base = repetitions()
            base.supprimer("2027-03-09T19:00", Portee.CETTE_OCCURRENCE)
            assertEquals(listOf("2027-03-02T19:00", "2027-03-23T20:00", "2027-03-30T19:00"), base.affichage().map { it.substringBefore(' ') })
            assertEquals(4L, base.actifs.single { it.estSerie }.version)
        }

        @Test
        fun `cette occurrence deja modifiee - elle disparait aussi`() {
            val base = repetitions()
            base.supprimer("2027-03-23T20:00", Portee.CETTE_OCCURRENCE)
            assertEquals(listOf("2027-03-02T19:00", "2027-03-09T19:00", "2027-03-30T19:00"), base.affichage().map { it.substringBefore(' ') })
            assertTrue(base.parId.values.single { it.estException }.supprime)
        }

        @Test
        fun `celle-ci et les suivantes`() {
            val base = repetitions()
            base.supprimer("2027-03-23T20:00", Portee.CETTE_ET_LES_SUIVANTES)
            assertEquals(listOf("2027-03-02T19:00", "2027-03-09T19:00"), base.affichage().map { it.substringBefore(' ') })
            assertTrue(base.parId.values.single { it.estException }.supprime)
        }

        @Test
        fun `toute la serie - tout est marque supprime, versions augmentees`() {
            val base = repetitions()
            base.supprimer("2027-03-09T19:00", Portee.TOUTE_LA_SERIE)
            assertEquals(emptyList<String>(), base.affichage())
            assertTrue(base.parId.values.all { it.supprime && it.modifieLe == maintenant })
            assertEquals(listOf(2L, 4L), base.parId.values.map { it.version }.sorted())
        }

        @Test
        fun `depuis la premiere occurrence, « les suivantes » supprime toute la serie`() {
            val base = repetitions()
            base.supprimer("2027-03-02T19:00", Portee.CETTE_ET_LES_SUIVANTES)
            assertEquals(emptyList<Evenement>(), base.actifs)
        }
    }

    @Nested
    inner class Garde {
        @Test
        fun `un evenement simple n'est pas une serie`() {
            val simple = evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), uid = "simple")
            val o = Occurrence(simple, simple.debut, simple.fin, simple.debut)
            assertThrows<IllegalArgumentException> { EditionSerie.supprimer(simple, emptyList(), o, Portee.TOUTE_LA_SERIE, maintenant) }
        }

        @Test
        fun `regle - remplacer et retirer une partie`() {
            assertEquals("FREQ=DAILY;INTERVAL=2", RegleRrule.avec("FREQ=DAILY;COUNT=3;INTERVAL=2", "COUNT", null))
            assertEquals("FREQ=DAILY;UNTIL=20270301", RegleRrule.avec("FREQ=DAILY;UNTIL=20270101", "UNTIL", "20270301"))
            assertEquals("2", RegleRrule.valeur("freq=DAILY;interval=2", "INTERVAL"))
        }

        @Test
        fun `fin de regle en date seule ou en heure flottante, sur une serie a heure fixe`() {
            val decalage = Decalage(h("2027-03-02T19:00"), h("2027-03-02T20:00"), paris)
            assertEquals("FREQ=DAILY;UNTIL=20270310T235959Z", RegleRrule.decalerFin("FREQ=DAILY;UNTIL=20270310", h("2027-03-02T19:00"), decalage))
            assertEquals("FREQ=DAILY;UNTIL=20270310T200000Z", RegleRrule.decalerFin("FREQ=DAILY;UNTIL=20270310T200000", h("2027-03-02T19:00"), decalage))
        }
    }
}
