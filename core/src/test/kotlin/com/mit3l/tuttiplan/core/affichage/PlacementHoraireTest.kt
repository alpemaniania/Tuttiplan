package com.mit3l.tuttiplan.core.affichage

import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.core.recurrence.Occurrence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class PlacementHoraireTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val mercredi = LocalDate.parse("2027-03-10")

    private fun occ(titre: String, debut: Moment, fin: Moment): Occurrence {
        val e = Evenement(UUID.randomUUID(), UUID(0, 1), "$titre@test", titre, debut, fin)
        return Occurrence(e, debut, fin, debut)
    }

    /** Événement à Paris le 10 mars 2027 : `occ("A", "09:00", "10:00")`. */
    private fun occ(titre: String, debut: String, fin: String, jour: String = "2027-03-10", jourFin: String = jour) =
        occ(titre, Moment.horaire("${jour}T$debut", "Europe/Paris"), Moment.horaire("${jourFin}T$fin", "Europe/Paris"))

    private fun placer(vararg o: Occurrence, jour: LocalDate = mercredi) = PlacementHoraire.jour(o.toList(), jour, paris)

    /** « titre début-fin colonne/colonnes » pour comparer d'un coup d'œil. */
    private fun JourPlace.resume() = blocs.map { "${it.occurrence.evenement.titre} ${it.debutMinutes}-${it.finMinutes} ${it.colonne}/${it.colonnes}" }

    @Test
    fun `evenements separes - une seule colonne chacun`() {
        assertEquals(
            listOf("A 540-600 0/1", "B 600-660 0/1"),
            placer(occ("B", "10:00", "11:00"), occ("A", "09:00", "10:00")).resume(),
        )
    }

    @Test
    fun `deux evenements qui se chevauchent - cote a cote`() {
        assertEquals(
            listOf("A 540-660 0/2", "B 570-630 1/2"),
            placer(occ("A", "09:00", "11:00"), occ("B", "09:30", "10:30")).resume(),
        )
    }

    @Test
    fun `une colonne liberee est reprise, et le groupe garde sa largeur`() {
        // A 9h-11h ; B 9h30-10h ; C 10h-10h30 reprend la colonne de B.
        assertEquals(
            listOf("A 540-660 0/2", "B 570-600 1/2", "C 600-630 1/2"),
            placer(occ("A", "09:00", "11:00"), occ("B", "09:30", "10:00"), occ("C", "10:00", "10:30")).resume(),
        )
    }

    @Test
    fun `chaine de chevauchements puis evenement libre`() {
        // A chevauche B, B chevauche C, mais A et C non : 2 colonnes. D, après, a toute la largeur.
        assertEquals(
            listOf("A 540-600 0/2", "B 570-630 1/2", "C 615-660 0/2", "D 660-720 0/1"),
            placer(occ("A", "09:00", "10:00"), occ("B", "09:30", "10:30"), occ("C", "10:15", "11:00"), occ("D", "11:00", "12:00")).resume(),
        )
    }

    @Test
    fun `evenement tres court - garde une hauteur lisible, et pousse son voisin a cote`() {
        val p = placer(occ("Appel", "09:00", "09:00"), occ("Café", "09:15", "09:45"))
        assertEquals(listOf("Appel 540-540 0/2", "Café 555-585 1/2"), p.resume())
        assertEquals(540 + PlacementHoraire.DUREE_AFFICHEE_MIN, p.blocs[0].finAffichage)
        // Juste avant minuit, la hauteur s'arrête à minuit.
        assertEquals(1440, placer(occ("Tard", "23:50", "23:55")).blocs.single().finAffichage)
    }

    @Test
    fun `soiree apres minuit - coupee en deux jours`() {
        val soiree = occ("Soirée", "22:00", "02:00", jourFin = "2027-03-11")
        val veille = placer(soiree).blocs.single()
        assertEquals(1320 to 1440, veille.debutMinutes to veille.finMinutes)
        assertTrue(veille.continueApres && !veille.commenceAvant)

        val lendemain = placer(soiree, jour = mercredi.plusDays(1)).blocs.single()
        assertEquals(0 to 120, lendemain.debutMinutes to lendemain.finMinutes)
        assertTrue(lendemain.commenceAvant && !lendemain.continueApres)
    }

    @Test
    fun `fin a minuit pile - le bloc va jusqu'en bas sans continuer, et rien le lendemain`() {
        val o = occ("Film", "22:00", "00:00", jourFin = "2027-03-11")
        val bloc = placer(o).blocs.single()
        assertEquals(1440, bloc.finMinutes)
        assertTrue(!bloc.continueApres)
        assertTrue(placer(o, jour = mercredi.plusDays(1)).blocs.isEmpty())
    }

    @Test
    fun `journees entieres et evenements de 24 h ou plus - dans le bandeau du haut`() {
        val vacances = occ("Vacances", Moment.jour("2027-03-09"), Moment.jour("2027-03-12"))
        val garde = occ("Garde", "08:00", "08:00", jourFin = "2027-03-11")
        val p = placer(vacances, garde, occ("A", "09:00", "10:00"))
        assertEquals(listOf("Vacances", "Garde"), p.enHaut.map { it.evenement.titre })
        assertEquals(listOf("A 540-600 0/1"), p.resume())
    }

    @Test
    fun `evenement d'un autre jour - ignore`() {
        assertTrue(placer(occ("Demain", "09:00", "10:00", jour = "2027-03-11")).blocs.isEmpty())
    }

    @Test
    fun `autre fuseau - place a l'heure du telephone`() {
        // 10 h à New York le 10 mars 2027 (UTC-5) = 16 h à Paris (UTC+1).
        val ny = occ("Réunion NY", Moment.horaire("2027-03-10T10:00", "America/New_York"), Moment.horaire("2027-03-10T11:00", "America/New_York"))
        assertEquals(listOf("Réunion NY 960-1020 0/1"), placer(ny).resume())
    }

    @Test
    fun `changement d'heure - place selon l'heure affichee`() {
        // Le 28 mars 2027, à Paris, on passe de 2 h à 3 h : 1 h 30 -> 3 h 30 ne dure qu'une heure.
        val p = placer(occ("Nuit", "01:30", "03:30", jour = "2027-03-28"), jour = LocalDate.parse("2027-03-28"))
        assertEquals(listOf("Nuit 90-210 0/1"), p.resume())
        // Le 31 octobre, 0 h 30 -> 1 h 15 UTC = 2 h 30 (heure d'été) -> 2 h 15 (heure d'hiver) à Paris :
        // 45 min réelles, mais l'horloge recule. Le bloc ne doit jamais être à l'envers.
        val automne = occ("Retour", Moment.horaire("2027-10-31T00:30", "UTC"), Moment.horaire("2027-10-31T01:15", "UTC"))
        assertEquals(listOf("Retour 150-150 0/1"), placer(automne, jour = LocalDate.parse("2027-10-31")).resume())
    }
}
