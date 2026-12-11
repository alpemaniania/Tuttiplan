package com.mit3l.tuttiplan.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.mit3l.tuttiplan.core.edition.CouleurAgenda
import com.mit3l.tuttiplan.core.modele.Calendrier
import com.mit3l.tuttiplan.core.modele.Evenement
import com.mit3l.tuttiplan.core.modele.Fournisseur
import com.mit3l.tuttiplan.core.modele.Moment
import com.mit3l.tuttiplan.donnees.DepotAgenda
import com.mit3l.tuttiplan.donnees.Theme
import com.mit3l.tuttiplan.ui.agendas.TAG_CHAMP_NOM_AGENDA
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.util.UUID

/** Écrans « Agendas » et « Réglages » (mercredi 10 mars 2027, 10 h). */
@Config(qualifiers = "en")
@OptIn(ExperimentalTestApi::class)
class AgendasReglagesTest : AppTestBase() {

    private fun attendreTexte(texte: String) = compose.waitUntilAtLeastOneExists(hasText(texte), 5_000)

    private fun ouvrirMenu(entree: String) {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText(entree).performClick()
    }

    /** Ligne d'un agenda : TalkBack la lit « Nom, couleur… ». */
    private fun ligne(nom: String) = hasContentDescription("$nom, ", substring = true)

    private fun attendreLigne(nom: String) = compose.waitUntilAtLeastOneExists(ligne(nom), 5_000)

    private fun retour() = compose.onNodeWithContentDescription("Back").performClick()

    /** Un deuxième agenda, « Travail », avec un événement le jour même. */
    private fun ajouterTravail(): Calendrier = runBlocking {
        val travail = Calendrier(UUID.randomUUID(), DepotAgenda.PROPRIETAIRE_LOCAL, Fournisseur.TUTTIPLAN, "Travail", CouleurAgenda.ROUGE.hex, paris)
        depot.enregistrerCalendrier(travail)
        depot.enregistrer(
            listOf(
                Evenement(
                    id = UUID.randomUUID(), calendrierId = travail.id, uid = "reunion@test", titre = "Réunion",
                    debut = Moment.horaire("2027-03-10T14:00", "Europe/Paris"), fin = Moment.horaire("2027-03-10T15:00", "Europe/Paris"),
                ),
            ),
        )
        travail
    }

    private fun calendriers() = runBlocking { depot.calendriers().first() }

    /**
     * Réglages enregistrés. On laisse d'abord l'app finir son travail en cours (l'écriture
     * reprend sur le fil principal, que `waitUntil` seul ne fait pas avancer).
     */
    private fun reglagesEnregistres() = compose.waitForIdle().let { runBlocking { reglages.reglages.first() } }

    @Test
    fun `liste des agendas - couleur et agenda par defaut lus par TalkBack`() {
        ouvrirMenu("Calendars")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Personnel, Blue, Default for new events"), 5_000)
        compose.onNodeWithContentDescription("Show Personnel").assertIsOn()
    }

    @Test
    fun `creer un agenda - nom et couleur`() {
        ouvrirMenu("Calendars")
        attendreLigne("Personnel")
        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNodeWithTag(TAG_CHAMP_NOM_AGENDA).performTextInput("Sport")
        // Couleur proposée : la première libre (le bleu est pris). On choisit le rouge.
        compose.onNodeWithContentDescription("Teal").assertIsSelected()
        compose.onNodeWithContentDescription("Red").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Sport, Red"), 5_000)
        val sport = calendriers().single { it.nom == "Sport" }
        assertEquals(CouleurAgenda.ROUGE.hex, sport.couleur)
    }

    @Test
    fun `nom vide - message d'erreur, rien n'est cree`() {
        ouvrirMenu("Calendars")
        attendreLigne("Personnel")
        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Enter a name.").assertIsDisplayed()
        assertEquals(1, calendriers().size)
    }

