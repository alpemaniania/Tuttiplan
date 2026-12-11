package com.mit3l.tuttiplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tous les écrans, parcourus comme un utilisateur : à chaque étape, chaque élément qu'on peut
 * toucher a un nom lu par TalkBack et une zone tactile d'au moins 48 dp.
 */
@OptIn(ExperimentalTestApi::class)
abstract class AccessibiliteEcransBase : AppTestBase() {

    private val problemes = mutableListOf<String>()

    private fun verifier(etape: String) {
        compose.waitForIdle()
        val densite = compose.activity.resources.displayMetrics.density
        compose.problemesAccessibilite(densite).forEach { problemes += "$etape : $it" }
    }

    @Test
    fun `chaque element touchable a un nom et une zone de 48 dp`() {
        attendre("Dentiste")
        verifier("semaine")
        compose.onNodeWithContentDescription("Changer de vue").performClick()
        verifier("menu des vues")
        compose.onNodeWithText("Mois").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Anniversaire", substring = true), 5_000)
        verifier("mois")
        compose.onNodeWithContentDescription("Changer de vue").performClick()
        compose.onNodeWithText("Liste").performClick()
        attendre("Dentiste")
        verifier("liste")
        compose.onNodeWithContentDescription("Changer de vue").performClick()
        compose.onNodeWithText("Jour").performClick()
        attendre("Dentiste")
        verifier("jour")
        compose.onNode(bloc("Dentiste")).performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Modifier"), 5_000)
        verifier("détail")
        compose.onNodeWithContentDescription("Modifier").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Enregistrer"), 5_000)
        verifier("formulaire")
        compose.onNodeWithText("Répétition").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Ne se répète pas"), 5_000)
        compose.onNodeWithText("Chaque semaine").performClick()
        verifier("répétition")
        compose.onNodeWithText("Annuler").performClick()
        compose.onNodeWithContentDescription("Fermer").performClick()
        compose.onNodeWithContentDescription("Retour").performClick()
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Plus d'options").performClick()
        compose.onNodeWithText("Agendas").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Personnel, ", substring = true), 5_000)
        verifier("agendas")
        compose.onNodeWithContentDescription("Nouvel agenda").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Couleur"), 5_000)
        verifier("nouvel agenda")
        compose.onNodeWithText("Annuler").performClick()
        compose.onNodeWithContentDescription("Retour").performClick()
        attendre("Dentiste")
        compose.onNodeWithContentDescription("Plus d'options").performClick()
        compose.onNodeWithText("Réglages").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Comme le téléphone"), 5_000)
        verifier("réglages")

        assertTrue(problemes.joinToString("\n"), problemes.isEmpty())
    }
}

@Config(qualifiers = "fr-xxhdpi")
class AccessibiliteEcransTest : AccessibiliteEcransBase()

/** Texte agrandi à 200 % dans les réglages d'Android (maximum proposé). */
@Config(qualifiers = "fr-xxhdpi", fontScale = 2.0f)
class AccessibiliteTexte200Test : AccessibiliteEcransBase()

/** Le contrôle lui-même : il repère un bouton sans nom et laisse passer un bouton correct. */
@RunWith(RobolectricTestRunner::class)
class ControleAccessibiliteTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `repere un bouton sans nom, accepte un bouton nomme`() {
        compose.setContent {
            Column {
                Box(Modifier.size(48.dp).clickable(onClick = {}))
                Box(Modifier.size(48.dp).clickable(onClick = {}).semantics { contentDescription = "Valider" })
            }
        }
        val problemes = compose.problemesAccessibilite(compose.density.density)
        assertEquals(problemes.toString(), 1, problemes.size)
        assertTrue(problemes.toString(), "aucun nom" in problemes.single())
    }
}
