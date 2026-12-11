package com.mit3l.tuttiplan.core.rappels

import com.mit3l.tuttiplan.core.modele.DonneeInvalide
import com.mit3l.tuttiplan.core.modele.ErreurValidation
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.modele.Rappel
import com.mit3l.tuttiplan.core.modele.Recurrence
import com.mit3l.tuttiplan.core.modele.StatutEvenement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class RappelsTest {

    private val paris = ZoneId.of("Europe/Paris")

    private fun h(heure: String) = Moment.horaire(heure, "Europe/Paris")
    private fun j(date: String) = Moment.jour(date)
    private fun aParis(heure: String): Instant = LocalDateTime.parse(heure).atZone(paris).toInstant()
    private fun minutes(n: Long) = Rappel(Duration.ofMinutes(n))

    private fun evt(
        debut: Moment,
        fin: Moment,
        rappels: Set<Rappel>,
        rrule: String? = null,
        titre: String = "Répétition",
        uid: String = "serie@tuttiplan",
        recurrenceId: Moment? = null,
        statut: StatutEvenement = StatutEvenement.CONFIRME,
        supprime: Boolean = false,
    ) = Evenement(
        id = UUID.randomUUID(), calendrierId = UUID(0, 1), uid = uid, titre = titre, debut = debut, fin = fin,
        recurrence = rrule?.let(::Recurrence), recurrenceId = recurrenceId, rappels = rappels, statut = statut, supprime = supprime,
    )

    @Nested
    inner class Modele {

        @Test
        fun `rappels proposes par defaut - 30 min avant, 9 h la veille pour une journee entiere`() {
            assertEquals(Duration.ofMinutes(30), Rappel.parDefaut(journeeEntiere = false).avant)
            assertEquals(Duration.ofHours(15), Rappel.parDefaut(journeeEntiere = true).avant)
        }

        @ParameterizedTest
        @ValueSource(strings = ["PT-1M", "P29D", "PT0.5S"])
        fun `delai negatif, trop long ou plus precis que la seconde refuse`(delai: String) {
            val e = assertThrows<DonneeInvalide> { Rappel(Duration.parse(delai)) }
            assertEquals(ErreurValidation.RAPPEL_INVALIDE, e.erreur)
        }

        @Test
        fun `au plus cinq rappels par evenement`() {
            val six = (1L..6).map(::minutes).toSet()
            val e = assertThrows<DonneeInvalide> { evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), six) }
            assertEquals(ErreurValidation.TROP_DE_RAPPELS, e.erreur)
            evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), six.drop(1).toSet()) // cinq : accepté
        }

        @Test
        fun `instant d'un rappel a heure fixe`() {
            assertEquals(aParis("2027-03-02T18:30"), minutes(30).instantPour(h("2027-03-02T19:00"), paris))
            assertEquals(aParis("2027-03-02T19:00"), Rappel(Duration.ZERO).instantPour(h("2027-03-02T19:00"), paris))
        }

        @Test
        fun `journee entiere - 9 h la veille, dans le fuseau de l'appareil`() {
            assertEquals(aParis("2027-07-31T09:00"), Rappel.PAR_DEFAUT_JOURNEE.instantPour(j("2027-08-01"), paris))
            val tokyo = ZoneId.of("Asia/Tokyo")
            assertEquals(LocalDateTime.parse("2027-07-31T09:00").atZone(tokyo).toInstant(), Rappel.PAR_DEFAUT_JOURNEE.instantPour(j("2027-08-01"), tokyo))
        }

        @Test
        fun `journee entiere - « 2 jours avant » reste a minuit malgre le passage a l'heure d'ete`() {
            // Passage à l'heure d'été le dimanche 28 mars 2027 : la journée ne dure que 23 h.
            assertEquals(aParis("2027-03-27T00:00"), Rappel(Duration.ofDays(2)).instantPour(j("2027-03-29"), paris))
        }
    }

    @Nested
    inner class AProgrammer {

        private val serie = evt(h("2027-03-02T19:00"), h("2027-03-02T21:00"), setOf(minutes(30)), rrule = "FREQ=WEEKLY;BYDAY=TU")

        private fun programmer(evenements: List<Evenement>, depuis: String, jusqua: String) =
            Rappels.aProgrammer(evenements, aParis(depuis), aParis(jusqua), paris)
                .map { "${LocalDateTime.ofInstant(it.quand, paris)} ${it.occurrence.evenement.titre}" }

        @Test
        fun `une alarme par occurrence de la serie dans la fenetre, triees`() {
            val visio = evt(h("2027-03-05T10:00"), h("2027-03-05T11:00"), setOf(minutes(15), minutes(60)), titre = "Visio", uid = "visio")
            assertEquals(
                listOf("2027-03-02T18:30 Répétition", "2027-03-05T09:00 Visio", "2027-03-05T09:45 Visio", "2027-03-09T18:30 Répétition"),
                programmer(listOf(serie, visio), "2027-03-01T00:00", "2027-03-15T00:00"),
            )
        }

        @Test
        fun `une occurrence modifiee utilise ses propres rappels`() {
            val modifiee = evt(
                h("2027-03-09T20:00"), h("2027-03-09T22:00"), setOf(minutes(10)),
                titre = "Répétition générale", recurrenceId = h("2027-03-09T19:00"),
            )
            assertEquals(
                listOf("2027-03-02T18:30 Répétition", "2027-03-09T19:50 Répétition générale"),
                programmer(listOf(serie, modifiee), "2027-03-01T00:00", "2027-03-15T00:00"),
            )
        }

        @Test
        fun `ni les evenements annules, ni les supprimes, ni ceux sans rappel`() {
            val evenements = listOf(
                evt(h("2027-03-03T10:00"), h("2027-03-03T11:00"), setOf(minutes(5)), titre = "Annulé", uid = "a", statut = StatutEvenement.ANNULE),
                evt(h("2027-03-03T12:00"), h("2027-03-03T13:00"), setOf(minutes(5)), titre = "Supprimé", uid = "s", supprime = true),
                evt(h("2027-03-03T14:00"), h("2027-03-03T15:00"), emptySet(), titre = "Sans rappel", uid = "r"),
            )
            assertEquals(emptyList<String>(), programmer(evenements, "2027-03-01T00:00", "2027-03-15T00:00"))
        }

        @Test
        fun `bornes de la fenetre - debut inclus, fin exclue, evenement apres la fenetre qui sonne dedans`() {
            val demain = evt(j("2027-03-04"), j("2027-03-05"), setOf(Rappel.PAR_DEFAUT_JOURNEE), titre = "Anniversaire", uid = "anniv")
            // Fenêtre du 2 mars 18:30 au 3 mars 09:00 : l'alarme de 18:30 est dedans, celle
            // de l'anniversaire (3 mars 09:00) est à la limite, donc exclue.
            assertEquals(listOf("2027-03-02T18:30 Répétition"), programmer(listOf(serie, demain), "2027-03-02T18:30", "2027-03-03T09:00"))
            // Fenêtre suivante : l'anniversaire du 4 sonne le 3 à 9 h, alors qu'il commence après la fenêtre.
            assertEquals(listOf("2027-03-03T09:00 Anniversaire"), programmer(listOf(serie, demain), "2027-03-03T09:00", "2027-03-03T12:00"))
        }

        @Test
        fun `alarme deja passee ignoree, meme si l'evenement est a venir`() {
            assertEquals(emptyList<String>(), programmer(listOf(serie), "2027-03-02T18:45", "2027-03-02T23:00"))
        }

        @Test
        fun `fenetre vide ou aucun rappel - rien a programmer`() {
            assertEquals(emptyList<String>(), programmer(listOf(serie), "2027-03-02T00:00", "2027-03-02T00:00"))
            assertEquals(emptyList<String>(), programmer(emptyList(), "2027-03-01T00:00", "2027-03-15T00:00"))
        }
    }

    @Nested
    inner class Planifier {

        /** Dentiste mercredi 10 mars 2027 à 14 h, rappels 30 min et 1 jour avant. */
        private val dentiste = evt(
            h("2027-03-10T14:00"), h("2027-03-10T14:30"), setOf(minutes(30), Rappel(Duration.ofDays(1))),
            titre = "Dentiste", uid = "dentiste",
        )

        private fun plan(repere: String?, maintenant: String, evenements: List<Evenement> = listOf(dentiste)) =
            Rappels.planifier(evenements, repere?.let(::aParis), aParis(maintenant), paris)

        private fun PlanRappels.notifies() = aNotifier.map { "${LocalDateTime.ofInstant(it.quand, paris)} ${it.occurrence.evenement.titre}" }

        @Test
        fun `premier lancement - rien a rattraper, reveil au prochain rappel`() {
            val p = plan(null, "2027-03-09T10:00")
            assertEquals(emptyList<String>(), p.notifies())
            assertEquals(aParis("2027-03-09T14:00"), p.prochainReveil)
            assertEquals(aParis("2027-03-09T10:00:01"), p.repere)
        }

        @Test
        fun `l'alarme sonne - le rappel est notifie, puis reveil au suivant`() {
            val p = plan("2027-03-09T10:00:01", "2027-03-09T14:00")
            assertEquals(listOf("2027-03-09T14:00 Dentiste"), p.notifies())
            assertEquals(aParis("2027-03-10T13:30"), p.prochainReveil)
            // Passage suivant juste après : rien n'est notifié deux fois.
            assertEquals(emptyList<String>(), plan(LocalDateTime.ofInstant(p.repere, paris).toString(), "2027-03-09T14:00:30").notifies())
        }

        @Test
        fun `alarme en retard ou telephone eteint - rappels manques rattrapes`() {
            // Éteint de 13 h à 14 h 05 le 10 mars : le rappel de 13 h 30 arrive au redémarrage.
            assertEquals(listOf("2027-03-10T13:30 Dentiste"), plan("2027-03-10T13:00", "2027-03-10T14:05").notifies())
        }

        @Test
        fun `evenement deja fini - pas de rappel en retard`() {
            assertEquals(emptyList<String>(), plan("2027-03-10T13:00", "2027-03-10T15:00").notifies())
        }

        @Test
        fun `rattrapage limite a 24 h`() {
            val semaineProchaine = evt(
                h("2027-03-20T10:00"), h("2027-03-20T11:00"), setOf(Rappel(Duration.ofDays(10))), titre = "Concert", uid = "concert",
            )
            // Éteint du 1er au 12 mars : le rappel du 10 mars (10 jours avant) a plus de 24 h, il est perdu.
            assertEquals(emptyList<String>(), plan("2027-03-01T00:00", "2027-03-12T09:00", listOf(semaineProchaine)).notifies())
            // Éteint du 1er au 10 mars 11 h : il a une heure de retard, il arrive.
            assertEquals(listOf("2027-03-10T10:00 Concert"), plan("2027-03-01T00:00", "2027-03-10T11:00", listOf(semaineProchaine)).notifies())
        }

        @Test
        fun `l'heure du telephone recule - rien n'est notifie deux fois`() {
            val p = plan("2027-03-09T14:30", "2027-03-09T13:00")
            assertEquals(emptyList<String>(), p.notifies())
            assertEquals(aParis("2027-03-09T14:30"), p.repere)
        }

        @Test
        fun `aucun rappel a venir - reveil dans une semaine pour recalculer`() {
            val p = plan("2027-03-11T00:00", "2027-03-11T00:00")
            assertEquals(aParis("2027-03-18T00:00"), p.prochainReveil)
        }

        @Test
        fun `periode utile - couvre le rattrapage et le rappel le plus lointain`() {
            val maintenant = aParis("2027-03-10T12:00")
            val periode = Rappels.periodeUtile(maintenant)
            assertEquals(maintenant.minus(Rappels.RATTRAPAGE_MAX), periode.debut)
            assertEquals(maintenant.plus(Rappels.HORIZON).plus(Rappel.AVANT_MAX).plus(Duration.ofDays(1)), periode.fin)
        }
    }
}
