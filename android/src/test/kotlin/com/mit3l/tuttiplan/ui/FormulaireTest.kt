package com.mit3l.tuttiplan.ui

import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.mit3l.tuttiplan.ui.evenement.TAG_CHAMP_LIEU
import com.mit3l.tuttiplan.ui.evenement.TAG_CHAMP_TITRE
import com.mit3l.tuttiplan.ui.evenement.EtatFormulaire
import com.mit3l.tuttiplan.ui.evenement.FormulaireViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Créer, modifier et supprimer des événements depuis l'app (mercredi 10 mars 2027, 10 h). */
@Config(qualifiers = "en")
@OptIn(ExperimentalTestApi::class)
class FormulaireTest : AppTestBase() {

    private fun attendreTexte(texte: String) = compose.waitUntilAtLeastOneExists(hasText(texte), 5_000)

    private fun nouvelEvenement(titre: String) {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("New event").performClick()
        attendreTexte("Save")
        compose.onNodeWithTag(TAG_CHAMP_TITRE).performTextInput(titre)
    }

    /** Ouvre le détail d'un bloc de la semaine, puis son formulaire. */
    private fun ouvrir(titre: String) {
        attendre(titre)
        compose.onNode(bloc(titre)).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasContentDescription("Edit"), 5_000)
    }

    private fun modifierTitre(nouveau: String) {
        compose.onNodeWithContentDescription("Edit").performClick()
        attendreTexte("Save")
        compose.onNodeWithTag(TAG_CHAMP_TITRE).performTextClearance()
        compose.onNodeWithTag(TAG_CHAMP_TITRE).performTextInput(nouveau)
        compose.onNodeWithText("Save").performClick()
    }

    /** ViewModel créé hors de l'écran : on fait avancer nous-mêmes le fil principal d'Android. */
    private fun attendreQue(condition: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("condition jamais remplie")
    }

    private fun absent(titre: String) = compose.onAllNodes(bloc(titre)).fetchSemanticsNodes().isEmpty()

    @Test
    fun `creer un evenement - il apparait dans la semaine, a l'heure suivante`() {
        nouvelEvenement("Piscine")
        compose.onNodeWithTag(TAG_CHAMP_LIEU).performScrollTo().performTextInput("Auxerre")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Piscine"), 5_000)
        // Il est 10 h : l'événement est proposé de 11 h à midi.
        val description = compose.onNode(bloc("Piscine")).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].single()
        assertTrue(description, description.contains("11:00") && description.contains("Auxerre"))
    }

    @Test
    fun `enregistrer deux fois de suite - un seul evenement cree`() {
        attendre("Dentiste")
        val avant = runBlocking { depot.nombreEvenements(perso.id) }
        val vm = FormulaireViewModel(conteneur, EcranNouvelEvenement("2027-03-11", "14:00"))
        attendreQue { vm.etat.value is EtatFormulaire.Pret }
        vm.modifier { it.copy(titre = "Double appui") }
        vm.enregistrer()
        vm.enregistrer() // double appui
        attendreQue { (vm.etat.value as EtatFormulaire.Pret).termine }
        vm.enregistrer() // appui pendant la fermeture de l'écran
        repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals("événements enregistrés", avant + 1, runBlocking { depot.nombreEvenements(perso.id) })
        assertTrue("le bouton reste grisé", (vm.etat.value as EtatFormulaire.Pret).enCours)
    }

    @Test
    fun `titre vide - message d'erreur, rien n'est enregistre`() {
        nouvelEvenement("")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Enter a title.").assertIsDisplayed()
        compose.onNodeWithTag(TAG_CHAMP_TITRE).assertIsDisplayed()
    }

    @Test
    fun `fermer apres une saisie - il faut confirmer l'abandon`() {
        nouvelEvenement("Piscine")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Discard").performClick()
        attendre("Dentiste")
        assertTrue(absent("Piscine"))
    }

    @Test
    fun `repeter chaque semaine - l'evenement revient la semaine suivante`() {
        nouvelEvenement("Piscine")
        compose.onNodeWithText("Does not repeat").performScrollTo().performClick()
        compose.onNodeWithText("Every week").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Every week on Wed", substring = true), 5_000)
        compose.onNodeWithText("Save").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Piscine"), 5_000)
        compose.onNodeWithContentDescription("Next period").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Piscine"), 5_000)
    }

    @Test
    fun `modifier un evenement simple`() {
        ouvrir("Dentiste")
        modifierTitre("Orthodontiste")
        compose.waitUntilAtLeastOneExists(bloc("Orthodontiste"), 5_000)
        assertTrue(absent("Dentiste"))
    }

    @Test
    fun `modifier une serie - question en trois choix, puis toute la serie`() {
        ouvrir("Répétition")
        modifierTitre("Chorale")
        compose.onNodeWithText("Edit a repeating event").assertIsDisplayed()
        compose.onNodeWithText("This event").assertIsDisplayed()
        compose.onNodeWithText("This and following events").assertIsDisplayed()
        compose.onNodeWithText("All events").performClick()
        compose.onNodeWithText("OK").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Chorale"), 5_000)
        assertTrue(absent("Répétition"))
        // La semaine suivante aussi.
        compose.onNodeWithContentDescription("Next period").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Chorale"), 5_000)
    }

    @Test
    fun `supprimer une occurrence de serie - celle-ci seulement`() {
        ouvrir("Répétition")
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete a repeating event").assertIsDisplayed()
        // « Cet événement » est choisi d'office.
        compose.onNodeWithText("OK").performClick()
        compose.waitUntil(5_000) { absent("Répétition") && existe("Dentiste") }
        compose.onNodeWithContentDescription("Next period").performClick()
        compose.waitUntilAtLeastOneExists(bloc("Répétition"), 5_000)
    }

    @Test
    fun `supprimer un evenement simple - apres confirmation`() {
        ouvrir("Dentiste")
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete this event?").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.waitUntil(5_000) { absent("Dentiste") && existe("Appel") }
        assertFalse(existe("Dentiste"))
    }
}

@Config(qualifiers = "fr")
class FormulaireFrancaisTest : AppTestBase() {

    @Test
    fun `formulaire en francais`() {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Nouvel événement").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Enregistrer"), 5_000)
        compose.onNodeWithText("Titre").assertIsDisplayed()
        compose.onNodeWithText("Ne se répète pas").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("30 minutes avant").performScrollTo().assertIsDisplayed()
    }
}