    @Test
    fun `renommer un agenda`() {
        ouvrirMenu("Calendars")
        attendreLigne("Personnel")
        compose.onNode(ligne("Personnel")).performClick()
        compose.onNodeWithTag(TAG_CHAMP_NOM_AGENDA).performTextClearance()
        compose.onNodeWithTag(TAG_CHAMP_NOM_AGENDA).performTextInput("  Famille ")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5_000) { calendriers().single().nom == "Famille" }
        attendreLigne("Famille")
    }

    @Test
    fun `masquer un agenda - ses evenements disparaissent de la semaine`() {
        ajouterTravail()
        attendre("Réunion")
        ouvrirMenu("Calendars")
        attendreLigne("Travail")
        compose.onNodeWithContentDescription("Show Travail").performClick()
        compose.waitUntil(5_000) { reglagesEnregistres().agendasMasques.isNotEmpty() }
        compose.onNodeWithContentDescription("Show Travail").assertIsOff()
        retour()
        attendre("Dentiste")
        assertTrue(compose.onAllNodes(bloc("Réunion")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `supprimer un agenda - confirmation avec le nombre d'evenements`() {
        ajouterTravail()
        ouvrirMenu("Calendars")
        attendreLigne("Travail")
        compose.onNode(ligne("Personnel")).performClick()
        compose.onNodeWithText("Delete calendar").performClick()
        // Dentiste, Appel, Répétition (une série compte pour un), Concert, Anniversaire, Vacances.
        compose.waitUntilAtLeastOneExists(hasText("Its 6 events will also be deleted."), 5_000)
        compose.onNodeWithText("Delete Personnel?").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.waitUntil(5_000) { calendriers().map { it.nom } == listOf("Travail") }
        retour()
        attendre("Réunion")
        assertFalse(existe("Dentiste"))
    }

    @Test
    fun `dernier agenda - impossible de le supprimer`() {
        ouvrirMenu("Calendars")
        attendreLigne("Personnel")
        compose.onNode(ligne("Personnel")).performClick()
        compose.onNodeWithText("You need at least one calendar.").assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText("Delete calendar")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `theme sombre et couleurs du fond d'ecran - enregistres`() {
        ouvrirMenu("Settings")
        attendreTexte("Same as the phone")
        compose.onNodeWithText("Same as the phone").assertIsSelected()
        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("Wallpaper colors").performClick()
        compose.waitUntil(5_000) {
            reglagesEnregistres().let { it.theme == Theme.SOMBRE && !it.couleursDynamiques }
        }
        compose.onNodeWithText("Dark").assertIsSelected()
    }

    @Test
    fun `agenda des nouveaux evenements - propose dans le formulaire`() {
        ajouterTravail()
        ouvrirMenu("Settings")
        attendreTexte("Personnel") // agenda proposé jusqu'ici : le premier
        // Le champ est sous le bas de l'écran (petit écran des tests) : on fait défiler d'abord.
        compose.onNodeWithText("Calendar for new events").performScrollTo().performClick()
        compose.onNodeWithText("Travail").performClick()
        compose.onNodeWithText("OK").performClick()
        attendreTexte("Travail")
        retour()
        attendre("Dentiste")
        compose.onNodeWithContentDescription("New event").performClick()
        attendreTexte("Save")
        compose.onNodeWithText("Travail").assertExists()
    }
}

@Config(qualifiers = "fr")
@OptIn(ExperimentalTestApi::class)
class AgendasFrancaisTest : AppTestBase() {

    @Test
    fun `agendas en francais`() {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Plus d'options").performClick()
        compose.onNodeWithText("Agendas").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Personnel, Bleu, Par défaut pour les nouveaux événements"), 5_000)
        compose.onNodeWithContentDescription("Nouvel agenda").performClick()
        compose.onNodeWithText("Couleur").assertIsDisplayed()
        compose.onNodeWithContentDescription("Bleu canard").assertIsSelected()
    }
}
