package com.mit3l.tuttiplan.donnees

import androidx.test.core.app.ApplicationProvider
import com.mit3l.tuttiplan.core.edition.Cible
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Categorie
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Fournisseur
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.PolitiqueRelance
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import com.mit3l.tuttiplan.core.recurrence.Periode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class DepotAgendaTest {

    private val paris = ZoneId.of("Europe/Paris")
    private lateinit var base: BaseTuttiplan
    private lateinit var depot: DepotAgenda
    private lateinit var perso: Calendrier

    private fun h(heure: String) = Moment.horaire(heure, "Europe/Paris")
    private fun j(date: String) = Moment.jour(date)

    private fun mars() = Periode(LocalDate.parse("2027-03-01").atStartOfDay(paris).toInstant(), LocalDate.parse("2027-04-01").atStartOfDay(paris).toInstant())

    private fun evt(
        titre: String,
        debut: Moment,
        fin: Moment,
        rrule: String? = null,
        uid: String = "$titre@tuttiplan",
        recurrenceId: Moment? = null,
        supprime: Boolean = false,
    ) = Evenement(
        id = UUID.randomUUID(), calendrierId = perso.id, uid = uid, titre = titre, debut = debut, fin = fin,
        recurrence = rrule?.let(::Recurrence), recurrenceId = recurrenceId, supprime = supprime,
    )

    @Before
    fun ouvrir() = runTest {
        base = BaseTuttiplan.enMemoire(ApplicationProvider.getApplicationContext())
        depot = DepotAgenda(base)
        perso = depot.assurerCalendrierParDefaut("Personnel", paris)!!
    }

    @After
    fun fermer() = base.close()

    @Test
    fun `calendrier par defaut cree une seule fois`() = runTest {
        assertNull(depot.assurerCalendrierParDefaut("Personnel", paris))
        val tous = depot.calendriers().first()
        assertEquals(listOf("Personnel"), tous.map { it.nom })
        assertEquals(DepotAgenda.COULEUR_PAR_DEFAUT, tous.single().couleur)
        assertEquals(Fournisseur.TUTTIPLAN, tous.single().fournisseur)
    }

    @Test
    fun `un calendrier relu est identique`() = runTest {
        val travail = Calendrier(
            id = UUID.randomUUID(), proprietaireId = UUID.randomUUID(), fournisseur = Fournisseur.ICS_IMPORT, nom = "Travail",
            couleur = "#E53935", fuseauParDefaut = ZoneId.of("America/New_York"), idExterne = "abc", curseurSynchro = "42",
            politiqueRelance = PolitiqueRelance(listOf(Duration.ofDays(3)), dateLimiteAvant = Duration.ofDays(2)),
        )
        depot.enregistrerCalendrier(travail)
        assertEquals(travail, depot.calendriers().first().single { it.nom == "Travail" })
    }

    @Test
    fun `un evenement relu est identique, tous les champs compris`() = runTest {
        val serie = evt("Répétition", h("2027-03-02T19:00"), h("2027-03-02T21:00")).copy(
            description = "Apporter les partitions,\nle pupitre",
            lieu = "Salle des fêtes",
            statut = StatutEvenement.PROVISOIRE,
            recurrence = Recurrence("FREQ=WEEKLY;BYDAY=TU", exdates = setOf(h("2027-03-16T19:00")), rdates = setOf(h("2027-03-27T15:00"))),
            categorie = Categorie.MUSIQUE,
            rappels = setOf(Rappel.PAR_DEFAUT_HORAIRE, Rappel(Duration.ofDays(1))),
            version = 7,
            modifieLe = Instant.parse("2027-01-10T09:00:00Z"),
            modifiePar = UUID.randomUUID(),
        )
        val vacances = evt("Vacances", j("2027-07-01"), j("2027-07-15")).copy(rappels = setOf(Rappel.PAR_DEFAUT_JOURNEE))
        depot.enregistrer(listOf(serie, vacances))

        assertEquals(serie, depot.evenement(serie.id))
        assertEquals(vacances, depot.evenement(vacances.id))
    }

    @Test
    fun `occurrences de mars - serie, exception, evenement simple, hors periode et supprime`() = runTest {
        depot.enregistrer(
            listOf(
                evt("Répétition", h("2027-01-05T19:00"), h("2027-01-05T21:00"), rrule = "FREQ=WEEKLY;BYDAY=TU", uid = "serie"),
                evt("Générale", h("2027-03-23T20:00"), h("2027-03-23T22:00"), uid = "serie", recurrenceId = h("2027-03-23T19:00")),
                evt("Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30")),
                evt("Anniversaire", j("2027-03-31"), j("2027-04-01")),
                evt("Avril", h("2027-04-02T10:00"), h("2027-04-02T11:00")),
                evt("Annulé puis supprimé", h("2027-03-12T10:00"), h("2027-03-12T11:00"), supprime = true),
            ),
        )
        val occurrences = depot.occurrences(mars(), paris).first().occurrences
        assertEquals(
            listOf(
                "2027-03-02T19:00 Répétition", "2027-03-09T19:00 Répétition", "2027-03-10T09:00 Dentiste", "2027-03-16T19:00 Répétition",
                "2027-03-23T20:00 Générale", "2027-03-30T19:00 Répétition", "2027-03-31 Anniversaire",
            ),
            occurrences.map {
                val d = it.debut
                (if (d is Moment.Horaire) d.heureLocale.toString() else (d as Moment.Jour).date.toString()) + " " + it.evenement.titre
            },
        )
    }

    @Test
    fun `l'affichage se met a jour tout seul apres un enregistrement`() = runTest {
        val flux = depot.occurrences(mars(), paris)
        assertTrue(flux.first().occurrences.isEmpty())
        depot.enregistrer(listOf(evt("Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30"))))
        assertEquals(listOf("Dentiste"), flux.first().occurrences.map { it.evenement.titre })
    }

    @Test
    fun `modifier un evenement remplace l'ancien, une serie se retrouve par son uid`() = runTest {
        val serie = evt("Répétition", h("2027-03-02T19:00"), h("2027-03-02T21:00"), rrule = "FREQ=WEEKLY", uid = "serie")
        val exception = evt("Générale", h("2027-03-23T20:00"), h("2027-03-23T22:00"), uid = "serie", recurrenceId = h("2027-03-23T19:00"))
        depot.enregistrer(listOf(serie, exception, evt("Autre", h("2027-03-10T09:00"), h("2027-03-10T10:00"))))
        depot.enregistrer(listOf(serie.copy(titre = "Orchestre", version = 2)))

        assertEquals("Orchestre", depot.evenement(serie.id)!!.titre)
        assertEquals(setOf(serie.id, exception.id), depot.serieEtExceptions("serie", perso.id).map { it.id }.toSet())
    }

    @Test
    fun `cible - evenement simple, occurrence de serie, occurrence orpheline, evenement supprime`() = runTest {
        val simple = evt("Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30"))
        val serie = evt("Répétition", h("2027-03-02T19:00"), h("2027-03-02T21:00"), rrule = "FREQ=WEEKLY;BYDAY=TU", uid = "repet")
        val exception = evt("Répétition", h("2027-03-09T20:00"), h("2027-03-09T22:00"), uid = "repet", recurrenceId = h("2027-03-09T19:00"))
        val orpheline = evt("Seule", h("2027-03-11T20:00"), h("2027-03-11T22:00"), uid = "perdue", recurrenceId = h("2027-03-11T19:00"))
        val supprime = evt("Annulé", h("2027-03-12T09:00"), h("2027-03-12T10:00"), supprime = true)
        depot.enregistrer(listOf(simple, serie, exception, orpheline, supprime))

        assertEquals(Cible.Simple(simple), depot.cible(simple.id, simple.debut, simple.fin, simple.debut))
        val dansSerie = depot.cible(exception.id, exception.debut, exception.fin, h("2027-03-09T19:00")) as Cible.DansUneSerie
        assertEquals(serie, dansSerie.serie)
        assertEquals(listOf(exception), dansSerie.exceptions)
        assertEquals(h("2027-03-09T19:00"), dansSerie.occurrence.dateOrigine)
        assertEquals(Cible.Simple(orpheline), depot.cible(orpheline.id, orpheline.debut, orpheline.fin, orpheline.debut))
        assertNull(depot.cible(supprime.id, supprime.debut, supprime.fin, supprime.debut))
        assertNull(depot.cible(UUID.randomUUID(), simple.debut, simple.fin, simple.debut))
    }

    @Test
    fun `supprimer un calendrier supprime ses evenements`() = runTest {
        val e = evt("Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30"))
        depot.enregistrer(listOf(e))
        depot.supprimerCalendrier(perso.id)
        assertNull(depot.evenement(e.id))
        assertTrue(depot.calendriers().first().isEmpty())
    }

    @Test
    fun `une ligne abimee est ignoree sans faire planter l'app`() = runTest {
        val bonne = evt("Dentiste", h("2027-03-10T09:00"), h("2027-03-10T09:30"))
        depot.enregistrer(listOf(bonne))
        val abimee = Mappeurs.versEntite(bonne).copy(id = UUID.randomUUID().toString(), debut = "n'importe quoi")
        base.evenements().enregistrer(listOf(abimee))

        assertEquals(listOf("Dentiste"), depot.occurrences(mars(), paris).first().occurrences.map { it.evenement.titre })
        assertNull(depot.evenement(UUID.fromString(abimee.id)))
        assertNotNull(depot.evenement(bonne.id))
    }

    @Test
    fun `journee entiere trouvee quel que soit le fuseau de l'appareil`() = runTest {
        depot.enregistrer(listOf(evt("Anniversaire", j("2027-03-01"), j("2027-03-02"))))
        listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "Europe/Paris").map(ZoneId::of).forEach { fuseau ->
            val periode = Periode(LocalDate.parse("2027-03-01").atStartOfDay(fuseau).toInstant(), LocalDate.parse("2027-03-02").atStartOfDay(fuseau).toInstant())
            assertEquals("fuseau $fuseau", 1, depot.occurrences(periode, fuseau).first().occurrences.size)
        }
    }
}
