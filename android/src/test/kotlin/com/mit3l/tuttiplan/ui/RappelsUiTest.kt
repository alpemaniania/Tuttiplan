package com.mit3l.tuttiplan.ui

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.mit3l.tuttiplan.core.recurrence.Periode
import com.mit3l.tuttiplan.core.stockage.CodecTexte
import com.mit3l.tuttiplan.ui.agenda.TAG_BANDEAU_NOTIFICATIONS
import com.mit3l.tuttiplan.ui.evenement.TAG_CHAMP_TITRE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/** Rappels côté écrans : autorisation des notifications, bandeau, ouverture depuis une notification. */
@Config(qualifiers = "en")
@OptIn(ExperimentalTestApi::class)
class RappelsUiTest : AppTestBase() {

    private val activite get() = shadowOf(compose.activity)

    private fun creer(titre: String) {
        attendre("Dentiste")
        compose.onNodeWithContentDescription("New event").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Save"), 5_000)
        compose.onNodeWithTag(TAG_CHAMP_TITRE).performTextInput(titre)
        compose.onNodeWithText("Save").performClick()
    }

    /** Répond à la fenêtre d'autorisation d'Android (Robolectric ne l'affiche pas). */
    private fun repondre(accorde: Boolean) {
        val demande = activite.lastRequestedPermission!!
        val resultat = if (accorde) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        compose.runOnUiThread {
            @Suppress("DEPRECATION")
            compose.activity.onRequestPermissionsResult(demande.requestCode, demande.requestedPermissions, intArrayOf(resultat))
        }
    }

    private fun bandeau() = compose.onAllNodes(hasTestTag(TAG_BANDEAU_NOTIFICATIONS)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `notifications autorisees - aucune demande`() {
        creer("Piscine")
        compose.waitUntilAtLeastOneExists(bloc("Piscine"), 5_000)
        assertNull(activite.lastRequestedPermission)
    }

    @Test
    fun `premier rappel - autorisation demandee une seule fois, puis bandeau si refusee`() {
        notificationsAutorisees = false
        creer("Piscine")
        compose.waitUntil(5_000) { activite.lastRequestedPermission != null }
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, activite.lastRequestedPermission!!.requestedPermissions.single())
        val premiereDemande = activite.lastRequestedPermission
        repondre(accorde = false)
        // Retour à l'agenda, avec le bandeau pour activer les notifications plus tard.
        compose.waitUntilAtLeastOneExists(bloc("Piscine"), 5_000)
        compose.waitUntil(5_000) { bandeau() }
        compose.onNodeWithText("Notifications are off: reminders won't show.").assertExists()

        // Deuxième événement avec rappel : pas de nouvelle demande.
        creer("Natation")
        compose.waitUntilAtLeastOneExists(bloc("Natation"), 5_000)
        assertSame(premiereDemande, activite.lastRequestedPermission)
    }

    @Test
    fun `bandeau - activer ouvre les reglages d'Android, fermer le masque pour de bon`() {
        notificationsAutorisees = false
        runBlocking { reglages.noterNotificationsDemandees() }
        attendre("Dentiste")
        compose.waitUntil(5_000) { bandeau() }
        compose.onNodeWithText("Turn on").performClick()
        val ouverte = shadowOf(compose.activity.application).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, ouverte.action)

        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitUntil(5_000) { !bandeau() }
        compose.waitForIdle()
        assertTrue(runBlocking { reglages.reglages.first() }.bandeauNotificationsMasque)
    }

    @Test
    fun `notification touchee - detail de l'evenement`() {
        attendre("Dentiste")
        val dentiste = runBlocking {
            depot.evenementsPour(Periode(Instant.parse("2027-03-01T00:00:00Z"), Instant.parse("2027-04-01T00:00:00Z")))
        }.single { it.titre == "Dentiste" }
        aOuvrir.value = EcranEvenement(
            dentiste.id.toString(), CodecTexte.ecrire(dentiste.debut), CodecTexte.ecrire(dentiste.fin), CodecTexte.ecrire(dentiste.debut),
        )
        compose.waitUntilAtLeastOneExists(hasContentDescription("Edit"), 5_000)
        compose.onNodeWithText("Dentiste").assertExists()
        // Retour : l'agenda est dessous.
        compose.onNodeWithContentDescription("Back").performClick()
        attendre("Appel")
    }
}
